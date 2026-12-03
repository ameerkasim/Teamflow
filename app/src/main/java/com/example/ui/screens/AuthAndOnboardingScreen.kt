package com.example.ui.screens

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.AddBusiness
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.GroupAdd
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MarkEmailRead
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import com.example.R
import com.example.data.auth.onGoogleSignInClicked
import com.example.data.model.Team
import com.example.ui.components.PastelHeroBrush
import com.example.ui.components.TeamFlowButtonShape
import com.example.ui.components.TeamFlowCardShape
import com.example.ui.theme.LimeGreen
import com.example.ui.theme.LimeGreenText
import com.example.ui.theme.PrimaryBlack
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SoftBackground
import com.example.ui.theme.SoftBorder
import com.example.ui.theme.SoftLavender
import com.example.ui.theme.SoftLavenderText
import com.example.ui.theme.SoftPeach
import com.example.ui.theme.SoftPink
import com.example.ui.theme.SoftPinkText
import com.example.ui.theme.SoftRedContainer
import com.example.ui.theme.SoftRedText

@Composable
fun AuthScreen(
    hasPendingInvite: Boolean = false,
    onAuthSuccess: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SoftBackground)
            .safeDrawingPadding(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 540.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Hero Banner Card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(216.dp)
                    .clip(RoundedCornerShape(22.dp))
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_teamflow_hero),
                    contentDescription = "ISSAC TEAM TASK MANAGEMENT workspace banner",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    SoftPeach.copy(alpha = 0.25f),
                                    PrimaryBlack.copy(alpha = 0.86f)
                                )
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_issac_ttm_logo),
                            contentDescription = "ISSAC TEAM TASK MANAGEMENT official logo",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .size(46.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .testTag("auth_brand_logo")
                        )
                        Surface(
                            color = LimeGreen,
                            shape = RoundedCornerShape(50)
                        ) {
                            Text(
                                text = "PRIVATE WORKSPACE",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = LimeGreenText,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                    Text(
                        text = "ISSAC TEAM TASK MANAGEMENT",
                        style = MaterialTheme.typography.displayLarge.copy(
                            fontSize = 21.sp,
                            lineHeight = 26.sp
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        color = PureWhite,
                        modifier = Modifier.testTag("auth_brand_title")
                    )
                    Text(
                        text = "Tasks, daily updates, approvals, and PDF reports for focused small teams.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = PureWhite.copy(alpha = 0.88f)
                    )
                }
            }

            if (hasPendingInvite) {
                Card(
                    shape = TeamFlowCardShape,
                    colors = CardDefaults.cardColors(containerColor = SoftLavender.copy(alpha = 0.7f)),
                    border = BorderStroke(1.dp, SoftLavenderText.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Outlined.MarkEmailRead, contentDescription = null, tint = SoftLavenderText)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Workspace Invitation Detected",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = PrimaryBlack
                            )
                            Text(
                                text = "Sign in with Google using the invited email address to review and join the workspace.",
                                style = MaterialTheme.typography.bodySmall,
                                color = PrimaryBlack.copy(alpha = 0.8f)
                            )
                        }
                    }
                }
            }

            // Feature Highlights Card
            Card(
                shape = TeamFlowCardShape,
                colors = CardDefaults.cardColors(containerColor = PureWhite),
                border = BorderStroke(1.dp, SoftBorder),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "Workspace Capabilities",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = PrimaryBlack
                    )
                    AuthHighlightRow(
                        icon = Icons.Outlined.TaskAlt,
                        iconBg = SoftPeach,
                        iconTint = PrimaryBlack,
                        title = "Structured Task Lifecycles",
                        subtitle = "Assign, track, submit revisions, and approve with full audit history."
                    )
                    AuthHighlightRow(
                        icon = Icons.Outlined.CheckCircle,
                        iconBg = SoftPink,
                        iconTint = SoftPinkText,
                        title = "Daily Updates & Weekly Reports",
                        subtitle = "IST-aligned daily check-ins, analytics charts, and instant A4 PDF exports."
                    )
                    AuthHighlightRow(
                        icon = Icons.Outlined.VerifiedUser,
                        iconBg = SoftLavender,
                        iconTint = SoftLavenderText,
                        title = "Role-Isolated Access Control",
                        subtitle = "Verified Google authentication with Admin and Member permission boundaries."
                    )
                }
            }

            errorMessage?.let { msg ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = SoftRedContainer),
                    border = BorderStroke(1.dp, SoftRedText.copy(alpha = 0.25f)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = SoftRedText,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }

            // Google Sign-In CTA
            Button(
                onClick = {
                    isLoading = true
                    errorMessage = null
                    onGoogleSignInClicked(
                        context = context,
                        credentialManager = credentialManager,
                        onAuthSuccess = {
                            isLoading = false
                            onAuthSuccess()
                        },
                        onAuthError = { msg ->
                            isLoading = false
                            errorMessage = msg
                        },
                        scope = scope,
                        onAuthCancelled = {
                            isLoading = false
                        }
                    )
                },
                enabled = !isLoading,
                shape = TeamFlowButtonShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = PrimaryBlack,
                    contentColor = PureWhite
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("google_sign_in_button")
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        color = PureWhite,
                        strokeWidth = 2.dp
                    )
                    Spacer(Modifier.width(10.dp))
                    Text("Signing in...", color = PureWhite)
                } else {
                    Icon(Icons.Outlined.Lock, contentDescription = null, tint = LimeGreen)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "Sign in with Google",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Text(
                text = "Team leaders can create a workspace; invited members join automatically with their Google email.",
                style = MaterialTheme.typography.bodySmall,
                color = SecondaryText
            )
        }
    }
}

@Composable
private fun AuthHighlightRow(
    icon: ImageVector,
    iconBg: Color,
    iconTint: Color,
    title: String,
    subtitle: String
) {
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            color = iconBg,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.size(38.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = PrimaryBlack)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = SecondaryText
            )
        }
    }
}

@Composable
fun WorkspaceOnboardingScreen(
    userName: String,
    userEmail: String,
    pendingInvites: List<Team>,
    isBusy: Boolean,
    onAcceptInvite: (Team) -> Unit,
    onJoinByToken: (String) -> Unit = {},
    onCreateWorkspace: (name: String, description: String?, weeklyTargetHours: Long) -> Unit,
    onSignOut: () -> Unit
) {
    var workspaceName by rememberSaveable { mutableStateOf("") }
    var description by rememberSaveable { mutableStateOf("") }
    var targetHours by rememberSaveable { mutableStateOf("40") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var showJoinLinkDialog by remember { mutableStateOf(false) }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = PrimaryBlack,
        unfocusedBorderColor = SoftBorder,
        focusedContainerColor = SoftBackground,
        unfocusedContainerColor = SoftBackground,
        focusedLabelColor = PrimaryBlack
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SoftBackground)
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier.widthIn(max = 580.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Card(
                shape = TeamFlowCardShape,
                colors = CardDefaults.cardColors(containerColor = PureWhite),
                border = BorderStroke(1.dp, SoftBorder),
                modifier = Modifier.fillMaxWidth()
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
                        Row(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.ic_issac_ttm_logo),
                                contentDescription = "ISSAC TEAM TASK MANAGEMENT official logo",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .testTag("onboarding_brand_logo")
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Welcome, $userName",
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = PrimaryBlack
                                )
                                Text(
                                    text = userEmail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = PrimaryBlack.copy(alpha = 0.76f)
                                )
                            }
                        }
                        TextButton(onClick = onSignOut, shape = TeamFlowButtonShape) {
                            Icon(Icons.AutoMirrored.Outlined.Logout, contentDescription = "Sign out", tint = PrimaryBlack)
                            Spacer(Modifier.width(4.dp))
                            Text("Sign Out", color = PrimaryBlack)
                        }
                    }
                }
            }

            if (pendingInvites.isNotEmpty()) {
                Card(
                    shape = TeamFlowCardShape,
                    colors = CardDefaults.cardColors(containerColor = SoftPeach.copy(alpha = 0.5f)),
                    border = BorderStroke(1.dp, SoftBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Outlined.MarkEmailRead, contentDescription = null, tint = PrimaryBlack)
                            Text(
                                text = "Pending Team Invitations (${pendingInvites.size})",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = PrimaryBlack
                            )
                        }
                        pendingInvites.forEach { team ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = PureWhite),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, SoftBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = team.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = PrimaryBlack
                                        )
                                        Text(
                                            text = "Invited by ${team.adminEmail}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = SecondaryText
                                        )
                                    }
                                    Button(
                                        onClick = { onAcceptInvite(team) },
                                        enabled = !isBusy,
                                        shape = TeamFlowButtonShape,
                                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlack, contentColor = PureWhite),
                                        modifier = Modifier.testTag("accept_invite_button")
                                    ) {
                                        Icon(Icons.Outlined.GroupAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Join")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = { showJoinLinkDialog = true },
                shape = TeamFlowButtonShape,
                border = BorderStroke(1.dp, SoftBorder),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = PureWhite,
                    contentColor = PrimaryBlack
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("onboarding_join_via_link_button")
            ) {
                Icon(Icons.Outlined.Link, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Have an Invitation Link? Join Workspace")
            }

            Card(
                shape = TeamFlowCardShape,
                colors = CardDefaults.cardColors(containerColor = PureWhite),
                border = BorderStroke(1.dp, SoftBorder),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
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
                        Icon(Icons.Outlined.AddBusiness, contentDescription = null, tint = PrimaryBlack)
                        Text(
                            text = "Create New Team Workspace",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = PrimaryBlack
                        )
                    }
                    Text(
                        text = "As workspace creator, you become the Admin / Team Leader and can invite 5–6 members.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SecondaryText
                    )
                    OutlinedTextField(
                        value = workspaceName,
                        onValueChange = { workspaceName = it; errorMsg = null },
                        label = { Text("Workspace Name *") },
                        placeholder = { Text("e.g., Product Engineering Squad") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("workspace_name_input")
                    )
                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        label = { Text("Team Description") },
                        minLines = 2,
                        maxLines = 3,
                        shape = RoundedCornerShape(14.dp),
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = targetHours,
                        onValueChange = { targetHours = it },
                        label = { Text("Weekly Target Hours per Member (IST)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(14.dp),
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )
                    errorMsg?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = SoftRedText)
                    }
                    Button(
                        onClick = {
                            val clean = workspaceName.trim()
                            if (clean.length < 2) {
                                errorMsg = "Enter a workspace name (at least 2 characters)."
                            } else {
                                onCreateWorkspace(
                                    clean,
                                    description.trim().ifBlank { null },
                                    targetHours.toLongOrNull()?.coerceIn(1L, 168L) ?: 40L
                                )
                            }
                        },
                        enabled = !isBusy,
                        shape = TeamFlowButtonShape,
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlack, contentColor = PureWhite),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("create_workspace_button")
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = PureWhite,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Text(
                                text = "Launch ISSAC TEAM TASK MANAGEMENT Workspace",
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }

    if (showJoinLinkDialog) {
        JoinByInviteLinkDialog(
            onDismiss = { showJoinLinkDialog = false },
            onSubmitToken = { token ->
                showJoinLinkDialog = false
                onJoinByToken(token)
            }
        )
    }
}
