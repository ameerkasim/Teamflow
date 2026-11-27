package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AddBusiness
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.MemberRole
import com.example.data.model.Team
import com.example.data.model.UserProfile
import com.example.ui.components.ConfirmationDialog
import com.example.ui.components.MemberAvatarBadge
import com.example.ui.components.PillBadge
import com.example.ui.components.SectionHeader
import com.example.ui.theme.BorderSlate
import com.example.ui.theme.DangerRed
import com.example.ui.theme.ForestGreen
import com.example.ui.theme.ForestGreenContainer
import com.example.ui.theme.InfoBlue
import com.example.ui.theme.InfoContainer
import com.example.ui.theme.PremiumGoldContainer
import com.example.ui.theme.PremiumGoldDark
import com.example.ui.viewmodel.WorkspaceDataBundle
import com.example.util.IstTime
import com.example.util.LocalNotificationHelper

@Composable
fun ProfileAndSettingsScreen(
    profile: UserProfile?,
    currentUserId: String = profile?.userId.orEmpty(),
    fallbackName: String,
    fallbackEmail: String,
    fallbackPhotoUrl: String?,
    teams: List<Team>,
    pendingInvites: List<Team>,
    bundle: WorkspaceDataBundle?,
    onSaveProfile: (
        displayName: String,
        phone: String?,
        jobTitle: String?,
        bio: String?,
        skills: List<String>,
        notificationsEnabled: Boolean
    ) -> Unit,
    onSelectTeam: (String) -> Unit,
    onAcceptInvite: (Team) -> Unit,
    onCreateWorkspace: (name: String, description: String?, weeklyTargetHours: Long) -> Unit,
    onUpdateTeamSettings: (
        team: Team,
        name: String,
        description: String?,
        timezone: String,
        weeklyTargetHours: Long,
        allowSelfRevision: Boolean
    ) -> Unit,
    onJoinByToken: (String) -> Unit = {},
    onOpenTeamManagement: (() -> Unit)? = null,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    var displayName by rememberSaveable(profile?.displayName) {
        mutableStateOf(profile?.displayName?.takeIf { it.isNotBlank() } ?: fallbackName)
    }
    var phone by rememberSaveable(profile?.phone) { mutableStateOf(profile?.phone ?: "") }
    var jobTitle by rememberSaveable(profile?.jobTitle) { mutableStateOf(profile?.jobTitle ?: "") }
    var bio by rememberSaveable(profile?.bio) { mutableStateOf(profile?.bio ?: "") }
    var skillsText by rememberSaveable(profile?.skills) { mutableStateOf(profile?.skills?.joinToString(", ") ?: "") }
    var notifEnabled by rememberSaveable(profile?.notificationsEnabled) {
        mutableStateOf(profile?.notificationsEnabled ?: true)
    }
    var hasNotificationPermission by remember {
        mutableStateOf(LocalNotificationHelper.hasNotificationPermission(context))
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotificationPermission = granted
    }

    // Admin / Owner workspace settings fields
    val team = bundle?.team
    var teamName by rememberSaveable(team?.id, team?.name) { mutableStateOf(team?.name ?: "") }
    var teamDesc by rememberSaveable(team?.id, team?.description) { mutableStateOf(team?.description ?: "") }
    var teamTimezone by rememberSaveable(team?.id, team?.timezone) { mutableStateOf(team?.timezone ?: "Asia/Kolkata") }
    var teamTargetHours by rememberSaveable(team?.id, team?.weeklyTargetHours) {
        mutableStateOf((team?.weeklyTargetHours ?: 40L).toString())
    }
    var allowSelfRevision by rememberSaveable(team?.id, team?.allowSelfRevision) {
        mutableStateOf(team?.allowSelfRevision ?: true)
    }
    var settingsValidationError by remember { mutableStateOf<String?>(null) }

    var showCreateWorkspaceDialog by remember { mutableStateOf(false) }
    var showJoinByLinkDialog by remember { mutableStateOf(false) }
    var showAuditLogsDialog by remember { mutableStateOf(false) }
    var showSignOutConfirm by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("profile_settings_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // User Card
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, BorderSlate),
                modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MemberAvatarBadge(name = displayName, photoUrl = profile?.photoUrl ?: fallbackPhotoUrl, size = 54.dp)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(displayName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(profile?.email ?: fallbackEmail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("IST Clock: ${IstTime.nowReadableIst()}", style = MaterialTheme.typography.labelSmall, color = ForestGreen)
                    }
                    if (bundle != null) {
                        val (rBg, rFg) = when (bundle.currentUserRole) {
                            MemberRole.OWNER -> PremiumGoldContainer to PremiumGoldDark
                            MemberRole.ADMIN -> ForestGreenContainer to ForestGreen
                            MemberRole.MEMBER -> InfoContainer to InfoBlue
                        }
                        PillBadge(
                            text = bundle.currentUserRole.label.uppercase(),
                            containerColor = rBg,
                            contentColor = rFg
                        )
                    }
                }
            }
        }

        // Personal Profile Form
        item {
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
                    SectionHeader(title = "Personal Profile", subtitle = "Visible to you and your workspace team")
                    OutlinedTextField(
                        value = displayName,
                        onValueChange = { displayName = it },
                        label = { Text("Full Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = jobTitle,
                            onValueChange = { jobTitle = it },
                            label = { Text("Job Title") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = phone,
                            onValueChange = { phone = it },
                            label = { Text("Phone") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = bio,
                        onValueChange = { bio = it },
                        label = { Text("Bio / Role Summary") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = skillsText,
                        onValueChange = { skillsText = it },
                        label = { Text("Skills (comma separated)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Workspace Alerts", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text("Receive device alerts for tasks, reviews & announcements", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = notifEnabled, onCheckedChange = { notifEnabled = it })
                    }

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission) {
                        OutlinedButton(
                            onClick = { notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Allow Android Notification Permission")
                        }
                    }

                    Button(
                        onClick = {
                            onSaveProfile(
                                displayName.trim().ifBlank { fallbackName },
                                phone.trim().ifBlank { null },
                                jobTitle.trim().ifBlank { null },
                                bio.trim().ifBlank { null },
                                skillsText.split(",").map { it.trim() }.filter { it.isNotBlank() },
                                notifEnabled
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("save_profile_button")
                    ) {
                        Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Save Profile")
                    }
                }
            }
        }

        // Workspace Dashboard / Switcher
        item {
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
                        SectionHeader(
                            title = "Workspaces (${teams.size})",
                            subtitle = "Switch active workspace or join via invite link",
                            modifier = Modifier.weight(1f)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(
                                onClick = { showJoinByLinkDialog = true },
                                modifier = Modifier.testTag("open_join_link_dialog_button")
                            ) {
                                Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Join")
                            }
                            OutlinedButton(
                                onClick = { showCreateWorkspaceDialog = true },
                                modifier = Modifier.testTag("open_create_workspace_button")
                            ) {
                                Icon(Icons.Rounded.AddBusiness, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("New")
                            }
                        }
                    }
                    teams.forEach { t ->
                        val isCurrent = t.id == team?.id
                        val userRole = t.roleFor(currentUserId)
                        val (rBg, rFg) = when (userRole) {
                            MemberRole.OWNER -> PremiumGoldContainer to PremiumGoldDark
                            MemberRole.ADMIN -> ForestGreenContainer to ForestGreen
                            MemberRole.MEMBER -> InfoContainer to InfoBlue
                        }
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = if (isCurrent) ForestGreenContainer else MaterialTheme.colorScheme.background
                            ),
                            border = BorderStroke(1.dp, if (isCurrent) ForestGreen else BorderSlate),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("workspace_card_${t.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = t.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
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
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text(
                                        "${t.memberUids.size} members • ${t.weeklyTargetHours}h/wk • ${t.timezone}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                if (isCurrent) {
                                    PillBadge("Active", ForestGreen, MaterialTheme.colorScheme.onPrimary)
                                } else {
                                    OutlinedButton(
                                        onClick = { onSelectTeam(t.id) },
                                        modifier = Modifier.testTag("switch_workspace_${t.id}")
                                    ) {
                                        Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Switch")
                                    }
                                }
                            }
                        }
                    }

                    pendingInvites.forEach { invTeam ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = PremiumGoldContainer),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Invite: ${invTeam.name}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text("From ${invTeam.effectiveOwnerEmail.ifBlank { invTeam.adminEmail }}", style = MaterialTheme.typography.labelSmall)
                                }
                                Button(onClick = { onAcceptInvite(invTeam) }) {
                                    Text("Join")
                                }
                            }
                        }
                    }
                }
            }
        }

        // Owner / Admin Workspace Settings
        if (bundle != null && bundle.isAdmin && team != null) {
            item {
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
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.AdminPanelSettings, contentDescription = null, tint = ForestGreen)
                            Text(
                                "Workspace Settings (${bundle.currentUserRole.label})",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        OutlinedTextField(
                            value = teamName,
                            onValueChange = { teamName = it; settingsValidationError = null },
                            label = { Text("Workspace Name *") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("workspace_settings_name_input")
                        )
                        OutlinedTextField(
                            value = teamDesc,
                            onValueChange = { teamDesc = it },
                            label = { Text("Description") },
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = teamTimezone,
                                onValueChange = { teamTimezone = it; settingsValidationError = null },
                                label = { Text("Timezone *") },
                                singleLine = true,
                                modifier = Modifier.weight(1.2f)
                            )
                            OutlinedTextField(
                                value = teamTargetHours,
                                onValueChange = { teamTargetHours = it; settingsValidationError = null },
                                label = { Text("Weekly Hours *") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(0.8f)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Allow Self-Revision of Daily Updates", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Text("Previous versions remain preserved in revision history", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(checked = allowSelfRevision, onCheckedChange = { allowSelfRevision = it })
                        }

                        if (onOpenTeamManagement != null) {
                            OutlinedButton(
                                onClick = onOpenTeamManagement,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Rounded.Group, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Manage Members & Invitations (${bundle.members.size})")
                            }
                        }

                        settingsValidationError?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = DangerRed)
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = {
                                    val cleanName = teamName.trim()
                                    val cleanTz = teamTimezone.trim()
                                    val parsedHours = teamTargetHours.trim().toLongOrNull()
                                    when {
                                        cleanName.length < 2 -> {
                                            settingsValidationError = "Workspace name must be at least 2 characters."
                                        }
                                        cleanTz.isBlank() -> {
                                            settingsValidationError = "Timezone is required."
                                        }
                                        parsedHours == null || parsedHours !in 1L..168L -> {
                                            settingsValidationError = "Weekly target hours must be between 1 and 168."
                                        }
                                        else -> {
                                            settingsValidationError = null
                                            onUpdateTeamSettings(
                                                team,
                                                cleanName,
                                                teamDesc.trim().ifBlank { null },
                                                cleanTz,
                                                parsedHours,
                                                allowSelfRevision
                                            )
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("save_workspace_settings_button")
                            ) {
                                Text("Save Settings")
                            }
                            OutlinedButton(
                                onClick = { showAuditLogsDialog = true },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.History, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Audit Logs (${bundle.activityLogs.size})")
                            }
                        }
                    }
                }
            }
        }

        // Sign Out
        item {
            OutlinedButton(
                onClick = { showSignOutConfirm = true },
                border = BorderStroke(1.dp, DangerRed),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = DangerRed),
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .fillMaxWidth()
                    .testTag("sign_out_button")
            ) {
                Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Sign Out of Google Account")
            }
        }
    }

    if (showCreateWorkspaceDialog) {
        var newName by rememberSaveable { mutableStateOf("") }
        var newDesc by rememberSaveable { mutableStateOf("") }
        var newTarget by rememberSaveable { mutableStateOf("40") }
        var createError by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showCreateWorkspaceDialog = false },
            title = { Text("Create Workspace", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it; createError = null },
                        label = { Text("Workspace Name *") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("create_workspace_name_input")
                    )
                    OutlinedTextField(
                        value = newDesc,
                        onValueChange = { newDesc = it },
                        label = { Text("Description") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newTarget,
                        onValueChange = { newTarget = it; createError = null },
                        label = { Text("Weekly Target Hours (1-168)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                    createError?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = DangerRed)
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
                            else -> {
                                onCreateWorkspace(
                                    cleanName,
                                    newDesc.trim().ifBlank { null },
                                    hours
                                )
                                showCreateWorkspaceDialog = false
                            }
                        }
                    },
                    modifier = Modifier.testTag("confirm_create_workspace_button")
                ) {
                    Text("Create")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateWorkspaceDialog = false }) { Text("Cancel") }
            }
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

    if (showAuditLogsDialog && bundle != null) {
        AlertDialog(
            onDismissRequest = { showAuditLogsDialog = false },
            title = { Text("Immutable Workspace Audit Log", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (bundle.activityLogs.isEmpty()) {
                        Text("No activity logs recorded yet.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        bundle.activityLogs.forEach { log ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.background),
                                border = BorderStroke(1.dp, BorderSlate),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text("${log.action} • ${log.targetTitle}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                    Text("${log.actorName} (${log.actorRole}) • ${IstTime.formatTimestamp(log.createdAt)}", style = MaterialTheme.typography.labelSmall, color = ForestGreen)
                                    Text(log.details, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAuditLogsDialog = false }) { Text("Close") }
            }
        )
    }

    if (showSignOutConfirm) {
        ConfirmationDialog(
            title = "Sign Out?",
            message = "Your local session will close. All workspace tasks and updates remain safely synced in Firestore.",
            confirmLabel = "Sign Out",
            isDestructive = true,
            onConfirm = {
                showSignOutConfirm = false
                onSignOut()
            },
            onDismiss = { showSignOutConfirm = false }
        )
    }
}
