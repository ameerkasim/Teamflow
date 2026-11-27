package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MarkEmailRead
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.firebase.UiState
import com.example.data.model.InvitationStatus
import com.example.data.model.MemberRole
import com.example.data.repository.ResolvedInvitePreview
import com.example.ui.components.PillBadge
import com.example.ui.theme.BorderSlate
import com.example.ui.theme.DangerContainer
import com.example.ui.theme.DangerRed
import com.example.ui.theme.ForestGreen
import com.example.ui.theme.ForestGreenContainer
import com.example.ui.theme.InfoBlue
import com.example.ui.theme.InfoContainer
import com.example.ui.theme.PremiumGoldContainer
import com.example.ui.theme.PremiumGoldDark
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SuccessContainer
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningContainer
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
    onOpenWorkspace: (String) -> Unit,
    onSwitchAccount: () -> Unit,
    onClose: () -> Unit
) {
    BackHandler { onClose() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
            .testTag("invitation_accept_screen")
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxSize()
                .align(Alignment.TopCenter)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.testTag("invite_accept_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                    Text(
                        text = "Workspace Invitation",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
                PillBadge(
                    text = "TeamFlow",
                    containerColor = ForestGreenContainer,
                    contentColor = ForestGreen
                )
            }

            when (previewState) {
                null, is UiState.Loading -> {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, BorderSlate),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(color = ForestGreen)
                            Text(
                                text = "Verifying invitation link...",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                is UiState.Error -> {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, DangerRed.copy(alpha = 0.4f)),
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
                                Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = DangerRed)
                                Text(
                                    text = "Invitation Unavailable",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = DangerRed
                                )
                            }
                            Text(
                                text = previewState.message,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                OutlinedButton(
                                    onClick = onRetry,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Retry")
                                }
                                Button(
                                    onClick = onClose,
                                    modifier = Modifier.weight(1f)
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
                        InvitationStatus.PENDING -> WarningContainer to WarningAmber
                        InvitationStatus.ACCEPTED -> SuccessContainer to SuccessGreen
                        InvitationStatus.DECLINED -> DangerContainer to DangerRed
                        InvitationStatus.REVOKED -> DangerContainer to DangerRed
                        InvitationStatus.EXPIRED -> DangerContainer to DangerRed
                    }

                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, BorderSlate),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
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
                                    Icon(Icons.Rounded.MarkEmailRead, contentDescription = null, tint = ForestGreen)
                                    Text(
                                        text = lookup.teamName,
                                        style = MaterialTheme.typography.headlineSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                PillBadge(
                                    text = effectiveStatus.label,
                                    containerColor = statusBg,
                                    contentColor = statusFg
                                )
                            }

                            lookup.workspaceDescription?.takeIf { it.isNotBlank() }?.let { desc ->
                                Text(
                                    text = desc,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Surface(
                                color = MaterialTheme.colorScheme.background,
                                shape = MaterialTheme.shapes.medium,
                                border = BorderStroke(1.dp, BorderSlate),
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
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        PillBadge(
                                            text = role.label,
                                            containerColor = if (role == MemberRole.ADMIN) PremiumGoldContainer else InfoContainer,
                                            contentColor = if (role == MemberRole.ADMIN) PremiumGoldDark else InfoBlue
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "Invited By",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = lookup.invitedByName.ifBlank { "Workspace Leader" },
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "Invited Account",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = if (preview.emailMatches) lookup.invitedEmail else InviteTokenHelper.maskEmail(lookup.invitedEmail),
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    if (lookup.expiresAtMillis > 0L) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = "Expires",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                text = IstTime.formatMillisIst(lookup.expiresAtMillis),
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                        }
                                    }
                                }
                            }

                            when {
                                preview.alreadyMember -> {
                                    Surface(
                                        color = SuccessContainer,
                                        shape = MaterialTheme.shapes.medium,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = SuccessGreen)
                                            Text(
                                                text = "You are already a member of ${lookup.teamName}.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = SuccessGreen,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                    Button(
                                        onClick = { onOpenWorkspace(lookup.teamId) },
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
                                        color = DangerContainer,
                                        shape = MaterialTheme.shapes.medium,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = reasonMsg,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = DangerRed,
                                            modifier = Modifier.padding(12.dp)
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = onClose,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("Return to TeamFlow")
                                    }
                                }

                                !preview.emailMatches -> {
                                    Surface(
                                        color = DangerContainer,
                                        shape = MaterialTheme.shapes.medium,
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
                                                color = DangerRed
                                            )
                                            Text(
                                                text = "You are currently signed in as $currentUserEmail, which does not match the invited email (${InviteTokenHelper.maskEmail(lookup.invitedEmail)}).",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = DangerRed
                                            )
                                        }
                                    }
                                    OutlinedButton(
                                        onClick = onSwitchAccount,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                    ) {
                                        Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text("Switch Google Account")
                                    }
                                }

                                else -> {
                                    Text(
                                        text = "Signed in as $currentUserEmail. Accepting adds you to ${lookup.teamName} as ${role.label}.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Button(
                                        onClick = onAccept,
                                        enabled = !isBusy,
                                        colors = ButtonDefaults.buttonColors(containerColor = ForestGreen),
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
                                            Icon(Icons.Rounded.GroupAdd, contentDescription = null)
                                            Spacer(Modifier.width(8.dp))
                                            Text("Accept Invitation & Open Workspace", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    OutlinedButton(
                                        onClick = onDecline,
                                        enabled = !isBusy,
                                        border = BorderStroke(1.dp, DangerRed),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = DangerRed),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("decline_invite_token_button")
                                    ) {
                                        Icon(Icons.Rounded.Close, contentDescription = null)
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

@Composable
fun JoinByInviteLinkDialog(
    onDismiss: () -> Unit,
    onSubmitToken: (String) -> Unit
) {
    var rawInput by rememberSaveable { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.Link, contentDescription = null, tint = ForestGreen)
                Text("Join via Invite Link", fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Paste a TeamFlow invitation link (teamflow://invite?token=... or https://teamflow.app/invite?token=...) or invitation token.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = rawInput,
                    onValueChange = { rawInput = it; errorText = null },
                    label = { Text("Invitation Link or Token *") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("join_invite_link_input")
                )
                errorText?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = DangerRed)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val token = InviteTokenHelper.extractTokenFromInput(rawInput)
                    if (token.isNullOrBlank()) {
                        errorText = "Enter a valid TeamFlow invitation link or token."
                    } else {
                        onSubmitToken(token)
                    }
                },
                modifier = Modifier.testTag("verify_invite_link_button")
            ) {
                Text("Review Invite")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
