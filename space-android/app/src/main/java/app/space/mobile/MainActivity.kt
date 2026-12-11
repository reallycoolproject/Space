package app.space.mobile

import android.os.Bundle
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import app.space.mobile.ui.SpaceApp
import app.space.mobile.ui.SpaceViewModel
import app.space.mobile.ui.theme.SpaceTheme

class MainActivity : ComponentActivity() {
    private val viewModel: SpaceViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        handleAlertIntent(intent)
        setContent {
            val state by viewModel.state.collectAsState()
            SpaceTheme(themeId = state.themeId, textScale = state.textScale) {
                SpaceApp(state = state, actions = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleAlertIntent(intent)
    }

    private fun handleAlertIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.getBooleanExtra(LocalAlerts.EXTRA_END_CALL, false)) {
            viewModel.endActiveCallFromAlert()
            intent.removeExtra(LocalAlerts.EXTRA_END_CALL)
            return
        }
        when (intent.getStringExtra(LocalAlerts.EXTRA_KIND)) {
            "call" -> {
                val callId = intent.getStringExtra(LocalAlerts.EXTRA_CALL_ID).orEmpty()
                viewModel.showIncomingCallFromAlert(
                    callId = callId,
                    callerId = intent.getStringExtra(LocalAlerts.EXTRA_CALLER_ID).orEmpty(),
                    callerName = intent.getStringExtra(LocalAlerts.EXTRA_CALLER_NAME).orEmpty(),
                    media = intent.getStringExtra(LocalAlerts.EXTRA_MEDIA) ?: "audio",
                )
                when (intent.getStringExtra(LocalAlerts.EXTRA_CALL_ACTION)) {
                    "accept" -> viewModel.respondToCallAlert(callId, accept = true)
                    "decline" -> viewModel.respondToCallAlert(callId, accept = false)
                }
                intent.removeExtra(LocalAlerts.EXTRA_CALL_ACTION)
            }
            "message" -> {
                val roomId = intent.getStringExtra(LocalAlerts.EXTRA_ROOM_ID).orEmpty()
                if (roomId.isNotBlank()) {
                    viewModel.openNotification(
                        app.space.mobile.ui.NotificationSummary(
                            id = intent.getStringExtra(LocalAlerts.EXTRA_NOTIFICATION_ID).orEmpty(),
                            title = intent.getStringExtra(LocalAlerts.EXTRA_TITLE) ?: "Space",
                            body = intent.getStringExtra(LocalAlerts.EXTRA_BODY).orEmpty(),
                            timestamp = System.currentTimeMillis(),
                            read = true,
                            roomId = roomId,
                        )
                    )
                }
            }
            "friend_request" -> viewModel.selectDestination(app.space.mobile.ui.AppDestination.MESSAGES)
        }
        intent.removeExtra(LocalAlerts.EXTRA_KIND)
    }
}
