package app.space.mobile.calls

import android.content.Context
import app.space.mobile.data.network.SpaceApiService
import app.space.mobile.data.socket.SpaceSocketManager
import io.livekit.android.LiveKit
import io.livekit.android.events.RoomEvent
import io.livekit.android.events.collect
import io.livekit.android.room.Room
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject

data class ActiveCallUiState(
    val active: Boolean = false,
    val roomId: String = "",
    val label: String = "",
    val isVideo: Boolean = false,
    val micEnabled: Boolean = true,
    val speakerEnabled: Boolean = true,
    val cameraEnabled: Boolean = false,
    val participants: List<String> = emptyList(),
    val statusText: String = "Connecting..."
)

class SpaceCallManager(
    private val context: Context,
    private val api: SpaceApiService,
    private val socketManager: SpaceSocketManager
) {
    private val scope = CoroutineScope(Dispatchers.Main.immediate)
    private var liveKitRoom: Room? = null

    private val _state = MutableStateFlow(ActiveCallUiState())
    val state = _state.asStateFlow()

    fun joinCall(roomId: String, label: String, userName: String, withVideo: Boolean) {
        scope.launch {
            _state.value = ActiveCallUiState(
                active = true,
                roomId = roomId,
                label = label,
                isVideo = withVideo,
                micEnabled = true,
                cameraEnabled = withVideo,
                statusText = "Connecting to LiveKit..."
            )
            runCatching { SpaceCallService.start(context, label) }

            runCatching {
                val tokenRes = api.getLiveKitToken(mapOf("roomName" to roomId, "userName" to userName))
                val lkToken = tokenRes.token ?: error(tokenRes.message ?: "No LiveKit token returned")
                val room = LiveKit.create(context)
                liveKitRoom = room

                launch {
                    room.events.collect { event ->
                        if (event is RoomEvent.ParticipantConnected || event is RoomEvent.ParticipantDisconnected) {
                            val names = room.remoteParticipants.values.mapNotNull { it.name ?: it.identity?.value }
                            _state.value = _state.value.copy(participants = names)
                        }
                    }
                }

                room.connect(LIVEKIT_URL, lkToken)
                room.localParticipant.setMicrophoneEnabled(true)
                if (withVideo) {
                    room.localParticipant.setCameraEnabled(true)
                }

                val names = room.remoteParticipants.values.mapNotNull { it.name ?: it.identity?.value }
                _state.value = _state.value.copy(
                    statusText = "Connected",
                    participants = names
                )

                socketManager.emitCallEvent(
                    "call:invite",
                    JSONObject().put("roomId", roomId).put("media", if (withVideo) "video" else "audio")
                )
            }.onFailure { err ->
                _state.value = _state.value.copy(statusText = "Call failed: ${err.message}")
            }
        }
    }

    fun toggleMic() {
        val next = !_state.value.micEnabled
        _state.value = _state.value.copy(micEnabled = next)
        scope.launch {
            runCatching { liveKitRoom?.localParticipant?.setMicrophoneEnabled(next) }
        }
    }

    fun toggleCamera() {
        val next = !_state.value.cameraEnabled
        _state.value = _state.value.copy(cameraEnabled = next, isVideo = next)
        scope.launch {
            runCatching { liveKitRoom?.localParticipant?.setCameraEnabled(next) }
        }
    }

    fun endCall() {
        val currentRoom = _state.value.roomId
        runCatching { liveKitRoom?.disconnect() }
        liveKitRoom = null
        runCatching { SpaceCallService.stop(context) }
        if (currentRoom.isNotBlank()) {
            socketManager.emitCallEvent("call:end", JSONObject().put("roomId", currentRoom))
        }
        _state.value = ActiveCallUiState(active = false)
    }

    companion object {
        const val LIVEKIT_URL = "wss://space-e99bkuh6.livekit.cloud"
    }
}
