package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.util.InviteTokenHelper
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

private val Context.teamFlowDataStore: DataStore<Preferences> by preferencesDataStore(name = "teamflow_prefs")

class WorkspacePreferences(private val context: Context) {
    private val appContext = context.applicationContext
    private val fastPrefs by lazy {
        appContext.getSharedPreferences(FAST_PREFS_NAME, Context.MODE_PRIVATE)
    }

    private fun activeTeamKey(uid: String) = stringPreferencesKey("active_team_id_$uid")
    private fun appDownloadUrlKey(teamId: String) = stringPreferencesKey("app_download_url_$teamId")
    private fun notificationsEnabledKey(uid: String) = booleanPreferencesKey("notifications_enabled_$uid")
    private fun notifPermissionPromptedKey(uid: String) = booleanPreferencesKey("notif_permission_prompted_$uid")
    private fun lastFcmTokenHashKey(uid: String) = stringPreferencesKey("last_fcm_token_hash_$uid")

    fun observeActiveTeamId(uid: String): Flow<String?> {
        if (uid.isBlank()) return flowOf(null)
        val key = activeTeamKey(uid)
        return appContext.teamFlowDataStore.data.map { prefs ->
            prefs[key]?.takeIf { it.isNotBlank() }
        }
    }

    suspend fun saveActiveTeamId(uid: String, teamId: String?) {
        if (uid.isBlank()) return
        val key = activeTeamKey(uid)
        appContext.teamFlowDataStore.edit { prefs ->
            if (teamId.isNullOrBlank()) {
                prefs.remove(key)
            } else {
                prefs[key] = teamId
            }
        }
    }

    fun observeAppDownloadUrl(teamId: String): Flow<String> {
        if (teamId.isBlank()) return flowOf(InviteTokenHelper.DEFAULT_APP_DOWNLOAD_URL)
        val key = appDownloadUrlKey(teamId)
        return appContext.teamFlowDataStore.data.map { prefs ->
            InviteTokenHelper.normalizeAppDownloadUrl(prefs[key])
        }
    }

    suspend fun saveAppDownloadUrl(teamId: String, url: String?) {
        if (teamId.isBlank()) return
        val key = appDownloadUrlKey(teamId)
        val clean = url?.trim().orEmpty()
        appContext.teamFlowDataStore.edit { prefs ->
            if (clean.isBlank()) {
                prefs.remove(key)
            } else {
                prefs[key] = InviteTokenHelper.normalizeAppDownloadUrl(clean)
            }
        }
    }

    fun observeNotificationsEnabled(uid: String): Flow<Boolean> {
        if (uid.isBlank()) return flowOf(true)
        val key = notificationsEnabledKey(uid)
        return appContext.teamFlowDataStore.data.map { prefs ->
            prefs[key] ?: true
        }
    }

    suspend fun isNotificationsEnabledSync(uid: String): Boolean {
        if (uid.isBlank()) return true
        val key = notificationsEnabledKey(uid)
        return appContext.teamFlowDataStore.data.firstOrNull()?.get(key) ?: true
    }

    fun isNotificationsEnabledFast(uid: String): Boolean {
        if (uid.isBlank()) return true
        return fastPrefs.getBoolean("$FAST_KEY_NOTIF_PREFIX$uid", true)
    }

    fun saveNotificationsEnabledFast(uid: String, enabled: Boolean) {
        if (uid.isBlank()) return
        fastPrefs.edit().putBoolean("$FAST_KEY_NOTIF_PREFIX$uid", enabled).apply()
    }

    suspend fun saveNotificationsEnabled(uid: String, enabled: Boolean) {
        if (uid.isBlank()) return
        saveNotificationsEnabledFast(uid, enabled)
        val key = notificationsEnabledKey(uid)
        appContext.teamFlowDataStore.edit { prefs ->
            prefs[key] = enabled
        }
    }

    suspend fun hasPromptedNotificationPermission(uid: String): Boolean {
        if (uid.isBlank()) return true
        val key = notifPermissionPromptedKey(uid)
        return appContext.teamFlowDataStore.data.firstOrNull()?.get(key) ?: false
    }

    suspend fun markNotificationPermissionPrompted(uid: String) {
        if (uid.isBlank()) return
        val key = notifPermissionPromptedKey(uid)
        appContext.teamFlowDataStore.edit { prefs ->
            prefs[key] = true
        }
    }

    suspend fun getLastFcmTokenHash(uid: String): String? {
        if (uid.isBlank()) return null
        val key = lastFcmTokenHashKey(uid)
        return appContext.teamFlowDataStore.data.firstOrNull()?.get(key)?.takeIf { it.isNotBlank() }
    }

    suspend fun saveLastFcmTokenHash(uid: String, tokenHash: String?) {
        if (uid.isBlank()) return
        val key = lastFcmTokenHashKey(uid)
        appContext.teamFlowDataStore.edit { prefs ->
            if (tokenHash.isNullOrBlank()) {
                prefs.remove(key)
            } else {
                prefs[key] = tokenHash
            }
        }
    }

    fun savePendingFcmToken(token: String?) {
        val clean = token?.trim().orEmpty()
        if (clean.length < 10) {
            fastPrefs.edit().remove(FAST_KEY_PENDING_TOKEN).apply()
        } else {
            fastPrefs.edit().putString(FAST_KEY_PENDING_TOKEN, clean).apply()
        }
    }

    fun getPendingFcmToken(): String? {
        return fastPrefs.getString(FAST_KEY_PENDING_TOKEN, null)?.takeIf { it.isNotBlank() }
    }

    fun consumePendingFcmToken(): String? {
        val pending = getPendingFcmToken() ?: return null
        fastPrefs.edit().remove(FAST_KEY_PENDING_TOKEN).apply()
        return pending
    }

    companion object {
        private const val FAST_PREFS_NAME = "teamflow_fast_notif_prefs"
        private const val FAST_KEY_NOTIF_PREFIX = "notifications_enabled_"
        private const val FAST_KEY_PENDING_TOKEN = "pending_fcm_token"
    }
}
