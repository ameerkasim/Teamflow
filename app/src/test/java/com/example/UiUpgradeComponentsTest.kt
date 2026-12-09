package com.example

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import com.example.data.firebase.UiState
import com.example.data.model.MemberRole
import com.example.data.model.TaskAttachment
import com.example.data.model.TaskItem
import com.example.data.model.TaskPriority
import com.example.data.model.TaskStatus
import com.example.data.model.Team
import com.example.data.model.TeamMember
import com.example.data.model.UserProfile
import com.example.ui.components.TaskStatusBarChartCard
import com.example.ui.screens.ProfileAndSettingsScreen
import com.example.ui.screens.TaskDetailScreen
import com.example.ui.theme.TeamFlowTheme
import com.example.ui.viewmodel.TaskDetailBundle
import com.example.ui.viewmodel.WorkspaceDataBundle
import com.example.util.AnalyticsCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxxhdpi")
class UiUpgradeComponentsTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun profileAndSettingsScreen_showsEmailDepartmentAndYearDropdown_withoutLegacyLabels() {
        var savedDepartment: String? = null
        var savedSkills: List<String> = emptyList()

        val profile = UserProfile(
            id = "u_1",
            userId = "u_1",
            displayName = "Karthik Raja",
            email = "karthik@sincet.ac.in",
            jobTitle = "ECE",
            skills = listOf("2nd Year", "Kotlin")
        )
        val team = Team(
            id = "t_1",
            name = "ISSAC Skill Cell",
            adminUid = "admin_1",
            ownerUid = "admin_1",
            adminUids = listOf("admin_1"),
            memberUids = listOf("admin_1", "u_1")
        )
        val bundle = WorkspaceDataBundle(
            team = team,
            isAdmin = false,
            isOwner = false,
            currentUserRole = MemberRole.MEMBER,
            members = listOf(
                TeamMember(id = "u_1", teamId = "t_1", uid = "u_1", email = "karthik@sincet.ac.in", displayName = "Karthik Raja")
            ),
            invitations = emptyList(),
            tasks = emptyList(),
            dailyUpdates = emptyList(),
            announcements = emptyList(),
            notifications = emptyList(),
            activityLogs = emptyList(),
            approvalHistory = emptyList()
        )

        composeRule.setContent {
            TeamFlowTheme {
                ProfileAndSettingsScreen(
                    profile = profile,
                    currentUserId = "u_1",
                    fallbackName = "Karthik Raja",
                    fallbackEmail = "karthik@sincet.ac.in",
                    fallbackPhotoUrl = null,
                    bundle = bundle,
                    onSaveProfile = { _, _, jobTitle, _, skills, _ ->
                        savedDepartment = jobTitle
                        savedSkills = skills
                    },
                    onSignOut = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Job Title").assertDoesNotExist()
        composeRule.onNodeWithText("Skills (comma separated)").assertDoesNotExist()
        composeRule.onNodeWithText("Email Address").assertExists()
        composeRule.onNodeWithText("Department").assertExists()
        composeRule.onNodeWithText("Year").assertExists()

        composeRule.onNodeWithTag("profile_settings_screen")
            .performScrollToNode(hasTestTag("profile_email_field"))
        composeRule.onNodeWithTag("profile_email_field")
            .assertIsDisplayed()
            .assertTextContains("karthik@sincet.ac.in")

        composeRule.onNodeWithTag("profile_settings_screen")
            .performScrollToNode(hasTestTag("profile_department_input"))
        composeRule.onNodeWithTag("profile_department_input")
            .performTextClearance()
        composeRule.onNodeWithTag("profile_department_input")
            .performTextInput("CSE")
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("profile_settings_screen")
            .performScrollToNode(hasTestTag("profile_year_dropdown"))
        composeRule.onNodeWithTag("profile_year_dropdown").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("3rd Year").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("profile_settings_screen")
            .performScrollToNode(hasTestTag("save_profile_button"))
        composeRule.onNodeWithTag("profile_settings_screen")
            .performTouchInput { swipeUp() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("save_profile_button")
            .assertIsDisplayed()
            .performClick()
        composeRule.waitForIdle()

        assertEquals("CSE", savedDepartment)
        assertEquals(listOf("3rd Year", "Kotlin"), savedSkills)
    }

    @Test
    fun taskStatusBarChartCard_rendersFourBarsWithCountsAndUpdatesDetailPanelOnClick() {
        val summary = AnalyticsCalculator.computeTaskStatusBarData(
            tasks = listOf(
                TaskItem(id = "t1", status = TaskStatus.ASSIGNED.name, estimatedHours = 2.0),
                TaskItem(id = "t2", status = TaskStatus.IN_PROGRESS.name, estimatedHours = 4.0, loggedHours = 3.0),
                TaskItem(id = "t3", status = TaskStatus.IN_PROGRESS.name, estimatedHours = 3.0, loggedHours = 1.5),
                TaskItem(id = "t4", status = TaskStatus.APPROVED.name, estimatedHours = 4.0, loggedHours = 4.0)
            ),
            memberUid = null
        )

        composeRule.setContent {
            TeamFlowTheme {
                TaskStatusBarChartCard(summary = summary)
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("task_bar_chart_card").assertIsDisplayed()
        composeRule.onNodeWithTag("task_bar_chart_canvas").assertIsDisplayed()
        composeRule.onNodeWithTag("bar_count_assigned", useUnmergedTree = true).assertTextContains("1")
        composeRule.onNodeWithTag("bar_count_in_progress", useUnmergedTree = true).assertTextContains("2")
        composeRule.onNodeWithTag("bar_count_submitted", useUnmergedTree = true).assertTextContains("0")
        composeRule.onNodeWithTag("bar_count_approved", useUnmergedTree = true).assertTextContains("1")
        composeRule.onNodeWithTag("bar_detail_panel").assertIsDisplayed()
        composeRule.onNodeWithText("Assigned (1 task)").assertIsDisplayed()

        composeRule.onNodeWithTag("bar_stage_in_progress").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("In Progress (2 tasks)").assertIsDisplayed()
        composeRule.onNodeWithText("Logged Hours: 4.5h • Estimated Hours: 7.0h", substring = true)
            .assertIsDisplayed()
    }

    @Test
    fun taskDetailScreen_viewAllProofsDialogOpensPaginatesAndSearchesByMemberName() {
        val task = TaskItem(
            id = "task_proofs",
            teamId = "team_1",
            adminUid = "admin_1",
            title = "Lab File Verification",
            description = "Upload proof screenshots for each lab exercise.",
            category = "Documentation",
            priority = TaskPriority.HIGH.name,
            status = TaskStatus.IN_PROGRESS.name,
            assigneeUids = listOf("u_k", "u_m"),
            assigneeNames = listOf("Karthik", "Meera"),
            createdByUid = "admin_1",
            createdByName = "Coordinator",
            startDate = "2026-12-01",
            dueDate = "2026-12-10",
            dueTime = "18:00"
        )
        val members = listOf(
            TeamMember(id = "admin_1", teamId = "team_1", uid = "admin_1", displayName = "Coordinator", role = MemberRole.OWNER.name),
            TeamMember(id = "u_k", teamId = "team_1", uid = "u_k", displayName = "Karthik", role = MemberRole.MEMBER.name),
            TeamMember(id = "u_m", teamId = "team_1", uid = "u_m", displayName = "Meera", role = MemberRole.MEMBER.name)
        )
        val attachments = buildList {
            add(
                TaskAttachment(
                    id = "ref_doc_1",
                    teamId = "team_1",
                    taskId = "task_proofs",
                    uploaderUid = "admin_1",
                    uploaderName = "Coordinator",
                    fileName = "reference_brief.pdf",
                    mimeType = "application/pdf",
                    sizeBytes = 4096L,
                    isReferenceDoc = true
                )
            )
            repeat(26) { idx ->
                val isKarthik = idx % 2 == 0
                add(
                    TaskAttachment(
                        id = "att_$idx",
                        teamId = "team_1",
                        taskId = "task_proofs",
                        uploaderUid = if (isKarthik) "u_k" else "u_m",
                        uploaderName = if (isKarthik) "Karthik" else "Meera",
                        fileName = "proof_${idx + 1}.png",
                        mimeType = "image/png",
                        sizeBytes = 2048L,
                        isReferenceDoc = false
                    )
                )
            }
        }

        composeRule.setContent {
            TeamFlowTheme {
                TaskDetailScreen(
                    detailState = UiState.Success(
                        TaskDetailBundle(
                            task = task,
                            submissions = emptyList(),
                            comments = emptyList(),
                            attachments = attachments
                        )
                    ),
                    isAdmin = true,
                    members = members,
                    currentUserId = "admin_1",
                    onBack = {},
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

        composeRule.onAllNodes(hasScrollAction()).onFirst()
            .performScrollToNode(hasTestTag("view_all_proofs_button"))
        composeRule.onNodeWithTag("view_all_proofs_button")
            .assertIsDisplayed()
            .performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("view_all_proofs_dialog").assertIsDisplayed()
        composeRule.onNodeWithText("All Uploaded Proofs (26)").assertIsDisplayed()
        composeRule.onNodeWithTag("proof_grid_card_ref_doc_1").assertDoesNotExist()
        composeRule.onNodeWithTag("proof_grid_card_att_0").assertExists()

        // Initially paginated to 24; att_25 appears after clicking Show More.
        composeRule.onNodeWithTag("proof_grid_card_att_25").assertDoesNotExist()
        composeRule.onNodeWithTag("view_all_proofs_grid")
            .performScrollToNode(hasTestTag("view_all_proofs_load_more"))
        composeRule.onNodeWithTag("view_all_proofs_load_more").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("view_all_proofs_grid")
            .performScrollToNode(hasTestTag("proof_grid_card_att_25"))
        composeRule.onNodeWithTag("proof_grid_card_att_25").assertExists()

        // Search filters down to Meera's 13 proofs.
        composeRule.onNodeWithTag("view_all_proofs_search_input")
            .performTextInput("Meera")
        composeRule.waitForIdle()

        composeRule.onNodeWithText("All Uploaded Proofs (13)").assertIsDisplayed()
        composeRule.onNodeWithTag("proof_grid_card_att_0").assertDoesNotExist()
        composeRule.onNodeWithTag("view_all_proofs_grid")
            .performScrollToNode(hasTestTag("proof_grid_card_att_1"))
        assertTrue(
            composeRule.onAllNodesWithTag("proof_grid_card_att_1").fetchSemanticsNodes().isNotEmpty()
        )
    }
}
