package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.ui.TeamFlowApp
import com.example.ui.theme.TeamFlowTheme
import com.example.util.InviteTokenHelper

class MainActivity : ComponentActivity() {
    private var pendingInviteToken by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pendingInviteToken = InviteTokenHelper.extractTokenFromIntent(intent)
        enableEdgeToEdge()
        setContent {
            TeamFlowTheme {
                TeamFlowApp(
                    pendingInviteToken = pendingInviteToken,
                    onSetPendingInviteToken = { pendingInviteToken = it },
                    onConsumeInviteToken = { pendingInviteToken = null }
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
    }
}
