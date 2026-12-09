package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.AnnouncementPriority
import com.example.data.model.DailyUpdateApprovalStatus
import com.example.data.model.SubmissionReviewStatus
import com.example.data.model.TaskPriority
import com.example.data.model.TaskSeenStatus
import com.example.data.model.TaskStatus
import com.example.data.model.WorkspaceType
import com.example.util.IstTime
import com.example.util.PointsCalculator
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.AccentPurple
import com.example.ui.theme.LimeGreen
import com.example.ui.theme.LimeGreenText
import com.example.ui.theme.MetricCardBorder
import com.example.ui.theme.PrimaryBlack
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SoftBackground
import com.example.ui.theme.SoftBlueContainer
import com.example.ui.theme.SoftBlueText
import com.example.ui.theme.SoftBorder
import com.example.ui.theme.SoftGreenContainer
import com.example.ui.theme.SoftGreenText
import com.example.ui.theme.SoftGrey
import com.example.ui.theme.SoftGreyText
import com.example.ui.theme.SoftLavender
import com.example.ui.theme.SoftLavenderText
import com.example.ui.theme.SoftOrange
import com.example.ui.theme.SoftOrangeContainer
import com.example.ui.theme.SoftOrangeText
import com.example.ui.theme.SoftPeach
import com.example.ui.theme.SoftPink
import com.example.ui.theme.SoftPinkContainer
import com.example.ui.theme.SoftPinkText
import com.example.ui.theme.SoftRedContainer
import com.example.ui.theme.SoftRedText

val PastelHeroBrush: Brush = Brush.linearGradient(
    colors = listOf(SoftPeach, SoftPink, SoftLavender)
)

val PeachPinkBrush: Brush = Brush.linearGradient(
    colors = listOf(SoftPeach, SoftPink)
)

val PinkLavenderBrush: Brush = Brush.linearGradient(
    colors = listOf(SoftPink, SoftLavender)
)

val TeamFlowButtonShape = RoundedCornerShape(14.dp)
val TeamFlowCardShape = RoundedCornerShape(18.dp)

@Composable
fun OfflineBanner(isOnline: Boolean) {
    AnimatedVisibility(visible = !isOnline) {
        Surface(
            color = SoftOrangeContainer,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("offline_banner")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.CloudOff,
                    contentDescription = "Offline status",
                    tint = SoftOrangeText,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Offline mode — unsaved inputs are preserved and edits sync when connected.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SoftOrangeText,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
fun ScheduledTaskReminderBanner(
    pendingCount: Int,
    onViewScheduled: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (pendingCount <= 0) return

    Card(
        shape = TeamFlowCardShape,
        colors = CardDefaults.cardColors(containerColor = SoftOrangeContainer),
        border = BorderStroke(1.25.dp, SoftOrange),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier.testTag("scheduled_task_reminder_banner")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = SoftOrangeText,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.Schedule,
                            contentDescription = "Due scheduled task reminder",
                            tint = PureWhite,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = "Scheduled Tasks Ready for Publication ($pendingCount)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = PrimaryBlack
                    )
                    Text(
                        text = if (pendingCount == 1) {
                            "One scheduled task is due for manual publication. Review and publish it to notify assigned members."
                        } else {
                            "$pendingCount scheduled tasks are due for manual publication. Review and publish them to notify assigned members."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = SoftOrangeText
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                Button(
                    onClick = onViewScheduled,
                    shape = TeamFlowButtonShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SoftOrangeText,
                        contentColor = PureWhite
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .heightIn(min = 48.dp)
                        .testTag("view_pending_scheduled_tasks_button")
                ) {
                    Text(
                        text = "View Pending Tasks",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}


@Composable
fun TaskStatusBadge(status: TaskStatus, modifier: Modifier = Modifier) {
    val (bg, fg) = when (status) {
        TaskStatus.ASSIGNED -> SoftGrey to SoftGreyText
        TaskStatus.IN_PROGRESS -> SoftLavender to SoftLavenderText
        TaskStatus.SUBMITTED -> SoftBlueContainer to AccentBlue
        TaskStatus.APPROVED -> LimeGreen to LimeGreenText
        TaskStatus.REJECTED -> SoftRedContainer to SoftRedText
        TaskStatus.BLOCKED -> SoftOrangeContainer to SoftOrangeText
        TaskStatus.CANCELLED -> SoftGrey to SecondaryText
    }
    PillBadge(text = status.label, containerColor = bg, contentColor = fg, modifier = modifier)
}

@Composable
fun TaskSeenStatusBadge(status: TaskSeenStatus, modifier: Modifier = Modifier) {
    val (bg, fg) = when (status) {
        TaskSeenStatus.NOT_SEEN -> SoftRedContainer to SoftRedText
        TaskSeenStatus.SEEN -> SoftGreenContainer to SoftGreenText
        TaskSeenStatus.SUBMITTED -> SoftGreenContainer to SoftGreenText
    }
    Surface(
        color = bg,
        shape = RoundedCornerShape(10.dp),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            when (status) {
                TaskSeenStatus.NOT_SEEN -> {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFDC2626))
                    )
                }
                TaskSeenStatus.SEEN -> {
                    Icon(
                        imageVector = Icons.Outlined.CheckCircle,
                        contentDescription = status.label,
                        tint = Color(0xFF16A34A),
                        modifier = Modifier.size(13.dp)
                    )
                }
                TaskSeenStatus.SUBMITTED -> {
                    Icon(
                        imageVector = Icons.Outlined.DoneAll,
                        contentDescription = status.label,
                        tint = Color(0xFF16A34A),
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
            Text(
                text = status.label,
                color = fg,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun TaskSeenSummaryBadge(
    summary: PointsCalculator.TaskSeenSummary,
    modifier: Modifier = Modifier
) {
    val (bg, fg) = when {
        summary.totalAssignees <= 0 -> SoftGrey to SoftGreyText
        summary.submittedCount == summary.totalAssignees -> SoftGreenContainer to SoftGreenText
        summary.notSeenCount == 0 -> SoftGreenContainer to SoftGreenText
        summary.viewedOrSubmittedCount == 0 -> SoftRedContainer to SoftRedText
        else -> SoftBlueContainer to SoftBlueText
    }
    Surface(
        color = bg,
        shape = RoundedCornerShape(10.dp),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            when {
                summary.totalAssignees <= 0 -> {
                    Icon(
                        imageVector = Icons.Outlined.VisibilityOff,
                        contentDescription = summary.ownerBadgeText,
                        tint = fg,
                        modifier = Modifier.size(13.dp)
                    )
                }
                summary.notSeenCount == 0 -> {
                    Icon(
                        imageVector = Icons.Outlined.CheckCircle,
                        contentDescription = summary.ownerBadgeText,
                        tint = Color(0xFF16A34A),
                        modifier = Modifier.size(13.dp)
                    )
                }
                summary.viewedOrSubmittedCount == 0 -> {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFDC2626))
                    )
                }
                else -> {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFDC2626))
                    )
                    Icon(
                        imageVector = Icons.Outlined.CheckCircle,
                        contentDescription = summary.ownerBadgeText,
                        tint = Color(0xFF16A34A),
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
            Text(
                text = summary.ownerBadgeText,
                color = fg,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun WorkspaceTypeBadge(workspaceType: WorkspaceType, modifier: Modifier = Modifier) {
    val (bg, fg) = when (workspaceType) {
        WorkspaceType.COLLEGE -> SoftLavender to SoftLavenderText
        WorkspaceType.CLASS -> SoftBlueContainer to SoftBlueText
    }
    PillBadge(
        text = workspaceType.badgeLabel,
        containerColor = bg,
        contentColor = fg,
        modifier = modifier
    )
}

@Composable
fun ReviewStatusBadge(status: SubmissionReviewStatus, modifier: Modifier = Modifier) {
    val (bg, fg) = when (status) {
        SubmissionReviewStatus.PENDING -> SoftOrangeContainer to SoftOrangeText
        SubmissionReviewStatus.APPROVED -> LimeGreen to LimeGreenText
        SubmissionReviewStatus.REJECTED -> SoftRedContainer to SoftRedText
        SubmissionReviewStatus.CHANGES_REQUESTED -> SoftPinkContainer to SoftPinkText
    }
    PillBadge(text = status.label, containerColor = bg, contentColor = fg, modifier = modifier)
}

@Composable
fun AnnouncementPriorityBadge(priority: AnnouncementPriority, modifier: Modifier = Modifier) {
    val (bg, fg) = when (priority) {
        AnnouncementPriority.NORMAL -> SoftLavender to SoftLavenderText
        AnnouncementPriority.IMPORTANT -> SoftOrangeContainer to SoftOrangeText
        AnnouncementPriority.URGENT -> SoftRedContainer to SoftRedText
    }
    PillBadge(text = priority.label, containerColor = bg, contentColor = fg, modifier = modifier)
}

@Composable
fun PillBadge(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = containerColor,
        shape = RoundedCornerShape(10.dp),
        modifier = modifier
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

@Composable
fun OverdueBadge(modifier: Modifier = Modifier) {
    Surface(
        color = SoftRedContainer,
        shape = RoundedCornerShape(10.dp),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Schedule,
                contentDescription = "Overdue",
                tint = SoftRedText,
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = "Overdue",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = SoftRedText
            )
        }
    }
}

@Composable
fun KpiMetricCard(
    title: String,
    value: String,
    subtitle: String? = null,
    icon: ImageVector,
    accentColor: Color = PrimaryBlack,
    iconContainerColor: Color = accentColor.copy(alpha = 0.14f),
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    Card(
        onClick = onClick ?: {},
        enabled = onClick != null,
        shape = TeamFlowCardShape,
        colors = CardDefaults.cardColors(
            containerColor = PureWhite,
            disabledContainerColor = PureWhite
        ),
        border = BorderStroke(1.25.dp, MetricCardBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier
            .heightIn(min = 104.dp)
            .testTag("kpi_card_${title.lowercase().replace(' ', '_')}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = SecondaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(iconContainerColor),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = PrimaryBlack
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = SecondaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    subtitle: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = PrimaryBlack
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = SecondaryText
                )
            }
        }
        if (!actionLabel.isNullOrBlank() && onAction != null) {
            TextButton(
                onClick = onAction,
                shape = TeamFlowButtonShape
            ) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = PrimaryBlack
                )
            }
        }
    }
}

@Composable
fun TeamFlowEmptyState(
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Card(
        shape = TeamFlowCardShape,
        colors = CardDefaults.cardColors(containerColor = PureWhite),
        border = BorderStroke(1.dp, SoftBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_empty_state),
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(104.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .border(1.dp, SoftBorder, RoundedCornerShape(18.dp))
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = PrimaryBlack
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = SecondaryText
            )
            if (!actionLabel.isNullOrBlank() && onAction != null) {
                Button(
                    onClick = onAction,
                    shape = TeamFlowButtonShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PrimaryBlack,
                        contentColor = PureWhite
                    ),
                    modifier = Modifier.padding(top = 4.dp)
                ) {
                    Text(actionLabel)
                }
            }
        }
    }
}

@Composable
fun LoadingSkeletonList(count: Int = 3) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        repeat(count) {
            Card(
                shape = TeamFlowCardShape,
                colors = CardDefaults.cardColors(containerColor = PureWhite),
                border = BorderStroke(1.dp, SoftBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.55f)
                            .height(16.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(SoftPeach.copy(alpha = 0.7f))
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.9f)
                            .height(12.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(SoftBorder)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.4f)
                            .height(12.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(SoftLavender.copy(alpha = 0.7f))
                    )
                }
            }
        }
    }
}

@Composable
fun ErrorStateCard(
    message: String,
    onRetry: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Card(
        shape = TeamFlowCardShape,
        colors = CardDefaults.cardColors(containerColor = SoftRedContainer),
        border = BorderStroke(1.dp, SoftRedText.copy(alpha = 0.25f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.ErrorOutline,
                    contentDescription = "Error",
                    tint = SoftRedText
                )
                Text(
                    text = "Unable to load data",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = SoftRedText
                )
            }
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = SoftRedText
            )
            if (onRetry != null) {
                OutlinedButton(
                    onClick = onRetry,
                    shape = TeamFlowButtonShape,
                    border = BorderStroke(1.dp, SoftRedText)
                ) {
                    Text("Retry", color = SoftRedText)
                }
            }
        }
    }
}

@Composable
fun MemberAvatarBadge(
    name: String,
    photoUrl: String? = null,
    size: Dp = 40.dp
) {
    val initials = name.trim()
        .split(Regex("\\s+"))
        .filter { it.isNotBlank() }
        .take(2)
        .joinToString("") { it.first().uppercaseChar().toString() }
        .ifBlank { "TF" }

    val pastelPool = listOf(SoftPeach, SoftPink, SoftLavender, SoftLimeContainer, SoftBlueContainer)
    val bgTint = pastelPool[kotlin.math.abs(name.hashCode()) % pastelPool.size]

    if (!photoUrl.isNullOrBlank()) {
        AsyncImage(
            model = photoUrl,
            contentDescription = "$name avatar",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .border(1.dp, SoftBorder, CircleShape)
        )
    } else {
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(bgTint)
                .border(1.dp, PureWhite, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = initials,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = PrimaryBlack
            )
        }
    }
}

@Composable
fun OverlappingAvatarGroup(
    names: List<String>,
    maxVisible: Int = 3,
    avatarSize: Dp = 28.dp
) {
    if (names.isEmpty()) return
    val visible = names.take(maxVisible)
    val remaining = (names.size - visible.size).coerceAtLeast(0)
    Row(verticalAlignment = Alignment.CenterVertically) {
        visible.forEachIndexed { idx, name ->
            Box(modifier = Modifier.offset(x = (-6 * idx).dp)) {
                MemberAvatarBadge(name = name, photoUrl = null, size = avatarSize)
            }
        }
        if (remaining > 0) {
            Box(
                modifier = Modifier
                    .offset(x = (-6 * visible.size).dp)
                    .size(avatarSize)
                    .clip(CircleShape)
                    .background(SoftBackground)
                    .border(1.dp, SoftBorder, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "+$remaining",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = PrimaryBlack
                )
            }
        }
    }
}

@Composable
fun ConfirmationDialog(
    title: String,
    message: String,
    confirmLabel: String,
    isDestructive: Boolean = false,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PureWhite,
        shape = RoundedCornerShape(20.dp),
        title = { Text(title, fontWeight = FontWeight.Bold, color = PrimaryBlack) },
        text = { Text(message, style = MaterialTheme.typography.bodyMedium, color = SecondaryText) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                shape = TeamFlowButtonShape,
                colors = if (isDestructive) {
                    ButtonDefaults.buttonColors(containerColor = SoftRedText, contentColor = PureWhite)
                } else {
                    ButtonDefaults.buttonColors(containerColor = PrimaryBlack, contentColor = PureWhite)
                },
                modifier = Modifier.testTag("confirmation_dialog_confirm")
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                shape = TeamFlowButtonShape,
                modifier = Modifier.testTag("confirmation_dialog_dismiss")
            ) {
                Text("Cancel", color = SecondaryText)
            }
        }
    )
}

@Composable
fun TaskPriorityBadge(
    result: PointsCalculator.EffectivePriorityResult,
    modifier: Modifier = Modifier
) {
    val (bg, fg) = when (result.priority) {
        TaskPriority.LOW -> SoftGrey to SoftGreyText
        TaskPriority.MEDIUM -> SoftBlueContainer to SoftBlueText
        TaskPriority.HIGH -> SoftOrangeContainer to SoftOrangeText
        TaskPriority.URGENT -> SoftRedContainer to SoftRedText
    }
    val text = if (result.escalated) {
        "${result.priority.label} • Auto"
    } else {
        result.priority.label
    }
    PillBadge(
        text = text,
        containerColor = bg,
        contentColor = fg,
        modifier = modifier
    )
}

@Composable
fun AccessWindowLockedBadge(modifier: Modifier = Modifier) {
    PillBadge(
        text = "Access Window Expired",
        containerColor = SoftRedContainer,
        contentColor = SoftRedText,
        modifier = modifier
    )
}

@Composable
fun DailyUpdateTimelinessBadge(
    timeliness: IstTime.DailyUpdateTimeliness,
    modifier: Modifier = Modifier
) {
    val (bg, fg) = when (timeliness) {
        IstTime.DailyUpdateTimeliness.SUBMITTED_ON_TIME -> SoftGreenContainer to SoftGreenText
        IstTime.DailyUpdateTimeliness.SUBMITTED_LATE -> SoftOrangeContainer to SoftOrangeText
        IstTime.DailyUpdateTimeliness.NOT_SUBMITTED -> SoftRedContainer to SoftRedText
    }
    PillBadge(
        text = timeliness.label,
        containerColor = bg,
        contentColor = fg,
        modifier = modifier
    )
}

@Composable
fun DailyUpdateApprovalBadge(
    status: DailyUpdateApprovalStatus,
    modifier: Modifier = Modifier
) {
    val (bg, fg) = when (status) {
        DailyUpdateApprovalStatus.PENDING -> SoftBlueContainer to SoftBlueText
        DailyUpdateApprovalStatus.APPROVED -> SoftGreenContainer to SoftGreenText
        DailyUpdateApprovalStatus.REJECTED -> SoftRedContainer to SoftRedText
    }
    PillBadge(
        text = status.label,
        containerColor = bg,
        contentColor = fg,
        modifier = modifier
    )
}

private val SoftLimeContainer = Color(0xFFE8F2BE)
