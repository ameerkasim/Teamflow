package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.GroupAdd
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.HourglassEmpty
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.model.ActivityLog
import com.example.data.model.JoinRequestStatus
import com.example.data.model.WorkspaceJoinRequest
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
import com.example.util.IstTime
import com.example.util.JoinRequestActivityEvent
import com.example.util.JoinRequestActivityHelper
import com.example.util.JoinRequestActivityType
import com.example.util.QrCodeGenerator

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun JoinRequestsStatusVisualizerCard(
    joinRequests: List<WorkspaceJoinRequest>,
    modifier: Modifier = Modifier,
    title: String = "Join Requests Status",
    selectedFilter: JoinRequestStatus? = null,
    onSelectFilter: ((JoinRequestStatus?) -> Unit)? = null,
    onOpenWaitingList: (() -> Unit)? = null
) {
    val pendingRequests = remember(joinRequests) {
        joinRequests.filter { it.parsedStatus == JoinRequestStatus.PENDING }
    }
    val pendingCount = pendingRequests.size
    val acceptedCount = remember(joinRequests) {
        joinRequests.count { it.parsedStatus == JoinRequestStatus.ACCEPTED }
    }
    val rejectedCount = remember(joinRequests) {
        joinRequests.count { it.parsedStatus == JoinRequestStatus.REJECTED }
    }
    val totalCount = joinRequests.size
    val latestPending = remember(pendingRequests) {
        pendingRequests.maxByOrNull { it.requestedAtMillis }
    }

    Card(
        shape = TeamFlowCardShape,
        colors = CardDefaults.cardColors(containerColor = PureWhite),
        border = BorderStroke(1.dp, SoftBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(SoftLavender),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.GroupAdd,
                            contentDescription = null,
                            tint = SoftLavenderText,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = PrimaryBlack
                        )
                        Text(
                            text = if (totalCount == 0) {
                                "No join requests submitted yet"
                            } else {
                                "$totalCount total • ${if (pendingCount > 0) "$pendingCount awaiting review" else "All requests reviewed"}"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = SecondaryText
                        )
                    }
                }

                if (onOpenWaitingList != null) {
                    TextButton(
                        onClick = onOpenWaitingList,
                        shape = TeamFlowButtonShape,
                        modifier = Modifier.testTag("dashboard_open_join_requests_button")
                    ) {
                        Text("Waiting List", color = PrimaryBlack, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            Icons.AutoMirrored.Outlined.ArrowForward,
                            contentDescription = null,
                            tint = PrimaryBlack,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                } else {
                    PillBadge(
                        text = "$totalCount Total",
                        containerColor = SoftBackground,
                        contentColor = PrimaryBlack
                    )
                }
            }

            // Color-coded status indicator chips
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (onSelectFilter != null) {
                    JoinStatusVisualizerChip(
                        label = "All",
                        count = totalCount,
                        icon = Icons.Outlined.GroupAdd,
                        containerColor = if (selectedFilter == null) PrimaryBlack else SoftBackground,
                        contentColor = if (selectedFilter == null) PureWhite else PrimaryBlack,
                        borderColor = if (selectedFilter == null) PrimaryBlack else SoftBorder,
                        isSelected = selectedFilter == null,
                        onClick = { onSelectFilter(null) },
                        modifier = Modifier.testTag("join_status_chip_all")
                    )
                }

                val pendingSelected = selectedFilter == JoinRequestStatus.PENDING
                JoinStatusVisualizerChip(
                    label = "Pending",
                    count = pendingCount,
                    icon = Icons.Outlined.HourglassEmpty,
                    containerColor = if (pendingSelected) SoftOrangeText else SoftOrangeContainer,
                    contentColor = if (pendingSelected) PureWhite else SoftOrangeText,
                    borderColor = SoftOrangeText.copy(alpha = if (pendingSelected) 1f else 0.4f),
                    isSelected = pendingSelected,
                    onClick = {
                        when {
                            onSelectFilter != null -> onSelectFilter(
                                if (pendingSelected) null else JoinRequestStatus.PENDING
                            )
                            onOpenWaitingList != null -> onOpenWaitingList()
                        }
                    },
                    modifier = Modifier.testTag("join_status_chip_pending")
                )

                val acceptedSelected = selectedFilter == JoinRequestStatus.ACCEPTED
                JoinStatusVisualizerChip(
                    label = "Accepted",
                    count = acceptedCount,
                    icon = Icons.Outlined.CheckCircle,
                    containerColor = if (acceptedSelected) SoftGreenText else SoftGreenContainer,
                    contentColor = if (acceptedSelected) PureWhite else SoftGreenText,
                    borderColor = SoftGreenText.copy(alpha = if (acceptedSelected) 1f else 0.4f),
                    isSelected = acceptedSelected,
                    onClick = {
                        when {
                            onSelectFilter != null -> onSelectFilter(
                                if (acceptedSelected) null else JoinRequestStatus.ACCEPTED
                            )
                            onOpenWaitingList != null -> onOpenWaitingList()
                        }
                    },
                    modifier = Modifier.testTag("join_status_chip_accepted")
                )

                val rejectedSelected = selectedFilter == JoinRequestStatus.REJECTED
                JoinStatusVisualizerChip(
                    label = "Rejected",
                    count = rejectedCount,
                    icon = Icons.Outlined.Block,
                    containerColor = if (rejectedSelected) SoftRedText else SoftRedContainer,
                    contentColor = if (rejectedSelected) PureWhite else SoftRedText,
                    borderColor = SoftRedText.copy(alpha = if (rejectedSelected) 1f else 0.4f),
                    isSelected = rejectedSelected,
                    onClick = {
                        when {
                            onSelectFilter != null -> onSelectFilter(
                                if (rejectedSelected) null else JoinRequestStatus.REJECTED
                            )
                            onOpenWaitingList != null -> onOpenWaitingList()
                        }
                    },
                    modifier = Modifier.testTag("join_status_chip_rejected")
                )
            }

            // Animated horizontal progress breakdown + ratio bar
            val ratioDenominator = totalCount.coerceAtLeast(1)
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("join_requests_ratio_bar")
            ) {
                JoinStatusProgressRow(
                    label = "Pending",
                    count = pendingCount,
                    total = totalCount,
                    fraction = pendingCount.toFloat() / ratioDenominator.toFloat(),
                    barColor = SoftOrangeText,
                    trackColor = SoftOrangeContainer
                )
                JoinStatusProgressRow(
                    label = "Accepted",
                    count = acceptedCount,
                    total = totalCount,
                    fraction = acceptedCount.toFloat() / ratioDenominator.toFloat(),
                    barColor = SoftGreenText,
                    trackColor = SoftGreenContainer
                )
                JoinStatusProgressRow(
                    label = "Rejected",
                    count = rejectedCount,
                    total = totalCount,
                    fraction = rejectedCount.toFloat() / ratioDenominator.toFloat(),
                    barColor = SoftRedText,
                    trackColor = SoftRedContainer
                )
            }

            if (latestPending != null && onOpenWaitingList != null) {
                Surface(
                    color = SoftOrangeContainer.copy(alpha = 0.6f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, SoftOrangeText.copy(alpha = 0.25f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onOpenWaitingList() }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Awaiting Review: ${latestPending.applicantName}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = SoftOrangeText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = latestPending.applicantEmail,
                                style = MaterialTheme.typography.labelSmall,
                                color = SoftOrangeText.copy(alpha = 0.85f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        PillBadge(
                            text = "Review",
                            containerColor = PureWhite,
                            contentColor = SoftOrangeText
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun JoinStatusProgressRow(
    label: String,
    count: Int,
    total: Int,
    fraction: Float,
    barColor: Color,
    trackColor: Color
) {
    val pct = if (total > 0) ((count * 100.0) / total).toInt().coerceIn(0, 100) else 0
    val animatedFraction by animateFloatAsState(
        targetValue = if (total > 0) fraction.coerceIn(0f, 1f) else 0f,
        animationSpec = tween(durationMillis = 450),
        label = "join_status_$label"
    )
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = PrimaryBlack
            )
            Text(
                text = "$count ($pct%)",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = SecondaryText
            )
        }
        LinearProgressIndicator(
            progress = { animatedFraction },
            modifier = Modifier
                .fillMaxWidth()
                .height(7.dp)
                .clip(RoundedCornerShape(999.dp)),
            color = barColor,
            trackColor = trackColor
        )
    }
}

@Composable
private fun JoinStatusVisualizerChip(
    label: String,
    count: Int,
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    borderColor: Color,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = containerColor,
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, borderColor),
        modifier = modifier
            .heightIn(min = 38.dp)
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(contentColor)
            )
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = "$label ($count)",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = contentColor
            )
        }
    }
}

@Composable
fun WorkspaceInviteQrCodeBox(
    inviteUrl: String,
    size: Dp = 210.dp,
    modifier: Modifier = Modifier
) {
    val qrBitmap = remember(inviteUrl) {
        QrCodeGenerator.generateQrBitmap(inviteUrl, sizePx = 640)
    }

    Surface(
        color = PureWhite,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, SoftBorder),
        shadowElevation = 1.dp,
        modifier = modifier
    ) {
        Box(
            modifier = Modifier.padding(14.dp),
            contentAlignment = Alignment.Center
        ) {
            if (qrBitmap != null) {
                Image(
                    bitmap = qrBitmap.asImageBitmap(),
                    contentDescription = "Workspace invitation QR code",
                    contentScale = ContentScale.Fit,
                    filterQuality = FilterQuality.None,
                    modifier = Modifier
                        .size(size)
                        .testTag("workspace_qr_bitmap_image")
                )
            } else {
                Text(
                    text = "QR code unavailable for this link.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SecondaryText,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
fun WorkspaceInviteQrDialog(
    workspaceName: String,
    inviteUrl: String,
    expiresAtMillis: Long = 0L,
    onDismiss: () -> Unit,
    onNotifyMessage: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val qrBitmap = remember(inviteUrl) {
        QrCodeGenerator.generateQrBitmap(inviteUrl, sizePx = 768)
    }
    var copiedFeedback by remember { mutableStateOf(false) }
    val saveQrLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("image/png")
    ) { uri ->
        val bmp = qrBitmap
        if (uri != null && bmp != null) {
            val res = QrCodeGenerator.writeQrBitmapToUri(context, uri, bmp)
            if (res.isSuccess) {
                onNotifyMessage("Workspace QR code saved to device")
            } else {
                onNotifyMessage(res.exceptionOrNull()?.localizedMessage ?: "Failed to save QR code")
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PureWhite,
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier.testTag("workspace_qr_dialog"),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Outlined.QrCode2, contentDescription = null, tint = PrimaryBlack)
                Text(
                    text = "Workspace QR Code",
                    fontWeight = FontWeight.Bold,
                    color = PrimaryBlack
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                PillBadge(
                    text = "$workspaceName • Scan to Join",
                    containerColor = SoftLavender,
                    contentColor = SoftLavenderText
                )

                WorkspaceInviteQrCodeBox(
                    inviteUrl = inviteUrl,
                    size = 180.dp
                )

                Text(
                    text = "Team members can scan this QR code with their phone camera to open the $workspaceName invitation and submit a join request.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SecondaryText,
                    textAlign = TextAlign.Center
                )

                if (expiresAtMillis > 0L) {
                    Text(
                        text = "Expires: ${IstTime.formatMillisIst(expiresAtMillis)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = SoftLavenderText,
                        fontWeight = FontWeight.Medium
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            clipboard?.setPrimaryClip(
                                ClipData.newPlainText("ISSAC TEAM TASK MANAGEMENT Workspace Invitation Link", inviteUrl)
                            )
                            copiedFeedback = true
                            onNotifyMessage("Workspace invitation link copied")
                        },
                        shape = TeamFlowButtonShape,
                        border = BorderStroke(1.dp, SoftBorder),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = PrimaryBlack),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("qr_dialog_copy_link_button")
                    ) {
                        Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (copiedFeedback) "Copied" else "Copy Link", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }

                    OutlinedButton(
                        onClick = {
                            saveQrLauncher.launch(QrCodeGenerator.buildDefaultQrFileName(workspaceName))
                        },
                        enabled = qrBitmap != null,
                        shape = TeamFlowButtonShape,
                        border = BorderStroke(1.dp, SoftBorder),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = PrimaryBlack),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("qr_dialog_save_qr_button")
                    ) {
                        Icon(Icons.Outlined.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Save QR", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }

                Button(
                    onClick = {
                        if (qrBitmap != null) {
                            QrCodeGenerator.shareQrCodeImage(
                                context = context,
                                workspaceName = workspaceName,
                                inviteUrl = inviteUrl,
                                bitmap = qrBitmap
                            )
                        } else {
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, "Join $workspaceName on ISSAC TEAM TASK MANAGEMENT")
                                putExtra(Intent.EXTRA_TEXT, inviteUrl)
                            }
                            context.startActivity(Intent.createChooser(sendIntent, "Share Workspace Invitation Link"))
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
                        .testTag("qr_dialog_share_qr_button")
                ) {
                    Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Share QR")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                shape = TeamFlowButtonShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = PrimaryBlack,
                    contentColor = PureWhite
                ),
                modifier = Modifier.testTag("qr_dialog_done_button")
            ) {
                Text("Done")
            }
        }
    )
}

@Composable
fun JoinRequestsActivityLogCard(
    joinRequests: List<WorkspaceJoinRequest>,
    activityLogs: List<ActivityLog>,
    workspaceName: String,
    modifier: Modifier = Modifier,
    onOpenWaitingList: (() -> Unit)? = null
) {
    val events = remember(joinRequests, activityLogs, workspaceName) {
        JoinRequestActivityHelper.buildEvents(
            joinRequests = joinRequests,
            activityLogs = activityLogs,
            defaultWorkspaceName = workspaceName
        )
    }
    var showAllEvents by remember { mutableStateOf(false) }
    val visibleEvents = if (showAllEvents) events else events.take(5)

    Card(
        shape = TeamFlowCardShape,
        colors = CardDefaults.cardColors(containerColor = PureWhite),
        border = BorderStroke(1.dp, SoftBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(SoftLavender),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.History,
                            contentDescription = null,
                            tint = SoftLavenderText,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "Join Requests Activity Log",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = PrimaryBlack
                        )
                        Text(
                            text = if (events.isEmpty()) {
                                "No submissions, approvals, or rejections yet"
                            } else {
                                "${events.size} recorded event${if (events.size == 1) "" else "s"} • Timestamps & reviewing admin"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = SecondaryText
                        )
                    }
                }

                if (onOpenWaitingList != null) {
                    TextButton(
                        onClick = onOpenWaitingList,
                        shape = TeamFlowButtonShape,
                        modifier = Modifier.testTag("activity_log_open_waiting_list_button")
                    ) {
                        Text("Manage", color = PrimaryBlack, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            Icons.AutoMirrored.Outlined.ArrowForward,
                            contentDescription = null,
                            tint = PrimaryBlack,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                } else {
                    PillBadge(
                        text = "${events.size} Events",
                        containerColor = SoftBackground,
                        contentColor = PrimaryBlack
                    )
                }
            }

            if (visibleEvents.isEmpty()) {
                Surface(
                    color = SoftBackground,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, SoftBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "When applicants submit join requests or an Admin accepts or rejects them, each timestamp and Admin decision will appear here.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SecondaryText,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    visibleEvents.forEach { event ->
                        JoinRequestActivityEventRow(event = event)
                    }
                }

                if (events.size > 5) {
                    OutlinedButton(
                        onClick = { showAllEvents = !showAllEvents },
                        shape = TeamFlowButtonShape,
                        border = BorderStroke(1.dp, SoftBorder),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = PrimaryBlack),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("join_requests_activity_toggle_all_button")
                    ) {
                        Text(
                            text = if (showAllEvents) {
                                "Show Recent (5)"
                            } else {
                                "Show All Activity (${events.size})"
                            },
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun JoinRequestActivityEventRow(
    event: JoinRequestActivityEvent
) {
    val (badgeBg, badgeFg, icon) = when (event.type) {
        JoinRequestActivityType.SUBMITTED -> Triple(SoftOrangeContainer, SoftOrangeText, Icons.Outlined.PersonAdd)
        JoinRequestActivityType.ACCEPTED -> Triple(SoftGreenContainer, SoftGreenText, Icons.Outlined.CheckCircle)
        JoinRequestActivityType.REJECTED -> Triple(SoftRedContainer, SoftRedText, Icons.Outlined.Block)
    }

    val headline = when (event.type) {
        JoinRequestActivityType.SUBMITTED -> "${event.applicantName} submitted a join request"
        JoinRequestActivityType.ACCEPTED -> "Accepted ${event.applicantName}"
        JoinRequestActivityType.REJECTED -> "Rejected ${event.applicantName}"
    }

    Surface(
        color = SoftBackground,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, SoftBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("join_request_activity_row_${event.id}")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(badgeBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = "${event.type.label} event",
                            tint = badgeFg,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    Text(
                        text = headline,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = PrimaryBlack,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(8.dp))
                PillBadge(
                    text = event.type.label,
                    containerColor = badgeBg,
                    contentColor = badgeFg
                )
            }

            if (event.applicantEmail.isNotBlank() || !event.adminName.isNullOrBlank()) {
                val metaText = buildString {
                    if (event.applicantEmail.isNotBlank()) {
                        append(event.applicantEmail)
                    }
                    if (!event.adminName.isNullOrBlank()) {
                        if (isNotEmpty()) append(" • ")
                        append("Admin: ${event.adminName}")
                    }
                }
                Text(
                    text = metaText,
                    style = MaterialTheme.typography.labelSmall,
                    color = SecondaryText,
                    fontWeight = FontWeight.Medium
                )
            }

            if (!event.note.isNullOrBlank()) {
                Text(
                    text = "Note: ${event.note}",
                    style = MaterialTheme.typography.labelSmall,
                    color = SecondaryText,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Schedule,
                    contentDescription = null,
                    tint = SoftLavenderText,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = event.formattedTimestamp,
                    style = MaterialTheme.typography.labelSmall,
                    color = SoftLavenderText,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

