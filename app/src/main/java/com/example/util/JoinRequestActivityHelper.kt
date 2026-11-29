package com.example.util

import com.example.data.model.ActivityLog
import com.example.data.model.JoinRequestStatus
import com.example.data.model.WorkspaceJoinRequest
import kotlin.math.abs

enum class JoinRequestActivityType(val label: String) {
    SUBMITTED("Submitted"),
    ACCEPTED("Accepted"),
    REJECTED("Rejected")
}

data class JoinRequestActivityEvent(
    val id: String,
    val type: JoinRequestActivityType,
    val applicantUid: String,
    val applicantName: String,
    val applicantEmail: String,
    val workspaceName: String,
    val adminUid: String? = null,
    val adminName: String? = null,
    val timestampMillis: Long,
    val formattedTimestamp: String,
    val note: String? = null
) {
    val sortOrderTieBreaker: Int
        get() = when (type) {
            JoinRequestActivityType.ACCEPTED -> 2
            JoinRequestActivityType.REJECTED -> 1
            JoinRequestActivityType.SUBMITTED -> 0
        }
}

object JoinRequestActivityHelper {

    private const val DUPLICATE_WINDOW_MILLIS = 60_000L

    fun buildEvents(
        joinRequests: List<WorkspaceJoinRequest>,
        activityLogs: List<ActivityLog>,
        defaultWorkspaceName: String = ""
    ): List<JoinRequestActivityEvent> {
        val events = mutableListOf<JoinRequestActivityEvent>()
        val joinLogs = activityLogs.filter {
            it.action == "JOIN_REQUEST_SUBMITTED" ||
                it.action == "JOIN_REQUEST_APPROVED" ||
                it.action == "JOIN_REQUEST_REJECTED"
        }

        for (req in joinRequests) {
            val applicantName = req.applicantName.ifBlank { "Applicant" }
            val workspaceName = req.teamName.ifBlank { defaultWorkspaceName.ifBlank { "Workspace" } }
            val submittedMillis = req.requestedAtMillis.takeIf { it > 0L }
                ?: req.createdAt?.toDate()?.time
                ?: 0L
            val submittedLabel = when {
                submittedMillis > 0L -> IstTime.formatMillisIst(submittedMillis)
                req.requestDate.isNotBlank() -> req.requestDate
                else -> "Just now"
            }

            events += JoinRequestActivityEvent(
                id = "${req.id}_submitted",
                type = JoinRequestActivityType.SUBMITTED,
                applicantUid = req.applicantUid,
                applicantName = applicantName,
                applicantEmail = req.applicantEmail,
                workspaceName = workspaceName,
                adminUid = null,
                adminName = null,
                timestampMillis = submittedMillis,
                formattedTimestamp = submittedLabel,
                note = null
            )

            val parsedStatus = req.parsedStatus
            if (parsedStatus == JoinRequestStatus.ACCEPTED || parsedStatus == JoinRequestStatus.REJECTED) {
                val expectedAction = if (parsedStatus == JoinRequestStatus.ACCEPTED) {
                    "JOIN_REQUEST_APPROVED"
                } else {
                    "JOIN_REQUEST_REJECTED"
                }
                val matchingLog = joinLogs.firstOrNull { log ->
                    log.action == expectedAction && (
                        log.targetId == req.id ||
                            (req.applicantUid.isNotBlank() && log.targetId == req.applicantUid) ||
                            log.targetTitle.equals(req.applicantName, ignoreCase = true)
                        )
                }

                val reviewedMillis = req.reviewedAtMillis.takeIf { it > 0L }
                    ?: matchingLog?.createdAt?.toDate()?.time
                    ?: req.updatedAt?.toDate()?.time
                    ?: submittedMillis

                val adminName = req.reviewedByName?.takeIf { it.isNotBlank() }
                    ?: matchingLog?.actorName?.takeIf { it.isNotBlank() }
                    ?: "Workspace Admin"

                val adminUid = req.reviewedByUid?.takeIf { it.isNotBlank() }
                    ?: matchingLog?.actorUid?.takeIf { it.isNotBlank() }

                val eventType = if (parsedStatus == JoinRequestStatus.ACCEPTED) {
                    JoinRequestActivityType.ACCEPTED
                } else {
                    JoinRequestActivityType.REJECTED
                }

                val reviewedLabel = when {
                    reviewedMillis > 0L -> IstTime.formatMillisIst(reviewedMillis)
                    else -> "Just now"
                }

                events += JoinRequestActivityEvent(
                    id = "${req.id}_${eventType.name.lowercase()}",
                    type = eventType,
                    applicantUid = req.applicantUid,
                    applicantName = applicantName,
                    applicantEmail = req.applicantEmail,
                    workspaceName = workspaceName,
                    adminUid = adminUid,
                    adminName = adminName,
                    timestampMillis = reviewedMillis,
                    formattedTimestamp = reviewedLabel,
                    note = req.reviewNote?.takeIf { it.isNotBlank() }
                )
            }
        }

        // Preserve any additional historical audit entries (e.g., an earlier rejection before re-submission)
        for (log in joinLogs) {
            val logType = when (log.action) {
                "JOIN_REQUEST_APPROVED" -> JoinRequestActivityType.ACCEPTED
                "JOIN_REQUEST_REJECTED" -> JoinRequestActivityType.REJECTED
                "JOIN_REQUEST_SUBMITTED" -> JoinRequestActivityType.SUBMITTED
                else -> continue
            }
            val logMillis = log.createdAt?.toDate()?.time ?: 0L
            val logTargetName = log.targetTitle.ifBlank { "Applicant" }
            val alreadyRepresented = events.any { existing ->
                if (existing.type != logType) return@any false
                val matchesTarget = (log.targetId.isNotBlank() && (
                    existing.applicantUid == log.targetId ||
                        existing.id.startsWith("${log.targetId}_")
                    )) || existing.applicantName.equals(logTargetName, ignoreCase = true)
                if (!matchesTarget) return@any false
                existing.timestampMillis == 0L ||
                    logMillis == 0L ||
                    abs(existing.timestampMillis - logMillis) <= DUPLICATE_WINDOW_MILLIS
            }
            if (!alreadyRepresented) {
                events += JoinRequestActivityEvent(
                    id = "log_${log.id}",
                    type = logType,
                    applicantUid = log.targetId,
                    applicantName = logTargetName,
                    applicantEmail = "",
                    workspaceName = defaultWorkspaceName.ifBlank { "Workspace" },
                    adminUid = log.actorUid.takeIf { it.isNotBlank() },
                    adminName = if (logType == JoinRequestActivityType.SUBMITTED) {
                        null
                    } else {
                        log.actorName.ifBlank { "Workspace Admin" }
                    },
                    timestampMillis = logMillis,
                    formattedTimestamp = if (logMillis > 0L) {
                        IstTime.formatMillisIst(logMillis)
                    } else {
                        IstTime.formatTimestamp(log.createdAt)
                    },
                    note = log.details.takeIf { it.isNotBlank() }
                )
            }
        }

        return events.sortedWith(
            compareByDescending<JoinRequestActivityEvent> { it.timestampMillis }
                .thenByDescending { it.sortOrderTieBreaker }
                .thenBy { it.applicantName.lowercase() }
        )
    }
}
