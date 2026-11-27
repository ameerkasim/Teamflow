package com.example.notifications

import android.content.Context
import android.util.Log
import com.example.BuildConfig
import com.example.R
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.local.WorkspacePreferences
import com.example.util.InviteTokenHelper
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

object FcmTokenManager {
    private const val TAG = "FcmTokenManager"

    fun hashToken(rawToken: String): String = InviteTokenHelper.hashToken(rawToken)

    fun buildCreateTokenMap(
        uid: String,
        token: String,
        notificationsEnabled: Boolean,
        appVersion: String = BuildConfig.VERSION_NAME
    ): Map<String, Any> {
        val cleanVersion = appVersion.trim().ifBlank { "1.0" }.take(40)
        return mapOf(
            "userId" to uid,
            "token" to token.trim().take(512),
            "platform" to "ANDROID",
            "notificationsEnabled" to notificationsEnabled,
            "appVersion" to cleanVersion,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
    }

    fun buildUpdateTokenMap(
        token: String,
        notificationsEnabled: Boolean,
        appVersion: String = BuildConfig.VERSION_NAME
    ): Map<String, Any> {
        val cleanVersion = appVersion.trim().ifBlank { "1.0" }.take(40)
        return mapOf(
            "token" to token.trim().take(512),
            "platform" to "ANDROID",
            "notificationsEnabled" to notificationsEnabled,
            "appVersion" to cleanVersion,
            "updatedAt" to FieldValue.serverTimestamp()
        )
    }

    private fun getNamedFirestore(context: Context): FirebaseFirestore {
        return FirebaseFirestore.getInstance(context.getString(R.string.firestore_database_id))
    }

    suspend fun saveToken(
        context: Context,
        uid: String,
        token: String,
        notificationsEnabled: Boolean
    ) {
        val cleanToken = token.trim()
        if (uid.isBlank() || cleanToken.length < 10) return
        val tokenHash = hashToken(cleanToken)
        if (tokenHash.isBlank()) return

        val appContext = context.applicationContext
        val path = "users/$uid/fcm_tokens/$tokenHash"
        try {
            val prefs = WorkspacePreferences(appContext)
            prefs.saveNotificationsEnabled(uid, notificationsEnabled)
            prefs.saveLastFcmTokenHash(uid, tokenHash)

            val docRef = getNamedFirestore(appContext).document(path)
            val existingSnap = docRef.get().await()
            if (existingSnap.exists()) {
                docRef.update(buildUpdateTokenMap(cleanToken, notificationsEnabled)).await()
            } else {
                docRef.set(buildCreateTokenMap(uid, cleanToken, notificationsEnabled)).await()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Failed to persist FCM device token: ${e.message}")
            handleFirestoreError(e, OperationType.WRITE, path)
        }
    }

    suspend fun syncCurrentToken(
        context: Context,
        notificationsEnabled: Boolean
    ) {
        val uid = Firebase.auth.currentUser?.uid ?: return
        val appContext = context.applicationContext
        try {
            val token = FirebaseMessaging.getInstance().token.await()
            if (!token.isNullOrBlank()) {
                saveToken(
                    context = appContext,
                    uid = uid,
                    token = token,
                    notificationsEnabled = notificationsEnabled
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Unable to fetch current FCM registration token: ${e.message}")
        }
    }

    suspend fun updateNotificationsPreference(
        context: Context,
        uid: String,
        enabled: Boolean
    ) {
        if (uid.isBlank()) return
        val appContext = context.applicationContext
        val prefs = WorkspacePreferences(appContext)
        prefs.saveNotificationsEnabled(uid, enabled)

        val tokenHash = prefs.getLastFcmTokenHash(uid)
        if (tokenHash.isNullOrBlank()) {
            syncCurrentToken(appContext, enabled)
            return
        }

        val path = "users/$uid/fcm_tokens/$tokenHash"
        try {
            val docRef = getNamedFirestore(appContext).document(path)
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(
                    mapOf(
                        "notificationsEnabled" to enabled,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                syncCurrentToken(appContext, enabled)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Failed updating FCM token notification toggle: ${e.message}")
            handleFirestoreError(e, OperationType.UPDATE, path)
        }
    }

    suspend fun unregisterCurrentDeviceToken(context: Context) {
        val uid = Firebase.auth.currentUser?.uid ?: return
        val appContext = context.applicationContext
        val prefs = WorkspacePreferences(appContext)
        val cachedHash = prefs.getLastFcmTokenHash(uid)
        val resolvedHash = if (!cachedHash.isNullOrBlank()) {
            cachedHash
        } else {
            val liveToken = runCatching { FirebaseMessaging.getInstance().token.await() }.getOrNull()
            liveToken?.let(::hashToken)?.takeIf { it.isNotBlank() }
        }

        if (!resolvedHash.isNullOrBlank()) {
            val path = "users/$uid/fcm_tokens/$resolvedHash"
            try {
                getNamedFirestore(appContext).document(path).delete().await()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Failed removing FCM token on sign-out: ${e.message}")
                handleFirestoreError(e, OperationType.DELETE, path)
            }
        }
        prefs.saveLastFcmTokenHash(uid, null)
    }
}
