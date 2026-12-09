package com.example

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apartment
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import com.example.data.model.AccountStatus
import com.example.data.model.InvitationStatus
import com.example.data.model.JoinRequestStatus
import com.example.data.model.MemberRole
import com.example.data.model.Team
import com.example.data.model.TeamInvitation
import com.example.data.model.TeamMember
import com.example.data.model.WorkspaceJoinRequest
import com.example.data.repository.GeneratedInvitationResult
import com.example.ui.AdminNavSection
import com.example.ui.screens.ProfileAndSettingsScreen
import com.example.ui.screens.WorkspaceScreen
import com.example.ui.theme.TeamFlowTheme
import com.example.ui.viewmodel.WorkspaceDataBundle
import com.example.util.InviteTokenHelper
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WorkspaceDrawerNavigationTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val ownerUid = "owner_1"
    private val adminUid = "admin_2"
    private val memberUid = "member_3"
    private val teamId = "ws_core_99"

    private fun sampleTeam(): Team = Team(
        id = teamId,
        name = "Core Product Studio",
        description = "Android platform & product delivery team",
        timezone = "Asia/Kolkata",
        adminUid = ownerUid,
        adminEmail = "owner@teamflow.app",
        ownerUid = ownerUid,
        ownerEmail = "owner@teamflow.app",
        adminUids = listOf(ownerUid, adminUid),
        memberUids = listOf(ownerUid, adminUid, memberUid),
        memberEmails = listOf("owner@teamflow.app", "admin@teamflow.app", "member@teamflow.app"),
        weeklyTargetHours = 42L,
        allowSelfRevision = true
    )

    private fun sampleMembers(): List<TeamMember> = listOf(
        TeamMember(
            id = ownerUid,
            teamId = teamId,
            uid = ownerUid,
            adminUid = ownerUid,
            email = "owner@teamflow.app",
            displayName = "Ameer Owner",
            role = MemberRole.OWNER.name,
            accountStatus = AccountStatus.ACTIVE.name
        ),
        TeamMember(
            id = adminUid,
            teamId = teamId,
            uid = adminUid,
            adminUid = ownerUid,
            email = "admin@teamflow.app",
            displayName = "Nadia Admin",
            role = MemberRole.ADMIN.name,
            accountStatus = AccountStatus.ACTIVE.name
        ),
        TeamMember(
            id = memberUid,
            teamId = teamId,
            uid = memberUid,
            adminUid = ownerUid,
            email = "member@teamflow.app",
            displayName = "Sara Member",
            role = MemberRole.MEMBER.name,
            accountStatus = AccountStatus.ACTIVE.name
        )
    )

    private fun sampleBundle(isAdmin: Boolean, isOwner: Boolean): WorkspaceDataBundle {
        val rawToken = InviteTokenHelper.generateRawToken()
        val tokenHash = InviteTokenHelper.hashToken(rawToken)
        val shareableInvite = TeamInvitation(
            id = "shareable_$teamId",
            teamId = teamId,
            teamName = "Core Product Studio",
            email = "",
            invitedName = "Shareable Workspace Link",
            role = MemberRole.MEMBER.name,
            status = InvitationStatus.PENDING.name,
            adminUid = ownerUid,
            invitedByUid = ownerUid,
            invitedByName = "Ameer Owner",
            tokenHash = tokenHash,
            inviteLink = InviteTokenHelper.buildWebLinkUrl(rawToken),
            expiresAtMillis = InviteTokenHelper.computeExpiryMillis(30L)
        )
        val legacyInvite = TeamInvitation(
            id = "hist_inv_1",
            teamId = teamId,
            teamName = "Core Product Studio",
            email = "old.invitee@teamflow.app",
            invitedName = "Tariq Candidate",
            role = MemberRole.MEMBER.name,
            status = InvitationStatus.DECLINED.name,
            adminUid = ownerUid,
            invitedByUid = ownerUid,
            invitedByName = "Ameer Owner",
            tokenHash = "legacy_hash_1",
            inviteLink = "https://teamflow.example.com/invite?token=legacy"
        )
        val pendingReq = WorkspaceJoinRequest(
            id = "req_pending_1",
            teamId = teamId,
            teamName = "Core Product Studio",
            applicantUid = "app_99",
            applicantName = "Zain Applicant",
            applicantEmail = "zain@teamflow.app",
            status = JoinRequestStatus.PENDING.name,
            requestedAtMillis = 1_760_000_000_000L,
            requestDate = "2026-11-29 10:00 IST"
        )
        return WorkspaceDataBundle(
            team = sampleTeam(),
            members = sampleMembers(),
            currentUserRole = when {
                isOwner -> MemberRole.OWNER
                isAdmin -> MemberRole.ADMIN
                else -> MemberRole.MEMBER
            },
            isAdmin = isAdmin,
            isOwner = isOwner,
            tasks = emptyList(),
            taskAssignments = emptyList(),
            pointAdjustments = emptyList(),
            dailyUpdates = emptyList(),
            invitations = listOf(shareableInvite, legacyInvite),
            announcements = emptyList(),
            notifications = emptyList(),
            reports = emptyList(),
            activityLogs = emptyList(),
            approvalHistory = emptyList(),
            joinRequests = listOf(pendingReq)
        )
    }

    @Test
    fun `admin navigation drawer places Workspace immediately below Team and above Reports while keeping all other items`() {
        val entries = AdminNavSection.entries
        assertEquals(
            listOf(
                AdminNavSection.DASHBOARD,
                AdminNavSection.TASKS,
                AdminNavSection.TASK_CATEGORY,
                AdminNavSection.APPROVALS,
                AdminNavSection.WORK_PREVIEW,
                AdminNavSection.LEADERBOARD,
                AdminNavSection.UPDATES,
                AdminNavSection.TEAM,
                AdminNavSection.WORKSPACE,
                AdminNavSection.REPORTS,
                AdminNavSection.ANNOUNCEMENTS,
                AdminNavSection.NOTIFICATIONS,
                AdminNavSection.SETTINGS
            ),
            entries
        )
        assertEquals("Workspace", AdminNavSection.WORKSPACE.label)
        assertEquals(Icons.Outlined.Apartment, AdminNavSection.WORKSPACE.icon)
    }

    @Test
    fun `settings screen no longer contains workspace switcher or workspace settings options`() {
        val bundle = sampleBundle(isAdmin = true, isOwner = true)
        composeRule.setContent {
            TeamFlowTheme {
                ProfileAndSettingsScreen(
                    profile = null,
                    currentUserId = ownerUid,
                    fallbackName = "Ameer Owner",
                    fallbackEmail = "owner@teamflow.app",
                    fallbackPhotoUrl = null,
                    bundle = bundle,
                    onSaveProfile = { _, _, _, _, _, _ -> },
                    onSignOut = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("Personal Profile").assertIsDisplayed()
        composeRule.onNodeWithTag("profile_settings_screen")
            .performScrollToNode(hasTestTag("sign_out_button"))
        composeRule.onNodeWithTag("sign_out_button").assertIsDisplayed()

        assertEquals(0, composeRule.onAllNodesWithTag("open_join_link_dialog_button").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("open_create_workspace_button").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("workspace_settings_name_input").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithText("Manage Members & Invitations (3)").fetchSemanticsNodes().size)
    }

    @Test
    fun `workspace screen for owner shows overview id owner admin qr actions members join requests history and settings`() {
        val bundle = sampleBundle(isAdmin = true, isOwner = true)
        val rawToken = InviteTokenHelper.generateRawToken()
        val latestInvite = GeneratedInvitationResult(
            invitation = bundle.invitations.first(),
            rawToken = rawToken,
            deepLinkUrl = InviteTokenHelper.buildDeepLinkUrl(rawToken),
            webLinkUrl = InviteTokenHelper.buildWebLinkUrl(rawToken)
        )
        composeRule.setContent {
            TeamFlowTheme {
                WorkspaceScreen(
                    bundle = bundle,
                    currentUserId = ownerUid,
                    teams = listOf(bundle.team),
                    pendingInvites = emptyList(),
                    latestGeneratedInvite = latestInvite
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("workspace_overview_name").assertTextContains("Core Product Studio")
        composeRule.onNodeWithTag("workspace_id_text").assertTextContains(teamId)
        composeRule.onNodeWithTag("copy_workspace_id_button").assertIsDisplayed()
        composeRule.onNodeWithTag("workspace_owner_admin_info").assertIsDisplayed()

        // Open QR dialog and confirm Display + Save QR + Share QR + Copy Link
        composeRule.onNodeWithTag("workspace_screen")
            .performScrollToNode(hasTestTag("card_show_qr_code_button"))
        composeRule.onNodeWithTag("card_show_qr_code_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("workspace_qr_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("workspace_qr_bitmap_image").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("qr_dialog_copy_link_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("qr_dialog_save_qr_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("qr_dialog_share_qr_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("qr_dialog_done_button").performClick()
        composeRule.waitForIdle()

        // Members tab shows members and owner management controls
        composeRule.onNodeWithTag("workspace_screen")
            .performScrollToNode(hasTestTag("workspace_tab_members"))
        composeRule.onNodeWithTag("workspace_tab_members").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("workspace_screen")
            .performScrollToNode(hasTestTag("change_role_$memberUid"))
        composeRule.onNodeWithTag("change_role_$memberUid").assertIsDisplayed()
        composeRule.onNodeWithTag("transfer_owner_$memberUid").assertIsDisplayed()
        composeRule.onNodeWithTag("toggle_member_status_$memberUid").assertIsDisplayed()

        // Invites & Requests tab shows pending waiting list Accept/Reject and Invitation History
        composeRule.onNodeWithTag("workspace_screen")
            .performScrollToNode(hasTestTag("workspace_tab_requests"))
        composeRule.onNodeWithTag("workspace_tab_requests").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("workspace_screen")
            .performScrollToNode(hasTestTag("accept_join_request_req_pending_1"))
        composeRule.onNodeWithTag("accept_join_request_req_pending_1").assertIsDisplayed()
        composeRule.onNodeWithTag("reject_join_request_req_pending_1").assertIsDisplayed()
        composeRule.onNodeWithTag("workspace_screen")
            .performScrollToNode(hasTestTag("invite_history_card_hist_inv_1"))
        composeRule.onNodeWithTag("invite_history_card_hist_inv_1").assertIsDisplayed()

        // Workspace Settings tab shows Workspace Name, Save Settings, and Audit Logs
        composeRule.onNodeWithTag("workspace_screen")
            .performScrollToNode(hasTestTag("workspace_tab_settings"))
        composeRule.onNodeWithTag("workspace_tab_settings").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("workspace_screen")
            .performScrollToNode(hasTestTag("workspace_settings_card"))
        composeRule.onNodeWithTag("workspace_settings_name_input").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("save_workspace_settings_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("workspace_audit_logs_button").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `workspace screen for member shows workspace info switcher and members while hiding admin management`() {
        val bundle = sampleBundle(isAdmin = false, isOwner = false)
        composeRule.setContent {
            TeamFlowTheme {
                WorkspaceScreen(
                    bundle = bundle,
                    currentUserId = memberUid,
                    teams = listOf(bundle.team),
                    pendingInvites = emptyList()
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("workspace_overview_name").assertTextContains("Core Product Studio")
        composeRule.onNodeWithTag("workspace_id_text").assertTextContains(teamId)
        composeRule.onNodeWithTag("workspace_owner_admin_info").assertIsDisplayed()
        composeRule.onNodeWithTag("workspace_screen")
            .performScrollToNode(hasTestTag("open_join_link_dialog_button"))
        composeRule.onNodeWithTag("open_join_link_dialog_button").assertIsDisplayed()

        // Admin-only tabs and invite link generator are hidden for regular members
        assertEquals(0, composeRule.onAllNodesWithTag("workspace_tab_requests").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("workspace_tab_settings").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("shareable_invite_card").fetchSemanticsNodes().size)

        // Members tab shows members read-only without admin role/status mutations
        composeRule.onNodeWithTag("workspace_tab_members").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Ameer Owner").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithTag("change_role_$adminUid").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("toggle_member_status_$adminUid").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("workspace_danger_zone_card").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("delete_workspace_button").fetchSemanticsNodes().size)
    }

    @Test
    fun `owner sees delete workspace danger zone and exact confirmation dialog while co-admin does not`() {
        val ownerBundle = sampleBundle(isAdmin = true, isOwner = true)
        var deletedTeamId: String? = null
        composeRule.setContent {
            TeamFlowTheme {
                WorkspaceScreen(
                    bundle = ownerBundle,
                    currentUserId = ownerUid,
                    teams = listOf(ownerBundle.team),
                    pendingInvites = emptyList(),
                    onDeleteWorkspace = { deletedTeamId = it.id }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("workspace_screen")
            .performScrollToNode(hasTestTag("workspace_tab_settings"))
        composeRule.onNodeWithTag("workspace_tab_settings").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("workspace_screen")
            .performScrollToNode(hasTestTag("workspace_danger_zone_card"))
        composeRule.onNodeWithTag("workspace_danger_zone_card").assertIsDisplayed()
        composeRule.onNodeWithTag("delete_workspace_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Delete Workspace?").assertIsDisplayed()
        composeRule.onNodeWithText(
            "Are you sure you want to delete this workspace? This action may permanently remove its associated data and cannot be undone."
        ).assertIsDisplayed()
        composeRule.onNodeWithTag("confirmation_dialog_confirm").assertTextContains("Delete Workspace")
        composeRule.onNodeWithTag("confirmation_dialog_confirm").performClick()
        composeRule.waitForIdle()

        assertEquals(teamId, deletedTeamId)
    }

    @Test
    fun `co-admin sees workspace settings tab without owner delete workspace danger zone`() {
        val coAdminBundle = sampleBundle(isAdmin = true, isOwner = false)
        composeRule.setContent {
            TeamFlowTheme {
                WorkspaceScreen(
                    bundle = coAdminBundle,
                    currentUserId = adminUid,
                    teams = listOf(coAdminBundle.team),
                    pendingInvites = emptyList()
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("workspace_screen")
            .performScrollToNode(hasTestTag("workspace_tab_settings"))
        composeRule.onNodeWithTag("workspace_tab_settings").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("workspace_screen")
            .performScrollToNode(hasTestTag("workspace_settings_card"))
        composeRule.onNodeWithTag("save_workspace_settings_button").performScrollTo().assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithTag("workspace_danger_zone_card").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("delete_workspace_button").fetchSemanticsNodes().size)
    }
}
