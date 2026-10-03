package com.auralis.music.core.update

import java.io.File

sealed class UpdateCheckResult {
    data class UpdateAvailable(
        val latestVersion: String,
        val currentVersion: String,
        val releaseName: String,
        val releaseNotes: String,
        val apkDownloadUrl: String,
        val apkSize: Long,
        val assetApiUrl: String = ""
    ) : UpdateCheckResult()

    data class UpToDate(
        val currentVersion: String
    ) : UpdateCheckResult()

    data object NoReleasesFound : UpdateCheckResult()

    data class Error(
        val message: String
    ) : UpdateCheckResult()
}

data class DownloadProgress(
    val percent: Int = 0,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val isCompleted: Boolean = false,
    val error: String? = null,
    val apkFile: File? = null
)
