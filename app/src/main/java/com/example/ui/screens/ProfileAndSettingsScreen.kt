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
import androidx.compose.material.icons.rounded.History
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
import androidx.compose.ui.unit.dp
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
import com.example.ui.theme.PremiumGoldContainer
import com.example.ui.theme.PremiumGoldDark
import com.example.ui.viewmodel.WorkspaceDataBundle
import com.example.util.IstTime
import com.example.util.LocalNotificationHelper

@Composable
fun ProfileAndSettingsScreen(
    profile: UserProfile?,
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
        teamId: String,
        name: String,
        description: String?,
        timezone: String,
        weeklyTargetHours: Long,
        allowSelfRevision: Boolean
    ) -> Unit,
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

    // Admin workspace settings fields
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

    var showCreateWorkspaceDialog by remember { mutableStateOf(false) }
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
                        PillBadge(
                            text = if (bundle.isAdmin) "ADMIN" else "MEMBER",
                            containerColor = if (bundle.isAdmin) PremiumGoldContainer else ForestGreenContainer,
                            contentColor = if (bundle.isAdmin) PremiumGoldDark else ForestGreen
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

        // Workspace Switcher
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
                        SectionHeader(title = "Workspaces (${teams.size})", modifier = Modifier.weight(1f))
                        OutlinedButton(onClick = { showCreateWorkspaceDialog = true }) {
                            Icon(Icons.Rounded.AddBusiness, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("New")
                        }
                    }
                    teams.forEach { t ->
                        val isCurrent = t.id == team?.id
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = if (isCurrent) ForestGreenContainer else MaterialTheme.colorScheme.background
                            ),
                            border = BorderStroke(1.dp, if (isCurrent) ForestGreen else BorderSlate),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(t.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text("${t.memberUids.size} members • ${t.timezone}", style = MaterialTheme.typography.labelSmall)
                                }
                                if (isCurrent) {
                                    PillBadge("Active", ForestGreen, MaterialTheme.colorScheme.onPrimary)
                                } else {
                                    OutlinedButton(onClick = { onSelectTeam(t.id) }) {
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
                                    Text("From ${invTeam.adminEmail}", style = MaterialTheme.typography.labelSmall)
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

        // Admin Workspace Settings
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
                            Text("Admin Workspace Settings", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                        OutlinedTextField(
                            value = teamName,
                            onValueChange = { teamName = it },
                            label = { Text("Workspace Name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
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
                                onValueChange = { teamTimezone = it },
                                label = { Text("Timezone") },
                                singleLine = true,
                                modifier = Modifier.weight(1.2f)
                            )
                            OutlinedTextField(
                                value = teamTargetHours,
                                onValueChange = { teamTargetHours = it },
                                label = { Text("Weekly Hours") },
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
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = {
                                    onUpdateTeamSettings(
                                        team.id,
                                        teamName.trim().ifBlank { team.name },
                                        teamDesc.trim().ifBlank { null },
                                        teamTimezone.trim().ifBlank { "Asia/Kolkata" },
                                        teamTargetHours.toLongOrNull()?.coerceIn(1L, 168L) ?: 40L,
                                        allowSelfRevision
                                    )
                                },
                                modifier = Modifier.weight(1f)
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
        AlertDialog(
            onDismissRequest = { showCreateWorkspaceDialog = false },
            title = { Text("Create Workspace", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text("Workspace Name *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newDesc,
                        onValueChange = { newDesc = it },
                        label = { Text("Description") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newTarget,
                        onValueChange = { newTarget = it },
                        label = { Text("Weekly Target Hours") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newName.trim().length >= 2) {
                            onCreateWorkspace(
                                newName.trim(),
                                newDesc.trim().ifBlank { null },
                                newTarget.toLongOrNull()?.coerceIn(1L, 168L) ?: 40L
                            )
                            showCreateWorkspaceDialog = false
                        }
                    }
                ) {
                    Text("Create")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateWorkspaceDialog = false }) { Text("Cancel") }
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
