package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName
import com.google.firebase.firestore.ServerTimestamp

enum class MemberRole(val label: String) {
    OWNER("Owner"),
    ADMIN("Admin"),
    MEMBER("Member");

    val isPrivileged: Boolean
        get() = this == OWNER || this == ADMIN

    companion object {
        fun fromRaw(raw: String?): MemberRole =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: MEMBER
    }
}

enum class InvitationStatus(val label: String) {
    PENDING("Pending"),
    ACCEPTED("Accepted"),
    DECLINED("Declined"),
    REVOKED("Revoked"),
    EXPIRED("Expired");

    companion object {
        fun fromRaw(raw: String?): InvitationStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: PENDING
    }
}

enum class AccountStatus(val label: String) {
    ACTIVE("Active"),
    DEACTIVATED("Deactivated");

    companion object {
        fun fromRaw(raw: String?): AccountStatus =
            entries.firstOrNull { it.name == raw } ?: ACTIVE
    }
}

enum class TaskPriority(val label: String, val sortWeight: Int) {
    LOW("Low", 1),
    MEDIUM("Medium", 2),
    HIGH("High", 3),
    URGENT("Urgent", 4);

    companion object {
        fun fromRaw(raw: String?): TaskPriority =
            entries.firstOrNull { it.name == raw } ?: MEDIUM
    }
}

enum class TaskStatus(val label: String) {
    ASSIGNED("Assigned"),
    IN_PROGRESS("In Progress"),
    SUBMITTED("Submitted"),
    APPROVED("Approved"),
    REJECTED("Rejected"),
    BLOCKED("Blocked"),
    CANCELLED("Cancelled");

    companion object {
        fun fromRaw(raw: String?): TaskStatus =
            entries.firstOrNull { it.name == raw } ?: ASSIGNED
    }
}

enum class SubmissionReviewStatus(val label: String) {
    PENDING("Pending Review"),
    APPROVED("Approved"),
    REJECTED("Rejected"),
    CHANGES_REQUESTED("Changes Requested");

    companion object {
        fun fromRaw(raw: String?): SubmissionReviewStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

enum class AnnouncementPriority(val label: String) {
    NORMAL("Normal"),
    IMPORTANT("Important"),
    URGENT("Urgent");

    companion object {
        fun fromRaw(raw: String?): AnnouncementPriority =
            entries.firstOrNull { it.name == raw } ?: NORMAL
    }
}

enum class ReportType(val label: String, val description: String) {
    DAILY_TEAM("Daily Team Report", "Today's tasks, progress, and daily updates"),
    WEEKLY_TEAM("Weekly Team Report", "Monday to Sunday productivity breakdown"),
    INDIVIDUAL_MEMBER("Individual Member Report", "Task completion and hours for a single member"),
    MONTHLY_TEAM("Monthly Team Report", "30-day delivery, approval, and overdue summary"),
    CUSTOM_RANGE("Custom Date-Range Report", "Filtered activity across chosen dates"),
    TASK_SUMMARY("Task Report", "Detailed lifecycle breakdown for filtered tasks"),
    TEAM_PERFORMANCE("Team Performance Report", "On-time delivery, rejection rate, and update consistency");

    companion object {
        fun fromRaw(raw: String?): ReportType =
            entries.firstOrNull { it.name == raw } ?: TASK_SUMMARY
    }
}

enum class AssignmentStatus(val label: String) {
    ASSIGNED("Assigned"),
    REMOVED("Removed");

    companion object {
        fun fromRaw(raw: String?): AssignmentStatus =
            entries.firstOrNull { it.name == raw } ?: ASSIGNED
    }
}

enum class AssignmentWorkStatus(val label: String) {
    NOT_STARTED("Not Started"),
    IN_PROGRESS("In Progress"),
    SUBMITTED("Submitted"),
    APPROVED("Approved"),
    REJECTED("Rejected"),
    BLOCKED("Blocked");

    companion object {
        fun fromRaw(raw: String?): AssignmentWorkStatus =
            entries.firstOrNull { it.name == raw } ?: NOT_STARTED
    }
}

enum class AssignmentSubmissionStatus(val label: String) {
    NOT_SUBMITTED("Not Submitted"),
    SUBMITTED("Submitted"),
    RESUBMITTED("Resubmitted");

    companion object {
        fun fromRaw(raw: String?): AssignmentSubmissionStatus =
            entries.firstOrNull { it.name == raw } ?: NOT_SUBMITTED
    }
}

enum class ProofStatus(val label: String) {
    NONE("No Proof"),
    UPLOADED("Uploaded");

    companion object {
        fun fromRaw(raw: String?): ProofStatus =
            entries.firstOrNull { it.name == raw } ?: NONE
    }
}

enum class JoinRequestStatus(val label: String) {
    PENDING("Pending"),
    ACCEPTED("Accepted"),
    REJECTED("Rejected");

    companion object {
        fun fromRaw(raw: String?): JoinRequestStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: PENDING
    }

    fun matches(raw: String?): Boolean = name.equals(raw, ignoreCase = true)
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val photoUrl: String? = null,
    val phone: String? = null,
    val jobTitle: String? = null,
    val bio: String? = null,
    val skills: List<String> = emptyList(),
    val activeTeamId: String? = null,
    val timezone: String = "Asia/Kolkata",
    val notificationsEnabled: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = buildMap {
        put("userId", userId)
        put("displayName", displayName)
        put("email", email)
        photoUrl?.takeIf { it.isNotBlank() }?.let { put("photoUrl", it.take(500)) }
        phone?.takeIf { it.isNotBlank() }?.let { put("phone", it.take(40)) }
        jobTitle?.takeIf { it.isNotBlank() }?.let { put("jobTitle", it.take(80)) }
        bio?.takeIf { it.isNotBlank() }?.let { put("bio", it.take(400)) }
        if (skills.isNotEmpty()) put("skills", skills.take(15))
        activeTeamId?.takeIf { it.isNotBlank() }?.let { put("activeTeamId", it) }
        put("timezone", timezone)
        put("notificationsEnabled", notificationsEnabled)
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

enum class WorkspaceType(val label: String, val badgeLabel: String) {
    COLLEGE("College Workspace", "College"),
    CLASS("Class Workspace", "Class");

    companion object {
        fun fromRaw(raw: String?): WorkspaceType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: CLASS
    }
}

enum class ReportFormat(val label: String, val extension: String, val mimeType: String) {
    PDF("PDF (.pdf)", "pdf", "application/pdf"),
    DOCX("Word (.docx)", "docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
    XLSX("Excel (.xlsx)", "xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    companion object {
        fun fromRaw(raw: String?): ReportFormat =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: PDF
    }
}

@Keep
@IgnoreExtraProperties
data class Team(
    @DocumentId val id: String = "",
    val name: String = "",
    val description: String? = null,
    val workspaceType: String = WorkspaceType.CLASS.name,
    val timezone: String = "Asia/Kolkata",
    val adminUid: String = "",
    val adminEmail: String = "",
    val ownerUid: String = "",
    val ownerEmail: String = "",
    val adminUids: List<String> = emptyList(),
    val pendingAdminEmails: List<String> = emptyList(),
    val memberUids: List<String> = emptyList(),
    val memberEmails: List<String> = emptyList(),
    val weeklyTargetHours: Long = 40L,
    val allowSelfRevision: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedWorkspaceType: WorkspaceType
        get() = WorkspaceType.fromRaw(workspaceType)

    val effectiveOwnerUid: String
        get() = ownerUid.ifBlank { adminUid }

    val effectiveOwnerEmail: String
        get() = ownerEmail.ifBlank { adminEmail }

    fun effectiveAdminUids(): List<String> =
        (adminUids + listOf(effectiveOwnerUid, adminUid))
            .filter { it.isNotBlank() }
            .distinct()

    fun isOwner(uid: String): Boolean = uid.isNotBlank() && uid == effectiveOwnerUid

    fun isPrivileged(uid: String): Boolean = uid.isNotBlank() && uid in effectiveAdminUids()

    fun roleFor(uid: String): MemberRole = when {
        isOwner(uid) -> MemberRole.OWNER
        isPrivileged(uid) -> MemberRole.ADMIN
        else -> MemberRole.MEMBER
    }

    fun toCreateMap(): Map<String, Any> = buildMap {
        put("name", name.take(80))
        description?.takeIf { it.isNotBlank() }?.let { put("description", it.take(400)) }
        put("workspaceType", parsedWorkspaceType.name)
        put("timezone", timezone.take(60))
        put("adminUid", adminUid)
        put("adminEmail", adminEmail.take(160))
        put("ownerUid", effectiveOwnerUid)
        put("ownerEmail", effectiveOwnerEmail.take(160))
        put("adminUids", effectiveAdminUids().take(50))
        if (pendingAdminEmails.isNotEmpty()) put("pendingAdminEmails", pendingAdminEmails.distinct().take(50))
        put("memberUids", memberUids.distinct().take(250))
        put("memberEmails", memberEmails.distinct().take(250))
        put("weeklyTargetHours", weeklyTargetHours.coerceIn(1L, 168L))
        put("allowSelfRevision", allowSelfRevision)
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class TeamMember(
    @DocumentId val id: String = "",
    val teamId: String = "",
    val uid: String = "",
    val adminUid: String = "",
    val email: String = "",
    val displayName: String = "",
    val photoUrl: String? = null,
    val role: String = MemberRole.MEMBER.name,
    val accountStatus: String = AccountStatus.ACTIVE.name,
    val jobTitle: String? = null,
    val bio: String? = null,
    val skills: List<String> = emptyList(),
    val achievements: List<String> = emptyList(),
    val workSamples: List<String> = emptyList(),
    val totalFinalizedPoints: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedRole: MemberRole get() = MemberRole.fromRaw(role)
    val parsedStatus: AccountStatus get() = AccountStatus.fromRaw(accountStatus)

    fun effectiveRole(team: Team): MemberRole = when {
        team.isOwner(uid) || parsedRole == MemberRole.OWNER -> MemberRole.OWNER
        uid in team.effectiveAdminUids() || parsedRole == MemberRole.ADMIN -> MemberRole.ADMIN
        else -> MemberRole.MEMBER
    }

    fun toCreateMap(): Map<String, Any> = buildMap {
        put("teamId", teamId)
        put("uid", uid)
        put("adminUid", adminUid)
        put("email", email.take(160))
        put("displayName", displayName.take(80))
        photoUrl?.takeIf { it.isNotBlank() }?.let { put("photoUrl", it.take(500)) }
        put("role", role)
        put("accountStatus", accountStatus)
        jobTitle?.takeIf { it.isNotBlank() }?.let { put("jobTitle", it.take(80)) }
        bio?.takeIf { it.isNotBlank() }?.let { put("bio", it.take(500)) }
        if (skills.isNotEmpty()) put("skills", skills.take(15))
        if (achievements.isNotEmpty()) put("achievements", achievements.take(20))
        if (workSamples.isNotEmpty()) put("workSamples", workSamples.take(15))
        put("totalFinalizedPoints", totalFinalizedPoints.coerceIn(0.0, 1_000_000.0))
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class TeamInvitation(
    @DocumentId val id: String = "",
    val teamId: String = "",
    val teamName: String = "",
    val workspaceDescription: String? = null,
    val email: String = "",
    val invitedName: String = "",
    val role: String = MemberRole.MEMBER.name,
    val status: String = InvitationStatus.PENDING.name,
    val adminUid: String = "",
    val invitedByUid: String = "",
    val invitedByName: String = "",
    val tokenHash: String = "",
    val inviteLink: String = "",
    val expiresAtMillis: Long = 0L,
    val acceptedByUid: String? = null,
    val acceptedAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedRole: MemberRole get() = MemberRole.fromRaw(role)

    fun isExpired(nowMillis: Long = System.currentTimeMillis()): Boolean =
        expiresAtMillis > 0L && nowMillis > expiresAtMillis

    fun effectiveStatus(nowMillis: Long = System.currentTimeMillis()): InvitationStatus {
        val raw = InvitationStatus.fromRaw(status)
        return if (raw == InvitationStatus.PENDING && isExpired(nowMillis)) {
            InvitationStatus.EXPIRED
        } else {
            raw
        }
    }

    fun isActivePending(nowMillis: Long = System.currentTimeMillis()): Boolean =
        effectiveStatus(nowMillis) == InvitationStatus.PENDING

    fun toCreateMap(): Map<String, Any> = buildMap {
        put("teamId", teamId)
        put("teamName", teamName.take(80))
        workspaceDescription?.takeIf { it.isNotBlank() }?.let { put("workspaceDescription", it.take(400)) }
        put("email", email.trim().lowercase().take(160))
        put("invitedName", invitedName.trim().take(80))
        put("role", if (role == MemberRole.ADMIN.name) MemberRole.ADMIN.name else MemberRole.MEMBER.name)
        put("status", InvitationStatus.PENDING.name)
        put("adminUid", adminUid)
        if (invitedByUid.isNotBlank()) put("invitedByUid", invitedByUid)
        put("invitedByName", invitedByName.take(80))
        if (tokenHash.isNotBlank()) put("tokenHash", tokenHash.take(128))
        if (inviteLink.isNotBlank()) put("inviteLink", inviteLink.take(400))
        if (expiresAtMillis > 0L) put("expiresAtMillis", expiresAtMillis)
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class InviteLinkLookup(
    @DocumentId val id: String = "",
    val tokenHash: String = "",
    val teamId: String = "",
    val invitationId: String = "",
    val teamName: String = "",
    val workspaceDescription: String? = null,
    val invitedEmail: String = "",
    val invitedName: String = "",
    val role: String = MemberRole.MEMBER.name,
    val status: String = InvitationStatus.PENDING.name,
    val expiresAtMillis: Long = 0L,
    val adminUid: String = "",
    val invitedByUid: String = "",
    val invitedByName: String = "",
    @get:PropertyName("isShareable")
    @PropertyName("isShareable")
    val isShareable: Boolean = false,
    val acceptedByUid: String? = null,
    val acceptedAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedRole: MemberRole get() = MemberRole.fromRaw(role)

    fun isExpired(nowMillis: Long = System.currentTimeMillis()): Boolean =
        expiresAtMillis > 0L && nowMillis > expiresAtMillis

    fun effectiveStatus(nowMillis: Long = System.currentTimeMillis()): InvitationStatus {
        val raw = InvitationStatus.fromRaw(status)
        return if (raw == InvitationStatus.PENDING && isExpired(nowMillis)) {
            InvitationStatus.EXPIRED
        } else {
            raw
        }
    }

    fun toCreateMap(): Map<String, Any> = buildMap {
        put("tokenHash", tokenHash)
        put("teamId", teamId)
        put("invitationId", invitationId)
        put("teamName", teamName.take(80))
        workspaceDescription?.takeIf { it.isNotBlank() }?.let { put("workspaceDescription", it.take(400)) }
        if (invitedEmail.isNotBlank()) put("invitedEmail", invitedEmail.trim().lowercase().take(160))
        if (invitedName.isNotBlank()) put("invitedName", invitedName.trim().take(80))
        put("role", if (role == MemberRole.ADMIN.name) MemberRole.ADMIN.name else MemberRole.MEMBER.name)
        put("status", status.ifBlank { InvitationStatus.PENDING.name })
        put("expiresAtMillis", expiresAtMillis)
        put("adminUid", adminUid)
        put("invitedByUid", invitedByUid)
        put("invitedByName", invitedByName.take(80))
        if (isShareable) put("isShareable", true)
        acceptedByUid?.takeIf { it.isNotBlank() }?.let { put("acceptedByUid", it) }
        if (acceptedAtMillis > 0L) put("acceptedAtMillis", acceptedAtMillis)
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class WorkspaceJoinRequest(
    @DocumentId val id: String = "",
    val teamId: String = "",
    val teamName: String = "",
    val applicantUid: String = "",
    val applicantName: String = "",
    val applicantEmail: String = "",
    val applicantPhotoUrl: String? = null,
    val status: String = JoinRequestStatus.PENDING.name,
    val requestedAtMillis: Long = 0L,
    val requestDate: String = "",
    val tokenHash: String? = null,
    val reviewedByUid: String? = null,
    val reviewedByName: String? = null,
    val reviewedAtMillis: Long = 0L,
    val reviewNote: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedStatus: JoinRequestStatus get() = JoinRequestStatus.fromRaw(status)
    val createdAtMillis: Long get() = requestedAtMillis
    val adminReviewNote: String get() = reviewNote.orEmpty()

    fun toCreateMap(): Map<String, Any> = buildMap {
        put("teamId", teamId)
        put("teamName", teamName.take(80))
        put("applicantUid", applicantUid)
        put("applicantName", applicantName.trim().take(80))
        put("applicantEmail", applicantEmail.trim().lowercase().take(160))
        applicantPhotoUrl?.takeIf { it.isNotBlank() }?.let { put("applicantPhotoUrl", it.take(500)) }
        put("status", JoinRequestStatus.PENDING.name)
        put("requestedAtMillis", if (requestedAtMillis > 0L) requestedAtMillis else System.currentTimeMillis())
        put("requestDate", requestDate.ifBlank { "Today" }.take(60))
        tokenHash?.takeIf { it.isNotBlank() }?.let { put("tokenHash", it.take(128)) }
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class TaskItem(
    @DocumentId val id: String = "",
    val teamId: String = "",
    val adminUid: String = "",
    val title: String = "",
    val description: String? = null,
    val descriptionImageUrls: List<String> = emptyList(),
    val instructions: String? = null,
    val category: String = "General",
    val tags: List<String> = emptyList(),
    val priority: String = TaskPriority.MEDIUM.name,
    val manualPriority: String? = null,
    val status: String = TaskStatus.ASSIGNED.name,
    val assigneeUids: List<String> = emptyList(),
    val assigneeNames: List<String> = emptyList(),
    val createdByUid: String = "",
    val createdByName: String = "",
    val startDate: String = "",
    val startTime: String? = null,
    val dueDate: String = "",
    val dueTime: String = "18:00",
    val estimatedHours: Double = 2.0,
    val loggedHours: Double = 0.0,
    val progressPercent: Long = 0L,
    val assignedAtMillis: Long = 0L,
    val deadlineAtMillis: Long = 0L,
    val accessWindowExpiresAtMillis: Long = 0L,
    val maxPoints: Double = 0.0,
    val blockerReason: String? = null,
    val cancellationReason: String? = null,
    val latestFeedback: String? = null,
    val latestSubmissionSummary: String? = null,
    val archived: Boolean = false,
    val approvedAt: Timestamp? = null,
    val approvedByUid: String? = null,
    val approvedByName: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedPriority: TaskPriority get() = TaskPriority.fromRaw(priority)
    val parsedManualPriority: TaskPriority get() = TaskPriority.fromRaw(manualPriority ?: priority)
    val parsedStatus: TaskStatus get() = TaskStatus.fromRaw(status)

    fun toCreateMap(): Map<String, Any> = buildMap {
        put("teamId", teamId)
        put("adminUid", adminUid)
        put("title", title.trim().take(120))
        description?.takeIf { it.isNotBlank() }?.let { put("description", it.take(2000)) }
        val cleanDescriptionImages = descriptionImageUrls
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .take(6)
        if (cleanDescriptionImages.isNotEmpty()) put("descriptionImageUrls", cleanDescriptionImages)
        instructions?.takeIf { it.isNotBlank() }?.let { put("instructions", it.take(2000)) }
        put("category", category.trim().ifBlank { "General" }.take(50))
        if (tags.isNotEmpty()) put("tags", tags.take(10))
        put("priority", priority)
        put("manualPriority", TaskPriority.fromRaw(manualPriority ?: priority).name)
        put("status", TaskStatus.ASSIGNED.name)
        put("assigneeUids", assigneeUids.take(10))
        put("assigneeNames", assigneeNames.take(10))
        put("createdByUid", createdByUid)
        put("createdByName", createdByName.take(80))
        put("startDate", startDate.take(20))
        startTime?.trim()?.takeIf { it.isNotBlank() }?.let { put("startTime", it.take(12)) }
        put("dueDate", dueDate.take(20))
        put("dueTime", dueTime.take(12))
        put("estimatedHours", estimatedHours.coerceIn(0.0, 500.0))
        put("loggedHours", 0.0)
        put("progressPercent", 0L)
        if (assignedAtMillis > 0L) put("assignedAtMillis", assignedAtMillis)
        if (deadlineAtMillis > 0L) put("deadlineAtMillis", deadlineAtMillis)
        put("accessWindowExpiresAtMillis", accessWindowExpiresAtMillis.coerceAtLeast(0L))
        if (maxPoints >= 0.0) put("maxPoints", maxPoints.coerceIn(0.0, 10000.0))
        put("archived", false)
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class TaskSubmission(
    @DocumentId val id: String = "",
    val teamId: String = "",
    val taskId: String = "",
    val adminUid: String = "",
    val memberUid: String = "",
    val memberName: String = "",
    val assigneeUids: List<String> = emptyList(),
    val revisionNumber: Long = 1L,
    val workCompleted: String = "",
    val progressPercent: Long = 100L,
    val explanation: String? = null,
    val challenges: String? = null,
    val blockers: String? = null,
    val nextAction: String? = null,
    val hoursSpent: Double = 0.0,
    val submittedAtMillis: Long = 0L,
    val autoCalculatedPoints: Double = 0.0,
    val obtainedMarks: Double? = null,
    val reviewStatus: String = SubmissionReviewStatus.PENDING.name,
    val reviewFeedback: String? = null,
    val reviewedByUid: String? = null,
    val reviewedByName: String? = null,
    val reviewedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedReviewStatus: SubmissionReviewStatus
        get() = SubmissionReviewStatus.fromRaw(reviewStatus)

    fun toCreateMap(): Map<String, Any> = buildMap {
        put("teamId", teamId)
        put("taskId", taskId)
        put("adminUid", adminUid)
        put("memberUid", memberUid)
        put("memberName", memberName.take(80))
        put("assigneeUids", assigneeUids.take(10))
        put("revisionNumber", revisionNumber.coerceIn(1L, 1000L))
        put("workCompleted", workCompleted.trim().take(2000))
        put("progressPercent", progressPercent.coerceIn(0L, 100L))
        explanation?.takeIf { it.isNotBlank() }?.let { put("explanation", it.take(2000)) }
        challenges?.takeIf { it.isNotBlank() }?.let { put("challenges", it.take(1000)) }
        blockers?.takeIf { it.isNotBlank() }?.let { put("blockers", it.take(1000)) }
        nextAction?.takeIf { it.isNotBlank() }?.let { put("nextAction", it.take(1000)) }
        put("hoursSpent", hoursSpent.coerceIn(0.0, 500.0))
        if (submittedAtMillis > 0L) put("submittedAtMillis", submittedAtMillis)
        if (autoCalculatedPoints >= 0.0) put("autoCalculatedPoints", autoCalculatedPoints.coerceIn(0.0, 10000.0))
        put("reviewStatus", SubmissionReviewStatus.PENDING.name)
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class TaskComment(
    @DocumentId val id: String = "",
    val teamId: String = "",
    val taskId: String = "",
    val adminUid: String = "",
    val assigneeUids: List<String> = emptyList(),
    val authorUid: String = "",
    val authorName: String = "",
    val authorRole: String = MemberRole.MEMBER.name,
    val body: String = "",
    val attachmentName: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = buildMap {
        put("teamId", teamId)
        put("taskId", taskId)
        put("adminUid", adminUid)
        put("assigneeUids", assigneeUids.take(10))
        put("authorUid", authorUid)
        put("authorName", authorName.take(80))
        put("authorRole", authorRole)
        put("body", body.trim().take(1500))
        attachmentName?.takeIf { it.isNotBlank() }?.let { put("attachmentName", it.take(200)) }
        put("createdAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class TaskAttachment(
    @DocumentId val id: String = "",
    val teamId: String = "",
    val taskId: String = "",
    val adminUid: String = "",
    val assigneeUids: List<String> = emptyList(),
    val uploaderUid: String = "",
    val uploaderName: String = "",
    val fileName: String = "",
    val mimeType: String = "application/octet-stream",
    val sizeBytes: Long = 0L,
    val previewBase64: String? = null,
    val storagePath: String? = null,
    val downloadUrl: String? = null,
    @get:PropertyName("isReferenceDoc")
    @PropertyName("isReferenceDoc")
    val isReferenceDoc: Boolean = false,
    val submissionId: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = buildMap {
        put("teamId", teamId)
        put("taskId", taskId)
        put("adminUid", adminUid)
        put("assigneeUids", assigneeUids.take(100))
        put("uploaderUid", uploaderUid)
        put("uploaderName", uploaderName.take(80))
        put("fileName", fileName.take(200))
        put("mimeType", mimeType.take(120))
        put("sizeBytes", sizeBytes.coerceIn(0L, 10_485_760L))
        previewBase64?.takeIf { it.isNotBlank() }?.let { put("previewBase64", it.take(450_000)) }
        storagePath?.takeIf { it.isNotBlank() }?.let { put("storagePath", it.take(500)) }
        downloadUrl?.takeIf { it.isNotBlank() }?.let { put("downloadUrl", it.take(1200)) }
        put("isReferenceDoc", isReferenceDoc)
        submissionId?.takeIf { it.isNotBlank() }?.let { put("submissionId", it.take(128)) }
        put("createdAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class WorkspaceSharedFile(
    @DocumentId val id: String = "",
    val teamId: String = "",
    val adminUid: String = "",
    val uploaderUid: String = "",
    val uploaderName: String = "",
    val fileName: String = "",
    val mimeType: String = "application/octet-stream",
    val sizeBytes: Long = 0L,
    val storagePath: String = "",
    val downloadUrl: String = "",
    val description: String? = null,
    val workspaceType: String = WorkspaceType.CLASS.name,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    val parsedWorkspaceType: WorkspaceType
        get() = WorkspaceType.fromRaw(workspaceType)

    fun toCreateMap(): Map<String, Any> = buildMap {
        put("teamId", teamId)
        put("adminUid", adminUid)
        put("uploaderUid", uploaderUid)
        put("uploaderName", uploaderName.take(80))
        put("fileName", fileName.take(200))
        put("mimeType", mimeType.take(120))
        put("sizeBytes", sizeBytes.coerceIn(1L, 10_485_760L))
        put("storagePath", storagePath.take(500))
        put("downloadUrl", downloadUrl.take(1200))
        description?.trim()?.takeIf { it.isNotBlank() }?.let { put("description", it.take(500)) }
        put("workspaceType", parsedWorkspaceType.name)
        put("createdAt", FieldValue.serverTimestamp())
    }
}

data class WorkPreviewItem(
    val id: String,
    val teamId: String,
    val teamName: String,
    val workspaceType: WorkspaceType,
    val taskId: String,
    val taskTitle: String,
    val submissionId: String,
    val memberUid: String,
    val memberName: String,
    val memberPhotoUrl: String? = null,
    val submittedAtMillis: Long,
    val reviewStatus: SubmissionReviewStatus,
    val workCompleted: String,
    val explanation: String? = null,
    val challenges: String? = null,
    val blockers: String? = null,
    val nextAction: String? = null,
    val progressPercent: Long = 100L,
    val hoursSpent: Double = 0.0,
    val revisionNumber: Long = 1L,
    val reviewFeedback: String? = null,
    val attachments: List<TaskAttachment> = emptyList(),
    val finalPoints: Double = 0.0
)

enum class DailyUpdateApprovalStatus(val label: String) {
    PENDING("Pending Review"),
    APPROVED("Approved"),
    REJECTED("Rejected");

    companion object {
        fun fromRaw(raw: String?): DailyUpdateApprovalStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: PENDING
    }
}

@Keep
@IgnoreExtraProperties
data class DailyUpdate(
    @DocumentId val id: String = "",
    val teamId: String = "",
    val adminUid: String = "",
    val memberUid: String = "",
    val memberName: String = "",
    val date: String = "",
    val completedToday: String = "",
    val workInProgress: String? = null,
    val pendingTasks: String? = null,
    val challenges: String? = null,
    val blockers: String? = null,
    val tomorrowPlan: String? = null,
    val hoursWorked: Double = 0.0,
    val revisionCount: Long = 1L,
    val submittedAtMillis: Long = 0L,
    val approvalStatus: String = DailyUpdateApprovalStatus.PENDING.name,
    val reviewFeedback: String? = null,
    val reviewedByUid: String? = null,
    val reviewedByName: String? = null,
    val reviewedAtMillis: Long = 0L,
    val attachmentName: String? = null,
    val attachmentUrl: String? = null,
    val attachmentStoragePath: String? = null,
    val attachmentMimeType: String? = null,
    val attachmentSizeBytes: Long? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedApprovalStatus: DailyUpdateApprovalStatus
        get() = DailyUpdateApprovalStatus.fromRaw(approvalStatus)

    fun toCreateMap(): Map<String, Any> = buildMap {
        put("teamId", teamId)
        put("adminUid", adminUid)
        put("memberUid", memberUid)
        put("memberName", memberName.take(80))
        put("date", date.take(20))
        put("completedToday", completedToday.trim().take(2000))
        workInProgress?.takeIf { it.isNotBlank() }?.let { put("workInProgress", it.take(2000)) }
        pendingTasks?.takeIf { it.isNotBlank() }?.let { put("pendingTasks", it.take(2000)) }
        challenges?.takeIf { it.isNotBlank() }?.let { put("challenges", it.take(1000)) }
        blockers?.takeIf { it.isNotBlank() }?.let { put("blockers", it.take(1000)) }
        tomorrowPlan?.takeIf { it.isNotBlank() }?.let { put("tomorrowPlan", it.take(1500)) }
        put("hoursWorked", hoursWorked.coerceIn(0.0, 24.0))
        put("revisionCount", revisionCount.coerceIn(1L, 100L))
        put("submittedAtMillis", if (submittedAtMillis > 0L) submittedAtMillis else System.currentTimeMillis())
        put("approvalStatus", DailyUpdateApprovalStatus.PENDING.name)
        attachmentName?.takeIf { it.isNotBlank() }?.let { put("attachmentName", it.take(200)) }
        attachmentUrl?.takeIf { it.isNotBlank() }?.let { put("attachmentUrl", it.take(1200)) }
        attachmentStoragePath?.takeIf { it.isNotBlank() }?.let { put("attachmentStoragePath", it.take(500)) }
        attachmentMimeType?.takeIf { it.isNotBlank() }?.let { put("attachmentMimeType", it.take(120)) }
        attachmentSizeBytes?.let { put("attachmentSizeBytes", it.coerceIn(0L, 10_485_760L)) }
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class DailyUpdateRevision(
    @DocumentId val id: String = "",
    val teamId: String = "",
    val updateId: String = "",
    val adminUid: String = "",
    val memberUid: String = "",
    val revisionNumber: Long = 1L,
    val completedToday: String = "",
    val workInProgress: String? = null,
    val pendingTasks: String? = null,
    val challenges: String? = null,
    val blockers: String? = null,
    val tomorrowPlan: String? = null,
    val hoursWorked: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Announcement(
    @DocumentId val id: String = "",
    val teamId: String = "",
    val adminUid: String = "",
    val title: String = "",
    val content: String = "",
    val authorUid: String = "",
    val authorName: String = "",
    val priority: String = AnnouncementPriority.NORMAL.name,
    val pinned: Boolean = false,
    val expiresAtDate: String? = null,
    val attachmentName: String? = null,
    val readByUids: List<String> = emptyList(),
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedPriority: AnnouncementPriority get() = AnnouncementPriority.fromRaw(priority)

    fun toCreateMap(): Map<String, Any> = buildMap {
        put("teamId", teamId)
        put("adminUid", adminUid)
        put("title", title.trim().take(120))
        put("content", content.trim().take(3000))
        put("authorUid", authorUid)
        put("authorName", authorName.take(80))
        put("priority", priority)
        put("pinned", pinned)
        expiresAtDate?.takeIf { it.isNotBlank() }?.let { put("expiresAtDate", it.take(20)) }
        attachmentName?.takeIf { it.isNotBlank() }?.let { put("attachmentName", it.take(200)) }
        put("readByUids", readByUids.take(250))
        put("memberUids", memberUids.take(250))
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class TeamNotification(
    @DocumentId val id: String = "",
    val teamId: String = "",
    val recipientUid: String = "",
    val adminUid: String = "",
    val type: String = "TASK_ASSIGNED",
    val title: String = "",
    val message: String = "",
    val targetType: String = "TASK",
    val targetId: String = "",
    val read: Boolean = false,
    val actorName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ActivityLog(
    @DocumentId val id: String = "",
    val teamId: String = "",
    val adminUid: String = "",
    val actorUid: String = "",
    val actorName: String = "",
    val actorRole: String = MemberRole.MEMBER.name,
    val action: String = "",
    val targetType: String = "",
    val targetId: String = "",
    val targetTitle: String = "",
    val details: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ApprovalHistory(
    @DocumentId val id: String = "",
    val teamId: String = "",
    val taskId: String = "",
    val taskTitle: String = "",
    val submissionId: String = "",
    val memberUid: String = "",
    val memberName: String = "",
    val adminUid: String = "",
    val reviewerUid: String = "",
    val reviewerName: String = "",
    val decision: String = SubmissionReviewStatus.APPROVED.name,
    val feedback: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
enum class TaskSeenStatus(val label: String) {
    NOT_SEEN("Not Seen"),
    SEEN("Seen"),
    SUBMITTED("Submitted");
}

@Keep
@IgnoreExtraProperties
data class TaskAssignment(
    @DocumentId val id: String = "",
    val teamId: String = "",
    val taskId: String = "",
    val taskTitle: String = "",
    val adminUid: String = "",
    val memberUid: String = "",
    val memberName: String = "",
    val memberEmail: String? = null,
    val assignmentStatus: String = AssignmentStatus.ASSIGNED.name,
    val workStatus: String = AssignmentWorkStatus.NOT_STARTED.name,
    val progressPercent: Long = 0L,
    val loggedHours: Double = 0.0,
    val submissionStatus: String = AssignmentSubmissionStatus.NOT_SUBMITTED.name,
    val submissionCount: Long = 0L,
    val latestSubmissionId: String? = null,
    val latestSubmissionSummary: String? = null,
    val blockerReason: String? = null,
    val assignedAtMillis: Long = 0L,
    val deadlineAtMillis: Long = 0L,
    val firstSubmittedAt: Timestamp? = null,
    val firstSubmittedAtMillis: Long = 0L,
    val lastSubmittedAt: Timestamp? = null,
    val lastSubmittedAtMillis: Long = 0L,
    val timeTakenMillis: Long = 0L,
    val maxPoints: Double = 0.0,
    val autoPoints: Double = 0.0,
    val obtainedMarks: Double? = null,
    val manualAdjustedPoints: Double? = null,
    val finalPoints: Double = 0.0,
    val adjustmentReason: String? = null,
    val adjustedByUid: String? = null,
    val adjustedByName: String? = null,
    val adjustedAtMillis: Long = 0L,
    val approvalStatus: String = "NOT_SUBMITTED",
    val latestFeedback: String? = null,
    val reviewedByUid: String? = null,
    val reviewedByName: String? = null,
    val reviewedAtMillis: Long = 0L,
    val proofStatus: String = ProofStatus.NONE.name,
    val proofCount: Long = 0L,
    val seen: Boolean = false,
    val seenAt: Timestamp? = null,
    val seenAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedAssignmentStatus: AssignmentStatus get() = AssignmentStatus.fromRaw(assignmentStatus)
    val parsedWorkStatus: AssignmentWorkStatus get() = AssignmentWorkStatus.fromRaw(workStatus)
    val parsedSubmissionStatus: AssignmentSubmissionStatus get() = AssignmentSubmissionStatus.fromRaw(submissionStatus)
    val parsedProofStatus: ProofStatus get() = ProofStatus.fromRaw(proofStatus)

    val effectiveSeenAtMillis: Long
        get() = if (seenAtMillis > 0L) seenAtMillis else (seenAt?.toDate()?.time ?: 0L)

    val hasSubmittedWork: Boolean
        get() = submissionCount > 0L ||
            parsedSubmissionStatus != AssignmentSubmissionStatus.NOT_SUBMITTED ||
            parsedWorkStatus == AssignmentWorkStatus.SUBMITTED ||
            parsedWorkStatus == AssignmentWorkStatus.APPROVED ||
            approvalStatus.equals("PENDING", ignoreCase = true) ||
            approvalStatus.equals("APPROVED", ignoreCase = true) ||
            approvalStatus.equals("REJECTED", ignoreCase = true) ||
            approvalStatus.equals("CHANGES_REQUESTED", ignoreCase = true)

    val effectiveSeenStatus: TaskSeenStatus
        get() = when {
            hasSubmittedWork -> TaskSeenStatus.SUBMITTED
            seen || effectiveSeenAtMillis > 0L -> TaskSeenStatus.SEEN
            else -> TaskSeenStatus.NOT_SEEN
        }

    fun toCreateMap(): Map<String, Any> = buildMap {
        put("teamId", teamId)
        put("taskId", taskId)
        put("taskTitle", taskTitle.trim().take(140))
        put("adminUid", adminUid)
        put("memberUid", memberUid)
        put("memberName", memberName.trim().take(80))
        memberEmail?.takeIf { it.isNotBlank() }?.let { put("memberEmail", it.take(160)) }
        put("assignmentStatus", assignmentStatus)
        put("workStatus", workStatus)
        put("progressPercent", progressPercent.coerceIn(0L, 100L))
        put("loggedHours", loggedHours.coerceIn(0.0, 1000.0))
        put("submissionStatus", submissionStatus)
        put("submissionCount", submissionCount.coerceIn(0L, 1000L))
        latestSubmissionId?.takeIf { it.isNotBlank() }?.let { put("latestSubmissionId", it.take(128)) }
        latestSubmissionSummary?.takeIf { it.isNotBlank() }?.let { put("latestSubmissionSummary", it.take(1000)) }
        blockerReason?.takeIf { it.isNotBlank() }?.let { put("blockerReason", it.take(500)) }
        put("assignedAtMillis", assignedAtMillis.coerceAtLeast(0L))
        put("deadlineAtMillis", deadlineAtMillis.coerceAtLeast(0L))
        if (firstSubmittedAtMillis > 0L) put("firstSubmittedAtMillis", firstSubmittedAtMillis)
        if (lastSubmittedAtMillis > 0L) put("lastSubmittedAtMillis", lastSubmittedAtMillis)
        if (timeTakenMillis > 0L) put("timeTakenMillis", timeTakenMillis)
        put("maxPoints", maxPoints.coerceIn(0.0, 10000.0))
        put("autoPoints", autoPoints.coerceIn(0.0, 10000.0))
        obtainedMarks?.let { put("obtainedMarks", it.coerceIn(0.0, 10000.0)) }
        manualAdjustedPoints?.let { put("manualAdjustedPoints", it.coerceIn(0.0, 10000.0)) }
        put("finalPoints", finalPoints.coerceIn(0.0, 10000.0))
        put("approvalStatus", approvalStatus)
        put("proofStatus", proofStatus)
        put("proofCount", proofCount.coerceIn(0L, 500L))
        put("seen", seen)
        put("seenAtMillis", seenAtMillis.coerceAtLeast(0L))
        if (seenAtMillis > 0L) put("seenAt", FieldValue.serverTimestamp())
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class TeamReport(
    @DocumentId val id: String = "",
    val teamId: String = "",
    val adminUid: String = "",
    val title: String = "",
    val reportType: String = ReportType.TASK_SUMMARY.name,
    val dateRangeLabel: String = "",
    val targetMemberUid: String? = null,
    val targetMemberName: String? = null,
    val targetTaskId: String? = null,
    val taskCount: Long = 0L,
    val approvedCount: Long = 0L,
    val dailyUpdatesCount: Long = 0L,
    val totalHours: Double = 0.0,
    val fileName: String = "",
    val generatedByUid: String = "",
    val generatedByName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    val parsedReportType: ReportType get() = ReportType.fromRaw(reportType)

    fun toCreateMap(): Map<String, Any> = buildMap {
        put("teamId", teamId)
        put("adminUid", adminUid)
        put("title", title.trim().take(160))
        put("reportType", reportType)
        put("dateRangeLabel", dateRangeLabel.trim().take(100))
        targetMemberUid?.takeIf { it.isNotBlank() }?.let { put("targetMemberUid", it.take(128)) }
        targetMemberName?.takeIf { it.isNotBlank() }?.let { put("targetMemberName", it.take(80)) }
        targetTaskId?.takeIf { it.isNotBlank() }?.let { put("targetTaskId", it.take(128)) }
        put("taskCount", taskCount.coerceIn(0L, 10000L))
        put("approvedCount", approvedCount.coerceIn(0L, 10000L))
        put("dailyUpdatesCount", dailyUpdatesCount.coerceIn(0L, 10000L))
        put("totalHours", totalHours.coerceIn(0.0, 100000.0))
        put("fileName", fileName.trim().take(200))
        put("generatedByUid", generatedByUid)
        put("generatedByName", generatedByName.trim().take(80))
        put("createdAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class PointTransaction(
    @DocumentId val id: String = "",
    val teamId: String = "",
    val taskId: String = "",
    val taskTitle: String = "",
    val adminUid: String = "",
    val memberUid: String = "",
    val memberName: String = "",
    val memberUids: List<String> = emptyList(),
    val autoPoints: Double = 0.0,
    val manualAdjustedPoints: Double? = null,
    val finalPoints: Double = 0.0,
    val adjustmentReason: String? = null,
    val adjustedByUid: String? = null,
    val adjustedByName: String? = null,
    val assignedAtMillis: Long = 0L,
    val deadlineAtMillis: Long = 0L,
    val firstSubmittedAtMillis: Long = 0L,
    val awardedAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = buildMap {
        put("teamId", teamId)
        put("taskId", taskId)
        put("taskTitle", taskTitle.trim().take(140))
        put("adminUid", adminUid)
        put("memberUid", memberUid)
        put("memberName", memberName.trim().take(80))
        put("memberUids", memberUids.distinct().take(250))
        put("autoPoints", autoPoints.coerceIn(0.0, 10000.0))
        manualAdjustedPoints?.let { put("manualAdjustedPoints", it.coerceIn(0.0, 10000.0)) }
        put("finalPoints", finalPoints.coerceIn(0.0, 10000.0))
        adjustmentReason?.takeIf { it.isNotBlank() }?.let { put("adjustmentReason", it.take(500)) }
        adjustedByUid?.takeIf { it.isNotBlank() }?.let { put("adjustedByUid", it.take(128)) }
        adjustedByName?.takeIf { it.isNotBlank() }?.let { put("adjustedByName", it.take(80)) }
        put("assignedAtMillis", assignedAtMillis.coerceAtLeast(0L))
        put("deadlineAtMillis", deadlineAtMillis.coerceAtLeast(0L))
        put("firstSubmittedAtMillis", firstSubmittedAtMillis.coerceAtLeast(0L))
        put("awardedAtMillis", awardedAtMillis.coerceAtLeast(0L))
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class PointAdjustment(
    @DocumentId val id: String = "",
    val teamId: String = "",
    val taskId: String = "",
    val taskTitle: String = "",
    val adjustmentType: String? = null,
    val deltaPoints: Double? = null,
    val memberUid: String = "",
    val memberName: String = "",
    val adminUid: String = "",
    val previousPoints: Double = 0.0,
    val originalAutoPoints: Double = 0.0,
    val adjustedPoints: Double = 0.0,
    val finalPoints: Double = 0.0,
    val reason: String = "",
    val adjustedByUid: String = "",
    val adjustedByName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = buildMap {
        put("teamId", teamId)
        put("taskId", taskId)
        put("taskTitle", taskTitle.trim().take(140))
        adjustmentType?.takeIf { it.isNotBlank() }?.let { put("adjustmentType", it.take(40)) }
        deltaPoints?.let { put("deltaPoints", it.coerceIn(-10_000.0, 10_000.0)) }
        put("memberUid", memberUid)
        put("memberName", memberName.trim().take(80))
        put("adminUid", adminUid)
        put("previousPoints", previousPoints.coerceIn(0.0, 1_000_000.0))
        put("originalAutoPoints", originalAutoPoints.coerceIn(0.0, 1_000_000.0))
        put("adjustedPoints", adjustedPoints.coerceIn(0.0, 1_000_000.0))
        put("finalPoints", finalPoints.coerceIn(0.0, 1_000_000.0))
        put("reason", reason.trim().take(500))
        put("adjustedByUid", adjustedByUid)
        put("adjustedByName", adjustedByName.trim().take(80))
        put("createdAt", FieldValue.serverTimestamp())
    }
}

enum class ScheduleStatus(val label: String) {
    PENDING("Scheduled"),
    PUBLISHING("Publishing..."),
    PUBLISHED("Published"),
    CANCELLED("Cancelled"),
    FAILED("Failed");

    companion object {
        fun fromRaw(raw: String?): ScheduleStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: PENDING
    }
}

enum class ScheduleTargetMode(val label: String) {
    ALL("Entire Workspace"),
    DEPARTMENT("By Department"),
    ACADEMIC_YEAR("By Academic Year"),
    SECTION("By Section"),
    INDIVIDUAL("Individual Students");

    companion object {
        fun fromRaw(raw: String?): ScheduleTargetMode =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: ALL
    }
}

@Keep
@IgnoreExtraProperties
data class ScheduledTaskItem(
    @DocumentId val id: String = "",
    val teamId: String = "",
    val adminUid: String = "",
    val title: String = "",
    val description: String = "",
    val instructions: String = "",
    val category: String = "General",
    val tags: List<String> = emptyList(),
    val priority: TaskPriority = TaskPriority.MEDIUM,
    val status: ScheduleStatus = ScheduleStatus.PENDING,
    val createdByUid: String = "",
    val createdByName: String = "",
    val targetMode: ScheduleTargetMode = ScheduleTargetMode.ALL,
    val targetDepartments: List<String> = emptyList(),
    val targetAcademicYears: List<String> = emptyList(),
    val targetSections: List<String> = emptyList(),
    val targetMemberUids: List<String> = emptyList(),
    val targetMemberNames: List<String> = emptyList(),
    val scheduledPublishAtMillis: Long = 0L,
    val scheduledPublishDate: String = "",
    val scheduledPublishTime: String = "",
    val timezone: String = "Asia/Kolkata",
    val estimatedHours: Double = 1.0,
    val maxPoints: Double = 100.0,
    val dueDurationHours: Double? = null,
    val dueDate: String = "",
    val dueTime: String = "",
    val publishedTaskId: String = "",
    val publishedAtMillis: Long = 0L,
    val failureReason: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = buildMap {
        put("teamId", teamId)
        put("adminUid", adminUid)
        put("title", title.trim().take(120))
        put("description", description.trim().take(2000))
        put("instructions", instructions.trim().take(2000))
        put("category", category.trim().take(50).ifBlank { "General" })
        put("tags", tags.take(10))
        put("priority", priority.name)
        put("status", ScheduleStatus.PENDING.name)
        put("createdByUid", createdByUid)
        put("createdByName", createdByName.trim().take(80))
        put("targetMode", targetMode.name)
        put("targetDepartments", targetDepartments.take(20))
        put("targetAcademicYears", targetAcademicYears.take(10))
        put("targetSections", targetSections.take(20))
        put("targetMemberUids", targetMemberUids.take(100))
        put("targetMemberNames", targetMemberNames.take(100))
        put("scheduledPublishAtMillis", scheduledPublishAtMillis)
        put("scheduledPublishDate", scheduledPublishDate)
        put("scheduledPublishTime", scheduledPublishTime)
        put("timezone", timezone.ifBlank { "Asia/Kolkata" })
        put("estimatedHours", estimatedHours.coerceIn(0.0, 500.0))
        put("maxPoints", maxPoints.coerceIn(0.0, 10000.0))
        if (dueDurationHours != null && dueDurationHours > 0.0) {
            put("dueDurationHours", dueDurationHours.coerceIn(1.0, 8760.0))
        }
        if (dueDate.isNotBlank()) put("dueDate", dueDate)
        if (dueTime.isNotBlank()) put("dueTime", dueTime)
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }
}


