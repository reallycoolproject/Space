package app.space.mobile.media

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraEnumerator
import org.webrtc.CameraVideoCapturer
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.audio.JavaAudioDeviceModule
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.RtpSender
import org.webrtc.RtpTransceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoTrack
import org.webrtc.VideoSource
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.ArrayDeque

/**
 * One-engine-per-call/channel WebRTC mesh. The caller supplies authenticated ICE servers and
 * adapts [SignalSender] to SpaceRealtimeClient.callSignal or voiceSignal.
 *
 * The application remains responsible for runtime microphone/camera permissions and for
 * starting/stopping the matching realtime call or voice-channel session.
 */
class NativeWebRtcPeerEngine(
    context: Context,
    val localUserId: String,
    val session: Session,
    iceServers: List<IceServer>,
    private val signalSender: SignalSender,
    private val listener: Listener,
    private val callbackExecutor: Executor = Executor { command ->
        Handler(Looper.getMainLooper()).post(command)
    },
    initiallyMuted: Boolean = false,
    private val initiallyCameraEnabled: Boolean = false
) : AutoCloseable {

    sealed class Session {
        data class Call(val callId: String) : Session()
        data class Voice(val spaceId: String, val channelId: String) : Session()
    }

    /** Supply server URLs and credentials from authenticated server configuration. */
    data class IceServer(
        val urls: List<String>,
        val username: String? = null,
        val password: String? = null
    ) {
        init {
            require(urls.isNotEmpty()) { "An ICE server must have at least one URL" }
            require(urls.none { it.isBlank() }) { "ICE server URLs cannot be blank" }
        }
    }

    enum class AudioOutput { SYSTEM, SPEAKER, EARPIECE, WIRED_HEADSET, BLUETOOTH }
    enum class PeerState { NEW, CONNECTING, CONNECTED, DISCONNECTED, FAILED, CLOSED }

    data class LocalMediaState(
        val muted: Boolean,
        val deafened: Boolean,
        val cameraEnabled: Boolean,
        val microphoneAvailable: Boolean
    )

    data class RemoteMediaState(
        val audioEnabled: Boolean,
        val videoEnabled: Boolean,
        val audioTrack: AudioTrack?,
        val videoTrack: VideoTrack?
    )

    fun interface SignalSender {
        /** The JSON object has type offer, answer, or candidate. */
        fun send(targetUserId: String, signal: JSONObject)
    }

    interface Listener {
        fun onLocalMediaState(state: LocalMediaState) {}
        fun onRemoteMediaState(userId: String, state: RemoteMediaState) {}
        fun onPeerState(userId: String, state: PeerState) {}
        fun onError(userId: String?, message: String, cause: Throwable?) {}
    }

    private data class RemotePeer(
        val userId: String,
        val connection: PeerConnection,
        val pendingCandidates: ArrayDeque<IceCandidate> = ArrayDeque(),
        var remoteDescriptionSet: Boolean = false,
        var makingOffer: Boolean = false,
        var settingRemoteAnswer: Boolean = false,
        var ignoreOffer: Boolean = false,
        var negotiationPending: Boolean = false,
        var audioTrack: AudioTrack? = null,
        var videoTrack: VideoTrack? = null,
        var videoSender: RtpSender? = null
    )

    private val appContext = context.applicationContext
    private val worker = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "space-webrtc-engine").apply { isDaemon = true }
    }
    private val isClosed = AtomicBoolean(false)
    private val iceServerConfig = iceServers.toList()
    private val peers = linkedMapOf<String, RemotePeer>()
    private var factory: PeerConnectionFactory? = null
    @Volatile private var eglBase: EglBase? = null
    private var audioSource: AudioSource? = null
    private var audioTrack: AudioTrack? = null
    private var videoSource: VideoSource? = null
    private var videoTrack: VideoTrack? = null
    private var cameraCapturer: CameraVideoCapturer? = null
    private var surfaceTextureHelper: SurfaceTextureHelper? = null
    private var muted = initiallyMuted
    private var deafened = false
    private var cameraEnabled = false

    init {
        require(localUserId.isNotBlank()) { "localUserId cannot be blank" }
        require(session.isValid()) { "Session identifiers cannot be blank" }
        require(iceServerConfig.isNotEmpty()) { "At least one authenticated ICE server is required" }
    }

    /**
     * Reconcile the mesh to exactly these remote users. Lexicographic user-id ordering selects
     * the initial offerer; subsequent renegotiation uses WebRTC's polite/impolite glare handling.
     */
    fun start(remoteUserIds: Collection<String>) = reconcilePeers(remoteUserIds)

    fun reconcilePeers(remoteUserIds: Collection<String>) {
        val desired = remoteUserIds.asSequence()
            .filter { it.isNotBlank() && it != localUserId }
            .toSet()
        execute {
            ensureInitialized()
            peers.keys.filterNot { it in desired }.toList().forEach(::removePeer)
            desired.forEach { userId ->
                val isNewPeer = userId !in peers
                val peer = ensurePeer(userId)
                if (isNewPeer && localUserId < userId) requestNegotiation(peer)
            }
        }
    }

    /**
     * Accept one decoded signal JSON object from the authenticated realtime event handler.
     * ICE candidates arriving before the remote SDP is applied are buffered per peer.
     */
    fun receiveRemoteSignal(fromUserId: String, signal: JSONObject) {
        execute {
            ensureInitialized()
            if (fromUserId.isBlank() || fromUserId == localUserId) {
                reportError(fromUserId, "Invalid remote user identifier", null)
                return@execute
            }
            val peer = ensurePeer(fromUserId)
            val description = signal.optJSONObject("description")
            val type = description?.optString("type")
                ?: if (signal.optJSONObject("candidate") != null) "candidate" else signal.optString("type")
            when (type) {
                "candidate" -> receiveCandidate(peer, signal)
                "offer" -> receiveDescription(peer, SessionDescription.Type.OFFER, description ?: signal)
                "answer" -> receiveDescription(peer, SessionDescription.Type.ANSWER, description ?: signal)
                else -> reportError(fromUserId, "Unsupported WebRTC signal type", null)
            }
        }
    }

    fun setMuted(muted: Boolean) {
        execute {
            ensureInitialized()
            this.muted = muted
            audioTrack?.setEnabled(!muted)
            publishLocalState()
        }
    }

    fun setDeafened(deafened: Boolean) {
        execute {
            this.deafened = deafened
            peers.values.forEach { peer -> peer.audioTrack?.setVolume(if (deafened) 0.0 else 1.0) }
            publishLocalState()
        }
    }

    fun eglContext(): EglBase.Context? = eglBase?.eglBaseContext

    fun localVideoTrack(): VideoTrack? = videoTrack?.takeIf { cameraEnabled }

    /** Enables the camera lazily; microphone-only operation does not allocate camera resources. */
    fun setCameraEnabled(enabled: Boolean) {
        execute {
            ensureInitialized()
            if (enabled) {
                if (videoTrack == null) createCameraTrack()
                cameraCapturer?.let { capturer ->
                    try {
                        if (!cameraEnabled) capturer.startCapture(1280, 720, 30)
                        cameraEnabled = true
                        videoTrack?.setEnabled(true)
                        peers.values.forEach { peer ->
                            if (peer.videoSender == null) {
                                peer.videoSender = peer.connection.addTrack(
                                    videoTrack,
                                    listOf(localStreamId)
                                )
                                requestNegotiation(peer)
                            }
                        }
                    } catch (error: Throwable) {
                        cameraEnabled = false
                        videoTrack?.setEnabled(false)
                        reportError(null, "Unable to start camera capture", error)
                    }
                }
            } else {
                if (cameraEnabled) {
                    try {
                        cameraCapturer?.stopCapture()
                    } catch (error: InterruptedException) {
                        Thread.currentThread().interrupt()
                        reportError(null, "Unable to stop camera capture", error)
                    } catch (error: Throwable) {
                        reportError(null, "Unable to stop camera capture", error)
                    }
                }
                cameraEnabled = false
                videoTrack?.setEnabled(false)
            }
            publishLocalState()
        }
    }

    fun switchCamera() {
        execute {
            val capturer = cameraCapturer
            if (!cameraEnabled || capturer == null) {
                reportError(null, "Camera is not enabled", null)
                return@execute
            }
            try {
                capturer.switchCamera(object : CameraVideoCapturer.CameraSwitchHandler {
                    override fun onCameraSwitchDone(isFrontCamera: Boolean) = Unit
                    override fun onCameraSwitchError(errorDescription: String?) {
                        reportError(null, errorDescription ?: "Unable to switch camera", null)
                    }
                })
            } catch (error: Throwable) {
                reportError(null, "Unable to switch camera", error)
            }
        }
    }

    fun selectAudioOutput(audioOutput: AudioOutput) {
        execute {
            try {
                routeAudio(audioOutput)
            } catch (error: Throwable) {
                reportError(null, "Unable to select audio output", error)
            }
        }
    }

    override fun close() {
        if (!isClosed.compareAndSet(false, true)) return
        try {
            worker.execute { releaseResources() }
        } catch (_: RejectedExecutionException) {
            releaseResources()
        } finally {
            worker.shutdown()
        }
    }

    private fun execute(action: () -> Unit) {
        if (isClosed.get()) return
        try {
            worker.execute {
                if (isClosed.get()) return@execute
                try {
                    action()
                } catch (error: Throwable) {
                    reportError(null, error.message ?: "WebRTC operation failed", error)
                }
            }
        } catch (_: RejectedExecutionException) {
            if (!isClosed.get()) reportError(null, "WebRTC engine is unavailable", null)
        }
    }

    private fun ensureInitialized() {
        if (factory != null) return
        synchronized(factoryInitLock) {
            if (!factoryInitialized) {
                PeerConnectionFactory.initialize(
                    PeerConnectionFactory.InitializationOptions.builder(appContext)
                        .createInitializationOptions()
                )
                factoryInitialized = true
            }
        }
        val egl = EglBase.create()
        val videoEncoderFactory =
            DefaultVideoEncoderFactory(egl.eglBaseContext, true, true)
        val videoDecoderFactory = DefaultVideoDecoderFactory(egl.eglBaseContext)
        val audioDeviceModule = JavaAudioDeviceModule.builder(appContext).createAudioDeviceModule()
        val newFactory = PeerConnectionFactory.builder()
            .setAudioDeviceModule(audioDeviceModule)
            .setVideoEncoderFactory(videoEncoderFactory)
            .setVideoDecoderFactory(videoDecoderFactory)
            .createPeerConnectionFactory()
        eglBase = egl
        factory = newFactory
        audioSource = newFactory.createAudioSource(MediaConstraints())
        audioTrack = newFactory.createAudioTrack("$localStreamId-audio", audioSource).apply {
            setEnabled(!muted)
        }
        if (initiallyCameraEnabled) {
            createCameraTrack()
            if (cameraCapturer != null) {
                cameraCapturer?.startCapture(1280, 720, 30)
                cameraEnabled = true
                videoTrack?.setEnabled(true)
            }
        }
        publishLocalState()
    }

    private fun ensurePeer(userId: String): RemotePeer {
        peers[userId]?.let { return it }
        val peerFactory = factory ?: error("WebRTC factory is not initialized")
        val iceServers = iceServerConfig.map { server ->
            val builder = PeerConnection.IceServer.builder(server.urls)
            if (server.username != null) builder.setUsername(server.username)
            if (server.password != null) builder.setPassword(server.password)
            builder.createIceServer()
        }
        val configuration = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
        }
        val connection = peerFactory.createPeerConnection(configuration, object : PeerConnection.Observer {
            override fun onSignalingChange(state: PeerConnection.SignalingState) {
                if (state == PeerConnection.SignalingState.STABLE) execute {
                    peers[userId]?.let(::maybeNegotiate)
                }
            }

            override fun onIceConnectionChange(state: PeerConnection.IceConnectionState) {
                execute {
                    val mapped = when (state) {
                        PeerConnection.IceConnectionState.CHECKING -> PeerState.CONNECTING
                        PeerConnection.IceConnectionState.CONNECTED,
                        PeerConnection.IceConnectionState.COMPLETED -> PeerState.CONNECTED
                        PeerConnection.IceConnectionState.DISCONNECTED -> PeerState.DISCONNECTED
                        PeerConnection.IceConnectionState.FAILED -> PeerState.FAILED
                        PeerConnection.IceConnectionState.CLOSED -> PeerState.CLOSED
                        else -> PeerState.NEW
                    }
                    notifyListener { it.onPeerState(userId, mapped) }
                }
            }

            override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit
            override fun onIceGatheringChange(state: PeerConnection.IceGatheringState) = Unit

            override fun onIceCandidate(candidate: IceCandidate) {
                execute {
                    val candidatePayload = JSONObject()
                        .put("candidate", candidate.sdp)
                        .put("sdpMLineIndex", candidate.sdpMLineIndex)
                    candidate.sdpMid?.let { candidatePayload.put("sdpMid", it) }
                    val payload = JSONObject().put("candidate", candidatePayload)
                    sendSignal(userId, payload)
                }
            }

            override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>) = Unit
            override fun onAddStream(stream: MediaStream) = Unit
            override fun onRemoveStream(stream: MediaStream) = Unit
            override fun onDataChannel(channel: DataChannel) = Unit

            override fun onRenegotiationNeeded() {
                execute {
                    peers[userId]?.let {
                        if (it.remoteDescriptionSet || localUserId < userId) {
                            it.negotiationPending = true
                            maybeNegotiate(it)
                        }
                    }
                }
            }

            override fun onAddTrack(receiver: RtpReceiver, mediaStreams: Array<MediaStream>) {
                execute { updateRemoteTrack(userId, receiver.track()) }
            }

            override fun onTrack(transceiver: RtpTransceiver) {
                execute { updateRemoteTrack(userId, transceiver.receiver.track()) }
            }

            override fun onConnectionChange(state: PeerConnection.PeerConnectionState) {
                val mapped = when (state) {
                    PeerConnection.PeerConnectionState.CONNECTING -> PeerState.CONNECTING
                    PeerConnection.PeerConnectionState.CONNECTED -> PeerState.CONNECTED
                    PeerConnection.PeerConnectionState.DISCONNECTED -> PeerState.DISCONNECTED
                    PeerConnection.PeerConnectionState.FAILED -> PeerState.FAILED
                    PeerConnection.PeerConnectionState.CLOSED -> PeerState.CLOSED
                    else -> PeerState.NEW
                }
                notifyListener { it.onPeerState(userId, mapped) }
            }

            override fun onRemoveTrack(receiver: RtpReceiver) {
                execute {
                    peers[userId]?.let { peerState ->
                        if (peerState.audioTrack?.id() == receiver.track()?.id()) peerState.audioTrack = null
                        if (peerState.videoTrack?.id() == receiver.track()?.id()) peerState.videoTrack = null
                        publishRemoteState(peerState)
                    }
                }
            }
        }) ?: error("Unable to create WebRTC peer connection")
        val peer = RemotePeer(userId, connection)
        peers[userId] = peer
        connection.addTrack(audioTrack ?: error("Audio track is unavailable"), listOf(localStreamId))
        if (videoEnabledAndAvailable()) {
            peer.videoSender = connection.addTrack(videoTrack, listOf(localStreamId))
        }
        return peer
    }

    private fun requestNegotiation(peer: RemotePeer) {
        peer.negotiationPending = true
        maybeNegotiate(peer)
    }

    private fun maybeNegotiate(peer: RemotePeer) {
        if (!peer.negotiationPending || peer.makingOffer ||
            peer.connection.signalingState() != PeerConnection.SignalingState.STABLE
        ) return
        peer.negotiationPending = false
        peer.makingOffer = true
        peer.connection.createOffer(object : SdpObserver {
            override fun onCreateSuccess(description: SessionDescription) {
                postPeer(peer) {
                    peer.connection.setLocalDescription(object : SdpObserver {
                        override fun onSetSuccess() = postPeer(peer) {
                            peer.makingOffer = false
                            sendSignal(peer.userId, descriptionJson("offer", description.description))
                        }

                        override fun onCreateSuccess(description: SessionDescription) = Unit
                        override fun onCreateFailure(error: String) =
                            postPeer(peer) { failNegotiation(peer, error) }
                        override fun onSetFailure(error: String) =
                            postPeer(peer) { failNegotiation(peer, error) }
                    }, description)
                }
            }

            override fun onSetSuccess() = Unit
            override fun onCreateFailure(error: String) =
                postPeer(peer) { failNegotiation(peer, error) }
            override fun onSetFailure(error: String) =
                postPeer(peer) { failNegotiation(peer, error) }
        }, MediaConstraints())
    }

    private fun receiveDescription(
        peer: RemotePeer,
        type: SessionDescription.Type,
        signal: JSONObject
    ) {
        val sdp = signal.optString("sdp")
        if (sdp.isBlank()) {
            reportError(peer.userId, "Received SDP is empty", null)
            return
        }
        val collision = type == SessionDescription.Type.OFFER &&
            (peer.makingOffer || peer.connection.signalingState() != PeerConnection.SignalingState.STABLE)
        peer.ignoreOffer = !isPolite(peer.userId) && collision
        if (peer.ignoreOffer) return

        val remote = SessionDescription(type, sdp)
        val applyRemote = {
            peer.connection.setRemoteDescription(object : SdpObserver {
                override fun onSetSuccess() = postPeer(peer) {
                    peer.remoteDescriptionSet = true
                    peer.settingRemoteAnswer = false
                    flushCandidates(peer)
                    if (type == SessionDescription.Type.OFFER) createAnswer(peer)
                }

                override fun onCreateSuccess(description: SessionDescription) = Unit
                override fun onCreateFailure(error: String) =
                    postPeer(peer) { reportError(peer.userId, "Unable to apply remote SDP: $error", null) }
                override fun onSetFailure(error: String) =
                    postPeer(peer) { reportError(peer.userId, "Unable to apply remote SDP: $error", null) }
            }, remote)
        }

        if (collision && isPolite(peer.userId)) {
            peer.connection.setLocalDescription(object : SdpObserver {
                override fun onSetSuccess() = postPeer(peer, applyRemote)
                override fun onCreateSuccess(description: SessionDescription) = Unit
                override fun onCreateFailure(error: String) =
                    postPeer(peer) {
                        reportError(peer.userId, "Unable to roll back local SDP: $error", null)
                    }
                override fun onSetFailure(error: String) =
                    postPeer(peer) {
                        reportError(peer.userId, "Unable to roll back local SDP: $error", null)
                    }
            }, SessionDescription(SessionDescription.Type.ROLLBACK, ""))
        } else {
            peer.settingRemoteAnswer = type == SessionDescription.Type.ANSWER
            applyRemote()
        }
    }

    private fun createAnswer(peer: RemotePeer) {
        peer.connection.createAnswer(object : SdpObserver {
            override fun onCreateSuccess(description: SessionDescription) {
                postPeer(peer) {
                    peer.connection.setLocalDescription(object : SdpObserver {
                        override fun onSetSuccess() = postPeer(peer) {
                            sendSignal(peer.userId, descriptionJson("answer", description.description))
                        }

                        override fun onCreateSuccess(description: SessionDescription) = Unit
                        override fun onCreateFailure(error: String) = postPeer(peer) {
                            reportError(peer.userId, "Unable to create answer: $error", null)
                        }
                        override fun onSetFailure(error: String) = postPeer(peer) {
                            reportError(peer.userId, "Unable to set local answer: $error", null)
                        }
                    }, description)
                }
            }

            override fun onSetSuccess() = Unit
            override fun onCreateFailure(error: String) =
                postPeer(peer) { reportError(peer.userId, "Unable to create answer: $error", null) }
            override fun onSetFailure(error: String) =
                postPeer(peer) { reportError(peer.userId, "Unable to create answer: $error", null) }
        }, MediaConstraints())
    }

    private fun receiveCandidate(peer: RemotePeer, signal: JSONObject) {
        if (peer.ignoreOffer) return
        val candidateData = signal.optJSONObject("candidate")
        val candidateText = candidateData?.optString("candidate") ?: signal.optString("candidate")
        if (candidateText.isBlank()) {
            reportError(peer.userId, "Received ICE candidate is empty", null)
            return
        }
        val source = candidateData ?: signal
        val mid = if (source.has("sdpMid") && !source.isNull("sdpMid")) {
            source.optString("sdpMid")
        } else null
        val lineIndex = source.optInt("sdpMLineIndex", -1)
        if (lineIndex < 0) {
            reportError(peer.userId, "Received ICE candidate has an invalid media-line index", null)
            return
        }
        val candidate = IceCandidate(mid, lineIndex, candidateText)
        if (!peer.remoteDescriptionSet) {
            if (peer.pendingCandidates.size >= maxBufferedCandidates) {
                reportError(peer.userId, "Too many ICE candidates arrived before remote SDP", null)
            } else {
                peer.pendingCandidates.addLast(candidate)
            }
        } else if (!peer.connection.addIceCandidate(candidate)) {
            reportError(peer.userId, "Unable to add remote ICE candidate", null)
        }
    }

    private fun flushCandidates(peer: RemotePeer) {
        while (peer.pendingCandidates.isNotEmpty()) {
            val candidate = peer.pendingCandidates.removeFirst()
            if (!peer.connection.addIceCandidate(candidate)) {
                reportError(peer.userId, "Unable to add buffered ICE candidate", null)
            }
        }
    }

    private fun createCameraTrack() {
        if (videoTrack != null) return
        val peerFactory = factory ?: error("WebRTC factory is not initialized")
        val enumerator: CameraEnumerator = Camera2Enumerator(appContext)
        val cameraName = enumerator.deviceNames.firstOrNull { enumerator.isFrontFacing(it) }
            ?: enumerator.deviceNames.firstOrNull()
            ?: error("No camera is available")
        val capturer = enumerator.createCapturer(cameraName, null) as? CameraVideoCapturer
            ?: error("Unable to create camera capturer")
        val eglContext = eglBase?.eglBaseContext ?: error("EGL context is unavailable")
        val helper = SurfaceTextureHelper.create("space-camera-capture", eglContext)
            ?: error("Unable to create camera texture helper")
        val source = peerFactory.createVideoSource(false)
        capturer.initialize(helper, appContext, source.capturerObserver)
        val track = peerFactory.createVideoTrack("$localStreamId-video", source).apply {
            setEnabled(false)
        }
        cameraCapturer = capturer
        surfaceTextureHelper = helper
        videoSource = source
        videoTrack = track
    }

    private fun updateRemoteTrack(userId: String, track: org.webrtc.MediaStreamTrack?) {
        val peer = peers[userId] ?: return
        when (track) {
            is AudioTrack -> {
                peer.audioTrack = track
                track.setVolume(if (deafened) 0.0 else 1.0)
            }
            is VideoTrack -> peer.videoTrack = track
        }
        publishRemoteState(peer)
    }

    private fun publishLocalState() {
        val state = LocalMediaState(
            muted = muted,
            deafened = deafened,
            cameraEnabled = cameraEnabled,
            microphoneAvailable = audioTrack != null
        )
        notifyListener { it.onLocalMediaState(state) }
    }

    private fun publishRemoteState(peer: RemotePeer) {
        val audio = peer.audioTrack
        val video = peer.videoTrack
        val state = RemoteMediaState(
            audioEnabled = audio?.enabled() == true,
            videoEnabled = video?.enabled() == true,
            audioTrack = audio,
            videoTrack = video
        )
        notifyListener { it.onRemoteMediaState(peer.userId, state) }
    }

    private fun routeAudio(audioOutput: AudioOutput) {
        val manager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        manager.mode = AudioManager.MODE_IN_COMMUNICATION
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (audioOutput == AudioOutput.SYSTEM) {
                manager.clearCommunicationDevice()
            } else {
                val device = manager.availableCommunicationDevices.firstOrNull { available ->
                    when (audioOutput) {
                        AudioOutput.SPEAKER ->
                            available.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
                        AudioOutput.EARPIECE ->
                            available.type == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE
                        AudioOutput.WIRED_HEADSET ->
                            available.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                                available.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                                available.type == AudioDeviceInfo.TYPE_USB_HEADSET
                        AudioOutput.BLUETOOTH ->
                            available.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                                available.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                                available.type == AudioDeviceInfo.TYPE_BLE_SPEAKER
                        AudioOutput.SYSTEM -> false
                    }
                }
                if (device == null || !manager.setCommunicationDevice(device)) {
                    reportError(null, "Requested audio output is unavailable", null)
                }
            }
        } else {
            @Suppress("DEPRECATION")
            run {
                when (audioOutput) {
                    AudioOutput.SPEAKER -> manager.isSpeakerphoneOn = true
                    AudioOutput.EARPIECE, AudioOutput.WIRED_HEADSET -> {
                        manager.isSpeakerphoneOn = false
                        manager.isBluetoothScoOn = false
                    }
                    AudioOutput.BLUETOOTH -> {
                        if (!manager.isBluetoothScoAvailableOffCall) {
                            reportError(null, "Bluetooth audio output is unavailable", null)
                        } else {
                            manager.startBluetoothSco()
                            manager.isBluetoothScoOn = true
                            manager.isSpeakerphoneOn = false
                        }
                    }
                    AudioOutput.SYSTEM -> {
                        manager.stopBluetoothSco()
                        manager.isBluetoothScoOn = false
                        manager.isSpeakerphoneOn = false
                    }
                }
            }
        }
    }

    private fun sendSignal(userId: String, signal: JSONObject) {
        try {
            signalSender.send(userId, signal)
        } catch (error: Throwable) {
            reportError(userId, "Unable to send WebRTC signal", error)
        }
    }

    private fun descriptionJson(type: String, sdp: String) =
        JSONObject().put("description", JSONObject().put("type", type).put("sdp", sdp))

    private fun failNegotiation(peer: RemotePeer, error: String) {
        peer.makingOffer = false
        peer.negotiationPending = true
        reportError(peer.userId, "WebRTC negotiation failed: $error", null)
    }

    private fun postPeer(peer: RemotePeer, action: () -> Unit) {
        execute {
            if (peers[peer.userId] === peer) action()
        }
    }

    private fun removePeer(userId: String) {
        val peer = peers.remove(userId) ?: return
        peer.pendingCandidates.clear()
        try {
            peer.connection.close()
        } catch (error: Throwable) {
            reportError(userId, "Unable to close peer connection", error)
        } finally {
            peer.connection.dispose()
        }
        notifyListener { it.onPeerState(userId, PeerState.CLOSED) }
        notifyListener {
            it.onRemoteMediaState(
                userId,
                RemoteMediaState(false, false, null, null)
            )
        }
    }

    private fun releaseResources() {
        peers.keys.toList().forEach(::removePeer)
        try {
            cameraCapturer?.stopCapture()
        } catch (_: Throwable) {
        }
        cameraCapturer?.dispose()
        cameraCapturer = null
        videoTrack?.dispose()
        videoTrack = null
        videoSource?.dispose()
        videoSource = null
        surfaceTextureHelper?.dispose()
        surfaceTextureHelper = null
        audioTrack?.dispose()
        audioTrack = null
        audioSource?.dispose()
        audioSource = null
        factory?.dispose()
        factory = null
        eglBase?.release()
        eglBase = null
        try {
            val manager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) manager.clearCommunicationDevice()
            @Suppress("DEPRECATION")
            run {
                manager.mode = AudioManager.MODE_NORMAL
                manager.stopBluetoothSco()
                manager.isBluetoothScoOn = false
            }
        } catch (_: Throwable) {
        }
    }

    private fun videoEnabledAndAvailable(): Boolean = cameraEnabled && videoTrack != null

    private fun isPolite(remoteUserId: String): Boolean = localUserId > remoteUserId

    private fun reportError(userId: String?, message: String, cause: Throwable?) {
        notifyListener { it.onError(userId, message, cause) }
    }

    private fun notifyListener(callback: (Listener) -> Unit) {
        try {
            callbackExecutor.execute {
                try {
                    callback(listener)
                } catch (_: Throwable) {
                }
            }
        } catch (_: Throwable) {
        }
    }

    private fun Session.isValid(): Boolean = when (this) {
        is Session.Call -> callId.isNotBlank()
        is Session.Voice -> spaceId.isNotBlank() && channelId.isNotBlank()
    }

    private companion object {
        const val localStreamId = "space-local-stream"
        const val maxBufferedCandidates = 256
        val factoryInitLock = Any()
        var factoryInitialized = false
    }
}
