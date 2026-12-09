package com.auralis.music.vip

import android.content.Context
import android.os.SystemClock
import com.auralis.music.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

class VipManager(
    context: Context,
    private val okHttpClient: OkHttpClient,
    private val json: Json
) {
    private val prefs = context.getSharedPreferences("zellora_vip_prefs", Context.MODE_PRIVATE)

    private val _vipStatus = MutableStateFlow(loadCachedVipStatus())
    val vipStatus: StateFlow<VipStatus> = _vipStatus.asStateFlow()

    private val _packages = MutableStateFlow<List<VipPackage>>(emptyList())
    val packages: StateFlow<List<VipPackage>> = _packages.asStateFlow()

    private val _paymentConfig = MutableStateFlow<VipPaymentConfig?>(null)
    val paymentConfig: StateFlow<VipPaymentConfig?> = _paymentConfig.asStateFlow()

    private val _transactions = MutableStateFlow<List<VipTransaction>>(emptyList())
    val transactions: StateFlow<List<VipTransaction>> = _transactions.asStateFlow()

    // Anchor server time to monotonic elapsedRealtime so changing device clock cannot extend VIP
    private var lastServerTimeMs: Long = prefs.getLong(KEY_SERVER_TIME, 0L)
    private var lastElapsedRealtimeMs: Long = if (lastServerTimeMs > 0L) SystemClock.elapsedRealtime() else 0L

    fun getBackendBaseUrl(): String {
        val raw = prefs.getString(KEY_BACKEND_URL, BuildConfig.VIP_BACKEND_BASE_URL)
            ?: BuildConfig.VIP_BACKEND_BASE_URL
        val trimmed = raw.trim()
        return if (trimmed.endsWith("/")) trimmed else "$trimmed/"
    }

    fun setBackendBaseUrl(url: String) {
        val clean = url.trim().let { if (it.endsWith("/")) it else "$it/" }
        prefs.edit().putString(KEY_BACKEND_URL, clean).apply()
    }

    fun isVipActiveNow(): Boolean {
        val status = _vipStatus.value
        if (status.isLifetime) return true
        val expiresAt = status.vipExpiresAt ?: return false
        if (!status.isVip) return false

        val authoritativeNow = if (lastServerTimeMs > 0L && lastElapsedRealtimeMs > 0L) {
            lastServerTimeMs + (SystemClock.elapsedRealtime() - lastElapsedRealtimeMs).coerceAtLeast(0L)
        } else {
            return false // Never trust unverified local clock alone
        }
        return expiresAt > authoritativeNow
    }

    suspend fun ensureSession(): String? = withContext(Dispatchers.IO) {
        val existingToken = prefs.getString(KEY_SESSION_TOKEN, null)
        try {
            val payload = JSONObject().apply {
                if (!existingToken.isNullOrBlank()) put("token", existingToken)
                put("displayName", "Pendengar Zellora")
            }.toString()

            val req = Request.Builder()
                .url("${getBackendBaseUrl()}api/vip/auth/session")
                .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                .build()

            okHttpClient.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful || body.isBlank()) return@withContext existingToken
                val parsed = json.decodeFromString<VipSessionResponse>(body)
                if (parsed.success && parsed.token.isNotBlank()) {
                    prefs.edit()
                        .putString(KEY_SESSION_TOKEN, parsed.token)
                        .putString(KEY_USER_ID, parsed.userId)
                        .apply()
                    parsed.vipStatus?.let { updateVipStatus(it) }
                    return@withContext parsed.token
                }
            }
        } catch (_: Exception) {
        }
        existingToken
    }

    suspend fun refreshConfigAndStatus(): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val base = getBackendBaseUrl()
            val cfgReq = Request.Builder().url("${base}api/vip/config").get().build()
            okHttpClient.newCall(cfgReq).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("Server VIP mengembalikan HTTP ${res.code}"))
                }
                val parsed = json.decodeFromString<VipConfigResponse>(body)
                if (parsed.success) {
                    _packages.value = parsed.packages
                    _paymentConfig.value = parsed.paymentConfig
                }
            }

            val token = ensureSession()
            if (!token.isNullOrBlank()) {
                val stReq = Request.Builder()
                    .url("${base}api/vip/status")
                    .header("Authorization", "Bearer $token")
                    .get()
                    .build()
                okHttpClient.newCall(stReq).execute().use { res ->
                    val body = res.body?.string().orEmpty()
                    if (res.isSuccessful && body.isNotBlank()) {
                        val parsed = json.decodeFromString<VipStatusResponse>(body)
                        parsed.data?.let { updateVipStatus(it) }
                    }
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun refreshTransactions(): Result<List<VipTransaction>> = withContext(Dispatchers.IO) {
        try {
            val token = ensureSession() ?: return@withContext Result.failure(IllegalStateException("Sesi belum tersedia"))
            val req = Request.Builder()
                .url("${getBackendBaseUrl()}api/vip/transactions")
                .header("Authorization", "Bearer $token")
                .get()
                .build()
            okHttpClient.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("HTTP ${res.code}"))
                }
                val parsed = json.decodeFromString<VipTransactionsResponse>(body)
                _transactions.value = parsed.data
                Result.success(parsed.data)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun createTransaction(packageId: String, paymentMethod: String): Result<VipTransaction> =
        withContext(Dispatchers.IO) {
            try {
                val token = ensureSession() ?: return@withContext Result.failure(IllegalStateException("Sesi tidak valid"))
                val payload = JSONObject().apply {
                    put("packageId", packageId)
                    put("paymentMethod", paymentMethod)
                }.toString()

                val req = Request.Builder()
                    .url("${getBackendBaseUrl()}api/vip/transactions")
                    .header("Authorization", "Bearer $token")
                    .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                    .build()

                okHttpClient.newCall(req).execute().use { res ->
                    val body = res.body?.string().orEmpty()
                    val parsed = runCatching { json.decodeFromString<VipTransactionResponse>(body) }.getOrNull()
                    if (!res.isSuccessful || parsed?.data == null) {
                        return@withContext Result.failure(
                            IllegalStateException(parsed?.message ?: "Gagal membuat transaksi (HTTP ${res.code})")
                        )
                    }
                    parsed.paymentConfig?.let { _paymentConfig.value = it }
                    refreshTransactions()
                    Result.success(parsed.data)
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun submitProof(
        transactionId: String,
        proofReference: String,
        proofNote: String
    ): Result<VipTransaction> = withContext(Dispatchers.IO) {
        try {
            val token = ensureSession() ?: return@withContext Result.failure(IllegalStateException("Sesi tidak valid"))
            val payload = JSONObject().apply {
                put("proofReference", proofReference.trim())
                put("proofNote", proofNote.trim())
            }.toString()

            val req = Request.Builder()
                .url("${getBackendBaseUrl()}api/vip/transactions/$transactionId/proof")
                .header("Authorization", "Bearer $token")
                .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                .build()

            okHttpClient.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                val parsed = runCatching { json.decodeFromString<VipTransactionResponse>(body) }.getOrNull()
                if (!res.isSuccessful || parsed?.data == null) {
                    return@withContext Result.failure(
                        IllegalStateException(parsed?.message ?: "Gagal mengirim bukti (HTTP ${res.code})")
                    )
                }
                refreshTransactions()
                Result.success(parsed.data)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun getSavedAdminKey(): String = prefs.getString(KEY_ADMIN_KEY, "").orEmpty()

    fun saveAdminKey(key: String) {
        prefs.edit().putString(KEY_ADMIN_KEY, key.trim()).apply()
    }

    suspend fun fetchAdminTransactions(adminKey: String, statusFilter: String? = null): Result<List<VipTransaction>> =
        withContext(Dispatchers.IO) {
            try {
                val query = if (!statusFilter.isNullOrBlank()) "?status=$statusFilter" else ""
                val req = Request.Builder()
                    .url("${getBackendBaseUrl()}api/admin/vip/transactions$query")
                    .header("X-Admin-Key", adminKey.trim())
                    .get()
                    .build()
                okHttpClient.newCall(req).execute().use { res ->
                    val body = res.body?.string().orEmpty()
                    val parsed = runCatching { json.decodeFromString<VipTransactionsResponse>(body) }.getOrNull()
                    if (!res.isSuccessful || parsed == null) {
                        return@withContext Result.failure(
                            IllegalStateException(parsed?.message ?: "Akses ditolak (HTTP ${res.code})")
                        )
                    }
                    Result.success(parsed.data)
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun adminReviewTransaction(adminKey: String, transactionId: String, approve: Boolean): Result<VipTransaction> =
        withContext(Dispatchers.IO) {
            try {
                val action = if (approve) "approve" else "reject"
                val payload = JSONObject().apply {
                    put("reason", if (approve) "Disetujui dari Admin Panel HP" else "Ditolak dari Admin Panel HP")
                }.toString()
                val req = Request.Builder()
                    .url("${getBackendBaseUrl()}api/admin/vip/transactions/$transactionId/$action")
                    .header("X-Admin-Key", adminKey.trim())
                    .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                    .build()
                okHttpClient.newCall(req).execute().use { res ->
                    val body = res.body?.string().orEmpty()
                    val parsed = runCatching { json.decodeFromString<VipTransactionResponse>(body) }.getOrNull()
                    if (!res.isSuccessful || parsed?.data == null) {
                        return@withContext Result.failure(
                            IllegalStateException(parsed?.message ?: "Gagal memproses (HTTP ${res.code})")
                        )
                    }
                    refreshConfigAndStatus()
                    Result.success(parsed.data)
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    private fun updateVipStatus(status: VipStatus) {
        _vipStatus.value = status
        if (status.serverTime > 0L) {
            lastServerTimeMs = status.serverTime
            lastElapsedRealtimeMs = SystemClock.elapsedRealtime()
            prefs.edit().putLong(KEY_SERVER_TIME, status.serverTime).apply()
        }
        prefs.edit().putString(KEY_CACHED_STATUS, json.encodeToString(status)).apply()
    }

    private fun loadCachedVipStatus(): VipStatus {
        val raw = prefs.getString(KEY_CACHED_STATUS, null) ?: return VipStatus()
        return runCatching { json.decodeFromString<VipStatus>(raw) }.getOrDefault(VipStatus())
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private const val KEY_SESSION_TOKEN = "vip_session_token"
        private const val KEY_USER_ID = "vip_user_id"
        private const val KEY_BACKEND_URL = "vip_backend_url"
        private const val KEY_CACHED_STATUS = "vip_cached_status"
        private const val KEY_SERVER_TIME = "vip_last_server_time"
        private const val KEY_ADMIN_KEY = "vip_owner_admin_key"
    }
}
