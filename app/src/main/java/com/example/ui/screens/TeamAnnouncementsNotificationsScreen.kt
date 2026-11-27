package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.MarkEmailRead
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AccountStatus
import com.example.data.model.Announcement
import com.example.data.model.AnnouncementPriority
import com.example.data.model.InvitationStatus
import com.example.data.model.MemberRole
import com.example.data.model.TeamInvitation
import com.example.data.model.TeamMember
import com.example.data.model.TeamNotification
import com.example.data.repository.GeneratedInvitationResult
import com.example.ui.components.AnnouncementDialog
import com.example.ui.components.AnnouncementPriorityBadge
import com.example.ui.components.ConfirmationDialog
import com.example.ui.components.InviteMemberDialog
import com.example.ui.components.MemberAvatarBadge
import com.example.ui.components.PastelHeroBrush
import com.example.ui.components.PillBadge
import com.example.ui.components.SectionHeader
import com.example.ui.components.TaskStatusBadge
import com.example.ui.components.TeamFlowButtonShape
import com.example.ui.components.TeamFlowCardShape
import com.example.ui.components.TeamFlowEmptyState
import com.example.ui.theme.AccentPurple
import com.example.ui.theme.PrimaryBlack
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SoftBackground
import com.example.ui.theme.SoftBlueContainer
import com.example.ui.theme.SoftBlueText
import com.example.ui.theme.SoftBorder
import com.example.ui.theme.SoftGreenContainer
import com.example.ui.theme.SoftGreenText
import com.example.ui.theme.SoftLavender
import com.example.ui.theme.SoftLavenderText
import com.example.ui.theme.SoftOrangeContainer
import com.example.ui.theme.SoftOrangeText
import com.example.ui.theme.SoftPeach
import com.example.ui.theme.SoftPink
import com.example.ui.theme.SoftPinkText
import com.example.ui.theme.SoftRedContainer
import com.example.ui.theme.SoftRedText
import com.example.ui.viewmodel.WorkspaceDataBundle
import com.example.util.InviteTokenHelper
import com.example.util.IstTime
import com.example.util.PointsCalculator

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TeamManagementScreen(
    bundle: WorkspaceDataBundle,
    currentUserId: String,
    appDownloadUrl: String = InviteTokenHelper.DEFAULT_APP_DOWNLOAD_URL,
    latestGeneratedInvite: GeneratedInvitationResult? = null,
    isBusy: Boolean = false,
    onSaveAppDownloadUrl: (String) -> Unit = {},
    onGenerateInvite: (name: String, email: String, role: MemberRole, expiresInDays: Long) -> Unit,
    onClearGeneratedInvite: () -> Unit = {},
    onResendInvitation: (TeamInvitation) -> Unit,
    onRevokeInvitation: (TeamInvitation) -> Unit,
    onDeleteInvitation: (TeamInvitation) -> Unit = {},
    onClearInvitationHistory: (List<TeamInvitation>) -> Unit = {},
    onToggleMemberStatus: (TeamMember, AccountStatus) -> Unit,
    onPermanentlyDeleteMember: (TeamMember) -> Unit = {},
    onUpdateMemberRole: (TeamMember, MemberRole) -> Unit = { _, _ -> },
    onTransferOwnership: (TeamMember) -> Unit = {},
    onNotifyMessage: (String) -> Unit = {}
) {
    if (!bundle.isAdmin) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(SoftBackground)
                .padding(16.dp)
        ) {
            TeamFlowEmptyState(
                title = "Admin Access Required",
                subtitle = "Only the workspace Owner or Admin can manage team members and invitations."
            )
        }
        return
    }

    val context = LocalContext.current
    var showInviteDialog by remember { mutableStateOf(false) }
    var inspectingMember by remember { mutableStateOf<TeamMember?>(null) }
    var confirmingStatusChange by remember { mutableStateOf<Pair<TeamMember, AccountStatus>?>(null) }
    var confirmingPermanentDelete by remember { mutableStateOf<TeamMember?>(null) }
    var confirmingRoleChange by remember { mutableStateOf<Pair<TeamMember, MemberRole>?>(null) }
    var confirmingOwnershipTransfer by remember { mutableStateOf<TeamMember?>(null) }
    var confirmingRevokeInvite by remember { mutableStateOf<TeamInvitation?>(null) }
    var confirmingDeleteInvite by remember { mutableStateOf<TeamInvitation?>(null) }
    var confirmingClearHistory by remember { mutableStateOf(false) }

    val activePendingCount = remember(bundle.invitations) {
        bundle.invitations.count { it.isActivePending() }
    }
    val historicalInviteCount = remember(bundle.invitations) {
        bundle.invitations.count { !it.isActivePending() }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(SoftBackground)
            .testTag("team_management_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            Card(
                shape = TeamFlowCardShape,
                colors = CardDefaults.cardColors(containerColor = PureWhite),
                border = BorderStroke(1.dp, SoftBorder),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier
                    .widthIn(max = 820.dp)
                    .fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(PastelHeroBrush)
                        .padding(18.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                "Team Directory (${bundle.members.size})",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = PrimaryBlack
                            )
                            Text(
                                "${bundle.members.count { it.parsedStatus == AccountStatus.ACTIVE }} active • $activePendingCount pending invites",
                                style = MaterialTheme.typography.bodySmall,
                                color = PrimaryBlack.copy(alpha = 0.78f)
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = {
                                onClearGeneratedInvite()
                                showInviteDialog = true
                            },
                            shape = TeamFlowButtonShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = PrimaryBlack,
                                contentColor = PureWhite
                            ),
                            modifier = Modifier.testTag("open_invite_member_button")
                        ) {
                            Icon(Icons.Outlined.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Invite")
                        }
                    }
                }
            }
        }

        items(bundle.members, key = { it.uid }) { member ->
            val perf = bundle.memberPerformance.firstOrNull { it.memberUid == member.uid }
            val effectiveRole = member.effectiveRole(bundle.team)
            val isOwnerMember = effectiveRole == MemberRole.OWNER
            val isAdminMember = effectiveRole == MemberRole.ADMIN
            val isActive = member.parsedStatus == AccountStatus.ACTIVE
            val canManageStatus = !isOwnerMember &&
                member.uid != currentUserId &&
                (bundle.isOwner || !effectiveRole.isPrivileged)
            val canOwnerChangeRole = bundle.isOwner && !isOwnerMember && member.uid != currentUserId && isActive

            val (roleBg, roleFg) = when (effectiveRole) {
                MemberRole.OWNER -> SoftPeach to SoftOrangeText
                MemberRole.ADMIN -> SoftLavender to SoftLavenderText
                MemberRole.MEMBER -> SoftBlueContainer to SoftBlueText
            }

            Card(
                shape = TeamFlowCardShape,
                colors = CardDefaults.cardColors(containerColor = PureWhite),
                border = BorderStroke(1.dp, SoftBorder),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier
                    .widthIn(max = 820.dp)
                    .fillMaxWidth()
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
                                Text(
                                    text = if (member.uid == currentUserId) "${member.displayName} (You)" else member.displayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = PrimaryBlack
                                )
                                Text(
                                    member.email,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SecondaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            PillBadge(
                                text = effectiveRole.label,
                                containerColor = roleBg,
                                contentColor = roleFg
                            )
                            PillBadge(
                                text = member.parsedStatus.label,
                                containerColor = if (isActive) SoftGreenContainer else SoftRedContainer,
                                contentColor = if (isActive) SoftGreenText else SoftRedText
                            )
                        }
                    }

                    if (perf != null) {
                        Text(
                            "Tasks: ${perf.approvedCount}/${perf.assignedCount} approved • ${perf.overdueCount} overdue • ${perf.dailyUpdatesCount} daily updates • ${"%.1f".format(perf.totalHoursLogged)}h • ${PointsCalculator.formatPoints(member.totalFinalizedPoints)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = SecondaryText
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedButton(
                            onClick = { inspectingMember = member },
                            shape = TeamFlowButtonShape,
                            border = BorderStroke(1.dp, SoftBorder),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = PrimaryBlack)
                        ) {
                            Text("Inspect")
                        }

                        if (canOwnerChangeRole) {
                            val nextRole = if (isAdminMember) MemberRole.MEMBER else MemberRole.ADMIN
                            OutlinedButton(
                                onClick = { confirmingRoleChange = member to nextRole },
                                shape = TeamFlowButtonShape,
                                border = BorderStroke(1.dp, SoftBorder),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = PrimaryBlack),
                                modifier = Modifier.testTag("change_role_${member.uid}")
                            ) {
                                Text(if (isAdminMember) "Make Member" else "Make Admin")
                            }
                            OutlinedButton(
                                onClick = { confirmingOwnershipTransfer = member },
                                shape = TeamFlowButtonShape,
                                border = BorderStroke(1.dp, SoftBorder),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = PrimaryBlack),
                                modifier = Modifier.testTag("transfer_owner_${member.uid}")
                            ) {
                                Icon(Icons.Outlined.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Transfer Owner")
                            }
                        }

                        if (canManageStatus) {
                            val nextStatus = if (isActive) AccountStatus.DEACTIVATED else AccountStatus.ACTIVE
                            OutlinedButton(
                                onClick = { confirmingStatusChange = member to nextStatus },
                                shape = TeamFlowButtonShape,
                                border = BorderStroke(1.dp, if (isActive) SoftRedText.copy(alpha = 0.45f) else SoftGreenText.copy(alpha = 0.45f)),
                                modifier = Modifier.testTag("toggle_member_status_${member.uid}")
                            ) {
                                Text(
                                    if (isActive) "Remove" else "Restore",
                                    color = if (isActive) SoftRedText else SoftGreenText
                                )
                            }
                            if (!isActive) {
                                OutlinedButton(
                                    onClick = { confirmingPermanentDelete = member },
                                    shape = TeamFlowButtonShape,
                                    border = BorderStroke(1.dp, SoftRedText),
                                    modifier = Modifier.testTag("permanent_delete_member_${member.uid}")
                                ) {
                                    Text("Permanent Delete", color = SoftRedText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier
                    .widthIn(max = 820.dp)
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SectionHeader(
                    title = "Invitation History (${bundle.invitations.size})",
                    subtitle = "$activePendingCount active pending • $historicalInviteCount historical",
                    modifier = Modifier.weight(1f)
                )
                if (historicalInviteCount > 0) {
                    OutlinedButton(
                        onClick = { confirmingClearHistory = true },
                        enabled = !isBusy,
                        shape = TeamFlowButtonShape,
                        border = BorderStroke(1.dp, SoftRedText.copy(alpha = 0.45f)),
                        modifier = Modifier.testTag("clear_invite_history_button")
                    ) {
                        Icon(Icons.Outlined.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp), tint = SoftRedText)
                        Spacer(Modifier.width(6.dp))
                        Text("Clear History", color = SoftRedText)
                    }
                }
            }
        }

        if (bundle.invitations.isEmpty()) {
            item {
                TeamFlowEmptyState(
                    title = "No Workspace Invitations Yet",
                    subtitle = "Tap Invite to generate a secure link for a new team member or admin.",
                    modifier = Modifier.widthIn(max = 820.dp)
                )
            }
        } else {
            items(bundle.invitations, key = { it.id }) { invite ->
                val effectiveStatus = invite.effectiveStatus()
                val isActivePending = invite.isActivePending()
                val inviteRole = invite.parsedRole

                val (statusBg, statusFg) = when (effectiveStatus) {
                    InvitationStatus.PENDING -> SoftOrangeContainer to SoftOrangeText
                    InvitationStatus.ACCEPTED -> SoftGreenContainer to SoftGreenText
                    InvitationStatus.DECLINED -> SoftRedContainer to SoftRedText
                    InvitationStatus.REVOKED -> SoftRedContainer to SoftRedText
                    InvitationStatus.EXPIRED -> SoftRedContainer to SoftRedText
                }

                Card(
                    shape = TeamFlowCardShape,
                    colors = CardDefaults.cardColors(containerColor = PureWhite),
                    border = BorderStroke(1.dp, SoftBorder),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier
                        .widthIn(max = 820.dp)
                        .fillMaxWidth()
                        .testTag("invite_history_card_${invite.id}")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = invite.invitedName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = PrimaryBlack
                                )
                                Text(
                                    text = invite.email,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SecondaryText
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                PillBadge(
                                    text = inviteRole.label,
                                    containerColor = if (inviteRole == MemberRole.ADMIN) SoftLavender else SoftBlueContainer,
                                    contentColor = if (inviteRole == MemberRole.ADMIN) SoftLavenderText else SoftBlueText
                                )
                                PillBadge(
                                    text = effectiveStatus.label,
                                    containerColor = statusBg,
                                    contentColor = statusFg
                                )
                                IconButton(
                                    onClick = { confirmingDeleteInvite = invite },
                                    modifier = Modifier.testTag("delete_invite_${invite.id}")
                                ) {
                                    Icon(
                                        Icons.Outlined.Delete,
                                        contentDescription = "Delete invitation entry",
                                        tint = SoftRedText
                                    )
                                }
                            }
                        }

                        Text(
                            text = "Workspace: ${invite.teamName.ifBlank { bundle.team.name }} • Invited by ${invite.invitedByName.ifBlank { "Workspace Leader" }}",
                            style = MaterialTheme.typography.labelSmall,
                            color = SecondaryText
                        )
                        Text(
                            text = buildString {
                                append("Created: ${IstTime.formatTimestamp(invite.createdAt)}")
                                if (invite.expiresAtMillis > 0L) {
                                    append(" • Expires: ${IstTime.formatMillisIst(invite.expiresAtMillis)}")
                                }
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = SoftLavenderText,
                            fontWeight = FontWeight.Medium
                        )

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (isActivePending && invite.inviteLink.isNotBlank()) {
                                val extractedToken = InviteTokenHelper.extractTokenFromInput(invite.inviteLink)
                                val clickableLink = if (!extractedToken.isNullOrBlank()) {
                                    InviteTokenHelper.buildWebLinkUrl(extractedToken, appDownloadUrl)
                                } else {
                                    invite.inviteLink
                                }
                                val emailSubject = InviteTokenHelper.buildInviteEmailSubject(
                                    invite.teamName.ifBlank { bundle.team.name }
                                )
                                val emailBody = InviteTokenHelper.buildInviteEmailBody(
                                    workspaceName = invite.teamName.ifBlank { bundle.team.name },
                                    invitedName = invite.invitedName,
                                    invitedEmail = invite.email,
                                    roleLabel = inviteRole.label,
                                    rawToken = extractedToken,
                                    fallbackInviteLink = invite.inviteLink,
                                    expiresAtLabel = if (invite.expiresAtMillis > 0L) {
                                        IstTime.formatMillisIst(invite.expiresAtMillis)
                                    } else null,
                                    appDownloadUrl = appDownloadUrl
                                )

                                OutlinedButton(
                                    onClick = {
                                        val opened = InviteTokenHelper.openGmailInviteComposer(
                                            context = context,
                                            recipientEmail = invite.email,
                                            subject = emailSubject,
                                            body = emailBody
                                        )
                                        if (!opened) {
                                            onNotifyMessage("No email app found on device; copy or share link instead.")
                                        }
                                    },
                                    shape = TeamFlowButtonShape,
                                    border = BorderStroke(1.dp, SoftBorder),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = PrimaryBlack),
                                    modifier = Modifier.testTag("gmail_history_invite_${invite.id}")
                                ) {
                                    Icon(Icons.Outlined.Email, contentDescription = null, modifier = Modifier.size(16.dp), tint = PrimaryBlack)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Gmail")
                                }
                                OutlinedButton(
                                    onClick = {
                                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                        clipboard?.setPrimaryClip(
                                            ClipData.newPlainText("TeamFlow Invitation Link", clickableLink)
                                        )
                                        onNotifyMessage("Invitation link copied")
                                    },
                                    shape = TeamFlowButtonShape,
                                    border = BorderStroke(1.dp, SoftBorder),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = PrimaryBlack),
                                    modifier = Modifier.testTag("copy_history_invite_${invite.id}")
                                ) {
                                    Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Copy Link")
                                }
                                OutlinedButton(
                                    onClick = {
                                        val intent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_EMAIL, arrayOf(invite.email))
                                            putExtra(Intent.EXTRA_SUBJECT, emailSubject)
                                            putExtra(Intent.EXTRA_TEXT, emailBody)
                                        }
                                        context.startActivity(Intent.createChooser(intent, "Share Invitation"))
                                    },
                                    shape = TeamFlowButtonShape,
                                    border = BorderStroke(1.dp, SoftBorder),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = PrimaryBlack),
                                    modifier = Modifier.testTag("share_history_invite_${invite.id}")
                                ) {
                                    Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Share")
                                }
                            }
                            if (isActivePending || effectiveStatus == InvitationStatus.EXPIRED) {
                                OutlinedButton(
                                    onClick = {
                                        onResendInvitation(invite)
                                        showInviteDialog = true
                                    },
                                    shape = TeamFlowButtonShape,
                                    border = BorderStroke(1.dp, SoftBorder),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = PrimaryBlack),
                                    modifier = Modifier.testTag("refresh_invite_${invite.id}")
                                ) {
                                    Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp), tint = PrimaryBlack)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Refresh Link")
                                }
                            }
                            if (isActivePending) {
                                OutlinedButton(
                                    onClick = { confirmingRevokeInvite = invite },
                                    shape = TeamFlowButtonShape,
                                    border = BorderStroke(1.dp, SoftRedText.copy(alpha = 0.45f)),
                                    modifier = Modifier.testTag("revoke_invite_${invite.id}")
                                ) {
                                    Icon(Icons.Outlined.Block, contentDescription = null, modifier = Modifier.size(16.dp), tint = SoftRedText)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Revoke", color = SoftRedText)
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
            workspaceName = bundle.team.name,
            isOwner = bundle.isOwner,
            appDownloadUrl = appDownloadUrl,
            generatedResult = latestGeneratedInvite,
            isBusy = isBusy,
            onDismiss = {
                onClearGeneratedInvite()
                showInviteDialog = false
            },
            onSaveAppDownloadUrl = onSaveAppDownloadUrl,
            onGenerateInvite = { name, email, role, days ->
                onGenerateInvite(name, email, role, days)
            },
            onResetGenerated = {
                onClearGeneratedInvite()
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
            message = "This action permanently removes ${member.displayName}'s TeamFlow workspace membership and associated eligible team-specific access. Their global Google authentication account will not be deleted. This action cannot be undone.",
            confirmLabel = "Permanently Delete",
            isDestructive = true,
            onConfirm = {
                onPermanentlyDeleteMember(member)
                confirmingPermanentDelete = null
            },
            onDismiss = { confirmingPermanentDelete = null }
        )
    }

    confirmingRoleChange?.let { (member, targetRole) ->
        ConfirmationDialog(
            title = "Change Role to ${targetRole.label}?",
            message = if (targetRole == MemberRole.ADMIN) {
                "${member.displayName} will gain workspace management, task approval, and member invitation permissions."
            } else {
                "${member.displayName} will switch to standard Member permissions."
            },
            confirmLabel = "Update Role",
            isDestructive = false,
            onConfirm = {
                onUpdateMemberRole(member, targetRole)
                confirmingRoleChange = null
            },
            onDismiss = { confirmingRoleChange = null }
        )
    }

    confirmingOwnershipTransfer?.let { member ->
        ConfirmationDialog(
            title = "Transfer Workspace Ownership?",
            message = "${member.displayName} will become the Owner of ${bundle.team.name}, and your role will change to Admin.",
            confirmLabel = "Transfer Ownership",
            isDestructive = true,
            onConfirm = {
                onTransferOwnership(member)
                confirmingOwnershipTransfer = null
            },
            onDismiss = { confirmingOwnershipTransfer = null }
        )
    }

    confirmingRevokeInvite?.let { invite ->
        ConfirmationDialog(
            title = "Revoke Pending Invitation?",
            message = "Revoking the invitation for ${invite.invitedName} (${invite.email}) immediately invalidates its invitation link.",
            confirmLabel = "Revoke",
            isDestructive = true,
            onConfirm = {
                onRevokeInvitation(invite)
                confirmingRevokeInvite = null
            },
            onDismiss = { confirmingRevokeInvite = null }
        )
    }

    confirmingDeleteInvite?.let { invite ->
        ConfirmationDialog(
            title = "Delete Invitation Record?",
            message = "Delete the invitation record for ${invite.invitedName} (${invite.email})? This removes only this invitation entry and never removes active workspace members.",
            confirmLabel = "Delete",
            isDestructive = true,
            onConfirm = {
                onDeleteInvitation(invite)
                confirmingDeleteInvite = null
            },
            onDismiss = { confirmingDeleteInvite = null }
        )
    }

    if (confirmingClearHistory) {
        ConfirmationDialog(
            title = "Clear Invitation History?",
            message = "Delete $historicalInviteCount completed, declined, revoked, and expired invitation record(s)? Active pending invitations ($activePendingCount) and all workspace members will be preserved.",
            confirmLabel = "Clear History",
            isDestructive = true,
            onConfirm = {
                onClearInvitationHistory(bundle.invitations)
                confirmingClearHistory = false
            },
            onDismiss = { confirmingClearHistory = false }
        )
    }

    inspectingMember?.let { member ->
        val memberTasks = bundle.tasks.filter { !it.archived && member.uid in it.assigneeUids }
        val memberUpdates = bundle.dailyUpdates.filter { it.memberUid == member.uid }
        AlertDialog(
            onDismissRequest = { inspectingMember = null },
            containerColor = PureWhite,
            shape = RoundedCornerShape(20.dp),
            title = { Text(member.displayName, fontWeight = FontWeight.Bold, color = PrimaryBlack) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "${member.effectiveRole(bundle.team).label} • ${member.email}",
                        style = MaterialTheme.typography.bodySmall,
                        color = SecondaryText
                    )
                    member.jobTitle?.let { Text("Title: $it", style = MaterialTheme.typography.bodySmall, color = PrimaryBlack) }
                    member.bio?.let { Text("Bio: $it", style = MaterialTheme.typography.bodySmall, color = PrimaryBlack) }
                    if (member.skills.isNotEmpty()) {
                        Text(
                            "Skills: ${member.skills.joinToString()}",
                            style = MaterialTheme.typography.bodySmall,
                            color = SoftLavenderText,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Text(
                        "Assigned Tasks (${memberTasks.size})",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = PrimaryBlack
                    )
                    memberTasks.take(6).forEach { task ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                task.title,
                                style = MaterialTheme.typography.bodySmall,
                                color = PrimaryBlack,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.width(8.dp))
                            TaskStatusBadge(task.parsedStatus)
                        }
                    }
                    Text(
                        "Recent Daily Updates (${memberUpdates.size})",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = PrimaryBlack
                    )
                    memberUpdates.take(4).forEach { upd ->
                        Text(
                            "${upd.date} (${upd.hoursWorked}h): ${upd.completedToday}",
                            style = MaterialTheme.typography.bodySmall,
                            color = SecondaryText,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { inspectingMember = null }, shape = TeamFlowButtonShape) {
                    Text("Close", color = PrimaryBlack, fontWeight = FontWeight.SemiBold)
                }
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
            .background(SoftBackground)
            .testTag("announcements_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (bundle.isAdmin) {
            item {
                Row(
                    modifier = Modifier
                        .widthIn(max = 820.dp)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SectionHeader(
                        title = "Team Announcements",
                        subtitle = "Pinned notices appear first",
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = { showCreateDialog = true },
                        shape = TeamFlowButtonShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PrimaryBlack,
                            contentColor = PureWhite
                        ),
                        modifier = Modifier.testTag("publish_announcement_button")
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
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
                    modifier = Modifier.widthIn(max = 820.dp)
                )
            }
        } else {
            items(bundle.announcements, key = { it.id }) { ann ->
                val isRead = currentUserId in ann.readByUids
                val isExpired = !ann.expiresAtDate.isNullOrBlank() && ann.expiresAtDate < today
                Card(
                    shape = TeamFlowCardShape,
                    colors = CardDefaults.cardColors(
                        containerColor = if (ann.pinned) SoftPeach.copy(alpha = 0.4f) else PureWhite
                    ),
                    border = BorderStroke(
                        1.dp,
                        if (ann.pinned) SoftPinkText.copy(alpha = 0.25f) else SoftBorder
                    ),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier
                        .widthIn(max = 820.dp)
                        .fillMaxWidth()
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
                                    Icon(
                                        Icons.Outlined.PushPin,
                                        contentDescription = "Pinned",
                                        tint = SoftPinkText,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Text(
                                    ann.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = PrimaryBlack
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            AnnouncementPriorityBadge(ann.parsedPriority)
                        }

                        Text(ann.content, style = MaterialTheme.typography.bodyMedium, color = PrimaryBlack)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "By ${ann.authorName} • ${IstTime.formatTimestamp(ann.createdAt)} • ${ann.readByUids.size} read",
                                style = MaterialTheme.typography.labelSmall,
                                color = SecondaryText
                            )
                            if (isExpired) {
                                PillBadge("Expired", SoftOrangeContainer, SoftOrangeText)
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (!isRead) {
                                OutlinedButton(
                                    onClick = { onMarkRead(ann) },
                                    shape = TeamFlowButtonShape,
                                    border = BorderStroke(1.dp, SoftBorder),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = PureWhite,
                                        contentColor = PrimaryBlack
                                    )
                                ) {
                                    Icon(Icons.Outlined.MarkEmailRead, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Mark Read")
                                }
                            }
                            if (bundle.isAdmin) {
                                OutlinedButton(
                                    onClick = { onTogglePin(ann) },
                                    shape = TeamFlowButtonShape,
                                    border = BorderStroke(1.dp, SoftBorder),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = PureWhite,
                                        contentColor = PrimaryBlack
                                    )
                                ) {
                                    Text(if (ann.pinned) "Unpin" else "Pin")
                                }
                                IconButton(onClick = { deletingId = ann.id }) {
                                    Icon(Icons.Outlined.Delete, contentDescription = "Delete announcement", tint = SoftRedText)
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
            .background(SoftBackground)
            .testTag("notifications_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            Row(
                modifier = Modifier
                    .widthIn(max = 820.dp)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SectionHeader(
                    title = "Notifications (${bundle.unreadNotificationCount} unread)",
                    subtitle = "Assignments, reviews, blockers & announcements",
                    modifier = Modifier.weight(1f)
                )
                if (bundle.unreadNotificationCount > 0) {
                    Spacer(Modifier.width(8.dp))
                    OutlinedButton(
                        onClick = onMarkAllRead,
                        shape = TeamFlowButtonShape,
                        border = BorderStroke(1.dp, SoftBorder),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = PureWhite,
                            contentColor = PrimaryBlack
                        ),
                        modifier = Modifier.testTag("mark_all_notifications_read")
                    ) {
                        Icon(Icons.Outlined.DoneAll, contentDescription = null, modifier = Modifier.size(16.dp))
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
                    modifier = Modifier.widthIn(max = 820.dp)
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
                    modifier = Modifier.widthIn(max = 820.dp)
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
        shape = TeamFlowCardShape,
        colors = CardDefaults.cardColors(
            containerColor = if (notification.read) PureWhite else SoftLavender.copy(alpha = 0.42f)
        ),
        border = BorderStroke(1.dp, if (notification.read) SoftBorder else AccentPurple.copy(alpha = 0.35f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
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
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(if (notification.read) SoftBackground else SoftPink),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (notification.targetType == "ANNOUNCEMENT") Icons.Outlined.Campaign else Icons.Outlined.Notifications,
                    contentDescription = notification.type,
                    tint = if (notification.read) SecondaryText else PrimaryBlack,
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
                                .background(AccentPurple)
                        )
                    }
                    Text(
                        notification.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = if (notification.read) FontWeight.Medium else FontWeight.Bold,
                        color = PrimaryBlack,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    notification.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = SecondaryText,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    "${notification.actorName} • ${IstTime.formatTimestamp(notification.createdAt)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = SecondaryText
                )
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Outlined.Delete, contentDescription = "Delete notification", tint = SoftRedText)
            }
        }
    }
}
