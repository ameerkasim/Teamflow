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

object FcmPayloadParser {
    const val CHANNEL_ID_ASSIGNMENTS = "teamflow_task_assignments"
    const val CHANNEL_ID_APPROVALS = "teamflow_task_approvals"
    const val CHANNEL_ID_ALERTS = "teamflow_alerts"

    const val TYPE_TASK_ASSIGNED = "TASK_ASSIGNED"
    const val TYPE_SUBMISSION_APPROVED = "SUBMISSION_APPROVED"
    const val TYPE_TASK_APPROVED = "TASK_APPROVED"
    const val TYPE_SUBMISSION_RECEIVED = "SUBMISSION_RECEIVED"
    const val TYPE_TASK_SUBMITTED = "TASK_SUBMITTED"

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
            TYPE_TASK_ASSIGNED -> CHANNEL_ID_ASSIGNMENTS
            TYPE_SUBMISSION_APPROVED,
            TYPE_TASK_APPROVED,
            TYPE_SUBMISSION_RECEIVED,
            TYPE_TASK_SUBMITTED -> CHANNEL_ID_APPROVALS
            else -> CHANNEL_ID_ALERTS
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
            TYPE_TASK_ASSIGNED -> "New Task Assigned"
            TYPE_SUBMISSION_APPROVED, TYPE_TASK_APPROVED -> "Task Approved"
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
