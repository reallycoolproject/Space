package app.space.mobile.ui

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.space.mobile.calls.SpaceCallManager
import app.space.mobile.data.auth.TokenManager
import app.space.mobile.data.crypto.CryptoVaultRepository
import app.space.mobile.data.crypto.VaultSyncResult
import app.space.mobile.data.network.ChannelPinDto
import app.space.mobile.data.network.ConversationDto
import app.space.mobile.data.network.GroupDto
import app.space.mobile.data.network.MessageDto
import app.space.mobile.data.network.MessageRequestDto
import app.space.mobile.data.network.NetworkModule
import app.space.mobile.data.network.NotificationDto
import app.space.mobile.data.network.ReactionDto
import app.space.mobile.data.network.SavedMessageDto
import app.space.mobile.data.network.SpaceChannelDto
import app.space.mobile.data.network.SpaceDto
import app.space.mobile.data.network.SpaceMemberDto
import app.space.mobile.data.network.UserDto
import app.space.mobile.data.socket.SocketEvent
import app.space.mobile.data.socket.SpaceSocketManager
import com.google.gson.Gson
import com.google.gson.JsonElement
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import uniffi.space_core.CachedMessageRow
import uniffi.space_core.ProbeServerResult
import java.net.Inet4Address

data class SpaceUiState(
    val serverUrl: String = "http://192.168.1.8:3000",
    val isProbingServer: Boolean = false,
    val isScanningLan: Boolean = false,
    val serverProbeResult: ProbeServerResult? = null,
    val discoveredServers: List<ProbeServerResult> = emptyList(),
    val themeId: String = "frutiger-aero",
    val isInitializing: Boolean = true,
    val isAuthenticated: Boolean = false,
    val isLoadingAuth: Boolean = false,
    val authError: String? = null,
    val authNotice: String? = null,
    val emailCheckMessage: String? = null,
    val emailCheckValid: Boolean? = null,
    val usernameCheckMessage: String? = null,
    val usernameCheckValid: Boolean? = null,
    val pwnedBreachCount: Int = 0,
    val ignorePwnedWarning: Boolean = false,
    val user: UserDto? = null,
    val needsKeyUnlock: Boolean = false,
    val vaultPromptMessage: String? = null,
    val exportedVaultString: String? = null,
    val friends: List<UserDto> = emptyList(),
    val onlineUsers: List<UserDto> = emptyList(),
    val conversations: List<ConversationDto> = emptyList(),
    val conversationPreviews: Map<String, String> = emptyMap(),
    val groupChats: List<GroupDto> = emptyList(),
    val communitySpaces: List<SpaceDto> = emptyList(),
    val activeSpaceDetail: SpaceDto? = null,
    val activeSpaceMembers: List<SpaceMemberDto> = emptyList(),
    val friendRequests: List<UserDto> = emptyList(),
    val messageRequests: List<MessageRequestDto> = emptyList(),
    val blockedUsers: List<UserDto> = emptyList(),
    val activityUsers: List<UserDto> = emptyList(),
    val notifications: List<NotificationDto> = emptyList(),
    val spaceFolders: List<SpaceFolderUi> = emptyList(),
    val exploreSpaces: List<SpaceDto> = emptyList(),
    val previewSpace: SpaceDto? = null,
    val searchResults: List<UserDto> = emptyList(),
    val tickets: List<JsonElement> = emptyList(),
    val activeRoom: ActiveRoomTarget? = null,
    val messages: List<ChatMessageUi> = emptyList(),
    val isLoadingMessages: Boolean = false,
    val typingLabel: String? = null,
    val replyingTo: ChatMessageUi? = null,
    val editingMessage: ChatMessageUi? = null,
    val selectedMessageForActions: ChatMessageUi? = null,
    val selectedMemberProfile: UserDto? = null,
    val reportTargetUser: UserDto? = null,
    val uploadingMedia: Boolean = false,
    val activeSheet: MainSheet = MainSheet.NONE,
    val savedMessages: List<SavedMessageDto> = emptyList(),
    val channelPins: List<ChannelPinDto> = emptyList(),
    val pendingJumpMessageId: String? = null,
    val generatedRecoveryKey: String? = null,
    val onboardingAvatarUrl: String? = null,
    val onboardingBusy: Boolean = false,
    val onboardingError: String? = null,
    val bannerMessage: String? = null,
)

class SpaceViewModel(application: Application) : AndroidViewModel(application) {
    val tokenManager = TokenManager(application)
    private val networkPair = NetworkModule.createApiService(tokenManager)
    val api = networkPair.first
    private val okHttpClient = networkPair.second
    val socketManager = SpaceSocketManager(tokenManager, okHttpClient)
    val vault = CryptoVaultRepository(application, tokenManager, api)
    val callManager = SpaceCallManager(application, api, socketManager)
    private val gson = Gson()

    private val _state = MutableStateFlow(
        SpaceUiState(
            serverUrl = tokenManager.getServerUrl(),
            themeId = tokenManager.getThemeId(),
        )
    )
    val state = _state.asStateFlow()
    val socketConnected = socketManager.connected
    val callState = callManager.state

    init {
        listenSocketEvents()
        restoreSession()
    }

    private fun currentRoomId(): String? = when (val room = _state.value.activeRoom) {
        is ActiveRoomTarget.DirectMessage -> room.roomId
        is ActiveRoomTarget.GroupChat -> room.groupId
        is ActiveRoomTarget.SpaceChannel -> "space:${room.spaceId}:${room.channelId}"
        null -> null
    }

    private fun restoreSession() {
        viewModelScope.launch {
            val savedToken = tokenManager.getAccessToken()
            if (savedToken.isNullOrBlank()) {
                _state.update { it.copy(isInitializing = false, isAuthenticated = false) }
                probeServer(tokenManager.getServerUrl())
                return@launch
            }
            val boot = runCatching { api.bootstrap() }
            boot.onSuccess { res ->
                val me = res.me
                if (res.ok && me != null) {
                    applyBootstrap(res)
                    val sync = vault.syncOnSessionStart(me, null)
                    _state.update {
                        it.copy(
                            isInitializing = false,
                            isAuthenticated = true,
                            needsKeyUnlock = sync is VaultSyncResult.NeedsUnlock,
                            vaultPromptMessage = (sync as? VaultSyncResult.NeedsUnlock)?.message,
                        )
                    }
                    socketManager.connect()
                } else {
                    _state.update { it.copy(isInitializing = false, isAuthenticated = false) }
                }
            }.onFailure {
                _state.update { it.copy(isInitializing = false, isAuthenticated = false) }
            }
        }
    }

    private fun listenSocketEvents() {
        viewModelScope.launch {
            socketManager.events.collect { event ->
                when (event) {
                    is SocketEvent.MessageReceived -> handleIncomingSocketMessage(event.payload)
                    is SocketEvent.MessageEdited -> handleMessageEdited(event.payload)
                    is SocketEvent.MessageDeleted -> handleMessageDeleted(event.payload)
                    is SocketEvent.MessageReacted -> handleMessageReacted(event.payload)
                    is SocketEvent.NotificationNew -> refreshBootstrap()
                    is SocketEvent.TypingIndicator -> {
                        val room = event.payload.optString("roomId")
                        val user = event.payload.optString("username", "Someone")
                        val typing = event.payload.optBoolean("isTyping", false)
                        if (room == currentRoomId()) {
                            _state.update { it.copy(typingLabel = if (typing) "$user is typing..." else null) }
                        }
                    }
                    is SocketEvent.UserStatusChanged -> {
                        _state.update { st ->
                            st.copy(
                                friends = st.friends.map { f ->
                                    if (f.userId == event.userId) f.copy(online = event.online, status = event.status ?: f.status) else f
                                },
                            )
                        }
                    }
                    is SocketEvent.FriendRequestReceived, is SocketEvent.FriendListChanged -> refreshBootstrap()
                    is SocketEvent.NoteUpdated, is SocketEvent.NoteDeleted -> refreshBootstrap()
                    is SocketEvent.SpaceOrGroupUpdated -> {
                        refreshBootstrap()
                        _state.value.activeSpaceDetail?.stableId?.takeIf { it.isNotBlank() }?.let { selectSpace(it) }
                    }
                    is SocketEvent.IncomingCall -> {
                        val from = event.payload.optString("callerName", "Space User")
                        val room = event.payload.optString("roomId")
                        _state.update { it.copy(bannerMessage = "Incoming call from $from ($room)") }
                    }
                    is SocketEvent.CallEnded -> Unit
                }
            }
        }
    }

    private fun handleIncomingSocketMessage(obj: JSONObject) {
        val roomId = obj.optString("roomId")
        val myId = _state.value.user?.userId ?: return
        val msgId = obj.optString("id").ifBlank { obj.optString("_id") }
        val rawContent = obj.optString("content")
        val plaintext = vault.decrypt(rawContent, myId)
        val decoded = PayloadCodec.decodePlaintext(plaintext)
        val createdAt = obj.optString("createdAt").ifBlank { null }
        val ts = PayloadCodec.parseTimestampMs(createdAt)
        val senderId = obj.optString("senderId")
        val senderName = obj.optString("senderName", "Member")
        val replyTo = obj.optString("replyTo").takeIf { it.isNotBlank() }
        val uiMsg = ChatMessageUi(
            id = msgId.ifBlank { "${senderId}_$ts" },
            roomId = roomId,
            senderId = senderId,
            senderName = senderName,
            rawContent = rawContent,
            decoded = decoded,
            createdAt = createdAt,
            timestampMs = ts,
            edited = obj.optBoolean("edited", false),
            replyTo = replyTo,
            isSystemMessage = obj.optBoolean("isSystemMessage", false),
        )
        viewModelScope.launch(Dispatchers.IO) {
            vault.upsertCache(
                listOf(
                    CachedMessageRow(
                        id = uiMsg.id,
                        roomId = roomId,
                        senderId = senderId,
                        senderName = senderName,
                        plaintext = plaintext,
                        rawContent = rawContent,
                        timestampMs = ts,
                        edited = uiMsg.edited,
                        replyTo = replyTo,
                        reactionsJson = null,
                    )
                )
            )
        }
        if (roomId == currentRoomId()) {
            _state.update { st ->
                if (st.messages.any { it.id == uiMsg.id }) st
                else st.copy(messages = listOf(uiMsg) + st.messages, typingLabel = null)
            }
        } else {
            _state.update { st ->
                st.copy(conversationPreviews = st.conversationPreviews + (roomId to PayloadCodec.previewLabel(null, plaintext)))
            }
        }
    }

    private fun handleMessageEdited(obj: JSONObject) {
        val msgId = obj.optString("messageId").ifBlank { obj.optString("id") }
        val newRaw = obj.optString("content")
        val myId = _state.value.user?.userId ?: return
        val plain = vault.decrypt(newRaw, myId)
        val decoded = PayloadCodec.decodePlaintext(plain)
        _state.update { st ->
            st.copy(messages = st.messages.map { m ->
                if (m.id == msgId) m.copy(rawContent = newRaw, decoded = decoded, edited = true) else m
            })
        }
    }

    private fun handleMessageDeleted(obj: JSONObject) {
        val msgId = obj.optString("messageId").ifBlank { obj.optString("id") }
        _state.update { st ->
            st.copy(messages = st.messages.filterNot { it.id == msgId })
        }
    }

    private fun handleMessageReacted(obj: JSONObject) {
        val msgId = obj.optString("messageId")
        if (msgId.isBlank()) return
        val reactions = mutableListOf<ReactionDto>()
        val arr = obj.optJSONArray("reactions")
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val r = arr.optJSONObject(i) ?: continue
                reactions += ReactionDto(
                    emoji = r.optString("emoji"),
                    userId = r.optString("userId"),
                    username = r.optString("username"),
                )
            }
        }
        _state.update { st ->
            st.copy(messages = st.messages.map { m ->
                if (m.id == msgId) m.copy(reactions = reactions) else m
            })
        }
    }

    // --- Theme & Server Discovery ---

    fun setTheme(themeId: String) {
        tokenManager.setThemeId(themeId)
        _state.update { it.copy(themeId = themeId) }
    }

    fun updateServerUrl(url: String) {
        tokenManager.setServerUrl(url)
        _state.update { it.copy(serverUrl = tokenManager.getServerUrl()) }
    }

    fun probeServer(url: String) {
        val normalized = url.trim().trimEnd('/')
        if (normalized.isBlank()) return
        tokenManager.setServerUrl(normalized)
        _state.update { it.copy(serverUrl = normalized, isProbingServer = true) }
        viewModelScope.launch {
            val res = vault.probeServer(normalized)
            _state.update {
                it.copy(
                    isProbingServer = false,
                    serverProbeResult = res,
                    serverUrl = if (res.ok) res.url else normalized,
                )
            }
            if (res.ok) tokenManager.setServerUrl(res.url)
        }
    }

    fun scanLocalWifi() {
        _state.update { it.copy(isScanningLan = true) }
        viewModelScope.launch(Dispatchers.IO) {
            val candidates = buildLanCandidates()
            val found = vault.scanWifiServers(candidates)
            val best = found.firstOrNull { it.ok }
            if (best != null) tokenManager.setServerUrl(best.url)
            _state.update {
                it.copy(
                    isScanningLan = false,
                    discoveredServers = found,
                    serverProbeResult = best ?: it.serverProbeResult,
                    serverUrl = best?.url ?: it.serverUrl,
                )
            }
        }
    }

    private fun buildLanCandidates(): List<String> {
        val list = linkedSetOf(tokenManager.getServerUrl())
        val app = getApplication<Application>()
        val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val lp: LinkProperties? = cm?.getLinkProperties(cm.activeNetwork)
        val ipv4 = lp?.linkAddresses?.mapNotNull { it.address as? Inet4Address }?.firstOrNull()?.hostAddress
        val prefix = ipv4?.substringBeforeLast('.')
        if (!prefix.isNullOrBlank()) {
            list.add("http://$prefix.8:3000")
            for (host in 1..254) {
                list.add("http://$prefix.$host:3000")
            }
        }
        list.add("http://10.0.2.2:3000")
        return list.toList()
    }

    // --- Authentication, Real Email & HIBP Checks, Key Vault Sync ---

    fun checkEmailAvailable(email: String) {
        if (email.isBlank() || !email.contains("@")) return
        viewModelScope.launch {
            runCatching { api.checkEmail(mapOf("email" to email.trim())) }
                .onSuccess { res ->
                    _state.update { it.copy(emailCheckMessage = res.message, emailCheckValid = res.available ?: res.ok) }
                }
        }
    }

    fun checkUsernameAvailable(username: String) {
        if (username.trim().length < 2) return
        viewModelScope.launch {
            runCatching { api.checkUsername(mapOf("username" to username.trim())) }
                .onSuccess { res ->
                    _state.update { it.copy(usernameCheckMessage = res.message, usernameCheckValid = res.available ?: res.ok) }
                }
        }
    }

    fun checkPasswordBreach(password: String) {
        if (password.length < 4) {
            _state.update { it.copy(pwnedBreachCount = 0) }
            return
        }
        viewModelScope.launch {
            runCatching { api.checkPassword(mapOf("password" to password)) }
                .onSuccess { res ->
                    _state.update { it.copy(pwnedBreachCount = if (res.isPwned) maxOf(1, res.breachCount) else 0) }
                }
        }
    }

    fun setIgnorePwnedWarning(ignore: Boolean) {
        _state.update { it.copy(ignorePwnedWarning = ignore) }
    }

    fun login(identifier: String, password: String) {
        if (identifier.isBlank() || password.isBlank()) {
            _state.update { it.copy(authError = "Enter username/email and password.") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(isLoadingAuth = true, authError = null, authNotice = null) }
            runCatching {
                api.login(mapOf("identifier" to identifier.trim(), "password" to password))
            }.onSuccess { res ->
                val token = res.token
                val user = res.user
                if (!res.ok || token.isNullOrBlank() || user == null) {
                    _state.update { it.copy(isLoadingAuth = false, authError = res.message ?: "Login failed") }
                    return@onSuccess
                }
                tokenManager.saveTokens(token, res.refreshToken)
                val sync = vault.syncOnSessionStart(user, password)
                _state.update {
                    it.copy(
                        isLoadingAuth = false,
                        isAuthenticated = true,
                        user = user,
                        needsKeyUnlock = sync is VaultSyncResult.NeedsUnlock,
                        vaultPromptMessage = (sync as? VaultSyncResult.NeedsUnlock)?.message,
                        activeSheet = if (sync is VaultSyncResult.NeedsUnlock) MainSheet.KEY_VAULT_SYNC else MainSheet.NONE,
                    )
                }
                socketManager.connect()
                refreshBootstrap()
            }.onFailure { err ->
                _state.update { it.copy(isLoadingAuth = false, authError = "Connection error: ${err.message}") }
            }
        }
    }

    fun signup(
        username: String,
        email: String,
        password: String,
        displayName: String,
        recoveryKey: String,
        ignorePwned: Boolean,
    ) {
        viewModelScope.launch {
            _state.update { it.copy(isLoadingAuth = true, authError = null, authNotice = null) }
            runCatching {
                api.signup(
                    mapOf(
                        "username" to username.trim(),
                        "email" to email.trim(),
                        "password" to password,
                        "displayName" to displayName.trim().ifBlank { username.trim() },
                        "recoveryKey" to recoveryKey.trim(),
                        "ignorePwnedWarning" to ignorePwned,
                    )
                )
            }.onSuccess { res ->
                if (!res.ok || res.token.isNullOrBlank() || res.user == null) {
                    _state.update {
                        it.copy(
                            isLoadingAuth = false,
                            authError = res.message ?: "Sign up failed",
                            pwnedBreachCount = if (res.isPwned) maxOf(1, res.breachCount) else it.pwnedBreachCount,
                        )
                    }
                    return@onSuccess
                }
                tokenManager.saveTokens(res.token, res.refreshToken)
                val sync = vault.syncOnSessionStart(res.user, password)
                _state.update {
                    it.copy(
                        isLoadingAuth = false,
                        isAuthenticated = true,
                        user = res.user,
                        needsKeyUnlock = sync is VaultSyncResult.NeedsUnlock,
                        vaultPromptMessage = (sync as? VaultSyncResult.NeedsUnlock)?.message,
                    )
                }
                socketManager.connect()
                refreshBootstrap()
            }.onFailure { err ->
                _state.update { it.copy(isLoadingAuth = false, authError = "Sign up error: ${err.message}") }
            }
        }
    }

    fun resetPasswordWithRecovery(username: String, recoveryKey: String, newPassword: String) {
        viewModelScope.launch {
            _state.update { it.copy(isLoadingAuth = true, authError = null) }
            runCatching {
                val verify = api.verifyRecovery(mapOf("username" to username.trim(), "recoveryKey" to recoveryKey.trim()))
                if (!verify.ok) error(verify.message ?: "Recovery key verification failed")
                api.resetWithRecovery(
                    mapOf(
                        "username" to username.trim(),
                        "recoveryKey" to recoveryKey.trim(),
                        "newPassword" to newPassword,
                    )
                )
            }.onSuccess { res ->
                _state.update {
                    it.copy(
                        isLoadingAuth = false,
                        authNotice = res.message ?: "Password updated! You can now log in.",
                    )
                }
            }.onFailure { err ->
                _state.update { it.copy(isLoadingAuth = false, authError = err.message) }
            }
        }
    }

    fun uploadOnboardingAvatar(uri: android.net.Uri) {
        val me = _state.value.user ?: return
        viewModelScope.launch(Dispatchers.IO) {
            _state.update { it.copy(onboardingBusy = true, onboardingError = null) }
            runCatching {
                val resolver = getApplication<Application>().contentResolver
                val mime = resolver.getType(uri) ?: "image/jpeg"
                val bytes = resolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: error("Could not read the selected image")
                require(bytes.size <= 100 * 1024 * 1024) { "Image exceeds the 100MB limit" }
                val part = MultipartBody.Part.createFormData(
                    "file",
                    "avatar_${me.userId}.jpg",
                    bytes.toRequestBody(mime.toMediaType()),
                )
                val up = api.uploadFile(part)
                up.url ?: up.fileUrl ?: error(up.message ?: "Upload failed")
            }.onSuccess { url ->
                _state.update { it.copy(onboardingAvatarUrl = url, onboardingBusy = false) }
            }.onFailure { err ->
                _state.update { it.copy(onboardingBusy = false, onboardingError = err.message ?: "Image upload failed") }
            }
        }
    }

    fun completeOnboarding(displayName: String) {
        val clean = displayName.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            _state.update { it.copy(onboardingBusy = true, onboardingError = null) }
            runCatching {
                api.completeOnboarding(
                    mapOf(
                        "displayName" to clean,
                        "avatar" to _state.value.onboardingAvatarUrl,
                    )
                )
            }.onSuccess { res ->
                if (res.ok) {
                    _state.update { state ->
                        state.copy(
                            user = (res.user ?: state.user)?.copy(
                                displayName = clean,
                                avatar = state.onboardingAvatarUrl ?: state.user?.avatar,
                                hasCompletedOnboarding = true,
                            ),
                            onboardingBusy = false,
                            onboardingError = null,
                        )
                    }
                    refreshBootstrap()
                } else {
                    _state.update { it.copy(onboardingBusy = false, onboardingError = res.message ?: "Could not complete setup") }
                }
            }.onFailure { err ->
                _state.update { it.copy(onboardingBusy = false, onboardingError = err.message ?: "Could not complete setup") }
            }
        }
    }

    fun unlockVaultWithPassphrase(passphrase: String) {
        val u = _state.value.user ?: return
        viewModelScope.launch {
            vault.unlockWithPassphraseOrPin(u, passphrase).onSuccess {
                _state.update {
                    it.copy(
                        needsKeyUnlock = false,
                        vaultPromptMessage = null,
                        activeSheet = MainSheet.NONE,
                        bannerMessage = "E2EE key vault unlocked! Laptop & phone chats synced.",
                    )
                }
                refreshBootstrap()
                _state.value.activeRoom?.let { openRoomTarget(it) }
            }.onFailure { err ->
                _state.update { it.copy(bannerMessage = err.message ?: "Wrong passphrase / PIN") }
            }
        }
    }

    fun importVaultBundle(bundle: String, pin: String?, backupPassword: String?) {
        val u = _state.value.user ?: return
        viewModelScope.launch {
            vault.importTransferBundle(u, bundle, pin, backupPassword).onSuccess {
                _state.update {
                    it.copy(
                        needsKeyUnlock = false,
                        vaultPromptMessage = null,
                        activeSheet = MainSheet.NONE,
                        bannerMessage = "Portable E2EE key imported and synced!",
                    )
                }
                refreshBootstrap()
                _state.value.activeRoom?.let { openRoomTarget(it) }
            }.onFailure { err ->
                _state.update { it.copy(bannerMessage = err.message ?: "Key import failed") }
            }
        }
    }

    fun exportVaultBundle(pin: String?) {
        val u = _state.value.user ?: return
        viewModelScope.launch {
            vault.exportTransferBundle(u.userId, pin).onSuccess { exported ->
                _state.update { it.copy(exportedVaultString = exported) }
            }.onFailure { err ->
                _state.update { it.copy(bannerMessage = err.message ?: "Unlock key first before exporting.") }
            }
        }
    }

    fun savePasswordEscrow(password: String) {
        val u = _state.value.user ?: return
        viewModelScope.launch {
            vault.savePasswordEscrowBackup(u.userId, password).onSuccess {
                _state.update { it.copy(bannerMessage = "Cloud encrypted backup updated for this device.") }
            }.onFailure { err ->
                _state.update { it.copy(bannerMessage = err.message ?: "Backup failed") }
            }
        }
    }

    fun generateRecoveryKey() {
        val me = _state.value.user ?: return
        viewModelScope.launch(Dispatchers.Default) {
            val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
            val random = java.security.SecureRandom()
            val raw = (1..24).map { alphabet[random.nextInt(alphabet.length)] }.joinToString("")
            val recoveryKey = raw.chunked(4).joinToString("-")
            val escrow = vault.encryptPrivateKeyBackup(me.userId, recoveryKey).getOrElse { err ->
                _state.update { it.copy(bannerMessage = err.message ?: "Unlock your E2EE key first") }
                return@launch
            }
            runCatching {
                api.saveRecoveryKey(
                    mapOf(
                        "recoveryKey" to recoveryKey,
                        "recoveryEncryptedPrivateKey" to escrow.encryptedPrivateKeyB64,
                        "recoveryKeySalt" to escrow.keySalt,
                    )
                )
            }.onSuccess { res ->
                if (res.ok) {
                    _state.update {
                        it.copy(
                            generatedRecoveryKey = recoveryKey,
                            bannerMessage = "Recovery key generated — store it somewhere safe",
                        )
                    }
                } else {
                    _state.update { it.copy(bannerMessage = res.message ?: "Could not save recovery key") }
                }
            }.onFailure { err ->
                _state.update { it.copy(bannerMessage = err.message ?: "Could not save recovery key") }
            }
        }
    }

    fun deleteAccount() {
        viewModelScope.launch {
            runCatching { api.deleteAccount() }
                .onSuccess { res ->
                    if (res.ok) {
                        logout()
                        _state.update { it.copy(authNotice = "Your Space account and encrypted data were deleted.") }
                    } else {
                        _state.update { it.copy(bannerMessage = res.message ?: "Could not delete account") }
                    }
                }
                .onFailure { err ->
                    _state.update { it.copy(bannerMessage = err.message ?: "Could not delete account") }
                }
        }
    }

    fun logout() {
        socketManager.disconnect()
        callManager.endCall()
        tokenManager.clearAuthTokens()
        vault.wipeCache()
        _state.update {
            SpaceUiState(
                serverUrl = tokenManager.getServerUrl(),
                themeId = tokenManager.getThemeId(),
                isInitializing = false,
                isAuthenticated = false,
            )
        }
    }

    // --- Bootstrap, Folders & Room Navigation ---

    fun refreshBootstrap() {
        viewModelScope.launch {
            runCatching { api.bootstrap() }.onSuccess { applyBootstrap(it) }
        }
    }

    private fun applyBootstrap(res: app.space.mobile.data.network.BootstrapResponse) {
        val me = res.me ?: _state.value.user
        val myId = me?.userId.orEmpty()
        val rawConvs = res.conversations.orEmpty()
        val previews = rawConvs.associate { conv ->
            val other = conv.otherUser ?: conv.user
            val rid = conv.roomId ?: other?.userId?.takeIf { myId.isNotBlank() }?.let { vault.dmRoomId(myId, it) }.orEmpty()
            val dec = if (myId.isNotBlank() && conv.lastMessage != null) {
                vault.decrypt(conv.lastMessage.content, myId)
            } else null
            rid to PayloadCodec.previewLabel(conv.lastMessage, dec)
        }
        val folders = loadFolders(myId)
        _state.update { st ->
            st.copy(
                user = me,
                friends = res.friends.orEmpty(),
                onlineUsers = res.onlineUsers.orEmpty(),
                conversations = rawConvs,
                conversationPreviews = previews,
                groupChats = res.groups.orEmpty(),
                communitySpaces = res.spaces.orEmpty(),
                friendRequests = res.pendingRequests.orEmpty(),
                messageRequests = res.messageRequests.orEmpty(),
                activityUsers = res.activityUsers.orEmpty(),
                blockedUsers = res.blockedUsers.orEmpty(),
                notifications = res.notifications.orEmpty(),
                spaceFolders = folders,
                savedMessages = res.starredMessages ?: st.savedMessages,
            )
        }
    }

    private fun loadFolders(userId: String): List<SpaceFolderUi> {
        if (userId.isBlank()) return emptyList()
        val raw = tokenManager.getFoldersJson(userId) ?: return emptyList()
        return runCatching {
            val type = object : TypeToken<List<SpaceFolderUi>>() {}.type
            gson.fromJson<List<SpaceFolderUi>>(raw, type) ?: emptyList()
        }.getOrDefault(emptyList())
    }

    private fun persistFolders(folders: List<SpaceFolderUi>) {
        val myId = _state.value.user?.userId ?: return
        tokenManager.setFoldersJson(myId, gson.toJson(folders))
        _state.update { it.copy(spaceFolders = folders) }
    }

    fun createFolder(name: String, spaceId: String) {
        if (name.isBlank()) return
        val next = _state.value.spaceFolders + SpaceFolderUi(
            id = "fld_${System.currentTimeMillis()}",
            name = name.trim(),
            colorHex = 0xFF0288D1,
            spaceIds = listOf(spaceId),
        )
        persistFolders(next)
    }

    fun toggleFolderCollapsed(folderId: String) {
        val next = _state.value.spaceFolders.map {
            if (it.id == folderId) it.copy(collapsed = !it.collapsed) else it
        }
        persistFolders(next)
    }

    fun openDirectMessage(peer: UserDto) {
        val myId = _state.value.user?.userId ?: return
        val roomId = vault.dmRoomId(myId, peer.userId)
        openRoomTarget(
            ActiveRoomTarget.DirectMessage(
                roomId = roomId,
                peerUserId = peer.userId,
                peerName = peer.displayName?.takeIf { it.isNotBlank() } ?: peer.username,
                peerAvatar = peer.avatar,
                peerStatus = if (peer.online) (peer.status ?: "online") else "offline",
                peerPublicKey = peer.publicKey,
            )
        )
    }

    fun openGroupChat(group: GroupDto) {
        openRoomTarget(
            ActiveRoomTarget.GroupChat(
                groupId = group.id,
                name = group.name,
                icon = group.icon,
            )
        )
    }

    fun selectSpace(spaceId: String) {
        viewModelScope.launch {
            runCatching { api.getSpace(spaceId) }.onSuccess { res ->
                val space = res.space ?: return@onSuccess
                val members = space.members.orEmpty().mapNotNull { el ->
                    runCatching {
                        if (el.isJsonObject) gson.fromJson(el, SpaceMemberDto::class.java)
                        else SpaceMemberDto(userId = el.asString)
                    }.getOrNull()
                }
                _state.update { it.copy(activeSpaceDetail = space, activeSpaceMembers = members) }
                val firstText = space.channels.orEmpty().firstOrNull { it.type != "voice" } ?: space.channels.orEmpty().firstOrNull()
                if (firstText != null) {
                    openSpaceChannel(space, firstText)
                }
            }
        }
    }

    fun openSpaceChannel(space: SpaceDto, channel: SpaceChannelDto) {
        if (channel.type == "voice") {
            startVoiceCall(withVideo = false, overrideRoom = "space:${space.stableId}:${channel.id}", overrideLabel = "#${channel.name}")
            return
        }
        openRoomTarget(
            ActiveRoomTarget.SpaceChannel(
                spaceId = space.stableId,
                spaceName = space.name,
                channelId = channel.id,
                channelName = channel.name,
                channelType = channel.type,
                slowmodeSeconds = channel.slowmodeSeconds ?: 0,
            )
        )
    }

    private fun openRoomTarget(target: ActiveRoomTarget) {
        currentRoomId()?.let { socketManager.leaveRoom(it) }
        val newRoomId = when (target) {
            is ActiveRoomTarget.DirectMessage -> target.roomId
            is ActiveRoomTarget.GroupChat -> target.groupId
            is ActiveRoomTarget.SpaceChannel -> "space:${target.spaceId}:${target.channelId}"
        }
        val myId = _state.value.user?.userId.orEmpty()

        // Step 1: instant load from SQLite offline cache
        val cachedUi = vault.loadCache(newRoomId, 120u).map { row ->
            ChatMessageUi(
                id = row.id,
                roomId = row.roomId,
                senderId = row.senderId,
                senderName = row.senderName,
                rawContent = row.rawContent,
                decoded = PayloadCodec.decodePlaintext(row.plaintext),
                createdAt = null,
                timestampMs = row.timestampMs,
                edited = row.edited,
                replyTo = row.replyTo,
            )
        }

        _state.update {
            it.copy(
                activeRoom = target,
                messages = cachedUi,
                isLoadingMessages = true,
                replyingTo = null,
                editingMessage = null,
                typingLabel = null,
            )
        }
        socketManager.joinRoom(newRoomId)

        // Step 2: fetch server messages, decrypt inside Rust, persist to SQLite
        viewModelScope.launch {
            runCatching { api.getMessages(newRoomId) }.onSuccess { res ->
                val dtos = res.messages.orEmpty()
                val mapped = dtos.reversed().map { dto ->
                    val plain = if (myId.isNotBlank()) vault.decrypt(dto.content, myId) else dto.content
                    val decoded = PayloadCodec.decodePlaintext(plain)
                    val ts = PayloadCodec.parseTimestampMs(dto.createdAt ?: dto.timestamp)
                    ChatMessageUi(
                        id = dto.stableId,
                        roomId = newRoomId,
                        senderId = dto.senderId,
                        senderName = dto.senderName,
                        rawContent = dto.content,
                        decoded = decoded,
                        createdAt = dto.createdAt ?: dto.timestamp,
                        timestampMs = ts,
                        edited = dto.edited,
                        replyTo = dto.replyTo,
                        reactions = dto.reactions.orEmpty(),
                        mentions = dto.mentions.orEmpty(),
                        isSystemMessage = dto.isSystemMessage,
                    )
                }
                launch(Dispatchers.IO) {
                    val rows = mapped.map { m ->
                        CachedMessageRow(
                            id = m.id,
                            roomId = m.roomId,
                            senderId = m.senderId,
                            senderName = m.senderName,
                            plaintext = vault.decrypt(m.rawContent, myId),
                            rawContent = m.rawContent,
                            timestampMs = m.timestampMs,
                            edited = m.edited,
                            replyTo = m.replyTo,
                            reactionsJson = null,
                        )
                    }
                    vault.upsertCache(rows)
                }
                _state.update { it.copy(messages = mapped, isLoadingMessages = false) }
            }.onFailure {
                _state.update { it.copy(isLoadingMessages = false) }
            }
        }
    }

    // --- Messaging, Media Upload, Reactions, Pins ---

    fun sendMessage(text: String, gifUrl: String? = null) {
        val room = _state.value.activeRoom ?: return
        val me = _state.value.user ?: return
        val editing = _state.value.editingMessage
        if (editing != null) {
            submitEditMessage(editing, text)
            return
        }
        val plaintextJson = PayloadCodec.encodeTextPayload(text = text.trim(), gifUrl = gifUrl)
        viewModelScope.launch {
            val encrypted = runCatching { encryptForRoom(room, me.userId, plaintextJson) }.getOrElse { err ->
                _state.update { it.copy(bannerMessage = err.message ?: "Could not encrypt this message") }
                return@launch
            }
            val roomId = currentRoomId() ?: return@launch
            val replyId = _state.value.replyingTo?.id
            runCatching {
                api.sendMessage(
                    mapOf(
                        "roomId" to roomId,
                        "content" to encrypted,
                        "replyTo" to replyId,
                    )
                )
            }.onSuccess { res ->
                val dto = res.data ?: res.message
                _state.update { it.copy(replyingTo = null) }
                if (dto != null) {
                    val ts = PayloadCodec.parseTimestampMs(dto.createdAt)
                    val uiMsg = ChatMessageUi(
                        id = dto.stableId,
                        roomId = roomId,
                        senderId = me.userId,
                        senderName = me.displayName ?: me.username,
                        rawContent = encrypted,
                        decoded = PayloadCodec.decodePlaintext(plaintextJson),
                        createdAt = dto.createdAt,
                        timestampMs = ts,
                        replyTo = replyId,
                    )
                    _state.update { st ->
                        if (st.messages.any { it.id == uiMsg.id }) st else st.copy(messages = listOf(uiMsg) + st.messages)
                    }
                }
            }.onFailure {
                socketManager.sendEncryptedMessage(roomId, encrypted)
                _state.update { it.copy(replyingTo = null) }
            }
        }
    }

    fun uploadAndSendMedia(bytes: ByteArray, fileName: String, mimeType: String, caption: String = "") {
        val room = _state.value.activeRoom ?: return
        val me = _state.value.user ?: return
        val roomId = currentRoomId() ?: return
        viewModelScope.launch {
            _state.update { it.copy(uploadingMedia = true) }
            runCatching {
                val part = MultipartBody.Part.createFormData(
                    "file",
                    fileName,
                    bytes.toRequestBody(mimeType.toMediaType()),
                )
                val up = api.uploadFile(part)
                val url = up.url ?: up.fileUrl ?: error(up.message ?: "Upload failed")
                val payload = PayloadCodec.encodeTextPayload(
                    text = caption,
                    mediaUrl = url,
                    mediaType = mimeType,
                    fileName = fileName,
                )
                val encrypted = encryptForRoom(room, me.userId, payload)
                api.sendMessage(mapOf("roomId" to roomId, "content" to encrypted))
            }.onSuccess {
                _state.update { it.copy(uploadingMedia = false) }
                openRoomTarget(room)
            }.onFailure { err ->
                _state.update { it.copy(uploadingMedia = false, bannerMessage = err.message ?: "Media upload failed") }
            }
        }
    }

    private suspend fun encryptForRoom(room: ActiveRoomTarget, myId: String, plaintextJson: String): String {
        val myPub = tokenManager.getPublicKey(myId) ?: _state.value.user?.publicKey
        return when (room) {
            is ActiveRoomTarget.DirectMessage -> {
                val cachedPeerKey = room.peerPublicKey?.takeIf { it.isNotBlank() }
                val peerKey = cachedPeerKey ?: runCatching {
                    api.getUserPublicKey(room.peerUserId).publicKey
                }.getOrNull()?.takeIf { it.isNotBlank() }
                if (cachedPeerKey == null && peerKey != null) {
                    _state.update { st ->
                        val active = st.activeRoom
                        if (active is ActiveRoomTarget.DirectMessage && active.roomId == room.roomId) {
                            st.copy(
                                activeRoom = active.copy(peerPublicKey = peerKey),
                                friends = st.friends.map { friend ->
                                    if (friend.userId == room.peerUserId) friend.copy(publicKey = peerKey) else friend
                                },
                            )
                        } else {
                            st
                        }
                    }
                }
                if (myPub.isNullOrBlank()) error("Your E2EE key is locked. Unlock the key vault first.")
                if (peerKey.isNullOrBlank()) error("${room.peerName} has not published an encryption key yet.")
                vault.encryptDm(plaintextJson, myPub, peerKey)
            }
            is ActiveRoomTarget.GroupChat -> {
                val keyMap = linkedMapOf<String, String>()
                if (!myPub.isNullOrBlank()) keyMap[myId] = myPub
                val group = _state.value.groupChats.firstOrNull { it.id == room.groupId }
                group?.members.orEmpty().forEach { m ->
                    val pk = m.publicKey
                    if (!pk.isNullOrBlank()) keyMap[m.userId] = pk
                }
                if (keyMap.isNotEmpty()) vault.encryptGroup(plaintextJson, keyMap) else plaintextJson
            }
            is ActiveRoomTarget.SpaceChannel -> {
                val keyMap = linkedMapOf<String, String>()
                if (!myPub.isNullOrBlank()) keyMap[myId] = myPub
                _state.value.activeSpaceMembers.forEach { member ->
                    val pk = member.publicKey
                    if (!pk.isNullOrBlank()) keyMap[member.userId] = pk
                }
                val memberIds = _state.value.activeSpaceMembers.map { it.userId }.toSet()
                (_state.value.friends + _state.value.onlineUsers)
                    .filter { it.userId in memberIds && !it.publicKey.isNullOrBlank() }
                    .forEach { keyMap[it.userId] = it.publicKey!! }
                if (keyMap.isNotEmpty()) vault.encryptGroup(plaintextJson, keyMap) else plaintextJson
            }
        }
    }

    private fun submitEditMessage(target: ChatMessageUi, newText: String) {
        val room = _state.value.activeRoom ?: return
        val me = _state.value.user ?: return
        viewModelScope.launch {
            val payload = PayloadCodec.encodeTextPayload(text = newText.trim())
            val encrypted = encryptForRoom(room, me.userId, payload)
            runCatching { api.editMessage(target.id, mapOf("content" to encrypted)) }
                .onSuccess {
                    _state.update { st ->
                        st.copy(
                            editingMessage = null,
                            messages = st.messages.map { m ->
                                if (m.id == target.id) m.copy(decoded = PayloadCodec.decodePlaintext(payload), edited = true) else m
                            },
                        )
                    }
                }
        }
    }

    fun reactToMessage(messageId: String, emoji: String) {
        val myId = _state.value.user?.userId ?: return
        val myName = _state.value.user?.username ?: "me"
        viewModelScope.launch {
            runCatching { api.reactMessage(messageId, mapOf("emoji" to emoji)) }
                .onSuccess {
                    _state.update { st ->
                        st.copy(
                            selectedMessageForActions = null,
                            activeSheet = if (st.activeSheet == MainSheet.MESSAGE_ACTIONS) MainSheet.NONE else st.activeSheet,
                            messages = st.messages.map { msg ->
                                if (msg.id != messageId) msg
                                else {
                                    val existing = msg.reactions.any { it.userId == myId && it.emoji == emoji }
                                    val nextReactions = if (existing) {
                                        msg.reactions.filterNot { it.userId == myId && it.emoji == emoji }
                                    } else {
                                        msg.reactions + ReactionDto(emoji, myId, myName)
                                    }
                                    msg.copy(reactions = nextReactions)
                                }
                            },
                        )
                    }
                }
        }
    }

    fun deleteMessage(messageId: String) {
        viewModelScope.launch {
            runCatching { api.deleteMessage(messageId) }.onSuccess {
                _state.update { st ->
                    st.copy(
                        selectedMessageForActions = null,
                        activeSheet = MainSheet.NONE,
                        messages = st.messages.filterNot { it.id == messageId },
                    )
                }
            }
        }
    }

    fun pinMessageToChannel(msg: ChatMessageUi) {
        viewModelScope.launch {
            runCatching { api.pinChannelMessage(mapOf("messageId" to msg.id, "roomId" to msg.roomId)) }
                .onSuccess { _state.update { it.copy(bannerMessage = "Pinned message to channel", activeSheet = MainSheet.NONE) } }
        }
    }

    fun bookmarkPrivateMessage(msg: ChatMessageUi) {
        viewModelScope.launch {
            val roomLabel = when (val room = _state.value.activeRoom) {
                is ActiveRoomTarget.DirectMessage -> room.peerName
                is ActiveRoomTarget.GroupChat -> room.name
                is ActiveRoomTarget.SpaceChannel -> "${room.spaceName} / #${room.channelName}"
                null -> ""
            }
            val preview = msg.decoded.text.ifBlank {
                when {
                    msg.decoded.mediaUrl != null -> "[Attachment]"
                    msg.decoded.gifUrl != null -> "[GIF]"
                    else -> ""
                }
            }
            runCatching {
                api.savePrivatePinOrStar(
                    mapOf(
                        "messageId" to msg.id,
                        "kind" to "star",
                        "preview" to preview,
                        "roomLabel" to roomLabel,
                    )
                )
            }.onSuccess {
                _state.update { it.copy(bannerMessage = "Saved to personal bookmarks", activeSheet = MainSheet.NONE) }
                refreshBootstrap()
            }.onFailure { err ->
                _state.update { it.copy(bannerMessage = err.message ?: "Could not save message") }
            }
        }
    }

    fun openSavedMessages() {
        openSheet(MainSheet.SAVED_MESSAGES)
        loadSavedMessages()
        val room = _state.value.activeRoom
        if (room is ActiveRoomTarget.SpaceChannel) {
            loadChannelPins("space:${room.spaceId}:${room.channelId}")
        }
    }

    fun loadSavedMessages() {
        viewModelScope.launch {
            runCatching { api.getSavedMessages() }.onSuccess { res ->
                _state.update { it.copy(savedMessages = res.items.orEmpty()) }
            }
        }
    }

    fun loadChannelPins(roomId: String) {
        viewModelScope.launch {
            runCatching { api.getChannelPins(roomId) }.onSuccess { res ->
                if (res.ok) _state.update { it.copy(channelPins = res.pins.orEmpty()) }
            }
        }
    }

    fun removeSavedMessage(item: SavedMessageDto) {
        viewModelScope.launch {
            runCatching { api.deleteSavedMessage(item.messageId, item.kind) }
                .onSuccess {
                    _state.update { st ->
                        st.copy(savedMessages = st.savedMessages.filterNot { it.id == item.id }, bannerMessage = "Removed from saved")
                    }
                    refreshBootstrap()
                }
                .onFailure { err -> _state.update { it.copy(bannerMessage = err.message ?: "Could not remove saved message") } }
        }
    }

    fun removeChannelPin(item: ChannelPinDto) {
        viewModelScope.launch {
            runCatching { api.deleteChannelPin(item.messageId) }
                .onSuccess {
                    _state.update { st ->
                        st.copy(channelPins = st.channelPins.filterNot { it.id == item.id }, bannerMessage = "Pin removed")
                    }
                }
                .onFailure { err -> _state.update { it.copy(bannerMessage = err.message ?: "Could not remove pin") } }
        }
    }

    fun consumeJumpTarget() {
        _state.update { it.copy(pendingJumpMessageId = null) }
    }

    fun jumpToSavedRoom(roomId: String, messageId: String, spaceIdHint: String? = null, channelIdHint: String? = null) {
        if (roomId.isBlank()) return
        closeSheet()
        val myId = _state.value.user?.userId.orEmpty()
        if (roomId.startsWith("space:")) {
            val parts = roomId.split(":")
            val spaceId = parts.getOrNull(1)?.takeIf { it.isNotBlank() } ?: spaceIdHint ?: return
            val channelId = parts.getOrNull(2)?.takeIf { it.isNotBlank() } ?: channelIdHint ?: return
            viewModelScope.launch {
                val cached = _state.value.communitySpaces.firstOrNull { it.stableId == spaceId }
                    ?: _state.value.activeSpaceDetail?.takeIf { it.stableId == spaceId }
                val fetched = runCatching { api.getSpace(spaceId).space }.getOrNull()
                val space = fetched ?: cached
                val channel = space?.channels.orEmpty().firstOrNull { it.id == channelId }
                if (space != null && channel != null) {
                    val members = space.members.orEmpty().mapNotNull { el ->
                        runCatching {
                            if (el.isJsonObject) gson.fromJson(el, SpaceMemberDto::class.java)
                            else SpaceMemberDto(userId = el.asString)
                        }.getOrNull()
                    }
                    _state.update { it.copy(activeSpaceDetail = space, activeSpaceMembers = members) }
                    openSpaceChannel(space, channel)
                    _state.update { it.copy(pendingJumpMessageId = messageId) }
                } else {
                    _state.update { it.copy(bannerMessage = "This channel is no longer available") }
                }
            }
            return
        }
        val group = _state.value.groupChats.firstOrNull { it.id == roomId }
        if (group != null) {
            openGroupChat(group)
            _state.update { it.copy(pendingJumpMessageId = messageId) }
            return
        }
        val peerId = roomId.split("_").firstOrNull { it.isNotBlank() && it != myId } ?: return
        val peer = (_state.value.friends + _state.value.onlineUsers).firstOrNull { it.userId == peerId }
            ?: _state.value.conversations.firstOrNull { it.otherUser?.userId == peerId || it.user?.userId == peerId }?.otherUser
        if (peer != null) {
            openDirectMessage(peer)
            _state.update { it.copy(pendingJumpMessageId = messageId) }
        } else {
            _state.update { it.copy(bannerMessage = "Open this conversation from your DM list to view it") }
        }
    }

    fun startReply(msg: ChatMessageUi) {
        _state.update { it.copy(replyingTo = msg, editingMessage = null, activeSheet = MainSheet.NONE) }
    }

    fun startEdit(msg: ChatMessageUi) {
        _state.update { it.copy(editingMessage = msg, replyingTo = null, activeSheet = MainSheet.NONE) }
    }

    fun cancelComposerMode() {
        _state.update { it.copy(replyingTo = null, editingMessage = null) }
    }

    fun openMessageActions(msg: ChatMessageUi) {
        _state.update { it.copy(selectedMessageForActions = msg, activeSheet = MainSheet.MESSAGE_ACTIONS) }
    }

    fun emitTyping(isTyping: Boolean) {
        currentRoomId()?.let { socketManager.emitTyping(it, isTyping) }
    }

    // --- Notes, Status, Profile, Friends, Spaces, Tickets ---

    fun saveNote(
        text: String,
        emoji: String,
        gif: String = "",
        duration: String = "1day",
        customDurationMinutes: Int? = null,
    ) {
        viewModelScope.launch {
            val payload = buildMap<String, Any?> {
                put("text", text.trim())
                put("emoji", emoji.trim())
                put("gif", gif.trim())
                put("duration", duration)
                if (duration == "custom" && customDurationMinutes != null) {
                    put("customDurationMinutes", customDurationMinutes)
                }
            }
            runCatching { api.saveNote(payload) }
                .onSuccess { res ->
                    if (res["ok"] == false) {
                        _state.update { it.copy(bannerMessage = res["message"]?.toString() ?: "Could not post note") }
                        return@onSuccess
                    }
                    _state.update { it.copy(activeSheet = MainSheet.NONE, bannerMessage = "Note posted!") }
                    refreshBootstrap()
                }
                .onFailure { err ->
                    _state.update { it.copy(bannerMessage = err.message ?: "Could not post note") }
                }
        }
    }

    fun deleteNote() {
        viewModelScope.launch {
            runCatching { api.deleteNote() }.onSuccess {
                _state.update { it.copy(activeSheet = MainSheet.NONE, bannerMessage = "Note cleared") }
                refreshBootstrap()
            }
        }
    }

    fun reactToNote(userId: String, emoji: String) {
        viewModelScope.launch {
            runCatching { api.reactToNote(userId, mapOf("emoji" to emoji)) }
                .onSuccess { _state.update { it.copy(bannerMessage = "Reacted $emoji to note!") } }
        }
    }

    fun updateStatus(status: String) {
        viewModelScope.launch {
            runCatching { api.updateStatus(mapOf("status" to status)) }
                .onSuccess { _state.update { it.copy(user = it.user?.copy(status = status)) } }
        }
    }

    fun updateActivity(activity: String) {
        viewModelScope.launch {
            runCatching { api.updateActivity(mapOf("activity" to activity)) }
                .onSuccess { _state.update { it.copy(user = it.user?.copy(customActivity = activity)) } }
        }
    }

    fun uploadProfileImage(uri: android.net.Uri, isBanner: Boolean) {
        val me = _state.value.user ?: return
        viewModelScope.launch(Dispatchers.IO) {
            _state.update { it.copy(uploadingMedia = true) }
            runCatching {
                val resolver = getApplication<Application>().contentResolver
                val mime = resolver.getType(uri) ?: "image/jpeg"
                val bytes = resolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: error("Could not read the selected image")
                require(bytes.size <= 100 * 1024 * 1024) { "Image exceeds the 100MB limit" }
                val fileName = if (isBanner) "banner_${me.userId}.jpg" else "avatar_${me.userId}.jpg"
                val part = MultipartBody.Part.createFormData(
                    "file",
                    fileName,
                    bytes.toRequestBody(mime.toMediaType()),
                )
                val up = api.uploadFile(part)
                val url = up.url ?: up.fileUrl ?: error(up.message ?: "Upload failed")
                val res = api.updateProfile(
                    mapOf((if (isBanner) "banner" else "avatar") to url)
                )
                if (res.ok && res.user != null) {
                    _state.update { it.copy(user = res.user) }
                }
            }.onSuccess {
                _state.update {
                    it.copy(
                        uploadingMedia = false,
                        bannerMessage = if (isBanner) "Profile banner updated!" else "Avatar updated!",
                    )
                }
            }.onFailure { err ->
                _state.update {
                    it.copy(
                        uploadingMedia = false,
                        bannerMessage = err.message ?: "Image upload failed",
                    )
                }
            }
        }
    }

    fun updateProfile(displayName: String, bio: String, pronouns: String, allowOneTime: Boolean, allowGroupAdds: Boolean) {
        viewModelScope.launch {
            runCatching {
                api.updateProfile(
                    mapOf(
                        "displayName" to displayName,
                        "bio" to bio,
                        "pronouns" to pronouns,
                        "allowOneTimeMessages" to allowOneTime,
                        "allowGroupAdds" to allowGroupAdds,
                    )
                )
            }.onSuccess { res ->
                if (res.ok && res.user != null) {
                    _state.update { it.copy(user = res.user, bannerMessage = "Profile saved!") }
                }
            }
        }
    }

    fun changePassword(oldPass: String, newPass: String) {
        viewModelScope.launch {
            val userId = _state.value.user?.userId
            if (userId.isNullOrBlank()) return@launch
            if (newPass.length < 8) {
                _state.update { it.copy(bannerMessage = "New password must be at least 8 characters.") }
                return@launch
            }
            runCatching {
                val escrow = vault.encryptPrivateKeyBackup(userId, newPass).getOrThrow()
                api.changePassword(
                    mapOf(
                        "currentPassword" to oldPass,
                        "newPassword" to newPass,
                        "encryptedPrivateKey" to escrow.encryptedPrivateKeyB64,
                        "keySalt" to escrow.keySalt,
                    )
                )
            }
                .onSuccess { res ->
                    _state.update { it.copy(bannerMessage = res.message ?: "Password changed") }
                }
                .onFailure { err ->
                    _state.update { it.copy(bannerMessage = err.message ?: "Could not change password") }
                }
        }
    }

    fun searchUsers(query: String) {
        if (query.isBlank()) {
            _state.update { it.copy(searchResults = emptyList()) }
            return
        }
        viewModelScope.launch {
            runCatching { api.searchUsers(query.trim()) }
                .onSuccess { res -> _state.update { it.copy(searchResults = res.users.orEmpty()) } }
        }
    }

    fun sendFriendRequest(userId: String) {
        viewModelScope.launch {
            runCatching { api.sendFriendRequest(mapOf("recipientId" to userId)) }
                .onSuccess { res -> _state.update { it.copy(bannerMessage = res.message ?: "Friend request sent") } }
        }
    }

    fun acceptFriend(userId: String) {
        viewModelScope.launch {
            runCatching { api.acceptFriendRequest(mapOf("requesterId" to userId)) }
                .onSuccess { refreshBootstrap() }
        }
    }

    fun rejectFriend(userId: String) {
        viewModelScope.launch {
            runCatching { api.rejectFriendRequest(mapOf("requesterId" to userId)) }
                .onSuccess { refreshBootstrap() }
        }
    }

    fun removeFriend(userId: String) {
        viewModelScope.launch {
            runCatching { api.removeFriend(mapOf("friendId" to userId)) }
                .onSuccess { refreshBootstrap() }
        }
    }

    fun blockUser(userId: String) {
        viewModelScope.launch {
            runCatching { api.blockUser(mapOf("targetUserId" to userId)) }
                .onSuccess {
                    _state.update { it.copy(activeSheet = MainSheet.NONE, bannerMessage = "User blocked") }
                    refreshBootstrap()
                }
        }
    }

    fun unblockUser(userId: String) {
        viewModelScope.launch {
            runCatching { api.unblockUser(mapOf("targetUserId" to userId)) }
                .onSuccess { refreshBootstrap() }
        }
    }

    fun setNickname(userId: String, nickname: String) {
        viewModelScope.launch {
            runCatching { api.setNickname(mapOf("targetUserId" to userId, "nickname" to nickname)) }
                .onSuccess { refreshBootstrap() }
        }
    }

    fun sendOneTimeMessage(userId: String, message: String) {
        viewModelScope.launch {
            runCatching { api.sendOneTimeMessage(mapOf("recipientId" to userId, "content" to message)) }
                .onSuccess { res ->
                    _state.update { it.copy(activeSheet = MainSheet.NONE, bannerMessage = res.message ?: "One-time message sent") }
                }
        }
    }

    fun actOnMessageRequest(reqId: String, action: String) {
        viewModelScope.launch {
            runCatching { api.actOnMessageRequest(mapOf("requestId" to reqId, "action" to action)) }
                .onSuccess { refreshBootstrap() }
        }
    }

    fun createGroup(name: String, memberIds: List<String>) {
        if (name.isBlank()) return
        viewModelScope.launch {
            runCatching { api.createGroup(mapOf("name" to name.trim(), "memberIds" to memberIds)) }
                .onSuccess {
                    _state.update { it.copy(activeSheet = MainSheet.NONE, bannerMessage = "Group \"$name\" created") }
                    refreshBootstrap()
                }
        }
    }

    fun leaveGroup(groupId: String) {
        viewModelScope.launch {
            runCatching { api.leaveGroup(groupId) }.onSuccess { refreshBootstrap() }
        }
    }

    fun createSpace(name: String, description: String, category: String, isPublic: Boolean) {
        if (name.isBlank()) return
        viewModelScope.launch {
            runCatching {
                api.createSpace(
                    mapOf("name" to name.trim(), "description" to description, "category" to category, "isPublic" to isPublic)
                )
            }.onSuccess { res ->
                _state.update { it.copy(activeSheet = MainSheet.NONE, bannerMessage = "Space \"${res.space?.name ?: name}\" created!") }
                refreshBootstrap()
                res.space?.stableId?.takeIf { it.isNotBlank() }?.let { selectSpace(it) }
            }
        }
    }

    fun createChannel(spaceId: String, name: String, type: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            runCatching { api.createChannel(spaceId, mapOf("name" to name.trim(), "type" to type)) }
                .onSuccess {
                    _state.update { it.copy(activeSheet = MainSheet.NONE) }
                    selectSpace(spaceId)
                }
        }
    }

    fun loadExploreSpaces(query: String = "", category: String? = null) {
        viewModelScope.launch {
            runCatching { api.exploreSpaces(query.ifBlank { null }, category) }
                .onSuccess { res -> _state.update { it.copy(exploreSpaces = res.spaces.orEmpty()) } }
        }
    }

    fun previewPublicSpace(spaceId: String) {
        viewModelScope.launch {
            runCatching { api.previewPublicSpace(spaceId) }
                .onSuccess { res -> _state.update { it.copy(previewSpace = res.space) } }
        }
    }

    fun joinPublicSpace(spaceId: String) {
        viewModelScope.launch {
            runCatching { api.joinPublicSpace(spaceId) }
                .onSuccess {
                    _state.update { it.copy(previewSpace = null, activeSheet = MainSheet.NONE, bannerMessage = "Joined Space!") }
                    refreshBootstrap()
                    selectSpace(spaceId)
                }
        }
    }

    fun joinSpaceByInvite(code: String) {
        if (code.isBlank()) return
        viewModelScope.launch {
            runCatching { api.joinSpaceByInvite(code.trim()) }
                .onSuccess { res ->
                    _state.update { it.copy(activeSheet = MainSheet.NONE, bannerMessage = "Joined via invite!") }
                    refreshBootstrap()
                    res.space?.stableId?.takeIf { it.isNotBlank() }?.let { selectSpace(it) }
                }
        }
    }

    fun leaveSpace(spaceId: String) {
        viewModelScope.launch {
            runCatching { api.leaveSpace(spaceId) }.onSuccess {
                _state.update { it.copy(activeSpaceDetail = null, activeRoom = null) }
                refreshBootstrap()
            }
        }
    }

    fun markAllNotificationsRead() {
        viewModelScope.launch {
            runCatching { api.markAllNotificationsRead() }.onSuccess { refreshBootstrap() }
        }
    }

    fun markNotificationRead(id: String) {
        viewModelScope.launch {
            runCatching { api.markNotificationRead(id) }.onSuccess { refreshBootstrap() }
        }
    }

    fun loadMyTickets() {
        val uid = _state.value.user?.userId ?: return
        viewModelScope.launch {
            runCatching { api.getMyTickets(uid) }
                .onSuccess { res -> _state.update { it.copy(tickets = res.tickets.orEmpty()) } }
        }
    }

    fun submitSupportTicket(category: String, subject: String, description: String, email: String) {
        val u = _state.value.user
        viewModelScope.launch {
            runCatching {
                api.submitTicket(
                    category = category.toRequestBody("text/plain".toMediaType()),
                    subject = subject.toRequestBody("text/plain".toMediaType()),
                    description = description.toRequestBody("text/plain".toMediaType()),
                    email = (email.ifBlank { u?.email ?: "" }).takeIf { it.isNotBlank() }?.toRequestBody("text/plain".toMediaType()),
                    userId = u?.userId?.toRequestBody("text/plain".toMediaType()),
                    username = u?.username?.toRequestBody("text/plain".toMediaType()),
                    media = emptyList(),
                )
            }.onSuccess { res ->
                _state.update { it.copy(bannerMessage = res.message ?: "Support ticket submitted!") }
                loadMyTickets()
            }
        }
    }

    fun submitUserReport(targetId: String, reason: String, details: String) {
        viewModelScope.launch {
            runCatching { api.submitReport(mapOf("targetUserId" to targetId, "reason" to reason, "details" to details)) }
                .onSuccess { res ->
                    _state.update { it.copy(activeSheet = MainSheet.NONE, reportTargetUser = null, bannerMessage = res.message ?: "Report sent") }
                }
        }
    }

    // --- Calls & Sheets ---

    fun startVoiceCall(
        withVideo: Boolean,
        overrideRoom: String? = null,
        overrideLabel: String? = null,
    ) {
        val roomId = overrideRoom ?: currentRoomId() ?: return
        val label = overrideLabel ?: when (val r = _state.value.activeRoom) {
            is ActiveRoomTarget.DirectMessage -> r.peerName
            is ActiveRoomTarget.GroupChat -> r.name
            is ActiveRoomTarget.SpaceChannel -> "#${r.channelName}"
            null -> roomId
        }
        val myName = _state.value.user?.displayName ?: _state.value.user?.username ?: "SpaceUser"
        callManager.joinCall(roomId, label, myName, withVideo)
    }

    fun toggleMic() = callManager.toggleMic()
    fun toggleCamera() = callManager.toggleCamera()
    fun endCall() = callManager.endCall()

    fun openMemberProfile(member: UserDto) {
        _state.update { it.copy(selectedMemberProfile = member, activeSheet = MainSheet.MEMBER_PROFILE) }
    }

    fun openReportUser(user: UserDto) {
        _state.update { it.copy(reportTargetUser = user, activeSheet = MainSheet.REPORT_USER) }
    }

    fun openSheet(sheet: MainSheet) {
        if (sheet == MainSheet.SPACES_DISCOVERY) loadExploreSpaces()
        if (sheet == MainSheet.SUPPORT_TICKETS) loadMyTickets()
        _state.update { it.copy(activeSheet = sheet) }
    }

    fun closeSheet() {
        _state.update { it.copy(activeSheet = MainSheet.NONE) }
    }

    fun clearBanner() {
        _state.update { it.copy(bannerMessage = null) }
    }

    fun showBanner(msg: String) {
        _state.update { it.copy(bannerMessage = msg) }
    }

    override fun onCleared() {
        super.onCleared()
        socketManager.disconnect()
    }
}
