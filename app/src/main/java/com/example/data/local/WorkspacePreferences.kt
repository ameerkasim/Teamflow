package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.util.InviteTokenHelper
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

private val Context.teamFlowDataStore: DataStore<Preferences> by preferencesDataStore(name = "teamflow_prefs")

class WorkspacePreferences(private val context: Context) {
    private val appContext = context.applicationContext

    private fun activeTeamKey(uid: String) = stringPreferencesKey("active_team_id_$uid")
    private fun appDownloadUrlKey(teamId: String) = stringPreferencesKey("app_download_url_$teamId")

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
}
