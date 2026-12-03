package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.GroupAdd
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MarkEmailRead
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.firebase.UiState
import com.example.data.model.InvitationStatus
import com.example.data.model.JoinRequestStatus
import com.example.data.model.MemberRole
import com.example.data.repository.ResolvedInvitePreview
import com.example.ui.components.CameraQrScannerDialog
import com.example.ui.components.PastelHeroBrush
import com.example.ui.components.PillBadge
import com.example.ui.components.TeamFlowButtonShape
import com.example.ui.components.TeamFlowCardShape
import com.example.util.QrCodeScannerHelper
import kotlinx.coroutines.launch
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
import com.example.ui.theme.SoftRedContainer
import com.example.ui.theme.SoftRedText
import com.example.util.InviteTokenHelper
import com.example.util.IstTime

@Composable
fun InvitationAcceptScreen(
    previewState: UiState<ResolvedInvitePreview>?,
    currentUserEmail: String,
    isBusy: Boolean,
    onRetry: () -> Unit,
    onAccept: () -> Unit,
    onDecline: () -> Unit,
    onSubmitJoinRequest: (teamId: String, teamName: String) -> Unit = { _, _ -> },
    onOpenWorkspace: (String) -> Unit,
    onSwitchAccount: () -> Unit,
    onClose: () -> Unit,
    isAuthenticated: Boolean = true,
    onSignInToJoin: () -> Unit = {}
) {
    BackHandler { onClose() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SoftBackground)
            .safeDrawingPadding()
            .testTag("invitation_accept_screen")
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 580.dp)
                .fillMaxSize()
                .align(Alignment.TopCenter)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("invite_accept_back_button")
                ) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = PrimaryBlack)
                }
                Image(
                    painter = painterResource(id = R.drawable.ic_issac_ttm_logo),
                    contentDescription = "ISSAC TEAM TASK MANAGEMENT official logo",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .testTag("invite_brand_logo")
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Workspace Invitation",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = PrimaryBlack
                    )
                    PillBadge(
                        text = "ISSAC TEAM TASK MANAGEMENT",
                        containerColor = SoftLavender,
                        contentColor = SoftLavenderText
                    )
                }
            }

            when (previewState) {
                null, is UiState.Loading -> {
                    Card(
                        shape = TeamFlowCardShape,
                        colors = CardDefaults.cardColors(containerColor = PureWhite),
                        border = BorderStroke(1.dp, SoftBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(color = PrimaryBlack)
                            Text(
                                text = "Verifying invitation link...",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = PrimaryBlack
                            )
                        }
                    }
                }

                is UiState.Error -> {
                    Card(
                        shape = TeamFlowCardShape,
                        colors = CardDefaults.cardColors(containerColor = PureWhite),
                        border = BorderStroke(1.dp, SoftRedText.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Outlined.ErrorOutline, contentDescription = null, tint = SoftRedText)
                                Text(
                                    text = "Invitation Unavailable",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = SoftRedText
                                )
                            }
                            Text(
                                text = previewState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = PrimaryBlack
                            )
                            if (!isAuthenticated) {
                                Button(
                                    onClick = onSignInToJoin,
                                    enabled = !isBusy,
                                    shape = TeamFlowButtonShape,
                                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlack, contentColor = PureWhite),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("sign_in_to_request_join_button")
                                ) {
                                    if (isBusy) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(20.dp),
                                            color = PureWhite,
                                            strokeWidth = 2.dp
                                        )
                                    } else {
                                        Icon(Icons.Outlined.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text("Sign in with Google")
                                    }
                                }
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                OutlinedButton(
                                    onClick = onRetry,
                                    shape = TeamFlowButtonShape,
                                    border = BorderStroke(1.dp, SoftBorder),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = PrimaryBlack),
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                ) {
                                    Text("Retry")
                                }
                                Button(
                                    onClick = onClose,
                                    shape = TeamFlowButtonShape,
                                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlack, contentColor = PureWhite),
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                ) {
                                    Text("Close")
                                }
                            }
                        }
                    }
                }

                is UiState.Success -> {
                    val preview = previewState.data
                    val lookup = preview.lookup
                    val effectiveStatus = lookup.effectiveStatus()
                    val role = lookup.parsedRole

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
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(PastelHeroBrush)
                                    .padding(20.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Outlined.MarkEmailRead, contentDescription = null, tint = PrimaryBlack)
                                        Text(
                                            text = lookup.teamName,
                                            style = MaterialTheme.typography.headlineSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = PrimaryBlack
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    PillBadge(
                                        text = effectiveStatus.label,
                                        containerColor = statusBg,
                                        contentColor = statusFg
                                    )
                                }
                            }

                            Column(
                                modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                lookup.workspaceDescription?.takeIf { it.isNotBlank() }?.let { desc ->
                                    Text(
                                        text = desc,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = SecondaryText
                                    )
                                }

                                Surface(
                                    color = SoftBackground,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, SoftBorder),
                                    modifier = Modifier.fillMaxWidth()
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
                                                text = "Assigned Role",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = SecondaryText
                                            )
                                            PillBadge(
                                                text = role.label,
                                                containerColor = if (role == MemberRole.ADMIN) SoftLavender else SoftBlueContainer,
                                                contentColor = if (role == MemberRole.ADMIN) SoftLavenderText else SoftBlueText
                                            )
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = "Invited By",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = SecondaryText
                                            )
                                            Text(
                                                text = lookup.invitedByName.ifBlank { "Workspace Leader" },
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = PrimaryBlack
                                            )
                                        }
                                        if (lookup.isShareable || lookup.invitedEmail.isBlank()) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = "Access Type",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = SecondaryText
                                                )
                                                Text(
                                                    text = "Shareable Link (Admin Approval)",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = PrimaryBlack
                                                )
                                            }
                                        } else {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = "Invited Account",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = SecondaryText
                                                )
                                                Text(
                                                    text = if (preview.emailMatches) lookup.invitedEmail else InviteTokenHelper.maskEmail(lookup.invitedEmail),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = PrimaryBlack
                                                )
                                            }
                                        }
                                        if (lookup.expiresAtMillis > 0L) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = "Expires",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = SecondaryText
                                                )
                                                Text(
                                                    text = IstTime.formatMillisIst(lookup.expiresAtMillis),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = PrimaryBlack
                                                )
                                            }
                                        }
                                    }
                                }

                                when {
                                    preview.alreadyMember -> {
                                        Surface(
                                            color = SoftGreenContainer,
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(12.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = SoftGreenText)
                                                Text(
                                                    text = "You are already a member of ${lookup.teamName}.",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = SoftGreenText,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                        }
                                        Button(
                                            onClick = { onOpenWorkspace(lookup.teamId) },
                                            shape = TeamFlowButtonShape,
                                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlack, contentColor = PureWhite),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(48.dp)
                                                .testTag("open_joined_workspace_button")
                                        ) {
                                            Text("Open ${lookup.teamName}")
                                        }
                                    }

                                    effectiveStatus != InvitationStatus.PENDING -> {
                                        val reasonMsg = when (effectiveStatus) {
                                            InvitationStatus.EXPIRED -> "This invitation link has expired. Ask the workspace Owner or Admin to generate a refreshed link."
                                            InvitationStatus.REVOKED -> "This invitation was revoked by a workspace Admin."
                                            InvitationStatus.ACCEPTED -> "This invitation link has already been accepted."
                                            InvitationStatus.DECLINED -> "This invitation has already been declined."
                                            InvitationStatus.PENDING -> ""
                                        }
                                        Surface(
                                            color = SoftRedContainer,
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = reasonMsg,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = SoftRedText,
                                                modifier = Modifier.padding(12.dp)
                                            )
                                        }
                                        OutlinedButton(
                                            onClick = onClose,
                                            shape = TeamFlowButtonShape,
                                            border = BorderStroke(1.dp, SoftBorder),
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = PrimaryBlack),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text("Return to ISSAC TEAM TASK MANAGEMENT")
                                        }
                                    }

                                    !isAuthenticated -> {
                                        Surface(
                                            color = SoftLavender.copy(alpha = 0.55f),
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = if (lookup.isShareable || lookup.invitedEmail.isBlank()) {
                                                    "Sign in with Google or create an ISSAC TEAM TASK MANAGEMENT account before submitting a join request to ${lookup.teamName}."
                                                } else {
                                                    "Sign in with Google using the invited email address to accept this invitation to ${lookup.teamName}."
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = PrimaryBlack,
                                                modifier = Modifier.padding(12.dp)
                                            )
                                        }
                                        Button(
                                            onClick = onSignInToJoin,
                                            enabled = !isBusy,
                                            shape = TeamFlowButtonShape,
                                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlack, contentColor = PureWhite),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(50.dp)
                                                .testTag("sign_in_to_request_join_button")
                                        ) {
                                            if (isBusy) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(20.dp),
                                                    color = PureWhite,
                                                    strokeWidth = 2.dp
                                                )
                                            } else {
                                                Icon(Icons.Outlined.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.width(8.dp))
                                                Text("Sign in with Google to Request Access", fontWeight = FontWeight.Bold)
                                            }
                                        }
                                        OutlinedButton(
                                            onClick = onClose,
                                            shape = TeamFlowButtonShape,
                                            border = BorderStroke(1.dp, SoftBorder),
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = PrimaryBlack),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(48.dp)
                                        ) {
                                            Text("Cancel")
                                        }
                                    }

                                    lookup.isShareable || lookup.invitedEmail.isBlank() -> {
                                        val existing = preview.existingRequest
                                        when {
                                            existing != null && existing.parsedStatus == JoinRequestStatus.PENDING -> {
                                                Surface(
                                                    color = SoftOrangeContainer,
                                                    shape = RoundedCornerShape(14.dp),
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    Column(
                                                        modifier = Modifier.padding(14.dp),
                                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        Row(
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                        ) {
                                                            Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = SoftOrangeText)
                                                            Text(
                                                                text = "Join Request Pending Approval",
                                                                style = MaterialTheme.typography.labelLarge,
                                                                fontWeight = FontWeight.Bold,
                                                                color = SoftOrangeText
                                                            )
                                                        }
                                                        Text(
                                                            text = "Your request to join ${lookup.teamName} was submitted on ${IstTime.formatMillisIst(existing.createdAtMillis)}. Waiting for workspace Owner or Admin approval.",
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = SoftOrangeText
                                                        )
                                                    }
                                                }
                                                OutlinedButton(
                                                    onClick = onClose,
                                                    shape = TeamFlowButtonShape,
                                                    border = BorderStroke(1.dp, SoftBorder),
                                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = PrimaryBlack),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(48.dp)
                                                ) {
                                                    Text("Return to ISSAC TEAM TASK MANAGEMENT")
                                                }
                                            }

                                            existing != null && existing.parsedStatus == JoinRequestStatus.ACCEPTED -> {
                                                Surface(
                                                    color = SoftGreenContainer,
                                                    shape = RoundedCornerShape(14.dp),
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(14.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                    ) {
                                                        Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = SoftGreenText)
                                                        Text(
                                                            text = "Your join request has been approved!",
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = SoftGreenText,
                                                            fontWeight = FontWeight.SemiBold
                                                        )
                                                    }
                                                }
                                                Button(
                                                    onClick = { onOpenWorkspace(lookup.teamId) },
                                                    shape = TeamFlowButtonShape,
                                                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlack, contentColor = PureWhite),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(48.dp)
                                                        .testTag("open_joined_workspace_button")
                                                ) {
                                                    Text("Open ${lookup.teamName}")
                                                }
                                            }

                                            existing != null && existing.parsedStatus == JoinRequestStatus.REJECTED -> {
                                                Surface(
                                                    color = SoftRedContainer,
                                                    shape = RoundedCornerShape(14.dp),
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    Column(
                                                        modifier = Modifier.padding(14.dp),
                                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        Text(
                                                            text = "Join Request Declined",
                                                            style = MaterialTheme.typography.labelLarge,
                                                            fontWeight = FontWeight.Bold,
                                                            color = SoftRedText
                                                        )
                                                        Text(
                                                            text = if (existing.adminReviewNote.isNotBlank())
                                                                "Declined note: ${existing.adminReviewNote}"
                                                            else
                                                                "Your request to join ${lookup.teamName} was declined by the workspace administrator.",
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = SoftRedText
                                                        )
                                                    }
                                                }
                                                Button(
                                                    onClick = { onSubmitJoinRequest(lookup.teamId, lookup.teamName) },
                                                    enabled = !isBusy,
                                                    shape = TeamFlowButtonShape,
                                                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlack, contentColor = PureWhite),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(50.dp)
                                                        .testTag("submit_join_request_button")
                                                ) {
                                                    if (isBusy) {
                                                        CircularProgressIndicator(
                                                            modifier = Modifier.size(20.dp),
                                                            color = PureWhite,
                                                            strokeWidth = 2.dp
                                                        )
                                                    } else {
                                                        Icon(Icons.Outlined.GroupAdd, contentDescription = null)
                                                        Spacer(Modifier.width(8.dp))
                                                        Text("Submit New Join Request", fontWeight = FontWeight.Bold)
                                                    }
                                                }
                                            }

                                            else -> {
                                                Text(
                                                    text = "Signed in as $currentUserEmail. Submit a request to join ${lookup.teamName}. A workspace administrator will review and approve your request.",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = SecondaryText
                                                )
                                                Button(
                                                    onClick = { onSubmitJoinRequest(lookup.teamId, lookup.teamName) },
                                                    enabled = !isBusy,
                                                    shape = TeamFlowButtonShape,
                                                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlack, contentColor = PureWhite),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(50.dp)
                                                        .testTag("submit_join_request_button")
                                                ) {
                                                    if (isBusy) {
                                                        CircularProgressIndicator(
                                                            modifier = Modifier.size(20.dp),
                                                            color = PureWhite,
                                                            strokeWidth = 2.dp
                                                        )
                                                    } else {
                                                        Icon(Icons.Outlined.GroupAdd, contentDescription = null)
                                                        Spacer(Modifier.width(8.dp))
                                                        Text("Request to Join Workspace", fontWeight = FontWeight.Bold)
                                                    }
                                                }
                                                OutlinedButton(
                                                    onClick = onClose,
                                                    shape = TeamFlowButtonShape,
                                                    border = BorderStroke(1.dp, SoftBorder),
                                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = PrimaryBlack),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(48.dp)
                                                ) {
                                                    Text("Cancel")
                                                }
                                            }
                                        }
                                    }

                                    !preview.emailMatches -> {
                                        Surface(
                                            color = SoftRedContainer,
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(12.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = "Google Account Mismatch",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = FontWeight.Bold,
                                                    color = SoftRedText
                                                )
                                                Text(
                                                    text = "You are currently signed in as $currentUserEmail, which does not match the invited email (${InviteTokenHelper.maskEmail(lookup.invitedEmail)}).",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = SoftRedText
                                                )
                                            }
                                        }
                                        OutlinedButton(
                                            onClick = onSwitchAccount,
                                            shape = TeamFlowButtonShape,
                                            border = BorderStroke(1.dp, SoftBorder),
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = PrimaryBlack),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(48.dp)
                                        ) {
                                            Icon(Icons.AutoMirrored.Outlined.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(8.dp))
                                            Text("Switch Google Account")
                                        }
                                    }

                                    else -> {
                                        Text(
                                            text = "Signed in as $currentUserEmail. Accepting adds you to ${lookup.teamName} as ${role.label}.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = SecondaryText
                                        )
                                        Button(
                                            onClick = onAccept,
                                            enabled = !isBusy,
                                            shape = TeamFlowButtonShape,
                                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlack, contentColor = PureWhite),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(50.dp)
                                                .testTag("accept_invite_token_button")
                                        ) {
                                            if (isBusy) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(20.dp),
                                                    color = PureWhite,
                                                    strokeWidth = 2.dp
                                                )
                                            } else {
                                                Icon(Icons.Outlined.GroupAdd, contentDescription = null)
                                                Spacer(Modifier.width(8.dp))
                                                Text("Accept Invitation & Open Workspace", fontWeight = FontWeight.Bold)
                                            }
                                        }
                                        OutlinedButton(
                                            onClick = onDecline,
                                            enabled = !isBusy,
                                            shape = TeamFlowButtonShape,
                                            border = BorderStroke(1.dp, SoftRedText.copy(alpha = 0.5f)),
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = SoftRedText),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(48.dp)
                                                .testTag("decline_invite_token_button")
                                        ) {
                                            Icon(Icons.Outlined.Close, contentDescription = null)
                                            Spacer(Modifier.width(6.dp))
                                            Text("Decline Invitation")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun JoinByInviteLinkDialog(
    onDismiss: () -> Unit,
    onSubmitToken: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var rawInput by rememberSaveable { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }
    var showCameraScanner by rememberSaveable { mutableStateOf(false) }
    var isDecodingImage by remember { mutableStateOf(false) }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            errorText = null
            showCameraScanner = true
        } else {
            errorText = "Camera permission is required to scan QR codes. You can still upload a QR code image or paste an invite link below."
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isDecodingImage = true
            errorText = null
            val res = QrCodeScannerHelper.decodeTeamFlowInviteFromUri(context, uri)
            isDecodingImage = false
            res.onSuccess { token ->
                onSubmitToken(token)
            }.onFailure { err ->
                errorText = err.localizedMessage
                    ?: "The selected image does not contain a valid ISSAC TEAM TASK MANAGEMENT invitation QR code."
            }
        }
    }

    if (showCameraScanner) {
        CameraQrScannerDialog(
            onDismiss = { showCameraScanner = false },
            onInviteTokenDetected = { token ->
                showCameraScanner = false
                onSubmitToken(token)
            }
        )
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PureWhite,
        shape = RoundedCornerShape(20.dp),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Outlined.GroupAdd, contentDescription = null, tint = PrimaryBlack)
                Text("Join Workspace", fontWeight = FontWeight.Bold, color = PrimaryBlack)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Scan a workspace invitation QR code, upload a QR image from your gallery, or paste the invitation link.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SecondaryText
                )

                Button(
                    onClick = {
                        errorText = null
                        val hasPermission = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.CAMERA
                        ) == PackageManager.PERMISSION_GRANTED
                        if (hasPermission) {
                            showCameraScanner = true
                        } else {
                            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                        }
                    },
                    enabled = !isDecodingImage,
                    shape = TeamFlowButtonShape,
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlack, contentColor = PureWhite),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("join_scan_qr_button")
                ) {
                    Icon(Icons.Outlined.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Scan QR Code", fontWeight = FontWeight.SemiBold)
                }

                OutlinedButton(
                    onClick = {
                        errorText = null
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    enabled = !isDecodingImage,
                    shape = TeamFlowButtonShape,
                    border = BorderStroke(1.dp, SoftBorder),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = PrimaryBlack),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("join_upload_qr_button")
                ) {
                    if (isDecodingImage) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = PrimaryBlack,
                            strokeWidth = 2.dp
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Reading QR Code...", fontWeight = FontWeight.SemiBold)
                    } else {
                        Icon(Icons.Outlined.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Upload QR Code Image", fontWeight = FontWeight.SemiBold)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HorizontalDivider(modifier = Modifier.weight(1f), color = SoftBorder)
                    Text(
                        text = "or paste link",
                        style = MaterialTheme.typography.labelSmall,
                        color = SecondaryText
                    )
                    HorizontalDivider(modifier = Modifier.weight(1f), color = SoftBorder)
                }

                OutlinedTextField(
                    value = rawInput,
                    onValueChange = { rawInput = it; errorText = null },
                    label = { Text("Invitation Link or Token") },
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = PrimaryBlack,
                        unfocusedBorderColor = SoftBorder,
                        focusedContainerColor = SoftBackground,
                        unfocusedContainerColor = SoftBackground,
                        focusedLabelColor = PrimaryBlack
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("join_invite_link_input")
                )

                errorText?.let { msg ->
                    Surface(
                        color = SoftRedContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = SoftRedText,
                            modifier = Modifier
                                .padding(10.dp)
                                .testTag("join_qr_error_text")
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val token = InviteTokenHelper.extractTokenFromInput(rawInput)
                    if (token.isNullOrBlank()) {
                        errorText = "Enter a valid ISSAC TEAM TASK MANAGEMENT invitation link or token."
                    } else {
                        onSubmitToken(token)
                    }
                },
                enabled = !isDecodingImage,
                shape = TeamFlowButtonShape,
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlack, contentColor = PureWhite),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("verify_invite_link_button")
            ) {
                Text("Review Invite")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                shape = TeamFlowButtonShape,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Cancel", color = SecondaryText)
            }
        }
    )
}
