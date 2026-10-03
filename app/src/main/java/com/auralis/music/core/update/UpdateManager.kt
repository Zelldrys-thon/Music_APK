package com.auralis.music.core.update

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import androidx.core.content.FileProvider
import com.auralis.music.BuildConfig
import com.auralis.music.data.source.remote.api.GitHubApiService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream

class UpdateManager(
    private val context: Context,
    private val gitHubApiService: GitHubApiService,
    private val okHttpClient: OkHttpClient
) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("auralis_update_prefs", Context.MODE_PRIVATE)

    companion object {
        const val REPO_OWNER = "Zelldrys-thon"
        const val REPO_NAME = "Music_APK"
        private const val KEY_CUSTOM_PAT = "custom_github_pat"

        fun formatAuthHeader(rawPat: String): String? {
            val clean = rawPat.trim()
            if (clean.isBlank()) return null
            return if (clean.startsWith("Bearer ", ignoreCase = true) || clean.startsWith("token ", ignoreCase = true)) {
                clean
            } else {
                "Bearer $clean"
            }
        }
    }

    fun getCustomPat(): String {
        return prefs.getString(KEY_CUSTOM_PAT, "") ?: ""
    }

    fun saveCustomPat(pat: String) {
        prefs.edit().putString(KEY_CUSTOM_PAT, pat.trim()).apply()
    }

    suspend fun checkForUpdates(explicitPat: String? = null): UpdateCheckResult = withContext(Dispatchers.IO) {
        try {
            val activePat = explicitPat?.trim() ?: getCustomPat()
            val authHeader = formatAuthHeader(activePat)

            val release = gitHubApiService.getLatestRelease(
                owner = REPO_OWNER,
                repo = REPO_NAME,
                authHeader = authHeader
            )

            // If an explicit PAT was verified successfully, persist it
            if (explicitPat != null && explicitPat.isNotBlank()) {
                saveCustomPat(explicitPat)
            }

            val remoteTag = release.tagName.removePrefix("v").trim()
            val currentVersion = BuildConfig.VERSION_NAME.removePrefix("v").trim()

            if (isNewerVersion(currentVersion, remoteTag)) {
                val apkAsset = release.assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }
                    ?: release.assets.firstOrNull()

                if (apkAsset != null && (apkAsset.browserDownloadUrl.isNotBlank() || apkAsset.url.isNotBlank())) {
                    UpdateCheckResult.UpdateAvailable(
                        latestVersion = remoteTag,
                        currentVersion = currentVersion,
                        releaseName = release.name.ifBlank { "Auralis $remoteTag" },
                        releaseNotes = release.body.ifBlank { "Pembaruan stabilitas dan peningkatan fitur." },
                        apkDownloadUrl = apkAsset.browserDownloadUrl,
                        apkSize = apkAsset.size,
                        assetApiUrl = apkAsset.url
                    )
                } else {
                    UpdateCheckResult.Error("Versi $remoteTag ditemukan, tetapi file APK belum terlampir di Release.")
                }
            } else {
                UpdateCheckResult.UpToDate(currentVersion)
            }
        } catch (e: retrofit2.HttpException) {
            val activePat = explicitPat?.trim() ?: getCustomPat()
            if (e.code() == 404) {
                if (activePat.isBlank()) {
                    UpdateCheckResult.Error("Repositori ini privat atau rilis belum ada. Masukkan Personal Access Token (PAT) GitHub untuk memvalidasi.")
                } else {
                    UpdateCheckResult.NoReleasesFound
                }
            } else if (e.code() == 401 || e.code() == 403) {
                UpdateCheckResult.Error("Akses GitHub ditolak (${e.code()}). Periksa apakah GitHub PAT Anda valid dan memiliki izin 'repo'.")
            } else {
                UpdateCheckResult.Error("Gagal memeriksa rilis: HTTP ${e.code()}")
            }
        } catch (e: Exception) {
            UpdateCheckResult.Error("Koneksi gagal: ${e.localizedMessage ?: "Periksa jaringan internet"}")
        }
    }

    fun downloadAndInstallApk(
        downloadUrl: String,
        version: String,
        assetApiUrl: String = ""
    ): Flow<DownloadProgress> = flow {
        emit(DownloadProgress(percent = 0))

        val targetDir = File(context.getExternalFilesDir(null), "Download").apply { mkdirs() }
        val apkFile = File(targetDir, "auralis_v$version.apk")

        if (apkFile.exists()) {
            apkFile.delete()
        }

        val userPat = getCustomPat()
        val authHeader = formatAuthHeader(userPat)

        // For private repositories, download via GitHub API asset URL with application/octet-stream
        val targetUrl = if (userPat.isNotBlank() && assetApiUrl.isNotBlank()) assetApiUrl else downloadUrl
        val requestBuilder = Request.Builder().url(targetUrl)

        if (userPat.isNotBlank()) {
            authHeader?.let { requestBuilder.addHeader("Authorization", it) }
            if (assetApiUrl.isNotBlank()) {
                requestBuilder.addHeader("Accept", "application/octet-stream")
            }
        }

        val response = okHttpClient.newCall(requestBuilder.build()).execute()
        if (!response.isSuccessful) {
            emit(DownloadProgress(error = "Gagal mengunduh APK: HTTP ${response.code}"))
            return@flow
        }

        val body = response.body ?: run {
            emit(DownloadProgress(error = "Respons unduhan kosong."))
            return@flow
        }

        val totalLength = body.contentLength()
        var downloadedBytes = 0L

        body.byteStream().use { input ->
            FileOutputStream(apkFile).use { output ->
                val buffer = ByteArray(8 * 1024)
                var bytesRead: Int
                while (input.read(buffer).also { bytesRead = it } != -1) {
                    output.write(buffer, 0, bytesRead)
                    downloadedBytes += bytesRead
                    val progress = if (totalLength > 0) {
                        ((downloadedBytes * 100) / totalLength).toInt().coerceIn(0, 99)
                    } else 50
                    emit(DownloadProgress(percent = progress, downloadedBytes = downloadedBytes, totalBytes = totalLength))
                }
                output.flush()
            }
        }

        emit(DownloadProgress(percent = 100, isCompleted = true, apkFile = apkFile))
    }.flowOn(Dispatchers.IO)

    fun installApk(apkFile: File) {
        val apkUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )

        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION
        }

        context.startActivity(intent)
    }

    fun isNewerVersion(current: String, remote: String): Boolean {
        try {
            val currentParts = current.split(".").map { it.filter { char -> char.isDigit() }.toIntOrNull() ?: 0 }
            val remoteParts = remote.split(".").map { it.filter { char -> char.isDigit() }.toIntOrNull() ?: 0 }

            val maxParts = maxOf(currentParts.size, remoteParts.size)
            for (i in 0 until maxParts) {
                val c = currentParts.getOrElse(i) { 0 }
                val r = remoteParts.getOrElse(i) { 0 }
                if (r > c) return true
                if (r < c) return false
            }
        } catch (_: Exception) {
            return remote != current
        }
        return false
    }
}
