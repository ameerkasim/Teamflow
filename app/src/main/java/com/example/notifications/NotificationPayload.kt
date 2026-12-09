package com.example.notifications

import android.content.Intent

data class NotificationNavigationTarget(
    val teamId: String,
    val taskId: String,
    val type: String,
    val targetType: String,
    val notificationId: String
)

data class PushNotificationPayload(
    val notificationId: String,
    val teamId: String,
    val taskId: String,
    val type: String,
    val targetType: String,
    val title: String,
    val body: String,
    val actorName: String,
    val channelId: String
)

enum class NotificationDestination {
    TASK_DETAIL,
    ANNOUNCEMENTS,
    SCHEDULED_TASKS,
    TEAM_JOIN_REQUESTS,
    WORKSPACE,
    UPDATES,
    LEADERBOARD,
    ALERTS_LIST
}

object FcmPayloadParser {
    const val CHANNEL_ID_ASSIGNMENTS = "teamflow_task_assignments"
    const val CHANNEL_ID_APPROVALS = "teamflow_task_approvals"
    const val CHANNEL_ID_ALERTS = "teamflow_alerts"

    const val TYPE_TASK_ASSIGNED = "TASK_ASSIGNED"
    const val TYPE_TASK_ASSIGNMENT_UPDATED = "TASK_ASSIGNMENT_UPDATED"
    const val TYPE_SCHEDULED_TASK_PUBLISHED = "SCHEDULED_TASK_PUBLISHED"
    const val TYPE_SUBMISSION_APPROVED = "SUBMISSION_APPROVED"
    const val TYPE_TASK_APPROVED = "TASK_APPROVED"
    const val TYPE_SUBMISSION_RECEIVED = "SUBMISSION_RECEIVED"
    const val TYPE_TASK_SUBMITTED = "TASK_SUBMITTED"
    const val TYPE_SUBMISSION_REJECTED = "SUBMISSION_REJECTED"
    const val TYPE_CHANGES_REQUESTED = "CHANGES_REQUESTED"
    const val TYPE_TASK_REJECTED = "TASK_REJECTED"
    const val TYPE_TASK_CANCELLED = "TASK_CANCELLED"

    const val EXTRA_TEAM_ID = "teamId"
    const val EXTRA_WORKSPACE_ID = "workspaceId"
    const val EXTRA_TASK_ID = "taskId"
    const val EXTRA_TARGET_ID = "targetId"
    const val EXTRA_TYPE = "type"
    const val EXTRA_NOTIFICATION_TYPE = "notificationType"
    const val EXTRA_TARGET_TYPE = "targetType"
    const val EXTRA_NOTIFICATION_ID = "notificationId"

    fun channelIdForType(type: String?): String {
        return when (type?.trim()?.uppercase()) {
            TYPE_TASK_ASSIGNED,
            TYPE_TASK_ASSIGNMENT_UPDATED,
            TYPE_SCHEDULED_TASK_PUBLISHED -> CHANNEL_ID_ASSIGNMENTS
            TYPE_SUBMISSION_APPROVED,
            TYPE_TASK_APPROVED,
            TYPE_SUBMISSION_RECEIVED,
            TYPE_TASK_SUBMITTED,
            TYPE_SUBMISSION_REJECTED,
            TYPE_CHANGES_REQUESTED,
            TYPE_TASK_REJECTED -> CHANNEL_ID_APPROVALS
            else -> CHANNEL_ID_ALERTS
        }
    }

    fun resolveDestination(
        targetType: String?,
        type: String?,
        targetId: String?,
        isAdmin: Boolean
    ): NotificationDestination {
        val cleanTargetType = targetType?.trim()?.uppercase().orEmpty()
        val cleanType = type?.trim()?.uppercase().orEmpty()
        val cleanTargetId = targetId?.trim().orEmpty()

        return when {
            cleanTargetType == "ANNOUNCEMENT" || cleanType.contains("ANNOUNCEMENT") ->
                NotificationDestination.ANNOUNCEMENTS

            cleanTargetType == "SCHEDULED_TASK" || cleanType == "TASK_REMINDER" -> when {
                isAdmin -> NotificationDestination.SCHEDULED_TASKS
                cleanTargetId.isNotBlank() && cleanType != "TASK_REMINDER" -> NotificationDestination.TASK_DETAIL
                else -> NotificationDestination.ALERTS_LIST
            }

            cleanTargetType == "JOIN_REQUEST" || cleanType == "JOIN_REQUEST_SUBMITTED" ->
                if (isAdmin) NotificationDestination.TEAM_JOIN_REQUESTS else NotificationDestination.ALERTS_LIST

            cleanTargetType == "TEAM" ||
                cleanType in setOf(
                    "ROLE_UPDATED",
                    "OWNERSHIP_TRANSFERRED",
                    "JOIN_REQUEST_APPROVED",
                    "JOIN_REQUEST_REJECTED"
                ) -> NotificationDestination.WORKSPACE

            cleanTargetType == "DAILY_UPDATE" ||
                cleanType in setOf("DAILY_UPDATE_APPROVED", "DAILY_UPDATE_REJECTED", "DAILY_UPDATE_REVIEWED") ->
                NotificationDestination.UPDATES

            cleanTargetType == "LEADERBOARD" || cleanType == "LEADERBOARD_ADJUSTED" ->
                NotificationDestination.LEADERBOARD

            (cleanTargetType == "TASK" || cleanTargetType.isBlank()) && cleanTargetId.isNotBlank() ->
                NotificationDestination.TASK_DETAIL

            cleanType == "POINTS_ADJUSTED" -> NotificationDestination.LEADERBOARD

            else -> NotificationDestination.ALERTS_LIST
        }
    }

    fun parseDataPayload(
        data: Map<String, String>,
        fallbackTitle: String? = null,
        fallbackBody: String? = null
    ): PushNotificationPayload? {
        val type = (data[EXTRA_TYPE] ?: data[EXTRA_NOTIFICATION_TYPE])?.trim().orEmpty()
        val teamId = (data[EXTRA_TEAM_ID] ?: data[EXTRA_WORKSPACE_ID])?.trim().orEmpty()
        val taskId = (data[EXTRA_TASK_ID] ?: data[EXTRA_TARGET_ID])?.trim().orEmpty()
        val targetType = data[EXTRA_TARGET_TYPE]?.trim().orEmpty().ifBlank { "TASK" }
        val notificationId = data[EXTRA_NOTIFICATION_ID]?.trim().orEmpty()
        val actorName = data["actorName"]?.trim().orEmpty().ifBlank { "ISSAC TEAM TASK MANAGEMENT" }

        val defaultTitle = when (type.uppercase()) {
            TYPE_TASK_ASSIGNED, TYPE_SCHEDULED_TASK_PUBLISHED -> "New Task Assigned"
            TYPE_SUBMISSION_APPROVED, TYPE_TASK_APPROVED -> "Task Approved"
            TYPE_TASK_CANCELLED -> "Task Cancelled"
            "POINTS_ADJUSTED", "LEADERBOARD_ADJUSTED" -> "Points Updated"
            "DAILY_UPDATE_APPROVED" -> "Daily Update Approved"
            "DAILY_UPDATE_REJECTED" -> "Daily Update Needs Revision"
            else -> "ISSAC TEAM TASK MANAGEMENT Update"
        }
        val title = data["title"]?.trim().orEmpty()
            .ifBlank { fallbackTitle?.trim().orEmpty() }
            .ifBlank { defaultTitle }
        val body = (data["body"] ?: data["message"])?.trim().orEmpty()
            .ifBlank { fallbackBody?.trim().orEmpty() }
            .ifBlank { "Open ISSAC TEAM TASK MANAGEMENT to view task details." }

        if (title.isBlank() && body.isBlank()) return null

        return PushNotificationPayload(
            notificationId = notificationId,
            teamId = teamId,
            taskId = taskId,
            type = type,
            targetType = targetType,
            title = title,
            body = body,
            actorName = actorName,
            channelId = channelIdForType(type)
        )
    }

    fun extractNavigationTarget(intent: Intent?): NotificationNavigationTarget? {
        if (intent == null) return null
        val extras = intent.extras ?: return null
        val teamId = (extras.getString(EXTRA_TEAM_ID) ?: extras.getString(EXTRA_WORKSPACE_ID))
            ?.trim()
            .orEmpty()
        val taskId = (extras.getString(EXTRA_TASK_ID) ?: extras.getString(EXTRA_TARGET_ID))
            ?.trim()
            .orEmpty()
        val type = (extras.getString(EXTRA_TYPE) ?: extras.getString(EXTRA_NOTIFICATION_TYPE))
            ?.trim()
            .orEmpty()
        val targetType = extras.getString(EXTRA_TARGET_TYPE)?.trim().orEmpty()
            .ifBlank { if (taskId.isNotBlank()) "TASK" else "" }
        val notificationId = extras.getString(EXTRA_NOTIFICATION_ID)?.trim().orEmpty()

        if (teamId.isBlank() && taskId.isBlank()) return null

        return NotificationNavigationTarget(
            teamId = teamId,
            taskId = taskId,
            type = type,
            targetType = targetType,
            notificationId = notificationId
        )
    }
}
