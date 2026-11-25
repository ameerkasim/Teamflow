package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.MarkEmailRead
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AccountStatus
import com.example.data.model.Announcement
import com.example.data.model.AnnouncementPriority
import com.example.data.model.MemberRole
import com.example.data.model.TeamInvitation
import com.example.data.model.TeamMember
import com.example.data.model.TeamNotification
import com.example.ui.components.AnnouncementDialog
import com.example.ui.components.AnnouncementPriorityBadge
import com.example.ui.components.ConfirmationDialog
import com.example.ui.components.InviteMemberDialog
import com.example.ui.components.MemberAvatarBadge
import com.example.ui.components.PillBadge
import com.example.ui.components.SectionHeader
import com.example.ui.components.TaskStatusBadge
import com.example.ui.components.TeamFlowEmptyState
import com.example.ui.theme.BorderSlate
import com.example.ui.theme.DangerContainer
import com.example.ui.theme.DangerRed
import com.example.ui.theme.ForestGreen
import com.example.ui.theme.ForestGreenContainer
import com.example.ui.theme.InfoContainer
import com.example.ui.theme.InfoBlue
import com.example.ui.theme.PremiumGoldContainer
import com.example.ui.theme.PremiumGoldDark
import com.example.ui.theme.SuccessContainer
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.WarningContainer
import com.example.ui.theme.WarningAmber
import com.example.ui.viewmodel.WorkspaceDataBundle
import com.example.util.IstTime
import com.example.util.PointsCalculator

@Composable
fun TeamManagementScreen(
    bundle: WorkspaceDataBundle,
    onInviteMember: (name: String, email: String) -> Unit,
    onResendInvitation: (TeamInvitation) -> Unit,
    onRevokeInvitation: (TeamInvitation) -> Unit,
    onToggleMemberStatus: (TeamMember, AccountStatus) -> Unit,
    onPermanentlyDeleteMember: (TeamMember) -> Unit = {}
) {
    if (!bundle.isAdmin) {
        TeamFlowEmptyState(
            title = "Admin Access Required",
            subtitle = "Only the workspace leader can manage team members and invitations.",
            modifier = Modifier.padding(16.dp)
        )
        return
    }

    var showInviteDialog by remember { mutableStateOf(false) }
    var inspectingMember by remember { mutableStateOf<TeamMember?>(null) }
    var confirmingStatusChange by remember { mutableStateOf<Pair<TeamMember, AccountStatus>?>(null) }
    var confirmingPermanentDelete by remember { mutableStateOf<TeamMember?>(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("team_management_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, BorderSlate),
                modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Team Directory (${bundle.members.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            "${bundle.members.count { it.parsedStatus == AccountStatus.ACTIVE }} active • ${bundle.invitations.count { it.status == "PENDING" }} pending invites",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Button(
                        onClick = { showInviteDialog = true },
                        modifier = Modifier.testTag("open_invite_member_button")
                    ) {
                        Icon(Icons.Rounded.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Invite")
                    }
                }
            }
        }

        items(bundle.members, key = { it.uid }) { member ->
            val perf = bundle.memberPerformance.firstOrNull { it.memberUid == member.uid }
            val isSelfAdmin = member.parsedRole == MemberRole.ADMIN
            val isActive = member.parsedStatus == AccountStatus.ACTIVE

            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, BorderSlate),
                modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            MemberAvatarBadge(name = member.displayName, photoUrl = member.photoUrl, size = 44.dp)
                            Column {
                                Text(member.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(
                                    member.email,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            PillBadge(
                                text = member.parsedRole.label,
                                containerColor = if (isSelfAdmin) PremiumGoldContainer else InfoContainer,
                                contentColor = if (isSelfAdmin) PremiumGoldDark else InfoBlue
                            )
                            PillBadge(
                                text = member.parsedStatus.label,
                                containerColor = if (isActive) SuccessContainer else DangerContainer,
                                contentColor = if (isActive) SuccessGreen else DangerRed
                            )
                        }
                    }

                    if (perf != null) {
                        Text(
                            "Tasks: ${perf.approvedCount}/${perf.assignedCount} approved • ${perf.overdueCount} overdue • ${perf.dailyUpdatesCount} daily updates • ${"%.1f".format(perf.totalHoursLogged)}h • ${PointsCalculator.formatPoints(member.totalFinalizedPoints)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { inspectingMember = member },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Inspect")
                        }
                        if (!isSelfAdmin) {
                            val nextStatus = if (isActive) AccountStatus.DEACTIVATED else AccountStatus.ACTIVE
                            OutlinedButton(
                                onClick = { confirmingStatusChange = member to nextStatus },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("toggle_member_status_${member.uid}")
                            ) {
                                Text(
                                    if (isActive) "Remove" else "Restore",
                                    color = if (isActive) DangerRed else SuccessGreen
                                )
                            }
                            if (!isActive) {
                                OutlinedButton(
                                    onClick = { confirmingPermanentDelete = member },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("permanent_delete_member_${member.uid}")
                                ) {
                                    Text("Permanent Delete", color = DangerRed, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
        }

        if (bundle.invitations.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "Workspace Invitations (${bundle.invitations.size})",
                    subtitle = "Track pending and historical invites",
                    modifier = Modifier.widthIn(max = 760.dp)
                )
            }
            items(bundle.invitations, key = { it.id }) { invite ->
                Card(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, BorderSlate),
                    modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(invite.invitedName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(invite.email, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                "Status: ${invite.status} • ${IstTime.formatTimestamp(invite.createdAt)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = ForestGreen
                            )
                        }
                        if (invite.status == "PENDING") {
                            Row {
                                IconButton(onClick = { onResendInvitation(invite) }) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh invitation", tint = ForestGreen)
                                }
                                IconButton(onClick = { onRevokeInvitation(invite) }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Revoke invitation", tint = DangerRed)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showInviteDialog) {
        InviteMemberDialog(
            onDismiss = { showInviteDialog = false },
            onInvite = { name, email ->
                onInviteMember(name, email)
                showInviteDialog = false
            }
        )
    }

    confirmingStatusChange?.let { (member, targetStatus) ->
        ConfirmationDialog(
            title = if (targetStatus == AccountStatus.DEACTIVATED) "Remove ${member.displayName}?" else "Restore ${member.displayName}?",
            message = if (targetStatus == AccountStatus.DEACTIVATED) {
                "Removed members are flagged deactivated and excluded from new task assignments."
            } else {
                "Restore active status so ${member.displayName} can receive new task assignments cleanly without duplicate records."
            },
            confirmLabel = if (targetStatus == AccountStatus.DEACTIVATED) "Remove" else "Restore",
            isDestructive = targetStatus == AccountStatus.DEACTIVATED,
            onConfirm = {
                onToggleMemberStatus(member, targetStatus)
                confirmingStatusChange = null
            },
            onDismiss = { confirmingStatusChange = null }
        )
    }

    confirmingPermanentDelete?.let { member ->
        ConfirmationDialog(
            title = "Permanently Delete Team Member?",
            message = "This action permanently removes the selected Member's TeamFlow workspace membership and associated eligible team-specific access. The person's global authentication account will not be deleted. This action cannot be undone.",
            confirmLabel = "Permanently Delete",
            isDestructive = true,
            onConfirm = {
                onPermanentlyDeleteMember(member)
                confirmingPermanentDelete = null
            },
            onDismiss = { confirmingPermanentDelete = null }
        )
    }

    inspectingMember?.let { member ->
        val memberTasks = bundle.tasks.filter { !it.archived && member.uid in it.assigneeUids }
        val memberUpdates = bundle.dailyUpdates.filter { it.memberUid == member.uid }
        AlertDialog(
            onDismissRequest = { inspectingMember = null },
            title = { Text(member.displayName, fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("${member.parsedRole.label} • ${member.email}", style = MaterialTheme.typography.bodySmall)
                    member.jobTitle?.let { Text("Title: $it", style = MaterialTheme.typography.bodySmall) }
                    member.bio?.let { Text("Bio: $it", style = MaterialTheme.typography.bodySmall) }
                    if (member.skills.isNotEmpty()) {
                        Text("Skills: ${member.skills.joinToString()}", style = MaterialTheme.typography.bodySmall, color = ForestGreen)
                    }
                    Text("Assigned Tasks (${memberTasks.size})", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    memberTasks.take(6).forEach { task ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(task.title, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            TaskStatusBadge(task.parsedStatus)
                        }
                    }
                    Text("Recent Daily Updates (${memberUpdates.size})", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    memberUpdates.take(4).forEach { upd ->
                        Text("${upd.date} (${upd.hoursWorked}h): ${upd.completedToday}", style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { inspectingMember = null }) { Text("Close") }
            }
        )
    }
}

@Composable
fun AnnouncementsScreen(
    bundle: WorkspaceDataBundle,
    currentUserId: String,
    onPublish: (title: String, content: String, priority: AnnouncementPriority, pinned: Boolean, expiresAtDate: String?) -> Unit,
    onTogglePin: (Announcement) -> Unit,
    onMarkRead: (Announcement) -> Unit,
    onDelete: (String) -> Unit
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var deletingId by remember { mutableStateOf<String?>(null) }
    val today = remember { IstTime.todayDate() }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("announcements_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (bundle.isAdmin) {
            item {
                Row(
                    modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SectionHeader(
                        title = "Team Announcements",
                        subtitle = "Pinned notices appear first",
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = { showCreateDialog = true },
                        modifier = Modifier.testTag("publish_announcement_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Publish")
                    }
                }
            }
        }

        if (bundle.announcements.isEmpty()) {
            item {
                TeamFlowEmptyState(
                    title = "No Announcements",
                    subtitle = "Important team updates, reminders, and policy changes will appear here.",
                    actionLabel = if (bundle.isAdmin) "Publish Announcement" else null,
                    onAction = if (bundle.isAdmin) { { showCreateDialog = true } } else null,
                    modifier = Modifier.widthIn(max = 760.dp)
                )
            }
        } else {
            items(bundle.announcements, key = { it.id }) { ann ->
                val isRead = currentUserId in ann.readByUids
                val isExpired = !ann.expiresAtDate.isNullOrBlank() && ann.expiresAtDate < today
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(
                        containerColor = if (ann.pinned) ForestGreenContainer.copy(alpha = 0.35f) else MaterialTheme.colorScheme.surface
                    ),
                    border = BorderStroke(1.dp, if (ann.pinned) ForestGreen.copy(alpha = 0.35f) else BorderSlate),
                    modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                if (ann.pinned) {
                                    Icon(Icons.Rounded.PushPin, contentDescription = "Pinned", tint = ForestGreen, modifier = Modifier.size(16.dp))
                                }
                                Text(ann.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            }
                            AnnouncementPriorityBadge(ann.parsedPriority)
                        }

                        Text(ann.content, style = MaterialTheme.typography.bodyMedium)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "By ${ann.authorName} • ${IstTime.formatTimestamp(ann.createdAt)} • ${ann.readByUids.size} read",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (isExpired) {
                                PillBadge("Expired", WarningContainer, WarningAmber)
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (!isRead) {
                                OutlinedButton(onClick = { onMarkRead(ann) }) {
                                    Icon(Icons.Rounded.MarkEmailRead, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Mark Read")
                                }
                            }
                            if (bundle.isAdmin) {
                                OutlinedButton(onClick = { onTogglePin(ann) }) {
                                    Text(if (ann.pinned) "Unpin" else "Pin")
                                }
                                IconButton(onClick = { deletingId = ann.id }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Delete announcement", tint = DangerRed)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        AnnouncementDialog(
            onDismiss = { showCreateDialog = false },
            onPublish = { title, content, priority, pinned, expires ->
                onPublish(title, content, priority, pinned, expires)
                showCreateDialog = false
            }
        )
    }

    deletingId?.let { id ->
        ConfirmationDialog(
            title = "Delete Announcement?",
            message = "This announcement will be removed for all workspace members.",
            confirmLabel = "Delete",
            isDestructive = true,
            onConfirm = {
                onDelete(id)
                deletingId = null
            },
            onDismiss = { deletingId = null }
        )
    }
}

@Composable
fun NotificationsScreen(
    bundle: WorkspaceDataBundle,
    onMarkRead: (String) -> Unit,
    onMarkAllRead: () -> Unit,
    onDeleteNotification: (String) -> Unit,
    onOpenTarget: (targetType: String, targetId: String) -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("notifications_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            Row(
                modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SectionHeader(
                    title = "Notifications (${bundle.unreadNotificationCount} unread)",
                    subtitle = "Assignments, reviews, blockers & announcements",
                    modifier = Modifier.weight(1f)
                )
                if (bundle.unreadNotificationCount > 0) {
                    OutlinedButton(
                        onClick = onMarkAllRead,
                        modifier = Modifier.testTag("mark_all_notifications_read")
                    ) {
                        Icon(Icons.Rounded.DoneAll, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Mark All Read")
                    }
                }
            }
        }

        if (bundle.notifications.isEmpty()) {
            item {
                TeamFlowEmptyState(
                    title = "No Notifications",
                    subtitle = "You're all caught up on workspace tasks and approvals.",
                    modifier = Modifier.widthIn(max = 760.dp)
                )
            }
        } else {
            items(bundle.notifications, key = { it.id }) { notif ->
                NotificationCard(
                    notification = notif,
                    onOpen = {
                        if (!notif.read) onMarkRead(notif.id)
                        if (notif.targetId.isNotBlank()) {
                            onOpenTarget(notif.targetType, notif.targetId)
                        }
                    },
                    onDelete = { onDeleteNotification(notif.id) },
                    modifier = Modifier.widthIn(max = 760.dp)
                )
            }
        }
    }
}

@Composable
private fun NotificationCard(
    notification: TeamNotification,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        onClick = onOpen,
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = if (notification.read) MaterialTheme.colorScheme.surface else ForestGreenContainer.copy(alpha = 0.45f)
        ),
        border = BorderStroke(1.dp, if (notification.read) BorderSlate else ForestGreen.copy(alpha = 0.35f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("notification_card_${notification.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(if (notification.read) BorderSlate.copy(alpha = 0.4f) else ForestGreenContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (notification.targetType == "ANNOUNCEMENT") Icons.Rounded.Campaign else Icons.Rounded.Notifications,
                    contentDescription = notification.type,
                    tint = ForestGreen,
                    modifier = Modifier.size(18.dp)
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (!notification.read) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(ForestGreen)
                        )
                    }
                    Text(
                        notification.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = if (notification.read) FontWeight.Medium else FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    notification.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    "${notification.actorName} • ${IstTime.formatTimestamp(notification.createdAt)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Rounded.Delete, contentDescription = "Delete notification", tint = DangerRed)
            }
        }
    }
}
