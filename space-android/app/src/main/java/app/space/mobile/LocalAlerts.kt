package app.space.mobile

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import android.Manifest
import android.content.pm.PackageManager
import java.util.concurrent.atomic.AtomicInteger
import java.util.LinkedHashMap

object LocalAlerts {
    private const val MESSAGE_CHANNEL = "space_messages"
    private const val MESSAGE_SILENT_CHANNEL = "space_messages_silent"
    private const val CALL_CHANNEL = "space_calls"
    private const val CALL_SILENT_CHANNEL = "space_calls_silent"
    private const val ACTIVE_CALL_CHANNEL = "space_active_call"
    private val notificationIds = AtomicInteger(1)
    private val recentAlerts = LinkedHashMap<String, Long>()

    const val EXTRA_KIND = "space.alert.kind"
    const val EXTRA_ROOM_ID = "space.alert.room"
    const val EXTRA_NOTIFICATION_ID = "space.alert.notification"
    const val EXTRA_CALL_ID = "space.alert.call"
    const val EXTRA_CALLER_ID = "space.alert.caller"
    const val EXTRA_CALLER_NAME = "space.alert.callerName"
    const val EXTRA_MEDIA = "space.alert.media"
    const val EXTRA_CALL_ACTION = "space.alert.callAction"
    const val EXTRA_END_CALL = "space.alert.endCall"
    const val EXTRA_TITLE = "space.alert.title"
    const val EXTRA_BODY = "space.alert.body"

    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java)
        val sound = android.provider.Settings.System.DEFAULT_NOTIFICATION_URI
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        listOf(
            NotificationChannel(MESSAGE_CHANNEL, "Messages", NotificationManager.IMPORTANCE_DEFAULT),
            NotificationChannel(MESSAGE_SILENT_CHANNEL, "Messages (silent)", NotificationManager.IMPORTANCE_DEFAULT),
            NotificationChannel(CALL_CHANNEL, "Incoming calls", NotificationManager.IMPORTANCE_HIGH),
            NotificationChannel(CALL_SILENT_CHANNEL, "Incoming calls (silent)", NotificationManager.IMPORTANCE_HIGH),
            NotificationChannel(ACTIVE_CALL_CHANNEL, "Active call", NotificationManager.IMPORTANCE_LOW),
        ).forEach { channel ->
            val audible = channel.id == MESSAGE_CHANNEL || channel.id == CALL_CHANNEL
            channel.setSound(if (audible) sound else null, if (audible) attributes else null)
            manager.createNotificationChannel(channel)
        }
    }

    fun activeCallNotification(context: Context, title: String, videoEnabled: Boolean): Notification {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val endIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_END_CALL, true)
        }
        val endPendingIntent = PendingIntent.getActivity(
            context,
            7432,
            endIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return Notification.Builder(context, ACTIVE_CALL_CHANNEL)
            .setSmallIcon(android.R.drawable.stat_notify_chat)
            .setContentTitle("Space call")
            .setContentText(if (videoEnabled) "$title · Camera on" else "$title · Connected")
            .setCategory(Notification.CATEGORY_CALL)
            .setOngoing(true)
            .setContentIntent(pendingIntent)
            .addAction(
                Notification.Action.Builder(
                    android.R.drawable.ic_menu_close_clear_cancel,
                    "End call",
                    endPendingIntent,
                ).build(),
            )
            .build()
    }

    fun message(
        context: Context,
        title: String,
        body: String,
        soundEnabled: Boolean,
        notificationKey: String? = null,
        roomId: String? = null,
        kind: String = "message",
    ) {
        if (notificationKey != null && !claimAlert(notificationKey)) return
        val app = context.applicationContext as? SpaceApplication ?: return
        if (app.isAppForeground) {
            if (soundEnabled) playInAppTone()
            return
        }
        post(
            context,
            title,
            body,
            if (soundEnabled) MESSAGE_CHANNEL else MESSAGE_SILENT_CHANNEL,
            false,
            mapOf(
                EXTRA_KIND to kind,
                EXTRA_NOTIFICATION_ID to notificationKey,
                EXTRA_ROOM_ID to roomId,
                EXTRA_TITLE to title,
                EXTRA_BODY to body,
            ),
        )
    }

    fun incomingCall(
        context: Context,
        title: String,
        body: String,
        soundEnabled: Boolean,
        callId: String,
        callerId: String,
        callerName: String,
        media: String,
    ) {
        if (!claimAlert("call:$callId")) return
        val app = context.applicationContext as? SpaceApplication ?: return
        if (app.isAppForeground) return
        post(
            context,
            title,
            body,
            if (soundEnabled) CALL_CHANNEL else CALL_SILENT_CHANNEL,
            true,
            mapOf(
                EXTRA_KIND to "call",
                EXTRA_CALL_ID to callId,
                EXTRA_CALLER_ID to callerId,
                EXTRA_CALLER_NAME to callerName,
                EXTRA_MEDIA to media,
                EXTRA_TITLE to title,
                EXTRA_BODY to body,
            ),
        )
    }

    private fun post(
        context: Context,
        title: String,
        body: String,
        channelId: String,
        isCall: Boolean,
        extras: Map<String, String?>,
    ) {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            extras.forEach { (key, value) -> if (value != null) putExtra(key, value) }
        }
        val notificationId = notificationIds.getAndIncrement()
        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(context, channelId)
        } else {
            Notification.Builder(context).apply {
                if (!channelId.endsWith("_silent")) setSound(android.provider.Settings.System.DEFAULT_NOTIFICATION_URI)
                setDefaults(Notification.DEFAULT_VIBRATE)
                if (isCall) setPriority(Notification.PRIORITY_MAX)
            }
        }
        if (isCall) {
            val callId = extras[EXTRA_CALL_ID].orEmpty()
            val accept = callActionPendingIntent(context, extras, callId, "accept", notificationId + 1)
            val decline = callActionPendingIntent(context, extras, callId, "decline", notificationId + 2)
            builder.addAction(
                Notification.Action.Builder(android.R.drawable.ic_menu_call, "Accept", accept).build(),
            )
            builder.addAction(
                Notification.Action.Builder(android.R.drawable.ic_menu_close_clear_cancel, "Decline", decline).build(),
            )
        }
        val notification = builder
            .setSmallIcon(android.R.drawable.stat_notify_chat)
            .setContentTitle(title)
            .setContentText(body)
            .setCategory(if (isCall) Notification.CATEGORY_CALL else Notification.CATEGORY_MESSAGE)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()
        manager.notify(notificationId, notification)
    }

    private fun callActionPendingIntent(
        context: Context,
        extras: Map<String, String?>,
        callId: String,
        action: String,
        requestCode: Int,
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            extras.forEach { (key, value) -> if (value != null) putExtra(key, value) }
            putExtra(EXTRA_CALL_ACTION, action)
        }
        return PendingIntent.getActivity(
            context,
            requestCode xor callId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun claimAlert(key: String): Boolean = synchronized(recentAlerts) {
        val now = System.currentTimeMillis()
        val previous = recentAlerts[key]
        if (previous != null && now - previous < 60_000) return@synchronized false
        recentAlerts[key] = now
        val expired = recentAlerts.filterValues { now - it >= 60_000 }.keys
        expired.forEach(recentAlerts::remove)
        while (recentAlerts.size > 200) recentAlerts.remove(recentAlerts.keys.first())
        true
    }

    private fun playInAppTone() {
        try {
            val tone = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 65)
            tone.startTone(ToneGenerator.TONE_PROP_ACK, 160)
            Handler(Looper.getMainLooper()).postDelayed({ tone.release() }, 250)
        } catch (error: RuntimeException) {
            Log.e("SpaceAlerts", "Could not play the in-app notification tone.", error)
        }
    }
}
