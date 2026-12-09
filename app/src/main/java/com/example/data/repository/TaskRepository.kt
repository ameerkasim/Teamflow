package com.example.data.repository

import android.content.Context
import android.net.Uri
import com.example.R
import com.example.data.firebase.FirebaseStorageHelper
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.firebase.unwrapFirestoreError
import com.example.data.local.CachedTaskEntity
import com.example.data.local.TeamFlowLocalDatabase
import com.example.data.model.AccountStatus
import com.example.data.model.ApprovalHistory
import com.example.data.model.AssignmentStatus
import com.example.data.model.AssignmentSubmissionStatus
import com.example.data.model.AssignmentWorkStatus
import com.example.data.model.DailyUpdate
import com.example.data.model.DailyUpdateApprovalStatus
import com.example.data.model.DailyUpdateRevision
import kotlin.math.max
import kotlin.math.roundToLong
import com.example.data.model.MemberRole
import com.example.data.model.PointAdjustment
import com.example.data.model.PointTransaction
import com.example.data.model.ProofStatus
import com.example.data.model.ScheduleStatus
import com.example.data.model.ScheduleTargetMode
import com.example.data.model.ScheduledTaskItem
import com.example.data.model.SubmissionReviewStatus
import com.example.data.model.TaskAssignment
import com.example.data.model.TaskAttachment
import com.example.data.model.TaskComment
import com.example.data.model.TaskItem
import com.example.data.model.TaskPriority
import com.example.data.model.TaskStatus
import com.example.data.model.TaskSubmission
import com.example.data.model.Team
import com.example.data.model.TeamMember
import com.example.data.model.WorkPreviewItem
import com.example.util.IstTime
import com.example.util.PointsCalculator
import com.example.util.PreparedAttachment
import java.io.File
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class TaskRepository(
    private val db: FirebaseFirestore,
    private val teamRepository: TeamRepository,
    private val auth: FirebaseAuth = Firebase.auth,
    private val appContext: Context? = null
) {
    private val localDb by lazy { appContext?.let { TeamFlowLocalDatabase.getInstance(it) } }
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        teamRepository = TeamRepository(context.applicationContext),
        appContext = context.applicationContext
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    private suspend fun resolveTeam(teamId: String, providedTeam: Team?): Team {
        if (providedTeam != null && providedTeam.id == teamId) return providedTeam
        val snap = db.collection("teams").document(teamId).get().await()
        return snap.toObject(Team::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            ?: error("Workspace not found.")
    }

    private suspend fun resolveAdminRecipientUids(task: TaskItem, actorUid: String): List<String> {
        val adminUids = runCatching { resolveTeam(task.teamId, null).effectiveAdminUids() }
            .getOrElse { listOf(task.adminUid) }
        return adminUids
            .filter { it.isNotBlank() && it != actorUid }
            .distinct()
            .ifEmpty { listOf(task.adminUid).filter { it.isNotBlank() && it != actorUid } }
    }

    private suspend fun createNotificationWithFallback(
        teamId: String,
        recipientUid: String,
        adminUid: String,
        type: String,
        title: String,
        message: String,
        targetType: String,
        targetId: String,
        actorName: String,
        fallbackType: String? = "FEEDBACK_ADDED"
    ) {
        try {
            teamRepository.createNotificationInternal(
                teamId = teamId,
                recipientUid = recipientUid,
                adminUid = adminUid,
                type = type,
                title = title,
                message = message,
                targetType = targetType,
                targetId = targetId,
                actorName = actorName
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val unwrapped = unwrapFirestoreError(e) as? FirebaseFirestoreException
            if (fallbackType != null &&
                fallbackType != type &&
                unwrapped?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
            ) {
                runCatching {
                    teamRepository.createNotificationInternal(
                        teamId = teamId,
                        recipientUid = recipientUid,
                        adminUid = adminUid,
                        type = fallbackType,
                        title = title,
                        message = message,
                        targetType = targetType,
                        targetId = targetId,
                        actorName = actorName
                    )
                }.onFailure { err ->
                    android.util.Log.w("TaskRepository", "Notification fallback ($fallbackType) skipped for $recipientUid: ${err.message}")
                }
            } else {
                android.util.Log.w("TaskRepository", "Secondary notification ($type) skipped for $recipientUid: ${e.message}")
            }
        }
    }

    suspend fun clearCachedTasksForTeam(teamId: String) {
        if (teamId.isBlank()) return
        try {
            localDb?.cachedTaskDao()?.clearTasksForTeam(teamId)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Best-effort local cache cleanup
        }
    }

    fun observeTasks(
        teamId: String,
        workspaceAdminUid: String,
        isPrivileged: Boolean,
        currentUid: String
    ): Flow<List<TaskItem>> = flow {
        if (teamId.isBlank() || currentUid.isBlank() || workspaceAdminUid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val taskDao = localDb?.cachedTaskDao()
        val cached = runCatching {
            taskDao?.observeTasksForTeamAndUser(teamId, currentUid)?.firstOrNull()?.map { it.toTaskItem() }
        }.getOrNull()
        if (!cached.isNullOrEmpty()) {
            emit(cached)
        }

        val path = "teams/$teamId/tasks"
        val query = if (isPrivileged) {
            db.collection(path).whereEqualTo("adminUid", workspaceAdminUid)
        } else {
            db.collection(path).whereArrayContains("assigneeUids", currentUid)
        }
        try {
            query.snapshots()
                .map { snapshot ->
                    val tasks = snapshot.toObjects(TaskItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L }
                    try {
                        taskDao?.replaceTasksForTeamAndUser(
                            teamId = teamId,
                            cachedForUid = currentUid,
                            tasks = tasks.map { CachedTaskEntity.fromTaskItem(it, cachedForUid = currentUid) }
                        )
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (_: Exception) {
                    }
                    tasks
                }
                .catch { error ->
                    val unwrapped = unwrapFirestoreError(error)
                    val fallback = runCatching {
                        taskDao?.observeTasksForTeamAndUser(teamId, currentUid)?.firstOrNull()?.map { it.toTaskItem() }
                    }.getOrNull()
                    if (!fallback.isNullOrEmpty()) {
                        emit(fallback)
                    } else {
                        if (auth.currentUser?.uid == currentUid) {
                            handleFirestoreError(unwrapped, OperationType.LIST, path)
                        }
                        throw unwrapped
                    }
                }
                .collect { emit(it) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val fallback = runCatching {
                taskDao?.observeTasksForTeamAndUser(teamId, currentUid)?.firstOrNull()?.map { it.toTaskItem() }
            }.getOrNull()
            if (!fallback.isNullOrEmpty()) {
                emit(fallback)
            } else {
                throw e
            }
        }
    }

    fun observeTask(teamId: String, taskId: String, currentUid: String): Flow<TaskItem?> = flow {
        if (teamId.isBlank() || taskId.isBlank() || currentUid.isBlank()) {
            emit(null)
            return@flow
        }
        val path = "teams/$teamId/tasks/$taskId"
        db.document(path)
            .snapshots()
            .map { snapshot ->
                snapshot.toObject(TaskItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                val unwrapped = unwrapFirestoreError(error)
                if (auth.currentUser?.uid == currentUid) {
                    handleFirestoreError(unwrapped, OperationType.GET, path)
                }
                throw unwrapped
            }
            .collect { emit(it) }
    }

    suspend fun createTask(
        team: Team,
        title: String,
        description: String?,
        instructions: String?,
        category: String,
        tags: List<String>,
        priority: TaskPriority,
        assignees: List<TeamMember>,
        startDate: String,
        dueDate: String,
        dueTime: String,
        estimatedHours: Double,
        createdByName: String,
        maxPointsOverride: Double? = null,
        pendingDescriptionImageUris: List<Uri> = emptyList(),
        pendingReferenceFiles: List<PreparedAttachment> = emptyList(),
        startTime: String = IstTime.nowTime()
    ): Result<String> {
        val path = "teams/${team.id}/tasks"
        return try {
            val uid = requireUserId()
            check(team.isPrivileged(uid)) { "Only workspace Owner or Admin can create tasks." }
            val cleanTitle = title.trim()
            require(cleanTitle.length in 2..120) { "Task title must be 2 to 120 characters." }
            require(assignees.isNotEmpty()) { "Select at least one team member." }

            val taskRef = db.collection(path).document()
            val selectedAssignees = assignees
                .distinctBy { it.uid }
                .filter { it.parsedRole == MemberRole.MEMBER && it.parsedStatus == AccountStatus.ACTIVE }
                .take(10)
            require(selectedAssignees.isNotEmpty()) {
                "Select at least one active team member (Owner/Admins cannot be assigned)."
            }

            val uploadedImageUrls = if (pendingDescriptionImageUris.isNotEmpty()) {
                val ctx = appContext ?: error("Application context required for image upload.")
                pendingDescriptionImageUris
                    .take(FirebaseStorageHelper.MAX_DESCRIPTION_IMAGES)
                    .map { uri ->
                        FirebaseStorageHelper.uploadTaskDescriptionImage(
                            context = ctx,
                            teamId = team.id,
                            taskId = taskRef.id,
                            localUri = uri
                        ).getOrThrow()
                    }
            } else {
                emptyList()
            }

            val cleanTags = tags.map { it.trim() }.filter { it.isNotBlank() }.distinct().take(10)
            val manualMaxPoints = maxPointsOverride
                ?.takeIf { it > 0.0 }
                ?.let { PointsCalculator.round2(it.coerceIn(1.0, 10000.0)) }

            val initialAssignedAt = System.currentTimeMillis()
            val cleanStartTime = startTime.trim().ifBlank { IstTime.nowTime() }.take(12)
            val cleanEstHours = estimatedHours.coerceIn(0.0, 500.0)
            val startMillisForWindow = IstTime.parseIstDateTimeOrNull(startDate, cleanStartTime) ?: initialAssignedAt
            val accessWindowExpiresAtMillis = if (cleanEstHours > 0.0) {
                startMillisForWindow + (cleanEstHours * 3_600_000.0).roundToLong()
            } else 0L
            val deadlineMillis = IstTime.parseIstDateTimeToMillis(dueDate, dueTime.ifBlank { "18:00" })
            val initialMaxPoints = manualMaxPoints
                ?: PointsCalculator.calculateMaxPoints(initialAssignedAt, deadlineMillis)

            val task = TaskItem(
                teamId = team.id,
                adminUid = team.adminUid,
                title = cleanTitle,
                description = description?.trim()?.takeIf { it.isNotBlank() },
                descriptionImageUrls = uploadedImageUrls,
                instructions = instructions?.trim()?.takeIf { it.isNotBlank() },
                category = category.trim().ifBlank { "General" }.take(50),
                tags = cleanTags,
                priority = priority.name,
                manualPriority = priority.name,
                status = TaskStatus.ASSIGNED.name,
                assigneeUids = selectedAssignees.map { it.uid },
                assigneeNames = selectedAssignees.map { it.displayName },
                createdByUid = uid,
                createdByName = createdByName.ifBlank { team.roleFor(uid).label },
                startDate = startDate,
                startTime = cleanStartTime,
                dueDate = dueDate,
                dueTime = dueTime.ifBlank { "18:00" },
                estimatedHours = cleanEstHours,
                assignedAtMillis = initialAssignedAt,
                deadlineAtMillis = deadlineMillis,
                accessWindowExpiresAtMillis = accessWindowExpiresAtMillis,
                maxPoints = initialMaxPoints
            )
            taskRef.set(task.toCreateMap()).await()

            val createdSnap = runCatching { taskRef.get().await() }.getOrNull()
            val serverAssignedAt = createdSnap?.getTimestamp("createdAt")?.toDate()?.time ?: initialAssignedAt
            val authoritativeMaxPoints = manualMaxPoints
                ?: PointsCalculator.calculateMaxPoints(serverAssignedAt, deadlineMillis)
            if (serverAssignedAt != initialAssignedAt || authoritativeMaxPoints != initialMaxPoints) {
                runCatching {
                    taskRef.update(
                        mapOf(
                            "assignedAtMillis" to serverAssignedAt,
                            "maxPoints" to authoritativeMaxPoints,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }

            teamRepository.ensureMemberUidsSynced(
                teamId = team.id,
                requiredUids = selectedAssignees.map { it.uid } + uid
            )

            for (member in selectedAssignees) {
                val assignmentRef = db.collection("teams").document(team.id)
                    .collection("task_assignments").document("${taskRef.id}_${member.uid}")
                val assignment = TaskAssignment(
                    teamId = team.id,
                    taskId = taskRef.id,
                    taskTitle = cleanTitle,
                    adminUid = team.adminUid,
                    memberUid = member.uid,
                    memberName = member.displayName,
                    memberEmail = member.email,
                    assignmentStatus = AssignmentStatus.ASSIGNED.name,
                    workStatus = AssignmentWorkStatus.NOT_STARTED.name,
                    progressPercent = 0L,
                    loggedHours = 0.0,
                    submissionStatus = AssignmentSubmissionStatus.NOT_SUBMITTED.name,
                    submissionCount = 0L,
                    assignedAtMillis = serverAssignedAt,
                    deadlineAtMillis = deadlineMillis,
                    maxPoints = authoritativeMaxPoints,
                    autoPoints = 0.0,
                    finalPoints = 0.0,
                    approvalStatus = "NOT_SUBMITTED",
                    proofStatus = ProofStatus.NONE.name,
                    proofCount = 0L
                )
                assignmentRef.set(assignment.toCreateMap()).await()

                if (member.uid != uid) {
                    teamRepository.createNotificationSafely(
                        teamId = team.id,
                        recipientUid = member.uid,
                        adminUid = team.adminUid,
                        type = "TASK_ASSIGNED",
                        title = "New Task Assigned: $cleanTitle",
                        message = "Category: ${category.trim().ifBlank { "General" }} • Priority: ${priority.label} • Due $dueDate at $dueTime IST • Max ${PointsCalculator.formatPoints(authoritativeMaxPoints)}",
                        targetType = "TASK",
                        targetId = taskRef.id,
                        actorName = createdByName
                    )
                }
            }

            if (pendingReferenceFiles.isNotEmpty()) {
                val createdTaskForRef = task.copy(
                    id = taskRef.id,
                    assigneeUids = selectedAssignees.map { it.uid }
                )
                for (prep in pendingReferenceFiles) {
                    addAttachment(
                        task = createdTaskForRef,
                        uploaderName = createdByName,
                        fileName = prep.fileName,
                        mimeType = prep.mimeType,
                        sizeBytes = prep.sizeBytes,
                        previewBase64 = prep.previewBase64,
                        submissionId = null,
                        localFile = prep.localFile,
                        isReferenceDoc = true
                    ).getOrThrow()
                }
            }

            teamRepository.logActivitySafely(
                teamId = team.id,
                adminUid = team.adminUid,
                actorUid = uid,
                actorName = createdByName,
                actorRole = team.roleFor(uid).name,
                action = "TASK_CREATED",
                targetType = "TASK",
                targetId = taskRef.id,
                targetTitle = cleanTitle,
                details = "Assigned to ${selectedAssignees.joinToString { it.displayName }} (Due $dueDate)"
            )
            Result.success(taskRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateTaskByAdmin(
        task: TaskItem,
        title: String,
        description: String?,
        instructions: String?,
        category: String,
        tags: List<String>,
        priority: TaskPriority,
        assignees: List<TeamMember>,
        startDate: String,
        dueDate: String,
        dueTime: String,
        estimatedHours: Double,
        actorName: String,
        team: Team? = null,
        maxPointsOverride: Double? = null,
        existingDescriptionImageUrls: List<String> = task.descriptionImageUrls,
        pendingDescriptionImageUris: List<Uri> = emptyList(),
        pendingReferenceFiles: List<PreparedAttachment> = emptyList(),
        startTime: String = IstTime.effectiveTaskStartTime(task)
    ): Result<Unit> {
        val path = "teams/${task.teamId}/tasks/${task.id}"
        return try {
            val uid = requireUserId()
            val resolvedTeam = resolveTeam(task.teamId, team)
            check(resolvedTeam.isPrivileged(uid)) { "Only workspace Owner or Admin can edit task settings." }
            val cleanTitle = title.trim()
            require(cleanTitle.length in 2..120) { "Task title must be 2 to 120 characters." }

            val selected = assignees
                .distinctBy { it.uid }
                .filter { it.parsedRole == MemberRole.MEMBER && it.parsedStatus == AccountStatus.ACTIVE }
                .take(10)
            require(selected.isNotEmpty()) { "Select at least one active team member." }

            val cleanExistingImages = existingDescriptionImageUrls
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinct()
                .take(FirebaseStorageHelper.MAX_DESCRIPTION_IMAGES)
            val remainingSlots = (FirebaseStorageHelper.MAX_DESCRIPTION_IMAGES - cleanExistingImages.size)
                .coerceAtLeast(0)
            val newlyUploadedUrls = if (pendingDescriptionImageUris.isNotEmpty() && remainingSlots > 0) {
                val ctx = appContext ?: error("Application context required for image upload.")
                pendingDescriptionImageUris.take(remainingSlots).map { uri ->
                    FirebaseStorageHelper.uploadTaskDescriptionImage(
                        context = ctx,
                        teamId = task.teamId,
                        taskId = task.id,
                        localUri = uri
                    ).getOrThrow()
                }
            } else {
                emptyList()
            }
            val finalDescriptionImages = (cleanExistingImages + newlyUploadedUrls)
                .distinct()
                .take(FirebaseStorageHelper.MAX_DESCRIPTION_IMAGES)

            // Preserve original assignedAt timestamp when editing task
            val assignedAt = PointsCalculator.effectiveAssignedAtMillis(task)
            val cleanStartTime = startTime.trim().ifBlank { IstTime.effectiveTaskStartTime(task) }.take(12)
            val cleanEstHours = estimatedHours.coerceIn(0.0, 500.0)
            val windowStartMillis = IstTime.parseIstDateTimeOrNull(startDate, cleanStartTime) ?: assignedAt
            val accessWindowExpiresAtMillis = if (cleanEstHours > 0.0) {
                windowStartMillis + (cleanEstHours * 3_600_000.0).roundToLong()
            } else 0L
            val newDeadline = IstTime.parseIstDateTimeToMillis(dueDate, dueTime.ifBlank { "18:00" })
            val newMaxPoints = maxPointsOverride
                ?.takeIf { it > 0.0 }
                ?.let { PointsCalculator.round2(it.coerceIn(1.0, 10000.0)) }
                ?: PointsCalculator.calculateMaxPoints(assignedAt, newDeadline)
            val cleanTags = tags.map { it.trim() }.filter { it.isNotBlank() }.distinct().take(10)

            val updates = buildMap<String, Any> {
                put("title", cleanTitle)
                description?.trim()?.takeIf { it.isNotBlank() }?.let { put("description", it.take(2000)) }
                    ?: put("description", FieldValue.delete())
                put("descriptionImageUrls", finalDescriptionImages)
                instructions?.trim()?.takeIf { it.isNotBlank() }?.let { put("instructions", it.take(2000)) }
                    ?: put("instructions", FieldValue.delete())
                put("category", category.trim().ifBlank { "General" }.take(50))
                put("tags", cleanTags)
                put("priority", priority.name)
                put("manualPriority", priority.name)
                put("assigneeUids", selected.map { it.uid })
                put("assigneeNames", selected.map { it.displayName })
                put("startDate", startDate.take(20))
                put("startTime", cleanStartTime)
                put("dueDate", dueDate.take(20))
                put("dueTime", dueTime.take(12))
                put("estimatedHours", cleanEstHours)
                put("assignedAtMillis", assignedAt)
                put("deadlineAtMillis", newDeadline)
                put("accessWindowExpiresAtMillis", accessWindowExpiresAtMillis)
                put("maxPoints", newMaxPoints)
                put("updatedAt", FieldValue.serverTimestamp())
            }
            db.document(path).update(updates).await()

            teamRepository.ensureMemberUidsSynced(
                teamId = task.teamId,
                requiredUids = selected.map { it.uid } + uid
            )

            if (pendingReferenceFiles.isNotEmpty()) {
                val updatedTaskForRef = task.copy(assigneeUids = selected.map { it.uid })
                for (prep in pendingReferenceFiles) {
                    addAttachment(
                        task = updatedTaskForRef,
                        uploaderName = actorName,
                        fileName = prep.fileName,
                        mimeType = prep.mimeType,
                        sizeBytes = prep.sizeBytes,
                        previewBase64 = prep.previewBase64,
                        submissionId = null,
                        localFile = prep.localFile,
                        isReferenceDoc = true
                    ).getOrThrow()
                }
            }

            // Sync independent TaskAssignment docs without resetting submission timestamps
            val selectedUids = selected.map { it.uid }.toSet()
            val assignCol = db.collection("teams").document(task.teamId).collection("task_assignments")
            for (member in selected) {
                val aRef = assignCol.document("${task.id}_${member.uid}")
                val snap = aRef.get().await()
                if (snap.exists()) {
                    val wasRemoved = snap.getString("assignmentStatus") == AssignmentStatus.REMOVED.name
                    val firstSubMs = snap.getLong("firstSubmittedAtMillis") ?: 0L
                    val recalculatedAuto = if (firstSubMs > 0L) {
                        PointsCalculator.calculateAutoEarnedPoints(assignedAt, newDeadline, firstSubMs)
                    } else 0.0
                    val updateMap = buildMap<String, Any> {
                        put("taskTitle", cleanTitle)
                        put("memberName", member.displayName)
                        put("assignmentStatus", AssignmentStatus.ASSIGNED.name)
                        put("deadlineAtMillis", newDeadline)
                        put("maxPoints", newMaxPoints)
                        if (firstSubMs > 0L) {
                            put("autoPoints", recalculatedAuto)
                        }
                        put("updatedAt", FieldValue.serverTimestamp())
                    }
                    aRef.update(updateMap).await()
                    if (wasRemoved && member.uid != uid) {
                        teamRepository.createNotificationSafely(
                            teamId = task.teamId,
                            recipientUid = member.uid,
                            adminUid = resolvedTeam.adminUid,
                            type = "TASK_ASSIGNED",
                            title = "New Task Assigned: $cleanTitle",
                            message = "Category: ${category.trim().ifBlank { "General" }} • Due $dueDate at $dueTime IST • Max ${PointsCalculator.formatPoints(newMaxPoints)}",
                            targetType = "TASK",
                            targetId = task.id,
                            actorName = actorName
                        )
                    } else if (!wasRemoved && member.uid != uid) {
                        createNotificationWithFallback(
                            teamId = task.teamId,
                            recipientUid = member.uid,
                            adminUid = resolvedTeam.adminUid,
                            type = "TASK_UPDATED",
                            title = "Task Updated: $cleanTitle",
                            message = "Updated by $actorName • Due $dueDate at $dueTime IST • Max ${PointsCalculator.formatPoints(newMaxPoints)}",
                            targetType = "TASK",
                            targetId = task.id,
                            actorName = actorName
                        )
                    }
                } else {
                    val assignment = TaskAssignment(
                        teamId = task.teamId,
                        taskId = task.id,
                        taskTitle = cleanTitle,
                        adminUid = resolvedTeam.adminUid,
                        memberUid = member.uid,
                        memberName = member.displayName,
                        memberEmail = member.email,
                        assignmentStatus = AssignmentStatus.ASSIGNED.name,
                        workStatus = AssignmentWorkStatus.NOT_STARTED.name,
                        progressPercent = 0L,
                        loggedHours = 0.0,
                        submissionStatus = AssignmentSubmissionStatus.NOT_SUBMITTED.name,
                        submissionCount = 0L,
                        assignedAtMillis = assignedAt,
                        deadlineAtMillis = newDeadline,
                        maxPoints = newMaxPoints,
                        autoPoints = 0.0,
                        finalPoints = 0.0,
                        approvalStatus = "NOT_SUBMITTED",
                        proofStatus = ProofStatus.NONE.name,
                        proofCount = 0L
                    )
                    aRef.set(assignment.toCreateMap()).await()
                    if (member.uid != uid) {
                        teamRepository.createNotificationSafely(
                            teamId = task.teamId,
                            recipientUid = member.uid,
                            adminUid = resolvedTeam.adminUid,
                            type = "TASK_ASSIGNED",
                            title = "New Task Assigned: $cleanTitle",
                            message = "Category: ${category.trim().ifBlank { "General" }} • Due $dueDate at $dueTime IST • Max ${PointsCalculator.formatPoints(newMaxPoints)}",
                            targetType = "TASK",
                            targetId = task.id,
                            actorName = actorName
                        )
                    }
                }
            }

            // Mark unselected previous assignees as REMOVED if not yet approved
            val removedUids = task.assigneeUids.filter { it !in selectedUids }
            for (removedUid in removedUids) {
                val aRef = assignCol.document("${task.id}_$removedUid")
                val snap = aRef.get().await()
                if (snap.exists() && snap.getString("approvalStatus") != SubmissionReviewStatus.APPROVED.name) {
                    aRef.update(
                        mapOf(
                            "assignmentStatus" to AssignmentStatus.REMOVED.name,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }

            teamRepository.logActivitySafely(
                teamId = task.teamId,
                adminUid = resolvedTeam.adminUid,
                actorUid = uid,
                actorName = actorName,
                actorRole = resolvedTeam.roleFor(uid).name,
                action = "TASK_UPDATED",
                targetType = "TASK",
                targetId = task.id,
                targetTitle = cleanTitle,
                details = "Updated task details, deadline ($dueDate), or assignees"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun addDescriptionImage(
        task: TaskItem,
        imageUri: Uri,
        actorName: String,
        team: Team? = null
    ): Result<String> {
        val path = "teams/${task.teamId}/tasks/${task.id}"
        return try {
            val uid = requireUserId()
            val resolvedTeam = resolveTeam(task.teamId, team)
            val isAllowed = resolvedTeam.isPrivileged(uid) ||
                (uid in task.assigneeUids && task.parsedStatus !in setOf(TaskStatus.APPROVED, TaskStatus.CANCELLED))
            check(isAllowed) { "Only workspace admins or active assignees on open tasks can attach photos." }
            require(task.descriptionImageUrls.size < FirebaseStorageHelper.MAX_DESCRIPTION_IMAGES) {
                "Maximum ${FirebaseStorageHelper.MAX_DESCRIPTION_IMAGES} description photos allowed per task."
            }
            val ctx = appContext ?: error("Application context required for image upload.")
            val downloadUrl = FirebaseStorageHelper.uploadTaskDescriptionImage(
                context = ctx,
                teamId = task.teamId,
                taskId = task.id,
                localUri = imageUri
            ).getOrThrow()

            val updatedUrls = (task.descriptionImageUrls + downloadUrl)
                .distinct()
                .take(FirebaseStorageHelper.MAX_DESCRIPTION_IMAGES)
            db.document(path).update(
                mapOf(
                    "descriptionImageUrls" to updatedUrls,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            teamRepository.logActivityInternal(
                teamId = task.teamId,
                adminUid = resolvedTeam.adminUid,
                actorUid = uid,
                actorName = actorName,
                actorRole = resolvedTeam.roleFor(uid).name,
                action = "TASK_IMAGE_ATTACHED",
                targetType = "TASK",
                targetId = task.id,
                targetTitle = task.title,
                details = "Attached camera photo to task description (${updatedUrls.size} total)"
            )
            Result.success(downloadUrl)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun removeDescriptionImage(
        task: TaskItem,
        imageUrl: String,
        actorName: String,
        team: Team? = null
    ): Result<Unit> {
        val path = "teams/${task.teamId}/tasks/${task.id}"
        return try {
            val uid = requireUserId()
            val resolvedTeam = resolveTeam(task.teamId, team)
            val isAllowed = resolvedTeam.isPrivileged(uid) ||
                (uid in task.assigneeUids && task.parsedStatus !in setOf(TaskStatus.APPROVED, TaskStatus.CANCELLED))
            check(isAllowed) { "Only workspace admins or active assignees on open tasks can remove photos." }
            val remainingUrls = task.descriptionImageUrls.filterNot { it == imageUrl }
            db.document(path).update(
                mapOf(
                    "descriptionImageUrls" to remainingUrls,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            FirebaseStorageHelper.deleteImageByUrlBestEffort(imageUrl)
            teamRepository.logActivityInternal(
                teamId = task.teamId,
                adminUid = resolvedTeam.adminUid,
                actorUid = uid,
                actorName = actorName,
                actorRole = resolvedTeam.roleFor(uid).name,
                action = "TASK_IMAGE_REMOVED",
                targetType = "TASK",
                targetId = task.id,
                targetTitle = task.title,
                details = "Removed description image (${remainingUrls.size} remaining)"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun memberUpdateTaskStatus(
        task: TaskItem,
        newStatus: TaskStatus,
        progressPercent: Long,
        loggedHours: Double,
        blockerReason: String?,
        actorName: String
    ): Result<Unit> {
        val path = "teams/${task.teamId}/tasks/${task.id}"
        return try {
            val uid = requireUserId()
            require(newStatus in setOf(TaskStatus.IN_PROGRESS, TaskStatus.BLOCKED)) {
                "Members can only set In Progress or Blocked here."
            }
            if (newStatus == TaskStatus.BLOCKED) {
                require(!blockerReason.isNullOrBlank()) { "Please provide a blocker reason." }
            }

            // Update ONLY calling member's TaskAssignment independently
            val assignRef = db.collection("teams").document(task.teamId)
                .collection("task_assignments").document("${task.id}_$uid")
            val assignSnap = runCatching { assignRef.get().await() }.getOrNull()
            val existingAssignObj = assignSnap?.toObject(TaskAssignment::class.java)
            if (IstTime.isTaskAccessWindowLockedForMember(task, existingAssignObj, isPrivileged = false)) {
                return Result.failure(
                    IllegalStateException(
                        "Access Window Expired: The allowed opening window (${task.estimatedHours}h) closed before you opened this task."
                    )
                )
            }
            if (assignSnap != null && assignSnap.exists() &&
                assignSnap.getString("approvalStatus") != SubmissionReviewStatus.APPROVED.name
            ) {
                val assignUpdates = buildMap<String, Any> {
                    put(
                        "workStatus",
                        if (newStatus == TaskStatus.BLOCKED) AssignmentWorkStatus.BLOCKED.name
                        else AssignmentWorkStatus.IN_PROGRESS.name
                    )
                    put("progressPercent", progressPercent.coerceIn(0L, 100L))
                    put("loggedHours", loggedHours.coerceIn(0.0, 1000.0))
                    blockerReason?.trim()?.takeIf { it.isNotBlank() }?.let { put("blockerReason", it.take(500)) }
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                assignRef.update(assignUpdates).await()
            }

            val updates = buildMap<String, Any> {
                put("status", newStatus.name)
                put("progressPercent", progressPercent.coerceIn(0L, 100L))
                put("loggedHours", loggedHours.coerceIn(0.0, 1000.0))
                blockerReason?.trim()?.takeIf { it.isNotBlank() }?.let { put("blockerReason", it.take(500)) }
                put("updatedAt", FieldValue.serverTimestamp())
            }
            db.document(path).update(updates).await()

            if (newStatus == TaskStatus.BLOCKED) {
                val adminRecipients = resolveAdminRecipientUids(task, uid)
                for (adminRecipient in adminRecipients) {
                    createNotificationWithFallback(
                        teamId = task.teamId,
                        recipientUid = adminRecipient,
                        adminUid = task.adminUid,
                        type = "TASK_UPDATED",
                        title = "Task Blocked: ${task.title}",
                        message = blockerReason?.trim()?.take(200) ?: "Blocker reported by $actorName",
                        targetType = "TASK",
                        targetId = task.id,
                        actorName = actorName
                    )
                }
            }

            teamRepository.logActivityInternal(
                teamId = task.teamId,
                adminUid = task.adminUid,
                actorUid = uid,
                actorName = actorName,
                actorRole = MemberRole.MEMBER.name,
                action = if (newStatus == TaskStatus.BLOCKED) "TASK_BLOCKED" else "TASK_PROGRESS_UPDATED",
                targetType = "TASK",
                targetId = task.id,
                targetTitle = task.title,
                details = "Status -> ${newStatus.label}, Progress ${progressPercent}%"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun markTaskSeen(
        task: TaskItem,
        nowMillis: Long = System.currentTimeMillis()
    ): Result<Boolean> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("User must be signed in."))
        if (task.teamId.isBlank() || task.id.isBlank() || uid !in task.assigneeUids) {
            return Result.success(false)
        }
        val path = "teams/${task.teamId}/task_assignments/${task.id}_$uid"
        return try {
            val assignRef = db.document(path)
            val snap = assignRef.get().await()
            if (!snap.exists()) {
                return Result.success(false)
            }
            val assignmentStatus = snap.getString("assignmentStatus")
            val alreadySeen = snap.getBoolean("seen") == true
            val existingSeenMillis = snap.getLong("seenAtMillis") ?: 0L
            if (assignmentStatus == AssignmentStatus.REMOVED.name || alreadySeen || existingSeenMillis > 0L) {
                return Result.success(false)
            }
            val existingAssignObj = snap.toObject(TaskAssignment::class.java)
            if (IstTime.isTaskAccessWindowLockedForMember(task, existingAssignObj, isPrivileged = false, nowMillis = nowMillis)) {
                return Result.success(false)
            }
            assignRef.update(
                mapOf(
                    "seen" to true,
                    "seenAt" to FieldValue.serverTimestamp(),
                    "seenAtMillis" to nowMillis.coerceAtLeast(1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(true)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.w("TaskRepository", "markTaskSeen failed softly for $path: ${e.message}")
            Result.failure(e)
        }
    }

    suspend fun archiveTask(
        task: TaskItem,
        archived: Boolean,
        actorName: String,
        team: Team? = null
    ): Result<Unit> {
        val path = "teams/${task.teamId}/tasks/${task.id}"
        return try {
            val uid = requireUserId()
            val resolvedTeam = resolveTeam(task.teamId, team)
            check(resolvedTeam.isPrivileged(uid)) { "Only workspace Owner or Admin can archive tasks." }
            db.document(path).update(
                mapOf(
                    "archived" to archived,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            teamRepository.logActivityInternal(
                teamId = task.teamId,
                adminUid = resolvedTeam.adminUid,
                actorUid = uid,
                actorName = actorName,
                actorRole = resolvedTeam.roleFor(uid).name,
                action = if (archived) "TASK_ARCHIVED" else "TASK_UNARCHIVED",
                targetType = "TASK",
                targetId = task.id,
                targetTitle = task.title,
                details = if (archived) "Archived task" else "Restored archived task"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun cancelTask(
        task: TaskItem,
        reason: String,
        actorName: String,
        team: Team? = null
    ): Result<Unit> {
        val path = "teams/${task.teamId}/tasks/${task.id}"
        return try {
            val uid = requireUserId()
            val resolvedTeam = resolveTeam(task.teamId, team)
            check(resolvedTeam.isPrivileged(uid)) { "Only workspace Owner or Admin can cancel tasks." }
            val cleanReason = reason.trim()
            require(cleanReason.isNotBlank()) { "Please enter a cancellation reason." }
            db.document(path).update(
                mapOf(
                    "status" to TaskStatus.CANCELLED.name,
                    "cancellationReason" to cleanReason.take(500),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            for (assigneeUid in task.assigneeUids.filter { it.isNotBlank() && it != uid }.distinct()) {
                runCatching {
                    createNotificationWithFallback(
                        teamId = task.teamId,
                        recipientUid = assigneeUid,
                        adminUid = resolvedTeam.adminUid,
                        type = "TASK_CANCELLED",
                        title = "Task Cancelled: ${task.title}",
                        message = "Reason: ${cleanReason.take(140)}",
                        targetType = "TASK",
                        targetId = task.id,
                        actorName = actorName,
                        fallbackType = "TASK_UPDATED"
                    )
                }
            }
            teamRepository.logActivityInternal(
                teamId = task.teamId,
                adminUid = resolvedTeam.adminUid,
                actorUid = uid,
                actorName = actorName,
                actorRole = resolvedTeam.roleFor(uid).name,
                action = "TASK_CANCELLED",
                targetType = "TASK",
                targetId = task.id,
                targetTitle = task.title,
                details = "Cancelled: ${cleanReason.take(200)}"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteTask(
        task: TaskItem,
        actorName: String,
        team: Team? = null
    ): Result<Unit> {
        val path = "teams/${task.teamId}/tasks/${task.id}"
        return try {
            val uid = requireUserId()
            val resolvedTeam = resolveTeam(task.teamId, team)
            check(resolvedTeam.isPrivileged(uid)) { "Only workspace Owner or Admin can delete tasks." }
            db.document(path).delete().await()
            teamRepository.logActivityInternal(
                teamId = task.teamId,
                adminUid = resolvedTeam.adminUid,
                actorUid = uid,
                actorName = actorName,
                actorRole = resolvedTeam.roleFor(uid).name,
                action = "TASK_DELETED",
                targetType = "TASK",
                targetId = task.id,
                targetTitle = task.title,
                details = "Deleted task ${task.title}"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeSubmissions(
        teamId: String,
        taskId: String,
        workspaceAdminUid: String,
        isPrivileged: Boolean,
        currentUid: String
    ): Flow<List<TaskSubmission>> = flow {
        if (teamId.isBlank() || taskId.isBlank() || currentUid.isBlank() || workspaceAdminUid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "teams/$teamId/tasks/$taskId/submissions"
        val query = if (isPrivileged) {
            db.collection(path).whereEqualTo("adminUid", workspaceAdminUid)
        } else {
            db.collection(path).whereArrayContains("assigneeUids", currentUid)
        }
        query.snapshots()
            .map { snapshot ->
                snapshot.toObjects(TaskSubmission::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.revisionNumber }
            }
            .catch { error ->
                val unwrapped = unwrapFirestoreError(error)
                if (auth.currentUser?.uid == currentUid) {
                    handleFirestoreError(unwrapped, OperationType.LIST, path)
                }
                throw unwrapped
            }
            .collect { emit(it) }
    }

    suspend fun fetchSubmissionsForTask(
        teamId: String,
        taskId: String,
        workspaceAdminUid: String,
        isPrivileged: Boolean,
        currentUid: String
    ): List<TaskSubmission> {
        if (teamId.isBlank() || taskId.isBlank() || currentUid.isBlank() || workspaceAdminUid.isBlank()) {
            return emptyList()
        }
        val path = "teams/$teamId/tasks/$taskId/submissions"
        return try {
            val query = if (isPrivileged) {
                db.collection(path).whereEqualTo("adminUid", workspaceAdminUid)
            } else {
                db.collection(path).whereArrayContains("assigneeUids", currentUid)
            }
            query.get().await()
                .toObjects(TaskSubmission::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .sortedByDescending { it.revisionNumber }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            emptyList()
        }
    }

    suspend fun submitTaskWork(
        task: TaskItem,
        memberName: String,
        revisionNumber: Long,
        workCompleted: String,
        progressPercent: Long,
        explanation: String?,
        challenges: String?,
        blockers: String?,
        nextAction: String?,
        hoursSpent: Double
    ): Result<String> {
        val path = "teams/${task.teamId}/tasks/${task.id}/submissions"
        return try {
            val uid = requireUserId()
            val cleanWork = workCompleted.trim()
            require(cleanWork.length in 1..2000) { "Work completed summary is required." }

            val initialSubMillis = System.currentTimeMillis()
            val assignedAt = PointsCalculator.effectiveAssignedAtMillis(task)
            val deadlineAt = PointsCalculator.effectiveDeadlineAtMillis(task)

            // Check existing assignment to preserve original firstSubmittedAtMillis on resubmission
            val assignRef = db.collection("teams").document(task.teamId)
                .collection("task_assignments").document("${task.id}_$uid")
            val assignSnap = runCatching { assignRef.get().await() }.getOrNull()
            val existingAssignObj = assignSnap?.toObject(TaskAssignment::class.java)
            if (IstTime.isTaskAccessWindowLockedForMember(task, existingAssignObj, isPrivileged = false, nowMillis = initialSubMillis)) {
                return Result.failure(
                    IllegalStateException(
                        "Access Window Expired: The allowed opening window (${task.estimatedHours}h) closed before you opened this task."
                    )
                )
            }
            val existingFirstSub = assignSnap?.getLong("firstSubmittedAtMillis") ?: 0L

            val subRef = db.collection(path).document()
            val tentativeFirstSub = if (existingFirstSub > 0L) existingFirstSub else initialSubMillis
            val tentativeAutoPts = PointsCalculator.calculateAutoEarnedPoints(
                assignedAtMillis = assignedAt,
                deadlineAtMillis = deadlineAt,
                firstValidSubmissionAtMillis = tentativeFirstSub
            )

            val submission = TaskSubmission(
                teamId = task.teamId,
                taskId = task.id,
                adminUid = task.adminUid,
                memberUid = uid,
                memberName = memberName.ifBlank { "Member" },
                assigneeUids = task.assigneeUids,
                revisionNumber = revisionNumber.coerceIn(1L, 1000L),
                workCompleted = cleanWork,
                progressPercent = progressPercent.coerceIn(0L, 100L),
                explanation = explanation?.trim()?.takeIf { it.isNotBlank() },
                challenges = challenges?.trim()?.takeIf { it.isNotBlank() },
                blockers = blockers?.trim()?.takeIf { it.isNotBlank() },
                nextAction = nextAction?.trim()?.takeIf { it.isNotBlank() },
                hoursSpent = hoursSpent.coerceIn(0.0, 500.0),
                submittedAtMillis = initialSubMillis,
                autoCalculatedPoints = tentativeAutoPts,
                reviewStatus = SubmissionReviewStatus.PENDING.name
            )
            subRef.set(submission.toCreateMap()).await()

            // Authoritative server submission timestamp
            val subSnap = runCatching { subRef.get().await() }.getOrNull()
            val serverSubMillis = subSnap?.getTimestamp("createdAt")?.toDate()?.time ?: initialSubMillis
            val firstSubMillis = if (existingFirstSub > 0L) existingFirstSub else serverSubMillis
            val autoPoints = PointsCalculator.calculateAutoEarnedPoints(
                assignedAtMillis = assignedAt,
                deadlineAtMillis = deadlineAt,
                firstValidSubmissionAtMillis = firstSubMillis
            )

            // Update ONLY calling member's TaskAssignment record independently
            if (assignSnap != null && assignSnap.exists() &&
                assignSnap.getString("approvalStatus") != SubmissionReviewStatus.APPROVED.name
            ) {
                val prevCount = assignSnap.getLong("submissionCount") ?: 0L
                val prevHours = assignSnap.getDouble("loggedHours") ?: 0.0
                val isResub = prevCount >= 1L
                val assignUpdates = buildMap<String, Any> {
                    put("workStatus", AssignmentWorkStatus.SUBMITTED.name)
                    put("progressPercent", progressPercent.coerceIn(0L, 100L))
                    put("loggedHours", (prevHours + hoursSpent).coerceIn(0.0, 1000.0))
                    put(
                        "submissionStatus",
                        if (isResub) AssignmentSubmissionStatus.RESUBMITTED.name
                        else AssignmentSubmissionStatus.SUBMITTED.name
                    )
                    put("submissionCount", (prevCount + 1L).coerceIn(1L, 1000L))
                    put("latestSubmissionId", subRef.id)
                    put("latestSubmissionSummary", cleanWork.take(1000))
                    if (existingFirstSub <= 0L) {
                        put("firstSubmittedAt", FieldValue.serverTimestamp())
                        put("firstSubmittedAtMillis", firstSubMillis)
                    }
                    put("lastSubmittedAt", FieldValue.serverTimestamp())
                    put("lastSubmittedAtMillis", serverSubMillis)
                    put("timeTakenMillis", (firstSubMillis - assignedAt).coerceAtLeast(0L))
                    put("autoPoints", autoPoints)
                    put("approvalStatus", SubmissionReviewStatus.PENDING.name)
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                assignRef.update(assignUpdates).await()
            }

            val totalHours = (task.loggedHours + hoursSpent).coerceIn(0.0, 1000.0)
            db.collection("teams").document(task.teamId)
                .collection("tasks").document(task.id)
                .update(
                    mapOf(
                        "status" to TaskStatus.SUBMITTED.name,
                        "progressPercent" to progressPercent.coerceIn(0L, 100L),
                        "loggedHours" to totalHours,
                        "latestSubmissionSummary" to cleanWork.take(1000),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()

            val adminRecipients = resolveAdminRecipientUids(task, uid)
            for (adminRecipient in adminRecipients) {
                teamRepository.createNotificationSafely(
                    teamId = task.teamId,
                    recipientUid = adminRecipient,
                    adminUid = task.adminUid,
                    type = "SUBMISSION_RECEIVED",
                    title = "Submission Ready: ${task.title}",
                    message = "$memberName submitted Rev #$revisionNumber (${progressPercent}%)",
                    targetType = "TASK",
                    targetId = task.id,
                    actorName = memberName
                )
            }

            teamRepository.logActivitySafely(
                teamId = task.teamId,
                adminUid = task.adminUid,
                actorUid = uid,
                actorName = memberName,
                actorRole = MemberRole.MEMBER.name,
                action = "SUBMISSION_CREATED",
                targetType = "SUBMISSION",
                targetId = subRef.id,
                targetTitle = task.title,
                details = "Submitted revision #$revisionNumber ($progressPercent%, ${hoursSpent}h)"
            )
            Result.success(subRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun reviewSubmission(
        task: TaskItem,
        submission: TaskSubmission,
        decision: SubmissionReviewStatus,
        feedback: String,
        reviewerName: String,
        manualAdjustedPoints: Double? = null,
        adjustmentReason: String? = null,
        team: Team? = null
    ): Result<Unit> {
        val subPath = "teams/${task.teamId}/tasks/${task.id}/submissions/${submission.id}"
        return try {
            val uid = requireUserId()
            val resolvedTeam = resolveTeam(task.teamId, team)
            check(resolvedTeam.isPrivileged(uid)) { "Only workspace Owner or Admin can approve or reject submissions." }
            val cleanFeedback = feedback.trim()
            if (decision == SubmissionReviewStatus.REJECTED || decision == SubmissionReviewStatus.CHANGES_REQUESTED) {
                require(cleanFeedback.isNotBlank()) { "Rejection or revision request must include feedback." }
            }
            if (manualAdjustedPoints != null) {
                require(manualAdjustedPoints >= 0.0) { "Adjusted points cannot be negative." }
                require(!adjustmentReason.isNullOrBlank()) { "Provide a reason for manual points adjustment." }
            }
            val effectiveFeedback = cleanFeedback.ifBlank { "Approved by $reviewerName" }.take(1000)

            val assignedAt = PointsCalculator.effectiveAssignedAtMillis(task)
            val deadlineAt = PointsCalculator.effectiveDeadlineAtMillis(task)
            val maxPoints = PointsCalculator.effectiveMaxPoints(task)
            val assignRef = db.collection("teams").document(task.teamId)
                .collection("task_assignments").document("${task.id}_${submission.memberUid}")
            val assignSnap = runCatching { assignRef.get().await() }.getOrNull()

            // Determine authoritative first valid submission timestamp for this member on this task
            val existingFirstSub = assignSnap?.getLong("firstSubmittedAtMillis") ?: 0L
            val fallbackSubTime = if (submission.submittedAtMillis > 0L) {
                submission.submittedAtMillis
            } else {
                submission.createdAt?.toDate()?.time ?: System.currentTimeMillis()
            }
            val firstSubMillis = if (existingFirstSub > 0L) existingFirstSub else fallbackSubTime
            val autoPoints = PointsCalculator.calculateAutoEarnedPoints(assignedAt, deadlineAt, firstSubMillis)
            val nowMillis = System.currentTimeMillis()

            val subUpdate = buildMap<String, Any> {
                put("autoCalculatedPoints", autoPoints)
                put("reviewStatus", decision.name)
                put("reviewFeedback", effectiveFeedback)
                put("reviewedByUid", uid)
                put("reviewedByName", reviewerName.take(80))
                put("reviewedAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }
            db.document(subPath).update(subUpdate).await()

            val effectiveObtained = submission.obtainedMarks ?: assignSnap?.getDouble("obtainedMarks")
            val finalPointsForDecision = if (decision == SubmissionReviewStatus.APPROVED) {
                manualAdjustedPoints?.let { PointsCalculator.round2(it.coerceAtLeast(0.0)) }
                    ?: effectiveObtained?.let { PointsCalculator.round2(it.coerceAtLeast(0.0)) }
                    ?: autoPoints
            } else {
                0.0
            }

            // Upsert/update this member's TaskAssignment independently
            if (assignSnap != null && assignSnap.exists()) {
                val assignUpdate = buildMap<String, Any> {
                    put(
                        "workStatus",
                        when (decision) {
                            SubmissionReviewStatus.APPROVED -> AssignmentWorkStatus.APPROVED.name
                            SubmissionReviewStatus.REJECTED -> AssignmentWorkStatus.REJECTED.name
                            SubmissionReviewStatus.CHANGES_REQUESTED -> AssignmentWorkStatus.IN_PROGRESS.name
                            SubmissionReviewStatus.PENDING -> AssignmentWorkStatus.SUBMITTED.name
                        }
                    )
                    if (decision == SubmissionReviewStatus.APPROVED) {
                        put("progressPercent", 100L)
                    }
                    put("autoPoints", autoPoints)
                    if (decision == SubmissionReviewStatus.APPROVED && manualAdjustedPoints != null) {
                        put("manualAdjustedPoints", finalPointsForDecision)
                        put("adjustmentReason", adjustmentReason!!.trim().take(500))
                        put("adjustedByUid", uid)
                        put("adjustedByName", reviewerName.take(80))
                        put("adjustedAtMillis", nowMillis)
                    }
                    put("finalPoints", finalPointsForDecision)
                    put("approvalStatus", decision.name)
                    put("latestFeedback", effectiveFeedback)
                    put("reviewedByUid", uid)
                    put("reviewedByName", reviewerName.take(80))
                    put("reviewedAtMillis", nowMillis)
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                assignRef.update(assignUpdate).await()
            } else {
                val newAssignment = TaskAssignment(
                    teamId = task.teamId,
                    taskId = task.id,
                    taskTitle = task.title,
                    adminUid = resolvedTeam.adminUid,
                    memberUid = submission.memberUid,
                    memberName = submission.memberName,
                    assignmentStatus = AssignmentStatus.ASSIGNED.name,
                    workStatus = when (decision) {
                        SubmissionReviewStatus.APPROVED -> AssignmentWorkStatus.APPROVED.name
                        SubmissionReviewStatus.REJECTED -> AssignmentWorkStatus.REJECTED.name
                        else -> AssignmentWorkStatus.SUBMITTED.name
                    },
                    progressPercent = if (decision == SubmissionReviewStatus.APPROVED) 100L else submission.progressPercent,
                    loggedHours = submission.hoursSpent,
                    submissionStatus = if (submission.revisionNumber > 1L) AssignmentSubmissionStatus.RESUBMITTED.name else AssignmentSubmissionStatus.SUBMITTED.name,
                    submissionCount = submission.revisionNumber,
                    latestSubmissionId = submission.id,
                    latestSubmissionSummary = submission.workCompleted,
                    assignedAtMillis = assignedAt,
                    deadlineAtMillis = deadlineAt,
                    firstSubmittedAtMillis = firstSubMillis,
                    lastSubmittedAtMillis = fallbackSubTime,
                    timeTakenMillis = (firstSubMillis - assignedAt).coerceAtLeast(0L),
                    maxPoints = maxPoints,
                    autoPoints = autoPoints,
                    manualAdjustedPoints = if (decision == SubmissionReviewStatus.APPROVED) manualAdjustedPoints?.let { PointsCalculator.round2(it) } else null,
                    finalPoints = finalPointsForDecision,
                    approvalStatus = decision.name
                )
                assignRef.set(newAssignment.toCreateMap()).await()
            }

            // Deterministic finalized PointTransaction ONLY when APPROVED
            if (decision == SubmissionReviewStatus.APPROVED) {
                val teamSnap = db.collection("teams").document(task.teamId).get().await()
                val teamMemberUids = ((teamSnap.get("memberUids") as? List<*>)
                    ?.filterIsInstance<String>().orEmpty() + listOf(uid, submission.memberUid))
                    .distinct()
                    .take(250)

                val txRef = db.collection("teams").document(task.teamId)
                    .collection("point_transactions").document("${task.id}_${submission.memberUid}")
                val existingTx = txRef.get().await()
                if (existingTx.exists()) {
                    val txUpdates = buildMap<String, Any> {
                        put("taskTitle", task.title.take(140))
                        put("memberName", submission.memberName.take(80))
                        put("memberUids", teamMemberUids)
                        put("autoPoints", autoPoints)
                        if (manualAdjustedPoints != null) {
                            put("manualAdjustedPoints", finalPointsForDecision)
                            put("adjustmentReason", adjustmentReason!!.trim().take(500))
                            put("adjustedByUid", uid)
                            put("adjustedByName", reviewerName.take(80))
                        }
                        put("finalPoints", finalPointsForDecision)
                        put("updatedAt", FieldValue.serverTimestamp())
                    }
                    txRef.update(txUpdates).await()
                } else {
                    val tx = PointTransaction(
                        teamId = task.teamId,
                        taskId = task.id,
                        taskTitle = task.title,
                        adminUid = resolvedTeam.adminUid,
                        memberUid = submission.memberUid,
                        memberName = submission.memberName,
                        memberUids = teamMemberUids,
                        autoPoints = autoPoints,
                        manualAdjustedPoints = manualAdjustedPoints?.let { finalPointsForDecision },
                        finalPoints = finalPointsForDecision,
                        adjustmentReason = adjustmentReason?.trim()?.takeIf { it.isNotBlank() },
                        adjustedByUid = if (manualAdjustedPoints != null) uid else null,
                        adjustedByName = if (manualAdjustedPoints != null) reviewerName else null,
                        assignedAtMillis = assignedAt,
                        deadlineAtMillis = deadlineAt,
                        firstSubmittedAtMillis = firstSubMillis,
                        awardedAtMillis = nowMillis
                    )
                    txRef.set(tx.toCreateMap()).await()
                }

                if (manualAdjustedPoints != null) {
                    val adjRef = db.collection("teams").document(task.teamId)
                        .collection("point_adjustments").document()
                    val adj = PointAdjustment(
                        teamId = task.teamId,
                        taskId = task.id,
                        taskTitle = task.title,
                        memberUid = submission.memberUid,
                        memberName = submission.memberName,
                        adminUid = resolvedTeam.adminUid,
                        previousPoints = autoPoints,
                        originalAutoPoints = autoPoints,
                        adjustedPoints = finalPointsForDecision,
                        finalPoints = finalPointsForDecision,
                        reason = adjustmentReason!!.trim(),
                        adjustedByUid = uid,
                        adjustedByName = reviewerName
                    )
                    adjRef.set(adj.toCreateMap()).await()
                }

                recomputeMemberTotalPointsInternal(task.teamId, resolvedTeam.adminUid, submission.memberUid)
            }

            // Compute TaskItem status safely across assignees
            val taskAssignmentsSnap = db.collection("teams").document(task.teamId)
                .collection("task_assignments")
                .whereEqualTo("adminUid", resolvedTeam.adminUid)
                .get()
                .await()
                .documents
                .filter { it.getString("taskId") == task.id && it.getString("assignmentStatus") != AssignmentStatus.REMOVED.name }

            val nextTaskStatus = if (taskAssignmentsSnap.size > 1) {
                val statuses = taskAssignmentsSnap.map { it.getString("approvalStatus") ?: "NOT_SUBMITTED" }
                when {
                    statuses.all { it == SubmissionReviewStatus.APPROVED.name } -> TaskStatus.APPROVED
                    statuses.any { it == SubmissionReviewStatus.PENDING.name } -> TaskStatus.SUBMITTED
                    decision == SubmissionReviewStatus.APPROVED -> TaskStatus.IN_PROGRESS
                    decision == SubmissionReviewStatus.REJECTED || decision == SubmissionReviewStatus.CHANGES_REQUESTED -> TaskStatus.REJECTED
                    else -> TaskStatus.IN_PROGRESS
                }
            } else {
                when (decision) {
                    SubmissionReviewStatus.APPROVED -> TaskStatus.APPROVED
                    SubmissionReviewStatus.REJECTED, SubmissionReviewStatus.CHANGES_REQUESTED -> TaskStatus.REJECTED
                    SubmissionReviewStatus.PENDING -> TaskStatus.SUBMITTED
                }
            }

            val taskUpdates = buildMap<String, Any> {
                put("status", nextTaskStatus.name)
                put("latestFeedback", effectiveFeedback)
                if (nextTaskStatus == TaskStatus.APPROVED) {
                    put("progressPercent", 100L)
                    put("approvedAt", FieldValue.serverTimestamp())
                    put("approvedByUid", uid)
                    put("approvedByName", reviewerName.take(80))
                }
                put("updatedAt", FieldValue.serverTimestamp())
            }
            db.collection("teams").document(task.teamId)
                .collection("tasks").document(task.id)
                .update(taskUpdates)
                .await()

            val historyRef = db.collection("teams").document(task.teamId)
                .collection("approval_history").document()
            historyRef.set(
                mapOf(
                    "teamId" to task.teamId,
                    "taskId" to task.id,
                    "taskTitle" to task.title.take(120),
                    "submissionId" to submission.id,
                    "memberUid" to submission.memberUid,
                    "memberName" to submission.memberName.take(80),
                    "adminUid" to resolvedTeam.adminUid,
                    "reviewerUid" to uid,
                    "reviewerName" to reviewerName.take(80),
                    "decision" to decision.name,
                    "feedback" to effectiveFeedback,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val notifType = when (decision) {
                SubmissionReviewStatus.APPROVED -> "SUBMISSION_APPROVED"
                SubmissionReviewStatus.REJECTED -> "SUBMISSION_REJECTED"
                else -> "FEEDBACK_ADDED"
            }
            val ptsMsg = if (decision == SubmissionReviewStatus.APPROVED) {
                " • +${PointsCalculator.formatPoints(finalPointsForDecision)}"
            } else ""
            teamRepository.ensureMemberUidsSynced(
                teamId = task.teamId,
                requiredUids = listOf(submission.memberUid, uid)
            )
            teamRepository.createNotificationSafely(
                teamId = task.teamId,
                recipientUid = submission.memberUid,
                adminUid = resolvedTeam.adminUid,
                type = notifType,
                title = "${decision.label}: ${task.title}$ptsMsg",
                message = effectiveFeedback.take(240),
                targetType = "TASK",
                targetId = task.id,
                actorName = reviewerName
            )

            teamRepository.logActivitySafely(
                teamId = task.teamId,
                adminUid = resolvedTeam.adminUid,
                actorUid = uid,
                actorName = reviewerName,
                actorRole = resolvedTeam.roleFor(uid).name,
                action = "SUBMISSION_${decision.name}",
                targetType = "TASK",
                targetId = task.id,
                targetTitle = task.title,
                details = "${decision.label} Rev #${submission.revisionNumber}$ptsMsg: ${effectiveFeedback.take(150)}"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, subPath)
            Result.failure(e)
        }
    }

    suspend fun saveSubmissionObtainedMarks(
        task: TaskItem,
        submission: TaskSubmission,
        obtainedMarks: Double,
        actorName: String,
        team: Team? = null
    ): Result<Unit> {
        val subPath = "teams/${task.teamId}/tasks/${task.id}/submissions/${submission.id}"
        return try {
            val uid = requireUserId()
            val resolvedTeam = resolveTeam(task.teamId, team)
            check(resolvedTeam.isPrivileged(uid)) { "Only workspace Owner or Admin can enter obtained marks." }
            check(submission.parsedReviewStatus != SubmissionReviewStatus.APPROVED) {
                "Use Adjust Points for already approved submissions."
            }

            val totalPoints = PointsCalculator.effectiveMaxPoints(task)
            val roundedMarks = PointsCalculator.round2(obtainedMarks)
            require(roundedMarks in 0.0..10000.0) { "Obtained marks must be between 0 and 10,000." }
            if (totalPoints > 0.0) {
                require(roundedMarks <= totalPoints) {
                    "Obtained marks (${PointsCalculator.formatMarkNumber(roundedMarks)}) cannot exceed Total Points (${PointsCalculator.formatMarkNumber(totalPoints)})."
                }
            }

            db.document(subPath).update(
                mapOf(
                    "obtainedMarks" to roundedMarks,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val assignRef = db.collection("teams").document(task.teamId)
                .collection("task_assignments").document("${task.id}_${submission.memberUid}")
            val assignSnap = runCatching { assignRef.get().await() }.getOrNull()
            if (assignSnap != null && assignSnap.exists()) {
                assignRef.update(
                    mapOf(
                        "obtainedMarks" to roundedMarks,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val assignedAt = PointsCalculator.effectiveAssignedAtMillis(task)
                val deadlineAt = PointsCalculator.effectiveDeadlineAtMillis(task)
                val fallbackSubTime = submission.submittedAtMillis.takeIf { it > 0L }
                    ?: submission.createdAt?.toDate()?.time
                    ?: System.currentTimeMillis()
                val newAssignment = TaskAssignment(
                    teamId = task.teamId,
                    taskId = task.id,
                    taskTitle = task.title,
                    adminUid = resolvedTeam.adminUid,
                    memberUid = submission.memberUid,
                    memberName = submission.memberName,
                    assignmentStatus = AssignmentStatus.ASSIGNED.name,
                    workStatus = AssignmentWorkStatus.SUBMITTED.name,
                    progressPercent = submission.progressPercent,
                    loggedHours = submission.hoursSpent,
                    submissionStatus = if (submission.revisionNumber > 1L) AssignmentSubmissionStatus.RESUBMITTED.name else AssignmentSubmissionStatus.SUBMITTED.name,
                    submissionCount = submission.revisionNumber,
                    latestSubmissionId = submission.id,
                    latestSubmissionSummary = submission.workCompleted,
                    assignedAtMillis = assignedAt,
                    deadlineAtMillis = deadlineAt,
                    firstSubmittedAtMillis = fallbackSubTime,
                    lastSubmittedAtMillis = fallbackSubTime,
                    timeTakenMillis = (fallbackSubTime - assignedAt).coerceAtLeast(0L),
                    maxPoints = totalPoints,
                    autoPoints = PointsCalculator.calculateAutoEarnedPoints(assignedAt, deadlineAt, fallbackSubTime),
                    obtainedMarks = roundedMarks,
                    finalPoints = 0.0,
                    approvalStatus = submission.reviewStatus
                )
                assignRef.set(newAssignment.toCreateMap()).await()
            }

            teamRepository.logActivitySafely(
                teamId = task.teamId,
                adminUid = resolvedTeam.adminUid,
                actorUid = uid,
                actorName = actorName,
                actorRole = resolvedTeam.roleFor(uid).name,
                action = "MARKS_SAVED",
                targetType = "TASK",
                targetId = task.id,
                targetTitle = task.title,
                details = "Saved marks for ${submission.memberName}: ${PointsCalculator.formatObtainedOverTotal(roundedMarks, totalPoints)} (pending approval)"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, subPath)
            Result.failure(e)
        }
    }

    suspend fun adjustTaskMemberPoints(
        team: Team,
        task: TaskItem,
        assignment: TaskAssignment,
        adjustedPoints: Double,
        reason: String,
        actorName: String
    ): Result<Unit> {
        val txPath = "teams/${team.id}/point_transactions/${task.id}_${assignment.memberUid}"
        return try {
            val uid = requireUserId()
            check(team.isPrivileged(uid)) { "Only authorized Owner or Admin can manually adjust points." }
            check(assignment.approvalStatus == SubmissionReviewStatus.APPROVED.name) {
                "Only approved submissions can hold leaderboard points."
            }
            val cleanReason = reason.trim()
            require(cleanReason.length >= 2) { "Provide an adjustment reason (min 2 characters)." }
            require(adjustedPoints in 0.0..10000.0) { "Points must be between 0 and 10,000." }

            val cleanFinal = PointsCalculator.round2(adjustedPoints)
            val nowMillis = System.currentTimeMillis()
            val assignRef = db.collection("teams").document(team.id)
                .collection("task_assignments").document("${task.id}_${assignment.memberUid}")
            val assignSnap = assignRef.get().await()

            val assignedAt = assignment.assignedAtMillis.takeIf { it > 0L }
                ?: PointsCalculator.effectiveAssignedAtMillis(task)
            val deadlineAt = assignment.deadlineAtMillis.takeIf { it > 0L }
                ?: PointsCalculator.effectiveDeadlineAtMillis(task)
            val firstSubAt = assignment.firstSubmittedAtMillis.takeIf { it > 0L } ?: nowMillis
            val autoPts = if (assignment.autoPoints > 0.0 || assignment.firstSubmittedAtMillis > 0L) {
                PointsCalculator.round2(assignment.autoPoints)
            } else {
                PointsCalculator.calculateAutoEarnedPoints(assignedAt, deadlineAt, firstSubAt)
            }
            val previousPts = PointsCalculator.round2(assignment.finalPoints)

            if (assignSnap.exists()) {
                assignRef.update(
                    mapOf(
                        "manualAdjustedPoints" to cleanFinal,
                        "finalPoints" to cleanFinal,
                        "adjustmentReason" to cleanReason.take(500),
                        "adjustedByUid" to uid,
                        "adjustedByName" to actorName.take(80),
                        "adjustedAtMillis" to nowMillis,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val createdAssign = assignment.copy(
                    assignedAtMillis = assignedAt,
                    deadlineAtMillis = deadlineAt,
                    firstSubmittedAtMillis = firstSubAt,
                    autoPoints = autoPts,
                    manualAdjustedPoints = cleanFinal,
                    finalPoints = cleanFinal,
                    adjustmentReason = cleanReason,
                    adjustedByUid = uid,
                    adjustedByName = actorName,
                    adjustedAtMillis = nowMillis,
                    approvalStatus = SubmissionReviewStatus.APPROVED.name
                )
                assignRef.set(createdAssign.toCreateMap()).await()
            }

            val txRef = db.document(txPath)
            val existingTx = txRef.get().await()
            val activeMemberUids = (team.memberUids + listOf(uid, assignment.memberUid))
                .distinct()
                .take(250)

            if (existingTx.exists()) {
                txRef.update(
                    mapOf(
                        "taskTitle" to task.title.take(140),
                        "memberName" to assignment.memberName.take(80),
                        "memberUids" to activeMemberUids,
                        "autoPoints" to autoPts,
                        "manualAdjustedPoints" to cleanFinal,
                        "finalPoints" to cleanFinal,
                        "adjustmentReason" to cleanReason.take(500),
                        "adjustedByUid" to uid,
                        "adjustedByName" to actorName.take(80),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val tx = PointTransaction(
                    teamId = team.id,
                    taskId = task.id,
                    taskTitle = task.title,
                    adminUid = team.adminUid,
                    memberUid = assignment.memberUid,
                    memberName = assignment.memberName,
                    memberUids = activeMemberUids,
                    autoPoints = autoPts,
                    manualAdjustedPoints = cleanFinal,
                    finalPoints = cleanFinal,
                    adjustmentReason = cleanReason,
                    adjustedByUid = uid,
                    adjustedByName = actorName,
                    assignedAtMillis = assignedAt,
                    deadlineAtMillis = deadlineAt,
                    firstSubmittedAtMillis = firstSubAt,
                    awardedAtMillis = assignment.reviewedAtMillis.takeIf { it > 0L } ?: nowMillis
                )
                txRef.set(tx.toCreateMap()).await()
            }

            val adjRef = db.collection("teams").document(team.id)
                .collection("point_adjustments").document()
            val adj = PointAdjustment(
                teamId = team.id,
                taskId = task.id,
                taskTitle = task.title,
                adjustmentType = "TASK_OVERRIDE",
                memberUid = assignment.memberUid,
                memberName = assignment.memberName,
                adminUid = team.adminUid,
                previousPoints = previousPts,
                originalAutoPoints = autoPts,
                adjustedPoints = cleanFinal,
                finalPoints = cleanFinal,
                reason = cleanReason,
                adjustedByUid = uid,
                adjustedByName = actorName
            )
            adjRef.set(adj.toCreateMap()).await()

            recomputeMemberTotalPointsInternal(team.id, team.adminUid, assignment.memberUid)

            teamRepository.ensureMemberUidsSynced(
                teamId = team.id,
                requiredUids = listOf(assignment.memberUid, uid)
            )
            teamRepository.createNotificationSafely(
                teamId = team.id,
                recipientUid = assignment.memberUid,
                adminUid = team.adminUid,
                type = "POINTS_ADJUSTED",
                title = "Points Adjusted: ${task.title}",
                message = "Points updated from ${PointsCalculator.formatPoints(previousPts)} to ${PointsCalculator.formatPoints(cleanFinal)}. Reason: $cleanReason",
                targetType = "TASK",
                targetId = task.id,
                actorName = actorName
            )

            teamRepository.logActivitySafely(
                teamId = team.id,
                adminUid = team.adminUid,
                actorUid = uid,
                actorName = actorName,
                actorRole = team.roleFor(uid).name,
                action = "POINTS_ADJUSTED",
                targetType = "TASK",
                targetId = task.id,
                targetTitle = task.title,
                details = "${assignment.memberName}: ${PointsCalculator.formatPoints(previousPts)} -> ${PointsCalculator.formatPoints(cleanFinal)} ($cleanReason)"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, txPath)
            Result.failure(e)
        }
    }

    suspend fun adjustLeaderboardMemberPoints(
        team: Team,
        member: TeamMember,
        deltaPoints: Double,
        reason: String,
        actorName: String
    ): Result<Pair<Double, Double>> {
        val path = "teams/${team.id}/point_adjustments"
        return try {
            val uid = requireUserId()
            check(team.isPrivileged(uid)) { "Only authorized Owner or Admin can adjust leaderboard points." }
            check(member.parsedRole == MemberRole.MEMBER) {
                "Leaderboard adjustments apply only to regular workspace Members."
            }
            val cleanDelta = PointsCalculator.round2(deltaPoints)
            require(cleanDelta.isFinite() && cleanDelta != 0.0 && cleanDelta in -10_000.0..10_000.0) {
                "Enter a non-zero adjustment between -10,000 and +10,000 points."
            }
            val cleanReason = reason.trim()
            require(cleanReason.length in 2..500) { "Provide an audit reason (2 to 500 characters)." }

            val prevTotal = computeMemberCurrentPointsInternal(team.id, team.adminUid, member.uid)
            val nextTotal = PointsCalculator.round2(max(0.0, prevTotal + cleanDelta)).coerceAtMost(1_000_000.0)
            val cleanActor = actorName.trim().ifBlank { "Admin" }.take(80)
            val memberLabel = member.displayName.trim().ifBlank { member.email }.take(80)

            val adjRef = db.collection(path).document()
            val adj = PointAdjustment(
                teamId = team.id,
                taskId = "LEADERBOARD_MANUAL",
                taskTitle = "Leaderboard Manual Adjustment",
                adjustmentType = "LEADERBOARD_MANUAL",
                deltaPoints = cleanDelta,
                memberUid = member.uid,
                memberName = memberLabel,
                adminUid = team.adminUid,
                previousPoints = prevTotal,
                originalAutoPoints = 0.0,
                adjustedPoints = nextTotal,
                finalPoints = nextTotal,
                reason = cleanReason,
                adjustedByUid = uid,
                adjustedByName = cleanActor
            )
            adjRef.set(adj.toCreateMap()).await()

            recomputeMemberTotalPointsInternal(team.id, team.adminUid, member.uid)

            val deltaLabel = "${if (cleanDelta > 0) "+" else ""}${PointsCalculator.formatPoints(cleanDelta)}"
            teamRepository.createNotificationSafely(
                teamId = team.id,
                recipientUid = member.uid,
                adminUid = team.adminUid,
                type = "POINTS_ADJUSTED",
                title = "Leaderboard Points Adjusted",
                message = "$deltaLabel (${PointsCalculator.formatPoints(prevTotal)} → ${PointsCalculator.formatPoints(nextTotal)}). Reason: $cleanReason",
                targetType = "LEADERBOARD",
                targetId = team.id,
                actorName = cleanActor
            )

            teamRepository.logActivitySafely(
                teamId = team.id,
                adminUid = team.adminUid,
                actorUid = uid,
                actorName = cleanActor,
                actorRole = team.roleFor(uid).name,
                action = "LEADERBOARD_POINTS_ADJUSTED",
                targetType = "MEMBER",
                targetId = member.uid,
                targetTitle = memberLabel,
                details = "$deltaLabel (${PointsCalculator.formatPoints(prevTotal)} -> ${PointsCalculator.formatPoints(nextTotal)}): $cleanReason"
            )
            Result.success(prevTotal to nextTotal)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    private suspend fun computeMemberCurrentPointsInternal(
        teamId: String,
        adminUid: String,
        memberUid: String
    ): Double {
        val txDocs = db.collection("teams").document(teamId)
            .collection("point_transactions")
            .whereEqualTo("adminUid", adminUid)
            .get()
            .await()
        val txSum = txDocs.documents
            .filter { it.getString("memberUid") == memberUid }
            .sumOf { it.getDouble("finalPoints") ?: 0.0 }

        val adjDocs = runCatching {
            db.collection("teams").document(teamId)
                .collection("point_adjustments")
                .whereEqualTo("adminUid", adminUid)
                .get()
                .await()
        }.getOrNull()
        val manualSum = adjDocs?.documents
            ?.filter { doc ->
                doc.getString("memberUid") == memberUid &&
                    (doc.getString("adjustmentType") == "LEADERBOARD_MANUAL" ||
                        doc.getString("taskId") == "LEADERBOARD_MANUAL")
            }
            ?.sumOf { doc ->
                doc.getDouble("deltaPoints")
                    ?: ((doc.getDouble("adjustedPoints") ?: 0.0) - (doc.getDouble("previousPoints") ?: 0.0))
            } ?: 0.0

        return PointsCalculator.round2(max(0.0, txSum + manualSum)).coerceAtMost(1_000_000.0)
    }

    private suspend fun recomputeMemberTotalPointsInternal(
        teamId: String,
        adminUid: String,
        memberUid: String
    ) {
        val total = computeMemberCurrentPointsInternal(teamId, adminUid, memberUid)
        val memberRef = db.collection("teams").document(teamId)
            .collection("members").document(memberUid)
        val memberSnap = runCatching { memberRef.get().await() }.getOrNull()
        if (memberSnap != null && memberSnap.exists()) {
            memberRef.update(
                mapOf(
                    "totalFinalizedPoints" to total,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    fun observeComments(
        teamId: String,
        taskId: String,
        workspaceAdminUid: String,
        isPrivileged: Boolean,
        currentUid: String
    ): Flow<List<TaskComment>> = flow {
        if (teamId.isBlank() || taskId.isBlank() || currentUid.isBlank() || workspaceAdminUid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "teams/$teamId/tasks/$taskId/comments"
        val query = if (isPrivileged) {
            db.collection(path).whereEqualTo("adminUid", workspaceAdminUid)
        } else {
            db.collection(path).whereArrayContains("assigneeUids", currentUid)
        }
        query.snapshots()
            .map { snapshot ->
                snapshot.toObjects(TaskComment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedBy { it.createdAt?.seconds ?: Long.MAX_VALUE }
            }
            .catch { error ->
                val unwrapped = unwrapFirestoreError(error)
                if (auth.currentUser?.uid == currentUid) {
                    handleFirestoreError(unwrapped, OperationType.LIST, path)
                }
                throw unwrapped
            }
            .collect { emit(it) }
    }

    suspend fun addComment(
        task: TaskItem,
        authorName: String,
        authorRole: MemberRole,
        body: String,
        attachmentName: String? = null
    ): Result<Unit> {
        val path = "teams/${task.teamId}/tasks/${task.id}/comments"
        return try {
            val uid = requireUserId()
            val cleanBody = body.trim()
            require(cleanBody.length in 1..1500) { "Comment must be 1 to 1500 characters." }

            val comment = TaskComment(
                teamId = task.teamId,
                taskId = task.id,
                adminUid = task.adminUid,
                assigneeUids = task.assigneeUids,
                authorUid = uid,
                authorName = authorName.ifBlank { "Member" },
                authorRole = authorRole.name,
                body = cleanBody,
                attachmentName = attachmentName
            )
            db.collection(path).document().set(comment.toCreateMap()).await()

            val recipients = if (authorRole.isPrivileged) {
                task.assigneeUids.filter { it != uid }
            } else {
                resolveAdminRecipientUids(task, uid)
            }
            for (recipient in recipients) {
                teamRepository.createNotificationInternal(
                    teamId = task.teamId,
                    recipientUid = recipient,
                    adminUid = task.adminUid,
                    type = "FEEDBACK_ADDED",
                    title = "New Comment on ${task.title}",
                    message = "$authorName: ${cleanBody.take(140)}",
                    targetType = "TASK",
                    targetId = task.id,
                    actorName = authorName
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    fun observeAttachments(
        teamId: String,
        taskId: String,
        workspaceAdminUid: String,
        isPrivileged: Boolean,
        currentUid: String
    ): Flow<List<TaskAttachment>> = flow {
        if (teamId.isBlank() || taskId.isBlank() || currentUid.isBlank() || workspaceAdminUid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "teams/$teamId/tasks/$taskId/attachments"
        val query = if (isPrivileged) {
            db.collection(path).whereEqualTo("adminUid", workspaceAdminUid)
        } else {
            db.collection(path).whereArrayContains("assigneeUids", currentUid)
        }
        query.snapshots()
            .map { snapshot ->
                snapshot.toObjects(TaskAttachment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
            .catch { error ->
                val unwrapped = unwrapFirestoreError(error)
                if (auth.currentUser?.uid == currentUid) {
                    handleFirestoreError(unwrapped, OperationType.LIST, path)
                }
                throw unwrapped
            }
            .collect { emit(it) }
    }

    suspend fun addAttachment(
        task: TaskItem,
        uploaderName: String,
        fileName: String,
        mimeType: String,
        sizeBytes: Long,
        previewBase64: String? = null,
        submissionId: String? = null,
        localFile: File? = null,
        isReferenceDoc: Boolean = false
    ): Result<Unit> {
        val path = "teams/${task.teamId}/tasks/${task.id}/attachments"
        return try {
            val uid = requireUserId()
            require(sizeBytes <= 10_485_760L) { "Maximum file size is 10 MB." }

            var uploadedStoragePath: String? = null
            var uploadedDownloadUrl: String? = null
            if (localFile != null && localFile.exists() && localFile.length() > 0L) {
                val uploaded = FirebaseStorageHelper.uploadTaskFile(
                    teamId = task.teamId,
                    taskId = task.id,
                    fileName = fileName,
                    mimeType = mimeType,
                    localFile = localFile,
                    isReferenceDoc = isReferenceDoc
                ).getOrThrow()
                uploadedStoragePath = uploaded.storagePath
                uploadedDownloadUrl = uploaded.downloadUrl
            } else if (previewBase64?.startsWith("http://", ignoreCase = true) == true ||
                previewBase64?.startsWith("https://", ignoreCase = true) == true
            ) {
                uploadedDownloadUrl = previewBase64
            }

            val attachment = TaskAttachment(
                teamId = task.teamId,
                taskId = task.id,
                adminUid = task.adminUid,
                assigneeUids = task.assigneeUids,
                uploaderUid = uid,
                uploaderName = uploaderName.ifBlank { "Member" },
                fileName = fileName.take(200),
                mimeType = mimeType.take(120),
                sizeBytes = sizeBytes,
                previewBase64 = previewBase64?.take(450_000),
                storagePath = uploadedStoragePath,
                downloadUrl = uploadedDownloadUrl,
                isReferenceDoc = isReferenceDoc,
                submissionId = submissionId
            )
            db.collection(path).document().set(attachment.toCreateMap()).await()
            if (!isReferenceDoc) {
                val assignRef = db.collection("teams").document(task.teamId)
                    .collection("task_assignments").document("${task.id}_$uid")
                val assignSnap = runCatching { assignRef.get().await() }.getOrNull()
                if (assignSnap != null && assignSnap.exists() &&
                    assignSnap.getString("approvalStatus") != SubmissionReviewStatus.APPROVED.name
                ) {
                    val nextCount = ((assignSnap.getLong("proofCount") ?: 0L) + 1L).coerceIn(1L, 500L)
                    assignRef.update(
                        mapOf(
                            "proofStatus" to ProofStatus.UPLOADED.name,
                            "proofCount" to nextCount,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteAttachment(teamId: String, taskId: String, attachmentId: String): Result<Unit> {
        val path = "teams/$teamId/tasks/$taskId/attachments/$attachmentId"
        return try {
            val uid = requireUserId()
            val snap = runCatching { db.document(path).get().await() }.getOrNull()
            val uploaderUid = snap?.getString("uploaderUid") ?: uid
            val storagePath = snap?.getString("storagePath")
            val isRefDoc = snap?.getBoolean("isReferenceDoc") == true
            db.document(path).delete().await()
            FirebaseStorageHelper.deleteByStoragePathBestEffort(storagePath)
            if (!isRefDoc && uploaderUid == uid) {
                val assignRef = db.collection("teams").document(teamId)
                    .collection("task_assignments").document("${taskId}_$uploaderUid")
                val assignSnap = runCatching { assignRef.get().await() }.getOrNull()
                if (assignSnap != null && assignSnap.exists() &&
                    assignSnap.getString("approvalStatus") != SubmissionReviewStatus.APPROVED.name
                ) {
                    val remaining = ((assignSnap.getLong("proofCount") ?: 1L) - 1L).coerceAtLeast(0L)
                    assignRef.update(
                        mapOf(
                            "proofStatus" to if (remaining > 0L) ProofStatus.UPLOADED.name else ProofStatus.NONE.name,
                            "proofCount" to remaining,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeDailyUpdates(
        teamId: String,
        workspaceAdminUid: String,
        isPrivileged: Boolean,
        currentUid: String
    ): Flow<List<DailyUpdate>> = flow {
        if (teamId.isBlank() || currentUid.isBlank() || workspaceAdminUid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "teams/$teamId/daily_updates"
        val query = if (isPrivileged) {
            db.collection(path).whereEqualTo("adminUid", workspaceAdminUid)
        } else {
            db.collection(path).whereEqualTo("memberUid", currentUid)
        }
        query.snapshots()
            .map { snapshot ->
                snapshot.toObjects(DailyUpdate::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.date }
            }
            .catch { error ->
                val unwrapped = unwrapFirestoreError(error)
                if (auth.currentUser?.uid == currentUid) {
                    handleFirestoreError(unwrapped, OperationType.LIST, path)
                }
                throw unwrapped
            }
            .collect { emit(it) }
    }

    fun observeDailyUpdateRevisions(
        teamId: String,
        updateId: String,
        workspaceAdminUid: String,
        isPrivileged: Boolean,
        currentUid: String
    ): Flow<List<DailyUpdateRevision>> = flow {
        if (teamId.isBlank() || updateId.isBlank() || currentUid.isBlank() || workspaceAdminUid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "teams/$teamId/daily_updates/$updateId/revisions"
        val query = if (isPrivileged) {
            db.collection(path).whereEqualTo("adminUid", workspaceAdminUid)
        } else {
            db.collection(path).whereEqualTo("memberUid", currentUid)
        }
        query.snapshots()
            .map { snapshot ->
                snapshot.toObjects(DailyUpdateRevision::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.revisionNumber }
            }
            .catch { error ->
                val unwrapped = unwrapFirestoreError(error)
                if (auth.currentUser?.uid == currentUid) {
                    handleFirestoreError(unwrapped, OperationType.LIST, path)
                }
                throw unwrapped
            }
            .collect { emit(it) }
    }

    suspend fun submitOrReviseDailyUpdate(
        team: Team,
        existingUpdate: DailyUpdate?,
        memberName: String,
        date: String,
        completedToday: String,
        workInProgress: String?,
        pendingTasks: String?,
        challenges: String?,
        blockers: String?,
        tomorrowPlan: String?,
        hoursWorked: Double,
        attachmentName: String? = null,
        attachment: PreparedAttachment? = null
    ): Result<Unit> {
        val basePath = "teams/${team.id}/daily_updates"
        return try {
            val uid = requireUserId()
            val cleanCompleted = completedToday.trim()
            require(cleanCompleted.length in 1..2000) { "Completed work today is required." }

            val updateRef = if (existingUpdate != null && existingUpdate.id.isNotBlank()) {
                db.collection(basePath).document(existingUpdate.id)
            } else {
                db.collection(basePath).document()
            }
            val nextRevision = (existingUpdate?.revisionCount ?: 0L) + 1L
            val submittedAtMillis = System.currentTimeMillis()

            var uploadedAttName = attachmentName?.takeIf { it.isNotBlank() }
            var uploadedAttUrl = if (uploadedAttName != null) existingUpdate?.attachmentUrl else null
            var uploadedAttPath = if (uploadedAttName != null) existingUpdate?.attachmentStoragePath else null
            var uploadedAttMime = if (uploadedAttName != null) existingUpdate?.attachmentMimeType else null
            var uploadedAttSize = if (uploadedAttName != null) existingUpdate?.attachmentSizeBytes else null

            if (attachment != null) {
                require(attachment.sizeBytes <= 10_485_760L) { "Daily update attachment max size is 10 MB." }
                val localFile = attachment.localFile
                    ?: error("Selected attachment file could not be read.")
                val uploaded = FirebaseStorageHelper.uploadDailyUpdateAttachment(
                    teamId = team.id,
                    updateId = updateRef.id,
                    fileName = attachment.fileName,
                    mimeType = attachment.mimeType,
                    localFile = localFile
                ).getOrThrow()
                uploadedAttName = attachment.fileName.take(200)
                uploadedAttUrl = uploaded.downloadUrl.take(1200)
                uploadedAttPath = uploaded.storagePath.take(500)
                uploadedAttMime = attachment.mimeType.take(120)
                uploadedAttSize = attachment.sizeBytes.coerceIn(0L, 10_485_760L)
            }

            if (existingUpdate == null) {
                val daily = DailyUpdate(
                    teamId = team.id,
                    adminUid = team.adminUid,
                    memberUid = uid,
                    memberName = memberName.ifBlank { "Member" },
                    date = date,
                    completedToday = cleanCompleted,
                    workInProgress = workInProgress?.trim()?.takeIf { it.isNotBlank() },
                    pendingTasks = pendingTasks?.trim()?.takeIf { it.isNotBlank() },
                    challenges = challenges?.trim()?.takeIf { it.isNotBlank() },
                    blockers = blockers?.trim()?.takeIf { it.isNotBlank() },
                    tomorrowPlan = tomorrowPlan?.trim()?.takeIf { it.isNotBlank() },
                    hoursWorked = hoursWorked.coerceIn(0.0, 24.0),
                    revisionCount = 1L,
                    submittedAtMillis = submittedAtMillis,
                    approvalStatus = DailyUpdateApprovalStatus.PENDING.name,
                    attachmentName = uploadedAttName,
                    attachmentUrl = uploadedAttUrl,
                    attachmentStoragePath = uploadedAttPath,
                    attachmentMimeType = uploadedAttMime,
                    attachmentSizeBytes = uploadedAttSize
                )
                updateRef.set(daily.toCreateMap()).await()
            } else {
                check(team.allowSelfRevision) { "Daily update self-revision is disabled by workspace admin." }
                val updates = buildMap<String, Any> {
                    put("completedToday", cleanCompleted.take(2000))
                    workInProgress?.trim()?.takeIf { it.isNotBlank() }?.let { put("workInProgress", it.take(2000)) }
                        ?: put("workInProgress", FieldValue.delete())
                    pendingTasks?.trim()?.takeIf { it.isNotBlank() }?.let { put("pendingTasks", it.take(2000)) }
                        ?: put("pendingTasks", FieldValue.delete())
                    challenges?.trim()?.takeIf { it.isNotBlank() }?.let { put("challenges", it.take(1000)) }
                        ?: put("challenges", FieldValue.delete())
                    blockers?.trim()?.takeIf { it.isNotBlank() }?.let { put("blockers", it.take(1000)) }
                        ?: put("blockers", FieldValue.delete())
                    tomorrowPlan?.trim()?.takeIf { it.isNotBlank() }?.let { put("tomorrowPlan", it.take(1500)) }
                        ?: put("tomorrowPlan", FieldValue.delete())
                    put("hoursWorked", hoursWorked.coerceIn(0.0, 24.0))
                    put("revisionCount", nextRevision)
                    put("submittedAtMillis", submittedAtMillis)
                    put("approvalStatus", DailyUpdateApprovalStatus.PENDING.name)
                    put("reviewedByUid", FieldValue.delete())
                    put("reviewedByName", FieldValue.delete())
                    put("reviewedAtMillis", FieldValue.delete())
                    put("reviewFeedback", FieldValue.delete())
                    uploadedAttName?.takeIf { it.isNotBlank() }?.let { put("attachmentName", it.take(200)) }
                        ?: put("attachmentName", FieldValue.delete())
                    uploadedAttUrl?.takeIf { it.isNotBlank() }?.let { put("attachmentUrl", it.take(1200)) }
                        ?: put("attachmentUrl", FieldValue.delete())
                    uploadedAttPath?.takeIf { it.isNotBlank() }?.let { put("attachmentStoragePath", it.take(500)) }
                        ?: put("attachmentStoragePath", FieldValue.delete())
                    uploadedAttMime?.takeIf { it.isNotBlank() }?.let { put("attachmentMimeType", it.take(120)) }
                        ?: put("attachmentMimeType", FieldValue.delete())
                    uploadedAttSize?.let { put("attachmentSizeBytes", it.coerceIn(0L, 10_485_760L)) }
                        ?: put("attachmentSizeBytes", FieldValue.delete())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                updateRef.update(updates).await()
            }

            // Record immutable historical revision
            val revPayload = buildMap<String, Any> {
                put("teamId", team.id)
                put("updateId", updateRef.id)
                put("adminUid", team.adminUid)
                put("memberUid", uid)
                put("revisionNumber", nextRevision)
                put("completedToday", cleanCompleted.take(2000))
                workInProgress?.trim()?.takeIf { it.isNotBlank() }?.let { put("workInProgress", it.take(2000)) }
                pendingTasks?.trim()?.takeIf { it.isNotBlank() }?.let { put("pendingTasks", it.take(2000)) }
                challenges?.trim()?.takeIf { it.isNotBlank() }?.let { put("challenges", it.take(1000)) }
                blockers?.trim()?.takeIf { it.isNotBlank() }?.let { put("blockers", it.take(1000)) }
                tomorrowPlan?.trim()?.takeIf { it.isNotBlank() }?.let { put("tomorrowPlan", it.take(1500)) }
                put("hoursWorked", hoursWorked.coerceIn(0.0, 24.0))
                put("createdAt", FieldValue.serverTimestamp())
            }
            updateRef.collection("revisions").document().set(revPayload).await()

            teamRepository.logActivityInternal(
                teamId = team.id,
                adminUid = team.adminUid,
                actorUid = uid,
                actorName = memberName,
                actorRole = team.roleFor(uid).name,
                action = if (existingUpdate == null) "DAILY_UPDATE_SUBMITTED" else "DAILY_UPDATE_REVISED",
                targetType = "DAILY_UPDATE",
                targetId = updateRef.id,
                targetTitle = "Daily Update ($date)",
                details = "Logged ${hoursWorked}h (Revision #$nextRevision)"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, basePath)
            Result.failure(e)
        }
    }

    suspend fun reviewDailyUpdate(
        team: Team,
        update: DailyUpdate,
        decision: DailyUpdateApprovalStatus,
        feedback: String,
        reviewerName: String
    ): Result<Unit> {
        val path = "teams/${team.id}/daily_updates/${update.id}"
        return try {
            val uid = requireUserId()
            check(team.isPrivileged(uid)) { "Only workspace Owner or Admin can review daily updates." }
            require(decision == DailyUpdateApprovalStatus.APPROVED || decision == DailyUpdateApprovalStatus.REJECTED) {
                "Select Approve or Request Revision."
            }
            val cleanFeedback = feedback.trim()
            if (decision == DailyUpdateApprovalStatus.REJECTED) {
                require(cleanFeedback.length >= 2) {
                    "Please provide feedback explaining why revision is needed (min 2 chars)."
                }
            }
            val cleanReviewer = reviewerName.trim().ifBlank { "Admin" }.take(80)
            val nowMillis = System.currentTimeMillis()
            val reviewPayload = buildMap<String, Any> {
                put("approvalStatus", decision.name)
                if (cleanFeedback.isNotBlank()) {
                    put("reviewFeedback", cleanFeedback.take(1000))
                } else {
                    put("reviewFeedback", FieldValue.delete())
                }
                put("reviewedByUid", uid)
                put("reviewedByName", cleanReviewer)
                put("reviewedAtMillis", nowMillis)
                put("updatedAt", FieldValue.serverTimestamp())
            }
            db.document(path).update(reviewPayload).await()

            if (update.memberUid != uid) {
                val notifType = if (decision == DailyUpdateApprovalStatus.APPROVED) {
                    "DAILY_UPDATE_APPROVED"
                } else {
                    "DAILY_UPDATE_REJECTED"
                }
                val notifTitle = if (decision == DailyUpdateApprovalStatus.APPROVED) {
                    "Daily Update Approved (${update.date})"
                } else {
                    "Daily Update Needs Revision (${update.date})"
                }
                val notifMessage = cleanFeedback.ifBlank {
                    "Your daily update for ${update.date} was marked ${decision.label}."
                }.take(300)
                teamRepository.createNotificationSafely(
                    teamId = team.id,
                    recipientUid = update.memberUid,
                    adminUid = team.adminUid,
                    type = notifType,
                    title = notifTitle,
                    message = notifMessage,
                    targetType = "DAILY_UPDATE",
                    targetId = update.id,
                    actorName = cleanReviewer
                )
            }

            teamRepository.logActivitySafely(
                teamId = team.id,
                adminUid = team.adminUid,
                actorUid = uid,
                actorName = cleanReviewer,
                actorRole = team.roleFor(uid).name,
                action = "DAILY_UPDATE_REVIEWED",
                targetType = "DAILY_UPDATE",
                targetId = update.id,
                targetTitle = "${update.memberName} • ${update.date}",
                details = "Marked ${decision.label}${if (cleanFeedback.isNotBlank()) ": ${cleanFeedback.take(160)}" else ""}"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeApprovalHistory(
        teamId: String,
        workspaceAdminUid: String,
        isPrivileged: Boolean,
        currentUid: String
    ): Flow<List<ApprovalHistory>> = flow {
        if (teamId.isBlank() || currentUid.isBlank() || workspaceAdminUid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "teams/$teamId/approval_history"
        val query = if (isPrivileged) {
            db.collection(path).whereEqualTo("adminUid", workspaceAdminUid)
        } else {
            db.collection(path).whereEqualTo("memberUid", currentUid)
        }
        query.snapshots()
            .map { snapshot ->
                snapshot.toObjects(ApprovalHistory::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
            .catch { error ->
                val unwrapped = unwrapFirestoreError(error)
                if (auth.currentUser?.uid == currentUid) {
                    handleFirestoreError(unwrapped, OperationType.LIST, path)
                }
                throw unwrapped
            }
            .collect { emit(it) }
    }

    fun observeTeamTaskAssignments(
        teamId: String,
        workspaceAdminUid: String,
        isPrivileged: Boolean,
        currentUid: String
    ): Flow<List<TaskAssignment>> = flow {
        if (teamId.isBlank() || currentUid.isBlank() || workspaceAdminUid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "teams/$teamId/task_assignments"
        val query = if (isPrivileged) {
            db.collection(path).whereEqualTo("adminUid", workspaceAdminUid)
        } else {
            db.collection(path).whereEqualTo("memberUid", currentUid)
        }
        query.snapshots()
            .map { snapshot ->
                snapshot.toObjects(TaskAssignment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L }
            }
            .catch { error ->
                val unwrapped = unwrapFirestoreError(error)
                if (auth.currentUser?.uid == currentUid) {
                    handleFirestoreError(unwrapped, OperationType.LIST, path)
                }
                throw unwrapped
            }
            .collect { emit(it) }
    }

    fun observePointTransactions(
        teamId: String,
        workspaceAdminUid: String,
        isPrivileged: Boolean,
        currentUid: String
    ): Flow<List<PointTransaction>> = flow {
        if (teamId.isBlank() || currentUid.isBlank() || workspaceAdminUid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "teams/$teamId/point_transactions"
        val query = if (isPrivileged) {
            db.collection(path).whereEqualTo("adminUid", workspaceAdminUid)
        } else {
            db.collection(path).whereArrayContains("memberUids", currentUid)
        }
        query.snapshots()
            .map { snapshot ->
                snapshot.toObjects(PointTransaction::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.awardedAtMillis }
            }
            .catch { error ->
                val unwrapped = unwrapFirestoreError(error)
                if (auth.currentUser?.uid == currentUid) {
                    handleFirestoreError(unwrapped, OperationType.LIST, path)
                }
                throw unwrapped
            }
            .collect { emit(it) }
    }

    fun observePointAdjustments(
        teamId: String,
        workspaceAdminUid: String,
        isPrivileged: Boolean,
        currentUid: String
    ): Flow<List<PointAdjustment>> = flow {
        if (teamId.isBlank() || currentUid.isBlank() || workspaceAdminUid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "teams/$teamId/point_adjustments"
        val query = if (isPrivileged) {
            db.collection(path).whereEqualTo("adminUid", workspaceAdminUid)
        } else {
            db.collection(path).whereEqualTo("memberUid", currentUid)
        }
        query.snapshots()
            .map { snapshot ->
                snapshot.toObjects(PointAdjustment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
            .catch { error ->
                val unwrapped = unwrapFirestoreError(error)
                if (auth.currentUser?.uid == currentUid) {
                    handleFirestoreError(unwrapped, OperationType.LIST, path)
                }
                throw unwrapped
            }
            .collect { emit(it) }
    }

    suspend fun uploadVoiceMemoAttachment(
        task: TaskItem,
        localAudioUri: Uri,
        uploaderName: String,
        fileName: String = "voice_memo_${System.currentTimeMillis()}.3gp"
    ): Result<String> {
        return try {
            val ctx = appContext ?: error("Application context required.")
            val audioSizeBytes = runCatching {
                if (localAudioUri.scheme == "file" && !localAudioUri.path.isNullOrBlank()) {
                    java.io.File(localAudioUri.path!!).length()
                } else {
                    ctx.contentResolver.openAssetFileDescriptor(localAudioUri, "r")?.use { it.length } ?: 0L
                }
            }.getOrDefault(0L).coerceIn(0L, 10_485_760L)

            val downloadUrl = FirebaseStorageHelper.uploadTaskVoiceMemo(
                context = ctx,
                teamId = task.teamId,
                taskId = task.id,
                localAudioUri = localAudioUri,
                fileName = fileName
            ).getOrThrow()

            addAttachment(
                task = task,
                uploaderName = uploaderName,
                fileName = fileName,
                mimeType = "audio/3gpp",
                sizeBytes = audioSizeBytes,
                previewBase64 = downloadUrl
            ).map { downloadUrl }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------
    // AUTOMATED SCHEDULED TASK ASSIGNMENT SYSTEM
    // -------------------------------------------------------------

    fun observeScheduledTasks(teamId: String): Flow<List<ScheduledTaskItem>> {
        if (teamId.isBlank()) return flow { emit(emptyList()) }
        val path = "teams/$teamId/scheduled_tasks"
        return db.collection("teams").document(teamId)
            .collection("scheduled_tasks")
            .orderBy("scheduledPublishAtMillis")
            .snapshots()
            .map { snapshot ->
                snapshot.documents.mapNotNull { doc ->
                    runCatching { doc.toObject(ScheduledTaskItem::class.java)?.copy(id = doc.id) }.getOrNull()
                }
            }
            .catch { e ->
                handleFirestoreError(e, OperationType.LIST, path)
                emit(emptyList())
            }
    }

    suspend fun createScheduledTask(scheduledTask: ScheduledTaskItem): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("User not authenticated"))
        return try {
            val schedRef = db.collection("teams").document(scheduledTask.teamId)
                .collection("scheduled_tasks").document()
            val docId = schedRef.id
            val safeCreatorName = scheduledTask.createdByName.trim().ifBlank { "Admin" }.take(80)
            schedRef.set(scheduledTask.copy(id = docId, createdByUid = uid, createdByName = safeCreatorName).toCreateMap()).await()

            teamRepository.logActivitySafely(
                teamId = scheduledTask.teamId,
                adminUid = scheduledTask.adminUid,
                actorUid = uid,
                actorName = safeCreatorName,
                actorRole = "ADMIN",
                action = "TASK_SCHEDULED",
                targetType = "SCHEDULED_TASK",
                targetId = docId,
                targetTitle = scheduledTask.title,
                details = "Task scheduled for ${scheduledTask.scheduledPublishDate} ${scheduledTask.scheduledPublishTime} (${scheduledTask.targetMode.label})"
            )
            Result.success(docId)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun rescheduleTask(
        teamId: String,
        scheduleId: String,
        newDate: String,
        newTime: String,
        newMillis: Long
    ): Result<Unit> {
        return try {
            db.collection("teams").document(teamId)
                .collection("scheduled_tasks").document(scheduleId)
                .update(
                    mapOf(
                        "scheduledPublishDate" to newDate,
                        "scheduledPublishTime" to newTime,
                        "scheduledPublishAtMillis" to newMillis,
                        "status" to ScheduleStatus.PENDING.name,
                        "failureReason" to "",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun cancelScheduledTask(
        teamId: String,
        scheduleId: String,
        taskTitle: String? = null
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("User not authenticated"))
        return try {
            db.collection("teams").document(teamId)
                .collection("scheduled_tasks").document(scheduleId)
                .update(
                    mapOf(
                        "status" to ScheduleStatus.CANCELLED.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()

            if (!taskTitle.isNullOrBlank()) {
                val teamDoc = db.collection("teams").document(teamId).get().await()
                val adminUid = teamDoc.getString("adminUid") ?: uid
                teamRepository.logActivityInternal(
                    teamId = teamId,
                    adminUid = adminUid,
                    actorUid = uid,
                    actorName = "Admin",
                    actorRole = "ADMIN",
                    action = "TASK_SCHEDULE_CANCELLED",
                    targetType = "SCHEDULED_TASK",
                    targetId = scheduleId,
                    targetTitle = taskTitle,
                    details = "Scheduled task \"$taskTitle\" was cancelled"
                )
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteScheduledTask(
        teamId: String,
        scheduleId: String
    ): Result<Unit> {
        return try {
            db.collection("teams").document(teamId)
                .collection("scheduled_tasks").document(scheduleId)
                .delete().await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun publishScheduledTaskNow(
        teamId: String,
        scheduleId: String
    ): Result<String> {
        return try {
            val uid = requireUserId()
            val team = resolveTeam(teamId, null)
            check(team.isPrivileged(uid)) { "Only workspace Owner or Admin can publish scheduled tasks." }

            val schedRef = db.collection("teams").document(teamId)
                .collection("scheduled_tasks").document(scheduleId)
            val schedDoc = schedRef.get().await()
            val sched = schedDoc.toObject(ScheduledTaskItem::class.java)?.copy(id = schedDoc.id)
                ?: return Result.failure(IllegalStateException("Scheduled task not found"))

            if (sched.status == ScheduleStatus.PUBLISHED) {
                return Result.success(sched.publishedTaskId.ifBlank { sched.id })
            }
            if (sched.status != ScheduleStatus.PENDING) {
                return Result.failure(IllegalStateException("Scheduled task status is ${sched.status.name}"))
            }

            val membersSnap = db.collection("teams").document(teamId)
                .collection("members").get().await()
            val allMembers = membersSnap.documents.mapNotNull { it.toObject(TeamMember::class.java) }
                .filter { it.accountStatus == AccountStatus.ACTIVE.name && it.parsedRole == MemberRole.MEMBER }

            val targetMembers = when (sched.targetMode) {
                ScheduleTargetMode.ALL -> allMembers
                ScheduleTargetMode.INDIVIDUAL -> {
                    val uids = sched.targetMemberUids.toSet()
                    allMembers.filter { it.uid in uids }
                }
                ScheduleTargetMode.DEPARTMENT -> {
                    val depts = sched.targetDepartments.map { it.uppercase() }.toSet()
                    allMembers.filter { m ->
                        val bioText = "${m.jobTitle.orEmpty()} ${m.bio.orEmpty()} ${m.skills.joinToString(" ")}".uppercase()
                        depts.any { bioText.contains(it) }
                    }
                }
                ScheduleTargetMode.ACADEMIC_YEAR -> {
                    val years = sched.targetAcademicYears.map { it.uppercase() }.toSet()
                    allMembers.filter { m ->
                        val bioText = "${m.jobTitle.orEmpty()} ${m.bio.orEmpty()} ${m.skills.joinToString(" ")}".uppercase()
                        years.any { bioText.contains(it) }
                    }
                }
                ScheduleTargetMode.SECTION -> {
                    val secs = sched.targetSections.map { it.uppercase() }.toSet()
                    allMembers.filter { m ->
                        val bioText = "${m.jobTitle.orEmpty()} ${m.bio.orEmpty()} ${m.skills.joinToString(" ")}".uppercase()
                        secs.any { bioText.contains(it) }
                    }
                }
            }.take(100)

            if (targetMembers.isEmpty()) {
                val failMsg = "No eligible active members found matching target criteria."
                schedRef.update(
                    mapOf(
                        "status" to ScheduleStatus.FAILED.name,
                        "failureReason" to failMsg,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                return Result.failure(IllegalStateException(failMsg))
            }

            val nowMillis = System.currentTimeMillis()
            val dates = computeScheduledPublishDates(
                nowMillis = nowMillis,
                dueDurationHours = sched.dueDurationHours,
                dueDate = sched.dueDate,
                dueTime = sched.dueTime
            )

            val taskRef = db.collection("teams").document(teamId).collection("tasks").document()
            val taskId = taskRef.id
            val safeTitle = sched.title.trim().take(120).ifBlank { "Scheduled Task" }
            val safeCreatorName = sched.createdByName.trim().ifBlank { "Admin" }.take(80)
            val safeCategory = sched.category.trim().take(50).ifBlank { "General" }
            val assigneeUids = targetMembers.map { it.uid }
            val assigneeNames = targetMembers.map { it.displayName.trim().take(80).ifBlank { "Member" } }

            val publishedTaskId = db.runTransaction { transaction ->
                val freshSchedSnap = transaction.get(schedRef)
                if (!freshSchedSnap.exists()) {
                    throw IllegalStateException("Scheduled task not found")
                }
                val currentStatus = freshSchedSnap.getString("status")
                if (currentStatus == ScheduleStatus.PUBLISHED.name) {
                    return@runTransaction freshSchedSnap.getString("publishedTaskId").orEmpty().ifBlank { scheduleId }
                }
                if (currentStatus != ScheduleStatus.PENDING.name) {
                    throw IllegalStateException("Scheduled task status is $currentStatus")
                }

                val taskPayload = mutableMapOf<String, Any>(
                    "teamId" to teamId,
                    "adminUid" to sched.adminUid,
                    "title" to safeTitle,
                    "description" to sched.description.trim().take(2000),
                    "descriptionImageUrls" to emptyList<String>(),
                    "instructions" to sched.instructions.trim().take(2000),
                    "category" to safeCategory,
                    "tags" to sched.tags.take(10),
                    "priority" to sched.priority.name,
                    "manualPriority" to sched.priority.name,
                    "status" to TaskStatus.ASSIGNED.name,
                    "assigneeUids" to assigneeUids,
                    "assigneeNames" to assigneeNames,
                    "createdByUid" to uid,
                    "createdByName" to safeCreatorName,
                    "startDate" to dates.startDate,
                    "startTime" to IstTime.istTimeString(nowMillis),
                    "dueDate" to dates.dueDate.take(20),
                    "dueTime" to dates.dueTime.take(12),
                    "estimatedHours" to sched.estimatedHours.coerceIn(0.0, 500.0),
                    "loggedHours" to 0.0,
                    "progressPercent" to 0,
                    "assignedAtMillis" to nowMillis,
                    "deadlineAtMillis" to dates.deadlineMillis,
                    "accessWindowExpiresAtMillis" to if (sched.estimatedHours > 0.0) {
                        nowMillis + (sched.estimatedHours * 3_600_000.0).roundToLong()
                    } else 0L,
                    "maxPoints" to sched.maxPoints.coerceIn(0.0, 10000.0),
                    "archived" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                transaction.set(taskRef, taskPayload)

                targetMembers.forEach { member ->
                    val assignRef = db.collection("teams").document(teamId)
                        .collection("task_assignments").document("${taskId}_${member.uid}")
                    val assignMap = mutableMapOf<String, Any>(
                        "teamId" to teamId,
                        "taskId" to taskId,
                        "taskTitle" to safeTitle.take(140),
                        "adminUid" to sched.adminUid,
                        "memberUid" to member.uid,
                        "memberName" to member.displayName.trim().take(80).ifBlank { "Member" },
                        "assignmentStatus" to AssignmentStatus.ASSIGNED.name,
                        "workStatus" to AssignmentWorkStatus.NOT_STARTED.name,
                        "progressPercent" to 0,
                        "loggedHours" to 0.0,
                        "submissionStatus" to AssignmentSubmissionStatus.NOT_SUBMITTED.name,
                        "submissionCount" to 0,
                        "assignedAtMillis" to nowMillis,
                        "deadlineAtMillis" to dates.deadlineMillis,
                        "maxPoints" to sched.maxPoints.coerceIn(0.0, 10000.0),
                        "autoPoints" to 0.0,
                        "finalPoints" to 0.0,
                        "approvalStatus" to "NOT_SUBMITTED",
                        "proofStatus" to ProofStatus.NONE.name,
                        "proofCount" to 0,
                        "seen" to false,
                        "seenAtMillis" to 0L,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (member.email.isNotBlank()) {
                        assignMap["memberEmail"] = member.email.take(160)
                    }
                    transaction.set(assignRef, assignMap)

                    val notifRef = db.collection("teams").document(teamId)
                        .collection("notifications").document()
                    transaction.set(
                        notifRef,
                        mapOf(
                            "teamId" to teamId,
                            "recipientUid" to member.uid,
                            "adminUid" to sched.adminUid,
                            "type" to "TASK_ASSIGNED",
                            "title" to "New Task Assigned: $safeTitle".take(120),
                            "message" to "You have been assigned to \"$safeTitle\". Deadline: ${dates.dueDate} ${dates.dueTime} IST.".take(500),
                            "targetType" to "TASK",
                            "targetId" to taskId,
                            "read" to false,
                            "actorName" to safeCreatorName,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                transaction.update(
                    schedRef,
                    mapOf(
                        "status" to ScheduleStatus.PUBLISHED.name,
                        "publishedTaskId" to taskId,
                        "publishedAtMillis" to nowMillis,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                taskId
            }.await()

            Result.success(publishedTaskId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun checkAndSendAdminRemindersForDueScheduledTasks(
        teamId: String,
        scheduledTasks: List<ScheduledTaskItem>,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        val uid = auth.currentUser?.uid ?: return
        if (teamId.isBlank() || scheduledTasks.isEmpty()) return
        val dueTasks = filterDuePendingScheduledTasks(scheduledTasks, nowMillis)
        if (dueTasks.isEmpty()) return

        for (task in dueTasks) {
            val schedRef = db.collection("teams").document(teamId)
                .collection("scheduled_tasks").document(task.id)
            val reminderRef = schedRef.collection("reminded_admins").document(uid)
            val notifRef = db.collection("teams").document(teamId)
                .collection("notifications").document()
            runCatching {
                db.runTransaction { transaction ->
                    val reminderSnap = transaction.get(reminderRef)
                    if (reminderSnap.exists()) return@runTransaction null
                    val schedSnap = transaction.get(schedRef)
                    if (!schedSnap.exists()) return@runTransaction null
                    if (schedSnap.getString("status") != ScheduleStatus.PENDING.name) return@runTransaction null

                    val title = (schedSnap.getString("title") ?: task.title).trim().ifBlank { "Scheduled Task" }
                    val adminUid = schedSnap.getString("adminUid") ?: task.adminUid.ifBlank { uid }

                    transaction.set(
                        reminderRef,
                        mapOf(
                            "teamId" to teamId,
                            "scheduleId" to task.id,
                            "adminUid" to uid,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                    transaction.set(
                        notifRef,
                        mapOf(
                            "teamId" to teamId,
                            "recipientUid" to uid,
                            "adminUid" to adminUid,
                            "type" to "TASK_REMINDER",
                            "title" to "Scheduled Task Reminder",
                            "message" to "Scheduled task \"${title.take(120)}\" is due for manual publication.".take(500),
                            "targetType" to "SCHEDULED_TASK",
                            "targetId" to task.id,
                            "read" to false,
                            "actorName" to "System",
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    null
                }.await()
            }
        }
    }

    suspend fun fetchWorkspaceWorkPreviews(
        teams: List<Team>,
        currentUid: String
    ): Result<List<WorkPreviewItem>> {
        if (currentUid.isBlank() || teams.isEmpty()) return Result.success(emptyList())
        return try {
            val results = mutableListOf<WorkPreviewItem>()
            for (team in teams) {
                val isPrivileged = team.isPrivileged(currentUid)
                if (!isPrivileged && currentUid !in team.memberUids) continue

                val membersSnap = runCatching {
                    db.collection("teams").document(team.id).collection("members").get().await()
                }.getOrNull()
                val memberPhotoMap = membersSnap
                    ?.toObjects(TeamMember::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?.associate { it.uid to it.photoUrl }
                    .orEmpty()

                val assignmentsQuery = if (isPrivileged) {
                    db.collection("teams").document(team.id).collection("task_assignments")
                        .whereEqualTo("adminUid", team.adminUid)
                } else {
                    db.collection("teams").document(team.id).collection("task_assignments")
                        .whereEqualTo("memberUid", currentUid)
                }
                val assignmentPointsMap = runCatching { assignmentsQuery.get().await() }
                    .getOrNull()
                    ?.toObjects(TaskAssignment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?.associate { "${it.taskId}_${it.memberUid}" to it.finalPoints }
                    .orEmpty()

                val tasksQuery = if (isPrivileged) {
                    db.collection("teams").document(team.id).collection("tasks")
                        .whereEqualTo("adminUid", team.adminUid)
                } else {
                    db.collection("teams").document(team.id).collection("tasks")
                        .whereArrayContains("assigneeUids", currentUid)
                }
                val tasks = runCatching { tasksQuery.get().await() }
                    .getOrNull()
                    ?.toObjects(TaskItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?.filter { !it.archived }
                    .orEmpty()

                for (task in tasks) {
                    val subs = fetchSubmissionsForTask(
                        teamId = team.id,
                        taskId = task.id,
                        workspaceAdminUid = team.adminUid,
                        isPrivileged = isPrivileged,
                        currentUid = currentUid
                    ).let { list ->
                        if (isPrivileged) list else list.filter { it.memberUid == currentUid }
                    }
                    if (subs.isEmpty()) continue

                    val attPath = "teams/${team.id}/tasks/${task.id}/attachments"
                    val attQuery = if (isPrivileged) {
                        db.collection(attPath).whereEqualTo("adminUid", team.adminUid)
                    } else {
                        db.collection(attPath).whereArrayContains("assigneeUids", currentUid)
                    }
                    val allAttachments = runCatching { attQuery.get().await() }
                        .getOrNull()
                        ?.toObjects(TaskAttachment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?.filter { !it.isReferenceDoc }
                        .orEmpty()

                    for (sub in subs) {
                        val subAttachments = allAttachments.filter { att ->
                            att.submissionId == sub.id ||
                                (att.submissionId.isNullOrBlank() && att.uploaderUid == sub.memberUid && !att.isReferenceDoc)
                        }
                        val subMillis = if (sub.submittedAtMillis > 0L) {
                            sub.submittedAtMillis
                        } else {
                            sub.createdAt?.toDate()?.time ?: 0L
                        }
                        val finalPts = assignmentPointsMap["${task.id}_${sub.memberUid}"]
                            ?: if (sub.parsedReviewStatus == SubmissionReviewStatus.APPROVED) sub.autoCalculatedPoints else 0.0

                        results.add(
                            WorkPreviewItem(
                                id = "${team.id}_${task.id}_${sub.id}",
                                teamId = team.id,
                                teamName = team.name,
                                workspaceType = team.parsedWorkspaceType,
                                taskId = task.id,
                                taskTitle = task.title,
                                submissionId = sub.id,
                                memberUid = sub.memberUid,
                                memberName = sub.memberName,
                                memberPhotoUrl = memberPhotoMap[sub.memberUid],
                                submittedAtMillis = subMillis,
                                reviewStatus = sub.parsedReviewStatus,
                                workCompleted = sub.workCompleted,
                                explanation = sub.explanation,
                                challenges = sub.challenges,
                                blockers = sub.blockers,
                                nextAction = sub.nextAction,
                                progressPercent = sub.progressPercent,
                                hoursSpent = sub.hoursSpent,
                                revisionNumber = sub.revisionNumber,
                                reviewFeedback = sub.reviewFeedback,
                                attachments = subAttachments,
                                finalPoints = finalPts
                            )
                        )
                    }
                }
            }
            Result.success(results.sortedByDescending { it.submittedAtMillis })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}

internal data class ScheduledPublishDates(
    val deadlineMillis: Long,
    val startDate: String,
    val dueDate: String,
    val dueTime: String
)

internal fun filterDuePendingScheduledTasks(
    scheduledTasks: List<ScheduledTaskItem>,
    nowMillis: Long
): List<ScheduledTaskItem> =
    scheduledTasks.filter { it.status == ScheduleStatus.PENDING && it.scheduledPublishAtMillis <= nowMillis }

internal fun computeScheduledPublishDates(
    nowMillis: Long,
    dueDurationHours: Double?,
    dueDate: String,
    dueTime: String
): ScheduledPublishDates {
    val cleanDueDate = dueDate.trim()
    val cleanDueTime = dueTime.trim()
    val hasDuration = dueDurationHours != null && dueDurationHours > 0.0
    val explicitDeadline = if (!hasDuration && cleanDueDate.isNotBlank()) {
        runCatching {
            IstTime.parseIstDateTimeToMillis(cleanDueDate, cleanDueTime.ifBlank { "18:00" })
        }.getOrNull()
    } else {
        null
    }
    val effectiveHours = dueDurationHours?.takeIf { it > 0.0 } ?: 24.0
    val deadlineMillis = explicitDeadline ?: (nowMillis + (effectiveHours * 3_600_000.0).toLong())
    val sdfDate = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).apply {
        timeZone = IstTime.timeZone
    }
    val sdfTime = java.text.SimpleDateFormat("HH:mm", java.util.Locale.US).apply {
        timeZone = IstTime.timeZone
    }
    return ScheduledPublishDates(
        deadlineMillis = deadlineMillis,
        startDate = sdfDate.format(java.util.Date(nowMillis)),
        dueDate = cleanDueDate.ifBlank { sdfDate.format(java.util.Date(deadlineMillis)) },
        dueTime = cleanDueTime.ifBlank { sdfTime.format(java.util.Date(deadlineMillis)) }
    )
}


