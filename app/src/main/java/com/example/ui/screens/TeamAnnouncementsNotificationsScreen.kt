package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.HourglassEmpty
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.MarkEmailRead
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
import com.example.data.model.JoinRequestStatus
import com.example.data.model.MemberRole
import com.example.data.model.TeamInvitation
import com.example.data.model.TeamMember
import com.example.data.model.TeamNotification
import com.example.data.model.WorkspaceJoinRequest
import com.example.data.repository.GeneratedInvitationResult
import com.example.ui.components.AnnouncementDialog
import com.example.ui.components.AnnouncementPriorityBadge
import com.example.ui.components.ConfirmationDialog
import com.example.ui.components.InspectMemberPortfolioDialog
import com.example.ui.components.InviteMemberDialog
import com.example.ui.components.JoinRequestItemCard
import com.example.ui.components.JoinRequestsExportCsvDialog
import com.example.ui.components.JoinRequestsExportSectionCard
import com.example.ui.components.JoinRequestsStatusVisualizerCard
import com.example.ui.components.LegacyInvitationHistoryCard
import com.example.ui.components.LegacyInvitationHistoryHeader
import com.example.ui.components.MemberAvatarBadge
import com.example.ui.components.PastelHeroBrush
import com.example.ui.components.PillBadge
import com.example.ui.components.SectionHeader
import com.example.ui.components.ShareableWorkspaceInviteCard
import com.example.ui.components.TeamFlowButtonShape
import com.example.ui.components.TeamFlowCardShape
import com.example.ui.components.TeamFlowEmptyState
import com.example.ui.components.WorkspaceInviteQrDialog
import com.example.ui.components.WorkspaceMemberCard
import com.example.ui.theme.AccentPurple
import com.example.ui.theme.PrimaryBlack
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SoftBackground
import com.example.ui.theme.SoftBorder
import com.example.ui.theme.SoftLavender
import com.example.ui.theme.SoftOrangeContainer
import com.example.ui.theme.SoftOrangeText
import com.example.ui.theme.SoftPeach
import com.example.ui.theme.SoftPink
import com.example.ui.theme.SoftPinkText
import com.example.ui.theme.SoftRedText
import com.example.ui.viewmodel.WorkspaceDataBundle
import com.example.util.InviteTokenHelper
import com.example.util.IstTime
import com.example.util.JoinRequestsCsvExporter

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TeamManagementScreen(
    bundle: WorkspaceDataBundle,
    currentUserId: String,
    appDownloadUrl: String = InviteTokenHelper.DEFAULT_APP_DOWNLOAD_URL,
    latestGeneratedInvite: GeneratedInvitationResult? = null,
    isBusy: Boolean = false,
    selectedTabOverride: Int? = null,
    onTabSelected: (Int) -> Unit = {},
    onSaveAppDownloadUrl: (String) -> Unit = {},
    @Suppress("UNUSED_PARAMETER") onGenerateInvite: (name: String, email: String, role: MemberRole, expiresInDays: Long) -> Unit = { _, _, _, _ -> },
    onClearGeneratedInvite: () -> Unit = {},
    onGenerateShareableLink: (expiresInDays: Long) -> Unit = {},
    onRevokeShareableLink: (tokenHash: String) -> Unit = {},
    onApproveJoinRequest: (WorkspaceJoinRequest) -> Unit = {},
    onRejectJoinRequest: (WorkspaceJoinRequest, String?) -> Unit = { _, _ -> },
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
                subtitle = "Only the workspace Owner or Admin can manage team members, invitation links, and join requests."
            )
        }
        return
    }

    val context = LocalContext.current
    var internalSelectedTab by rememberSaveable(bundle.team.id) { mutableIntStateOf(selectedTabOverride ?: 0) }
    val selectedTab = selectedTabOverride ?: internalSelectedTab
    val setSelectedTab: (Int) -> Unit = { tab ->
        internalSelectedTab = tab
        onTabSelected(tab)
    }
    var joinRequestStatusFilter by rememberSaveable(bundle.team.id) { mutableStateOf<JoinRequestStatus?>(null) }
    var showInviteDialog by remember { mutableStateOf(false) }
    var showQrCodeDialog by remember { mutableStateOf(false) }
    var showCsvExportDialog by remember { mutableStateOf(false) }
    var pendingCsvContentForSave by remember { mutableStateOf("") }
    var inspectingMember by remember { mutableStateOf<TeamMember?>(null) }
    var confirmingStatusChange by remember { mutableStateOf<Pair<TeamMember, AccountStatus>?>(null) }
    var confirmingPermanentDelete by remember { mutableStateOf<TeamMember?>(null) }
    var confirmingRoleChange by remember { mutableStateOf<Pair<TeamMember, MemberRole>?>(null) }
    var confirmingOwnershipTransfer by remember { mutableStateOf<TeamMember?>(null) }
    var confirmingRevokeInvite by remember { mutableStateOf<TeamInvitation?>(null) }
    var confirmingRevokeShareableTokenHash by remember { mutableStateOf<String?>(null) }
    var confirmingDeleteInvite by remember { mutableStateOf<TeamInvitation?>(null) }
    var confirmingClearHistory by remember { mutableStateOf(false) }

    val csvCreateDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            val res = JoinRequestsCsvExporter.writeCsvToUri(
                context = context,
                uri = uri,
                csvContent = pendingCsvContentForSave
            )
            if (res.isSuccess) {
                onNotifyMessage("Join requests CSV exported successfully")
            } else {
                onNotifyMessage(
                    res.exceptionOrNull()?.localizedMessage ?: "Failed to save join requests CSV"
                )
            }
        }
    }

    val shareableDocId = "shareable_${bundle.team.id}"
    val activeShareableInvite = remember(bundle.invitations, shareableDocId) {
        bundle.invitations.firstOrNull {
            (it.id == shareableDocId || it.email.isBlank()) && it.isActivePending()
        }
    }
    val activeShareableUrl = remember(latestGeneratedInvite, activeShareableInvite, appDownloadUrl) {
        when {
            latestGeneratedInvite != null && latestGeneratedInvite.invitation.teamId == bundle.team.id ->
                InviteTokenHelper.buildWebLinkUrl(latestGeneratedInvite.rawToken, appDownloadUrl)
            activeShareableInvite != null && activeShareableInvite.isActivePending() -> {
                val extracted = InviteTokenHelper.extractTokenFromInput(activeShareableInvite.inviteLink)
                if (!extracted.isNullOrBlank()) {
                    InviteTokenHelper.buildWebLinkUrl(extracted, appDownloadUrl)
                } else {
                    activeShareableInvite.inviteLink.takeIf { it.isNotBlank() }
                }
            }
            else -> null
        }
    }
    val activeShareableTokenHash = latestGeneratedInvite?.takeIf { it.invitation.teamId == bundle.team.id }?.invitation?.tokenHash
        ?: activeShareableInvite?.takeIf { it.isActivePending() }?.tokenHash
    val activeShareableExpiresAtMillis = latestGeneratedInvite?.takeIf { it.invitation.teamId == bundle.team.id }?.invitation?.expiresAtMillis
        ?: activeShareableInvite?.takeIf { it.isActivePending() }?.expiresAtMillis
        ?: 0L

    val legacyInvitations = remember(bundle.invitations, shareableDocId) {
        bundle.invitations.filter { it.id != shareableDocId && it.email.isNotBlank() }
    }
    val activePendingCount = remember(legacyInvitations) {
        legacyInvitations.count { it.isActivePending() }
    }
    val historicalInviteCount = remember(legacyInvitations) {
        legacyInvitations.count { !it.isActivePending() }
    }
    val sortedJoinRequests = remember(bundle.joinRequests) {
        bundle.joinRequests.sortedWith(
            compareBy<WorkspaceJoinRequest>(
                {
                    when (it.parsedStatus) {
                        JoinRequestStatus.PENDING -> 0
                        JoinRequestStatus.ACCEPTED -> 1
                        JoinRequestStatus.REJECTED -> 2
                    }
                },
                { -it.requestedAtMillis }
            )
        )
    }
    val filteredJoinRequests = remember(sortedJoinRequests, joinRequestStatusFilter) {
        if (joinRequestStatusFilter == null) {
            sortedJoinRequests
        } else {
            sortedJoinRequests.filter { it.parsedStatus == joinRequestStatusFilter }
        }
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
                                "${bundle.members.count { it.parsedStatus == AccountStatus.ACTIVE }} active • ${bundle.pendingJoinRequestsCount} pending join requests",
                                style = MaterialTheme.typography.bodySmall,
                                color = PrimaryBlack.copy(alpha = 0.78f)
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = { showInviteDialog = true },
                            shape = TeamFlowButtonShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = PrimaryBlack,
                                contentColor = PureWhite
                            ),
                            modifier = Modifier.testTag("open_invite_member_button")
                        ) {
                            Icon(Icons.Outlined.Link, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (activeShareableUrl == null) "Generate Link" else "Invite Link")
                        }
                    }
                }
            }
        }

        // Section switcher between Team Members & Join Requests (Waiting List)
        item {
            Row(
                modifier = Modifier
                    .widthIn(max = 820.dp)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilterChip(
                    selected = selectedTab == 0,
                    onClick = { setSelectedTab(0) },
                    label = {
                        Text(
                            text = "Team Members (${bundle.members.size})",
                            fontWeight = if (selectedTab == 0) FontWeight.Bold else FontWeight.Medium
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = PrimaryBlack,
                        selectedLabelColor = PureWhite,
                        containerColor = PureWhite,
                        labelColor = PrimaryBlack
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = selectedTab == 0,
                        borderColor = SoftBorder
                    ),
                    modifier = Modifier.testTag("team_members_tab")
                )

                FilterChip(
                    selected = selectedTab == 1,
                    onClick = { setSelectedTab(1) },
                    label = {
                        val badgeSuffix = if (bundle.pendingJoinRequestsCount > 0) {
                            " • ${bundle.pendingJoinRequestsCount} Pending"
                        } else {
                            " (${bundle.joinRequests.size})"
                        }
                        Text(
                            text = "Join Requests$badgeSuffix",
                            fontWeight = if (selectedTab == 1) FontWeight.Bold else FontWeight.Medium
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = PrimaryBlack,
                        selectedLabelColor = PureWhite,
                        containerColor = if (bundle.pendingJoinRequestsCount > 0) SoftOrangeContainer else PureWhite,
                        labelColor = if (bundle.pendingJoinRequestsCount > 0) SoftOrangeText else PrimaryBlack
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = selectedTab == 1,
                        borderColor = if (bundle.pendingJoinRequestsCount > 0 && selectedTab != 1) SoftOrangeText.copy(alpha = 0.35f) else SoftBorder
                    ),
                    modifier = Modifier.testTag("join_requests_tab")
                )
            }
        }

        // Shareable Workspace Invitation URL Card (Admin generates without entering any email address)
        item {
            ShareableWorkspaceInviteCard(
                workspaceName = bundle.team.name,
                activeShareableUrl = activeShareableUrl,
                activeShareableTokenHash = activeShareableTokenHash,
                activeShareableExpiresAtMillis = activeShareableExpiresAtMillis,
                isBusy = isBusy,
                onGenerateShareableLink = onGenerateShareableLink,
                onShowQrCode = { showQrCodeDialog = true },
                onRequestRevokeShareableLink = { tokenHash -> confirmingRevokeShareableTokenHash = tokenHash },
                onNotifyMessage = onNotifyMessage
            )
        }

        if (selectedTab == 1) {
            item {
                JoinRequestsStatusVisualizerCard(
                    joinRequests = sortedJoinRequests,
                    title = "Join Requests & Waiting List",
                    selectedFilter = joinRequestStatusFilter,
                    onSelectFilter = { joinRequestStatusFilter = it },
                    modifier = Modifier
                        .widthIn(max = 820.dp)
                        .testTag("team_join_requests_status_visualizer")
                )
            }

            item {
                JoinRequestsExportSectionCard(
                    sortedJoinRequests = sortedJoinRequests,
                    onOpenExportDialog = { showCsvExportDialog = true }
                )
            }

            if (filteredJoinRequests.isEmpty()) {
                item {
                    val filterLabel = joinRequestStatusFilter?.label?.lowercase()
                    TeamFlowEmptyState(
                        title = if (filterLabel == null) "No Join Requests Yet" else "No ${joinRequestStatusFilter?.label} Requests",
                        subtitle = if (filterLabel == null) {
                            "Share your workspace invitation link or QR code above. Applicants who sign in and request to join will appear here for Admin approval."
                        } else {
                            "There are currently no $filterLabel join requests for ${bundle.team.name}."
                        },
                        modifier = Modifier.widthIn(max = 820.dp)
                    )
                }
            } else {
                items(filteredJoinRequests, key = { it.id }) { req ->
                    JoinRequestItemCard(
                        req = req,
                        defaultWorkspaceName = bundle.team.name,
                        isBusy = isBusy,
                        allowReviewActions = bundle.isAdmin,
                        onApprove = { onApproveJoinRequest(req) },
                        onReject = { onRejectJoinRequest(req, null) }
                    )
                }
            }
        } else {
            items(bundle.members, key = { it.uid }) { member ->
                WorkspaceMemberCard(
                    member = member,
                    bundle = bundle,
                    currentUserId = currentUserId,
                    allowAdminActions = true,
                    onInspect = { inspectingMember = member },
                    onRequestRoleChange = { nextRole -> confirmingRoleChange = member to nextRole },
                    onRequestOwnershipTransfer = { confirmingOwnershipTransfer = member },
                    onRequestStatusChange = { nextStatus -> confirmingStatusChange = member to nextStatus },
                    onRequestPermanentDelete = { confirmingPermanentDelete = member }
                )
            }

            if (legacyInvitations.isNotEmpty()) {
                item {
                    LegacyInvitationHistoryHeader(
                        totalCount = legacyInvitations.size,
                        activePendingCount = activePendingCount,
                        historicalInviteCount = historicalInviteCount,
                        isBusy = isBusy,
                        onClearHistory = { confirmingClearHistory = true }
                    )
                }

                items(legacyInvitations, key = { it.id }) { invite ->
                    LegacyInvitationHistoryCard(
                        invite = invite,
                        defaultWorkspaceName = bundle.team.name,
                        appDownloadUrl = appDownloadUrl,
                        onRequestDelete = { confirmingDeleteInvite = invite },
                        onRefreshLink = {
                            onResendInvitation(invite)
                            showInviteDialog = true
                        },
                        onRequestRevoke = { confirmingRevokeInvite = invite },
                        onNotifyMessage = onNotifyMessage
                    )
                }
            }
        }
    }

    if (showQrCodeDialog && activeShareableUrl != null) {
        WorkspaceInviteQrDialog(
            workspaceName = bundle.team.name,
            inviteUrl = activeShareableUrl,
            expiresAtMillis = activeShareableExpiresAtMillis,
            onDismiss = { showQrCodeDialog = false },
            onNotifyMessage = onNotifyMessage
        )
    }

    if (showCsvExportDialog) {
        JoinRequestsExportCsvDialog(
            workspaceName = bundle.team.name,
            sortedJoinRequests = sortedJoinRequests,
            filteredJoinRequests = filteredJoinRequests,
            joinRequestStatusFilter = joinRequestStatusFilter,
            onDismiss = { showCsvExportDialog = false },
            onSaveCsvRequested = { csvContent, fileName ->
                pendingCsvContentForSave = csvContent
                csvCreateDocumentLauncher.launch(fileName)
            },
            onNotifyMessage = onNotifyMessage
        )
    }

    if (showInviteDialog) {
        InviteMemberDialog(
            workspaceName = bundle.team.name,
            isOwner = bundle.isOwner,
            appDownloadUrl = appDownloadUrl,
            generatedResult = latestGeneratedInvite,
            activeShareableInvitation = activeShareableInvite,
            isBusy = isBusy,
            onDismiss = { showInviteDialog = false },
            onSaveAppDownloadUrl = onSaveAppDownloadUrl,
            onGenerateInvite = onGenerateInvite,
            onGenerateShareableLink = onGenerateShareableLink,
            onRevokeShareableLink = onRevokeShareableLink,
            onResetGenerated = onClearGeneratedInvite
        )
    }

    confirmingRevokeShareableTokenHash?.let { tokenHash ->
        ConfirmationDialog(
            title = "Revoke Workspace Invitation Link?",
            message = "Anyone who opens the current link will no longer be able to submit new join requests. You can generate a new link anytime.",
            confirmLabel = "Revoke Link",
            isDestructive = true,
            onConfirm = {
                onRevokeShareableLink(tokenHash)
                onClearGeneratedInvite()
                confirmingRevokeShareableTokenHash = null
            },
            onDismiss = { confirmingRevokeShareableTokenHash = null }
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
            message = "This action permanently removes ${member.displayName}'s ISSAC TEAM TASK MANAGEMENT workspace membership and associated eligible team-specific access. Their global Google authentication account will not be deleted. This action cannot be undone.",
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
                onClearInvitationHistory(legacyInvitations)
                confirmingClearHistory = false
            },
            onDismiss = { confirmingClearHistory = false }
        )
    }

    inspectingMember?.let { member ->
        InspectMemberPortfolioDialog(
            member = member,
            bundle = bundle,
            onDismiss = { inspectingMember = null }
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
