package app.space.mobile

import android.util.Log
import app.space.mobile.data.network.SpaceApiClient
import app.space.mobile.data.security.AndroidCredentialStore
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class SpaceFirebaseMessagingService : FirebaseMessagingService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNewToken(token: String) {
        val settings = getSharedPreferences("space_settings_v2", MODE_PRIVATE)
        settings
            .edit()
            .putString("fcm_token", token)
            .apply()
        val credentials = AndroidCredentialStore(this)
        if (credentials.accessToken().isNullOrBlank()) return
        serviceScope.launch {
            try {
                val serverUrl = settings.getString("server_url", BuildConfig.DEFAULT_SERVER_URL).orEmpty()
                SpaceApiClient(credentials, serverUrl).registerPushToken(token)
            } catch (error: Exception) {
                Log.e("SpaceFirebase", "Could not register the refreshed push token.", error)
            }
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val data = message.data
        val settings = getSharedPreferences("space_settings_v2", MODE_PRIVATE)
        if (!settings.getBoolean("desktopNotifications", true)) return
        val title = data["title"] ?: "Space"
        val body = data["body"].orEmpty()
        when (data["kind"]) {
            "call" -> {
                if (!settings.getBoolean("callNotifications", true)) return
                val callId = data["callId"] ?: return
                val callerId = data["callerId"].orEmpty()
                val callerName = body.substringAfter("Call from ", body)
                LocalAlerts.incomingCall(
                    this,
                    title,
                    body,
                    soundEnabled = settings.getBoolean("soundEnabled", true),
                    callId = callId,
                    callerId = callerId,
                    callerName = callerName,
                    media = data["media"] ?: "audio",
                )
            }
            "friend_request" -> {
                if (!settings.getBoolean("friendRequestNotifications", true)) return
                LocalAlerts.message(
                    this,
                    title,
                    body,
                    soundEnabled = settings.getBoolean("soundEnabled", true),
                    notificationKey = "friend:${data["callerId"].orEmpty()}",
                    kind = "friend_request",
                )
            }
            else -> {
                if (!settings.getBoolean("messageNotifications", true)) return
                if (settings.getBoolean("mentionsOnly", false) && data["notificationType"] != "mention") return
                LocalAlerts.message(
                    this,
                    title,
                    body,
                    soundEnabled = settings.getBoolean("soundEnabled", true),
                    notificationKey = data["notificationId"],
                    roomId = data["roomId"],
                    kind = data["kind"] ?: "message",
                )
            }
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }
}
