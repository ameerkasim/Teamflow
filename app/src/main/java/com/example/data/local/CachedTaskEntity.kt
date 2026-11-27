package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.data.model.TaskItem

@Entity(tableName = "cached_tasks")
data class CachedTaskEntity(
    @PrimaryKey val id: String,
    val teamId: String,
    val adminUid: String,
    val title: String,
    val description: String?,
    val descriptionImageUrls: String,
    val instructions: String?,
    val category: String,
    val tags: String,
    val priority: String,
    val status: String,
    val assigneeUids: String,
    val assigneeNames: String,
    val createdByUid: String,
    val createdByName: String,
    val startDate: String,
    val dueDate: String,
    val dueTime: String,
    val estimatedHours: Double,
    val loggedHours: Double,
    val progressPercent: Long,
    val assignedAtMillis: Long,
    val deadlineAtMillis: Long,
    val maxPoints: Double,
    val blockerReason: String?,
    val cancellationReason: String?,
    val latestFeedback: String?,
    val latestSubmissionSummary: String?,
    val archived: Boolean,
    val updatedAtSeconds: Long
) {
    fun toTaskItem(): TaskItem {
        return TaskItem(
            id = id,
            teamId = teamId,
            adminUid = adminUid,
            title = title,
            description = description,
            descriptionImageUrls = descriptionImageUrls.split(",").filter { it.isNotBlank() },
            instructions = instructions,
            category = category,
            tags = tags.split(",").filter { it.isNotBlank() },
            priority = priority,
            status = status,
            assigneeUids = assigneeUids.split(",").filter { it.isNotBlank() },
            assigneeNames = assigneeNames.split("|").filter { it.isNotBlank() },
            createdByUid = createdByUid,
            createdByName = createdByName,
            startDate = startDate,
            dueDate = dueDate,
            dueTime = dueTime,
            estimatedHours = estimatedHours,
            loggedHours = loggedHours,
            progressPercent = progressPercent,
            assignedAtMillis = assignedAtMillis,
            deadlineAtMillis = deadlineAtMillis,
            maxPoints = maxPoints,
            blockerReason = blockerReason,
            cancellationReason = cancellationReason,
            latestFeedback = latestFeedback,
            latestSubmissionSummary = latestSubmissionSummary,
            archived = archived
        )
    }

    companion object {
        fun fromTaskItem(task: TaskItem): CachedTaskEntity {
            return CachedTaskEntity(
                id = task.id.ifBlank { "task_${System.currentTimeMillis()}" },
                teamId = task.teamId,
                adminUid = task.adminUid,
                title = task.title,
                description = task.description,
                descriptionImageUrls = task.descriptionImageUrls.joinToString(","),
                instructions = task.instructions,
                category = task.category,
                tags = task.tags.joinToString(","),
                priority = task.priority,
                status = task.status,
                assigneeUids = task.assigneeUids.joinToString(","),
                assigneeNames = task.assigneeNames.joinToString("|"),
                createdByUid = task.createdByUid,
                createdByName = task.createdByName,
                startDate = task.startDate,
                dueDate = task.dueDate,
                dueTime = task.dueTime,
                estimatedHours = task.estimatedHours,
                loggedHours = task.loggedHours,
                progressPercent = task.progressPercent,
                assignedAtMillis = task.assignedAtMillis,
                deadlineAtMillis = task.deadlineAtMillis,
                maxPoints = task.maxPoints,
                blockerReason = task.blockerReason,
                cancellationReason = task.cancellationReason,
                latestFeedback = task.latestFeedback,
                latestSubmissionSummary = task.latestSubmissionSummary,
                archived = task.archived,
                updatedAtSeconds = task.updatedAt?.seconds ?: task.createdAt?.seconds ?: System.currentTimeMillis() / 1000
            )
        }
    }
}
