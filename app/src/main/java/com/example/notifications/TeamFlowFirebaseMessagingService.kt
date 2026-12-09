package com.example.notifications

import android.util.Log
import com.example.data.local.WorkspacePreferences
import com.example.util.LocalNotificationHelper
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class TeamFlowFirebaseMessagingService : FirebaseMessagingService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        val prefs = WorkspacePreferences(applicationContext)
        val uid = Firebase.auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            prefs.savePendingFcmToken(token)
            return
        }
        serviceScope.launch {
            val enabled = prefs.isNotificationsEnabledSync(uid)
            FcmTokenManager.saveToken(
                context = applicationContext,
                uid = uid,
                token = token,
                notificationsEnabled = enabled
            )
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val payload = FcmPayloadParser.parseDataPayload(
            data = message.data,
            fallbackTitle = message.notification?.title,
            fallbackBody = message.notification?.body
        ) ?: return

        val uid = Firebase.auth.currentUser?.uid
        if (uid != null && !WorkspacePreferences(applicationContext).isNotificationsEnabledFast(uid)) {
            Log.d(TAG, "Suppressing foreground FCM alert; user disabled workspace alerts")
            return
        }
        val systemId = (payload.notificationId.ifBlank {
            "${payload.teamId}_${payload.taskId}_${payload.title}"
        }).hashCode()
        LocalNotificationHelper.showSystemAlert(
            context = applicationContext,
            notificationId = systemId,
            title = payload.title,
            message = payload.body,
            channelId = payload.channelId,
            notificationDocId = payload.notificationId.takeIf { it.isNotBlank() },
            teamId = payload.teamId.takeIf { it.isNotBlank() },
            taskId = payload.taskId.takeIf { it.isNotBlank() },
            type = payload.type.takeIf { it.isNotBlank() },
            targetType = payload.targetType.takeIf { it.isNotBlank() },
            senderName = payload.actorName
        )
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "TeamFlowFcmService"
    }
}
