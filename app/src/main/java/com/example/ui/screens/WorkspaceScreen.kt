package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddBusiness
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Apartment
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AccountStatus
import com.example.data.model.JoinRequestStatus
import com.example.data.model.MemberRole
import com.example.data.model.TaskAttachment
import com.example.data.model.Team
import com.example.data.model.TeamInvitation
import com.example.data.model.TeamMember
import com.example.data.model.WorkspaceJoinRequest
import com.example.data.model.WorkspaceSharedFile
import com.example.data.model.WorkspaceType
import com.example.data.repository.GeneratedInvitationResult
import com.example.ui.components.AttachmentPreviewDialog
import com.example.ui.components.ConfirmationDialog
import com.example.ui.components.InspectMemberPortfolioDialog
import com.example.ui.components.InviteMemberDialog
import com.example.ui.components.JoinRequestItemCard
import com.example.ui.components.JoinRequestsActivityLogCard
import com.example.ui.components.JoinRequestsStatusVisualizerCard
import com.example.ui.components.LegacyInvitationHistoryCard
import com.example.ui.components.LegacyInvitationHistoryHeader
import com.example.ui.components.PastelHeroBrush
import com.example.ui.components.PillBadge
import com.example.ui.components.PreviewableFile
import com.example.ui.components.SectionHeader
import com.example.ui.components.ShareableWorkspaceInviteCard
import com.example.ui.components.TeamFlowButtonShape
import com.example.ui.components.TeamFlowCardShape
import com.example.ui.components.TeamFlowEmptyState
import com.example.ui.components.WorkspaceInviteQrDialog
import com.example.ui.components.WorkspaceMemberCard
import com.example.ui.components.WorkspaceTypeBadge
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
import com.example.ui.theme.SoftRedText
import com.example.ui.viewmodel.WorkspaceDataBundle
import com.example.util.AttachmentHelper
import com.example.util.InviteTokenHelper
import com.example.util.IstTime
import com.example.util.PreparedAttachment

@Composable
fun WorkspaceScreen(
    bundle: WorkspaceDataBundle,
    currentUserId: String,
    teams: List<Team>,
    pendingInvites: List<Team>,
    appDownloadUrl: String = InviteTokenHelper.DEFAULT_APP_DOWNLOAD_URL,
    latestGeneratedInvite: GeneratedInvitationResult? = null,
    isBusy: Boolean = false,
    initialTab: Int = 0,
    onSelectTeam: (String) -> Unit = {},
    onAcceptInvite: (Team) -> Unit = {},
    onCreateWorkspace: (name: String, description: String?, weeklyTargetHours: Long, workspaceType: WorkspaceType) -> Unit = { _, _, _, _ -> },
    onJoinByToken: (String) -> Unit = {},
    onUpdateTeamSettings: (
        team: Team,
        name: String,
        description: String?,
        timezone: String,
        weeklyTargetHours: Long,
        allowSelfRevision: Boolean,
        workspaceType: WorkspaceType
    ) -> Unit = { _, _, _, _, _, _, _ -> },
    onDeleteWorkspace: (Team) -> Unit = {},
    onUploadSharedFile: (PreparedAttachment, String?) -> Unit = { _, _ -> },
    onDeleteSharedFile: (WorkspaceSharedFile) -> Unit = {},
    onSaveAppDownloadUrl: (String) -> Unit = {},
    onGenerateInvite: (name: String, email: String, role: MemberRole, expiresInDays: Long) -> Unit = { _, _, _, _ -> },
    onClearGeneratedInvite: () -> Unit = {},
    onGenerateShareableLink: (expiresInDays: Long) -> Unit = {},
    onRevokeShareableLink: (tokenHash: String) -> Unit = {},
    onApproveJoinRequest: (WorkspaceJoinRequest) -> Unit = {},
    onRejectJoinRequest: (WorkspaceJoinRequest, String?) -> Unit = { _, _ -> },
    onResendInvitation: (TeamInvitation) -> Unit = {},
    onRevokeInvitation: (TeamInvitation) -> Unit = {},
    onDeleteInvitation: (TeamInvitation) -> Unit = {},
    onClearInvitationHistory: (List<TeamInvitation>) -> Unit = {},
    onToggleMemberStatus: (TeamMember, AccountStatus) -> Unit = { _, _ -> },
    onPermanentlyDeleteMember: (TeamMember) -> Unit = {},
    onUpdateMemberRole: (TeamMember, MemberRole) -> Unit = { _, _ -> },
    onTransferOwnership: (TeamMember) -> Unit = {},
    onNotifyMessage: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val team = bundle.team
    var selectedTab by rememberSaveable(team.id, bundle.isAdmin) {
        val mappedInitial = if (bundle.isAdmin && initialTab >= 2) initialTab + 1 else initialTab
        mutableIntStateOf(if (bundle.isAdmin) mappedInitial.coerceIn(0, 4) else initialTab.coerceIn(0, 2))
    }
    if (!bundle.isAdmin && selectedTab > 2) {
        selectedTab = 0
    }

    var joinRequestStatusFilter by rememberSaveable(team.id) { mutableStateOf<JoinRequestStatus?>(null) }
    var showCreateWorkspaceDialog by remember { mutableStateOf(false) }
    var showJoinByLinkDialog by remember { mutableStateOf(false) }
    var showAuditLogsDialog by remember { mutableStateOf(false) }
    var showInviteDialog by remember { mutableStateOf(false) }
    var showQrCodeDialog by remember { mutableStateOf(false) }
    var previewingSharedFile by remember { mutableStateOf<PreviewableFile?>(null) }
    var confirmingDeleteSharedFile by remember { mutableStateOf<WorkspaceSharedFile?>(null) }

    var inspectingMember by remember { mutableStateOf<TeamMember?>(null) }
    var confirmingStatusChange by remember { mutableStateOf<Pair<TeamMember, AccountStatus>?>(null) }
    var confirmingPermanentDelete by remember { mutableStateOf<TeamMember?>(null) }
    var confirmingRoleChange by remember { mutableStateOf<Pair<TeamMember, MemberRole>?>(null) }
    var confirmingOwnershipTransfer by remember { mutableStateOf<TeamMember?>(null) }
    var confirmingRevokeInvite by remember { mutableStateOf<TeamInvitation?>(null) }
    var confirmingRevokeShareableTokenHash by remember { mutableStateOf<String?>(null) }
    var confirmingDeleteInvite by remember { mutableStateOf<TeamInvitation?>(null) }
    var confirmingClearHistory by remember { mutableStateOf(false) }
    var confirmingDeleteWorkspace by rememberSaveable(team.id) { mutableStateOf(false) }

    val sharedFilePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            var uploadedCount = 0
            uris.take(5).forEach { uri ->
                AttachmentHelper.prepareFromUri(context, uri)
                    .onSuccess { prepared ->
                        onUploadSharedFile(prepared, null)
                        uploadedCount += 1
                    }
                    .onFailure { err ->
                        onNotifyMessage(err.localizedMessage ?: "Unsupported file selected")
                    }
            }
            if (uploadedCount > 0) {
                onNotifyMessage("Uploading $uploadedCount shared file(s)…")
            }
        }
    }

    val shareableDocId = "shareable_${team.id}"
    val activeShareableInvite = remember(bundle.invitations, shareableDocId) {
        bundle.invitations.firstOrNull { (it.id == shareableDocId || it.email.isBlank()) && it.isActivePending() }
    }
    val activeShareableUrl = remember(latestGeneratedInvite, activeShareableInvite, appDownloadUrl) {
        when {
            latestGeneratedInvite != null && latestGeneratedInvite.invitation.teamId == team.id ->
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
    val activeShareableTokenHash = latestGeneratedInvite?.takeIf { it.invitation.teamId == team.id }?.invitation?.tokenHash
        ?: activeShareableInvite?.takeIf { it.isActivePending() }?.tokenHash
    val activeShareableExpiresAtMillis = latestGeneratedInvite?.takeIf { it.invitation.teamId == team.id }?.invitation?.expiresAtMillis
        ?: activeShareableInvite?.takeIf { it.isActivePending() }?.expiresAtMillis
        ?: 0L

    val legacyInvitations = remember(bundle.invitations, shareableDocId) {
        bundle.invitations.filter { it.id != shareableDocId && it.email.isNotBlank() }
    }
    val activePendingCount = remember(legacyInvitations) { legacyInvitations.count { it.isActivePending() } }
    val historicalInviteCount = remember(legacyInvitations) { legacyInvitations.count { !it.isActivePending() } }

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
        if (joinRequestStatusFilter == null) sortedJoinRequests
        else sortedJoinRequests.filter { it.parsedStatus == joinRequestStatusFilter }
    }

    val ownerMember = remember(bundle.members, team.effectiveOwnerUid) {
        bundle.members.firstOrNull { it.uid == team.effectiveOwnerUid }
    }
    val adminMembers = remember(bundle.members, team) {
        bundle.members.filter { it.effectiveRole(team) == MemberRole.ADMIN && it.parsedStatus == AccountStatus.ACTIVE }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(SoftBackground)
            .testTag("workspace_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            WorkspaceHeroOverviewCard(
                team = team,
                bundle = bundle,
                ownerMember = ownerMember,
                adminMembers = adminMembers,
                onCopyWorkspaceId = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    clipboard?.setPrimaryClip(ClipData.newPlainText("ISSAC TEAM TASK MANAGEMENT Workspace ID", team.id))
                    onNotifyMessage("Workspace ID copied")
                },
                onOpenInviteModal = if (bundle.isAdmin) ({ showInviteDialog = true }) else null
            )
        }

        item {
            WorkspaceSectionTabsRow(
                selectedTab = selectedTab,
                isAdmin = bundle.isAdmin,
                memberCount = bundle.members.size,
                sharedFilesCount = bundle.sharedFiles.size,
                pendingJoinRequestsCount = bundle.pendingJoinRequestsCount,
                hasActiveInviteUrl = activeShareableUrl != null,
                onSelectTab = { selectedTab = it }
            )
        }

        when (selectedTab) {
            0 -> {
                item {
                    WorkspaceSwitcherSectionCard(
                        teams = teams,
                        currentTeamId = team.id,
                        currentUserId = currentUserId,
                        pendingInvites = pendingInvites,
                        onSelectTeam = onSelectTeam,
                        onAcceptInvite = onAcceptInvite,
                        onOpenJoinDialog = { showJoinByLinkDialog = true },
                        onOpenCreateDialog = { showCreateWorkspaceDialog = true }
                    )
                }

                if (bundle.isAdmin) {
                    item {
                        ShareableWorkspaceInviteCard(
                            workspaceName = team.name,
                            activeShareableUrl = activeShareableUrl,
                            activeShareableTokenHash = activeShareableTokenHash,
                            activeShareableExpiresAtMillis = activeShareableExpiresAtMillis,
                            isBusy = isBusy,
                            onGenerateShareableLink = onGenerateShareableLink,
                            onShowQrCode = { showQrCodeDialog = true },
                            onRequestRevokeShareableLink = { confirmingRevokeShareableTokenHash = it },
                            onNotifyMessage = onNotifyMessage
                        )
                    }

                    if (bundle.pendingJoinRequestsCount > 0) {
                        item {
                            JoinRequestsStatusVisualizerCard(
                                joinRequests = sortedJoinRequests,
                                title = "Pending Join Requests",
                                onOpenWaitingList = { selectedTab = 3 },
                                modifier = Modifier.widthIn(max = 820.dp)
                            )
                        }
                    }
                }
            }

            1 -> {
                item {
                    val activeCount = bundle.members.count { it.parsedStatus == AccountStatus.ACTIVE }
                    val adminOrOwnerCount = bundle.members.count { it.effectiveRole(team).isPrivileged }
                    Row(
                        modifier = Modifier
                            .widthIn(max = 820.dp)
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SectionHeader(
                            title = "Workspace Members (${bundle.members.size})",
                            subtitle = "$activeCount active • $adminOrOwnerCount owner/admin",
                            modifier = Modifier.weight(1f)
                        )
                        if (bundle.isAdmin) {
                            Spacer(Modifier.width(8.dp))
                            Button(
                                onClick = { showInviteDialog = true },
                                shape = TeamFlowButtonShape,
                                colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlack, contentColor = PureWhite),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("workspace_members_invite_button")
                            ) {
                                Icon(Icons.Outlined.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Invite")
                            }
                        }
                    }
                }

                items(bundle.members, key = { it.uid }) { member ->
                    WorkspaceMemberCard(
                        member = member,
                        bundle = bundle,
                        currentUserId = currentUserId,
                        allowAdminActions = bundle.isAdmin,
                        allowInspect = bundle.isAdmin || member.uid == currentUserId,
                        onInspect = { inspectingMember = member },
                        onRequestRoleChange = { nextRole -> confirmingRoleChange = member to nextRole },
                        onRequestOwnershipTransfer = { confirmingOwnershipTransfer = member },
                        onRequestStatusChange = { nextStatus -> confirmingStatusChange = member to nextStatus },
                        onRequestPermanentDelete = { confirmingPermanentDelete = member }
                    )
                }
            }

            2 -> {
                item {
                    WorkspaceSharedFilesHeaderCard(
                        team = team,
                        fileCount = bundle.sharedFiles.size,
                        canUpload = bundle.isAdmin,
                        isBusy = isBusy,
                        onUploadClick = {
                            sharedFilePickerLauncher.launch(AttachmentHelper.SUPPORTED_OPEN_DOCUMENT_MIME_TYPES)
                        }
                    )
                }

                if (bundle.sharedFiles.isEmpty()) {
                    item {
                        TeamFlowEmptyState(
                            title = "No Shared Files Yet",
                            subtitle = if (bundle.isAdmin) {
                                "Upload study guides, circulars, spreadsheets, or documents for ${team.name} members."
                            } else {
                                "Shared workspace documents uploaded by your Admin will appear here."
                            },
                            actionLabel = if (bundle.isAdmin) "Upload Shared Files" else null,
                            onAction = if (bundle.isAdmin) {
                                { sharedFilePickerLauncher.launch(AttachmentHelper.SUPPORTED_OPEN_DOCUMENT_MIME_TYPES) }
                            } else null,
                            modifier = Modifier.widthIn(max = 820.dp)
                        )
                    }
                } else {
                    items(bundle.sharedFiles, key = { it.id }) { sharedFile ->
                        WorkspaceSharedFileCard(
                            sharedFile = sharedFile,
                            canDelete = bundle.isAdmin,
                            onPreview = {
                                previewingSharedFile = PreviewableFile(
                                    fileName = sharedFile.fileName,
                                    mimeType = sharedFile.mimeType,
                                    sizeBytes = sharedFile.sizeBytes,
                                    downloadUrl = sharedFile.downloadUrl
                                )
                            },
                            onOpenExternal = {
                                val res = AttachmentHelper.openOrShareAttachment(
                                    context = context,
                                    attachment = TaskAttachment(
                                        fileName = sharedFile.fileName,
                                        mimeType = sharedFile.mimeType,
                                        sizeBytes = sharedFile.sizeBytes,
                                        downloadUrl = sharedFile.downloadUrl
                                    ),
                                    shareOnly = false
                                )
                                if (res.isFailure) {
                                    onNotifyMessage(res.exceptionOrNull()?.localizedMessage ?: "Unable to open file")
                                }
                            },
                            onShare = {
                                val res = AttachmentHelper.openOrShareAttachment(
                                    context = context,
                                    attachment = TaskAttachment(
                                        fileName = sharedFile.fileName,
                                        mimeType = sharedFile.mimeType,
                                        sizeBytes = sharedFile.sizeBytes,
                                        downloadUrl = sharedFile.downloadUrl
                                    ),
                                    shareOnly = true
                                )
                                if (res.isFailure) {
                                    onNotifyMessage(res.exceptionOrNull()?.localizedMessage ?: "Unable to share file")
                                }
                            },
                            onDelete = { confirmingDeleteSharedFile = sharedFile }
                        )
                    }
                }
            }

            3 -> if (bundle.isAdmin) {
                item {
                    ShareableWorkspaceInviteCard(
                        workspaceName = team.name,
                        activeShareableUrl = activeShareableUrl,
                        activeShareableTokenHash = activeShareableTokenHash,
                        activeShareableExpiresAtMillis = activeShareableExpiresAtMillis,
                        isBusy = isBusy,
                        onGenerateShareableLink = onGenerateShareableLink,
                        onShowQrCode = { showQrCodeDialog = true },
                        onRequestRevokeShareableLink = { confirmingRevokeShareableTokenHash = it },
                        onNotifyMessage = onNotifyMessage
                    )
                }

                item {
                    JoinRequestsStatusVisualizerCard(
                        joinRequests = sortedJoinRequests,
                        title = "Join Requests & Waiting List",
                        selectedFilter = joinRequestStatusFilter,
                        onSelectFilter = { joinRequestStatusFilter = it },
                        modifier = Modifier
                            .widthIn(max = 820.dp)
                            .testTag("workspace_join_requests_status_visualizer")
                    )
                }

                if (filteredJoinRequests.isEmpty()) {
                    item {
                        val filterLabel = joinRequestStatusFilter?.label?.lowercase()
                        TeamFlowEmptyState(
                            title = if (filterLabel == null) "No Join Requests Yet" else "No ${joinRequestStatusFilter?.label} Requests",
                            subtitle = if (filterLabel == null) {
                                "Share the invitation link or QR code above. Applicants will appear here for Admin approval."
                            } else {
                                "There are currently no $filterLabel join requests for ${team.name}."
                            },
                            modifier = Modifier.widthIn(max = 820.dp)
                        )
                    }
                } else {
                    items(filteredJoinRequests, key = { it.id }) { req ->
                        JoinRequestItemCard(
                            req = req,
                            defaultWorkspaceName = team.name,
                            isBusy = isBusy,
                            allowReviewActions = bundle.isAdmin,
                            onApprove = { onApproveJoinRequest(req) },
                            onReject = { onRejectJoinRequest(req, null) }
                        )
                    }
                }

                item {
                    JoinRequestsActivityLogCard(
                        joinRequests = sortedJoinRequests,
                        activityLogs = bundle.activityLogs,
                        workspaceName = team.name,
                        modifier = Modifier.widthIn(max = 820.dp)
                    )
                }

                item {
                    LegacyInvitationHistoryHeader(
                        totalCount = legacyInvitations.size,
                        activePendingCount = activePendingCount,
                        historicalInviteCount = historicalInviteCount,
                        isBusy = isBusy,
                        title = "Invitation History (${legacyInvitations.size})",
                        onClearHistory = { confirmingClearHistory = true }
                    )
                }

                if (legacyInvitations.isEmpty()) {
                    item {
                        TeamFlowEmptyState(
                            title = "No Invitation History",
                            subtitle = "Email-specific invitation history and statuses appear here.",
                            modifier = Modifier.widthIn(max = 820.dp)
                        )
                    }
                } else {
                    items(legacyInvitations, key = { it.id }) { invite ->
                        LegacyInvitationHistoryCard(
                            invite = invite,
                            defaultWorkspaceName = team.name,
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

            4 -> if (bundle.isAdmin) {
                item {
                    WorkspaceSettingsFormCard(
                        team = team,
                        roleLabel = bundle.currentUserRole.label,
                        auditLogCount = bundle.activityLogs.size,
                        isBusy = isBusy,
                        onSaveSettings = { name, desc, tz, hrs, selfRev, wsType ->
                            onUpdateTeamSettings(team, name, desc, tz, hrs, selfRev, wsType)
                        },
                        onOpenAuditLogs = { showAuditLogsDialog = true }
                    )
                }
                if (bundle.isOwner) {
                    item {
                        WorkspaceDangerZoneCard(
                            workspaceName = team.name,
                            isBusy = isBusy,
                            onRequestDeleteWorkspace = { confirmingDeleteWorkspace = true }
                        )
                    }
                }
            }
        }
    }

    if (showQrCodeDialog && activeShareableUrl != null) {
        WorkspaceInviteQrDialog(
            workspaceName = team.name,
            inviteUrl = activeShareableUrl,
            expiresAtMillis = activeShareableExpiresAtMillis,
            onDismiss = { showQrCodeDialog = false },
            onNotifyMessage = onNotifyMessage
        )
    }

    previewingSharedFile?.let { file ->
        AttachmentPreviewDialog(
            file = file,
            onDismiss = { previewingSharedFile = null },
            onShowMessage = { msg, _ -> onNotifyMessage(msg) }
        )
    }

    confirmingDeleteSharedFile?.let { file ->
        ConfirmationDialog(
            title = "Delete Shared File?",
            message = "Remove '${file.fileName}' from ${team.name} Shared Files?",
            confirmLabel = "Delete",
            isDestructive = true,
            onConfirm = {
                onDeleteSharedFile(file)
                confirmingDeleteSharedFile = null
            },
            onDismiss = { confirmingDeleteSharedFile = null }
        )
    }

    if (showInviteDialog && bundle.isAdmin) {
        InviteMemberDialog(
            workspaceName = team.name,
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

    if (showJoinByLinkDialog) {
        JoinByInviteLinkDialog(
            onDismiss = { showJoinByLinkDialog = false },
            onSubmitToken = { token ->
                showJoinByLinkDialog = false
                onJoinByToken(token)
            }
        )
    }

    if (showCreateWorkspaceDialog) {
        CreateWorkspaceDialog(
            onDismiss = { showCreateWorkspaceDialog = false },
            onCreate = { name, desc, hrs, wsType ->
                showCreateWorkspaceDialog = false
                onCreateWorkspace(name, desc, hrs, wsType)
            }
        )
    }

    if (showAuditLogsDialog) {
        WorkspaceAuditLogsDialog(
            logs = bundle.activityLogs,
            onDismiss = { showAuditLogsDialog = false }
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
            message = "${member.displayName} will become the Owner of ${team.name}, and your role will change to Admin.",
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

    if (confirmingDeleteWorkspace && bundle.isOwner) {
        ConfirmationDialog(
            title = "Delete Workspace?",
            message = "Are you sure you want to delete this workspace? This action may permanently remove its associated data and cannot be undone.",
            confirmLabel = "Delete Workspace",
            isDestructive = true,
            onConfirm = {
                confirmingDeleteWorkspace = false
                onDeleteWorkspace(team)
            },
            onDismiss = { confirmingDeleteWorkspace = false }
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WorkspaceHeroOverviewCard(
    team: Team,
    bundle: WorkspaceDataBundle,
    ownerMember: TeamMember?,
    adminMembers: List<TeamMember>,
    onCopyWorkspaceId: () -> Unit,
    onOpenInviteModal: (() -> Unit)?
) {
    val (roleBg, roleFg) = when (bundle.currentUserRole) {
        MemberRole.OWNER -> SoftPeach to SoftOrangeText
        MemberRole.ADMIN -> SoftLavender to SoftLavenderText
        MemberRole.MEMBER -> SoftBlueContainer to SoftBlueText
    }
    val ownerDisplay = buildString {
        val name = ownerMember?.displayName?.takeIf { it.isNotBlank() }
        val email = ownerMember?.email?.takeIf { it.isNotBlank() }
            ?: team.effectiveOwnerEmail.takeIf { it.isNotBlank() }
        if (name != null) append(name)
        if (email != null) {
            if (name != null) append(" • ")
            append(email)
        }
        if (isEmpty()) append(team.effectiveOwnerUid)
    }

    Card(
        shape = TeamFlowCardShape,
        colors = CardDefaults.cardColors(containerColor = PureWhite),
        border = BorderStroke(1.dp, SoftBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .widthIn(max = 820.dp)
            .fillMaxWidth()
            .testTag("workspace_overview_card")
    ) {
        Column {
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
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(PureWhite.copy(alpha = 0.85f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Apartment,
                                contentDescription = "Workspace",
                                tint = PrimaryBlack,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = team.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = PrimaryBlack,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("workspace_overview_name")
                            )
                            Text(
                                text = team.description?.takeIf { it.isNotBlank() }
                                    ?: "Private ISSAC TEAM TASK MANAGEMENT workspace & accountability hub",
                                style = MaterialTheme.typography.bodySmall,
                                color = PrimaryBlack.copy(alpha = 0.78f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        WorkspaceTypeBadge(team.parsedWorkspaceType)
                        PillBadge(
                            text = bundle.currentUserRole.label.uppercase(),
                            containerColor = roleBg,
                            contentColor = roleFg
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    color = SoftBackground,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, SoftBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Workspace ID",
                                style = MaterialTheme.typography.labelSmall,
                                color = SecondaryText
                            )
                            Text(
                                text = team.id,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                fontWeight = FontWeight.SemiBold,
                                color = PrimaryBlack,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("workspace_id_text")
                            )
                        }
                        IconButton(
                            onClick = onCopyWorkspaceId,
                            modifier = Modifier.testTag("copy_workspace_id_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ContentCopy,
                                contentDescription = "Copy Workspace ID",
                                tint = PrimaryBlack,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.testTag("workspace_owner_admin_info")
                ) {
                    Text(
                        text = "Owner: $ownerDisplay",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = PrimaryBlack
                    )
                    val adminsLabel = if (adminMembers.isEmpty()) {
                        "No additional Admins assigned"
                    } else {
                        "Admins (${adminMembers.size}): " + adminMembers.joinToString(", ") {
                            it.displayName.ifBlank { it.email }
                        }
                    }
                    Text(
                        text = adminsLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = SecondaryText
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PillBadge(
                        text = "${bundle.members.size} Members",
                        containerColor = SoftBlueContainer,
                        contentColor = SoftBlueText
                    )
                    PillBadge(
                        text = "${team.weeklyTargetHours}h / week",
                        containerColor = SoftLavender,
                        contentColor = SoftLavenderText
                    )
                    PillBadge(
                        text = team.timezone,
                        containerColor = SoftBackground,
                        contentColor = PrimaryBlack
                    )
                    PillBadge(
                        text = if (team.allowSelfRevision) "Self-Revision On" else "Self-Revision Off",
                        containerColor = if (team.allowSelfRevision) SoftGreenContainer else SoftOrangeContainer,
                        contentColor = if (team.allowSelfRevision) SoftGreenText else SoftOrangeText
                    )
                }

                if (onOpenInviteModal != null) {
                    OutlinedButton(
                        onClick = onOpenInviteModal,
                        shape = TeamFlowButtonShape,
                        border = BorderStroke(1.dp, SoftBorder),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = PrimaryBlack),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("workspace_hero_manage_invite_button")
                    ) {
                        Icon(Icons.Outlined.Link, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Invitation Link & QR Settings", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun WorkspaceSectionTabsRow(
    selectedTab: Int,
    isAdmin: Boolean,
    memberCount: Int,
    sharedFilesCount: Int,
    pendingJoinRequestsCount: Int,
    @Suppress("UNUSED_PARAMETER") hasActiveInviteUrl: Boolean,
    onSelectTab: (Int) -> Unit
) {
    Row(
        modifier = Modifier
            .widthIn(max = 820.dp)
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        FilterChip(
            selected = selectedTab == 0,
            onClick = { onSelectTab(0) },
            label = {
                Text(
                    text = "Overview",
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
            modifier = Modifier.testTag("workspace_tab_overview")
        )

        FilterChip(
            selected = selectedTab == 1,
            onClick = { onSelectTab(1) },
            label = {
                Text(
                    text = "Members ($memberCount)",
                    fontWeight = if (selectedTab == 1) FontWeight.Bold else FontWeight.Medium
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
                selected = selectedTab == 1,
                borderColor = SoftBorder
            ),
            modifier = Modifier.testTag("workspace_tab_members")
        )

        FilterChip(
            selected = selectedTab == 2,
            onClick = { onSelectTab(2) },
            label = {
                Text(
                    text = "Shared Files ($sharedFilesCount)",
                    fontWeight = if (selectedTab == 2) FontWeight.Bold else FontWeight.Medium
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
                selected = selectedTab == 2,
                borderColor = SoftBorder
            ),
            modifier = Modifier.testTag("workspace_tab_files")
        )

        if (isAdmin) {
            FilterChip(
                selected = selectedTab == 3,
                onClick = { onSelectTab(3) },
                label = {
                    val labelText = when {
                        pendingJoinRequestsCount > 0 -> "Invites & Requests • $pendingJoinRequestsCount"
                        else -> "Invites & Requests"
                    }
                    Text(
                        text = labelText,
                        fontWeight = if (selectedTab == 3) FontWeight.Bold else FontWeight.Medium
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = PrimaryBlack,
                    selectedLabelColor = PureWhite,
                    containerColor = if (pendingJoinRequestsCount > 0) SoftOrangeContainer else PureWhite,
                    labelColor = if (pendingJoinRequestsCount > 0) SoftOrangeText else PrimaryBlack
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = selectedTab == 3,
                    borderColor = if (pendingJoinRequestsCount > 0 && selectedTab != 3) SoftOrangeText.copy(alpha = 0.35f) else SoftBorder
                ),
                modifier = Modifier.testTag("workspace_tab_requests")
            )

            FilterChip(
                selected = selectedTab == 4,
                onClick = { onSelectTab(4) },
                label = {
                    Text(
                        text = "Workspace Settings",
                        fontWeight = if (selectedTab == 4) FontWeight.Bold else FontWeight.Medium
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
                    selected = selectedTab == 4,
                    borderColor = SoftBorder
                ),
                modifier = Modifier.testTag("workspace_tab_settings")
            )
        }
    }
}

@Composable
private fun WorkspaceSharedFilesHeaderCard(
    team: Team,
    fileCount: Int,
    canUpload: Boolean,
    isBusy: Boolean,
    onUploadClick: () -> Unit
) {
    Card(
        shape = TeamFlowCardShape,
        colors = CardDefaults.cardColors(containerColor = PureWhite),
        border = BorderStroke(1.dp, SoftBorder),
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
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Outlined.FolderOpen, contentDescription = null, tint = SoftLavenderText)
                    Column {
                        Text(
                            text = "${team.name} • Shared Files ($fileCount)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = PrimaryBlack
                        )
                        Text(
                            text = "Supported: ${AttachmentHelper.SUPPORTED_FORMAT_LABEL}",
                            style = MaterialTheme.typography.labelSmall,
                            color = SecondaryText
                        )
                    }
                }
                WorkspaceTypeBadge(team.parsedWorkspaceType)
            }
            if (canUpload) {
                Button(
                    onClick = onUploadClick,
                    enabled = !isBusy,
                    shape = TeamFlowButtonShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PrimaryBlack,
                        contentColor = PureWhite
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("upload_workspace_shared_file_button")
                ) {
                    Icon(Icons.Outlined.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Upload Shared Files")
                }
            }
        }
    }
}

@Composable
private fun WorkspaceSharedFileCard(
    sharedFile: WorkspaceSharedFile,
    canDelete: Boolean,
    onPreview: () -> Unit,
    onOpenExternal: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        onClick = onPreview,
        shape = TeamFlowCardShape,
        colors = CardDefaults.cardColors(containerColor = PureWhite),
        border = BorderStroke(1.dp, SoftBorder),
        modifier = Modifier
            .widthIn(max = 820.dp)
            .fillMaxWidth()
            .testTag("shared_file_card_${sharedFile.id}")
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
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Outlined.Description, contentDescription = null, tint = SoftLavenderText)
                    Column {
                        Text(
                            text = sharedFile.fileName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = PrimaryBlack,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${AttachmentHelper.formatSize(sharedFile.sizeBytes)} • By ${sharedFile.uploaderName.ifBlank { "Admin" }} • ${IstTime.formatTimestamp(sharedFile.createdAt)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = SecondaryText
                        )
                    }
                }
                if (canDelete) {
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.testTag("delete_shared_file_${sharedFile.id}")
                    ) {
                        Icon(Icons.Outlined.Delete, contentDescription = "Delete shared file", tint = SoftRedText)
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onPreview,
                    shape = TeamFlowButtonShape,
                    border = BorderStroke(1.dp, SoftBorder),
                    modifier = Modifier.weight(1f).heightIn(min = 44.dp)
                ) {
                    Icon(Icons.Outlined.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Preview")
                }
                OutlinedButton(
                    onClick = onOpenExternal,
                    shape = TeamFlowButtonShape,
                    border = BorderStroke(1.dp, SoftBorder),
                    modifier = Modifier.weight(1f).heightIn(min = 44.dp)
                ) {
                    Icon(Icons.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Open")
                }
                OutlinedButton(
                    onClick = onShare,
                    shape = TeamFlowButtonShape,
                    border = BorderStroke(1.dp, SoftBorder),
                    modifier = Modifier.weight(1f).heightIn(min = 44.dp)
                ) {
                    Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Share")
                }
            }
        }
    }
}

@Composable
private fun WorkspaceSwitcherSectionCard(
    teams: List<Team>,
    currentTeamId: String,
    currentUserId: String,
    pendingInvites: List<Team>,
    onSelectTeam: (String) -> Unit,
    onAcceptInvite: (Team) -> Unit,
    onOpenJoinDialog: () -> Unit,
    onOpenCreateDialog: () -> Unit
) {
    Card(
        shape = TeamFlowCardShape,
        colors = CardDefaults.cardColors(containerColor = PureWhite),
        border = BorderStroke(1.dp, SoftBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .widthIn(max = 820.dp)
            .fillMaxWidth()
            .testTag("workspace_switcher_card")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SectionHeader(
                    title = "Workspaces (${teams.size})",
                    subtitle = "Switch active workspace, scan QR, or create one",
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = onOpenJoinDialog,
                        shape = TeamFlowButtonShape,
                        border = BorderStroke(1.dp, SoftBorder),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = PrimaryBlack),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("open_join_link_dialog_button")
                    ) {
                        Icon(Icons.Outlined.QrCodeScanner, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Join New")
                    }
                    OutlinedButton(
                        onClick = onOpenCreateDialog,
                        shape = TeamFlowButtonShape,
                        border = BorderStroke(1.dp, SoftBorder),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = PrimaryBlack),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("open_create_workspace_button")
                    ) {
                        Icon(Icons.Outlined.AddBusiness, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("New")
                    }
                }
            }

            val collegeTeams = teams.filter { it.parsedWorkspaceType == WorkspaceType.COLLEGE }
            val classTeams = teams.filter { it.parsedWorkspaceType == WorkspaceType.CLASS }
            val groupedSections = listOf(
                "College Workspaces (${collegeTeams.size})" to collegeTeams,
                "Class Workspaces (${classTeams.size})" to classTeams
            )

            groupedSections.forEach { (sectionTitle, sectionTeams) ->
                if (sectionTeams.isNotEmpty()) {
                    Text(
                        text = sectionTitle,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = SoftLavenderText
                    )
                    sectionTeams.forEach { t ->
                        val isCurrent = t.id == currentTeamId
                        val userRole = t.roleFor(currentUserId)
                        val (rBg, rFg) = when (userRole) {
                            MemberRole.OWNER -> SoftPeach to SoftOrangeText
                            MemberRole.ADMIN -> SoftLavender to SoftLavenderText
                            MemberRole.MEMBER -> SoftBlueContainer to SoftBlueText
                        }
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (isCurrent) SoftLavender.copy(alpha = 0.45f) else SoftBackground
                            ),
                            border = BorderStroke(1.dp, if (isCurrent) PrimaryBlack else SoftBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("workspace_card_${t.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = t.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = PrimaryBlack,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        WorkspaceTypeBadge(t.parsedWorkspaceType)
                                        PillBadge(
                                            text = userRole.label,
                                            containerColor = rBg,
                                            contentColor = rFg
                                        )
                                    }
                                    t.description?.takeIf { it.isNotBlank() }?.let { desc ->
                                        Text(
                                            text = desc,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = SecondaryText,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text(
                                        text = "${t.memberUids.size} members • ${t.weeklyTargetHours}h/wk • ${t.timezone}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SecondaryText
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                if (isCurrent) {
                                    PillBadge("Active", PrimaryBlack, PureWhite)
                                } else {
                                    OutlinedButton(
                                        onClick = { onSelectTeam(t.id) },
                                        shape = TeamFlowButtonShape,
                                        border = BorderStroke(1.dp, SoftBorder),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = PureWhite,
                                            contentColor = PrimaryBlack
                                        ),
                                        modifier = Modifier.testTag("switch_workspace_${t.id}")
                                    ) {
                                        Icon(Icons.Outlined.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Switch")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            pendingInvites.forEach { invTeam ->
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = SoftPeach.copy(alpha = 0.6f)),
                    border = BorderStroke(1.dp, SoftBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Invite: ${invTeam.name}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = PrimaryBlack)
                            Text("From ${invTeam.effectiveOwnerEmail.ifBlank { invTeam.adminEmail }}", style = MaterialTheme.typography.labelSmall, color = SecondaryText)
                        }
                        Button(
                            onClick = { onAcceptInvite(invTeam) },
                            shape = TeamFlowButtonShape,
                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlack, contentColor = PureWhite)
                        ) {
                            Text("Join")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WorkspaceSettingsFormCard(
    team: Team,
    roleLabel: String,
    auditLogCount: Int,
    isBusy: Boolean = false,
    onSaveSettings: (
        name: String,
        description: String?,
        timezone: String,
        weeklyTargetHours: Long,
        allowSelfRevision: Boolean,
        workspaceType: WorkspaceType
    ) -> Unit,
    onOpenAuditLogs: () -> Unit
) {
    var teamName by rememberSaveable(team.id, team.name) { mutableStateOf(team.name) }
    var teamDesc by rememberSaveable(team.id, team.description) { mutableStateOf(team.description ?: "") }
    var teamTimezone by rememberSaveable(team.id, team.timezone) { mutableStateOf(team.timezone) }
    var teamTargetHours by rememberSaveable(team.id, team.weeklyTargetHours) {
        mutableStateOf(team.weeklyTargetHours.toString())
    }
    var allowSelfRevision by rememberSaveable(team.id, team.allowSelfRevision) {
        mutableStateOf(team.allowSelfRevision)
    }
    var selectedWorkspaceType by rememberSaveable(team.id, team.workspaceType) {
        mutableStateOf(team.parsedWorkspaceType)
    }
    var settingsValidationError by remember { mutableStateOf<String?>(null) }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = PrimaryBlack,
        unfocusedBorderColor = SoftBorder,
        focusedContainerColor = SoftBackground,
        unfocusedContainerColor = SoftBackground,
        focusedLabelColor = PrimaryBlack
    )

    Card(
        shape = TeamFlowCardShape,
        colors = CardDefaults.cardColors(containerColor = PureWhite),
        border = BorderStroke(1.dp, SoftBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .widthIn(max = 820.dp)
            .fillMaxWidth()
            .testTag("workspace_settings_card")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.AdminPanelSettings, contentDescription = null, tint = PrimaryBlack)
                Text(
                    "Workspace Settings ($roleLabel)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = PrimaryBlack
                )
            }
            Text("Workspace Type", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = PrimaryBlack)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WorkspaceType.entries.forEach { wsType ->
                    FilterChip(
                        selected = selectedWorkspaceType == wsType,
                        onClick = { selectedWorkspaceType = wsType },
                        label = { Text(wsType.label) },
                        modifier = Modifier.testTag("settings_workspace_type_${wsType.name.lowercase()}_chip")
                    )
                }
            }
            OutlinedTextField(
                value = teamName,
                onValueChange = { teamName = it; settingsValidationError = null },
                label = { Text("Workspace Name *") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = fieldColors,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("workspace_settings_name_input")
            )
            OutlinedTextField(
                value = teamDesc,
                onValueChange = { teamDesc = it },
                label = { Text("Description") },
                minLines = 2,
                shape = RoundedCornerShape(14.dp),
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = teamTimezone,
                    onValueChange = { teamTimezone = it; settingsValidationError = null },
                    label = { Text("Timezone *") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = fieldColors,
                    modifier = Modifier.weight(1.2f)
                )
                OutlinedTextField(
                    value = teamTargetHours,
                    onValueChange = { teamTargetHours = it; settingsValidationError = null },
                    label = { Text("Weekly Hours *") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(14.dp),
                    colors = fieldColors,
                    modifier = Modifier.weight(0.8f)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Allow Self-Revision of Daily Updates", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = PrimaryBlack)
                    Text("Previous versions remain preserved in revision history", style = MaterialTheme.typography.bodySmall, color = SecondaryText)
                }
                Switch(
                    checked = allowSelfRevision,
                    onCheckedChange = { allowSelfRevision = it },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = PureWhite,
                        checkedTrackColor = PrimaryBlack
                    )
                )
            }

            settingsValidationError?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = SoftRedText)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = {
                        val cleanName = teamName.trim()
                        val cleanTz = teamTimezone.trim()
                        val parsedHours = teamTargetHours.trim().toLongOrNull()
                        when {
                            cleanName.length < 2 -> settingsValidationError = "Workspace name must be at least 2 characters."
                            cleanTz.isBlank() -> settingsValidationError = "Timezone is required."
                            parsedHours == null || parsedHours !in 1L..168L -> settingsValidationError = "Weekly target hours must be between 1 and 168."
                            else -> {
                                settingsValidationError = null
                                onSaveSettings(
                                    cleanName,
                                    teamDesc.trim().ifBlank { null },
                                    cleanTz,
                                    parsedHours,
                                    allowSelfRevision,
                                    selectedWorkspaceType
                                )
                            }
                        }
                    },
                    shape = TeamFlowButtonShape,
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlack, contentColor = PureWhite),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("save_workspace_settings_button")
                ) {
                    Text("Save Settings", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = onOpenAuditLogs,
                    shape = TeamFlowButtonShape,
                    border = BorderStroke(1.dp, SoftBorder),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = PrimaryBlack),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("workspace_audit_logs_button")
                ) {
                    Icon(Icons.Outlined.History, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Audit Logs ($auditLogCount)", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun WorkspaceDangerZoneCard(
    workspaceName: String,
    isBusy: Boolean,
    onRequestDeleteWorkspace: () -> Unit
) {
    Card(
        shape = TeamFlowCardShape,
        colors = CardDefaults.cardColors(containerColor = PureWhite),
        border = BorderStroke(1.dp, SoftRedText.copy(alpha = 0.28f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .widthIn(max = 820.dp)
            .fillMaxWidth()
            .testTag("workspace_danger_zone_card")
    ) {
        Column(
            modifier = Modifier
                .background(SoftRedText.copy(alpha = 0.06f))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Danger Zone",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = SoftRedText
            )
            Text(
                text = "Permanently deleting this workspace removes tasks, shared files, invitations, join requests, and team membership data for \"$workspaceName\".",
                style = MaterialTheme.typography.bodySmall,
                color = SecondaryText
            )
            Button(
                onClick = onRequestDeleteWorkspace,
                enabled = !isBusy,
                shape = TeamFlowButtonShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = SoftRedText,
                    contentColor = PureWhite
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("delete_workspace_button")
            ) {
                Icon(Icons.Outlined.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (isBusy) "Deleting Workspace…" else "Delete Workspace")
            }
        }
    }
}

@Composable
private fun CreateWorkspaceDialog(
    onDismiss: () -> Unit,
    onCreate: (name: String, description: String?, weeklyTargetHours: Long, workspaceType: WorkspaceType) -> Unit
) {
    var newName by rememberSaveable { mutableStateOf("") }
    var newDesc by rememberSaveable { mutableStateOf("") }
    var newTarget by rememberSaveable { mutableStateOf("40") }
    var selectedWorkspaceType by rememberSaveable { mutableStateOf(WorkspaceType.CLASS) }
    var createError by remember { mutableStateOf<String?>(null) }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = PrimaryBlack,
        unfocusedBorderColor = SoftBorder,
        focusedContainerColor = SoftBackground,
        unfocusedContainerColor = SoftBackground,
        focusedLabelColor = PrimaryBlack
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PureWhite,
        shape = RoundedCornerShape(20.dp),
        title = { Text("Create Workspace", fontWeight = FontWeight.Bold, color = PrimaryBlack) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Workspace Type *", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = PrimaryBlack)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WorkspaceType.entries.forEach { wsType ->
                        FilterChip(
                            selected = selectedWorkspaceType == wsType,
                            onClick = { selectedWorkspaceType = wsType },
                            label = { Text(wsType.badgeLabel) },
                            modifier = Modifier.testTag("workspace_type_${wsType.name.lowercase()}_chip")
                        )
                    }
                }
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it; createError = null },
                    label = { Text("Workspace Name *") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_workspace_name_input")
                )
                OutlinedTextField(
                    value = newDesc,
                    onValueChange = { newDesc = it },
                    label = { Text("Description") },
                    shape = RoundedCornerShape(14.dp),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = newTarget,
                    onValueChange = { newTarget = it; createError = null },
                    label = { Text("Weekly Target Hours (1-168)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(14.dp),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                createError?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = SoftRedText)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanName = newName.trim()
                    val hours = newTarget.trim().toLongOrNull()
                    when {
                        cleanName.length < 2 -> createError = "Enter a workspace name (at least 2 characters)."
                        hours == null || hours !in 1L..168L -> createError = "Weekly target hours must be between 1 and 168."
                        else -> onCreate(cleanName, newDesc.trim().ifBlank { null }, hours, selectedWorkspaceType)
                    }
                },
                shape = TeamFlowButtonShape,
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlack, contentColor = PureWhite),
                modifier = Modifier.testTag("confirm_create_workspace_button")
            ) {
                Text("Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, shape = TeamFlowButtonShape) {
                Text("Cancel", color = SecondaryText)
            }
        }
    )
}

@Composable
private fun WorkspaceAuditLogsDialog(
    logs: List<com.example.data.model.ActivityLog>,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PureWhite,
        shape = RoundedCornerShape(20.dp),
        title = { Text("Immutable Workspace Audit Log", fontWeight = FontWeight.Bold, color = PrimaryBlack) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (logs.isEmpty()) {
                    Text("No activity logs recorded yet.", style = MaterialTheme.typography.bodySmall, color = SecondaryText)
                } else {
                    logs.forEach { log ->
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = SoftBackground),
                            border = BorderStroke(1.dp, SoftBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("${log.action} • ${log.targetTitle}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = PrimaryBlack)
                                Text("${log.actorName} (${log.actorRole}) • ${IstTime.formatTimestamp(log.createdAt)}", style = MaterialTheme.typography.labelSmall, color = SoftLavenderText)
                                Text(log.details, style = MaterialTheme.typography.bodySmall, color = SecondaryText)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, shape = TeamFlowButtonShape) {
                Text("Close", color = PrimaryBlack, fontWeight = FontWeight.SemiBold)
            }
        }
    )
}
