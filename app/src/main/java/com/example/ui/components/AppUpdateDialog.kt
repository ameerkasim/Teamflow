package com.example.ui.components

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
import com.example.update.AppUpdateUiState
import com.example.update.AvailableUpdateInfo
import com.example.update.GitHubAppUpdater
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

@Composable
fun AppUpdateCoordinator() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    val updateStateFlow = remember { MutableStateFlow<AppUpdateUiState>(AppUpdateUiState.Idle) }
    val updateState by updateStateFlow.collectAsStateWithLifecycle()
    var activeDownloadJob by remember { mutableStateOf<Job?>(null) }

    fun launchAndroidInstaller(info: AvailableUpdateInfo, apkFile: File) {
        if (!apkFile.exists()) {
            updateStateFlow.value = AppUpdateUiState.Error(
                info = info,
                message = "Downloaded APK file is no longer available. Please retry."
            )
            return
        }
        if (GitHubAppUpdater.canRequestPackageInstalls(context)) {
            updateStateFlow.value = AppUpdateUiState.ReadyToInstall(info = info, apkFile = apkFile)
            runCatching {
                context.startActivity(GitHubAppUpdater.createInstallApkIntent(context, apkFile))
            }.onFailure { err ->
                updateStateFlow.value = AppUpdateUiState.Error(
                    info = info,
                    message = err.message ?: "Unable to open the Android package installer."
                )
            }
        } else {
            updateStateFlow.value = AppUpdateUiState.PermissionRequired(info = info, apkFile = apkFile)
        }
    }

    fun startUpdateDownload(info: AvailableUpdateInfo) {
        activeDownloadJob?.cancel()
        activeDownloadJob = scope.launch {
            updateStateFlow.value = AppUpdateUiState.Downloading(
                info = info,
                bytesDownloaded = 0L,
                totalBytes = info.assetSizeBytes,
                progressFraction = null
            )
            try {
                val downloadResult = GitHubAppUpdater.downloadAndVerifyApk(
                    context = context,
                    info = info,
                    onVerifying = {
                        updateStateFlow.value = AppUpdateUiState.Verifying(info = info)
                    },
                    onProgress = { downloaded, total ->
                        val current = updateStateFlow.value
                        if (current is AppUpdateUiState.Downloading) {
                            val fraction = if (total > 0L) {
                                (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                            } else {
                                null
                            }
                            updateStateFlow.value = AppUpdateUiState.Downloading(
                                info = info,
                                bytesDownloaded = downloaded,
                                totalBytes = total,
                                progressFraction = fraction
                            )
                        }
                    }
                )
                downloadResult.onSuccess { verifiedApk ->
                    launchAndroidInstaller(info, verifiedApk)
                }.onFailure { err ->
                    updateStateFlow.value = AppUpdateUiState.Error(
                        info = info,
                        message = err.message ?: "Unable to download the update APK. Please retry."
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                updateStateFlow.value = AppUpdateUiState.Error(
                    info = info,
                    message = e.message ?: "Update failed unexpectedly. Please retry."
                )
            }
        }
    }

    LaunchedEffect(Unit) {
        val available = runCatching { GitHubAppUpdater.checkForUpdate(context) }.getOrNull()
        if (available != null && updateStateFlow.value is AppUpdateUiState.Idle) {
            updateStateFlow.value = AppUpdateUiState.Available(available)
        }
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val current = updateStateFlow.value
                if (current is AppUpdateUiState.PermissionRequired &&
                    GitHubAppUpdater.canRequestPackageInstalls(context)
                ) {
                    launchAndroidInstaller(current.info, current.apkFile)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    AppUpdateDialog(
        state = updateState,
        onUpdateNow = { info -> startUpdateDownload(info) },
        onRetry = { info -> startUpdateDownload(info) },
        onOpenInstallSettings = { info, apkFile ->
            runCatching {
                context.startActivity(GitHubAppUpdater.createManageUnknownAppSourcesIntent(context))
            }.onFailure { err ->
                updateStateFlow.value = AppUpdateUiState.Error(
                    info = info,
                    message = err.message ?: "Could not open Android install permission settings."
                )
            }
            if (!apkFile.exists()) {
                updateStateFlow.value = AppUpdateUiState.Error(
                    info = info,
                    message = "Downloaded APK file is no longer available. Please retry."
                )
            }
        },
        onInstallReadyApk = { info, apkFile ->
            launchAndroidInstaller(info, apkFile)
        },
        onDismissLater = {
            activeDownloadJob?.cancel()
            activeDownloadJob = null
            updateStateFlow.value = AppUpdateUiState.Idle
        }
    )
}

@Composable
fun AppUpdateDialog(
    state: AppUpdateUiState,
    onUpdateNow: (AvailableUpdateInfo) -> Unit,
    onRetry: (AvailableUpdateInfo) -> Unit,
    onOpenInstallSettings: (AvailableUpdateInfo, File) -> Unit,
    onInstallReadyApk: (AvailableUpdateInfo, File) -> Unit,
    onDismissLater: () -> Unit
) {
    val info: AvailableUpdateInfo = when (state) {
        AppUpdateUiState.Idle -> return
        is AppUpdateUiState.Available -> state.info
        is AppUpdateUiState.Downloading -> state.info
        is AppUpdateUiState.Verifying -> state.info
        is AppUpdateUiState.PermissionRequired -> state.info
        is AppUpdateUiState.ReadyToInstall -> state.info
        is AppUpdateUiState.Error -> state.info
    }

    val allowOutsideDismiss = state is AppUpdateUiState.Available ||
        state is AppUpdateUiState.Error ||
        state is AppUpdateUiState.ReadyToInstall

    Dialog(
        onDismissRequest = onDismissLater,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = allowOutsideDismiss
        )
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("app_update_dialog"),
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = PureWhite),
            border = BorderStroke(1.dp, SoftBorder),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(PastelHeroBrush),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.SystemUpdate,
                            contentDescription = "App update available",
                            tint = PrimaryBlack,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "New Update Available!",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = PrimaryBlack,
                            modifier = Modifier.testTag("update_dialog_title")
                        )
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = SoftLavender
                        ) {
                            Text(
                                text = "GitHub Release ${info.latestVersion}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = SoftLavenderText,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }

                Text(
                    text = "A new version of ISSAC TEAM TASK MANAGEMENT is available. Update now to get the latest features, improvements and bug fixes.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = SecondaryText,
                    modifier = Modifier.testTag("update_dialog_message")
                )

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = SoftBackground,
                    border = BorderStroke(1.dp, SoftBorder)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "Current Installed Version",
                                style = MaterialTheme.typography.labelSmall,
                                color = SecondaryText
                            )
                            Text(
                                text = info.currentVersion,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = PrimaryBlack,
                                modifier = Modifier.testTag("update_current_version_text")
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                            contentDescription = "Updating to",
                            tint = SecondaryText,
                            modifier = Modifier
                                .padding(horizontal = 8.dp)
                                .size(18.dp)
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "Latest Available Version",
                                style = MaterialTheme.typography.labelSmall,
                                color = SecondaryText
                            )
                            Text(
                                text = info.latestVersion,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = SoftLavenderText,
                                modifier = Modifier.testTag("update_latest_version_text")
                            )
                        }
                    }
                }

                when (state) {
                    is AppUpdateUiState.Available -> {
                        if (info.assetSizeBytes > 0L) {
                            Text(
                                text = "Package: ${info.assetName} (${formatBytes(info.assetSizeBytes)})",
                                style = MaterialTheme.typography.labelMedium,
                                color = SecondaryText
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = onDismissLater,
                                shape = TeamFlowButtonShape,
                                border = BorderStroke(1.dp, SoftBorder),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = PrimaryBlack
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("update_later_button")
                            ) {
                                Text("Later", fontWeight = FontWeight.SemiBold)
                            }
                            Button(
                                onClick = { onUpdateNow(info) },
                                shape = TeamFlowButtonShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = PrimaryBlack,
                                    contentColor = PureWhite
                                ),
                                modifier = Modifier
                                    .weight(1.3f)
                                    .heightIn(min = 48.dp)
                                    .testTag("update_now_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Download,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Update Now", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }

                    is AppUpdateUiState.Downloading -> {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (state.progressFraction != null) {
                                LinearProgressIndicator(
                                    progress = { state.progressFraction },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .testTag("update_progress_bar"),
                                    color = PrimaryBlack,
                                    trackColor = SoftBorder
                                )
                            } else {
                                LinearProgressIndicator(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .testTag("update_progress_bar"),
                                    color = PrimaryBlack,
                                    trackColor = SoftBorder
                                )
                            }

                            val progressLabel = buildDownloadProgressLabel(
                                bytesDownloaded = state.bytesDownloaded,
                                totalBytes = state.totalBytes,
                                progressFraction = state.progressFraction
                            )
                            Text(
                                text = progressLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = SecondaryText,
                                modifier = Modifier.testTag("update_progress_text")
                            )
                        }

                        OutlinedButton(
                            onClick = onDismissLater,
                            shape = TeamFlowButtonShape,
                            border = BorderStroke(1.dp, SoftBorder),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = PrimaryBlack),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("update_later_button")
                        ) {
                            Text("Cancel & Later", fontWeight = FontWeight.SemiBold)
                        }
                    }

                    is AppUpdateUiState.Verifying -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = PrimaryBlack
                            )
                            Text(
                                text = "Verifying APK integrity and signature...",
                                style = MaterialTheme.typography.bodySmall,
                                color = SecondaryText
                            )
                        }
                    }

                    is AppUpdateUiState.PermissionRequired -> {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = SoftOrangeContainer
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Security,
                                    contentDescription = "Install permission required",
                                    tint = SoftOrangeText,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "Update downloaded and verified. Allow ISSAC TEAM TASK MANAGEMENT to install app updates in Android Settings to launch the installer.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SoftOrangeText
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = onDismissLater,
                                shape = TeamFlowButtonShape,
                                border = BorderStroke(1.dp, SoftBorder),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = PrimaryBlack),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("update_later_button")
                            ) {
                                Text("Later", fontWeight = FontWeight.SemiBold)
                            }
                            Button(
                                onClick = { onOpenInstallSettings(info, state.apkFile) },
                                shape = TeamFlowButtonShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = PrimaryBlack,
                                    contentColor = PureWhite
                                ),
                                modifier = Modifier
                                    .weight(1.4f)
                                    .heightIn(min = 48.dp)
                                    .testTag("update_permission_settings_button")
                            ) {
                                Text("Allow & Install", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }

                    is AppUpdateUiState.ReadyToInstall -> {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = SoftGreenContainer
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.CheckCircle,
                                    contentDescription = "Update verified",
                                    tint = SoftGreenText,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "Update verified and ready. Confirm installation in the Android package installer.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SoftGreenText
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = onDismissLater,
                                shape = TeamFlowButtonShape,
                                border = BorderStroke(1.dp, SoftBorder),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = PrimaryBlack),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("update_later_button")
                            ) {
                                Text("Later", fontWeight = FontWeight.SemiBold)
                            }
                            Button(
                                onClick = { onInstallReadyApk(info, state.apkFile) },
                                shape = TeamFlowButtonShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = PrimaryBlack,
                                    contentColor = PureWhite
                                ),
                                modifier = Modifier
                                    .weight(1.3f)
                                    .heightIn(min = 48.dp)
                                    .testTag("update_install_button")
                            ) {
                                Text("Install Update", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }

                    is AppUpdateUiState.Error -> {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = SoftRedContainer
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.ErrorOutline,
                                    contentDescription = "Update error",
                                    tint = SoftRedText,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = state.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SoftRedText,
                                    modifier = Modifier.testTag("update_error_text")
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = onDismissLater,
                                shape = TeamFlowButtonShape,
                                border = BorderStroke(1.dp, SoftBorder),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = PrimaryBlack),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("update_later_button")
                            ) {
                                Text("Later", fontWeight = FontWeight.SemiBold)
                            }
                            Button(
                                onClick = { onRetry(info) },
                                shape = TeamFlowButtonShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = PrimaryBlack,
                                    contentColor = PureWhite
                                ),
                                modifier = Modifier
                                    .weight(1.3f)
                                    .heightIn(min = 48.dp)
                                    .testTag("update_retry_button")
                            ) {
                                Text("Retry", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }
    }
}

internal fun buildDownloadProgressLabel(
    bytesDownloaded: Long,
    totalBytes: Long,
    progressFraction: Float?
): String {
    return if (totalBytes > 0L && progressFraction != null) {
        val percent = (progressFraction * 100f).toInt().coerceIn(0, 100)
        "Downloading update... $percent% (${formatBytes(bytesDownloaded)} / ${formatBytes(totalBytes)})"
    } else if (bytesDownloaded > 0L) {
        "Downloading update... ${formatBytes(bytesDownloaded)}"
    } else {
        "Starting download..."
    }
}

private fun formatBytes(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.0f KB", kb)
    val mb = kb / 1024.0
    return String.format(Locale.US, "%.1f MB", mb)
}
