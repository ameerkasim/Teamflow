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
    val prerelease: Boolean = false,
    val publishedAt: String = "",
    val htmlUrl: String = ""
)

data class AvailableUpdateInfo(
    val currentVersion: String,
    val currentVersionCode: Long,
    val latestVersion: String,
    val downloadUrl: String,
    val assetName: String,
    val assetSizeBytes: Long,
    val releaseNotes: String = "",
    val publishedAt: String = "",
    val htmlUrl: String = ""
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

sealed interface ManualUpdateCheckResult {
    data class UpdateAvailable(
        val info: AvailableUpdateInfo,
        val release: GitHubReleaseInfo
    ) : ManualUpdateCheckResult

    data class UpToDate(
        val currentVersion: String,
        val currentVersionCode: Long,
        val latestRelease: GitHubReleaseInfo
    ) : ManualUpdateCheckResult

    data class MissingApkAsset(
        val currentVersion: String,
        val currentVersionCode: Long,
        val latestRelease: GitHubReleaseInfo
    ) : ManualUpdateCheckResult

    data class Error(
        val message: String,
        val isOffline: Boolean = false,
        val isRateLimited: Boolean = false
    ) : ManualUpdateCheckResult
}

sealed interface SettingsAppUpdateState {
    val currentVersion: String
    val currentVersionCode: Long

    data class Idle(
        override val currentVersion: String,
        override val currentVersionCode: Long
    ) : SettingsAppUpdateState

    data class Checking(
        override val currentVersion: String,
        override val currentVersionCode: Long
    ) : SettingsAppUpdateState

    data class CheckedUpToDate(
        override val currentVersion: String,
        override val currentVersionCode: Long,
        val release: GitHubReleaseInfo
    ) : SettingsAppUpdateState

    data class CheckedUpdateAvailable(
        val info: AvailableUpdateInfo,
        val release: GitHubReleaseInfo
    ) : SettingsAppUpdateState {
        override val currentVersion: String get() = info.currentVersion
        override val currentVersionCode: Long get() = info.currentVersionCode
    }

    data class CheckedMissingApkAsset(
        override val currentVersion: String,
        override val currentVersionCode: Long,
        val release: GitHubReleaseInfo
    ) : SettingsAppUpdateState

    data class CheckError(
        override val currentVersion: String,
        override val currentVersionCode: Long,
        val message: String,
        val isOffline: Boolean = false,
        val isRateLimited: Boolean = false
    ) : SettingsAppUpdateState

    data class Downloading(
        val info: AvailableUpdateInfo,
        val release: GitHubReleaseInfo,
        val bytesDownloaded: Long,
        val totalBytes: Long,
        val progressFraction: Float?
    ) : SettingsAppUpdateState {
        override val currentVersion: String get() = info.currentVersion
        override val currentVersionCode: Long get() = info.currentVersionCode
    }

    data class Verifying(
        val info: AvailableUpdateInfo,
        val release: GitHubReleaseInfo
    ) : SettingsAppUpdateState {
        override val currentVersion: String get() = info.currentVersion
        override val currentVersionCode: Long get() = info.currentVersionCode
    }

    data class PermissionRequired(
        val info: AvailableUpdateInfo,
        val release: GitHubReleaseInfo,
        val apkFile: File
    ) : SettingsAppUpdateState {
        override val currentVersion: String get() = info.currentVersion
        override val currentVersionCode: Long get() = info.currentVersionCode
    }

    data class ReadyToInstall(
        val info: AvailableUpdateInfo,
        val release: GitHubReleaseInfo,
        val apkFile: File
    ) : SettingsAppUpdateState {
        override val currentVersion: String get() = info.currentVersion
        override val currentVersionCode: Long get() = info.currentVersionCode
    }

    data class DownloadError(
        val info: AvailableUpdateInfo,
        val release: GitHubReleaseInfo,
        val message: String
    ) : SettingsAppUpdateState {
        override val currentVersion: String get() = info.currentVersion
        override val currentVersionCode: Long get() = info.currentVersionCode
    }
}
