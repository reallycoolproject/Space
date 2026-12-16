package app.space.mobile.data.socket

import app.space.mobile.BuildConfig
import app.space.mobile.data.security.AndroidCredentialStore
import io.socket.client.IO
import io.socket.client.Socket
import io.socket.emitter.Emitter
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI

data class RealtimeMessage(
    val id: String?,
    val roomId: String,
    val senderId: String?,
    val senderName: String?,
    val content: String,
    val raw: JSONObject
)

data class TypingUpdate(val roomId: String, val userId: String?, val username: String?, val isTyping: Boolean)

data class RealtimeEvent(val name: String, val payload: JSONObject)

class SpaceRealtimeClient(
    private val credentials: AndroidCredentialStore,
    serverUrl: String = BuildConfig.DEFAULT_SERVER_URL
) {
    private val socket: Socket
    private val socketOptions: IO.Options
    private val listenerLock = Any()
    private val listeners = mutableMapOf<String, MutableList<Emitter.Listener>>()

    init {
        val session = credentials.activeSession()
            ?: throw IllegalStateException("An authenticated session is required for realtime")
        val options = IO.Options.builder()
            .setAuth(mapOf("token" to session.accessToken))
            .setReconnection(true)
            .setReconnectionAttempts(Int.MAX_VALUE)
            .setReconnectionDelay(1_000L)
            .setReconnectionDelayMax(30_000L)
            .build()
        socketOptions = options
        socket = IO.socket(URI(serverUrl.trimEnd('/')), options)
    }

    fun connect() {
        socket.connect()
    }

    fun isConnected(): Boolean = socket.connected()

    fun updateAccessToken() {
        val token = credentials.accessToken()
            ?: throw IllegalStateException("No active access token")
        socketOptions.auth = mapOf("token" to token)
        socket.disconnect()
        socket.connect()
    }

    fun joinRoom(roomId: String) = emit("join_room", JSONObject().put("roomId", roomId))

    fun leaveRoom(roomId: String) = emit("leave_room", JSONObject().put("roomId", roomId))

    fun sendMessage(roomId: String, encryptedContent: String) =
        emit("message:send", JSONObject().put("roomId", roomId).put("content", encryptedContent))

    fun startTyping(roomId: String) = emit("typing:start", JSONObject().put("roomId", roomId))

    fun stopTyping(roomId: String) = emit("typing:stop", JSONObject().put("roomId", roomId))

    fun checkOnlineStatus(userId: String) =
        emit("check_online_status", JSONObject().put("userId", userId))

    fun onConnect(listener: () -> Unit): AutoCloseable =
        listenRaw(Socket.EVENT_CONNECT) { listener() }

    fun onDisconnect(listener: (String?) -> Unit): AutoCloseable =
        listenRaw(Socket.EVENT_DISCONNECT) { arguments ->
            listener(arguments.firstOrNull()?.toString())
        }

    fun onConnectError(listener: (String?) -> Unit): AutoCloseable =
        listenRaw(Socket.EVENT_CONNECT_ERROR) { arguments ->
            listener(arguments.firstOrNull()?.toString())
        }

    fun onMessageReceived(listener: (RealtimeMessage) -> Unit): AutoCloseable =
        listen("message:receive") { payload ->
            listener(
                RealtimeMessage(
                    id = payload.optNullableString("id"),
                    roomId = payload.optString("roomId"),
                    senderId = payload.optNullableString("senderId"),
                    senderName = payload.optNullableString("senderName"),
                    content = payload.optString("content"),
                    raw = payload
                )
            )
        }

    fun onTyping(listener: (TypingUpdate) -> Unit): AutoCloseable =
        listen("typing:indicator") { payload ->
            listener(
                TypingUpdate(
                    roomId = payload.optString("roomId"),
                    userId = payload.optNullableString("userId"),
                    username = payload.optNullableString("username"),
                    isTyping = payload.optBoolean("isTyping")
                )
            )
        }

    fun onNotification(listener: (RealtimeEvent) -> Unit): AutoCloseable =
        onEvent("notification:new", listener)

    fun onMessageEvent(eventName: String, listener: (RealtimeEvent) -> Unit): AutoCloseable {
        require(eventName.startsWith("message:")) { "Message events must use the message: namespace" }
        return onEvent(eventName, listener)
    }

    fun onCallEvent(eventName: String, listener: (RealtimeEvent) -> Unit): AutoCloseable {
        require(eventName.startsWith("call:")) { "Call events must use the call: namespace" }
        return onEvent(eventName, listener)
    }

    fun onVoiceEvent(eventName: String, listener: (RealtimeEvent) -> Unit): AutoCloseable {
        require(eventName.startsWith("voice:")) { "Voice events must use the voice: namespace" }
        return onEvent(eventName, listener)
    }

    fun onSpaceEvent(eventName: String, listener: (RealtimeEvent) -> Unit): AutoCloseable {
        require(eventName.startsWith("space:")) { "Space events must use the space: namespace" }
        return onEvent(eventName, listener)
    }

    fun startCall(roomId: String, media: String = "audio", inviteUserIds: List<String> = emptyList()) =
        emit("call:start", JSONObject().put("roomId", roomId).put("media", media)
            .put("inviteUserIds", JSONArray(inviteUserIds)))

    fun acceptCall(callId: String) = emit("call:accept", JSONObject().put("callId", callId))

    fun declineCall(callId: String) = emit("call:decline", JSONObject().put("callId", callId))

    fun endCall(callId: String) = emit("call:end", JSONObject().put("callId", callId))

    fun callSignal(callId: String, targetUserId: String, signal: JSONObject) =
        emit("call:signal", JSONObject().put("callId", callId)
            .put("targetUserId", targetUserId).put("signal", signal))

    fun callState(
        callId: String,
        muted: Boolean? = null,
        deafened: Boolean? = null,
        camera: Boolean? = null,
        screen: Boolean? = null
    ) = emit("call:state", JSONObject().put("callId", callId)
        .putNullable("muted", muted).putNullable("deafened", deafened)
        .putNullable("camera", camera).putNullable("screen", screen))

    fun reconnectCall(callId: String) = emit("call:reconnect", JSONObject().put("callId", callId))

    fun joinVoice(spaceId: String, channelId: String, muted: Boolean = false, deafened: Boolean = false) =
        emit("voice:join", JSONObject().put("spaceId", spaceId).put("channelId", channelId)
            .put("muted", muted).put("deafened", deafened))

    fun leaveVoice(spaceId: String, channelId: String) =
        emit("voice:leave", JSONObject().put("spaceId", spaceId).put("channelId", channelId))

    fun voiceSpeaking(spaceId: String, channelId: String, speaking: Boolean) =
        emit("voice:speaking", JSONObject().put("spaceId", spaceId)
            .put("channelId", channelId).put("speaking", speaking))

    fun voiceState(
        spaceId: String,
        channelId: String,
        muted: Boolean? = null,
        deafened: Boolean? = null,
        camera: Boolean? = null,
        screen: Boolean? = null
    ) = emit("voice:state", JSONObject().put("spaceId", spaceId).put("channelId", channelId)
        .putNullable("muted", muted).putNullable("deafened", deafened)
        .putNullable("camera", camera).putNullable("screen", screen))

    fun voiceSignal(spaceId: String, channelId: String, targetUserId: String, signal: JSONObject) =
        emit("voice:signal", JSONObject().put("spaceId", spaceId).put("channelId", channelId)
            .put("targetUserId", targetUserId).put("signal", signal))

    fun reconnectVoice(spaceId: String, channelId: String) =
        emit("voice:reconnect", JSONObject().put("spaceId", spaceId).put("channelId", channelId))

    fun close() {
        synchronized(listenerLock) {
            listeners.forEach { (event, callbacks) -> callbacks.forEach { socket.off(event, it) } }
            listeners.clear()
        }
        socket.disconnect()
        socket.close()
    }

    private fun onEvent(eventName: String, listener: (RealtimeEvent) -> Unit): AutoCloseable =
        listen(eventName) { listener(RealtimeEvent(eventName, it)) }

    private fun listen(eventName: String, callback: (JSONObject) -> Unit): AutoCloseable =
        listenRaw(eventName) { arguments ->
            val value = arguments.firstOrNull() as? JSONObject ?: JSONObject()
            callback(value)
        }

    private fun listenRaw(eventName: String, callback: (Array<out Any?>) -> Unit): AutoCloseable {
        val adapter = Emitter.Listener { arguments ->
            callback(arguments)
        }
        synchronized(listenerLock) {
            listeners.getOrPut(eventName) { mutableListOf() }.add(adapter)
        }
        socket.on(eventName, adapter)
        return AutoCloseable {
            synchronized(listenerLock) {
                listeners[eventName]?.let { callbacks ->
                    callbacks.remove(adapter)
                    if (callbacks.isEmpty()) listeners.remove(eventName)
                }
                socket.off(eventName, adapter)
            }
        }
    }

    private fun emit(eventName: String, payload: JSONObject) {
        check(socket.connected()) { "Realtime socket is disconnected" }
        socket.emit(eventName, payload)
    }

    private fun JSONObject.optNullableString(key: String): String? =
        if (!has(key) || isNull(key)) null else optString(key)

    private fun JSONObject.putNullable(name: String, value: Boolean?): JSONObject =
        apply { if (value != null) put(name, value) }
}
