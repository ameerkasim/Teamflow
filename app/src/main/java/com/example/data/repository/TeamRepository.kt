package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.firebase.unwrapFirestoreError
import com.example.data.model.AccountStatus
import com.example.data.model.ActivityLog
import com.example.data.model.Announcement
import com.example.data.model.AnnouncementPriority
import com.example.data.model.MemberRole
import com.example.data.model.ReportType
import com.example.data.model.Team
import com.example.data.model.TeamInvitation
import com.example.data.model.TeamMember
import com.example.data.model.TeamNotification
import com.example.data.model.TeamReport
import com.example.data.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class TeamRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    fun observeUserProfile(uid: String): Flow<UserProfile?> = flow {
        if (uid.isBlank()) {
            emit(null)
            return@flow
        }
        val path = "users/$uid"
        db.collection("users").document(uid)
            .snapshots()
            .map { snapshot ->
                snapshot.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                val unwrapped = unwrapFirestoreError(error)
                if (auth.currentUser?.uid == uid) {
                    handleFirestoreError(unwrapped, OperationType.GET, path)
                }
                throw unwrapped
            }
            .collect { emit(it) }
    }

    suspend fun ensureUserProfile(user: FirebaseUser): Result<Unit> {
        val path = "users/${user.uid}"
        return try {
            val uid = requireUserId()
            check(uid == user.uid) { "Authenticated user mismatch." }
            val docRef = db.collection("users").document(uid)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                val displayName = (user.displayName?.takeIf { it.isNotBlank() }
                    ?: user.email?.substringBefore("@")
                    ?: "TeamFlow User").take(80)
                val email = (user.email ?: "user@teamflow.app").trim().lowercase().take(160)
                val profile = UserProfile(
                    userId = uid,
                    displayName = displayName,
                    email = email,
                    photoUrl = user.photoUrl?.toString(),
                    timezone = "Asia/Kolkata",
                    notificationsEnabled = true
                )
                docRef.set(profile.toCreateMap()).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateUserProfile(
        uid: String,
        displayName: String,
        phone: String?,
        jobTitle: String?,
        bio: String?,
        skills: List<String>,
        notificationsEnabled: Boolean,
        activeTeamId: String? = null
    ): Result<Unit> {
        val path = "users/$uid"
        return try {
            val currentUid = requireUserId()
            check(currentUid == uid) { "Cannot edit another user's profile." }
            val cleanName = displayName.trim()
            require(cleanName.length in 1..80) { "Name must be 1 to 80 characters." }

            val updates = buildMap<String, Any> {
                put("displayName", cleanName)
                put("notificationsEnabled", notificationsEnabled)
                put("updatedAt", FieldValue.serverTimestamp())
                phone?.trim()?.takeIf { it.isNotBlank() }?.let { put("phone", it.take(40)) }
                jobTitle?.trim()?.takeIf { it.isNotBlank() }?.let { put("jobTitle", it.take(80)) }
                bio?.trim()?.takeIf { it.isNotBlank() }?.let { put("bio", it.take(400)) }
                if (skills.isNotEmpty()) put("skills", skills.map { it.trim() }.filter { it.isNotBlank() }.take(15))
                activeTeamId?.takeIf { it.isNotBlank() }?.let { put("activeTeamId", it) }
            }
            db.collection("users").document(uid).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeUserTeams(uid: String): Flow<List<Team>> = flow {
        if (uid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "teams"
        db.collection(path)
            .whereArrayContains("memberUids", uid)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(Team::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedBy { it.name.lowercase() }
            }
            .catch { error ->
                val unwrapped = unwrapFirestoreError(error)
                if (auth.currentUser?.uid == uid) {
                    handleFirestoreError(unwrapped, OperationType.LIST, path)
                }
                throw unwrapped
            }
            .collect { emit(it) }
    }

    fun observePendingInviteTeams(email: String, uid: String): Flow<List<Team>> = flow {
        val normalized = email.trim().lowercase()
        if (uid.isBlank() || normalized.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "teams"
        db.collection(path)
            .whereArrayContains("memberEmails", normalized)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(Team::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .filter { uid !in it.memberUids }
            }
            .catch { error ->
                val unwrapped = unwrapFirestoreError(error)
                if (auth.currentUser?.uid == uid) {
                    handleFirestoreError(unwrapped, OperationType.LIST, path)
                }
                throw unwrapped
            }
            .collect { emit(it) }
    }

    suspend fun createWorkspace(
        name: String,
        description: String?,
        weeklyTargetHours: Long,
        creatorName: String,
        creatorEmail: String,
        creatorPhotoUrl: String?
    ): Result<String> {
        var path = "teams"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim()
            require(cleanName.length in 2..80) { "Workspace name must be 2 to 80 characters." }
            val normalizedEmail = creatorEmail.trim().lowercase().ifBlank { "admin@teamflow.app" }

            val teamRef = db.collection("teams").document()
            val teamId = teamRef.id
            path = teamRef.path

            val team = Team(
                name = cleanName,
                description = description?.trim()?.takeIf { it.isNotBlank() },
                timezone = "Asia/Kolkata",
                adminUid = uid,
                adminEmail = normalizedEmail,
                memberUids = listOf(uid),
                memberEmails = listOf(normalizedEmail),
                weeklyTargetHours = weeklyTargetHours.coerceIn(1L, 168L),
                allowSelfRevision = true
            )
            teamRef.set(team.toCreateMap()).await()

            val member = TeamMember(
                teamId = teamId,
                uid = uid,
                adminUid = uid,
                email = normalizedEmail,
                displayName = creatorName.trim().ifBlank { "Team Leader" }.take(80),
                photoUrl = creatorPhotoUrl,
                role = MemberRole.ADMIN.name,
                accountStatus = AccountStatus.ACTIVE.name,
                jobTitle = "Team Leader"
            )
            db.collection("teams").document(teamId)
                .collection("members").document(uid)
                .set(member.toCreateMap())
                .await()

            logActivityInternal(
                teamId = teamId,
                adminUid = uid,
                actorUid = uid,
                actorName = member.displayName,
                actorRole = MemberRole.ADMIN.name,
                action = "WORKSPACE_CREATED",
                targetType = "TEAM",
                targetId = teamId,
                targetTitle = cleanName,
                details = "Created TeamFlow workspace $cleanName"
            )

            db.collection("users").document(uid).update(
                mapOf(
                    "activeTeamId" to teamId,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            Result.success(teamId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun acceptTeamInvitation(
        team: Team,
        userName: String,
        userEmail: String,
        photoUrl: String?
    ): Result<Unit> {
        val path = "teams/${team.id}"
        return try {
            val uid = requireUserId()
            val cleanEmail = userEmail.trim().lowercase()
            val updatedMembers = (team.memberUids + uid).distinct().take(25)

            db.collection("teams").document(team.id).update(
                mapOf(
                    "memberUids" to updatedMembers,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val memberRef = db.collection("teams").document(team.id)
                .collection("members").document(uid)
            val memberSnap = memberRef.get().await()
            if (!memberSnap.exists()) {
                val member = TeamMember(
                    teamId = team.id,
                    uid = uid,
                    adminUid = team.adminUid,
                    email = cleanEmail,
                    displayName = userName.trim().ifBlank { cleanEmail.substringBefore("@") }.take(80),
                    photoUrl = photoUrl,
                    role = MemberRole.MEMBER.name,
                    accountStatus = AccountStatus.ACTIVE.name,
                    jobTitle = "Team Member"
                )
                memberRef.set(member.toCreateMap()).await()
            }

            // Mark matching pending invitations as ACCEPTED
            val pendingInvites = db.collection("teams").document(team.id)
                .collection("invitations")
                .whereEqualTo("email", cleanEmail)
                .get()
                .await()
            for (doc in pendingInvites.documents) {
                if (doc.getString("status") == "PENDING") {
                    doc.reference.update(
                        mapOf(
                            "status" to "ACCEPTED",
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }

            logActivityInternal(
                teamId = team.id,
                adminUid = team.adminUid,
                actorUid = uid,
                actorName = userName.ifBlank { cleanEmail },
                actorRole = MemberRole.MEMBER.name,
                action = "MEMBER_JOINED",
                targetType = "TEAM",
                targetId = team.id,
                targetTitle = team.name,
                details = "$userName joined ${team.name}"
            )

            db.collection("users").document(uid).update(
                mapOf(
                    "activeTeamId" to team.id,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeTeamMembers(teamId: String, isAdmin: Boolean, currentUid: String): Flow<List<TeamMember>> = flow {
        if (teamId.isBlank() || currentUid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "teams/$teamId/members"
        val query = if (isAdmin) {
            db.collection(path).whereEqualTo("adminUid", currentUid)
        } else {
            db.collection(path).whereEqualTo("uid", currentUid)
        }
        query.snapshots()
            .map { snapshot ->
                snapshot.toObjects(TeamMember::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedWith(compareBy({ it.role != MemberRole.ADMIN.name }, { it.displayName.lowercase() }))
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

    fun observeInvitations(teamId: String, isAdmin: Boolean, currentUid: String, currentEmail: String): Flow<List<TeamInvitation>> = flow {
        if (teamId.isBlank() || currentUid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "teams/$teamId/invitations"
        val query = if (isAdmin) {
            db.collection(path).whereEqualTo("adminUid", currentUid)
        } else {
            db.collection(path).whereEqualTo("email", currentEmail.trim().lowercase())
        }
        query.snapshots()
            .map { snapshot ->
                snapshot.toObjects(TeamInvitation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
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

    suspend fun inviteMember(
        team: Team,
        email: String,
        invitedName: String,
        invitedByName: String
    ): Result<Unit> {
        val path = "teams/${team.id}/invitations"
        return try {
            val uid = requireUserId()
            check(uid == team.adminUid) { "Only workspace admin can invite members." }
            val cleanEmail = email.trim().lowercase()
            val cleanName = invitedName.trim()
            require(cleanEmail.contains("@") && cleanEmail.length in 5..160) { "Enter a valid email address." }
            require(cleanName.length in 1..80) { "Enter the member's name." }
            require(team.memberEmails.size < 25) { "Workspace member limit (25) reached." }

            val updatedEmails = (team.memberEmails + cleanEmail).distinct().take(25)
            db.collection("teams").document(team.id).update(
                mapOf(
                    "memberEmails" to updatedEmails,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val invRef = db.collection(path).document()
            val invitation = TeamInvitation(
                teamId = team.id,
                teamName = team.name,
                email = cleanEmail,
                invitedName = cleanName,
                role = MemberRole.MEMBER.name,
                status = "PENDING",
                adminUid = uid,
                invitedByName = invitedByName.ifBlank { "Admin" }
            )
            invRef.set(invitation.toCreateMap()).await()

            logActivityInternal(
                teamId = team.id,
                adminUid = uid,
                actorUid = uid,
                actorName = invitedByName,
                actorRole = MemberRole.ADMIN.name,
                action = "MEMBER_INVITED",
                targetType = "INVITATION",
                targetId = invRef.id,
                targetTitle = cleanName,
                details = "Invited $cleanName ($cleanEmail) to ${team.name}"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateInvitationStatus(
        teamId: String,
        invitationId: String,
        status: String
    ): Result<Unit> {
        val path = "teams/$teamId/invitations/$invitationId"
        return try {
            requireUserId()
            db.document(path).update(
                mapOf(
                    "status" to status,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateMemberAccountStatus(
        team: Team,
        memberUid: String,
        newStatus: AccountStatus,
        actorName: String
    ): Result<Unit> {
        val path = "teams/${team.id}/members/$memberUid"
        return try {
            val uid = requireUserId()
            check(uid == team.adminUid) { "Only admin can update account status." }
            check(memberUid != team.adminUid) { "Admin cannot deactivate their own account." }

            db.document(path).update(
                mapOf(
                    "accountStatus" to newStatus.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            if (newStatus == AccountStatus.ACTIVE) {
                val memberSnap = db.document(path).get().await()
                val memberEmail = memberSnap.getString("email")?.trim()?.lowercase()
                val teamRef = db.collection("teams").document(team.id)
                val teamSnap = teamRef.get().await()
                val currentUids = (teamSnap.get("memberUids") as? List<*>)
                    ?.filterIsInstance<String>().orEmpty()
                val currentEmails = (teamSnap.get("memberEmails") as? List<*>)
                    ?.filterIsInstance<String>().orEmpty()
                val mergedUids = (currentUids + memberUid).distinct().take(25)
                val mergedEmails = if (!memberEmail.isNullOrBlank()) {
                    (currentEmails + memberEmail).distinct().take(25)
                } else currentEmails.distinct().take(25)
                if (mergedUids != currentUids || mergedEmails != currentEmails) {
                    teamRef.update(
                        mapOf(
                            "memberUids" to mergedUids,
                            "memberEmails" to mergedEmails,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }

            logActivityInternal(
                teamId = team.id,
                adminUid = uid,
                actorUid = uid,
                actorName = actorName,
                actorRole = MemberRole.ADMIN.name,
                action = if (newStatus == AccountStatus.DEACTIVATED) "MEMBER_DEACTIVATED" else "MEMBER_REACTIVATED",
                targetType = "MEMBER",
                targetId = memberUid,
                targetTitle = memberUid,
                details = "Changed member status to ${newStatus.label}"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun permanentlyDeleteTeamMember(
        team: Team,
        member: TeamMember,
        actorName: String
    ): Result<Unit> {
        val memberPath = "teams/${team.id}/members/${member.uid}"
        return try {
            val uid = requireUserId()
            check(uid == team.adminUid) { "Only an authorized workspace Admin can permanently delete a member." }
            check(member.teamId == team.id) { "Selected member does not belong to this workspace." }
            check(member.uid != team.adminUid && member.parsedRole != MemberRole.ADMIN) {
                "Admin or Team Leader accounts cannot be permanently deleted here."
            }

            // 1. Delete TeamFlow workspace member record (global auth & /users/{uid} remain untouched)
            db.document(memberPath).delete().await()

            // 2. Strip UID and email from team membership arrays so they cannot re-appear or auto-rejoin
            val teamRef = db.collection("teams").document(team.id)
            val teamSnap = teamRef.get().await()
            val normalizedEmail = member.email.trim().lowercase()
            val currentUids = (teamSnap.get("memberUids") as? List<*>)
                ?.filterIsInstance<String>().orEmpty()
                .filter { it != member.uid }
                .ifEmpty { listOf(team.adminUid) }
            val currentEmails = (teamSnap.get("memberEmails") as? List<*>)
                ?.filterIsInstance<String>().orEmpty()
                .filter { !it.equals(normalizedEmail, ignoreCase = true) }
                .ifEmpty { listOf(team.adminEmail.lowercase()) }
            teamRef.update(
                mapOf(
                    "memberUids" to currentUids,
                    "memberEmails" to currentEmails,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            // 3. Delete workspace-specific invitations for that email
            if (normalizedEmail.isNotBlank()) {
                val invites = db.collection("teams").document(team.id)
                    .collection("invitations")
                    .whereEqualTo("email", normalizedEmail)
                    .get()
                    .await()
                invites.documents.forEach { it.reference.delete().await() }
            }

            // 4. Clean up workspace notifications scoped to removed member
            val notifs = db.collection("teams").document(team.id)
                .collection("notifications")
                .whereEqualTo("recipientUid", member.uid)
                .get()
                .await()
            notifs.documents.forEach { it.reference.delete().await() }

            // 5. Clean eligible non-approved open task_assignments (preserve approved historical records)
            val openAssignments = db.collection("teams").document(team.id)
                .collection("task_assignments")
                .whereEqualTo("memberUid", member.uid)
                .get()
                .await()
            openAssignments.documents.forEach { doc ->
                val approval = doc.getString("approvalStatus") ?: ""
                if (approval != "APPROVED") {
                    doc.reference.delete().await()
                }
            }

            // 6. Remove deleted UID from non-approved multi-assignee tasks (preserve approved & >=1 assignee rule)
            val tasks = db.collection("teams").document(team.id)
                .collection("tasks")
                .whereEqualTo("adminUid", uid)
                .get()
                .await()
            for (taskDoc in tasks.documents) {
                val status = taskDoc.getString("status") ?: ""
                if (status != "APPROVED" && status != "CANCELLED") {
                    val uids = (taskDoc.get("assigneeUids") as? List<*>)?.filterIsInstance<String>().orEmpty()
                    val names = (taskDoc.get("assigneeNames") as? List<*>)?.filterIsInstance<String>().orEmpty()
                    val idx = uids.indexOf(member.uid)
                    if (idx >= 0 && uids.size > 1) {
                        val updatedUids = uids.filterIndexed { i, _ -> i != idx }
                        val updatedNames = if (names.size == uids.size) {
                            names.filterIndexed { i, _ -> i != idx }
                        } else {
                            names.filter { !it.equals(member.displayName, ignoreCase = true) }
                                .ifEmpty { listOf("Team Member") }
                        }
                        taskDoc.reference.update(
                            mapOf(
                                "assigneeUids" to updatedUids,
                                "assigneeNames" to updatedNames,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }
                }
            }

            // 7. Revoke deleted member's read visibility on leaderboard point_transactions
            val txDocs = db.collection("teams").document(team.id)
                .collection("point_transactions")
                .whereEqualTo("adminUid", uid)
                .get()
                .await()
            for (tx in txDocs.documents) {
                val txUids = (tx.get("memberUids") as? List<*>)?.filterIsInstance<String>().orEmpty()
                if (member.uid in txUids) {
                    val filtered = txUids.filter { it != member.uid }.ifEmpty { listOf(uid) }
                    tx.reference.update(
                        mapOf(
                            "memberUids" to filtered,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }

            logActivityInternal(
                teamId = team.id,
                adminUid = uid,
                actorUid = uid,
                actorName = actorName,
                actorRole = MemberRole.ADMIN.name,
                action = "MEMBER_PERMANENTLY_DELETED",
                targetType = "MEMBER",
                targetId = member.uid,
                targetTitle = member.displayName,
                details = "Permanently removed ${member.displayName} (${member.email}) from workspace"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, memberPath)
            Result.failure(e)
        }
    }

    suspend fun updateMemberPortfolio(
        teamId: String,
        memberUid: String,
        displayName: String,
        jobTitle: String?,
        bio: String?,
        skills: List<String>,
        achievements: List<String>,
        workSamples: List<String>
    ): Result<Unit> {
        val path = "teams/$teamId/members/$memberUid"
        return try {
            requireUserId()
            val cleanName = displayName.trim()
            require(cleanName.length in 1..80) { "Display name must be 1 to 80 characters." }
            val updates = buildMap<String, Any> {
                put("displayName", cleanName)
                jobTitle?.trim()?.takeIf { it.isNotBlank() }?.let { put("jobTitle", it.take(80)) }
                bio?.trim()?.takeIf { it.isNotBlank() }?.let { put("bio", it.take(500)) }
                put("skills", skills.map { it.trim() }.filter { it.isNotBlank() }.take(15))
                put("achievements", achievements.map { it.trim() }.filter { it.isNotBlank() }.take(20))
                put("workSamples", workSamples.map { it.trim() }.filter { it.isNotBlank() }.take(15))
                put("updatedAt", FieldValue.serverTimestamp())
            }
            db.document(path).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateTeamSettings(
        teamId: String,
        name: String,
        description: String?,
        timezone: String,
        weeklyTargetHours: Long,
        allowSelfRevision: Boolean,
        actorName: String
    ): Result<Unit> {
        val path = "teams/$teamId"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim()
            require(cleanName.length in 2..80) { "Workspace name must be 2 to 80 characters." }

            val updates = buildMap<String, Any> {
                put("name", cleanName)
                description?.trim()?.takeIf { it.isNotBlank() }?.let { put("description", it.take(400)) }
                put("timezone", timezone.trim().ifBlank { "Asia/Kolkata" }.take(60))
                put("weeklyTargetHours", weeklyTargetHours.coerceIn(1L, 168L))
                put("allowSelfRevision", allowSelfRevision)
                put("updatedAt", FieldValue.serverTimestamp())
            }
            db.document(path).update(updates).await()

            logActivityInternal(
                teamId = teamId,
                adminUid = uid,
                actorUid = uid,
                actorName = actorName,
                actorRole = MemberRole.ADMIN.name,
                action = "SETTINGS_UPDATED",
                targetType = "TEAM",
                targetId = teamId,
                targetTitle = cleanName,
                details = "Updated workspace settings (target ${weeklyTargetHours}h/week, timezone $timezone)"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeAnnouncements(teamId: String, isAdmin: Boolean, currentUid: String): Flow<List<Announcement>> = flow {
        if (teamId.isBlank() || currentUid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "teams/$teamId/announcements"
        val query = if (isAdmin) {
            db.collection(path).whereEqualTo("adminUid", currentUid)
        } else {
            db.collection(path).whereArrayContains("memberUids", currentUid)
        }
        query.snapshots()
            .map { snapshot ->
                snapshot.toObjects(Announcement::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedWith(
                        compareByDescending<Announcement> { it.pinned }
                            .thenByDescending { it.createdAt?.seconds ?: 0L }
                    )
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

    suspend fun publishAnnouncement(
        team: Team,
        title: String,
        content: String,
        priority: AnnouncementPriority,
        pinned: Boolean,
        expiresAtDate: String?,
        attachmentName: String?,
        authorName: String
    ): Result<Unit> {
        val path = "teams/${team.id}/announcements"
        return try {
            val uid = requireUserId()
            check(uid == team.adminUid) { "Only admin can publish announcements." }
            val cleanTitle = title.trim()
            val cleanContent = content.trim()
            require(cleanTitle.length in 2..120) { "Announcement title must be 2 to 120 characters." }
            require(cleanContent.length in 2..3000) { "Announcement content must be 2 to 3000 characters." }

            val annRef = db.collection(path).document()
            val announcement = Announcement(
                teamId = team.id,
                adminUid = uid,
                title = cleanTitle,
                content = cleanContent,
                authorUid = uid,
                authorName = authorName.ifBlank { "Admin" },
                priority = priority.name,
                pinned = pinned,
                expiresAtDate = expiresAtDate?.trim()?.takeIf { it.isNotBlank() },
                attachmentName = attachmentName?.trim()?.takeIf { it.isNotBlank() },
                readByUids = listOf(uid),
                memberUids = team.memberUids.take(25)
            )
            annRef.set(announcement.toCreateMap()).await()

            for (memberUid in team.memberUids.filter { it != uid }) {
                createNotificationInternal(
                    teamId = team.id,
                    recipientUid = memberUid,
                    adminUid = uid,
                    type = "ANNOUNCEMENT",
                    title = "Announcement: $cleanTitle",
                    message = cleanContent.take(160),
                    targetType = "ANNOUNCEMENT",
                    targetId = annRef.id,
                    actorName = authorName
                )
            }

            logActivityInternal(
                teamId = team.id,
                adminUid = uid,
                actorUid = uid,
                actorName = authorName,
                actorRole = MemberRole.ADMIN.name,
                action = "ANNOUNCEMENT_PUBLISHED",
                targetType = "ANNOUNCEMENT",
                targetId = annRef.id,
                targetTitle = cleanTitle,
                details = "Published ${priority.label} announcement"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleAnnouncementPin(teamId: String, announcementId: String, pinned: Boolean): Result<Unit> {
        val path = "teams/$teamId/announcements/$announcementId"
        return try {
            requireUserId()
            db.document(path).update(
                mapOf(
                    "pinned" to pinned,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun markAnnouncementRead(teamId: String, announcement: Announcement, uid: String): Result<Unit> {
        val path = "teams/$teamId/announcements/${announcement.id}"
        return try {
            val currentUid = requireUserId()
            check(currentUid == uid)
            if (uid in announcement.readByUids) return Result.success(Unit)
            val updated = (announcement.readByUids + uid).distinct().take(25)
            db.document(path).update(
                mapOf(
                    "readByUids" to updated,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteAnnouncement(teamId: String, announcementId: String): Result<Unit> {
        val path = "teams/$teamId/announcements/$announcementId"
        return try {
            requireUserId()
            db.document(path).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeNotifications(teamId: String, recipientUid: String): Flow<List<TeamNotification>> = flow {
        if (teamId.isBlank() || recipientUid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "teams/$teamId/notifications"
        db.collection(path)
            .whereEqualTo("recipientUid", recipientUid)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(TeamNotification::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
            .catch { error ->
                val unwrapped = unwrapFirestoreError(error)
                if (auth.currentUser?.uid == recipientUid) {
                    handleFirestoreError(unwrapped, OperationType.LIST, path)
                }
                throw unwrapped
            }
            .collect { emit(it) }
    }

    suspend fun markNotificationRead(teamId: String, notificationId: String): Result<Unit> {
        val path = "teams/$teamId/notifications/$notificationId"
        return try {
            requireUserId()
            db.document(path).update(
                mapOf(
                    "read" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun markAllNotificationsRead(teamId: String, notifications: List<TeamNotification>): Result<Unit> {
        val path = "teams/$teamId/notifications"
        return try {
            requireUserId()
            val unread = notifications.filter { !it.read && it.id.isNotBlank() }
            if (unread.isEmpty()) return Result.success(Unit)
            val batch = db.batch()
            unread.forEach { notif ->
                val ref = db.collection(path).document(notif.id)
                batch.update(ref, mapOf("read" to true, "updatedAt" to FieldValue.serverTimestamp()))
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteNotification(teamId: String, notificationId: String): Result<Unit> {
        val path = "teams/$teamId/notifications/$notificationId"
        return try {
            requireUserId()
            db.document(path).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeActivityLogs(teamId: String, isAdmin: Boolean, currentUid: String): Flow<List<ActivityLog>> = flow {
        if (teamId.isBlank() || currentUid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "teams/$teamId/activity_logs"
        val query = if (isAdmin) {
            db.collection(path).whereEqualTo("adminUid", currentUid)
        } else {
            db.collection(path).whereEqualTo("actorUid", currentUid)
        }
        query.snapshots()
            .map { snapshot ->
                snapshot.toObjects(ActivityLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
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

    fun observeReports(teamId: String, isAdmin: Boolean, currentUid: String): Flow<List<TeamReport>> = flow {
        if (teamId.isBlank() || currentUid.isBlank() || !isAdmin) {
            emit(emptyList())
            return@flow
        }
        val path = "teams/$teamId/reports"
        db.collection(path)
            .whereEqualTo("adminUid", currentUid)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(TeamReport::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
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

    suspend fun saveGeneratedReport(
        team: Team,
        reportType: ReportType,
        title: String,
        dateRangeLabel: String,
        targetMemberUid: String?,
        targetMemberName: String?,
        targetTaskId: String?,
        taskCount: Long,
        approvedCount: Long,
        dailyUpdatesCount: Long,
        totalHours: Double,
        fileName: String,
        generatedByName: String
    ): Result<String> {
        val path = "teams/${team.id}/reports"
        return try {
            val uid = requireUserId()
            check(uid == team.adminUid) { "Only authorized Admin can save workspace reports." }
            val reportRef = db.collection(path).document()
            val report = TeamReport(
                teamId = team.id,
                adminUid = uid,
                title = title.trim().ifBlank { reportType.label },
                reportType = reportType.name,
                dateRangeLabel = dateRangeLabel.ifBlank { "Workspace" },
                targetMemberUid = targetMemberUid,
                targetMemberName = targetMemberName,
                targetTaskId = targetTaskId,
                taskCount = taskCount,
                approvedCount = approvedCount,
                dailyUpdatesCount = dailyUpdatesCount,
                totalHours = totalHours,
                fileName = fileName,
                generatedByUid = uid,
                generatedByName = generatedByName.ifBlank { "Admin" }
            )
            reportRef.set(report.toCreateMap()).await()
            Result.success(reportRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteReport(
        team: Team,
        report: TeamReport,
        actorName: String
    ): Result<Unit> {
        val path = "teams/${team.id}/reports/${report.id}"
        return try {
            val uid = requireUserId()
            check(uid == team.adminUid && report.adminUid == team.adminUid) {
                "Only authorized workspace Admin can delete reports."
            }
            check(report.teamId == team.id && report.id.isNotBlank()) {
                "Selected report does not belong to this workspace."
            }
            // Delete ONLY the selected report record; preserve all tasks, assignments, submissions, members & other reports
            db.document(path).delete().await()

            logActivityInternal(
                teamId = team.id,
                adminUid = uid,
                actorUid = uid,
                actorName = actorName,
                actorRole = MemberRole.ADMIN.name,
                action = "REPORT_DELETED",
                targetType = "REPORT",
                targetId = report.id,
                targetTitle = report.title,
                details = "Permanently deleted report '${report.title}' (${report.dateRangeLabel})"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    internal suspend fun createNotificationInternal(
        teamId: String,
        recipientUid: String,
        adminUid: String,
        type: String,
        title: String,
        message: String,
        targetType: String,
        targetId: String,
        actorName: String
    ) {
        val notifRef = db.collection("teams").document(teamId)
            .collection("notifications").document()
        val payload = mapOf(
            "teamId" to teamId,
            "recipientUid" to recipientUid,
            "adminUid" to adminUid,
            "type" to type.take(50),
            "title" to title.take(120),
            "message" to message.take(500),
            "targetType" to targetType.take(40),
            "targetId" to targetId.take(128),
            "read" to false,
            "actorName" to actorName.ifBlank { "TeamFlow" }.take(80),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        notifRef.set(payload).await()
    }

    internal suspend fun logActivityInternal(
        teamId: String,
        adminUid: String,
        actorUid: String,
        actorName: String,
        actorRole: String,
        action: String,
        targetType: String,
        targetId: String,
        targetTitle: String,
        details: String
    ) {
        val logRef = db.collection("teams").document(teamId)
            .collection("activity_logs").document()
        val payload = mapOf(
            "teamId" to teamId,
            "adminUid" to adminUid,
            "actorUid" to actorUid,
            "actorName" to actorName.ifBlank { "User" }.take(80),
            "actorRole" to actorRole,
            "action" to action.take(60),
            "targetType" to targetType.take(40),
            "targetId" to targetId.take(128),
            "targetTitle" to targetTitle.ifBlank { "Workspace" }.take(140),
            "details" to details.take(500),
            "createdAt" to FieldValue.serverTimestamp()
        )
        logRef.set(payload).await()
    }
}
