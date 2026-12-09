package com.auralis.music.core.update

import android.content.Context
import android.content.Intent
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
    companion object {
        const val REPO_OWNER = "Zelldrys-thon"
        const val REPO_NAME = "Music_APK"
        const val REPO_URL = "https://github.com/$REPO_OWNER/$REPO_NAME"

        private val APK_HREF_REGEX = Regex(
            """href="(/$REPO_OWNER/$REPO_NAME/releases/download/[^"]+\.apk)""""
        )

        fun normalizeVersionTag(rawTag: String): String {
            return rawTag.trim()
                .removePrefix("v")
                .removePrefix("V")
                .trim()
        }

        fun extractApkPathFromHtml(html: String): String? {
            return APK_HREF_REGEX.find(html)?.groupValues?.getOrNull(1)
        }

        fun isNewerVersion(current: String, remote: String): Boolean {
            return try {
                val currentParts = normalizeVersionTag(current)
                    .split(".")
                    .map { it.filter { char -> char.isDigit() }.toIntOrNull() ?: 0 }
                val remoteParts = normalizeVersionTag(remote)
                    .split(".")
                    .map { it.filter { char -> char.isDigit() }.toIntOrNull() ?: 0 }

                val maxParts = maxOf(currentParts.size, remoteParts.size)
                for (i in 0 until maxParts) {
                    val c = currentParts.getOrElse(i) { 0 }
                    val r = remoteParts.getOrElse(i) { 0 }
                    if (r > c) return true
                    if (r < c) return false
                }
                false
            } catch (_: Exception) {
                normalizeVersionTag(remote) != normalizeVersionTag(current)
            }
        }
    }

    suspend fun checkForUpdates(): UpdateCheckResult = withContext(Dispatchers.IO) {
        val currentVersion = normalizeVersionTag(BuildConfig.VERSION_NAME)

        // Primary: fetch public GitHub release web redirect directly (no PAT, no API rate limit)
        val webResult = checkViaPublicGitHubWeb(currentVersion)
        if (webResult != null) return@withContext webResult

        // Fallback: public GitHub REST API without PAT
        try {
            val release = gitHubApiService.getLatestRelease(
                owner = REPO_OWNER,
                repo = REPO_NAME,
                authHeader = null
            )

            val remoteTag = normalizeVersionTag(release.tagName)
            if (!isNewerVersion(currentVersion, remoteTag)) {
                return@withContext UpdateCheckResult.UpToDate(currentVersion)
            }

            val apkAsset = release.assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }
                ?: release.assets.firstOrNull()

            if (apkAsset != null && apkAsset.browserDownloadUrl.isNotBlank()) {
                UpdateCheckResult.UpdateAvailable(
                    latestVersion = remoteTag,
                    currentVersion = currentVersion,
                    releaseName = release.name.ifBlank { "Zellora $remoteTag" },
                    releaseNotes = release.body.ifBlank { "Pembaruan terbaru dari repositori $REPO_OWNER/$REPO_NAME." },
                    apkDownloadUrl = apkAsset.browserDownloadUrl,
                    apkSize = apkAsset.size,
                    assetApiUrl = ""
                )
            } else {
                UpdateCheckResult.Error("Versi $remoteTag ditemukan, tetapi file APK belum tersedia di Release.")
            }
        } catch (e: retrofit2.HttpException) {
            when (e.code()) {
                404 -> UpdateCheckResult.NoReleasesFound
                else -> UpdateCheckResult.Error("Gagal memeriksa rilis: HTTP ${e.code()}")
            }
        } catch (e: Exception) {
            UpdateCheckResult.Error("Koneksi gagal: ${e.localizedMessage ?: "Periksa jaringan internet"}")
        }
    }

    private fun checkViaPublicGitHubWeb(currentVersion: String): UpdateCheckResult? {
        return try {
            val latestRequest = Request.Builder()
                .url("$REPO_URL/releases/latest")
                .header("User-Agent", "Zellora-Android/$currentVersion")
                .build()

            val finalUrl = okHttpClient.newCall(latestRequest).execute().use { response ->
                if (!response.isSuccessful) return null
                response.request.url.toString()
            }

            if (!finalUrl.contains("/releases/tag/")) {
                return UpdateCheckResult.NoReleasesFound
            }

            val rawTag = finalUrl.substringAfter("/releases/tag/")
                .substringBefore("?")
                .substringBefore("#")
                .trim()
            if (rawTag.isBlank()) return null

            val remoteVersion = normalizeVersionTag(rawTag)
            if (!isNewerVersion(currentVersion, remoteVersion)) {
                return UpdateCheckResult.UpToDate(currentVersion)
            }

            val assetsRequest = Request.Builder()
                .url("$REPO_URL/releases/expanded_assets/$rawTag")
                .header("User-Agent", "Zellora-Android/$currentVersion")
                .build()

            val assetsHtml = okHttpClient.newCall(assetsRequest).execute().use { response ->
                if (response.isSuccessful) response.body?.string().orEmpty() else ""
            }

            val relativeApkPath = extractApkPathFromHtml(assetsHtml)
            val downloadUrl = if (!relativeApkPath.isNullOrBlank()) {
                "https://github.com$relativeApkPath"
            } else {
                "$REPO_URL/releases/download/$rawTag/Zellora.apk"
            }

            val apkSize = fetchContentLength(downloadUrl)

            UpdateCheckResult.UpdateAvailable(
                latestVersion = remoteVersion,
                currentVersion = currentVersion,
                releaseName = "Zellora $rawTag",
                releaseNotes = "Pembaruan otomatis tersedia dari $REPO_URL (rilis $rawTag).",
                apkDownloadUrl = downloadUrl,
                apkSize = apkSize,
                assetApiUrl = ""
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchContentLength(url: String): Long {
        return try {
            val headRequest = Request.Builder()
                .url(url)
                .head()
                .header("User-Agent", "Zellora-Android")
                .build()
            okHttpClient.newCall(headRequest).execute().use { response ->
                response.header("Content-Length")?.toLongOrNull() ?: 0L
            }
        } catch (_: Exception) {
            0L
        }
    }

    fun downloadAndInstallApk(
        downloadUrl: String,
        version: String,
        @Suppress("UNUSED_PARAMETER") assetApiUrl: String = ""
    ): Flow<DownloadProgress> = flow {
        emit(DownloadProgress(percent = 0))

        val targetDir = File(context.getExternalFilesDir(null), "Download").apply { mkdirs() }
        val apkFile = File(targetDir, "zellora_v$version.apk")

        if (apkFile.exists()) {
            apkFile.delete()
        }

        val request = Request.Builder()
            .url(downloadUrl)
            .header("User-Agent", "Zellora-Android")
            .build()

        val response = okHttpClient.newCall(request).execute()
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
        return Companion.isNewerVersion(current, remote)
    }
}
