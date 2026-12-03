package com.example.ui.components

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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.HourglassEmpty
import androidx.compose.material.icons.outlined.Link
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.example.data.model.InvitationStatus
import com.example.data.model.JoinRequestStatus
import com.example.data.model.MemberRole
import com.example.data.model.TeamInvitation
import com.example.data.model.TeamMember
import com.example.data.model.WorkspaceJoinRequest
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
import com.example.ui.theme.SoftRedContainer
import com.example.ui.theme.SoftRedText
import com.example.ui.viewmodel.WorkspaceDataBundle
import com.example.util.InviteTokenHelper
import com.example.util.IstTime
import com.example.util.JoinRequestsCsvExporter
import com.example.util.PointsCalculator

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ShareableWorkspaceInviteCard(
    workspaceName: String,
    activeShareableUrl: String?,
    activeShareableTokenHash: String?,
    activeShareableExpiresAtMillis: Long,
    isBusy: Boolean,
    onGenerateShareableLink: (Long) -> Unit,
    onShowQrCode: () -> Unit,
    onRequestRevokeShareableLink: (String) -> Unit,
    onNotifyMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    Card(
        shape = TeamFlowCardShape,
        colors = CardDefaults.cardColors(containerColor = PureWhite),
        border = BorderStroke(1.dp, SoftBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier
            .widthIn(max = 820.dp)
            .fillMaxWidth()
            .testTag("shareable_invite_card")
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
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Outlined.Link, contentDescription = null, tint = PrimaryBlack, modifier = Modifier.size(20.dp))
                    Text(
                        text = "Workspace Invitation Link",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = PrimaryBlack
                    )
                }
                PillBadge(
                    text = if (activeShareableUrl != null) "Active" else "Not Generated",
                    containerColor = if (activeShareableUrl != null) SoftGreenContainer else SoftOrangeContainer,
                    contentColor = if (activeShareableUrl != null) SoftGreenText else SoftOrangeText
                )
            }

            Text(
                text = if (activeShareableUrl != null) {
                    "Anyone opening this URL can sign in and request to join $workspaceName. New applicants wait in Join Requests for your approval."
                } else {
                    "Generate a shareable invitation URL for $workspaceName. Applicants must sign in and wait for your approval before joining."
                },
                style = MaterialTheme.typography.bodySmall,
                color = SecondaryText
            )

            if (activeShareableUrl != null) {
                Surface(
                    color = SoftBackground,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, SoftBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = activeShareableUrl,
                            style = MaterialTheme.typography.bodySmall,
                            color = PrimaryBlack,
                            modifier = Modifier.testTag("shareable_workspace_url_text")
                        )
                        if (activeShareableExpiresAtMillis > 0L) {
                            Text(
                                text = "Expires: ${IstTime.formatMillisIst(activeShareableExpiresAtMillis)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = SoftLavenderText,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Button(
                        onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            clipboard?.setPrimaryClip(
                                ClipData.newPlainText("ISSAC TEAM TASK MANAGEMENT Workspace Invitation Link", activeShareableUrl)
                            )
                            onNotifyMessage("Workspace invitation link copied")
                        },
                        shape = TeamFlowButtonShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PrimaryBlack,
                            contentColor = PureWhite
                        ),
                        modifier = Modifier.testTag("card_copy_invite_link_button")
                    ) {
                        Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Copy Link")
                    }

                    OutlinedButton(
                        onClick = {
                            val shareText = "Join $workspaceName on ISSAC TEAM TASK MANAGEMENT! Open this link to request access:\n$activeShareableUrl"
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, "Join $workspaceName on ISSAC TEAM TASK MANAGEMENT")
                                putExtra(Intent.EXTRA_TEXT, shareText)
                            }
                            context.startActivity(Intent.createChooser(intent, "Share Workspace Invitation Link"))
                        },
                        shape = TeamFlowButtonShape,
                        border = BorderStroke(1.dp, SoftBorder),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = PrimaryBlack),
                        modifier = Modifier.testTag("card_share_invite_link_button")
                    ) {
                        Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Share Link")
                    }

                    OutlinedButton(
                        onClick = onShowQrCode,
                        shape = TeamFlowButtonShape,
                        border = BorderStroke(1.dp, SoftBorder),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = PrimaryBlack),
                        modifier = Modifier.testTag("card_show_qr_code_button")
                    ) {
                        Icon(Icons.Outlined.QrCode2, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("QR Code")
                    }

                    OutlinedButton(
                        onClick = { onGenerateShareableLink(30L) },
                        enabled = !isBusy,
                        shape = TeamFlowButtonShape,
                        border = BorderStroke(1.dp, SoftBorder),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = PrimaryBlack),
                        modifier = Modifier.testTag("card_regenerate_invite_link_button")
                    ) {
                        Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Regenerate")
                    }

                    if (!activeShareableTokenHash.isNullOrBlank()) {
                        OutlinedButton(
                            onClick = { onRequestRevokeShareableLink(activeShareableTokenHash) },
                            enabled = !isBusy,
                            shape = TeamFlowButtonShape,
                            border = BorderStroke(1.dp, SoftRedText.copy(alpha = 0.45f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = SoftRedText),
                            modifier = Modifier.testTag("card_revoke_invite_link_button")
                        ) {
                            Icon(Icons.Outlined.Block, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Revoke Link")
                        }
                    }
                }
            } else {
                Button(
                    onClick = { onGenerateShareableLink(30L) },
                    enabled = !isBusy,
                    shape = TeamFlowButtonShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PrimaryBlack,
                        contentColor = PureWhite
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("card_generate_invite_link_button")
                ) {
                    Icon(Icons.Outlined.Link, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Generate Invitation Link", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
fun JoinRequestsExportSectionCard(
    sortedJoinRequests: List<WorkspaceJoinRequest>,
    onOpenExportDialog: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        shape = TeamFlowCardShape,
        colors = CardDefaults.cardColors(containerColor = PureWhite),
        border = BorderStroke(1.dp, SoftBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier
            .widthIn(max = 820.dp)
            .fillMaxWidth()
            .testTag("join_requests_export_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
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
                        imageVector = Icons.Outlined.TableChart,
                        contentDescription = null,
                        tint = SoftLavenderText,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Column {
                    Text(
                        text = "Export Join Requests Report",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = PrimaryBlack
                    )
                    Text(
                        text = if (sortedJoinRequests.isEmpty()) {
                            "No pending, accepted, or rejected requests to export"
                        } else {
                            "Pending (${sortedJoinRequests.count { it.parsedStatus == JoinRequestStatus.PENDING }}), Accepted (${sortedJoinRequests.count { it.parsedStatus == JoinRequestStatus.ACCEPTED }}), Rejected (${sortedJoinRequests.count { it.parsedStatus == JoinRequestStatus.REJECTED }})"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = SecondaryText
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Button(
                onClick = onOpenExportDialog,
                enabled = sortedJoinRequests.isNotEmpty(),
                shape = TeamFlowButtonShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = PrimaryBlack,
                    contentColor = PureWhite
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("export_join_requests_csv_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.FileDownload,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Export CSV",
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
fun JoinRequestItemCard(
    req: WorkspaceJoinRequest,
    defaultWorkspaceName: String,
    isBusy: Boolean,
    allowReviewActions: Boolean = true,
    onApprove: () -> Unit,
    onReject: () -> Unit,
    modifier: Modifier = Modifier
) {
    val status = req.parsedStatus
    val (reqBg, reqFg) = when (status) {
        JoinRequestStatus.PENDING -> SoftOrangeContainer to SoftOrangeText
        JoinRequestStatus.ACCEPTED -> SoftGreenContainer to SoftGreenText
        JoinRequestStatus.REJECTED -> SoftRedContainer to SoftRedText
    }
    Card(
        shape = TeamFlowCardShape,
        colors = CardDefaults.cardColors(containerColor = PureWhite),
        border = BorderStroke(
            1.dp,
            if (status == JoinRequestStatus.PENDING) SoftOrangeText.copy(alpha = 0.35f) else SoftBorder
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier
            .widthIn(max = 820.dp)
            .fillMaxWidth()
            .testTag("join_request_card_${req.id}")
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
                    MemberAvatarBadge(
                        name = req.applicantName,
                        photoUrl = req.applicantPhotoUrl,
                        size = 44.dp
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = req.applicantName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = PrimaryBlack
                        )
                        Text(
                            text = req.applicantEmail,
                            style = MaterialTheme.typography.bodySmall,
                            color = SecondaryText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                PillBadge(
                    text = status.label,
                    containerColor = reqBg,
                    contentColor = reqFg
                )
            }

            Text(
                text = "Workspace: ${req.teamName.ifBlank { defaultWorkspaceName }}",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = PrimaryBlack
            )
            Text(
                text = buildString {
                    val dateStr = req.requestDate.ifBlank {
                        if (req.requestedAtMillis > 0L) IstTime.formatMillisIst(req.requestedAtMillis) else "Just now"
                    }
                    append("Requested: $dateStr")
                    if (!req.reviewedByName.isNullOrBlank()) {
                        append(" • Reviewed by ${req.reviewedByName}")
                    }
                },
                style = MaterialTheme.typography.labelSmall,
                color = SecondaryText
            )

            if (!req.reviewNote.isNullOrBlank()) {
                Text(
                    text = "Note: ${req.reviewNote}",
                    style = MaterialTheme.typography.bodySmall,
                    color = SecondaryText
                )
            }

            if (status == JoinRequestStatus.PENDING) {
                if (allowReviewActions) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onReject,
                            enabled = !isBusy,
                            shape = TeamFlowButtonShape,
                            border = BorderStroke(1.dp, SoftRedText.copy(alpha = 0.45f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = SoftRedText),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("reject_join_request_${req.id}")
                        ) {
                            Icon(Icons.Outlined.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Reject", fontWeight = FontWeight.SemiBold)
                        }
                        Button(
                            onClick = onApprove,
                            enabled = !isBusy,
                            shape = TeamFlowButtonShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SoftGreenText,
                                contentColor = PureWhite
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("accept_join_request_${req.id}")
                        ) {
                            Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Accept", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = when (status) {
                            JoinRequestStatus.ACCEPTED -> Icons.Outlined.CheckCircle
                            JoinRequestStatus.REJECTED -> Icons.Outlined.Block
                            JoinRequestStatus.PENDING -> Icons.Outlined.HourglassEmpty
                        },
                        contentDescription = null,
                        tint = reqFg,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (status == JoinRequestStatus.ACCEPTED) {
                            "Added to $defaultWorkspaceName as Member"
                        } else {
                            "Request declined — not added to workspace"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = reqFg,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WorkspaceMemberCard(
    member: TeamMember,
    bundle: WorkspaceDataBundle,
    currentUserId: String,
    allowAdminActions: Boolean = true,
    allowInspect: Boolean = true,
    onInspect: () -> Unit,
    onRequestRoleChange: (MemberRole) -> Unit,
    onRequestOwnershipTransfer: () -> Unit,
    onRequestStatusChange: (AccountStatus) -> Unit,
    onRequestPermanentDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val perf = bundle.memberPerformance.firstOrNull { it.memberUid == member.uid }
    val effectiveRole = member.effectiveRole(bundle.team)
    val isOwnerMember = effectiveRole == MemberRole.OWNER
    val isAdminMember = effectiveRole == MemberRole.ADMIN
    val isActive = member.parsedStatus == AccountStatus.ACTIVE
    val canManageStatus = allowAdminActions &&
        bundle.isAdmin &&
        !isOwnerMember &&
        member.uid != currentUserId &&
        (bundle.isOwner || !effectiveRole.isPrivileged)
    val canOwnerChangeRole = allowAdminActions &&
        bundle.isOwner &&
        !isOwnerMember &&
        member.uid != currentUserId &&
        isActive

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
        modifier = modifier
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

            if (allowInspect || canOwnerChangeRole || canManageStatus) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (allowInspect) {
                        OutlinedButton(
                            onClick = onInspect,
                            shape = TeamFlowButtonShape,
                            border = BorderStroke(1.dp, SoftBorder),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = PrimaryBlack)
                        ) {
                            Text("Inspect")
                        }
                    }

                    if (canOwnerChangeRole) {
                        val nextRole = if (isAdminMember) MemberRole.MEMBER else MemberRole.ADMIN
                        OutlinedButton(
                            onClick = { onRequestRoleChange(nextRole) },
                            shape = TeamFlowButtonShape,
                            border = BorderStroke(1.dp, SoftBorder),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = PrimaryBlack),
                            modifier = Modifier.testTag("change_role_${member.uid}")
                        ) {
                            Text(if (isAdminMember) "Make Member" else "Make Admin")
                        }
                        OutlinedButton(
                            onClick = onRequestOwnershipTransfer,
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
                            onClick = { onRequestStatusChange(nextStatus) },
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
                                onClick = onRequestPermanentDelete,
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
}

@Composable
fun LegacyInvitationHistoryHeader(
    totalCount: Int,
    activePendingCount: Int,
    historicalInviteCount: Int,
    isBusy: Boolean,
    title: String = "Legacy Invitations ($totalCount)",
    onClearHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .widthIn(max = 820.dp)
            .fillMaxWidth()
            .padding(top = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        SectionHeader(
            title = title,
            subtitle = "$activePendingCount active pending • $historicalInviteCount historical",
            modifier = Modifier.weight(1f)
        )
        if (historicalInviteCount > 0) {
            OutlinedButton(
                onClick = onClearHistory,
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LegacyInvitationHistoryCard(
    invite: TeamInvitation,
    defaultWorkspaceName: String,
    appDownloadUrl: String,
    onRequestDelete: () -> Unit,
    onRefreshLink: () -> Unit,
    onRequestRevoke: () -> Unit,
    onNotifyMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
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
        modifier = modifier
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
                        onClick = onRequestDelete,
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
                text = "Workspace: ${invite.teamName.ifBlank { defaultWorkspaceName }} • Invited by ${invite.invitedByName.ifBlank { "Workspace Leader" }}",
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

                    OutlinedButton(
                        onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            clipboard?.setPrimaryClip(
                                ClipData.newPlainText("ISSAC TEAM TASK MANAGEMENT Invitation Link", clickableLink)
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
                                putExtra(Intent.EXTRA_SUBJECT, "Join ${invite.teamName.ifBlank { defaultWorkspaceName }} on ISSAC TEAM TASK MANAGEMENT")
                                putExtra(Intent.EXTRA_TEXT, "Join ${invite.teamName.ifBlank { defaultWorkspaceName }} on ISSAC TEAM TASK MANAGEMENT:\n$clickableLink")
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
                        onClick = onRefreshLink,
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
                        onClick = onRequestRevoke,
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun JoinRequestsExportCsvDialog(
    workspaceName: String,
    sortedJoinRequests: List<WorkspaceJoinRequest>,
    filteredJoinRequests: List<WorkspaceJoinRequest>,
    joinRequestStatusFilter: JoinRequestStatus?,
    onDismiss: () -> Unit,
    onSaveCsvRequested: (csvContent: String, fileName: String) -> Unit,
    onNotifyMessage: (String) -> Unit
) {
    val context = LocalContext.current
    var includeAllStatusesInExport by rememberSaveable(workspaceName) { mutableStateOf(true) }
    val requestsToExport = if (joinRequestStatusFilter != null && !includeAllStatusesInExport) {
        filteredJoinRequests
    } else {
        sortedJoinRequests
    }
    val exportFileName = remember(workspaceName) {
        JoinRequestsCsvExporter.buildDefaultFileName(workspaceName)
    }
    val pendingExportCount = requestsToExport.count { it.parsedStatus == JoinRequestStatus.PENDING }
    val acceptedExportCount = requestsToExport.count { it.parsedStatus == JoinRequestStatus.ACCEPTED }
    val rejectedExportCount = requestsToExport.count { it.parsedStatus == JoinRequestStatus.REJECTED }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PureWhite,
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier.testTag("export_join_requests_csv_dialog"),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Outlined.TableChart, contentDescription = null, tint = PrimaryBlack)
                Text(
                    text = "Export Join Requests CSV",
                    fontWeight = FontWeight.Bold,
                    color = PrimaryBlack
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Export ${requestsToExport.size} join request(s) for $workspaceName as a CSV file for reporting.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SecondaryText
                )

                if (joinRequestStatusFilter != null) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = includeAllStatusesInExport,
                            onClick = { includeAllStatusesInExport = true },
                            label = { Text("All Statuses (${sortedJoinRequests.size})") },
                            modifier = Modifier.testTag("export_scope_all_chip")
                        )
                        FilterChip(
                            selected = !includeAllStatusesInExport,
                            onClick = { includeAllStatusesInExport = false },
                            label = { Text("${joinRequestStatusFilter.label} Only (${filteredJoinRequests.size})") },
                            modifier = Modifier.testTag("export_scope_filtered_chip")
                        )
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PillBadge(
                        text = "Pending: $pendingExportCount",
                        containerColor = SoftOrangeContainer,
                        contentColor = SoftOrangeText
                    )
                    PillBadge(
                        text = "Accepted: $acceptedExportCount",
                        containerColor = SoftGreenContainer,
                        contentColor = SoftGreenText
                    )
                    PillBadge(
                        text = "Rejected: $rejectedExportCount",
                        containerColor = SoftRedContainer,
                        contentColor = SoftRedText
                    )
                }

                Surface(
                    color = SoftBackground,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, SoftBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "File Name",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = PrimaryBlack
                        )
                        Text(
                            text = exportFileName,
                            style = MaterialTheme.typography.labelSmall,
                            color = SecondaryText
                        )
                        Text(
                            text = "Columns: Request ID, Workspace, Name, Email, Status, Submitted At, Reviewing Admin, Reviewed At, Note",
                            style = MaterialTheme.typography.labelSmall,
                            color = SoftLavenderText
                        )
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        val res = JoinRequestsCsvExporter.createAndShareCsv(
                            context = context,
                            workspaceName = workspaceName,
                            requests = requestsToExport
                        )
                        onDismiss()
                        if (res.isSuccess) {
                            onNotifyMessage("Prepared CSV report (${requestsToExport.size} requests)")
                        } else {
                            onNotifyMessage(
                                res.exceptionOrNull()?.localizedMessage ?: "Failed to share CSV report"
                            )
                        }
                    },
                    enabled = requestsToExport.isNotEmpty(),
                    shape = TeamFlowButtonShape,
                    border = BorderStroke(1.dp, SoftBorder),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = PrimaryBlack),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("share_join_requests_csv_button")
                ) {
                    Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Share CSV")
                }

                Button(
                    onClick = {
                        val csv = JoinRequestsCsvExporter.buildCsvContent(
                            requests = requestsToExport,
                            defaultWorkspaceName = workspaceName
                        )
                        onDismiss()
                        onSaveCsvRequested(csv, exportFileName)
                    },
                    enabled = requestsToExport.isNotEmpty(),
                    shape = TeamFlowButtonShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PrimaryBlack,
                        contentColor = PureWhite
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("save_join_requests_csv_device_button")
                ) {
                    Icon(Icons.Outlined.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Save CSV")
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("cancel_csv_export_dialog_button")
            ) {
                Text("Cancel", color = SecondaryText)
            }
        }
    )
}

@Composable
fun InspectMemberPortfolioDialog(
    member: TeamMember,
    bundle: WorkspaceDataBundle,
    onDismiss: () -> Unit
) {
    val memberTasks = bundle.tasks.filter { !it.archived && member.uid in it.assigneeUids }
    val memberUpdates = bundle.dailyUpdates.filter { it.memberUid == member.uid }
    AlertDialog(
        onDismissRequest = onDismiss,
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
            TextButton(onClick = onDismiss, shape = TeamFlowButtonShape) {
                Text("Close", color = PrimaryBlack, fontWeight = FontWeight.SemiBold)
            }
        }
    )
}
