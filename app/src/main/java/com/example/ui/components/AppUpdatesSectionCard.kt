package com.example.ui.components

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.InstallMobile
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.ui.theme.PrimaryBlack
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SoftBackground
import com.example.ui.theme.SoftBorder
import com.example.ui.theme.SoftGreenContainer
import com.example.ui.theme.SoftGreenText
import com.example.ui.theme.SoftLavender
import com.example.ui.theme.SoftLavenderText
import com.example.ui.theme.SoftOrangeContainer
import com.example.ui.theme.SoftOrangeText
import com.example.ui.theme.SoftRedContainer
import com.example.ui.theme.SoftRedText
import com.example.update.AvailableUpdateInfo
import com.example.update.GitHubAppUpdater
import com.example.update.GitHubReleaseInfo
import com.example.update.ManualUpdateCheckResult
import com.example.update.SettingsAppUpdateState
import com.example.update.VersionComparator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppUpdatesSectionCard(
    modifier: Modifier = Modifier,
    initialState: SettingsAppUpdateState? = null,
    checkForUpdates: suspend (Context) -> ManualUpdateCheckResult = { ctx ->
        GitHubAppUpdater.checkForUpdateDetailed(ctx)
    },
    downloadAndVerifyApk: suspend (
        Context,
        AvailableUpdateInfo,
        onVerifying: () -> Unit,
        onProgress: (Long, Long) -> Unit
    ) -> Result<File> = { ctx, info, onVerifying, onProgress ->
        GitHubAppUpdater.downloadAndVerifyApk(
            context = ctx,
            info = info,
            onVerifying = onVerifying,
            onProgress = onProgress
        )
    },
    canInstallPackages: (Context) -> Boolean = { ctx ->
        GitHubAppUpdater.canRequestPackageInstalls(ctx)
    },
    onLaunchInstallIntent: (Context, File) -> Result<Unit> = { ctx, apkFile ->
        runCatching {
            ctx.startActivity(GitHubAppUpdater.createInstallApkIntent(ctx, apkFile))
        }
    },
    onOpenInstallPermissionSettings: (Context) -> Result<Unit> = { ctx ->
        runCatching {
            ctx.startActivity(GitHubAppUpdater.createManageUnknownAppSourcesIntent(ctx))
        }
    },
    onOpenUrl: (Context, String) -> Result<Unit> = { ctx, url ->
        runCatching {
            val intent = GitHubAppUpdater.createOpenBrowserIntent(url)
                ?: error("Invalid release URL.")
            ctx.startActivity(intent)
        }
    }
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    val installedVersion = remember(context) {
        GitHubAppUpdater.getInstalledAppVersion(context)
    }
    val defaultIdle = remember(installedVersion) {
        SettingsAppUpdateState.Idle(
            currentVersion = VersionComparator.formatDisplayVersion(installedVersion.versionName),
            currentVersionCode = installedVersion.versionCode
        )
    }

    var state by remember(initialState, defaultIdle) {
        mutableStateOf(initialState ?: defaultIdle)
    }
    var changelogRelease by remember { mutableStateOf<GitHubReleaseInfo?>(null) }
    var activeJob by remember { mutableStateOf<Job?>(null) }

    fun launchAndroidInstaller(
        info: AvailableUpdateInfo,
        release: GitHubReleaseInfo,
        apkFile: File
    ) {
        if (!apkFile.exists()) {
            state = SettingsAppUpdateState.DownloadError(
                info = info,
                release = release,
                message = "Downloaded APK file is no longer available. Please download again."
            )
            return
        }
        if (canInstallPackages(context)) {
            onLaunchInstallIntent(context, apkFile).onSuccess {
                state = SettingsAppUpdateState.ReadyToInstall(
                    info = info,
                    release = release,
                    apkFile = apkFile
                )
            }.onFailure { err ->
                state = SettingsAppUpdateState.DownloadError(
                    info = info,
                    release = release,
                    message = err.message ?: "Unable to launch the Android package installer."
                )
            }
        } else {
            state = SettingsAppUpdateState.PermissionRequired(
                info = info,
                release = release,
                apkFile = apkFile
            )
        }
    }

    fun triggerCheckForUpdates() {
        if (state is SettingsAppUpdateState.Checking ||
            state is SettingsAppUpdateState.Downloading ||
            state is SettingsAppUpdateState.Verifying
        ) {
            return
        }
        activeJob?.cancel()
        val currentVersionDisplay = state.currentVersion
        val currentVersionCode = state.currentVersionCode
        activeJob = scope.launch {
            state = SettingsAppUpdateState.Checking(
                currentVersion = currentVersionDisplay,
                currentVersionCode = currentVersionCode
            )
            try {
                when (val result = checkForUpdates(context)) {
                    is ManualUpdateCheckResult.UpdateAvailable -> {
                        state = SettingsAppUpdateState.CheckedUpdateAvailable(
                            info = result.info,
                            release = result.release
                        )
                    }

                    is ManualUpdateCheckResult.UpToDate -> {
                        state = SettingsAppUpdateState.CheckedUpToDate(
                            currentVersion = result.currentVersion,
                            currentVersionCode = result.currentVersionCode,
                            release = result.latestRelease
                        )
                    }

                    is ManualUpdateCheckResult.MissingApkAsset -> {
                        state = SettingsAppUpdateState.CheckedMissingApkAsset(
                            currentVersion = result.currentVersion,
                            currentVersionCode = result.currentVersionCode,
                            release = result.latestRelease
                        )
                    }

                    is ManualUpdateCheckResult.Error -> {
                        state = SettingsAppUpdateState.CheckError(
                            currentVersion = currentVersionDisplay,
                            currentVersionCode = currentVersionCode,
                            message = result.message,
                            isOffline = result.isOffline,
                            isRateLimited = result.isRateLimited
                        )
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                state = SettingsAppUpdateState.CheckError(
                    currentVersion = currentVersionDisplay,
                    currentVersionCode = currentVersionCode,
                    message = e.message ?: "Unable to check GitHub Releases right now. Please retry."
                )
            }
        }
    }

    fun startDownload(info: AvailableUpdateInfo, release: GitHubReleaseInfo) {
        activeJob?.cancel()
        activeJob = scope.launch {
            state = SettingsAppUpdateState.Downloading(
                info = info,
                release = release,
                bytesDownloaded = 0L,
                totalBytes = info.assetSizeBytes,
                progressFraction = null
            )
            try {
                val result = downloadAndVerifyApk(
                    context,
                    info,
                    {
                        state = SettingsAppUpdateState.Verifying(info = info, release = release)
                    },
                    { downloaded, total ->
                        val current = state
                        if (current is SettingsAppUpdateState.Downloading) {
                            val fraction = if (total > 0L) {
                                (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                            } else {
                                null
                            }
                            state = SettingsAppUpdateState.Downloading(
                                info = info,
                                release = release,
                                bytesDownloaded = downloaded,
                                totalBytes = total,
                                progressFraction = fraction
                            )
                        }
                    }
                )
                result.onSuccess { verifiedApk ->
                    launchAndroidInstaller(info, release, verifiedApk)
                }.onFailure { err ->
                    state = SettingsAppUpdateState.DownloadError(
                        info = info,
                        release = release,
                        message = err.message ?: "Unable to download the update APK. Please retry."
                    )
                }
            } catch (ce: CancellationException) {
                state = SettingsAppUpdateState.CheckedUpdateAvailable(info = info, release = release)
                throw ce
            } catch (e: Exception) {
                state = SettingsAppUpdateState.DownloadError(
                    info = info,
                    release = release,
                    message = e.message ?: "Download failed unexpectedly. Please retry."
                )
            }
        }
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val current = state
                if (current is SettingsAppUpdateState.PermissionRequired && canInstallPackages(context)) {
                    launchAndroidInstaller(current.info, current.release, current.apkFile)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val latestReleaseForActions: GitHubReleaseInfo? = when (val s = state) {
        is SettingsAppUpdateState.CheckedUpToDate -> s.release
        is SettingsAppUpdateState.CheckedUpdateAvailable -> s.release
        is SettingsAppUpdateState.CheckedMissingApkAsset -> s.release
        is SettingsAppUpdateState.Downloading -> s.release
        is SettingsAppUpdateState.Verifying -> s.release
        is SettingsAppUpdateState.PermissionRequired -> s.release
        is SettingsAppUpdateState.ReadyToInstall -> s.release
        is SettingsAppUpdateState.DownloadError -> s.release
        else -> null
    }

    val hasCheckedOnce = state !is SettingsAppUpdateState.Idle
    val isBusy = state is SettingsAppUpdateState.Checking ||
        state is SettingsAppUpdateState.Downloading ||
        state is SettingsAppUpdateState.Verifying

    Card(
        shape = TeamFlowCardShape,
        colors = CardDefaults.cardColors(containerColor = PureWhite),
        border = BorderStroke(1.dp, SoftBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier
            .widthIn(max = 820.dp)
            .fillMaxWidth()
            .testTag("app_updates_section_card")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(PastelHeroBrush),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.SystemUpdate,
                        contentDescription = "App updates icon",
                        tint = PrimaryBlack,
                        modifier = Modifier.size(20.dp)
                    )
                }
                SectionHeader(
                    title = stringResource(R.string.app_updates_title),
                    subtitle = stringResource(R.string.app_updates_subtitle),
                    modifier = Modifier.weight(1f)
                )
                UpdateStatusBadge(state = state)
            }

            // Current Installed Version block
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_update_current_version"),
                shape = RoundedCornerShape(14.dp),
                color = SoftBackground,
                border = BorderStroke(1.dp, SoftBorder)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Current Installed Version",
                            style = MaterialTheme.typography.labelSmall,
                            color = SecondaryText
                        )
                        Text(
                            text = "${state.currentVersion} (Build ${state.currentVersionCode})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = PrimaryBlack
                        )
                    }
                    PillBadge(
                        text = "GitHub Releases",
                        containerColor = SoftLavender,
                        contentColor = SoftLavenderText
                    )
                }
            }

            // Dynamic release check & download status panel
            when (val current = state) {
                is SettingsAppUpdateState.Idle -> {
                    Text(
                        text = "Tap Check for Updates to inspect the latest public release on GitHub.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SecondaryText,
                        modifier = Modifier.testTag("settings_update_idle_text")
                    )
                }

                is SettingsAppUpdateState.Checking -> {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = SoftBackground,
                        border = BorderStroke(1.dp, SoftBorder)
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = PrimaryBlack
                            )
                            Text(
                                text = "Checking GitHub Releases for the latest ISSAC TEAM TASK MANAGEMENT APK...",
                                style = MaterialTheme.typography.bodySmall,
                                color = PrimaryBlack,
                                modifier = Modifier.testTag("settings_update_checking_text")
                            )
                        }
                    }
                }

                is SettingsAppUpdateState.CheckedUpToDate -> {
                    val releaseTitle = current.release.name.ifBlank {
                        VersionComparator.formatDisplayVersion(current.release.tagName)
                    }
                    val formattedDate = GitHubAppUpdater.formatReleaseDate(current.release.publishedAt)
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_update_uptodate_card"),
                        shape = RoundedCornerShape(14.dp),
                        color = SoftGreenContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CheckCircle,
                                contentDescription = "Already on latest version",
                                tint = SoftGreenText,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "ISSAC TEAM TASK MANAGEMENT is up to date",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = SoftGreenText
                                )
                                Text(
                                    text = "Latest GitHub Release: $releaseTitle (${current.release.tagName}) • Published $formattedDate",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SoftGreenText
                                )
                            }
                        }
                    }
                }

                is SettingsAppUpdateState.CheckedUpdateAvailable -> {
                    LatestUpdateReleaseDetailsPanel(
                        info = current.info,
                        release = current.release
                    )
                }

                is SettingsAppUpdateState.CheckedMissingApkAsset -> {
                    val formattedDate = GitHubAppUpdater.formatReleaseDate(current.release.publishedAt)
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_update_missing_apk_card"),
                        shape = RoundedCornerShape(14.dp),
                        color = SoftOrangeContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.WarningAmber,
                                contentDescription = "Missing APK attachment",
                                tint = SoftOrangeText,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "Release ${current.release.tagName} has no APK attached",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = SoftOrangeText
                                )
                                Text(
                                    text = "Published $formattedDate. A newer release tag exists on GitHub, but no Android .apk installer asset is available to download yet.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SoftOrangeText
                                )
                            }
                        }
                    }
                }

                is SettingsAppUpdateState.CheckError -> {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_update_error_card"),
                        shape = RoundedCornerShape(14.dp),
                        color = SoftRedContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = "Update check failed",
                                tint = SoftRedText,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = when {
                                        current.isOffline -> "No Internet Connection"
                                        current.isRateLimited -> "GitHub API Rate Limit"
                                        else -> "Unable to Check Updates"
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = SoftRedText
                                )
                                Text(
                                    text = current.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SoftRedText,
                                    modifier = Modifier.testTag("settings_update_error_text")
                                )
                            }
                        }
                    }
                }

                is SettingsAppUpdateState.Downloading -> {
                    LatestUpdateReleaseDetailsPanel(
                        info = current.info,
                        release = current.release
                    )
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (current.progressFraction != null) {
                            LinearProgressIndicator(
                                progress = { current.progressFraction },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .testTag("settings_update_progress_bar"),
                                color = PrimaryBlack,
                                trackColor = SoftBorder
                            )
                        } else {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .testTag("settings_update_progress_bar"),
                                color = PrimaryBlack,
                                trackColor = SoftBorder
                            )
                        }
                        Text(
                            text = buildDownloadProgressLabel(
                                bytesDownloaded = current.bytesDownloaded,
                                totalBytes = current.totalBytes,
                                progressFraction = current.progressFraction
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = SecondaryText,
                            modifier = Modifier.testTag("settings_update_progress_text")
                        )
                        OutlinedButton(
                            onClick = {
                                activeJob?.cancel()
                                activeJob = null
                                state = SettingsAppUpdateState.CheckedUpdateAvailable(
                                    info = current.info,
                                    release = current.release
                                )
                            },
                            shape = TeamFlowButtonShape,
                            border = BorderStroke(1.dp, SoftBorder),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = PrimaryBlack),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("settings_cancel_download_button")
                        ) {
                            Text("Cancel Download", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                is SettingsAppUpdateState.Verifying -> {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = SoftBackground,
                        border = BorderStroke(1.dp, SoftBorder)
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = PrimaryBlack
                            )
                            Text(
                                text = "Verifying APK package compatibility and signing key...",
                                style = MaterialTheme.typography.bodySmall,
                                color = PrimaryBlack
                            )
                        }
                    }
                }

                is SettingsAppUpdateState.PermissionRequired -> {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_update_permission_card"),
                        shape = RoundedCornerShape(14.dp),
                        color = SoftOrangeContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Security,
                                contentDescription = "Install unknown apps permission required",
                                tint = SoftOrangeText,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "APK downloaded and verified. Allow ISSAC TEAM TASK MANAGEMENT to install app updates in Android Settings to continue.",
                                style = MaterialTheme.typography.bodySmall,
                                color = SoftOrangeText
                            )
                        }
                    }
                    Button(
                        onClick = {
                            onOpenInstallPermissionSettings(context).onFailure { err ->
                                state = SettingsAppUpdateState.DownloadError(
                                    info = current.info,
                                    release = current.release,
                                    message = err.message ?: "Unable to open Android install permission settings."
                                )
                            }
                        },
                        shape = TeamFlowButtonShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PrimaryBlack,
                            contentColor = PureWhite
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("settings_update_permission_button")
                    ) {
                        Text("Allow & Install", fontWeight = FontWeight.SemiBold)
                    }
                }

                is SettingsAppUpdateState.ReadyToInstall -> {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_update_ready_card"),
                        shape = RoundedCornerShape(14.dp),
                        color = SoftGreenContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CheckCircle,
                                contentDescription = "Update verified and ready",
                                tint = SoftGreenText,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "APK verified (${current.info.assetName}). Tap Install Update to upgrade ISSAC TEAM TASK MANAGEMENT without losing workspace data.",
                                style = MaterialTheme.typography.bodySmall,
                                color = SoftGreenText
                            )
                        }
                    }
                    Button(
                        onClick = {
                            launchAndroidInstaller(current.info, current.release, current.apkFile)
                        },
                        shape = TeamFlowButtonShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PrimaryBlack,
                            contentColor = PureWhite
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("settings_update_install_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.InstallMobile,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Install Update", fontWeight = FontWeight.SemiBold)
                    }
                }

                is SettingsAppUpdateState.DownloadError -> {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_update_error_card"),
                        shape = RoundedCornerShape(14.dp),
                        color = SoftRedContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = "Download error",
                                tint = SoftRedText,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = current.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = SoftRedText,
                                modifier = Modifier.testTag("settings_update_error_text")
                            )
                        }
                    }
                    Button(
                        onClick = { startDownload(current.info, current.release) },
                        shape = TeamFlowButtonShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PrimaryBlack,
                            contentColor = PureWhite
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("settings_update_retry_download_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Retry Download", fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            // Primary action: Check for Updates / Check Again + Download APK (when update available)
            if (state is SettingsAppUpdateState.CheckedUpdateAvailable) {
                val available = state as SettingsAppUpdateState.CheckedUpdateAvailable
                Button(
                    onClick = { startDownload(available.info, available.release) },
                    shape = TeamFlowButtonShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PrimaryBlack,
                        contentColor = PureWhite
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("settings_download_apk_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Download,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.app_updates_download_button), fontWeight = FontWeight.SemiBold)
                }
            }

            Button(
                onClick = { triggerCheckForUpdates() },
                enabled = !isBusy,
                shape = TeamFlowButtonShape,
                colors = if (state is SettingsAppUpdateState.CheckedUpdateAvailable ||
                    state is SettingsAppUpdateState.ReadyToInstall ||
                    state is SettingsAppUpdateState.PermissionRequired
                ) {
                    ButtonDefaults.buttonColors(
                        containerColor = SoftBackground,
                        contentColor = PrimaryBlack
                    )
                } else {
                    ButtonDefaults.buttonColors(
                        containerColor = PrimaryBlack,
                        contentColor = PureWhite
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("settings_check_updates_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (hasCheckedOnce) {
                        stringResource(R.string.app_updates_check_again_button)
                    } else {
                        stringResource(R.string.app_updates_check_button)
                    },
                    fontWeight = FontWeight.SemiBold
                )
            }

            // Secondary actions row: View Changelog + All Releases on GitHub
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (latestReleaseForActions != null) {
                    OutlinedButton(
                        onClick = { changelogRelease = latestReleaseForActions },
                        shape = TeamFlowButtonShape,
                        border = BorderStroke(1.dp, SoftBorder),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = PrimaryBlack),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("settings_view_changelog_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Description,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.app_updates_changelog_button),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                OutlinedButton(
                    onClick = {
                        onOpenUrl(context, GitHubAppUpdater.DEFAULT_RELEASES_PAGE_URL)
                    },
                    shape = TeamFlowButtonShape,
                    border = BorderStroke(1.dp, SoftBorder),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = PrimaryBlack),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("settings_all_releases_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.app_updates_all_releases_button),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }

    changelogRelease?.let { release ->
        AppReleaseChangelogDialog(
            release = release,
            onOpenReleasePage = { url ->
                onOpenUrl(context, url)
            },
            onDismiss = { changelogRelease = null }
        )
    }
}

@Composable
private fun UpdateStatusBadge(state: SettingsAppUpdateState) {
    val badge: Pair<String, Pair<androidx.compose.ui.graphics.Color, androidx.compose.ui.graphics.Color>>? =
        when (state) {
            is SettingsAppUpdateState.CheckedUpToDate -> "Up to Date" to (SoftGreenContainer to SoftGreenText)
            is SettingsAppUpdateState.CheckedUpdateAvailable -> "Update Available" to (SoftLavender to SoftLavenderText)
            is SettingsAppUpdateState.CheckedMissingApkAsset -> "APK Pending" to (SoftOrangeContainer to SoftOrangeText)
            is SettingsAppUpdateState.ReadyToInstall -> "Ready to Install" to (SoftGreenContainer to SoftGreenText)
            is SettingsAppUpdateState.PermissionRequired -> "Permission Needed" to (SoftOrangeContainer to SoftOrangeText)
            is SettingsAppUpdateState.CheckError,
            is SettingsAppUpdateState.DownloadError -> "Attention" to (SoftRedContainer to SoftRedText)
            else -> null
        }

    badge?.let { (label, colors) ->
        PillBadge(
            text = label,
            containerColor = colors.first,
            contentColor = colors.second,
            modifier = Modifier.testTag("settings_update_status_badge")
        )
    }
}

@Composable
private fun LatestUpdateReleaseDetailsPanel(
    info: AvailableUpdateInfo,
    release: GitHubReleaseInfo
) {
    val releaseTitle = release.name.ifBlank { "ISSAC TEAM TASK MANAGEMENT ${info.latestVersion}" }
    val formattedDate = GitHubAppUpdater.formatReleaseDate(release.publishedAt)
    val sizeText = GitHubAppUpdater.formatByteSize(info.assetSizeBytes)
    val notesPreview = info.releaseNotes.trim()

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_update_available_card"),
        shape = RoundedCornerShape(14.dp),
        color = SoftLavender.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, SoftLavenderText.copy(alpha = 0.25f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = releaseTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = PrimaryBlack,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = info.latestVersion,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = SoftLavenderText
                )
            }
            Text(
                text = "Published $formattedDate • ${info.assetName} ($sizeText)",
                style = MaterialTheme.typography.labelMedium,
                color = SecondaryText
            )
            if (notesPreview.isNotEmpty()) {
                HorizontalDivider(color = SoftBorder.copy(alpha = 0.8f))
                Text(
                    text = notesPreview,
                    style = MaterialTheme.typography.bodySmall,
                    color = PrimaryBlack,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun AppReleaseChangelogDialog(
    release: GitHubReleaseInfo,
    onOpenReleasePage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val formattedVersion = VersionComparator.formatDisplayVersion(release.tagName)
    val releaseTitle = release.name.ifBlank { "ISSAC TEAM TASK MANAGEMENT $formattedVersion" }
    val formattedDate = GitHubAppUpdater.formatReleaseDate(release.publishedAt)
    val notes = release.body.trim().ifBlank {
        "No detailed release notes were provided for $formattedVersion."
    }
    val releasePageUrl = release.htmlUrl.ifBlank { GitHubAppUpdater.DEFAULT_RELEASES_PAGE_URL }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnBackPress = true, dismissOnClickOutside = true)
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("release_changelog_dialog"),
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = PureWhite),
            border = BorderStroke(1.dp, SoftBorder),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = releaseTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = PrimaryBlack,
                            modifier = Modifier.testTag("changelog_release_title")
                        )
                        Text(
                            text = "Version $formattedVersion • Published $formattedDate",
                            style = MaterialTheme.typography.labelMedium,
                            color = SecondaryText
                        )
                    }
                    PillBadge(
                        text = formattedVersion,
                        containerColor = SoftLavender,
                        contentColor = SoftLavenderText
                    )
                }

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 100.dp, max = 320.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = SoftBackground,
                    border = BorderStroke(1.dp, SoftBorder)
                ) {
                    Column(
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(14.dp)
                    ) {
                        Text(
                            text = notes,
                            style = MaterialTheme.typography.bodyMedium,
                            color = PrimaryBlack,
                            modifier = Modifier.testTag("changelog_release_body")
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = { onOpenReleasePage(releasePageUrl) },
                        shape = TeamFlowButtonShape,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("changelog_open_github_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Open on GitHub", color = PrimaryBlack)
                    }

                    Button(
                        onClick = onDismiss,
                        shape = TeamFlowButtonShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PrimaryBlack,
                            contentColor = PureWhite
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("changelog_close_button")
                    ) {
                        Text("Close", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}
