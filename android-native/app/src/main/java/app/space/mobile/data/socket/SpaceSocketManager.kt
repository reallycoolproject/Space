package app.space.mobile.data.socket

import app.space.mobile.data.auth.TokenManager
import com.google.gson.Gson
import io.socket.client.IO
import io.socket.client.Socket
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.URI

sealed class SocketEvent {
    data class MessageReceived(val payload: JSONObject) : SocketEvent()
    data class MessageEdited(val payload: JSONObject) : SocketEvent()
    data class MessageDeleted(val payload: JSONObject) : SocketEvent()
    data class MessageReacted(val payload: JSONObject) : SocketEvent()
    data class NotificationNew(val payload: JSONObject) : SocketEvent()
    data class TypingIndicator(val payload: JSONObject) : SocketEvent()
    data class UserStatusChanged(val userId: String, val online: Boolean, val status: String?) : SocketEvent()
    data class FriendRequestReceived(val payload: JSONObject) : SocketEvent()
    data class FriendListChanged(val kind: String) : SocketEvent()
    data class NoteUpdated(val userId: String?) : SocketEvent()
    data class NoteDeleted(val userId: String?) : SocketEvent()
    data class IncomingCall(val payload: JSONObject) : SocketEvent()
    data class CallEnded(val payload: JSONObject) : SocketEvent()
    data class SpaceOrGroupUpdated(val eventName: String, val payload: JSONObject) : SocketEvent()
}

/**
 * Socket.IO realtime client passing validated JWT in `handshake.auth.token`
 * and transparently refreshing expired access tokens on socket auth rejection.
 */
class SpaceSocketManager(
    private val tokenManager: TokenManager,
    private val okHttpClient: OkHttpClient
) {
    private val scope = CoroutineScope(Dispatchers.IO)
    private val gson = Gson()
    private var socket: Socket? = null
    private var isRefreshingSocket = false

    private val _connected = MutableStateFlow(false)
    val connected = _connected.asStateFlow()

    private val _events = MutableSharedFlow<SocketEvent>(extraBufferCapacity = 64)
    val events = _events.asSharedFlow()

    fun connect() {
        val token = tokenManager.getAccessToken() ?: return
        val serverUrl = tokenManager.getServerUrl()
        disconnect()

        try {
            val options = IO.Options().apply {
                forceNew = true
                reconnection = true
                reconnectionAttempts = 10
                reconnectionDelay = 1200
                auth = mapOf("token" to token)
                callFactory = okHttpClient
                webSocketFactory = okHttpClient
            }
            val sock = IO.socket(URI.create(serverUrl), options)
            socket = sock

            sock.on(Socket.EVENT_CONNECT) {
                _connected.value = true
            }
            sock.on(Socket.EVENT_DISCONNECT) {
                _connected.value = false
            }
            sock.on(Socket.EVENT_CONNECT_ERROR) { args ->
                _connected.value = false
                val msg = args.firstOrNull()?.toString() ?: ""
                if (msg.contains("Invalid token", ignoreCase = true) && !isRefreshingSocket) {
                    attemptSilentRefreshAndReconnect()
                }
            }

            sock.on("message:receive") { args ->
                (args.firstOrNull() as? JSONObject)?.let { _events.tryEmit(SocketEvent.MessageReceived(it)) }
            }
            sock.on("message:edited") { args ->
                (args.firstOrNull() as? JSONObject)?.let { _events.tryEmit(SocketEvent.MessageEdited(it)) }
            }
            sock.on("message:deleted") { args ->
                (args.firstOrNull() as? JSONObject)?.let { _events.tryEmit(SocketEvent.MessageDeleted(it)) }
            }
            sock.on("message:reacted") { args ->
                (args.firstOrNull() as? JSONObject)?.let { _events.tryEmit(SocketEvent.MessageReacted(it)) }
            }
            sock.on("notification:new") { args ->
                (args.firstOrNull() as? JSONObject)?.let { _events.tryEmit(SocketEvent.NotificationNew(it)) }
            }
            sock.on("typing:indicator") { args ->
                (args.firstOrNull() as? JSONObject)?.let { _events.tryEmit(SocketEvent.TypingIndicator(it)) }
            }
            sock.on("user:status") { args ->
                val obj = args.firstOrNull() as? JSONObject ?: return@on
                _events.tryEmit(
                    SocketEvent.UserStatusChanged(
                        obj.optString("userId"),
                        obj.optBoolean("online", true),
                        obj.optString("status", null)
                    )
                )
            }
            sock.on("friend_request_received") { args ->
                (args.firstOrNull() as? JSONObject)?.let { _events.tryEmit(SocketEvent.FriendRequestReceived(it)) }
            }
            sock.on("note:updated") { args ->
                val obj = args.firstOrNull() as? JSONObject
                _events.tryEmit(SocketEvent.NoteUpdated(obj?.optString("userId")))
            }
            sock.on("note:deleted") { args ->
                val obj = args.firstOrNull() as? JSONObject
                _events.tryEmit(SocketEvent.NoteDeleted(obj?.optString("userId")))
            }
            listOf("friend_request_accepted", "friend_removed", "group:created", "group:settings-updated", "group:members-updated")
                .forEach { ev ->
                    sock.on(ev) { _ -> _events.tryEmit(SocketEvent.FriendListChanged(ev)) }
                }
            listOf("space:deleted", "space:member-removed", "space:updated").forEach { ev ->
                sock.on(ev) { args ->
                    val obj = (args.firstOrNull() as? JSONObject) ?: JSONObject()
                    _events.tryEmit(SocketEvent.SpaceOrGroupUpdated(ev, obj))
                }
            }
            sock.on("call:incoming") { args ->
                (args.firstOrNull() as? JSONObject)?.let { _events.tryEmit(SocketEvent.IncomingCall(it)) }
            }
            sock.on("call:ended") { args ->
                (args.firstOrNull() as? JSONObject)?.let { _events.tryEmit(SocketEvent.CallEnded(it)) }
            }

            sock.connect()
        } catch (_: Exception) {
            _connected.value = false
        }
    }

    private fun attemptSilentRefreshAndReconnect() {
        val refreshToken = tokenManager.getRefreshToken() ?: return
        isRefreshingSocket = true
        scope.launch {
            try {
                val url = "${tokenManager.getServerUrl()}/api/auth/refresh"
                val body = gson.toJson(mapOf("refreshToken" to refreshToken))
                    .toRequestBody("application/json; charset=utf-8".toMediaType())
                val req = Request.Builder().url(url).post(body).build()
                okHttpClient.newCall(req).execute().use { res ->
                    if (res.isSuccessful) {
                        val json = JSONObject(res.body?.string() ?: "{}")
                        val newToken = json.optString("token")
                        if (json.optBoolean("ok") && newToken.isNotBlank()) {
                            tokenManager.saveTokens(newToken, json.optString("refreshToken").takeIf { it.isNotBlank() })
                            connect()
                        }
                    }
                }
            } catch (_: Exception) {
            } finally {
                isRefreshingSocket = false
            }
        }
    }

    fun joinRoom(roomId: String) {
        socket?.emit("join_room", JSONObject().put("roomId", roomId))
    }

    fun leaveRoom(roomId: String) {
        socket?.emit("leave_room", JSONObject().put("roomId", roomId))
    }

    fun sendEncryptedMessage(roomId: String, encryptedContent: String, mentions: List<String> = emptyList()) {
        val payload = JSONObject()
            .put("roomId", roomId)
            .put("content", encryptedContent)
        if (mentions.isNotEmpty()) {
            payload.put("mentions", org.json.JSONArray(mentions))
        }
        socket?.emit("message:send", payload)
    }

    fun emitTyping(roomId: String, isTyping: Boolean) {
        socket?.emit(
            if (isTyping) "typing:start" else "typing:stop",
            JSONObject().put("roomId", roomId)
        )
    }

    fun emitCallEvent(event: String, payload: JSONObject) {
        socket?.emit(event, payload)
    }

    fun disconnect() {
        socket?.off()
        socket?.disconnect()
        socket = null
        _connected.value = false
    }
}
