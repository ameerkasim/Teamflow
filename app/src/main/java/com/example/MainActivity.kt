package com.example

import android.content.Intent
import android.os.Bundle
import android.graphics.Color as AndroidColor
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.notifications.FcmPayloadParser
import com.example.notifications.NotificationNavigationTarget
import com.example.ui.TeamFlowApp
import com.example.ui.theme.TeamFlowTheme
import com.example.util.InviteTokenHelper

class MainActivity : ComponentActivity() {
    private var pendingInviteToken by mutableStateOf<String?>(null)
    private var pendingNotificationTarget by mutableStateOf<NotificationNavigationTarget?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pendingInviteToken = InviteTokenHelper.extractTokenFromIntent(intent)
        pendingNotificationTarget = FcmPayloadParser.extractNavigationTarget(intent)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(
                AndroidColor.TRANSPARENT,
                AndroidColor.TRANSPARENT
            ),
            navigationBarStyle = SystemBarStyle.light(
                AndroidColor.TRANSPARENT,
                AndroidColor.TRANSPARENT
            )
        )
        setContent {
            TeamFlowTheme {
                TeamFlowApp(
                    pendingInviteToken = pendingInviteToken,
                    onSetPendingInviteToken = { pendingInviteToken = it },
                    onConsumeInviteToken = { pendingInviteToken = null },
                    pendingNotificationTarget = pendingNotificationTarget,
                    onConsumeNotificationTarget = { pendingNotificationTarget = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        InviteTokenHelper.extractTokenFromIntent(intent)?.let { token ->
            pendingInviteToken = token
        }
        FcmPayloadParser.extractNavigationTarget(intent)?.let { target ->
            pendingNotificationTarget = target
        }
    }
}
