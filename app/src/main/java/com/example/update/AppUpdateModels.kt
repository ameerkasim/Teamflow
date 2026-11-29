package com.example.update

import java.io.File

data class GitHubReleaseAsset(
    val name: String,
    val contentType: String,
    val downloadUrl: String,
    val sizeBytes: Long
)

data class GitHubReleaseInfo(
    val tagName: String,
    val name: String,
    val body: String,
    val assets: List<GitHubReleaseAsset>,
    val draft: Boolean = false,
    val prerelease: Boolean = false
)

data class AvailableUpdateInfo(
    val currentVersion: String,
    val currentVersionCode: Long,
    val latestVersion: String,
    val downloadUrl: String,
    val assetName: String,
    val assetSizeBytes: Long,
    val releaseNotes: String = ""
)

sealed interface AppUpdateUiState {
    data object Idle : AppUpdateUiState

    data class Available(
        val info: AvailableUpdateInfo
    ) : AppUpdateUiState

    data class Downloading(
        val info: AvailableUpdateInfo,
        val bytesDownloaded: Long,
        val totalBytes: Long,
        val progressFraction: Float?
    ) : AppUpdateUiState

    data class Verifying(
        val info: AvailableUpdateInfo
    ) : AppUpdateUiState

    data class PermissionRequired(
        val info: AvailableUpdateInfo,
        val apkFile: File
    ) : AppUpdateUiState

    data class ReadyToInstall(
        val info: AvailableUpdateInfo,
        val apkFile: File
    ) : AppUpdateUiState

    data class Error(
        val info: AvailableUpdateInfo,
        val message: String
    ) : AppUpdateUiState
}
