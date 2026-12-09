package com.example.data.repository

import android.content.Context
import android.util.Base64
import com.example.R
import com.example.data.firebase.FirebaseStorageHelper
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.firebase.unwrapFirestoreError
import com.example.data.model.AccountStatus
import com.example.data.model.ActivityLog
import com.example.data.model.Announcement
import com.example.data.model.AnnouncementPriority
import com.example.data.model.InvitationStatus
import com.example.data.model.InviteLinkLookup
import com.example.data.model.MemberRole
import com.example.data.model.ReportType
import com.example.data.model.Team
import com.example.data.model.TeamInvitation
import com.example.data.model.TeamMember
import com.example.data.model.TeamNotification
import com.example.data.model.TeamReport
import com.example.data.model.UserProfile
import com.example.data.model.JoinRequestStatus
import com.example.data.model.WorkspaceJoinRequest
import com.example.data.model.WorkspaceSharedFile
import com.example.data.model.WorkspaceType
import com.example.util.InviteTokenHelper
import com.example.util.IstTime
import com.example.util.PreparedAttachment
import java.io.File
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

data class GeneratedInvitationResult(
    val invitation: TeamInvitation,
    val rawToken: String,
    val deepLinkUrl: String,
    val webLinkUrl: String
)

data class ResolvedInvitePreview(
    val lookup: InviteLinkLookup,
    val alreadyMember: Boolean,
    val emailMatches: Boolean,
    val isExpired: Boolean,
    val existingRequest: WorkspaceJoinRequest? = null
)

class TeamRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val emailRegex = Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")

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

    suspend fun ensureUserProfile(user: FirebaseUser): Result<Unit> =
        ensureUserProfileAndPersonalWorkspace(
            user = user,
            autoCreatePersonalWorkspace = false
        ).map { }

    suspend fun ensureUserProfileAndPersonalWorkspace(
        user: FirebaseUser,
        autoCreatePersonalWorkspace: Boolean = true
    ): Result<String?> {
        var path = "users/${user.uid}"
        return try {
            val uid = requireUserId()
            check(uid == user.uid) { "Authenticated user mismatch." }
            if (user.displayName.isNullOrBlank()) {
                runCatching { user.reload().await() }
            }
            val freshUser = auth.currentUser?.takeIf { it.uid == uid } ?: user
            val authDisplayName = freshUser.displayName?.trim()?.takeIf { it.isNotBlank() }
            val rawEmail = freshUser.email?.trim()?.lowercase()?.takeIf { it.isNotBlank() }
            val normalizedEmail = (rawEmail ?: "user@teamflow.app").take(160)
            val resolvedName = resolveAuthenticatedDisplayName(authDisplayName, rawEmail)
            val authPhotoUrl = freshUser.photoUrl?.toString()?.takeIf { it.isNotBlank() }?.take(500)

            val userRef = db.collection("users").document(uid)
            val userSnap = userRef.get().await()
            val existingProfile = if (userSnap.exists()) {
                userSnap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            } else {
                null
            }

            if (existingProfile == null) {
                val profile = UserProfile(
                    userId = uid,
                    displayName = resolvedName,
                    email = normalizedEmail,
                    photoUrl = authPhotoUrl,
                    timezone = "Asia/Kolkata",
                    notificationsEnabled = true
                )
                userRef.set(profile.toCreateMap()).await()
            } else {
                val profileUpdates = buildMap<String, Any> {
                    val currentName = existingProfile.displayName.trim()
                    if (currentName.isBlank() ||
                        (authDisplayName != null && isGenericOrPlaceholderName(currentName, existingProfile.email.ifBlank { rawEmail }))
                    ) {
                        put("displayName", resolvedName)
                    }
                    if (!rawEmail.isNullOrBlank() && !existingProfile.email.equals(normalizedEmail, ignoreCase = true)) {
                        put("email", normalizedEmail)
                    }
                    if (existingProfile.photoUrl.isNullOrBlank() && authPhotoUrl != null) {
                        put("photoUrl", authPhotoUrl)
                    }
                    if (isNotEmpty()) {
                        put("updatedAt", FieldValue.serverTimestamp())
                    }
                }
                if (profileUpdates.isNotEmpty()) {
                    userRef.update(profileUpdates).await()
                }
            }

            if (!autoCreatePersonalWorkspace) {
                return Result.success(existingProfile?.activeTeamId)
            }

            path = "teams"
            val existingTeamsSnap = db.collection("teams")
                .whereArrayContains("memberUids", uid)
                .limit(1)
                .get()
                .await()

            val existingTeamDoc = existingTeamsSnap.documents.firstOrNull()
            if (existingTeamDoc != null) {
                val existingTeamId = existingTeamDoc.id
                if (existingProfile?.activeTeamId.isNullOrBlank()) {
                    runCatching {
                        userRef.update(
                            mapOf(
                                "activeTeamId" to existingTeamId,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }
                }
                return Result.success(existingTeamId)
            }

            // No workspace exists yet for this UID: initialize a personal workspace using their Google Auth displayName.
            val effectiveUserName = existingProfile?.displayName
                ?.trim()
                ?.takeIf { it.isNotBlank() && !isGenericOrPlaceholderName(it, rawEmail) }
                ?: resolvedName
            val personalTeamId = personalWorkspaceIdForUid(uid)
            val personalWorkspaceName = buildPersonalWorkspaceName(effectiveUserName, rawEmail)
            val teamRef = db.collection("teams").document(personalTeamId)
            path = teamRef.path

            val team = Team(
                name = personalWorkspaceName,
                description = "Personal workspace for $effectiveUserName",
                timezone = "Asia/Kolkata",
                adminUid = uid,
                adminEmail = normalizedEmail,
                ownerUid = uid,
                ownerEmail = normalizedEmail,
                adminUids = listOf(uid),
                memberUids = listOf(uid),
                memberEmails = listOf(normalizedEmail),
                weeklyTargetHours = 40L,
                allowSelfRevision = true
            )
            teamRef.set(team.toCreateMap()).await()

            val member = TeamMember(
                teamId = personalTeamId,
                uid = uid,
                adminUid = uid,
                email = normalizedEmail,
                displayName = effectiveUserName,
                photoUrl = existingProfile?.photoUrl ?: authPhotoUrl,
                role = MemberRole.OWNER.name,
                accountStatus = AccountStatus.ACTIVE.name,
                jobTitle = "Workspace Owner"
            )
            teamRef.collection("members").document(uid)
                .set(member.toCreateMap())
                .await()

            runCatching {
                logActivityInternal(
                    teamId = personalTeamId,
                    adminUid = uid,
                    actorUid = uid,
                    actorName = effectiveUserName,
                    actorRole = MemberRole.OWNER.name,
                    action = "WORKSPACE_CREATED",
                    targetType = "TEAM",
                    targetId = personalTeamId,
                    targetTitle = personalWorkspaceName,
                    details = "Initialized personal Issac TTM workspace $personalWorkspaceName"
                )
            }

            userRef.update(
                mapOf(
                    "activeTeamId" to personalTeamId,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            Result.success(personalTeamId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun persistActiveTeamId(uid: String, teamId: String): Result<Unit> {
        if (uid.isBlank() || teamId.isBlank()) return Result.success(Unit)
        val path = "users/$uid"
        return try {
            val currentUid = requireUserId()
            check(currentUid == uid) { "Authenticated user mismatch." }
            db.collection("users").document(uid).update(
                mapOf(
                    "activeTeamId" to teamId,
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
                    ?: put("phone", FieldValue.delete())
                jobTitle?.trim()?.takeIf { it.isNotBlank() }?.let { put("jobTitle", it.take(80)) }
                    ?: put("jobTitle", FieldValue.delete())
                bio?.trim()?.takeIf { it.isNotBlank() }?.let { put("bio", it.take(400)) }
                    ?: put("bio", FieldValue.delete())
                put("skills", skills.map { it.trim() }.filter { it.isNotBlank() }.take(15))
                activeTeamId?.takeIf { it.isNotBlank() }?.let { put("activeTeamId", it) }
            }
            db.collection("users").document(uid).update(updates).await()

            val targetTeamId = activeTeamId?.takeIf { it.isNotBlank() }
                ?: runCatching { db.collection("users").document(uid).get().await().getString("activeTeamId") }.getOrNull()
            if (!targetTeamId.isNullOrBlank()) {
                runCatching {
                    val memberRef = db.collection("teams").document(targetTeamId).collection("members").document(uid)
                    val memberSnap = memberRef.get().await()
                    if (memberSnap.exists() && memberSnap.getString("accountStatus") == AccountStatus.ACTIVE.name) {
                        val memberUpdates = buildMap<String, Any> {
                            put("displayName", cleanName)
                            jobTitle?.trim()?.takeIf { it.isNotBlank() }?.let { put("jobTitle", it.take(80)) }
                                ?: put("jobTitle", FieldValue.delete())
                            put("skills", skills.map { it.trim() }.filter { it.isNotBlank() }.take(15))
                            put("updatedAt", FieldValue.serverTimestamp())
                        }
                        memberRef.update(memberUpdates).await()
                    }
                }
            }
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
                val candidates = snapshot.toObjects(Team::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .filter { uid !in it.memberUids }
                candidates.filter { team ->
                    val invites = runCatching {
                        db.collection("teams").document(team.id)
                            .collection("invitations")
                            .whereEqualTo("email", normalized)
                            .get()
                            .await()
                            .toObjects(TeamInvitation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    }.getOrDefault(emptyList())
                    // Show if an active pending invite exists (or legacy invite row absent while email still whitelisted)
                    invites.isEmpty() || invites.any { it.isActivePending() }
                }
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
        creatorPhotoUrl: String?,
        workspaceType: WorkspaceType = WorkspaceType.CLASS
    ): Result<String> {
        var path = "teams"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim()
            require(cleanName.length in 2..80) { "Workspace name must be 2 to 80 characters." }
            val normalizedEmail = creatorEmail.trim().lowercase().ifBlank { "owner@teamflow.app" }

            val teamRef = db.collection("teams").document()
            val teamId = teamRef.id
            path = teamRef.path

            val team = Team(
                name = cleanName,
                description = description?.trim()?.takeIf { it.isNotBlank() },
                workspaceType = workspaceType.name,
                timezone = "Asia/Kolkata",
                adminUid = uid,
                adminEmail = normalizedEmail,
                ownerUid = uid,
                ownerEmail = normalizedEmail,
                adminUids = listOf(uid),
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
                displayName = creatorName.trim().ifBlank { "Workspace Owner" }.take(80),
                photoUrl = creatorPhotoUrl,
                role = MemberRole.OWNER.name,
                accountStatus = AccountStatus.ACTIVE.name,
                jobTitle = "Workspace Owner"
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
                actorRole = MemberRole.OWNER.name,
                action = "WORKSPACE_CREATED",
                targetType = "TEAM",
                targetId = teamId,
                targetTitle = cleanName,
                details = "Created Issac TTM workspace $cleanName"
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

    suspend fun lookupInvitationByToken(
        rawToken: String,
        currentUid: String,
        currentEmail: String
    ): Result<ResolvedInvitePreview> {
        val tokenHash = InviteTokenHelper.hashToken(rawToken)
        val path = "invite_links/$tokenHash"
        return try {
            require(tokenHash.isNotBlank()) { "Invalid invitation link or token." }
            val snap = db.collection("invite_links").document(tokenHash).get().await()
            check(snap.exists()) { "Invitation link was not found or has been permanently removed." }
            val parsed = snap.toObject(InviteLinkLookup::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: throw IllegalStateException("Invitation metadata could not be read.")
            val lookup = parsed.copy(
                isShareable = parsed.isShareable || (snap.getBoolean("isShareable") == true)
            )

            val alreadyMember = if (currentUid.isNotBlank() && lookup.teamId.isNotBlank()) {
                val myTeamsSnap = runCatching {
                    db.collection("teams")
                        .whereArrayContains("memberUids", currentUid)
                        .get()
                        .await()
                }.getOrNull()
                myTeamsSnap?.documents?.any { it.id == lookup.teamId } == true
            } else {
                false
            }

            val emailMatches = lookup.isShareable ||
                lookup.invitedEmail.isBlank() ||
                currentUid.isBlank() ||
                currentEmail.trim().equals(lookup.invitedEmail.trim(), ignoreCase = true)

            val existingRequest = if (currentUid.isNotBlank() && lookup.teamId.isNotBlank()) {
                val reqSnap = runCatching {
                    db.collection("teams").document(lookup.teamId)
                        .collection("join_requests").document("${lookup.teamId}_${currentUid}")
                        .get().await()
                }.getOrNull()
                if (reqSnap != null && reqSnap.exists()) {
                    reqSnap.toObject(WorkspaceJoinRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                } else null
            } else null

            Result.success(
                ResolvedInvitePreview(
                    lookup = lookup,
                    alreadyMember = alreadyMember,
                    emailMatches = emailMatches,
                    isExpired = lookup.isExpired(),
                    existingRequest = existingRequest
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val unwrapped = unwrapFirestoreError(e)
            handleFirestoreError(e, OperationType.GET, path)
            if (currentUid.isBlank() &&
                unwrapped is FirebaseFirestoreException &&
                unwrapped.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
            ) {
                return Result.failure(
                    IllegalStateException("Sign in with Google to verify and view this workspace invitation.")
                )
            }
            Result.failure(e)
        }
    }

    suspend fun acceptInvitationByToken(
        rawToken: String,
        userName: String,
        userEmail: String,
        photoUrl: String?
    ): Result<String> {
        val tokenHash = InviteTokenHelper.hashToken(rawToken)
        val path = "invite_links/$tokenHash"
        return try {
            val uid = requireUserId()
            val cleanEmail = userEmail.trim().lowercase()
            require(tokenHash.isNotBlank()) { "Invalid invitation link or token." }

            val linkRef = db.collection("invite_links").document(tokenHash)
            val linkSnap = linkRef.get().await()
            check(linkSnap.exists()) { "Invitation link was not found or has been removed." }
            val lookup = linkSnap.toObject(InviteLinkLookup::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: throw IllegalStateException("Invalid invitation link payload.")

            when (lookup.effectiveStatus()) {
                InvitationStatus.REVOKED -> error("This invitation was revoked by a workspace admin.")
                InvitationStatus.DECLINED -> error("This invitation was already declined.")
                InvitationStatus.EXPIRED -> error("This invitation link has expired. Ask an admin to generate a fresh link.")
                InvitationStatus.ACCEPTED -> {
                    if (lookup.acceptedByUid == uid) {
                        persistActiveTeamId(uid, lookup.teamId)
                        return Result.success(lookup.teamId)
                    } else {
                        error("This invitation has already been used.")
                    }
                }
                InvitationStatus.PENDING -> Unit
            }

            check(cleanEmail.equals(lookup.invitedEmail.trim(), ignoreCase = true)) {
                "Sign in with ${InviteTokenHelper.maskEmail(lookup.invitedEmail)} to accept this invitation (currently $cleanEmail)."
            }

            val teamSnap = db.collection("teams").document(lookup.teamId).get().await()
            check(teamSnap.exists()) { "Target workspace no longer exists." }
            val team = teamSnap.toObject(Team::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: throw IllegalStateException("Workspace record could not be loaded.")

            check(uid !in team.memberUids) { "You are already a member of ${team.name}." }

            val canPromoteAdmin = lookup.parsedRole == MemberRole.ADMIN &&
                team.pendingAdminEmails.any { it.equals(cleanEmail, ignoreCase = true) }
            val grantedRole = if (canPromoteAdmin) MemberRole.ADMIN else MemberRole.MEMBER

            val nowMillis = System.currentTimeMillis()
            val teamUpdates = buildMap<String, Any> {
                put("memberUids", (team.memberUids + uid).distinct().take(250))
                if (canPromoteAdmin) {
                    put("adminUids", (team.effectiveAdminUids() + uid).distinct().take(50))
                    put(
                        "pendingAdminEmails",
                        team.pendingAdminEmails.filterNot { it.equals(cleanEmail, ignoreCase = true) }.take(50)
                    )
                }
                put("updatedAt", FieldValue.serverTimestamp())
            }
            db.collection("teams").document(team.id).update(teamUpdates).await()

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
                    role = grantedRole.name,
                    accountStatus = AccountStatus.ACTIVE.name,
                    jobTitle = if (grantedRole == MemberRole.ADMIN) "Workspace Admin" else "Team Member"
                )
                memberRef.set(member.toCreateMap()).await()
            }

            linkRef.update(
                mapOf(
                    "status" to InvitationStatus.ACCEPTED.name,
                    "acceptedByUid" to uid,
                    "acceptedAtMillis" to nowMillis,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val invRef = db.collection("teams").document(team.id)
                .collection("invitations").document(lookup.invitationId)
            val invSnap = runCatching { invRef.get().await() }.getOrNull()
            if (invSnap != null && invSnap.exists() && invSnap.getString("status") == InvitationStatus.PENDING.name) {
                invRef.update(
                    mapOf(
                        "status" to InvitationStatus.ACCEPTED.name,
                        "acceptedByUid" to uid,
                        "acceptedAtMillis" to nowMillis,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            logActivityInternal(
                teamId = team.id,
                adminUid = team.adminUid,
                actorUid = uid,
                actorName = userName.ifBlank { cleanEmail },
                actorRole = grantedRole.name,
                action = "MEMBER_JOINED",
                targetType = "TEAM",
                targetId = team.id,
                targetTitle = team.name,
                details = "$userName joined ${team.name} as ${grantedRole.label} via invitation link"
            )

            db.collection("users").document(uid).update(
                mapOf(
                    "activeTeamId" to team.id,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            Result.success(team.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun declineInvitationByToken(
        rawToken: String,
        userEmail: String
    ): Result<Unit> {
        val tokenHash = InviteTokenHelper.hashToken(rawToken)
        val path = "invite_links/$tokenHash"
        return try {
            val uid = requireUserId()
            val cleanEmail = userEmail.trim().lowercase()
            require(tokenHash.isNotBlank()) { "Invalid invitation link or token." }

            val linkRef = db.collection("invite_links").document(tokenHash)
            val linkSnap = linkRef.get().await()
            check(linkSnap.exists()) { "Invitation link was not found." }
            val lookup = linkSnap.toObject(InviteLinkLookup::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: throw IllegalStateException("Invalid invitation link payload.")

            check(cleanEmail.equals(lookup.invitedEmail.trim(), ignoreCase = true)) {
                "Sign in with ${InviteTokenHelper.maskEmail(lookup.invitedEmail)} to decline this invitation."
            }
            check(lookup.status == InvitationStatus.PENDING.name) {
                "This invitation is already ${lookup.effectiveStatus().label.lowercase()}."
            }

            val nowMillis = System.currentTimeMillis()
            linkRef.update(
                mapOf(
                    "status" to InvitationStatus.DECLINED.name,
                    "acceptedByUid" to uid,
                    "acceptedAtMillis" to nowMillis,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val invRef = db.collection("teams").document(lookup.teamId)
                .collection("invitations").document(lookup.invitationId)
            val invSnap = runCatching { invRef.get().await() }.getOrNull()
            if (invSnap != null && invSnap.exists() && invSnap.getString("status") == InvitationStatus.PENDING.name) {
                invRef.update(
                    mapOf(
                        "status" to InvitationStatus.DECLINED.name,
                        "acceptedByUid" to uid,
                        "acceptedAtMillis" to nowMillis,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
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
            check(uid !in team.memberUids) { "You are already a member of ${team.name}." }

            val pendingInvitesSnap = db.collection("teams").document(team.id)
                .collection("invitations")
                .whereEqualTo("email", cleanEmail)
                .get()
                .await()
            val inviteDocs = pendingInvitesSnap.toObjects(
                TeamInvitation::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
            val activeInvite = inviteDocs.firstOrNull { it.isActivePending() }
            if (inviteDocs.isNotEmpty() && activeInvite == null) {
                error("This invitation has expired or was revoked.")
            }

            val canPromoteAdmin = activeInvite?.parsedRole == MemberRole.ADMIN &&
                team.pendingAdminEmails.any { it.equals(cleanEmail, ignoreCase = true) }
            val grantedRole = if (canPromoteAdmin) MemberRole.ADMIN else MemberRole.MEMBER

            val teamUpdates = buildMap<String, Any> {
                put("memberUids", (team.memberUids + uid).distinct().take(250))
                if (canPromoteAdmin) {
                    put("adminUids", (team.effectiveAdminUids() + uid).distinct().take(50))
                    put(
                        "pendingAdminEmails",
                        team.pendingAdminEmails.filterNot { it.equals(cleanEmail, ignoreCase = true) }.take(50)
                    )
                }
                put("updatedAt", FieldValue.serverTimestamp())
            }
            db.collection("teams").document(team.id).update(teamUpdates).await()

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
                    role = grantedRole.name,
                    accountStatus = AccountStatus.ACTIVE.name,
                    jobTitle = if (grantedRole == MemberRole.ADMIN) "Workspace Admin" else "Team Member"
                )
                memberRef.set(member.toCreateMap()).await()
            }

            val nowMillis = System.currentTimeMillis()
            for (doc in pendingInvitesSnap.documents) {
                if (doc.getString("status") == InvitationStatus.PENDING.name) {
                    doc.reference.update(
                        mapOf(
                            "status" to InvitationStatus.ACCEPTED.name,
                            "acceptedByUid" to uid,
                            "acceptedAtMillis" to nowMillis,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                    val tHash = doc.getString("tokenHash").orEmpty()
                    if (tHash.isNotBlank()) {
                        val linkRef = db.collection("invite_links").document(tHash)
                        val linkSnap = runCatching { linkRef.get().await() }.getOrNull()
                        if (linkSnap != null && linkSnap.exists() &&
                            linkSnap.getString("status") == InvitationStatus.PENDING.name
                        ) {
                            runCatching {
                                linkRef.update(
                                    mapOf(
                                        "status" to InvitationStatus.ACCEPTED.name,
                                        "acceptedByUid" to uid,
                                        "acceptedAtMillis" to nowMillis,
                                        "updatedAt" to FieldValue.serverTimestamp()
                                    )
                                ).await()
                            }
                        }
                    }
                }
            }

            logActivityInternal(
                teamId = team.id,
                adminUid = team.adminUid,
                actorUid = uid,
                actorName = userName.ifBlank { cleanEmail },
                actorRole = grantedRole.name,
                action = "MEMBER_JOINED",
                targetType = "TEAM",
                targetId = team.id,
                targetTitle = team.name,
                details = "$userName joined ${team.name} as ${grantedRole.label}"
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

    fun observeTeamMembers(teamId: String, currentUid: String): Flow<List<TeamMember>> = flow {
        if (teamId.isBlank() || currentUid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "teams/$teamId/members"
        db.collection(path)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(TeamMember::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedWith(
                        compareBy(
                            {
                                when (it.parsedRole) {
                                    MemberRole.OWNER -> 0
                                    MemberRole.ADMIN -> 1
                                    MemberRole.MEMBER -> 2
                                }
                            },
                            { it.displayName.lowercase() }
                        )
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

    fun observeInvitations(
        teamId: String,
        workspaceAdminUid: String,
        isPrivileged: Boolean,
        currentUid: String,
        currentEmail: String
    ): Flow<List<TeamInvitation>> = flow {
        if (teamId.isBlank() || currentUid.isBlank() || workspaceAdminUid.isBlank() || (!isPrivileged && currentEmail.isBlank())) {
            emit(emptyList())
            return@flow
        }
        val path = "teams/$teamId/invitations"
        val query = if (isPrivileged) {
            db.collection(path).whereEqualTo("adminUid", workspaceAdminUid)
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

    suspend fun generateInvitation(
        team: Team,
        email: String,
        invitedName: String,
        role: MemberRole,
        expiresInDays: Long,
        invitedByName: String
    ): Result<GeneratedInvitationResult> {
        val path = "teams/${team.id}/invitations"
        return try {
            val uid = requireUserId()
            check(team.isPrivileged(uid)) { "Only workspace Owner or Admin can invite members." }
            val assignedRole = if (role == MemberRole.ADMIN) MemberRole.ADMIN else MemberRole.MEMBER
            if (assignedRole == MemberRole.ADMIN) {
                check(team.isOwner(uid)) { "Only the Workspace Owner can invite Admins." }
            }

            val cleanEmail = email.trim().lowercase()
            val cleanName = invitedName.trim()
            require(emailRegex.matches(cleanEmail) && cleanEmail.length in 5..160) {
                "Enter a valid Google email address."
            }
            require(cleanName.length in 1..80) { "Enter the invitee's name." }

            // Block inviting already existing/active members
            val existingMembers = db.collection("teams").document(team.id)
                .collection("members")
                .get()
                .await()
                .toObjects(TeamMember::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            val matchedMember = existingMembers.firstOrNull { it.email.equals(cleanEmail, ignoreCase = true) }
            if (matchedMember != null) {
                if (matchedMember.parsedStatus == AccountStatus.ACTIVE) {
                    error("$cleanEmail is already an active member of ${team.name}.")
                } else {
                    error("$cleanEmail is currently deactivated in Team Directory. Restore their membership instead.")
                }
            }

            // Block duplicate active pending invitations
            val existingInvites = db.collection(path)
                .whereEqualTo("email", cleanEmail)
                .get()
                .await()
                .toObjects(TeamInvitation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            if (existingInvites.any { it.isActivePending() }) {
                error("An active pending invitation already exists for $cleanEmail. Refresh or revoke it instead.")
            }

            val updatedEmails = (team.memberEmails + cleanEmail).distinct()
            require(updatedEmails.size <= 250) { "Workspace member limit (250) reached." }

            val updatedPendingAdmins = if (assignedRole == MemberRole.ADMIN) {
                (team.pendingAdminEmails + cleanEmail).distinct().take(50)
            } else {
                team.pendingAdminEmails
            }
            val teamUpdates = buildMap<String, Any> {
                put("memberEmails", updatedEmails)
                if (assignedRole == MemberRole.ADMIN) {
                    put("pendingAdminEmails", updatedPendingAdmins)
                }
                put("updatedAt", FieldValue.serverTimestamp())
            }
            db.collection("teams").document(team.id).update(teamUpdates).await()

            val rawToken = InviteTokenHelper.generateRawToken()
            val tokenHash = InviteTokenHelper.hashToken(rawToken)
            val deepLinkUrl = InviteTokenHelper.buildDeepLinkUrl(rawToken)
            val webLinkUrl = InviteTokenHelper.buildWebLinkUrl(rawToken)
            val expiresAtMillis = InviteTokenHelper.computeExpiryMillis(expiresInDays)

            val invRef = db.collection(path).document()
            val actorDisplayName = invitedByName.ifBlank { team.roleFor(uid).label }.take(80)
            val invitation = TeamInvitation(
                id = invRef.id,
                teamId = team.id,
                teamName = team.name,
                workspaceDescription = team.description,
                email = cleanEmail,
                invitedName = cleanName,
                role = assignedRole.name,
                status = InvitationStatus.PENDING.name,
                adminUid = team.adminUid,
                invitedByUid = uid,
                invitedByName = actorDisplayName,
                tokenHash = tokenHash,
                inviteLink = deepLinkUrl,
                expiresAtMillis = expiresAtMillis
            )
            invRef.set(invitation.toCreateMap()).await()

            val linkLookup = InviteLinkLookup(
                id = tokenHash,
                tokenHash = tokenHash,
                teamId = team.id,
                invitationId = invRef.id,
                teamName = team.name,
                workspaceDescription = team.description,
                invitedEmail = cleanEmail,
                invitedName = cleanName,
                role = assignedRole.name,
                status = InvitationStatus.PENDING.name,
                expiresAtMillis = expiresAtMillis,
                adminUid = team.adminUid,
                invitedByUid = uid,
                invitedByName = actorDisplayName
            )
            db.collection("invite_links").document(tokenHash)
                .set(linkLookup.toCreateMap())
                .await()

            logActivityInternal(
                teamId = team.id,
                adminUid = team.adminUid,
                actorUid = uid,
                actorName = actorDisplayName,
                actorRole = team.roleFor(uid).name,
                action = "MEMBER_INVITED",
                targetType = "INVITATION",
                targetId = invRef.id,
                targetTitle = cleanName,
                details = "Generated ${assignedRole.label} invitation link for $cleanName ($cleanEmail)"
            )

            Result.success(
                GeneratedInvitationResult(
                    invitation = invitation,
                    rawToken = rawToken,
                    deepLinkUrl = deepLinkUrl,
                    webLinkUrl = webLinkUrl
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun generateShareableWorkspaceInviteLink(
        team: Team,
        expiresInDays: Long = 30L,
        actorName: String = ""
    ): Result<GeneratedInvitationResult> {
        val path = "teams/${team.id}/invitations"
        return try {
            val uid = requireUserId()
            check(team.isPrivileged(uid)) { "Only workspace Owner or Admin can generate workspace invitation links." }

            val shareableDocId = "shareable_${team.id}"
            val shareableInvRef = db.collection("teams").document(team.id)
                .collection("invitations").document(shareableDocId)
            val existingInvSnap = runCatching { shareableInvRef.get().await() }.getOrNull()
            val oldTokenHash = existingInvSnap?.getString("tokenHash").orEmpty()
            if (oldTokenHash.isNotBlank()) {
                runCatching {
                    db.collection("invite_links").document(oldTokenHash).update(
                        mapOf(
                            "status" to InvitationStatus.REVOKED.name,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }

            val rawToken = InviteTokenHelper.generateRawToken()
            val tokenHash = InviteTokenHelper.hashToken(rawToken)
            val deepLinkUrl = InviteTokenHelper.buildDeepLinkUrl(rawToken)
            val webLinkUrl = InviteTokenHelper.buildWebLinkUrl(rawToken)
            val expiresAtMillis = InviteTokenHelper.computeExpiryMillis(expiresInDays)
            val actorDisplayName = actorName.ifBlank { team.roleFor(uid).label }.take(80)

            val shareableLookup = InviteLinkLookup(
                id = tokenHash,
                tokenHash = tokenHash,
                teamId = team.id,
                invitationId = shareableDocId,
                teamName = team.name,
                workspaceDescription = team.description,
                invitedEmail = "",
                invitedName = "Anyone with link",
                role = MemberRole.MEMBER.name,
                status = InvitationStatus.PENDING.name,
                expiresAtMillis = expiresAtMillis,
                adminUid = team.adminUid,
                invitedByUid = uid,
                invitedByName = actorDisplayName,
                isShareable = true
            )
            db.collection("invite_links").document(tokenHash)
                .set(shareableLookup.toCreateMap())
                .await()

            val invitation = TeamInvitation(
                id = shareableDocId,
                teamId = team.id,
                teamName = team.name,
                workspaceDescription = team.description,
                email = "",
                invitedName = "Shareable Workspace Link",
                role = MemberRole.MEMBER.name,
                status = InvitationStatus.PENDING.name,
                adminUid = team.adminUid,
                invitedByUid = uid,
                invitedByName = actorDisplayName,
                tokenHash = tokenHash,
                inviteLink = webLinkUrl,
                expiresAtMillis = expiresAtMillis
            )

            if (existingInvSnap != null && existingInvSnap.exists()) {
                shareableInvRef.update(
                    mapOf(
                        "status" to InvitationStatus.PENDING.name,
                        "invitedName" to invitation.invitedName,
                        "tokenHash" to tokenHash,
                        "inviteLink" to webLinkUrl,
                        "expiresAtMillis" to expiresAtMillis,
                        "invitedByUid" to uid,
                        "invitedByName" to actorDisplayName,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                shareableInvRef.set(invitation.toCreateMap()).await()
            }

            logActivityInternal(
                teamId = team.id,
                adminUid = team.adminUid,
                actorUid = uid,
                actorName = actorDisplayName,
                actorRole = team.roleFor(uid).name,
                action = "WORKSPACE_INVITE_LINK_GENERATED",
                targetType = "WORKSPACE_LINK",
                targetId = tokenHash,
                targetTitle = team.name,
                details = "Generated shareable workspace invitation link (valid for $expiresInDays days)"
            )

            Result.success(
                GeneratedInvitationResult(
                    invitation = invitation,
                    rawToken = rawToken,
                    deepLinkUrl = deepLinkUrl,
                    webLinkUrl = webLinkUrl
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun revokeShareableWorkspaceInviteLink(
        team: Team,
        tokenHash: String,
        actorName: String = ""
    ): Result<Unit> {
        val path = "invite_links/$tokenHash"
        return try {
            val uid = requireUserId()
            check(team.isPrivileged(uid)) { "Only workspace Owner or Admin can revoke workspace invitation links." }
            if (tokenHash.isNotBlank()) {
                val linkRef = db.collection("invite_links").document(tokenHash)
                linkRef.update(
                    mapOf(
                        "status" to InvitationStatus.REVOKED.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            val shareableInvRef = db.collection("teams").document(team.id)
                .collection("invitations").document("shareable_${team.id}")
            val invSnap = runCatching { shareableInvRef.get().await() }.getOrNull()
            if (invSnap != null && invSnap.exists()) {
                shareableInvRef.update(
                    mapOf(
                        "status" to InvitationStatus.REVOKED.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            logActivityInternal(
                teamId = team.id,
                adminUid = team.adminUid,
                actorUid = uid,
                actorName = actorName.ifBlank { "Admin" },
                actorRole = team.roleFor(uid).name,
                action = "WORKSPACE_INVITE_LINK_REVOKED",
                targetType = "WORKSPACE_LINK",
                targetId = tokenHash,
                targetTitle = team.name,
                details = "Revoked shareable workspace invitation link"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun submitJoinRequest(
        tokenHash: String,
        teamId: String,
        teamName: String,
        applicantUid: String,
        applicantName: String,
        applicantEmail: String,
        applicantPhotoUrl: String?
    ): Result<String> {
        val path = "teams/$teamId/join_requests"
        return try {
            val uid = requireUserId()
            check(uid == applicantUid) { "Unauthorized join request attempt." }
            val cleanEmail = applicantEmail.trim().lowercase()
            check(cleanEmail.isNotBlank()) { "Valid email address required." }
            check(tokenHash.isNotBlank()) { "Valid workspace invitation link is required." }

            val linkSnap = db.collection("invite_links").document(tokenHash).get().await()
            check(linkSnap.exists()) { "Invitation link is invalid or has been removed." }
            val parsed = linkSnap.toObject(InviteLinkLookup::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: throw IllegalStateException("Invitation metadata could not be read.")
            val lookup = parsed.copy(
                isShareable = parsed.isShareable || (linkSnap.getBoolean("isShareable") == true)
            )
            check(lookup.teamId == teamId) { "Invitation link does not match this workspace." }
            check(!lookup.isExpired()) { "This invitation link has expired. Ask a workspace admin for a fresh link." }
            check(lookup.effectiveStatus() == InvitationStatus.PENDING) {
                "This invitation link is no longer active (${lookup.effectiveStatus().label})."
            }

            val resolvedTeamName = lookup.teamName.ifBlank { teamName }
            val myTeamsSnap = runCatching {
                db.collection("teams").whereArrayContains("memberUids", uid).get().await()
            }.getOrNull()
            if (myTeamsSnap?.documents?.any { it.id == teamId } == true) {
                return Result.failure(
                    IllegalStateException("You are already a member of $resolvedTeamName.")
                )
            }

            val reqDocId = "${teamId}_${applicantUid}"
            val reqRef = db.collection("teams").document(teamId)
                .collection("join_requests").document(reqDocId)

            val existingSnap = runCatching { reqRef.get().await() }.getOrNull()
            val nowMillis = System.currentTimeMillis()
            val requestDateStr = IstTime.formatMillisIst(nowMillis)
            val cleanName = applicantName.ifBlank { "Applicant" }.trim().take(80)

            if (existingSnap != null && existingSnap.exists()) {
                val existing = existingSnap.toObject(WorkspaceJoinRequest::class.java)
                if (existing?.parsedStatus == JoinRequestStatus.PENDING) {
                    return Result.failure(
                        IllegalStateException("You already have a pending join request for $resolvedTeamName.")
                    )
                }
                if (existing?.parsedStatus == JoinRequestStatus.ACCEPTED) {
                    return Result.failure(
                        IllegalStateException("Your join request for $resolvedTeamName has already been approved.")
                    )
                }
                // Re-submit after previous rejection
                val resubmitUpdates = buildMap<String, Any> {
                    put("status", JoinRequestStatus.PENDING.name)
                    put("applicantName", cleanName)
                    put("applicantEmail", cleanEmail.take(160))
                    applicantPhotoUrl?.takeIf { it.isNotBlank() }?.let { put("applicantPhotoUrl", it.take(500)) }
                    put("requestedAtMillis", nowMillis)
                    put("requestDate", requestDateStr.take(60))
                    put("tokenHash", tokenHash.take(128))
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                reqRef.update(resubmitUpdates).await()
            } else {
                val joinReq = WorkspaceJoinRequest(
                    id = reqDocId,
                    teamId = teamId,
                    teamName = resolvedTeamName,
                    applicantUid = applicantUid,
                    applicantName = cleanName,
                    applicantEmail = cleanEmail,
                    applicantPhotoUrl = applicantPhotoUrl,
                    status = JoinRequestStatus.PENDING.name,
                    requestedAtMillis = nowMillis,
                    requestDate = requestDateStr,
                    tokenHash = tokenHash
                )
                reqRef.set(joinReq.toCreateMap()).await()
            }

            // Notify team admin
            runCatching {
                createNotificationInternal(
                    teamId = teamId,
                    adminUid = lookup.adminUid,
                    recipientUid = lookup.adminUid,
                    type = "JOIN_REQUEST_SUBMITTED",
                    title = "New Join Request",
                    message = "$cleanName ($cleanEmail) requested to join $resolvedTeamName.",
                    targetType = "JOIN_REQUEST",
                    targetId = reqDocId,
                    actorName = cleanName
                )
            }

            Result.success(reqDocId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    fun observeJoinRequests(
        teamId: String,
        isPrivileged: Boolean = true
    ): Flow<List<WorkspaceJoinRequest>> = callbackFlow {
        if (teamId.isBlank() || !isPrivileged) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val registration = db.collection("teams").document(teamId)
            .collection("join_requests")
            .orderBy("requestedAtMillis", Query.Direction.DESCENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                if (snapshot != null) {
                    val list = snapshot.toObjects(WorkspaceJoinRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    trySend(list)
                }
            }
        awaitClose { registration.remove() }
    }

    fun observeUserJoinRequest(teamId: String, userUid: String): Flow<WorkspaceJoinRequest?> = callbackFlow {
        if (teamId.isBlank() || userUid.isBlank()) {
            trySend(null)
            close()
            return@callbackFlow
        }
        val registration = db.collection("teams").document(teamId)
            .collection("join_requests")
            .document("${teamId}_${userUid}")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                if (snapshot != null && snapshot.exists()) {
                    val req = snapshot.toObject(WorkspaceJoinRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    trySend(req)
                } else {
                    trySend(null)
                }
            }
        awaitClose { registration.remove() }
    }

    suspend fun approveJoinRequest(
        team: Team,
        request: WorkspaceJoinRequest,
        adminUid: String,
        adminName: String
    ): Result<Unit> {
        val path = "teams/${team.id}/join_requests/${request.id}"
        return try {
            val uid = requireUserId()
            val cleanEmail = request.applicantEmail.trim().lowercase()
            val teamRef = db.collection("teams").document(team.id)
            val teamSnap = teamRef.get().await()
            check(teamSnap.exists()) { "Workspace no longer exists." }
            val freshTeam = teamSnap.toObject(Team::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: team
            check(freshTeam.isPrivileged(uid)) { "Only workspace Owner or Admin can approve join requests." }
            check(request.status == JoinRequestStatus.PENDING.name) { "Only pending join requests can be approved." }

            // Update team member arrays using latest Firestore team snapshot
            val updatedMemberUids = (freshTeam.memberUids + request.applicantUid).distinct().take(250)
            val updatedMemberEmails = (freshTeam.memberEmails + cleanEmail).distinct().take(250)
            val teamUpdates = mapOf(
                "memberUids" to updatedMemberUids,
                "memberEmails" to updatedMemberEmails,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            teamRef.update(teamUpdates).await()

            // Create or reactivate team member document (Owner/Admin update rules do not allow modifying photoUrl)
            val memberRef = teamRef.collection("members").document(request.applicantUid)
            val existingMemberSnap = runCatching { memberRef.get().await() }.getOrNull()
            if (existingMemberSnap != null && existingMemberSnap.exists()) {
                val memberUpdates = buildMap<String, Any> {
                    put("displayName", request.applicantName.ifBlank { "Team Member" }.take(80))
                    put("accountStatus", AccountStatus.ACTIVE.name)
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                memberRef.update(memberUpdates).await()
            } else {
                val newMember = TeamMember(
                    id = request.applicantUid,
                    teamId = freshTeam.id,
                    uid = request.applicantUid,
                    adminUid = freshTeam.adminUid,
                    email = cleanEmail,
                    displayName = request.applicantName.ifBlank { "Team Member" },
                    photoUrl = request.applicantPhotoUrl,
                    role = MemberRole.MEMBER.name,
                    accountStatus = AccountStatus.ACTIVE.name
                )
                memberRef.set(newMember.toCreateMap()).await()
            }

            // Update request status to ACCEPTED
            val reqRef = teamRef.collection("join_requests").document(request.id)
            val reqUpdates = mapOf(
                "status" to JoinRequestStatus.ACCEPTED.name,
                "reviewedByUid" to uid,
                "reviewedByName" to adminName.take(80),
                "reviewedAtMillis" to System.currentTimeMillis(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            reqRef.update(reqUpdates).await()

            logActivityInternal(
                teamId = freshTeam.id,
                adminUid = freshTeam.adminUid,
                actorUid = uid,
                actorName = adminName,
                actorRole = freshTeam.roleFor(uid).name,
                action = "JOIN_REQUEST_APPROVED",
                targetType = "MEMBER",
                targetId = request.applicantUid,
                targetTitle = request.applicantName,
                details = "Approved join request for ${request.applicantName} ($cleanEmail)"
            )

            runCatching {
                createNotificationInternal(
                    teamId = freshTeam.id,
                    adminUid = freshTeam.adminUid,
                    recipientUid = request.applicantUid,
                    type = "JOIN_REQUEST_APPROVED",
                    title = "Welcome to ${freshTeam.name}!",
                    message = "Your request to join ${freshTeam.name} was approved by $adminName.",
                    targetType = "TEAM",
                    targetId = freshTeam.id,
                    actorName = adminName
                )
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun rejectJoinRequest(
        team: Team,
        request: WorkspaceJoinRequest,
        adminUid: String,
        adminName: String,
        reviewNote: String? = null
    ): Result<Unit> {
        val path = "teams/${team.id}/join_requests/${request.id}"
        return try {
            val uid = requireUserId()
            check(team.isPrivileged(uid)) { "Only workspace Owner or Admin can reject join requests." }
            check(request.status == JoinRequestStatus.PENDING.name) { "Only pending join requests can be rejected." }

            val teamRef = db.collection("teams").document(team.id)
            val reqRef = teamRef.collection("join_requests").document(request.id)
            val reqUpdates = buildMap<String, Any> {
                put("status", JoinRequestStatus.REJECTED.name)
                put("reviewedByUid", uid)
                put("reviewedByName", adminName.take(80))
                put("reviewedAtMillis", System.currentTimeMillis())
                reviewNote?.takeIf { it.isNotBlank() }?.let { put("reviewNote", it.take(500)) }
                put("updatedAt", FieldValue.serverTimestamp())
            }
            reqRef.update(reqUpdates).await()

            logActivityInternal(
                teamId = team.id,
                adminUid = team.adminUid,
                actorUid = uid,
                actorName = adminName,
                actorRole = team.roleFor(uid).name,
                action = "JOIN_REQUEST_REJECTED",
                targetType = "JOIN_REQUEST",
                targetId = request.id,
                targetTitle = request.applicantName,
                details = "Declined join request for ${request.applicantName}"
            )

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun refreshInvitation(
        team: Team,
        invitation: TeamInvitation,
        expiresInDays: Long = InviteTokenHelper.DEFAULT_EXPIRY_DAYS,
        actorName: String
    ): Result<GeneratedInvitationResult> {
        val path = "teams/${team.id}/invitations/${invitation.id}"
        return try {
            val uid = requireUserId()
            check(team.isPrivileged(uid)) { "Only workspace Owner or Admin can refresh invitations." }
            check(invitation.teamId == team.id && invitation.id.isNotBlank()) { "Invalid invitation selected." }

            if (invitation.tokenHash.isNotBlank()) {
                val oldLinkRef = db.collection("invite_links").document(invitation.tokenHash)
                val oldSnap = runCatching { oldLinkRef.get().await() }.getOrNull()
                if (oldSnap != null && oldSnap.exists()) {
                    oldLinkRef.delete().await()
                }
            }

            val cleanEmail = invitation.email.trim().lowercase()
            val updatedEmails = (team.memberEmails + cleanEmail).distinct().take(250)
            val teamUpdates = buildMap<String, Any> {
                put("memberEmails", updatedEmails)
                if (invitation.parsedRole == MemberRole.ADMIN && team.isOwner(uid)) {
                    put("pendingAdminEmails", (team.pendingAdminEmails + cleanEmail).distinct().take(50))
                }
                put("updatedAt", FieldValue.serverTimestamp())
            }
            db.collection("teams").document(team.id).update(teamUpdates).await()

            val rawToken = InviteTokenHelper.generateRawToken()
            val tokenHash = InviteTokenHelper.hashToken(rawToken)
            val deepLinkUrl = InviteTokenHelper.buildDeepLinkUrl(rawToken)
            val webLinkUrl = InviteTokenHelper.buildWebLinkUrl(rawToken)
            val expiresAtMillis = InviteTokenHelper.computeExpiryMillis(expiresInDays)
            val actorDisplayName = actorName.ifBlank { team.roleFor(uid).label }.take(80)

            db.document(path).update(
                mapOf(
                    "status" to InvitationStatus.PENDING.name,
                    "tokenHash" to tokenHash,
                    "inviteLink" to deepLinkUrl,
                    "expiresAtMillis" to expiresAtMillis,
                    "invitedByUid" to uid,
                    "invitedByName" to actorDisplayName,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val linkLookup = InviteLinkLookup(
                id = tokenHash,
                tokenHash = tokenHash,
                teamId = team.id,
                invitationId = invitation.id,
                teamName = team.name,
                workspaceDescription = team.description,
                invitedEmail = cleanEmail,
                invitedName = invitation.invitedName,
                role = if (invitation.parsedRole == MemberRole.ADMIN) MemberRole.ADMIN.name else MemberRole.MEMBER.name,
                status = InvitationStatus.PENDING.name,
                expiresAtMillis = expiresAtMillis,
                adminUid = team.adminUid,
                invitedByUid = uid,
                invitedByName = actorDisplayName
            )
            db.collection("invite_links").document(tokenHash)
                .set(linkLookup.toCreateMap())
                .await()

            logActivityInternal(
                teamId = team.id,
                adminUid = team.adminUid,
                actorUid = uid,
                actorName = actorDisplayName,
                actorRole = team.roleFor(uid).name,
                action = "INVITATION_REFRESHED",
                targetType = "INVITATION",
                targetId = invitation.id,
                targetTitle = invitation.invitedName,
                details = "Refreshed invitation link & expiry for ${invitation.email}"
            )

            val updatedInvitation = invitation.copy(
                status = InvitationStatus.PENDING.name,
                tokenHash = tokenHash,
                inviteLink = deepLinkUrl,
                expiresAtMillis = expiresAtMillis,
                invitedByUid = uid,
                invitedByName = actorDisplayName
            )
            Result.success(
                GeneratedInvitationResult(
                    invitation = updatedInvitation,
                    rawToken = rawToken,
                    deepLinkUrl = deepLinkUrl,
                    webLinkUrl = webLinkUrl
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun revokeInvitation(
        team: Team,
        invitation: TeamInvitation,
        actorName: String
    ): Result<Unit> {
        val path = "teams/${team.id}/invitations/${invitation.id}"
        return try {
            val uid = requireUserId()
            check(team.isPrivileged(uid)) { "Only workspace Owner or Admin can revoke invitations." }

            db.document(path).update(
                mapOf(
                    "status" to InvitationStatus.REVOKED.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            if (invitation.tokenHash.isNotBlank()) {
                val linkRef = db.collection("invite_links").document(invitation.tokenHash)
                val linkSnap = runCatching { linkRef.get().await() }.getOrNull()
                if (linkSnap != null && linkSnap.exists()) {
                    linkRef.update(
                        mapOf(
                            "status" to InvitationStatus.REVOKED.name,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }

            pruneUnjoinedEmailsFromTeamInternal(team, listOf(invitation.email))

            logActivityInternal(
                teamId = team.id,
                adminUid = team.adminUid,
                actorUid = uid,
                actorName = actorName,
                actorRole = team.roleFor(uid).name,
                action = "INVITATION_REVOKED",
                targetType = "INVITATION",
                targetId = invitation.id,
                targetTitle = invitation.invitedName,
                details = "Revoked pending invitation for ${invitation.email}"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteInvitationRecord(
        team: Team,
        invitation: TeamInvitation,
        actorName: String
    ): Result<Unit> {
        val path = "teams/${team.id}/invitations/${invitation.id}"
        return try {
            val uid = requireUserId()
            check(team.isPrivileged(uid)) { "Only workspace Owner or Admin can delete invitation records." }
            check(invitation.teamId == team.id && invitation.id.isNotBlank()) {
                "Selected invitation does not belong to this workspace."
            }

            db.document(path).delete().await()

            if (invitation.tokenHash.isNotBlank()) {
                val linkRef = db.collection("invite_links").document(invitation.tokenHash)
                val linkSnap = runCatching { linkRef.get().await() }.getOrNull()
                if (linkSnap != null && linkSnap.exists()) {
                    linkRef.delete().await()
                }
            }

            pruneUnjoinedEmailsFromTeamInternal(team, listOf(invitation.email))

            logActivityInternal(
                teamId = team.id,
                adminUid = team.adminUid,
                actorUid = uid,
                actorName = actorName,
                actorRole = team.roleFor(uid).name,
                action = "INVITATION_DELETED",
                targetType = "INVITATION",
                targetId = invitation.id,
                targetTitle = invitation.invitedName,
                details = "Deleted invitation record for ${invitation.email} (${invitation.effectiveStatus().label})"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun clearInvitationHistory(
        team: Team,
        invitations: List<TeamInvitation>,
        actorName: String
    ): Result<Int> {
        val path = "teams/${team.id}/invitations"
        return try {
            val uid = requireUserId()
            check(team.isPrivileged(uid)) { "Only workspace Owner or Admin can clear invitation history." }

            // Never delete active (non-expired) PENDING invitations or any workspace member records
            val toDelete = invitations.filter { !it.isActivePending() && it.id.isNotBlank() }
            if (toDelete.isEmpty()) {
                return Result.success(0)
            }

            for (inv in toDelete) {
                db.collection(path).document(inv.id).delete().await()
                if (inv.tokenHash.isNotBlank()) {
                    val linkRef = db.collection("invite_links").document(inv.tokenHash)
                    val linkSnap = runCatching { linkRef.get().await() }.getOrNull()
                    if (linkSnap != null && linkSnap.exists()) {
                        linkRef.delete().await()
                    }
                }
            }

            pruneUnjoinedEmailsFromTeamInternal(team, toDelete.map { it.email }.distinct())

            logActivityInternal(
                teamId = team.id,
                adminUid = team.adminUid,
                actorUid = uid,
                actorName = actorName,
                actorRole = team.roleFor(uid).name,
                action = "INVITATION_HISTORY_CLEARED",
                targetType = "INVITATION",
                targetId = team.id,
                targetTitle = team.name,
                details = "Cleared ${toDelete.size} historical invitation records (active pending invites & members preserved)"
            )
            Result.success(toDelete.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private suspend fun pruneUnjoinedEmailsFromTeamInternal(
        team: Team,
        candidateEmails: List<String>
    ) {
        val normalizedCandidates = candidateEmails.map { it.trim().lowercase() }.filter { it.isNotBlank() }.toSet()
        if (normalizedCandidates.isEmpty()) return

        val teamRef = db.collection("teams").document(team.id)
        val teamSnap = runCatching { teamRef.get().await() }.getOrNull() ?: return
        val currentMemberEmails = (teamSnap.get("memberEmails") as? List<*>)?.filterIsInstance<String>().orEmpty()
        val currentPendingAdmins = (teamSnap.get("pendingAdminEmails") as? List<*>)?.filterIsInstance<String>().orEmpty()

        val members = runCatching {
            teamRef.collection("members").get().await()
                .toObjects(TeamMember::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }.getOrDefault(emptyList())
        val activeMemberEmails = members.map { it.email.trim().lowercase() }.toSet()

        val remainingInvites = runCatching {
            teamRef.collection("invitations").get().await()
                .toObjects(TeamInvitation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }.getOrDefault(emptyList())
        val activePendingEmails = remainingInvites.filter { it.isActivePending() }.map { it.email.trim().lowercase() }.toSet()
        val activePendingAdminEmails = remainingInvites
            .filter { it.isActivePending() && it.parsedRole == MemberRole.ADMIN }
            .map { it.email.trim().lowercase() }
            .toSet()

        val keepOwnerEmail = team.effectiveOwnerEmail.trim().lowercase()
        val keepAdminEmail = team.adminEmail.trim().lowercase()

        val filteredMemberEmails = currentMemberEmails.filter { email ->
            val low = email.trim().lowercase()
            low !in normalizedCandidates ||
                low in activeMemberEmails ||
                low in activePendingEmails ||
                low == keepOwnerEmail ||
                low == keepAdminEmail
        }.ifEmpty { listOf(keepOwnerEmail.ifBlank { keepAdminEmail }) }

        val filteredPendingAdmins = currentPendingAdmins.filter { email ->
            val low = email.trim().lowercase()
            low !in normalizedCandidates || low in activePendingAdminEmails
        }

        if (filteredMemberEmails != currentMemberEmails || filteredPendingAdmins != currentPendingAdmins) {
            val updates = buildMap<String, Any> {
                put("memberEmails", filteredMemberEmails.distinct().take(250))
                if (currentPendingAdmins != filteredPendingAdmins) {
                    put("pendingAdminEmails", filteredPendingAdmins.distinct().take(50))
                }
                put("updatedAt", FieldValue.serverTimestamp())
            }
            teamRef.update(updates).await()
        }
    }

    suspend fun updateMemberRole(
        team: Team,
        member: TeamMember,
        newRole: MemberRole,
        actorName: String
    ): Result<Unit> {
        val path = "teams/${team.id}/members/${member.uid}"
        return try {
            val uid = requireUserId()
            check(team.isOwner(uid)) { "Only the Workspace Owner can promote or demote roles." }
            check(!team.isOwner(member.uid)) { "Transfer ownership to change the Owner's role." }
            require(newRole in setOf(MemberRole.ADMIN, MemberRole.MEMBER)) { "Role must be Admin or Member." }
            check(member.parsedStatus == AccountStatus.ACTIVE) { "Restore member to Active before changing role." }

            val teamRef = db.collection("teams").document(team.id)
            val updatedAdmins = if (newRole == MemberRole.ADMIN) {
                (team.effectiveAdminUids() + member.uid).distinct().take(50)
            } else {
                team.effectiveAdminUids().filter { it != member.uid }.ifEmpty { listOf(team.effectiveOwnerUid) }
            }

            teamRef.update(
                mapOf(
                    "adminUids" to updatedAdmins,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val memberUpdates = buildMap<String, Any> {
                put("role", newRole.name)
                if (newRole == MemberRole.ADMIN && (member.jobTitle.isNullOrBlank() || member.jobTitle == "Team Member")) {
                    put("jobTitle", "Workspace Admin")
                } else if (newRole == MemberRole.MEMBER && member.jobTitle == "Workspace Admin") {
                    put("jobTitle", "Team Member")
                }
                put("updatedAt", FieldValue.serverTimestamp())
            }
            db.document(path).update(memberUpdates).await()

            createNotificationInternal(
                teamId = team.id,
                recipientUid = member.uid,
                adminUid = team.adminUid,
                type = "ROLE_UPDATED",
                title = "Workspace Role Updated",
                message = "You are now ${newRole.label} in ${team.name}.",
                targetType = "TEAM",
                targetId = team.id,
                actorName = actorName
            )

            logActivityInternal(
                teamId = team.id,
                adminUid = team.adminUid,
                actorUid = uid,
                actorName = actorName,
                actorRole = MemberRole.OWNER.name,
                action = "MEMBER_ROLE_UPDATED",
                targetType = "MEMBER",
                targetId = member.uid,
                targetTitle = member.displayName,
                details = "Changed ${member.displayName}'s role to ${newRole.label}"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun transferOwnership(
        team: Team,
        targetMember: TeamMember,
        actorName: String
    ): Result<Unit> {
        val path = "teams/${team.id}"
        return try {
            val uid = requireUserId()
            check(team.isOwner(uid)) { "Only the current Workspace Owner can transfer ownership." }
            check(targetMember.uid != uid) { "Select another active member to transfer ownership to." }
            check(targetMember.parsedStatus == AccountStatus.ACTIVE) { "Ownership can only be transferred to an active member." }

            val mergedAdmins = (team.effectiveAdminUids() + targetMember.uid + uid).distinct().take(50)
            db.document(path).update(
                mapOf(
                    "ownerUid" to targetMember.uid,
                    "ownerEmail" to targetMember.email.trim().lowercase().take(160),
                    "adminUids" to mergedAdmins,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val membersCol = db.collection("teams").document(team.id).collection("members")
            membersCol.document(targetMember.uid).update(
                mapOf(
                    "role" to MemberRole.OWNER.name,
                    "jobTitle" to "Workspace Owner",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            membersCol.document(uid).update(
                mapOf(
                    "role" to MemberRole.ADMIN.name,
                    "jobTitle" to "Workspace Admin",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            createNotificationInternal(
                teamId = team.id,
                recipientUid = targetMember.uid,
                adminUid = team.adminUid,
                type = "OWNERSHIP_TRANSFERRED",
                title = "Workspace Ownership Transferred",
                message = "You are now the Owner of ${team.name}.",
                targetType = "TEAM",
                targetId = team.id,
                actorName = actorName
            )

            logActivityInternal(
                teamId = team.id,
                adminUid = team.adminUid,
                actorUid = uid,
                actorName = actorName,
                actorRole = MemberRole.OWNER.name,
                action = "OWNERSHIP_TRANSFERRED",
                targetType = "TEAM",
                targetId = team.id,
                targetTitle = team.name,
                details = "Transferred ownership of ${team.name} to ${targetMember.displayName} (${targetMember.email})"
            )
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
            check(team.isPrivileged(uid)) { "Only Owner or Admin can update account status." }
            check(!team.isOwner(memberUid)) { "Workspace Owner cannot be deactivated." }
            check(memberUid != uid) { "You cannot deactivate your own account." }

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
                val mergedUids = (currentUids + memberUid).distinct().take(250)
                val mergedEmails = if (!memberEmail.isNullOrBlank()) {
                    (currentEmails + memberEmail).distinct().take(250)
                } else currentEmails.distinct().take(250)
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
                adminUid = team.adminUid,
                actorUid = uid,
                actorName = actorName,
                actorRole = team.roleFor(uid).name,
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
            check(team.isPrivileged(uid)) { "Only an authorized workspace Owner or Admin can permanently delete a member." }
            check(member.teamId == team.id) { "Selected member does not belong to this workspace." }
            val targetRole = member.effectiveRole(team)
            check(!team.isOwner(member.uid) && targetRole != MemberRole.OWNER) {
                "Workspace Owner account cannot be permanently deleted."
            }
            check(member.uid != uid) { "You cannot permanently delete your own account." }
            if (!team.isOwner(uid)) {
                check(!targetRole.isPrivileged) { "Only the Workspace Owner can remove Admin accounts." }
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
                .ifEmpty { listOf(team.effectiveOwnerUid) }
            val currentEmails = (teamSnap.get("memberEmails") as? List<*>)
                ?.filterIsInstance<String>().orEmpty()
                .filter { !it.equals(normalizedEmail, ignoreCase = true) }
                .ifEmpty { listOf(team.effectiveOwnerEmail.lowercase()) }
            val teamUpdates = buildMap<String, Any> {
                put("memberUids", currentUids)
                put("memberEmails", currentEmails)
                if (team.isOwner(uid)) {
                    val currentAdmins = (teamSnap.get("adminUids") as? List<*>)
                        ?.filterIsInstance<String>().orEmpty()
                        .filter { it != member.uid }
                    if (currentAdmins.isNotEmpty()) {
                        put("adminUids", currentAdmins)
                    }
                    val pendingAdmins = (teamSnap.get("pendingAdminEmails") as? List<*>)
                        ?.filterIsInstance<String>().orEmpty()
                        .filter { !it.equals(normalizedEmail, ignoreCase = true) }
                    if (teamSnap.contains("pendingAdminEmails")) {
                        put("pendingAdminEmails", pendingAdmins)
                    }
                }
                put("updatedAt", FieldValue.serverTimestamp())
            }
            teamRef.update(teamUpdates).await()

            // 3. Delete workspace-specific invitations & token links for that email
            if (normalizedEmail.isNotBlank()) {
                val invites = db.collection("teams").document(team.id)
                    .collection("invitations")
                    .whereEqualTo("email", normalizedEmail)
                    .get()
                    .await()
                invites.documents.forEach { doc ->
                    val tHash = doc.getString("tokenHash").orEmpty()
                    if (tHash.isNotBlank()) {
                        val lRef = db.collection("invite_links").document(tHash)
                        val lSnap = runCatching { lRef.get().await() }.getOrNull()
                        if (lSnap != null && lSnap.exists()) {
                            runCatching { lRef.delete().await() }
                        }
                    }
                    doc.reference.delete().await()
                }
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
                .whereEqualTo("adminUid", team.adminUid)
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
                .whereEqualTo("adminUid", team.adminUid)
                .get()
                .await()
            for (tx in txDocs.documents) {
                val txUids = (tx.get("memberUids") as? List<*>)?.filterIsInstance<String>().orEmpty()
                if (member.uid in txUids) {
                    val filtered = txUids.filter { it != member.uid }.ifEmpty { listOf(team.effectiveOwnerUid) }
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
                adminUid = team.adminUid,
                actorUid = uid,
                actorName = actorName,
                actorRole = team.roleFor(uid).name,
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
                    ?: put("jobTitle", FieldValue.delete())
                bio?.trim()?.takeIf { it.isNotBlank() }?.let { put("bio", it.take(500)) }
                    ?: put("bio", FieldValue.delete())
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
        team: Team,
        name: String,
        description: String?,
        timezone: String,
        weeklyTargetHours: Long,
        allowSelfRevision: Boolean,
        actorName: String,
        workspaceType: WorkspaceType = team.parsedWorkspaceType
    ): Result<Unit> {
        val path = "teams/${team.id}"
        return try {
            val uid = requireUserId()
            check(team.isPrivileged(uid)) { "Only workspace Owner or Admin can edit workspace settings." }
            val cleanName = name.trim()
            require(cleanName.length in 2..80) { "Workspace name must be 2 to 80 characters." }

            val updates = buildMap<String, Any> {
                put("name", cleanName)
                description?.trim()?.takeIf { it.isNotBlank() }?.let { put("description", it.take(400)) }
                    ?: put("description", FieldValue.delete())
                put("workspaceType", workspaceType.name)
                put("timezone", timezone.trim().ifBlank { "Asia/Kolkata" }.take(60))
                put("weeklyTargetHours", weeklyTargetHours.coerceIn(1L, 168L))
                put("allowSelfRevision", allowSelfRevision)
                put("updatedAt", FieldValue.serverTimestamp())
            }
            db.document(path).update(updates).await()

            logActivityInternal(
                teamId = team.id,
                adminUid = team.adminUid,
                actorUid = uid,
                actorName = actorName,
                actorRole = team.roleFor(uid).name,
                action = "SETTINGS_UPDATED",
                targetType = "TEAM",
                targetId = team.id,
                targetTitle = cleanName,
                details = "Updated workspace settings (${workspaceType.label}, target ${weeklyTargetHours}h/week, timezone $timezone)"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteWorkspace(
        team: Team,
        actorName: String
    ): Result<String?> {
        val teamPath = "teams/${team.id}"
        return try {
            val uid = requireUserId()
            check(team.isOwner(uid)) { "Only the Workspace Owner can permanently delete this workspace." }
            val teamRef = db.collection("teams").document(team.id)

            // 1. Delete shared files + Storage objects (must happen before /teams/{teamId} deletion)
            try {
                val sharedSnap = teamRef.collection("shared_files").get().await()
                for (doc in sharedSnap.documents) {
                    val storagePath = doc.getString("storagePath")
                    val downloadUrl = doc.getString("downloadUrl").orEmpty()
                    if (!storagePath.isNullOrBlank()) {
                        FirebaseStorageHelper.deleteByStoragePathBestEffort(storagePath)
                    } else if (downloadUrl.isNotBlank()) {
                        FirebaseStorageHelper.deleteImageByUrlBestEffort(downloadUrl)
                    }
                    runCatching { doc.reference.delete().await() }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
                // Best-effort cleanup
            }

            // 2. Delete tasks, description images, and task attachments + Storage objects
            try {
                val tasksSnap = teamRef.collection("tasks").get().await()
                for (taskDoc in tasksSnap.documents) {
                    val descUrls = (taskDoc.get("descriptionImageUrls") as? List<*>)
                        ?.filterIsInstance<String>()
                        .orEmpty()
                    for (url in descUrls) {
                        FirebaseStorageHelper.deleteImageByUrlBestEffort(url)
                    }
                    try {
                        val attachSnap = taskDoc.reference.collection("attachments").get().await()
                        for (attDoc in attachSnap.documents) {
                            val storagePath = attDoc.getString("storagePath")
                            val downloadUrl = attDoc.getString("downloadUrl").orEmpty()
                            if (!storagePath.isNullOrBlank()) {
                                FirebaseStorageHelper.deleteByStoragePathBestEffort(storagePath)
                            } else if (downloadUrl.isNotBlank()) {
                                FirebaseStorageHelper.deleteImageByUrlBestEffort(downloadUrl)
                            }
                            runCatching { attDoc.reference.delete().await() }
                        }
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (_: Exception) {
                    }
                    runCatching { taskDoc.reference.delete().await() }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
            }

            // 3. Delete invitations and associated invite_links lookup docs
            try {
                val invitesSnap = teamRef.collection("invitations").get().await()
                for (invDoc in invitesSnap.documents) {
                    val tokenHash = invDoc.getString("tokenHash").orEmpty()
                    if (tokenHash.isNotBlank()) {
                        runCatching { db.collection("invite_links").document(tokenHash).delete().await() }
                    }
                    runCatching { invDoc.reference.delete().await() }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
            }

            // 4. Delete standard deletable workspace subcollections
            for (subName in listOf("join_requests", "announcements", "daily_updates", "reports")) {
                try {
                    val subSnap = teamRef.collection(subName).get().await()
                    for (doc in subSnap.documents) {
                        runCatching { doc.reference.delete().await() }
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Exception) {
                }
            }

            // 5. Delete notifications scoped to the current user (rules require recipientUid == uid on list)
            try {
                val notifSnap = teamRef.collection("notifications")
                    .whereEqualTo("recipientUid", uid)
                    .get()
                    .await()
                for (doc in notifSnap.documents) {
                    runCatching { doc.reference.delete().await() }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
            }

            // 6. Delete non-approved task_assignments
            try {
                val assignSnap = teamRef.collection("task_assignments").get().await()
                for (doc in assignSnap.documents) {
                    val approval = doc.getString("approvalStatus").orEmpty()
                    if (approval != "APPROVED") {
                        runCatching { doc.reference.delete().await() }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
            }

            // 7. Delete cancellable/pending/failed scheduled_tasks
            try {
                val schedSnap = teamRef.collection("scheduled_tasks").get().await()
                for (doc in schedSnap.documents) {
                    val status = doc.getString("status").orEmpty()
                    if (status in listOf("PENDING", "CANCELLED", "FAILED")) {
                        runCatching { doc.reference.delete().await() }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
            }

            // 8. Delete non-owner member docs (rules forbid deleting the Owner member doc while team exists)
            try {
                val membersSnap = teamRef.collection("members").get().await()
                for (doc in membersSnap.documents) {
                    val role = doc.getString("role").orEmpty()
                    if (doc.id != uid && role != MemberRole.OWNER.name) {
                        runCatching { doc.reference.delete().await() }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
            }

            // 9. Record activity best-effort note is omitted or non-blocking since team document itself is deleted:
            // Delete the root /teams/{teamId} document (strictly enforces Owner-only in firestore.rules)
            teamRef.delete().await()

            // 10. Resolve next available workspace for the current user and update /users/{uid}.activeTeamId
            val remainingTeamsSnap = db.collection("teams")
                .whereArrayContains("memberUids", uid)
                .get()
                .await()
            val nextTeamId = remainingTeamsSnap.documents
                .firstOrNull { it.id != team.id }
                ?.id
            try {
                val userUpdates = mapOf<String, Any>(
                    "activeTeamId" to (nextTeamId ?: FieldValue.delete()),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                db.collection("users").document(uid).update(userUpdates).await()
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
                // Best-effort if user profile doc doesn't exist yet
            }

            Result.success(nextTeamId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, teamPath)
            Result.failure(e)
        }
    }

    fun observeAnnouncements(
        teamId: String,
        workspaceAdminUid: String,
        isPrivileged: Boolean,
        currentUid: String
    ): Flow<List<Announcement>> = flow {
        if (teamId.isBlank() || currentUid.isBlank() || workspaceAdminUid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "teams/$teamId/announcements"
        val query = if (isPrivileged) {
            db.collection(path).whereEqualTo("adminUid", workspaceAdminUid)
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
            check(team.isPrivileged(uid)) { "Only Owner or Admin can publish announcements." }
            val cleanTitle = title.trim()
            val cleanContent = content.trim()
            require(cleanTitle.length in 2..120) { "Announcement title must be 2 to 120 characters." }
            require(cleanContent.length in 2..3000) { "Announcement content must be 2 to 3000 characters." }

            val annRef = db.collection(path).document()
            val announcement = Announcement(
                teamId = team.id,
                adminUid = team.adminUid,
                title = cleanTitle,
                content = cleanContent,
                authorUid = uid,
                authorName = authorName.ifBlank { "Admin" },
                priority = priority.name,
                pinned = pinned,
                expiresAtDate = expiresAtDate?.trim()?.takeIf { it.isNotBlank() },
                attachmentName = attachmentName?.trim()?.takeIf { it.isNotBlank() },
                readByUids = listOf(uid),
                memberUids = team.memberUids.take(250)
            )
            annRef.set(announcement.toCreateMap()).await()

            for (memberUid in team.memberUids.filter { it != uid }) {
                createNotificationInternal(
                    teamId = team.id,
                    recipientUid = memberUid,
                    adminUid = team.adminUid,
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
                adminUid = team.adminUid,
                actorUid = uid,
                actorName = authorName,
                actorRole = team.roleFor(uid).name,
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
            val updated = (announcement.readByUids + uid).distinct().take(250)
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

    fun observeActivityLogs(
        teamId: String,
        workspaceAdminUid: String,
        isPrivileged: Boolean,
        currentUid: String
    ): Flow<List<ActivityLog>> = flow {
        if (teamId.isBlank() || currentUid.isBlank() || workspaceAdminUid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "teams/$teamId/activity_logs"
        val query = if (isPrivileged) {
            db.collection(path).whereEqualTo("adminUid", workspaceAdminUid)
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

    fun observeReports(
        teamId: String,
        workspaceAdminUid: String,
        isPrivileged: Boolean,
        currentUid: String
    ): Flow<List<TeamReport>> = flow {
        if (teamId.isBlank() || currentUid.isBlank() || !isPrivileged || workspaceAdminUid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "teams/$teamId/reports"
        db.collection(path)
            .whereEqualTo("adminUid", workspaceAdminUid)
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
            check(team.isPrivileged(uid)) { "Only authorized Owner or Admin can save workspace reports." }
            val reportRef = db.collection(path).document()
            val report = TeamReport(
                teamId = team.id,
                adminUid = team.adminUid,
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
            check(team.isPrivileged(uid)) { "Only authorized workspace Owner or Admin can delete reports." }
            check(report.teamId == team.id && report.id.isNotBlank()) {
                "Selected report does not belong to this workspace."
            }
            db.document(path).delete().await()

            logActivityInternal(
                teamId = team.id,
                adminUid = team.adminUid,
                actorUid = uid,
                actorName = actorName,
                actorRole = team.roleFor(uid).name,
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

    fun observeSharedFiles(teamId: String, currentUid: String): Flow<List<WorkspaceSharedFile>> {
        if (teamId.isBlank() || currentUid.isBlank()) {
            return flow { emit(emptyList()) }
        }
        val path = "teams/$teamId/shared_files"
        return db.collection(path)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(WorkspaceSharedFile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
            .catch { error ->
                val unwrapped = unwrapFirestoreError(error)
                if (auth.currentUser?.uid == currentUid) {
                    handleFirestoreError(unwrapped, OperationType.LIST, path)
                }
                throw unwrapped
            }
            .recoverSharedFilesPermissionDenied()
    }

    suspend fun uploadSharedFile(
        team: Team,
        prepared: PreparedAttachment,
        description: String?,
        uploaderName: String
    ): Result<String> {
        val path = "teams/${team.id}/shared_files"
        var tempFileToDelete: File? = null
        return try {
            val uid = requireUserId()
            check(team.isPrivileged(uid)) { "Only workspace Owner or Admin can upload shared files." }
            require(prepared.sizeBytes in 1L..10_485_760L) { "Shared file size must be between 1 B and 10 MB." }

            val sourceFile = prepared.localFile?.takeIf { it.exists() && it.length() > 0L } ?: run {
                val b64 = prepared.previewBase64?.takeIf { it.isNotBlank() }
                    ?: error("Selected file is not available locally for upload.")
                val bytes = Base64.decode(b64, Base64.DEFAULT)
                File.createTempFile("shared_upload_", "_${prepared.fileName}").apply {
                    writeBytes(bytes)
                    tempFileToDelete = this
                }
            }

            val uploaded = FirebaseStorageHelper.uploadWorkspaceSharedFile(
                teamId = team.id,
                fileName = prepared.fileName,
                mimeType = prepared.mimeType,
                localFile = sourceFile
            ).getOrThrow()

            val effectiveSize = sourceFile.length().coerceIn(1L, 10_485_760L)
            val fileRef = db.collection(path).document()
            val sharedFile = WorkspaceSharedFile(
                teamId = team.id,
                adminUid = team.adminUid,
                uploaderUid = uid,
                uploaderName = uploaderName.ifBlank { team.roleFor(uid).label }.take(80),
                fileName = prepared.fileName.take(200),
                mimeType = prepared.mimeType.take(120),
                sizeBytes = effectiveSize,
                storagePath = uploaded.storagePath,
                downloadUrl = uploaded.downloadUrl,
                description = description?.trim()?.takeIf { it.isNotBlank() }?.take(500),
                workspaceType = team.parsedWorkspaceType.name
            )
            fileRef.set(sharedFile.toCreateMap()).await()

            logActivityInternal(
                teamId = team.id,
                adminUid = team.adminUid,
                actorUid = uid,
                actorName = uploaderName,
                actorRole = team.roleFor(uid).name,
                action = "SHARED_FILE_UPLOADED",
                targetType = "SHARED_FILE",
                targetId = fileRef.id,
                targetTitle = prepared.fileName.take(140),
                details = "Uploaded shared workspace file (${team.parsedWorkspaceType.badgeLabel})"
            )
            Result.success(fileRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        } finally {
            runCatching { tempFileToDelete?.delete() }
        }
    }

    suspend fun deleteSharedFile(
        team: Team,
        file: WorkspaceSharedFile,
        actorName: String
    ): Result<Unit> {
        val path = "teams/${team.id}/shared_files/${file.id}"
        return try {
            val uid = requireUserId()
            check(team.isPrivileged(uid)) { "Only workspace Owner or Admin can delete shared files." }
            check(file.teamId == team.id && file.id.isNotBlank()) { "Invalid shared file selected." }
            db.document(path).delete().await()
            FirebaseStorageHelper.deleteByStoragePathBestEffort(file.storagePath)
            logActivityInternal(
                teamId = team.id,
                adminUid = team.adminUid,
                actorUid = uid,
                actorName = actorName,
                actorRole = team.roleFor(uid).name,
                action = "SHARED_FILE_DELETED",
                targetType = "SHARED_FILE",
                targetId = file.id,
                targetTitle = file.fileName.take(140),
                details = "Deleted shared workspace file '${file.fileName}'"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    internal suspend fun ensureMemberUidsSynced(
        teamId: String,
        requiredUids: Collection<String>
    ) {
        val cleanRequired = requiredUids.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        if (teamId.isBlank() || cleanRequired.isEmpty()) return
        runCatching {
            val teamRef = db.collection("teams").document(teamId)
            val snap = teamRef.get().await()
            if (!snap.exists()) return@runCatching
            val currentUids = (snap.get("memberUids") as? List<*>)
                ?.filterIsInstance<String>()
                .orEmpty()
            val missing = cleanRequired.filter { it !in currentUids }
            if (missing.isNotEmpty()) {
                val merged = (currentUids + missing).distinct().take(250)
                teamRef.update(
                    mapOf(
                        "memberUids" to merged,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        }.onFailure { err ->
            android.util.Log.w("TeamRepository", "ensureMemberUidsSynced skipped for $teamId: ${err.message}")
        }
    }

    internal suspend fun createNotificationSafely(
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
        if (recipientUid.isBlank()) return
        runCatching {
            createNotificationInternal(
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
        }.onFailure { err ->
            if (err is CancellationException) throw err
            android.util.Log.w("TeamRepository", "Secondary notification ($type) skipped for $recipientUid: ${err.message}")
        }
    }

    internal suspend fun logActivitySafely(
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
        runCatching {
            logActivityInternal(
                teamId = teamId,
                adminUid = adminUid,
                actorUid = actorUid,
                actorName = actorName,
                actorRole = actorRole,
                action = action,
                targetType = targetType,
                targetId = targetId,
                targetTitle = targetTitle,
                details = details
            )
        }.onFailure { err ->
            if (err is CancellationException) throw err
            android.util.Log.w("TeamRepository", "Secondary activity log ($action) skipped: ${err.message}")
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
            "actorName" to actorName.ifBlank { "Issac TTM" }.take(80),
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

    companion object {
        private val GENERIC_PLACEHOLDER_NAMES = setOf(
            "issac ttm user",
            "issac ttm member",
            "teamflow user",
            "teamflow member",
            "member",
            "workspace owner",
            "workspace leader",
            "user"
        )

        fun resolveAuthenticatedDisplayName(
            authDisplayName: String?,
            email: String?
        ): String {
            val cleanAuthName = authDisplayName?.trim()?.takeIf { it.isNotBlank() }
            if (cleanAuthName != null) {
                return cleanAuthName.take(80)
            }
            val emailPrefix = email
                ?.substringBefore("@")
                ?.trim()
                ?.takeIf { it.isNotBlank() }
            if (emailPrefix != null) {
                return emailPrefix.take(80)
            }
            return "Issac TTM Member"
        }

        fun isGenericOrPlaceholderName(
            name: String?,
            email: String?
        ): Boolean {
            val clean = name?.trim().orEmpty()
            if (clean.isBlank()) return true
            if (clean.lowercase() in GENERIC_PLACEHOLDER_NAMES) return true
            val emailPrefix = email?.substringBefore("@")?.trim()
            return !emailPrefix.isNullOrBlank() && clean.equals(emailPrefix, ignoreCase = true)
        }

        fun resolveEffectiveDisplayName(
            profileDisplayName: String?,
            authDisplayName: String?,
            email: String?
        ): String {
            val cleanProfile = profileDisplayName?.trim()?.takeIf { it.isNotBlank() }
            val cleanAuth = authDisplayName?.trim()?.takeIf { it.isNotBlank() }
            if (cleanProfile != null && (!isGenericOrPlaceholderName(cleanProfile, email) || cleanAuth == null)) {
                return cleanProfile.take(80)
            }
            return resolveAuthenticatedDisplayName(cleanAuth, email)
        }

        fun personalWorkspaceIdForUid(uid: String): String {
            val sanitized = uid.trim().replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
            return "personal_${sanitized.ifBlank { "user" }}".take(120)
        }

        fun buildPersonalWorkspaceName(
            displayName: String?,
            email: String? = null
        ): String {
            val resolved = resolveAuthenticatedDisplayName(displayName, email).trim()
            if (resolved.equals("Issac TTM Member", ignoreCase = true) ||
                resolved.equals("TeamFlow Member", ignoreCase = true)
            ) {
                return "Personal Workspace"
            }
            val suffix = if (resolved.endsWith("s", ignoreCase = true)) "' Workspace" else "'s Workspace"
            val maxBaseLen = (80 - suffix.length).coerceAtLeast(1)
            val base = resolved.take(maxBaseLen).trimEnd()
            return "$base$suffix".take(80)
        }
    }
}

internal fun Flow<List<WorkspaceSharedFile>>.recoverSharedFilesPermissionDenied(
    onPermissionDenied: (FirebaseFirestoreException) -> Unit = {}
): Flow<List<WorkspaceSharedFile>> = catch { error ->
    val unwrapped = unwrapFirestoreError(error)
    if (unwrapped is FirebaseFirestoreException &&
        unwrapped.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
    ) {
        onPermissionDenied(unwrapped)
        emit(emptyList())
    } else {
        throw error
    }
}
