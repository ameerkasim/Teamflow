package com.example

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import com.example.data.firebase.UiState
import com.example.data.model.MemberRole
import com.example.data.model.TaskItem
import com.example.data.model.TaskPriority
import com.example.data.model.TaskStatus
import com.example.data.model.Team
import com.example.data.model.TeamMember
import com.example.ui.AdminNavSection
import com.example.ui.AdminWorkspaceBackHandlers
import com.example.ui.MemberNavTab
import com.example.ui.MemberWorkspaceBackHandlers
import com.example.ui.screens.AdminDashboardScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.MemberDashboardScreen
import com.example.ui.screens.TaskCategoryScreen
import com.example.ui.screens.TaskDetailScreen
import com.example.ui.theme.TeamFlowTheme
import com.example.ui.viewmodel.TaskDetailBundle
import com.example.ui.viewmodel.WorkspaceDataBundle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class IssacBrandingAndNavigationTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun sampleBundle(isAdmin: Boolean = true): WorkspaceDataBundle {
        val team = Team(
            id = "team_1",
            name = "Product Engineering",
            adminUid = "admin_1",
            ownerUid = "admin_1",
            adminUids = listOf("admin_1"),
            memberUids = listOf("admin_1", "member_1")
        )
        val members = listOf(
            TeamMember(
                id = "admin_1",
                teamId = "team_1",
                uid = "admin_1",
                email = "admin@issacttm.app",
                displayName = "Alex Leader",
                role = MemberRole.OWNER.name
            ),
            TeamMember(
                id = "member_1",
                teamId = "team_1",
                uid = "member_1",
                email = "member@issacttm.app",
                displayName = "Priya Dev",
                role = MemberRole.MEMBER.name
            )
        )
        val tasks = listOf(
            TaskItem(
                id = "task_1",
                teamId = "team_1",
                adminUid = "admin_1",
                title = "Audit Dashboard Borders",
                description = "Verify clear outer borders on every dashboard metric card.",
                category = "UI Polish",
                priority = TaskPriority.HIGH.name,
                status = TaskStatus.SUBMITTED.name,
                assigneeUids = listOf("member_1"),
                assigneeNames = listOf("Priya Dev"),
                createdByUid = "admin_1",
                createdByName = "Alex Leader",
                startDate = "2026-12-01",
                dueDate = "2026-12-10",
                dueTime = "18:00"
            )
        )
        return WorkspaceDataBundle(
            team = team,
            isAdmin = isAdmin,
            isOwner = isAdmin,
            currentUserRole = if (isAdmin) MemberRole.OWNER else MemberRole.MEMBER,
            members = members,
            invitations = emptyList(),
            tasks = tasks,
            dailyUpdates = emptyList(),
            announcements = emptyList(),
            notifications = emptyList(),
            activityLogs = emptyList(),
            approvalHistory = emptyList()
        )
    }

    @Test
    fun authScreen_displaysOfficialInAppBrandTitle() {
        composeRule.setContent {
            TeamFlowTheme {
                AuthScreen(hasPendingInvite = false, onAuthSuccess = {})
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("auth_brand_logo")
            .assertIsDisplayed()
        composeRule.onNodeWithTag("auth_brand_title")
            .assertIsDisplayed()
            .assertTextContains("ISSAC TEAM TASK MANAGEMENT")
        composeRule.onNodeWithTag("google_sign_in_button")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun adminDashboardScreen_rendersAllEightBorderedKpiCardsAndClickActions() {
        var wentToTasks = false
        var wentToApprovals = false

        composeRule.setContent {
            TeamFlowTheme {
                AdminDashboardScreen(
                    bundle = sampleBundle(isAdmin = true),
                    userName = "Alex Leader",
                    onCreateTaskClick = {},
                    onOpenTask = {},
                    onGoToApprovals = { wentToApprovals = true },
                    onGoToTasks = { wentToTasks = true },
                    onGoToAnnouncements = {}
                )
            }
        }
        composeRule.waitForIdle()

        val adminTags = listOf(
            "kpi_card_team_members",
            "kpi_card_total_tasks",
            "kpi_card_assigned_tasks",
            "kpi_card_in_progress",
            "kpi_card_submitted",
            "kpi_card_approved",
            "kpi_card_pending",
            "kpi_card_overdue"
        )
        adminTags.forEach { tag ->
            composeRule.onNodeWithTag("admin_dashboard_list").performScrollToNode(hasTestTag(tag))
            composeRule.onNodeWithTag(tag).assertIsDisplayed()
        }

        composeRule.onNodeWithTag("admin_dashboard_list")
            .performScrollToNode(hasTestTag("kpi_card_total_tasks"))
        composeRule.onNodeWithTag("kpi_card_total_tasks").performClick()
        assertTrue(wentToTasks)

        composeRule.onNodeWithTag("admin_dashboard_list")
            .performScrollToNode(hasTestTag("kpi_card_pending"))
        composeRule.onNodeWithTag("kpi_card_pending").performClick()
        assertTrue(wentToApprovals)
    }

    @Test
    fun memberDashboardScreen_rendersAllFiveBorderedKpiCards() {
        composeRule.setContent {
            TeamFlowTheme {
                MemberDashboardScreen(
                    memberName = "Priya Dev",
                    bundle = sampleBundle(isAdmin = false),
                    onOpenTask = {},
                    onStartTask = {},
                    onGoToTasks = {},
                    onOpenDailyUpdate = {},
                    onGoToNotifications = {},
                    onGoToReports = {}
                )
            }
        }
        composeRule.waitForIdle()

        val memberTags = listOf(
            "kpi_card_assigned",
            "kpi_card_approved",
            "kpi_card_in_progress",
            "kpi_card_pending_action",
            "kpi_card_overdue"
        )
        memberTags.forEach { tag ->
            composeRule.onNodeWithTag("member_dashboard_list").performScrollToNode(hasTestTag(tag))
            composeRule.onNodeWithTag(tag).assertIsDisplayed()
        }
    }

    @Test
    fun adminWorkspaceBackHandlers_dismissesDrawerFirstThenReturnsToDashboardThenExits() {
        var currentSection by mutableStateOf(AdminNavSection.TASKS)
        var isDrawerOpen by mutableStateOf(true)

        composeRule.setContent {
            TeamFlowTheme {
                AdminWorkspaceBackHandlers(
                    currentSection = currentSection,
                    isDrawerOpen = isDrawerOpen,
                    onCloseDrawer = { isDrawerOpen = false },
                    onReturnToDashboard = { currentSection = AdminNavSection.DASHBOARD }
                )
            }
        }
        composeRule.waitForIdle()

        // 1st Back: closes open drawer while staying on TASKS
        composeRule.runOnUiThread {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()
        assertFalse(isDrawerOpen)
        assertEquals(AdminNavSection.TASKS, currentSection)
        assertFalse(composeRule.activity.isFinishing)

        // 2nd Back: returns from TASKS to DASHBOARD
        composeRule.runOnUiThread {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()
        assertEquals(AdminNavSection.DASHBOARD, currentSection)
        assertFalse(composeRule.activity.isFinishing)

        // 3rd Back: already on DASHBOARD with drawer closed -> finishes activity cleanly
        composeRule.runOnUiThread {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()
        assertTrue(composeRule.activity.isFinishing)
    }

    @Test
    fun memberWorkspaceBackHandlers_returnsFromNestedTabsToHomeThenExits() {
        var currentTab by mutableStateOf(MemberNavTab.TASKS)
        var showWorkspace by mutableStateOf(true)
        var showLeaderboard by mutableStateOf(true)

        composeRule.setContent {
            TeamFlowTheme {
                MemberWorkspaceBackHandlers(
                    currentTab = currentTab,
                    showMemberWorkspace = showWorkspace,
                    showMemberLeaderboard = showLeaderboard,
                    onReturnToHome = {
                        showWorkspace = false
                        showLeaderboard = false
                        currentTab = MemberNavTab.HOME
                    }
                )
            }
        }
        composeRule.waitForIdle()

        // 1st Back: returns directly to Home tab and clears nested sub-screens
        composeRule.runOnUiThread {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()
        assertEquals(MemberNavTab.HOME, currentTab)
        assertFalse(showWorkspace)
        assertFalse(showLeaderboard)
        assertFalse(composeRule.activity.isFinishing)

        // 2nd Back: already on Home -> finishes activity cleanly
        composeRule.runOnUiThread {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()
        assertTrue(composeRule.activity.isFinishing)
    }

    @Test
    fun taskCategoryScreen_systemBackInsideNestedDetailReturnsToDashboard() {
        var returnedToDashboard = false

        composeRule.setContent {
            TeamFlowTheme {
                TaskCategoryScreen(
                    bundle = sampleBundle(isAdmin = true),
                    currentUserName = "Alex Leader",
                    taskEvidenceSubmissions = emptyMap(),
                    taskEvidenceAttachments = emptyMap(),
                    onLoadTaskEvidence = {},
                    onReviewSubmission = { _, _, _, _, _, _ -> },
                    onAdjustMemberPoints = { _, _, _, _ -> },
                    onSaveTaskReport = { _, _, _, _, _, _, _, _ -> },
                    onShowMessage = { _, _ -> },
                    onSystemBackToDashboard = { returnedToDashboard = true }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Audit Dashboard Borders").performClick()
        composeRule.waitForIdle()

        composeRule.runOnUiThread {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()

        assertTrue(returnedToDashboard)
        assertFalse(composeRule.activity.isFinishing)
    }

    @Test
    fun taskDetailScreen_systemBackInvokesDashboardCallback() {
        var systemBackCalled = false
        var topBarBackCalled = false
        val bundle = sampleBundle(isAdmin = true)

        composeRule.setContent {
            TeamFlowTheme {
                TaskDetailScreen(
                    detailState = UiState.Success(
                        TaskDetailBundle(
                            task = bundle.tasks.first(),
                            submissions = emptyList(),
                            comments = emptyList(),
                            attachments = emptyList()
                        )
                    ),
                    isAdmin = true,
                    members = bundle.members,
                    currentUserId = "admin_1",
                    onBack = { topBarBackCalled = true },
                    onSystemBack = { systemBackCalled = true },
                    onEditTask = { _, _, _, _, _, _, _, _, _, _, _, _, _, _, _ -> },
                    onMemberProgressUpdate = { _, _, _, _, _ -> },
                    onSubmitWork = { _, _, _, _, _, _, _, _, _, _ -> },
                    onReviewSubmission = { _, _, _, _, _, _ -> },
                    onArchiveTask = { _, _ -> },
                    onCancelTask = { _, _ -> },
                    onDeleteTask = {},
                    onAddComment = { _, _ -> },
                    onUploadAttachment = { _, _, _ -> },
                    onDeleteAttachment = { _, _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.runOnUiThread {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()

        assertTrue(systemBackCalled)
        assertFalse(topBarBackCalled)
        assertFalse(composeRule.activity.isFinishing)
    }
}
