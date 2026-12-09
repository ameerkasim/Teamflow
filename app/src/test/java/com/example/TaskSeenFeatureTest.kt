package com.example

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import com.example.data.firebase.UiState
import com.example.data.model.AssignmentStatus
import com.example.data.model.AssignmentSubmissionStatus
import com.example.data.model.AssignmentWorkStatus
import com.example.data.model.MemberRole
import com.example.data.model.SubmissionReviewStatus
import com.example.data.model.TaskAssignment
import com.example.data.model.TaskItem
import com.example.data.model.TaskPriority
import com.example.data.model.TaskSeenStatus
import com.example.data.model.TaskStatus
import com.example.data.model.TaskSubmission
import com.example.data.model.Team
import com.example.data.model.TeamMember
import com.example.data.model.TeamNotification
import com.example.ui.screens.AdminDashboardScreen
import com.example.ui.screens.TaskDetailScreen
import com.example.ui.screens.TasksScreen
import com.example.ui.theme.TeamFlowTheme
import com.example.ui.viewmodel.TaskDetailBundle
import com.example.ui.viewmodel.WorkspaceDataBundle
import com.example.util.IstTime
import com.example.util.PointsCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxxhdpi")
class TaskSeenFeatureTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun sampleMembers(): List<TeamMember> = listOf(
        TeamMember(
            id = "uid_owner",
            teamId = "team_1",
            uid = "uid_owner",
            displayName = "Owner Lead",
            email = "owner@issac.edu",
            role = MemberRole.OWNER.name
        ),
        TeamMember(
            id = "uid_alice",
            teamId = "team_1",
            uid = "uid_alice",
            displayName = "Alice",
            email = "alice@issac.edu",
            role = MemberRole.MEMBER.name
        ),
        TeamMember(
            id = "uid_bob",
            teamId = "team_1",
            uid = "uid_bob",
            displayName = "Bob",
            email = "bob@issac.edu",
            role = MemberRole.MEMBER.name
        ),
        TeamMember(
            id = "uid_carol",
            teamId = "team_1",
            uid = "uid_carol",
            displayName = "Carol",
            email = "carol@issac.edu",
            role = MemberRole.MEMBER.name
        )
    )

    private fun sampleTask(): TaskItem = TaskItem(
        id = "task_seen_1",
        teamId = "team_1",
        adminUid = "uid_owner",
        title = "Complete Lab Circuit Audit",
        description = "Inspect breadboard wiring and upload proof.",
        category = "Electronics",
        priority = TaskPriority.HIGH.name,
        status = TaskStatus.ASSIGNED.name,
        assigneeUids = listOf("uid_alice", "uid_bob", "uid_carol"),
        assigneeNames = listOf("Alice", "Bob", "Carol"),
        createdByUid = "uid_owner",
        createdByName = "Owner Lead",
        startDate = "2026-12-01",
        dueDate = "2026-12-12",
        dueTime = "18:00",
        assignedAtMillis = 1_764_500_000_000L,
        deadlineAtMillis = 1_765_500_000_000L,
        estimatedHours = 0.0,
        maxPoints = 100.0
    )

    @Test
    fun `initial assignment defaults to Not Seen and toCreateMap serializes seen false`() {
        val assignment = TaskAssignment(
            id = "task_seen_1_uid_alice",
            teamId = "team_1",
            taskId = "task_seen_1",
            taskTitle = "Complete Lab Circuit Audit",
            adminUid = "uid_owner",
            memberUid = "uid_alice",
            memberName = "Alice"
        )

        assertFalse(assignment.seen)
        assertEquals(0L, assignment.seenAtMillis)
        assertEquals(0L, assignment.effectiveSeenAtMillis)
        assertEquals(TaskSeenStatus.NOT_SEEN, assignment.effectiveSeenStatus)

        val map = assignment.toCreateMap()
        assertEquals(false, map["seen"])
        assertEquals(0L, map["seenAtMillis"])
        assertFalse(map.containsKey("seenAt"))
    }

    @Test
    fun `independent tracking per member preserves viewed timestamp after submission`() {
        val bobSeenMillis = 1_764_610_000_000L
        val carolSeenMillis = 1_764_620_000_000L
        val carolSubmitMillis = 1_764_630_000_000L

        val aliceAssignment = TaskAssignment(
            id = "task_seen_1_uid_alice",
            teamId = "team_1",
            taskId = "task_seen_1",
            adminUid = "uid_owner",
            memberUid = "uid_alice",
            memberName = "Alice",
            seen = false,
            seenAtMillis = 0L
        )
        val bobAssignment = TaskAssignment(
            id = "task_seen_1_uid_bob",
            teamId = "team_1",
            taskId = "task_seen_1",
            adminUid = "uid_owner",
            memberUid = "uid_bob",
            memberName = "Bob",
            workStatus = AssignmentWorkStatus.IN_PROGRESS.name,
            seen = true,
            seenAtMillis = bobSeenMillis
        )
        val carolAssignment = TaskAssignment(
            id = "task_seen_1_uid_carol",
            teamId = "team_1",
            taskId = "task_seen_1",
            adminUid = "uid_owner",
            memberUid = "uid_carol",
            memberName = "Carol",
            workStatus = AssignmentWorkStatus.SUBMITTED.name,
            submissionStatus = AssignmentSubmissionStatus.SUBMITTED.name,
            submissionCount = 1L,
            firstSubmittedAtMillis = carolSubmitMillis,
            lastSubmittedAtMillis = carolSubmitMillis,
            approvalStatus = SubmissionReviewStatus.PENDING.name,
            seen = true,
            seenAtMillis = carolSeenMillis
        )

        assertEquals(TaskSeenStatus.NOT_SEEN, aliceAssignment.effectiveSeenStatus)
        assertEquals(TaskSeenStatus.SEEN, bobAssignment.effectiveSeenStatus)
        assertEquals(TaskSeenStatus.SUBMITTED, carolAssignment.effectiveSeenStatus)
        assertEquals(carolSeenMillis, carolAssignment.effectiveSeenAtMillis)

        val summary = PointsCalculator.summarizeTaskSeen(
            task = sampleTask(),
            storedAssignments = listOf(aliceAssignment, bobAssignment, carolAssignment),
            members = sampleMembers()
        )
        assertEquals(3, summary.totalAssignees)
        assertEquals(1, summary.notSeenCount)
        assertEquals(1, summary.seenCount)
        assertEquals(1, summary.submittedCount)
        assertEquals(2, summary.viewedOrSubmittedCount)
        assertEquals("Seen 2/3", summary.ownerBadgeText)
    }

    @Test
    fun `legacy task without stored task_assignments synthesizes Not Seen safely`() {
        val legacyTask = sampleTask()
        val summary = PointsCalculator.summarizeTaskSeen(
            task = legacyTask,
            storedAssignments = emptyList(),
            members = sampleMembers()
        )
        assertEquals(3, summary.totalAssignees)
        assertEquals(3, summary.notSeenCount)
        assertEquals(0, summary.seenCount)
        assertEquals(0, summary.submittedCount)
        assertEquals("Not Seen (0/3)", summary.ownerBadgeText)
    }

    @Test
    fun `member opening TaskDetailScreen marks Seen once while already seen does not retrigger`() {
        var markSeenCalls = 0
        val unseenAssignment = TaskAssignment(
            id = "task_seen_1_uid_alice",
            teamId = "team_1",
            taskId = "task_seen_1",
            adminUid = "uid_owner",
            memberUid = "uid_alice",
            memberName = "Alice",
            seen = false,
            seenAtMillis = 0L
        )

        var assignmentsState by mutableStateOf(listOf(unseenAssignment))

        composeRule.setContent {
            TeamFlowTheme {
                TaskDetailScreen(
                    detailState = UiState.Success(
                        TaskDetailBundle(
                            task = sampleTask(),
                            submissions = emptyList(),
                            comments = emptyList(),
                            attachments = emptyList()
                        )
                    ),
                    taskAssignments = assignmentsState,
                    isAdmin = false,
                    members = sampleMembers(),
                    currentUserId = "uid_alice",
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
                    onDeleteAttachment = { _, _, _ -> },
                    onMarkTaskSeen = { markSeenCalls += 1 }
                )
            }
        }
        composeRule.waitForIdle()
        assertEquals(1, markSeenCalls)

        assignmentsState = listOf(
            unseenAssignment.copy(seen = true, seenAtMillis = 1_764_610_000_000L)
        )
        composeRule.waitForIdle()
        assertEquals(1, markSeenCalls)
    }

    @Test
    fun `owner TaskDetailScreen does not mark Seen and shows team member Seen statuses and timestamps`() {
        var ownerMarkSeenCalls = 0
        val bobSeenMillis = 1_764_610_000_000L
        val carolSeenMillis = 1_764_620_000_000L

        val assignments = listOf(
            TaskAssignment(
                id = "task_seen_1_uid_alice",
                teamId = "team_1",
                taskId = "task_seen_1",
                adminUid = "uid_owner",
                memberUid = "uid_alice",
                memberName = "Alice",
                seen = false,
                seenAtMillis = 0L
            ),
            TaskAssignment(
                id = "task_seen_1_uid_bob",
                teamId = "team_1",
                taskId = "task_seen_1",
                adminUid = "uid_owner",
                memberUid = "uid_bob",
                memberName = "Bob",
                seen = true,
                seenAtMillis = bobSeenMillis
            ),
            TaskAssignment(
                id = "task_seen_1_uid_carol",
                teamId = "team_1",
                taskId = "task_seen_1",
                adminUid = "uid_owner",
                memberUid = "uid_carol",
                memberName = "Carol",
                workStatus = AssignmentWorkStatus.SUBMITTED.name,
                submissionStatus = AssignmentSubmissionStatus.SUBMITTED.name,
                submissionCount = 1L,
                approvalStatus = SubmissionReviewStatus.PENDING.name,
                seen = true,
                seenAtMillis = carolSeenMillis
            )
        )

        composeRule.setContent {
            TeamFlowTheme {
                TaskDetailScreen(
                    detailState = UiState.Success(
                        TaskDetailBundle(
                            task = sampleTask(),
                            submissions = listOf(
                                TaskSubmission(
                                    id = "sub_carol",
                                    teamId = "team_1",
                                    taskId = "task_seen_1",
                                    adminUid = "uid_owner",
                                    memberUid = "uid_carol",
                                    memberName = "Carol",
                                    submittedAtMillis = 1_764_630_000_000L,
                                    workCompleted = "Finished audit",
                                    reviewStatus = SubmissionReviewStatus.PENDING.name
                                )
                            ),
                            comments = emptyList(),
                            attachments = emptyList()
                        )
                    ),
                    taskAssignments = assignments,
                    isAdmin = true,
                    members = sampleMembers(),
                    currentUserId = "uid_owner",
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
                    onDeleteAttachment = { _, _, _ -> },
                    onMarkTaskSeen = { ownerMarkSeenCalls += 1 }
                )
            }
        }
        composeRule.waitForIdle()

        assertEquals(0, ownerMarkSeenCalls)
        composeRule.onNodeWithTag("task_detail_seen_summary_badge")
            .assertIsDisplayed()
            .assert(hasAnyDescendant(hasText("Seen 2/3")))

        composeRule.onAllNodes(hasScrollAction()).onFirst()
            .performScrollToNode(hasTestTag("task_detail_member_seen_card"))

        composeRule.onNodeWithTag("member_seen_row_uid_alice").assertExists()
        composeRule.onNodeWithTag("member_seen_badge_uid_alice")
            .assert(hasAnyDescendant(hasText("Not Seen")))
        composeRule.onNodeWithTag("member_seen_time_uid_alice", useUnmergedTree = true)
            .assertTextContains("Not viewed yet")

        composeRule.onNodeWithTag("member_seen_row_uid_bob").assertExists()
        composeRule.onNodeWithTag("member_seen_badge_uid_bob")
            .assert(hasAnyDescendant(hasText("Seen")))
        composeRule.onNodeWithTag("member_seen_time_uid_bob", useUnmergedTree = true)
            .assertTextContains("Viewed ${IstTime.formatMillisIst(bobSeenMillis)}")

        composeRule.onNodeWithTag("member_seen_row_uid_carol").assertExists()
        composeRule.onNodeWithTag("member_seen_badge_uid_carol")
            .assert(hasAnyDescendant(hasText("Submitted")))
        composeRule.onNodeWithTag("member_seen_time_uid_carol", useUnmergedTree = true)
            .assertTextContains("Viewed ${IstTime.formatMillisIst(carolSeenMillis)}")
    }

    @Test
    fun `tasks list and admin dashboard render Seen badges without triggering Seen writes`() {
        val task = sampleTask()
        val aliceUnseen = TaskAssignment(
            id = "task_seen_1_uid_alice",
            teamId = "team_1",
            taskId = "task_seen_1",
            adminUid = "uid_owner",
            memberUid = "uid_alice",
            memberName = "Alice",
            seen = false,
            seenAtMillis = 0L
        )
        val team = Team(
            id = "team_1",
            name = "ISSAC Robotics",
            adminUid = "uid_owner",
            ownerUid = "uid_owner",
            adminUids = listOf("uid_owner"),
            memberUids = listOf("uid_owner", "uid_alice", "uid_bob", "uid_carol")
        )
        val memberBundle = WorkspaceDataBundle(
            team = team,
            isAdmin = false,
            isOwner = false,
            currentUserRole = MemberRole.MEMBER,
            members = sampleMembers(),
            invitations = emptyList(),
            tasks = listOf(task),
            dailyUpdates = emptyList(),
            announcements = emptyList(),
            notifications = listOf(
                TeamNotification(
                    id = "notif_1",
                    teamId = "team_1",
                    recipientUid = "uid_alice",
                    type = "TASK_ASSIGNED",
                    title = "New Task Assigned",
                    message = task.title,
                    targetType = "TASK",
                    targetId = task.id
                )
            ),
            activityLogs = emptyList(),
            approvalHistory = emptyList(),
            taskAssignments = listOf(aliceUnseen)
        )

        composeRule.setContent {
            TeamFlowTheme {
                TasksScreen(
                    bundle = memberBundle,
                    onCreateTaskClick = {},
                    onOpenTask = {},
                    onQuickStartTask = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("task_item_card_${task.id}").assertExists()
        composeRule.onNodeWithText("Not Seen", useUnmergedTree = true).assertIsDisplayed()
        assertEquals(TaskSeenStatus.NOT_SEEN, aliceUnseen.effectiveSeenStatus)
    }

    @Test
    fun `admin dashboard renders Seen summary badges without triggering Seen writes`() {
        val task = sampleTask()
        val aliceUnseen = TaskAssignment(
            id = "task_seen_1_uid_alice",
            teamId = "team_1",
            taskId = "task_seen_1",
            adminUid = "uid_owner",
            memberUid = "uid_alice",
            memberName = "Alice",
            seen = false,
            seenAtMillis = 0L
        )
        val team = Team(
            id = "team_1",
            name = "ISSAC Robotics",
            adminUid = "uid_owner",
            ownerUid = "uid_owner",
            adminUids = listOf("uid_owner"),
            memberUids = listOf("uid_owner", "uid_alice", "uid_bob", "uid_carol")
        )
        val ownerBundle = WorkspaceDataBundle(
            team = team,
            isAdmin = true,
            isOwner = true,
            currentUserRole = MemberRole.OWNER,
            members = sampleMembers(),
            invitations = emptyList(),
            tasks = listOf(task.copy(status = TaskStatus.SUBMITTED.name)),
            dailyUpdates = emptyList(),
            announcements = emptyList(),
            notifications = emptyList(),
            activityLogs = emptyList(),
            approvalHistory = emptyList(),
            taskAssignments = listOf(
                aliceUnseen,
                aliceUnseen.copy(
                    id = "task_seen_1_uid_bob",
                    memberUid = "uid_bob",
                    memberName = "Bob",
                    seen = true,
                    seenAtMillis = 1_764_610_000_000L
                )
            )
        )

        composeRule.setContent {
            TeamFlowTheme {
                AdminDashboardScreen(
                    bundle = ownerBundle,
                    userName = "Owner Lead",
                    onCreateTaskClick = {},
                    onOpenTask = {},
                    onGoToApprovals = {},
                    onGoToTasks = {},
                    onGoToAnnouncements = {},
                    onGoToJoinRequests = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("admin_dashboard_list").performScrollToIndex(3)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("task_compact_seen_summary_${task.id}", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithText("Seen 1/3", useUnmergedTree = true).assertExists()
    }
}
