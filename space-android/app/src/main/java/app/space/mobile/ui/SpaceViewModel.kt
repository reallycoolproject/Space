package app.space.mobile.ui

import app.space.mobile.LocalAlerts
import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.net.Uri
import android.util.Base64
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.core.content.ContextCompat
import app.space.mobile.BuildConfig
import app.space.mobile.CallForegroundService
import app.space.mobile.data.SpaceSessionManager
import app.space.mobile.data.crypto.EscrowBackup
import app.space.mobile.data.crypto.SpaceCoreBridge
import app.space.mobile.data.network.ApiObject
import app.space.mobile.data.network.BootstrapSnapshot
import app.space.mobile.data.network.ChatMessage
import app.space.mobile.data.network.SpaceApiClient
import app.space.mobile.data.network.SpaceApiException
import app.space.mobile.data.network.SupportTicket
import app.space.mobile.data.network.MessageKeyPacket
import app.space.mobile.data.network.TicketUploadPart
import app.space.mobile.data.network.UserProfile
import app.space.mobile.data.security.AndroidCredentialStore
import app.space.mobile.data.socket.RealtimeEvent
import app.space.mobile.data.socket.RealtimeMessage
import app.space.mobile.data.socket.SpaceRealtimeClient
import app.space.mobile.media.NativeWebRtcPeerEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import java.security.SecureRandom

private const val MAX_ENCRYPTED_ATTACHMENT_BYTES = 40 * 1024 * 1024
private const val RECOVERY_KEY_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

private fun generateAccountRecoveryKey(): String {
    val random = SecureRandom()
    return (0 until 24)
        .map { RECOVERY_KEY_ALPHABET[random.nextInt(RECOVERY_KEY_ALPHABET.length)] }
        .joinToString("")
        .chunked(4)
        .joinToString("-")
}

class SpaceViewModel(application: Application) : AndroidViewModel(application), SpaceActions {
    private val credentials = AndroidCredentialStore(application)
    private val crypto = SpaceCoreBridge()
    private val sessionManager = SpaceSessionManager(credentials, crypto)
    private val preferences = application.getSharedPreferences("space_settings_v2", Application.MODE_PRIVATE)
    private val _state = MutableStateFlow(
        SpaceUiState(
            serverUrl = preferences.getString("server_url", BuildConfig.DEFAULT_SERVER_URL)
                ?: BuildConfig.DEFAULT_SERVER_URL,
            themeId = preferences.getString("theme_id", "frutiger-metro") ?: "frutiger-metro",
            textScale = preferences.getFloat("text_scale", 1f),
        )
    )
    val state: StateFlow<SpaceUiState> = _state.asStateFlow()

    private var api = createApi(_state.value.serverUrl)
    private var realtime: SpaceRealtimeClient? = null
    private var bootstrapSnapshot: BootstrapSnapshot? = null
    private var selectedSpaceDetails: JSONObject? = null
    private var pendingChannelSelection: String? = null
    private var pendingNotification: NotificationSummary? = null
    private var pendingIncomingCallAction: Pair<String, Boolean>? = null
    private var privateKeyB64: String? = null
    private var publicKeyB64: String? = null
    private var typingJob: Job? = null
    private var friendSearchJob: Job? = null
    private var exploreJob: Job? = null
    private var isTyping = false
    private var mediaEngine: NativeWebRtcPeerEngine? = null
    private var mediaSessionId: String? = null
    private val pendingMediaSignals = mutableMapOf<String, MutableList<Pair<String, JSONObject>>>()
    private val historyShareAttempts = mutableSetOf<String>()
    private val historyShareInFlight = mutableSetOf<String>()
    private val subscriptions = mutableListOf<AutoCloseable>()

    init {
        viewModelScope.launch {
            try {
                restoreExistingSession()
            } catch (error: Exception) {
                publishError(error)
            } finally {
                _state.update { it.copy(isLoading = false) }
            }
        }
    }

    override fun signIn(identifier: String, password: String, serverUrl: String) {
        if (identifier.isBlank() || password.isBlank()) {
            _state.update { it.copy(authError = "Enter your username or email and password.") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(authBusy = true, authError = null, error = null) }
            try {
                configureServer(serverUrl)
                val result = api.login(identifier.trim(), password)
                _state.update { it.copy(user = result.user.toSpaceUser(), isAuthenticated = true) }
                val keysReady = try {
                    loadOrRestoreKeys(password, result.user)
                } catch (keyError: Exception) {
                    _state.update {
                        it.copy(
                            needsKeyUnlock = true,
                            cryptoReady = false,
                            authError = errorMessage(keyError),
                        )
                    }
                    false
                }
                loadWorkspace(keysReady)
            } catch (error: Exception) {
                _state.update { it.copy(authError = errorMessage(error)) }
            } finally {
                _state.update { it.copy(authBusy = false, isLoading = false) }
            }
        }
    }

    override fun signUp(email: String, username: String, password: String, serverUrl: String) {
        if (email.isBlank() || username.isBlank() || password.isBlank()) {
            _state.update { it.copy(authError = "Complete each field to create your account.") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(authBusy = true, authError = null, error = null) }
            try {
                configureServer(serverUrl)
                val result = api.register(email.trim(), username.trim(), password)
                _state.update { it.copy(user = result.user.toSpaceUser(), isAuthenticated = true) }
                val keysReady = loadOrRestoreKeys(password, result.user)
                loadWorkspace(keysReady)
            } catch (error: Exception) {
                _state.update { it.copy(authError = errorMessage(error)) }
            } finally {
                _state.update { it.copy(authBusy = false, isLoading = false) }
            }
        }
    }

    override fun recoverPassword(identifier: String, recoveryKey: String, newPassword: String, serverUrl: String) {
        val cleanIdentifier = identifier.trim()
        val cleanRecoveryKey = recoveryKey.trim().uppercase(Locale.ROOT)
        if (cleanIdentifier.isBlank() || cleanRecoveryKey.isBlank() || newPassword.length < 8) {
            _state.update { it.copy(recoveryError = "Enter your username or email, recovery key, and a password of at least 8 characters.") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(recoveryBusy = true, recoveryError = null, recoveryMessage = null) }
            try {
                configureServer(serverUrl)
                val challenge = api.verifyRecoveryKey(cleanIdentifier, cleanRecoveryKey)
                val privateKey = crypto.restorePrivateKeyBackup(
                    EscrowBackup(
                        publicKeyB64 = challenge.publicKey,
                        encryptedPrivateKeyB64 = challenge.encryptedPrivateKey,
                        keySalt = challenge.keySalt,
                    ),
                    cleanRecoveryKey,
                    challenge.publicKey,
                )
                if (!crypto.verifyKeyPair(privateKey, challenge.publicKey)) {
                    throw IllegalStateException("The recovery key did not unlock the account encryption key.")
                }
                val backup = crypto.encryptPrivateKeyBackup(privateKey, challenge.publicKey, newPassword)
                api.resetPassword(
                    resetToken = challenge.resetToken,
                    newPassword = newPassword,
                    encryptedPrivateKey = backup.encryptedPrivateKeyB64,
                    keySalt = backup.keySalt,
                )
                _state.update {
                    it.copy(
                        recoveryBusy = false,
                        recoveryMessage = "Password reset. Sign in with your new password.",
                        isSignUp = false,
                    )
                }
            } catch (error: Exception) {
                _state.update {
                    it.copy(
                        recoveryBusy = false,
                        recoveryError = errorMessage(error),
                    )
                }
            }
        }
    }

    override fun clearPasswordRecoveryNotice() {
        _state.update { it.copy(recoveryError = null, recoveryMessage = null) }
    }

    override fun setSignUpMode(enabled: Boolean) {
        _state.update {
            it.copy(
                isSignUp = enabled,
                authError = null,
                recoveryError = null,
                recoveryMessage = null,
            )
        }
    }

    override fun setServerUrl(url: String) {
        _state.update { it.copy(serverUrl = url.trim(), authError = null) }
        preferences.edit().putString("server_url", url.trim()).apply()
    }

    override fun completeOnboarding(displayName: String, avatar: Uri?) {
        if (displayName.isBlank()) {
            _state.update { it.copy(onboardingError = "Enter a display name.") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(onboardingBusy = true, onboardingError = null) }
            try {
                val avatarUrl = avatar?.let { uploadUri(it).first }
                api.completeOnboarding(displayName.trim(), avatarUrl)
                reloadWorkspace()
            } catch (error: Exception) {
                _state.update { it.copy(onboardingError = errorMessage(error)) }
            } finally {
                _state.update { it.copy(onboardingBusy = false) }
            }
        }
    }

    override fun updateProfile(
        displayName: String,
        bio: String,
        pronouns: String,
        gradientColor1: String,
        gradientColor2: String,
        gradientAngle: Int,
        avatar: Uri?,
        banner: Uri?,
    ) {
        if (displayName.isBlank()) {
            _state.update { it.copy(error = "Display name cannot be blank.") }
            return
        }
        val gradientColorPattern = Regex("^#[0-9A-Fa-f]{6}$")
        if (!gradientColorPattern.matches(gradientColor1) || !gradientColorPattern.matches(gradientColor2)) {
            _state.update { it.copy(error = "Gradient colors must use #RRGGBB format.") }
            return
        }
        viewModelScope.launch {
            try {
                val avatarUrl = avatar?.let { uploadUri(it).first }
                val bannerUrl = banner?.let { uploadUri(it).first }
                api.updateProfile(
                    displayName.trim(),
                    bio.trim().ifBlank { null },
                    pronouns.trim().ifBlank { null },
                    gradientColor1,
                    gradientColor2,
                    gradientAngle.coerceIn(0, 360),
                    avatarUrl,
                    bannerUrl,
                )
                reloadWorkspace()
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    override fun updatePresenceStatus(status: String) {
        if (status !in setOf("active", "inactive", "dnd", "offline")) {
            publishError(IllegalArgumentException("Choose a supported presence status."))
            return
        }
        viewModelScope.launch {
            try {
                api.updatePresenceStatus(status)
                _state.update { current ->
                    current.copy(user = current.user?.copy(status = status))
                }
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    override fun updateCustomActivity(activity: String) {
        val normalized = activity.trim()
        if (normalized.length > 100) {
            publishError(IllegalArgumentException("Custom activity must be 100 characters or fewer."))
            return
        }
        viewModelScope.launch {
            try {
                api.updateCustomActivity(normalized)
                _state.update { current ->
                    current.copy(user = current.user?.copy(customActivity = normalized.ifBlank { null }))
                }
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    override fun updateMyNote(
        text: String,
        emoji: String,
        gif: String,
        duration: String,
        customDurationMinutes: Int?,
    ) {
        val noteText = text.trim()
        val noteEmoji = emoji.trim()
        val noteGif = gif.trim()
        if (noteText.length > 150 || noteEmoji.length > 16 || noteGif.length > 2048) {
            publishError(IllegalArgumentException("Note text, emoji, or GIF URL exceeds its allowed length."))
            return
        }
        if (noteText.isBlank() && noteEmoji.isBlank() && noteGif.isBlank()) {
            publishError(IllegalArgumentException("Add text, an emoji, or a GIF to your note."))
            return
        }
        if (noteGif.isNotBlank() &&
            !noteGif.startsWith("/uploads/") &&
            !noteGif.startsWith("https://", ignoreCase = true) &&
            !noteGif.startsWith("http://", ignoreCase = true)
        ) {
            publishError(IllegalArgumentException("GIF must be an HTTP(S) URL or a Space upload path."))
            return
        }
        if (duration !in setOf("1hour", "4hours", "1day", "manual", "custom")) {
            publishError(IllegalArgumentException("Choose a supported note duration."))
            return
        }
        if (duration == "custom" && (customDurationMinutes == null || customDurationMinutes !in 1..527040)) {
            publishError(IllegalArgumentException("Custom note duration must be from 1 minute to 366 days."))
            return
        }
        viewModelScope.launch {
            try {
                val currentNote = _state.value.user?.note
                api.updateMyNote(
                    noteText,
                    noteEmoji,
                    noteGif,
                    duration,
                    customDurationMinutes,
                    currentNote?.customEmojiJson,
                )
                reloadWorkspace()
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    override fun deleteMyNote() {
        viewModelScope.launch {
            try {
                api.deleteMyNote()
                reloadWorkspace()
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    override fun deleteAccount() {
        if (_state.value.accountDeletionBusy) return
        viewModelScope.launch {
            _state.update { it.copy(accountDeletionBusy = true, error = null) }
            try {
                api.deleteAccount()
                logout()
            } catch (error: Exception) {
                _state.update { it.copy(accountDeletionBusy = false) }
                publishError(error)
            }
        }
    }

    override fun loadNoteActivity() {
        if (_state.value.activityLoading) return
        viewModelScope.launch {
            _state.update { it.copy(activityLoading = true) }
            try {
                refreshNoteActivity()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                publishError(error)
            } finally {
                _state.update { it.copy(activityLoading = false) }
            }
        }
    }

    override fun reactToNote(userId: String, emoji: String, customEmoji: CustomSpaceEmojiSummary?) {
        if (userId.isBlank() || (emoji.isBlank() && customEmoji == null)) {
            publishError(IllegalArgumentException("Choose a note and an emoji reaction."))
            return
        }
        viewModelScope.launch {
            try {
                api.reactToNote(userId, emoji, customEmoji)
                refreshNoteActivity()
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    override fun replyToNote(user: SpaceUser, noteText: String) {
        val notePreview = noteText.trim().take(120)
        if (notePreview.isBlank()) return
        openMemberMessage(user)
        _state.update {
            it.copy(pendingMessageDraft = "Replying to note: \"$notePreview\"\n\n")
        }
    }

    override fun clearPendingMessageDraft() {
        _state.update { it.copy(pendingMessageDraft = null) }
    }

    override fun loadSupportTickets() {
        val userId = _state.value.user?.id
            ?: return publishSupportError("Sign in to view your support tickets.")
        if (_state.value.supportLoading) return
        viewModelScope.launch {
            _state.update { it.copy(supportLoading = true, supportError = null, supportMessage = null) }
            try {
                val tickets = api.supportTickets(userId)
                if (_state.value.user?.id == userId) {
                    _state.update { it.copy(supportTickets = tickets) }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                publishSupportError(errorMessage(error))
            } finally {
                _state.update { it.copy(supportLoading = false) }
            }
        }
    }

    override fun createSupportTicket(
        type: String,
        subject: String,
        description: String,
        category: String,
        attachments: List<Uri>,
    ) {
        val cleanSubject = subject.trim()
        val cleanDescription = description.trim()
        if (cleanSubject.isBlank() || cleanSubject.length > 200 || cleanDescription.isBlank() || cleanDescription.length > 10_000) {
            publishSupportError("Add a subject and description within the displayed limits.")
            return
        }
        if (attachments.size > 5) {
            publishSupportError("Choose no more than five attachments.")
            return
        }
        if (_state.value.supportSubmitting) return
        viewModelScope.launch {
            _state.update { it.copy(supportSubmitting = true, supportError = null, supportMessage = null) }
            try {
                val ticket = api.createSupportTicket(
                    type,
                    cleanSubject,
                    cleanDescription,
                    category,
                    attachments.map(::ticketUploadPart),
                )
                _state.update {
                    it.copy(
                        supportTickets = (listOf(ticket) + it.supportTickets.filterNot { current -> current.id == ticket.id })
                            .sortedByDescending { current -> current.createdAt },
                        supportMessage = "Ticket submitted. Customer service will respond here.",
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                publishSupportError(errorMessage(error))
            } finally {
                _state.update { it.copy(supportSubmitting = false) }
            }
        }
    }

    override fun replyToSupportTicket(ticketId: String, content: String, attachments: List<Uri>) {
        val cleanContent = content.trim()
        if (cleanContent.isBlank() && attachments.isEmpty()) {
            publishSupportError("Write a reply or attach a file.")
            return
        }
        if (cleanContent.length > 5_000) {
            publishSupportError("Replies must be 5,000 characters or fewer.")
            return
        }
        if (attachments.size > 5) {
            publishSupportError("Choose no more than five attachments.")
            return
        }
        if (_state.value.supportSubmitting) return
        viewModelScope.launch {
            _state.update { it.copy(supportSubmitting = true, supportError = null, supportMessage = null) }
            try {
                val ticket = api.replyToSupportTicket(
                    ticketId,
                    cleanContent,
                    attachments.map(::ticketUploadPart),
                )
                replaceSupportTicket(ticket, "Reply sent.")
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                publishSupportError(errorMessage(error))
            } finally {
                _state.update { it.copy(supportSubmitting = false) }
            }
        }
    }

    override fun reopenSupportTicket(ticketId: String) {
        if (_state.value.supportSubmitting) return
        viewModelScope.launch {
            _state.update { it.copy(supportSubmitting = true, supportError = null, supportMessage = null) }
            try {
                val ticket = api.reopenSupportTicket(ticketId)
                replaceSupportTicket(ticket, "Ticket reopened.")
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                publishSupportError(errorMessage(error))
            } finally {
                _state.update { it.copy(supportSubmitting = false) }
            }
        }
    }

    override fun clearSupportFeedback() {
        _state.update { it.copy(supportError = null, supportMessage = null) }
    }

    private fun ticketUploadPart(uri: Uri): TicketUploadPart {
        val resolver = getApplication<Application>().contentResolver
        return TicketUploadPart(
            fileName = displayFileName(uri),
            contentType = resolver.getType(uri) ?: "application/octet-stream",
            openStream = { resolver.openInputStream(uri) },
        )
    }

    private fun replaceSupportTicket(ticket: SupportTicket, message: String) {
        _state.update {
            it.copy(
                supportTickets = it.supportTickets.map { current -> if (current.id == ticket.id) ticket else current },
                supportMessage = message,
            )
        }
    }

    private fun publishSupportError(message: String) {
        _state.update { it.copy(supportError = message, supportMessage = null) }
    }

    private suspend fun refreshNoteActivity() {
        val activityUsers = api.noteActivity()
            .mapNotNull { it.toJsonObject().toSpaceUser().takeIf { user -> user.id.isNotBlank() } }
        _state.update { it.copy(activityUsers = activityUsers) }
    }

    override fun unlockKeys(passphrase: String) {
        if (passphrase.isBlank()) {
            _state.update { it.copy(authError = "Enter your account password to unlock encryption.") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(authBusy = true, authError = null) }
            try {
                val backup = api.keyBackup()
                val encrypted = backup.encryptedPrivateKey
                    ?: throw IllegalStateException("No encrypted key backup is available for this account.")
                val salt = backup.keySalt
                    ?: throw IllegalStateException("The encrypted key backup is missing its recovery salt.")
                val publicKey = backup.publicKey
                    ?: _state.value.user?.publicKey
                    ?: throw IllegalStateException("The account's public encryption key is missing.")
                val accountId = credentials.activeAccountId()
                    ?: throw IllegalStateException("The authenticated account is no longer available.")
                val privateKey = crypto.restorePrivateKeyBackup(
                    EscrowBackup(publicKey, encrypted, salt),
                    passphrase,
                    publicKey,
                )
                if (!crypto.verifyKeyPair(privateKey, publicKey)) {
                    throw IllegalStateException("This password did not unlock the Space encryption key.")
                }
                credentials.savePrivateKey(accountId, publicKey, privateKey)
                privateKeyB64 = privateKey
                publicKeyB64 = publicKey
                _state.update { it.copy(needsKeyUnlock = false, cryptoReady = true, authError = null) }
                connectRealtime()
                reloadWorkspace()
            } catch (error: Exception) {
                _state.update { it.copy(authError = errorMessage(error)) }
            } finally {
                _state.update { it.copy(authBusy = false) }
            }
        }
    }

    override fun selectDestination(destination: AppDestination) {
        _state.update { it.copy(destination = destination) }
    }

    override fun selectHome() {
        leaveCurrentRoom()
        _state.update {
            it.copy(
                destination = AppDestination.SPACES,
                selectedSpaceId = null,
                selectedChannelId = null,
                selectedThreadId = null,
                selectedThreadTitle = null,
                threads = emptyList(),
                spaceEvents = emptyList(),
                eventsLoading = false,
                selectedRoomId = null,
                channels = emptyList(),
                spaceRoles = emptyList(),
                spaceCategories = emptyList(),
                spaceBans = emptyList(),
                spaceBansLoaded = false,
                channelPinnedMessageIds = emptySet(),
                members = emptyList(),
                messages = emptyList(),
                typingUsers = emptyList(),
                error = null,
            )
        }
    }

    override fun closeConversation() {
        leaveCurrentRoom()
        _state.update {
            it.copy(
                destination = AppDestination.MESSAGES,
                selectedSpaceId = null,
                selectedChannelId = null,
                selectedThreadId = null,
                selectedThreadTitle = null,
                threads = emptyList(),
                selectedRoomId = null,
                channels = emptyList(),
                channelPinnedMessageIds = emptySet(),
                members = emptyList(),
                messages = emptyList(),
                typingUsers = emptyList(),
                replyTo = null,
                error = null,
            )
        }
    }

    override fun searchPublicSpaces(query: String, category: String?) {
        exploreJob?.cancel()
        exploreJob = viewModelScope.launch {
            _state.update { it.copy(exploreLoading = true, exploreError = null) }
            delay(250)
            try {
                val results = api.exploreSpaces(query.trim(), category).mapNotNull { item ->
                    val json = item.toJsonObject()
                    val id = json.optString("id")
                    if (id.isBlank()) return@mapNotNull null
                    val tags = json.optJSONArray("tags")?.let { values ->
                        (0 until values.length()).mapNotNull { index ->
                            values.optString(index).takeIf(String::isNotBlank)
                        }
                    }.orEmpty()
                    PublicSpaceSummary(
                        id = id,
                        name = json.optString("name", "Space"),
                        description = json.optString("description"),
                        iconUrl = json.optString("icon").takeIf { it.isNotBlank() && it != "null" },
                        bannerUrl = json.optString("banner").takeIf { it.isNotBlank() && it != "null" },
                        category = json.optString("category", "Other"),
                        tags = tags,
                        memberCount = json.optInt("memberCount"),
                        channelCount = json.optInt("channelCount"),
                    )
                }
                _state.update { it.copy(publicSpaces = results, exploreLoading = false, exploreError = null) }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _state.update { it.copy(exploreLoading = false, exploreError = errorMessage(error)) }
            }
        }
    }

    override fun joinPublicSpace(spaceId: String) {
        viewModelScope.launch {
            try {
                api.joinPublicSpace(spaceId)
                reloadWorkspace()
                _state.value.spaces.firstOrNull { it.id == spaceId }?.let(::selectSpace)
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    override fun leaveSpace(spaceId: String) {
        viewModelScope.launch {
            try {
                api.leaveSpace(spaceId)
                if (_state.value.selectedSpaceId == spaceId) selectHome()
                reloadWorkspace()
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    override fun selectSpace(space: SpaceSummary) {
        clearTranslation()
        leaveCurrentRoom()
        _state.update {
            it.copy(
                destination = AppDestination.SPACES,
                selectedSpaceId = space.id,
                spaceSettings = null,
                spaceAssets = emptyList(),
                spacePermissions = 0,
                selectedChannelId = null,
                selectedThreadId = null,
                selectedThreadTitle = null,
                threads = emptyList(),
                spaceEvents = emptyList(),
                eventsLoading = true,
                selectedRoomId = null,
                channels = emptyList(),
                spaceRoles = emptyList(),
                spaceCategories = emptyList(),
                spaceBans = emptyList(),
                spaceBansLoaded = false,
                members = emptyList(),
                messages = emptyList(),
                typingUsers = emptyList(),
                error = null,
            )
        }
        loadSpaceEvents(space.id)
        viewModelScope.launch {
            try {
                val details = api.spaceDetails(space.id).toJsonObject()
                selectedSpaceDetails = details
                val voiceRooms = api.voiceRooms(space.id)
                val channels = parseChannels(details).map { channel ->
                    val room = voiceRooms.firstOrNull {
                        it.toJsonObject().optString("channelId") == channel.id
                    }?.toJsonObject()
                    if (channel.kind.equals("voice", true) && room != null) {
                        channel.copy(membersInVoice = parseRoomParticipants(room))
                    } else channel
                }
                val members = parseMembers(details)
                val permissions = currentSpacePermissions(details, _state.value.user?.id)
                _state.update {
                    it.copy(
                        channels = channels,
                        members = members,
                        spaceRoles = parseSpaceRoles(details),
                        spaceCategories = parseSpaceCategories(details),
                        spacePermissions = permissions,
                        spaceSettings = parseSpaceSettings(details),
                        spaceAssets = parseSpaceAssets(details),
                    )
                }
                val requestedChannelId = pendingChannelSelection
                pendingChannelSelection = null
                (channels.firstOrNull { it.id == requestedChannelId && !it.kind.equals("voice", true) }
                    ?: channels.firstOrNull { !it.kind.equals("voice", true) })?.let(::selectChannel)
                if (parseSpaceSettings(details).shareHistoryWithNewMembers) {
                    try {
                        shareEncryptedSpaceHistory(space.id, details)
                    } catch (error: Exception) {
                        publishError(error)
                    }
                }
            } catch (error: Exception) {
                pendingChannelSelection = null
                publishError(error)
            }
        }
    }

    override fun selectChannel(channel: ChannelSummary) {
        clearTranslation()
        val spaceId = _state.value.selectedSpaceId ?: return
        val oldRoomId = _state.value.selectedRoomId
        val roomId = if (channel.kind.equals("voice", true)) null else "space:$spaceId:${channel.id}"
        oldRoomId?.let { if (it != roomId) realtime?.leaveRoom(it) }
        _state.update {
            it.copy(
                selectedChannelId = channel.id,
                selectedThreadId = null,
                selectedThreadTitle = null,
                threads = emptyList(),
                threadsLoading = roomId != null,
                selectedRoomId = roomId,
                messages = emptyList(),
                channelPinnedMessageIds = emptySet(),
                typingUsers = emptyList(),
                error = null,
            )
        }
        if (roomId != null) {
            if (realtime?.isConnected() == true) realtime?.joinRoom(roomId)
            refreshMessages()
            loadChannelPins(roomId, spaceId, channel.id)
            viewModelScope.launch {
                try {
                    val includeArchived = (_state.value.spacePermissions and (1 shl 23)) != 0
                    val threads = api.channelThreads(spaceId, channel.id, includeArchived).mapNotNull { item ->
                        val json = item.toJsonObject()
                        val id = json.optString("id")
                        if (id.isBlank()) return@mapNotNull null
                        SpaceThreadSummary(
                            id = id,
                            title = json.optString("title", "Thread"),
                            archived = json.optBoolean("archived"),
                            locked = json.optBoolean("locked"),
                            createdBy = json.optString("createdBy"),
                        )
                    }
                    if (_state.value.selectedSpaceId == spaceId && _state.value.selectedChannelId == channel.id) {
                        _state.update { it.copy(threads = threads, threadsLoading = false) }
                    }
                } catch (error: Exception) {
                    if (_state.value.selectedSpaceId == spaceId && _state.value.selectedChannelId == channel.id) {
                        _state.update { it.copy(threadsLoading = false) }
                        publishError(error)
                    }
                }
            }
        }
    }

    override fun updateSpaceSettings(updates: SpaceSettingsUpdate) {
        val spaceId = _state.value.selectedSpaceId
            ?: return publishError(IllegalStateException("Select a Space before changing its settings."))
        viewModelScope.launch {
            try {
                val updated = api.updateSpaceSettings(spaceId, updates).toJsonObject()
                selectedSpaceDetails = updated
                val settings = parseSpaceSettings(updated)
                _state.update { current ->
                    current.copy(
                        spaceSettings = settings,
                        spaceAssets = parseSpaceAssets(updated),
                        spaces = current.spaces.map { if (it.id == spaceId) it.copy(name = settings.name) else it },
                    )
                }
                if (settings.shareHistoryWithNewMembers) {
                    shareEncryptedSpaceHistory(spaceId, updated)
                }
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    override fun deleteCurrentSpace() {
        val spaceId = _state.value.selectedSpaceId
            ?: return publishError(IllegalStateException("Select a Space before deleting it."))
        val space = _state.value.spaces.firstOrNull { it.id == spaceId }
        if (space?.ownerId != _state.value.user?.id) {
            publishError(IllegalStateException("Only the Space owner can delete this Space."))
            return
        }
        viewModelScope.launch {
            try {
                api.deleteSpace(spaceId)
                leaveCurrentRoom()
                selectedSpaceDetails = null
                val spaces = api.spaces().map { it.raw.toUiSpace() }
                _state.update {
                    it.copy(
                        spaces = spaces,
                        selectedSpaceId = null,
                        selectedChannelId = null,
                        selectedRoomId = null,
                        spaceSettings = null,
                        spaceAssets = emptyList(),
                        channels = emptyList(),
                        members = emptyList(),
                        spaceRoles = emptyList(),
                        spaceCategories = emptyList(),
                        messages = emptyList(),
                        error = null,
                    )
                }
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    override fun uploadSpaceAsset(kind: String, name: String, associatedEmoji: String, uri: Uri) {
        val spaceId = _state.value.selectedSpaceId
            ?: return publishError(IllegalStateException("Select a Space before uploading assets."))
        if (kind !in setOf("emojis", "stickers", "icon", "banner")) {
            publishError(IllegalArgumentException("Choose an emoji, sticker, icon, or banner."))
            return
        }
        val trimmedName = name.trim()
        if (kind in setOf("emojis", "stickers") && (trimmedName.isBlank() || trimmedName.length > 32)) {
            publishError(IllegalArgumentException("Asset names must be between 1 and 32 characters."))
            return
        }
        if (kind == "stickers" && associatedEmoji.isBlank()) {
            publishError(IllegalArgumentException("Choose an emoji for this sticker."))
            return
        }
        viewModelScope.launch {
            try {
                val resolver = getApplication<Application>().contentResolver
                val part = TicketUploadPart(
                    fileName = displayFileName(uri),
                    contentType = resolver.getType(uri) ?: "application/octet-stream",
                    openStream = { resolver.openInputStream(uri) },
                )
                val uploaded = api.uploadSpaceAsset(spaceId, kind, trimmedName, associatedEmoji.trim(), part).toJsonObject()
                val details = api.spaceDetails(spaceId).toJsonObject()
                selectedSpaceDetails = details
                _state.update { current ->
                    current.copy(
                        spaceAssets = parseSpaceAssets(details),
                        spaceSettings = parseSpaceSettings(details),
                        spaces = current.spaces.map { space ->
                            if (space.id != spaceId) space else space.copy(
                                iconUrl = uploaded.optString("icon").takeIf(String::isNotBlank) ?: space.iconUrl,
                                bannerUrl = uploaded.optString("banner").takeIf(String::isNotBlank) ?: space.bannerUrl,
                            )
                        },
                        error = null,
                    )
                }
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    override fun deleteSpaceAsset(kind: String, assetId: String) {
        val spaceId = _state.value.selectedSpaceId
            ?: return publishError(IllegalStateException("Select a Space before managing assets."))
        viewModelScope.launch {
            try {
                api.deleteSpaceAsset(spaceId, kind, assetId)
                _state.update { current ->
                    current.copy(spaceAssets = current.spaceAssets.filterNot { it.id == assetId })
                }
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    override fun setSpaceMemberNickname(spaceId: String, userId: String, nickname: String) {
        if (nickname.length > 32) {
            publishError(IllegalArgumentException("Space nicknames must be 32 characters or fewer."))
            return
        }
        viewModelScope.launch {
            try {
                api.setSpaceMemberNickname(spaceId, userId, nickname)
                _state.update { current ->
                    current.copy(
                        members = current.members.map { member ->
                            if (member.id == userId) member.copy(nickname = nickname.trim().ifBlank { null }) else member
                        },
                    )
                }
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    override fun openThread(thread: SpaceThreadSummary) {
        clearTranslation()
        val spaceId = _state.value.selectedSpaceId ?: return
        val channelId = _state.value.selectedChannelId ?: return
        val oldRoomId = _state.value.selectedRoomId
        val roomId = "space:$spaceId:$channelId:${thread.id}"
        oldRoomId?.let { if (it != roomId) realtime?.leaveRoom(it) }
        _state.update {
            it.copy(
                selectedThreadId = thread.id,
                selectedThreadTitle = thread.title,
                selectedRoomId = roomId,
                messages = emptyList(),
                channelPinnedMessageIds = emptySet(),
                typingUsers = emptyList(),
                error = null,
            )
        }
        if (realtime?.isConnected() == true) realtime?.joinRoom(roomId)
        loadChannelPins(roomId, spaceId, channelId)
        refreshMessages()
    }

    override fun closeThread() {
        clearTranslation()
        val spaceId = _state.value.selectedSpaceId ?: return
        val channelId = _state.value.selectedChannelId ?: return
        val oldRoomId = _state.value.selectedRoomId
        val roomId = "space:$spaceId:$channelId"
        oldRoomId?.let { if (it != roomId) realtime?.leaveRoom(it) }
        _state.update {
            it.copy(
                selectedThreadId = null,
                selectedThreadTitle = null,
                selectedRoomId = roomId,
                messages = emptyList(),
                channelPinnedMessageIds = emptySet(),
                typingUsers = emptyList(),
                error = null,
            )
        }
        if (realtime?.isConnected() == true) realtime?.joinRoom(roomId)
        loadChannelPins(roomId, spaceId, channelId)
        refreshMessages()
    }

    override fun createThread(message: MessageSummary) {
        val spaceId = _state.value.selectedSpaceId ?: return
        val channelId = _state.value.selectedChannelId ?: return
        if (_state.value.selectedThreadId != null || message.id.isBlank()) return
        viewModelScope.launch {
            try {
                val title = message.text.lineSequence().firstOrNull().orEmpty().trim()
                    .take(80).ifBlank { "Thread" }
                val created = api.createThread(spaceId, channelId, title, message.id).toJsonObject()
                val id = created.optString("id")
                if (id.isBlank()) throw IllegalStateException("The server did not return the new thread ID.")
                val thread = SpaceThreadSummary(id, created.optString("title", title), archived = false)
                _state.update { it.copy(threads = listOf(thread) + it.threads) }
                openThread(thread)
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    override fun createForumPost(title: String, tags: List<String>) {
        val spaceId = _state.value.selectedSpaceId ?: return
        val channel = _state.value.channels.firstOrNull { it.id == _state.value.selectedChannelId } ?: return
        if (!channel.kind.equals("forum", ignoreCase = true)) return
        val trimmedTitle = title.trim()
        if (trimmedTitle.isBlank()) {
            publishError(IllegalArgumentException("Enter a title for the forum post."))
            return
        }
        viewModelScope.launch {
            try {
                val created = api.createForumPost(spaceId, channel.id, trimmedTitle, tags).toJsonObject()
                val id = created.optString("id").ifBlank { created.optString("_id") }
                if (id.isBlank()) throw IllegalStateException("The server did not return the new post ID.")
                val thread = SpaceThreadSummary(
                    id = id,
                    title = created.optString("title").ifBlank { trimmedTitle },
                    archived = created.optBoolean("archived"),
                )
                _state.update { it.copy(threads = listOf(thread) + it.threads) }
                openThread(thread)
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    override fun setThreadArchived(threadId: String, archived: Boolean) {
        val spaceId = _state.value.selectedSpaceId ?: return
        viewModelScope.launch {
            try {
                api.updateThread(spaceId, threadId, archived)
                val channel = _state.value.channels.firstOrNull { it.id == _state.value.selectedChannelId }
                if (channel != null) {
                    val threads = api.channelThreads(spaceId, channel.id, includeArchived = true).mapNotNull { item ->
                        val json = item.toJsonObject()
                        val id = json.optString("id")
                        if (id.isBlank()) return@mapNotNull null
                        SpaceThreadSummary(
                            id = id,
                            title = json.optString("title", "Thread"),
                            archived = json.optBoolean("archived"),
                            locked = json.optBoolean("locked"),
                            createdBy = json.optString("createdBy"),
                        )
                    }
                    _state.update { it.copy(threads = threads) }
                }
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    override fun setThreadLocked(threadId: String, locked: Boolean) {
        val spaceId = _state.value.selectedSpaceId ?: return
        viewModelScope.launch {
            try {
                api.updateThread(spaceId, threadId, locked = locked)
                val channel = _state.value.channels.firstOrNull { it.id == _state.value.selectedChannelId } ?: return@launch
                val threads = api.channelThreads(spaceId, channel.id, includeArchived = true).mapNotNull { item ->
                    val json = item.toJsonObject()
                    val id = json.optString("id")
                    if (id.isBlank()) return@mapNotNull null
                    SpaceThreadSummary(
                        id = id,
                        title = json.optString("title", "Thread"),
                        archived = json.optBoolean("archived"),
                        locked = json.optBoolean("locked"),
                        createdBy = json.optString("createdBy"),
                    )
                }
                _state.update { it.copy(threads = threads) }
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    override fun deleteThread(threadId: String) {
        val spaceId = _state.value.selectedSpaceId ?: return
        viewModelScope.launch {
            try {
                api.deleteThread(spaceId, threadId)
                val wasOpen = _state.value.selectedThreadId == threadId
                _state.update { it.copy(threads = it.threads.filterNot { thread -> thread.id == threadId }) }
                if (wasOpen) closeThread()
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    override fun createSpaceEvent(name: String, description: String, location: String, startsAt: Long, endsAt: Long?) {
        val spaceId = _state.value.selectedSpaceId ?: return
        viewModelScope.launch {
            try {
                val created = api.createSpaceEvent(
                    spaceId,
                    name.trim(),
                    description.trim(),
                    location.trim(),
                    SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
                        timeZone = TimeZone.getTimeZone("UTC")
                    }.format(Date(startsAt)),
                    endsAt?.let { end ->
                        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
                            timeZone = TimeZone.getTimeZone("UTC")
                        }.format(Date(end))
                    },
                )
                val event = created.toSpaceEvent()
                _state.update { state ->
                    if (state.selectedSpaceId != spaceId) state
                    else state.copy(spaceEvents = (state.spaceEvents + event).sortedBy { it.startsAt })
                }
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    override fun updateSpaceEvent(eventId: String, name: String, description: String, location: String, startsAt: Long, endsAt: Long?) {
        val spaceId = _state.value.selectedSpaceId ?: return
        viewModelScope.launch {
            try {
                api.updateSpaceEvent(
                    spaceId,
                    eventId,
                    name.trim(),
                    description.trim(),
                    location.trim(),
                    SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
                        timeZone = TimeZone.getTimeZone("UTC")
                    }.format(Date(startsAt)),
                    endsAt?.let { end ->
                        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
                            timeZone = TimeZone.getTimeZone("UTC")
                        }.format(Date(end))
                    },
                )
                loadSpaceEvents(spaceId)
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    override fun respondToSpaceEvent(eventId: String, interested: Boolean) {
        val spaceId = _state.value.selectedSpaceId ?: return
        viewModelScope.launch {
            try {
                val interestedIds = api.respondToSpaceEvent(spaceId, eventId, interested)
                _state.update { state ->
                    state.copy(spaceEvents = state.spaceEvents.map { event ->
                        if (event.id == eventId) event.copy(interestedUserIds = interestedIds) else event
                    })
                }
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    override fun deleteSpaceEvent(eventId: String) {
        val spaceId = _state.value.selectedSpaceId ?: return
        viewModelScope.launch {
            try {
                api.deleteSpaceEvent(spaceId, eventId)
                _state.update { state ->
                    state.copy(spaceEvents = state.spaceEvents.filterNot { it.id == eventId })
                }
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    override fun kickSpaceMember(spaceId: String, userId: String) {
        viewModelScope.launch {
            try {
                api.kickSpaceMember(spaceId, userId)
                reloadWorkspace()
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    override fun banSpaceMember(spaceId: String, userId: String) {
        viewModelScope.launch {
            try {
                api.banSpaceMember(spaceId, userId, "")
                reloadWorkspace()
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    override fun timeoutSpaceMember(spaceId: String, userId: String, durationMinutes: Int) {
        viewModelScope.launch {
            try {
                api.setSpaceMemberTimeout(spaceId, userId, durationMinutes)
                reloadWorkspace()
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    override fun setSpaceMemberRoles(spaceId: String, userId: String, roleIds: List<String>) {
        viewModelScope.launch {
            try {
                api.setSpaceMemberRoles(spaceId, userId, roleIds)
                refreshSelectedSpace(spaceId)
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    override fun toggleSavedMessage(message: MessageSummary) {
        val roomId = _state.value.selectedRoomId ?: return
        viewModelScope.launch {
            try {
                val saved = _state.value.savedMessages.any { it.messageId == message.id && it.kind == "star" }
                if (saved) {
                    api.removeSavedMessage(message.id, "star")
                } else {
                    val current = _state.value
                    val roomLabel = current.selectedThreadTitle
                        ?: current.channels.firstOrNull { it.id == current.selectedChannelId }?.name
                        ?: current.conversations.firstOrNull { it.roomId == roomId }?.title
                        ?: "Conversation"
                    api.saveMessage(message.id, "star", roomLabel)
                }
                loadSavedMessages()
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    override fun toggleChannelPin(message: MessageSummary) {
        val roomId = _state.value.selectedRoomId ?: return
        if (_state.value.selectedSpaceId == null || (_state.value.spacePermissions and (1 shl 7)) == 0) {
            publishError(IllegalArgumentException("You need Manage Messages permission to pin in this channel."))
            return
        }
        viewModelScope.launch {
            try {
                if (message.id in _state.value.channelPinnedMessageIds) {
                    api.unpinChannelMessage(message.id)
                    _state.update { it.copy(channelPinnedMessageIds = it.channelPinnedMessageIds - message.id) }
                } else {
                    val label = _state.value.channels.firstOrNull { it.id == _state.value.selectedChannelId }?.name ?: "Space channel"
                    api.pinChannelMessage(message.id, label)
                    _state.update { it.copy(channelPinnedMessageIds = it.channelPinnedMessageIds + message.id) }
                }
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    private fun loadChannelPins(roomId: String, spaceId: String, channelId: String) {
        viewModelScope.launch {
            try {
                val pinnedIds = api.channelPins(roomId)
                if (_state.value.selectedRoomId == roomId &&
                    _state.value.selectedSpaceId == spaceId &&
                    _state.value.selectedChannelId == channelId
                ) {
                    _state.update { it.copy(channelPinnedMessageIds = pinnedIds) }
                }
            } catch (error: Exception) {
                if (_state.value.selectedRoomId == roomId) publishError(error)
            }
        }
    }

    override fun removeSavedMessage(messageId: String, kind: String) {
        viewModelScope.launch {
            try {
                api.removeSavedMessage(messageId, kind)
                loadSavedMessages()
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    override fun openConversation(conversation: ConversationSummary) {
        clearTranslation()
        leaveCurrentRoom()
        _state.update {
            it.copy(
                destination = AppDestination.MESSAGES,
                selectedSpaceId = null,
                selectedChannelId = null,
                selectedThreadId = null,
                selectedThreadTitle = null,
                threads = emptyList(),
                spaceEvents = emptyList(),
                eventsLoading = false,
                selectedRoomId = conversation.roomId,
                channels = emptyList(),
                messages = emptyList(),
                typingUsers = emptyList(),
                channelPinnedMessageIds = emptySet(),
                error = null,
            )
        }
        if (realtime?.isConnected() == true) realtime?.joinRoom(conversation.roomId)
        refreshMessages()
    }

    override fun openMemberMessage(member: SpaceUser) {
        val userId = _state.value.user?.id ?: return
        val roomId = crypto.canonicalDirectRoomId(userId, member.id)
        val conversation = ConversationSummary(
            roomId = roomId,
            title = member.displayName ?: member.username,
            avatarUrl = member.avatarUrl,
            lastMessage = null,
            online = member.status != "offline",
        )
        if (_state.value.conversations.none { it.roomId == roomId }) {
            _state.update { it.copy(conversations = it.conversations + conversation) }
        }
        openConversation(conversation)
    }

    override fun createGroup(name: String, memberIds: List<String>) {
        val trimmedName = name.trim()
        if (trimmedName.isBlank()) {
            publishError(IllegalArgumentException("Enter a name for the group."))
            return
        }
        if (memberIds.isEmpty()) {
            publishError(IllegalArgumentException("Select at least one friend to create a group chat."))
            return
        }
        viewModelScope.launch {
            try {
                val created = api.createGroup(trimmedName, memberIds.distinct().take(9)).toJsonObject()
                val groupId = created.optString("_id").ifBlank { created.optString("id") }
                if (groupId.isBlank()) throw IllegalStateException("The server did not return the new group ID.")
                reloadWorkspace()
                openConversation(
                    ConversationSummary(
                        roomId = groupId,
                        title = created.optString("name", trimmedName),
                        avatarUrl = created.optString("icon").takeIf(String::isNotBlank),
                        lastMessage = null,
                    )
                )
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    override fun inviteGroupMembers(groupId: String, memberIds: List<String>) {
        if (memberIds.isEmpty()) return
        viewModelScope.launch {
            try {
                api.inviteGroupMembers(groupId, memberIds.distinct())
                reloadWorkspace()
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    override fun updateGroupSettings(
        groupId: String,
        name: String,
        description: String,
        allowMemberAdds: Boolean?,
        allowMemberEditInfo: Boolean?,
    ) {
        viewModelScope.launch {
            try {
                api.updateGroupSettings(
                    groupId,
                    name.trim(),
                    description.trim(),
                    allowMemberAdds,
                    allowMemberEditInfo,
                )
                reloadWorkspace()
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    override fun kickGroupMember(groupId: String, userId: String) {
        viewModelScope.launch {
            try {
                api.kickGroupMember(groupId, userId)
                reloadWorkspace()
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    override fun updateGroupRole(groupId: String, userId: String, role: String) {
        viewModelScope.launch {
            try {
                api.updateGroupRole(groupId, userId, role)
                reloadWorkspace()
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    override fun setGroupNickname(groupId: String, userId: String, nickname: String) {
        viewModelScope.launch {
            try {
                api.setGroupNickname(groupId, userId, nickname)
                reloadWorkspace()
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    override fun leaveGroup(groupId: String) {
        viewModelScope.launch {
            try {
                api.leaveGroup(groupId)
                leaveCurrentRoom()
                _state.update {
                    it.copy(
                        selectedRoomId = null,
                        messages = emptyList(),
                        typingUsers = emptyList(),
                    )
                }
                reloadWorkspace()
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    override fun searchUsers(query: String) {
        val normalizedQuery = query.trim()
        if (normalizedQuery.length < 2) {
            friendSearchJob?.cancel()
            _state.update { it.copy(friendSearchResults = emptyList()) }
            return
        }

        friendSearchJob?.cancel()
        friendSearchJob = viewModelScope.launch {
            try {
                val results = api.searchUsers(normalizedQuery)
                    .map { it.toJsonObject().toSpaceUser() }
                    .filterNot { user ->
                        user.id in _state.value.friends.map(SpaceUser::id) ||
                            user.id in _state.value.pendingFriendRequests.map(SpaceUser::id)
                    }
                _state.update { it.copy(friendSearchResults = results, error = null) }
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    override fun searchGifs(query: String, onComplete: (List<GifSummary>, String?) -> Unit) {
        viewModelScope.launch {
            try {
                val gifs = api.searchGifs(query).mapNotNull { item ->
                    val json = item.toJsonObject()
                    val url = json.optString("url")
                    if (url.isBlank()) return@mapNotNull null
                    GifSummary(
                        title = json.optString("title").ifBlank { "GIF" },
                        url = url,
                        preview = json.optString("preview").takeIf { it.isNotBlank() && it != "null" } ?: url,
                    )
                }
                onComplete(gifs, null)
            } catch (error: Exception) {
                onComplete(emptyList(), errorMessage(error))
            }
        }
    }

    override fun toggleFavoriteGif(url: String) {
        val normalized = url.trim()
        if (normalized.isBlank()) return
        val shouldFavorite = normalized !in _state.value.favoriteGifs
        viewModelScope.launch {
            try {
                val updated = api.setFavoriteGif(normalized, shouldFavorite)
                _state.update { it.copy(favoriteGifs = updated) }
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    override fun sendFriendRequest(userId: String) {
        viewModelScope.launch {
            try {
                api.sendFriendRequest(userId)
                _state.update { it.copy(sentFriendRequestIds = it.sentFriendRequestIds + userId) }
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    override fun respondToFriendRequest(userId: String, accept: Boolean) {
        viewModelScope.launch {
            try {
                api.respondToFriendRequest(userId, accept)
                reloadWorkspace()
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    override fun removeFriend(userId: String) {
        viewModelScope.launch {
            try {
                api.removeFriend(userId)
                _state.update { current ->
                    current.copy(friends = current.friends.filterNot { it.id == userId })
                }
                reloadWorkspace()
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    override fun setFriendNickname(userId: String, nickname: String) {
        val normalized = nickname.trim()
        if (normalized.length > 64) {
            publishError(IllegalArgumentException("Friend nicknames must be 64 characters or fewer."))
            return
        }
        viewModelScope.launch {
            try {
                api.setFriendNickname(userId, normalized)
                _state.update { current ->
                    current.copy(
                        friends = current.friends.map {
                            if (it.id == userId) it.copy(nickname = normalized.ifBlank { null }) else it
                        }
                    )
                }
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    override fun respondToMessageRequest(requestId: String, accept: Boolean) {
        viewModelScope.launch {
            try {
                api.respondToMessageRequest(requestId, accept)
                reloadWorkspace()
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    override fun sendOneTimeMessage(userId: String, content: String) {
        val trimmed = content.trim()
        if (trimmed.isBlank()) {
            publishError(IllegalArgumentException("Write a message before sending the request."))
            return
        }
        if (trimmed.length > 2000) {
            publishError(IllegalArgumentException("One-time messages are limited to 2,000 characters."))
            return
        }
        viewModelScope.launch {
            try {
                val senderPublicKey = publicKeyB64
                    ?: throw IllegalStateException("Unlock your E2EE key before sending a message request.")
                val recipientPublicKey = api.publicKey(userId)
                val encrypted = crypto.encryptDirectMessage(
                    JSONObject().put("text", trimmed).toString(),
                    senderPublicKey,
                    recipientPublicKey,
                )
                api.sendMessageRequest(userId, encrypted)
                reloadWorkspace()
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    override fun inviteToSpace(spaceId: String) {
        viewModelScope.launch {
            try {
                val code = api.createSpaceInvite(spaceId)
                _state.update { it.copy(newlyCreatedInviteCode = code) }
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    override fun createSpace(name: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            try {
                api.createSpace(name.trim())
                reloadWorkspace()
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    override fun joinSpace(inviteCode: String) {
        if (inviteCode.isBlank()) return
        viewModelScope.launch {
            try {
                api.joinSpace(inviteCode.trim())
                reloadWorkspace()
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    override fun createSpaceChannel(name: String, type: String, categoryId: String) {
        val trimmedName = name.trim()
        if (trimmedName.isBlank()) {
            publishError(IllegalArgumentException("Enter a channel name."))
            return
        }
        mutateSelectedSpace { spaceId -> api.createSpaceChannel(spaceId, trimmedName, type, categoryId) }
    }

    override fun deleteSpaceChannel(channelId: String) {
        mutateSelectedSpace { spaceId -> api.deleteSpaceChannel(spaceId, channelId) }
    }

    override fun updateSpaceChannel(
        channelId: String,
        name: String,
        topic: String,
        categoryId: String,
        forumTags: List<String>?,
        overwrites: List<ChannelPermissionOverwriteSummary>?,
    ) {
        val trimmedName = name.trim()
        if (trimmedName.isBlank()) {
            publishError(IllegalArgumentException("Enter a channel name."))
            return
        }
        mutateSelectedSpace { spaceId ->
            api.updateSpaceChannel(
                spaceId, channelId, trimmedName, topic.take(1024), categoryId, forumTags, overwrites,
            )
        }
    }

    override fun reorderSpaceChannel(channelId: String, offset: Int) {
        val spaceId = _state.value.selectedSpaceId ?: return
        val channels = _state.value.channels.toMutableList()
        val currentIndex = channels.indexOfFirst { it.id == channelId }
        val destination = currentIndex + offset
        if (currentIndex < 0 || destination !in channels.indices) return
        val moved = channels.removeAt(currentIndex)
        channels.add(destination, moved)
        viewModelScope.launch {
            try {
                api.reorderSpaceChannels(spaceId, channels)
                refreshSelectedSpace(spaceId)
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    override fun reorderSpaceCategory(categoryId: String, offset: Int) {
        val spaceId = _state.value.selectedSpaceId ?: return
        val categories = _state.value.spaceCategories.toMutableList()
        val currentIndex = categories.indexOfFirst { it.id == categoryId }
        val destination = currentIndex + offset
        if (currentIndex < 0 || destination !in categories.indices) return
        val moved = categories.removeAt(currentIndex)
        categories.add(destination, moved)
        viewModelScope.launch {
            try {
                api.reorderSpaceCategories(spaceId, categories)
                refreshSelectedSpace(spaceId)
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    override fun createSpaceCategory(name: String) {
        val trimmedName = name.trim()
        if (trimmedName.isBlank()) {
            publishError(IllegalArgumentException("Enter a category name."))
            return
        }
        mutateSelectedSpace { spaceId -> api.createSpaceCategory(spaceId, trimmedName) }
    }

    override fun deleteSpaceCategory(categoryId: String) {
        mutateSelectedSpace { spaceId -> api.deleteSpaceCategory(spaceId, categoryId) }
    }

    override fun updateSpaceCategory(
        categoryId: String,
        name: String,
        overwrites: List<ChannelPermissionOverwriteSummary>,
    ) {
        val normalized = name.trim()
        if (normalized.isBlank()) {
            publishError(IllegalArgumentException("Enter a category name."))
            return
        }
        mutateSelectedSpace { spaceId ->
            api.updateSpaceCategory(spaceId, categoryId, normalized, overwrites)
        }
    }

    override fun syncSpaceCategoryChannels(categoryId: String) {
        mutateSelectedSpace { spaceId -> api.syncSpaceCategoryChannels(spaceId, categoryId) }
    }

    override fun transferSpaceOwnership(userId: String) {
        val spaceId = _state.value.selectedSpaceId ?: return
        viewModelScope.launch {
            try {
                api.transferSpaceOwnership(spaceId, userId)
                _state.update { current ->
                    current.copy(
                        spaces = current.spaces.map {
                            if (it.id == spaceId) it.copy(ownerId = userId) else it
                        },
                    )
                }
                refreshSelectedSpace(spaceId)
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    override fun createSpaceRole(name: String, permissions: Int) {
        val trimmedName = name.trim()
        if (trimmedName.isBlank()) {
            publishError(IllegalArgumentException("Enter a role name."))
            return
        }
        mutateSelectedSpace { spaceId -> api.createSpaceRole(spaceId, trimmedName, permissions) }
    }

    override fun deleteSpaceRole(roleId: String) {
        mutateSelectedSpace { spaceId -> api.deleteSpaceRole(spaceId, roleId) }
    }

    override fun updateSpaceRole(roleId: String, name: String, permissions: Int) {
        val trimmedName = name.trim()
        if (trimmedName.isBlank()) {
            publishError(IllegalArgumentException("Enter a role name."))
            return
        }
        mutateSelectedSpace { spaceId -> api.updateSpaceRole(spaceId, roleId, trimmedName, permissions) }
    }

    override fun loadSpaceBans(spaceId: String) {
        if ((_state.value.spacePermissions and (1 shl 13)) == 0) {
            publishError(IllegalArgumentException("You need Ban Members permission to view the ban list."))
            return
        }
        viewModelScope.launch {
            try {
                val bans = api.spaceBans(spaceId).mapNotNull { item ->
                    val json = item.toJsonObject()
                    val userId = json.optString("userId")
                    if (userId.isBlank()) return@mapNotNull null
                    SpaceBanSummary(
                        userId = userId,
                        username = json.optString("username").ifBlank { userId },
                        displayName = json.optString("displayName").takeIf(String::isNotBlank),
                        reason = json.optString("reason"),
                    )
                }
                if (_state.value.selectedSpaceId == spaceId) {
                    _state.update { it.copy(spaceBans = bans, spaceBansLoaded = true) }
                }
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    override fun unbanSpaceMember(spaceId: String, userId: String) {
        viewModelScope.launch {
            try {
                api.unbanSpaceMember(spaceId, userId)
                loadSpaceBans(spaceId)
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    override fun loadSpaceAudit(spaceId: String) {
        viewModelScope.launch {
            try {
                val logs = api.spaceAuditLogs(spaceId).mapNotNull { item ->
                    val json = item.toJsonObject()
                    val id = json.optString("id")
                    if (id.isBlank()) return@mapNotNull null
                    SpaceAuditSummary(
                        id = id,
                        actorName = json.optString("actorName").ifBlank { json.optString("actorId") },
                        action = json.optString("action"),
                        targetId = json.optString("targetId"),
                        details = json.optJSONObject("details")?.toString(2).orEmpty(),
                        createdAt = parseTimestamp(json.optString("createdAt")),
                    )
                }
                if (_state.value.selectedSpaceId == spaceId) _state.update { it.copy(spaceAuditLogs = logs) }
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    override fun loadSpaceInvites(spaceId: String) {
        viewModelScope.launch {
            try {
                val response = api.spaceInvites(spaceId).toJsonObject()
                val invites = response.optJSONArray("invites")?.let { values ->
                    (0 until values.length()).mapNotNull { index ->
                        val invite = values.optJSONObject(index) ?: return@mapNotNull null
                        val code = invite.optString("code")
                        if (code.isBlank()) return@mapNotNull null
                        SpaceInviteSummary(
                            code = code,
                            creatorId = invite.optString("creatorId"),
                            channelId = invite.optString("channelId").takeIf(String::isNotBlank),
                            uses = invite.optInt("uses"),
                            maxUses = invite.optInt("maxUses").takeIf { it > 0 },
                            expiresAt = invite.optString("expiresAt").takeIf(String::isNotBlank)
                                ?.let(::parseTimestamp),
                        )
                    }
                }.orEmpty()
                if (_state.value.selectedSpaceId == spaceId) {
                    _state.update {
                        it.copy(
                            spaceInvites = invites,
                            invitesPaused = response.optBoolean("invitesPaused"),
                        )
                    }
                }
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    override fun createChannelInvite(channelId: String) {
        val spaceId = _state.value.selectedSpaceId ?: return
        viewModelScope.launch {
            try {
                val invite = api.createChannelInvite(spaceId, channelId).toJsonObject()
                val code = invite.optString("code")
                if (code.isBlank()) throw IllegalStateException("The server did not return an invite code.")
                _state.update { it.copy(newlyCreatedInviteCode = code) }
                loadChannelInvites(channelId)
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    override fun deleteChannelInvite(channelId: String, code: String) {
        val spaceId = _state.value.selectedSpaceId ?: return
        viewModelScope.launch {
            try {
                api.deleteChannelInvite(spaceId, channelId, code)
                loadChannelInvites(channelId)
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    override fun setInvitesPaused(spaceId: String, paused: Boolean) {
        viewModelScope.launch {
            try {
                api.setInvitesPaused(spaceId, paused)
                _state.update { it.copy(invitesPaused = paused) }
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    override fun loadSpaceWebhooks(channelId: String) {
        val spaceId = _state.value.selectedSpaceId ?: return
        viewModelScope.launch {
            try {
                val webhooks = api.channelWebhooks(spaceId, channelId).mapNotNull { item ->
                    val json = item.toJsonObject()
                    val id = json.optString("id")
                    if (id.isBlank()) return@mapNotNull null
                    SpaceWebhookSummary(
                        id = id,
                        name = json.optString("name").ifBlank { "Webhook" },
                        channelId = json.optString("channelId", channelId),
                        createdAt = parseTimestamp(json.optString("createdAt")),
                    )
                }
                _state.update { it.copy(spaceWebhooks = webhooks) }
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    override fun loadChannelInvites(channelId: String) {
        val spaceId = _state.value.selectedSpaceId ?: return
        viewModelScope.launch {
            try {
                val invites = api.channelInvites(spaceId, channelId).mapNotNull { item ->
                    val invite = item.toJsonObject()
                    val code = invite.optString("code")
                    if (code.isBlank()) return@mapNotNull null
                    SpaceInviteSummary(
                        code = code,
                        creatorId = invite.optString("creatorId"),
                        channelId = invite.optString("channelId").takeIf(String::isNotBlank),
                        uses = invite.optInt("uses"),
                        maxUses = invite.optInt("maxUses").takeIf { it > 0 },
                        expiresAt = invite.optString("expiresAt").takeIf(String::isNotBlank)
                            ?.let(::parseTimestamp),
                    )
                }
                if (_state.value.selectedSpaceId == spaceId) _state.update { it.copy(spaceInvites = invites) }
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    override fun deleteSpaceInvite(code: String) {
        val spaceId = _state.value.selectedSpaceId ?: return
        viewModelScope.launch {
            try {
                api.deleteSpaceInvite(spaceId, code)
                loadSpaceInvites(spaceId)
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    override fun createSpaceWebhook(channelId: String, name: String) {
        val spaceId = _state.value.selectedSpaceId ?: return
        if (name.isBlank()) {
            publishError(IllegalArgumentException("Enter a webhook name."))
            return
        }
        viewModelScope.launch {
            try {
                val webhook = api.createSpaceWebhook(spaceId, channelId, name.trim()).toJsonObject()
                val token = webhook.optString("token")
                val webhookId = webhook.optString("id")
                if (token.isBlank()) throw IllegalStateException("The server did not return the webhook credential.")
                if (webhookId.isBlank()) throw IllegalStateException("The server did not return the webhook ID.")
                val webhookUrl = "${_state.value.serverUrl.trimEnd('/')}/api/spaces/webhooks/$webhookId/$token"
                _state.update { it.copy(newlyCreatedWebhookUrl = webhookUrl) }
                loadSpaceWebhooks(channelId)
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    override fun deleteSpaceWebhook(webhookId: String) {
        val spaceId = _state.value.selectedSpaceId ?: return
        viewModelScope.launch {
            try {
                api.deleteSpaceWebhook(spaceId, webhookId)
                _state.update { current ->
                    current.copy(spaceWebhooks = current.spaceWebhooks.filterNot { it.id == webhookId })
                }
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    override fun loadPrivacySettings() {
        viewModelScope.launch {
            try {
                val groupAdds = api.groupAddPrivacy().toJsonObject()
                _state.update {
                    it.copy(
                        allowGroupAdds = groupAdds.optBoolean("allowGroupAdds", true),
                        groupAddExceptions = groupAdds.optJSONArray("groupAddExceptions")?.let { values ->
                            (0 until values.length()).mapNotNull { values.optString(it).takeIf(String::isNotBlank) }.toSet()
                        }.orEmpty(),
                        oneTimeMessagesAllowed = groupAdds.optBoolean("allowOneTimeMessages", true),
                    )
                }
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    override fun setOneTimeMessagesAllowed(allowed: Boolean) {
        viewModelScope.launch {
            try {
                api.setOneTimeMessagesAllowed(allowed)
                _state.update { it.copy(oneTimeMessagesAllowed = allowed) }
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    override fun setGroupAddsAllowed(allowed: Boolean) {
        val exceptions = _state.value.groupAddExceptions.toList()
        viewModelScope.launch {
            try {
                api.setGroupAddPrivacy(allowed, exceptions)
                _state.update { it.copy(allowGroupAdds = allowed) }
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    override fun setGroupAddExceptions(userIds: List<String>) {
        viewModelScope.launch {
            try {
                api.setGroupAddPrivacy(_state.value.allowGroupAdds, userIds)
                _state.update { it.copy(groupAddExceptions = userIds.toSet()) }
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    override fun changePassword(currentPassword: String, newPassword: String) {
        val user = _state.value.user ?: return
        val privateKey = privateKeyB64 ?: run {
            publishError(IllegalStateException("Unlock your encryption key before changing your password."))
            return
        }
        val publicKey = user.publicKey?.takeIf(String::isNotBlank) ?: run {
            publishError(IllegalStateException("Your encryption public key is unavailable."))
            return
        }
        if (newPassword.length < 8) {
            publishError(IllegalArgumentException("The new password must be at least 8 characters."))
            return
        }
        _state.update { it.copy(passwordChangeBusy = true, passwordChangeMessage = null) }
        viewModelScope.launch {
            try {
                val backup = crypto.encryptPrivateKeyBackup(privateKey, publicKey, newPassword)
                api.changePassword(
                    currentPassword,
                    newPassword,
                    backup.encryptedPrivateKeyB64,
                    backup.keySalt,
                )
                _state.update {
                    it.copy(
                        passwordChangeBusy = false,
                        passwordChangeMessage = "Password updated. Your encrypted key backup was refreshed.",
                    )
                }
            } catch (error: Exception) {
                _state.update { it.copy(passwordChangeBusy = false) }
                publishError(error)
            }
        }
    }

    override fun createRecoveryKey() {
        val privateKey = privateKeyB64
        val publicKey = _state.value.user?.publicKey?.takeIf(String::isNotBlank) ?: publicKeyB64
        if (privateKey.isNullOrBlank() || publicKey.isNullOrBlank()) {
            publishError(IllegalStateException("Unlock your encryption key before creating a recovery key."))
            return
        }
        if (_state.value.recoveryKeyBusy) return
        viewModelScope.launch {
            _state.update { it.copy(recoveryKeyBusy = true, recoveryKeyToShow = null) }
            try {
                val recoveryKey = generateAccountRecoveryKey()
                val backup = crypto.encryptPrivateKeyBackup(privateKey, publicKey, recoveryKey)
                api.saveRecoveryKey(
                    recoveryKey,
                    backup.encryptedPrivateKeyB64,
                    backup.keySalt,
                )
                _state.update { it.copy(recoveryKeyBusy = false, recoveryKeyToShow = recoveryKey) }
            } catch (error: Exception) {
                _state.update { it.copy(recoveryKeyBusy = false) }
                publishError(error)
            }
        }
    }

    override fun clearRecoveryKey() {
        _state.update { it.copy(recoveryKeyToShow = null) }
    }

    override fun clearTransientAdminSecret() {
        _state.update { it.copy(newlyCreatedInviteCode = null, newlyCreatedWebhookUrl = null) }
    }

    private fun mutateSelectedSpace(action: suspend (String) -> Unit) {
        val spaceId = _state.value.selectedSpaceId ?: return
        viewModelScope.launch {
            try {
                action(spaceId)
                refreshSelectedSpace(spaceId)
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    private suspend fun refreshSelectedSpace(spaceId: String) {
        val details = api.spaceDetails(spaceId).toJsonObject()
        if (_state.value.selectedSpaceId != spaceId) return
        selectedSpaceDetails = details
        val voiceRooms = api.voiceRooms(spaceId)
        val channels = parseChannels(details).map { channel ->
            val room = voiceRooms.firstOrNull {
                it.toJsonObject().optString("channelId") == channel.id
            }?.toJsonObject()
            if (channel.kind.equals("voice", true) && room != null) {
                channel.copy(membersInVoice = parseRoomParticipants(room))
            } else channel
        }
        _state.update {
            it.copy(
                channels = channels,
                members = parseMembers(details),
                spaceRoles = parseSpaceRoles(details),
                spaceCategories = parseSpaceCategories(details),
                spacePermissions = currentSpacePermissions(details, it.user?.id),
            )
        }
        val selectedChannel = _state.value.selectedChannelId
        if (selectedChannel != null && channels.none { it.id == selectedChannel }) {
            channels.firstOrNull { !it.kind.equals("voice", true) }?.let(::selectChannel)
        }
    }

    override fun sendMessage(text: String, attachments: List<Uri>, gifUrl: String?) {
        val roomId = _state.value.selectedRoomId ?: return
        if (text.isBlank() && attachments.isEmpty() && gifUrl.isNullOrBlank()) return
        viewModelScope.launch {
            _state.update { it.copy(isSending = true, error = null) }
            try {
                val payload = JSONObject().put("text", text)
                val payloadAttachments = JSONArray()
                attachments.forEach { uri ->
                    val uploaded = uploadEncryptedUri(uri)
                    payloadAttachments.put(
                        JSONObject()
                            .put("mediaType", uploaded.mediaType)
                            .put("mediaUrl", uploaded.url)
                            .put("fileName", displayFileName(uri))
                            .put("fileSize", uploaded.fileSize)
                            .put("mediaEncryption", uploaded.encryptionMetadata())
                    )
                }
                gifUrl?.takeIf { it.isNotBlank() }?.let {
                    payloadAttachments.put(
                        JSONObject()
                            .put("mediaType", "image/gif")
                            .put("mediaUrl", it)
                            .put("fileName", "GIF")
                            .put("fileSize", 0)
                    )
                }
                if (payloadAttachments.length() > 0) payload.put("attachments", payloadAttachments)
                val reply = _state.value.replyTo
                reply?.let {
                    payload.put(
                        "replyTo",
                        JSONObject().put("id", it.id).put("senderName", it.senderName).put("text", it.text)
                    )
                }
                val encrypted = encryptForRoom(roomId, payload.toString())
                val message = api.sendMessage(roomId, encrypted, replyTo = reply?.id)
                appendMessage(message)
                _state.update { it.copy(replyTo = null) }
            } catch (error: Exception) {
                publishError(error)
            } finally {
                _state.update { it.copy(isSending = false) }
            }
        }
    }

    override fun sendVoiceMessage(uri: Uri, durationMs: Long, waveform: List<Int>) {
        val roomId = _state.value.selectedRoomId ?: return
        viewModelScope.launch {
            _state.update { it.copy(isSending = true, error = null) }
            try {
                val uploaded = uploadEncryptedUri(uri, "audio/mp4")
                val payload = JSONObject()
                    .put("text", "")
                    .put("mediaType", uploaded.mediaType)
                    .put("mediaUrl", uploaded.url)
                    .put("fileName", "Voice message")
                    .put("fileSize", uploaded.fileSize)
                    .put("durationMs", durationMs)
                    .put("waveform", JSONArray(waveform))
                    .put("mediaEncryption", uploaded.encryptionMetadata())
                val encrypted = encryptForRoom(roomId, payload.toString())
                appendMessage(api.sendMessage(roomId, encrypted))
            } catch (error: Exception) {
                publishError(error)
            } finally {
                uri.path?.let { File(it).delete() }
                _state.update { it.copy(isSending = false) }
            }
        }
    }

    override fun setReply(message: MessageSummary?) {
        _state.update { it.copy(replyTo = message) }
    }

    override fun react(message: MessageSummary, emoji: String) {
        viewModelScope.launch {
            try {
                api.toggleReaction(message.id, emoji)
                refreshMessages()
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    override fun editMessage(message: MessageSummary, text: String) {
        val roomId = _state.value.selectedRoomId ?: return
        viewModelScope.launch {
            try {
                val attachments = JSONArray().apply {
                    message.attachments.forEach { attachment ->
                        put(
                            JSONObject()
                                .put("mediaType", attachment.mediaType)
                                .put("mediaUrl", attachment.url)
                                .put("fileName", attachment.name)
                        )
                    }
                }
                val payload = JSONObject().put("text", text)
                if (attachments.length() > 0) payload.put("attachments", attachments)
                val encrypted = encryptForRoom(roomId, payload.toString())
                api.editMessage(message.id, encrypted)
                refreshMessages()
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    override fun deleteMessage(message: MessageSummary) {
        viewModelScope.launch {
            try {
                api.deleteMessage(message.id)
                _state.update { current -> current.copy(messages = current.messages.filterNot { it.id == message.id }) }
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    override fun translateMessage(message: MessageSummary) {
        val text = message.text.trim()
        if (text.isBlank()) {
            _state.update {
                it.copy(
                    translationMessageId = message.id,
                    translationOriginal = message.text,
                    translationError = "This message has no text to translate.",
                    translationLoading = false,
                    translatedText = null,
                    translationSourceLanguage = null,
                )
            }
            return
        }
        val supportedLanguages = setOf(
            "en", "es", "fr", "de", "it", "pt", "ru", "ja", "ko", "zh", "ar", "hi",
            "tr", "nl", "pl", "sv", "el", "he", "id", "th", "vi", "uk",
        )
        val targetLanguage = Locale.getDefault().language.takeIf { it in supportedLanguages } ?: "en"
        _state.update {
            it.copy(
                translationMessageId = message.id,
                translationOriginal = message.text,
                translatedText = null,
                translationSourceLanguage = null,
                translationLoading = true,
                translationError = null,
            )
        }
        viewModelScope.launch {
            try {
                val result = api.translateMessage(text, targetLanguage)
                _state.update {
                    if (it.translationMessageId != message.id) it else it.copy(
                        translatedText = result.translatedText,
                        translationSourceLanguage = result.detectedSourceLanguage,
                        translationLoading = false,
                    )
                }
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                _state.update {
                    if (it.translationMessageId != message.id) it else it.copy(
                        translationLoading = false,
                        translationError = errorMessage(error),
                    )
                }
            }
        }
    }

    override fun clearTranslation() {
        _state.update {
            it.copy(
                translationMessageId = null,
                translationOriginal = null,
                translatedText = null,
                translationSourceLanguage = null,
                translationLoading = false,
                translationError = null,
            )
        }
    }

    override fun forwardMessage(
        message: MessageSummary,
        targetUserId: String,
        onComplete: (Result<Unit>) -> Unit,
    ) {
        val senderId = _state.value.user?.id
        if (senderId.isNullOrBlank() || senderId == targetUserId) {
            onComplete(Result.failure(IllegalArgumentException("Choose another user to forward this message to.")))
            return
        }
        val senderPublicKey = publicKeyB64
            ?: _state.value.user?.publicKey?.takeIf { it.isNotBlank() }
        if (senderPublicKey.isNullOrBlank()) {
            onComplete(Result.failure(IllegalStateException("Unlock your encryption key before forwarding messages.")))
            return
        }
        if (message.decryptionError) {
            onComplete(Result.failure(IllegalStateException("This message could not be decrypted and cannot be forwarded.")))
            return
        }

        viewModelScope.launch {
            try {
                val recipientPublicKey = api.publicKey(targetUserId)
                val forwardedPayload = JSONObject().put("text", message.text)
                val forwardedAttachments = JSONArray()
                message.attachments.forEach { attachment ->
                    val item = JSONObject()
                        .put("mediaType", attachment.mediaType)
                        .put("mediaUrl", attachment.url)
                        .put("fileName", attachment.name)
                    if (!attachment.mediaKeyB64.isNullOrBlank() && !attachment.mediaIvB64.isNullOrBlank()) {
                        item.put(
                            "mediaEncryption",
                            JSONObject()
                                .put("version", 1)
                                .put("algorithm", "AES-256-GCM")
                                .put("key", attachment.mediaKeyB64)
                                .put("iv", attachment.mediaIvB64),
                        )
                    }
                    forwardedAttachments.put(item)
                }
                if (forwardedAttachments.length() > 0) {
                    forwardedPayload.put("attachments", forwardedAttachments)
                }
                val roomId = crypto.canonicalDirectRoomId(senderId, targetUserId)
                val encrypted = crypto.encryptDirectMessage(
                    forwardedPayload.toString(),
                    senderPublicKey,
                    recipientPublicKey,
                )
                api.sendMessage(roomId, encrypted)
                onComplete(Result.success(Unit))
                try {
                    reloadWorkspace()
                } catch (error: Exception) {
                    publishError(error)
                }
            } catch (error: Exception) {
                onComplete(Result.failure(error))
            }
        }
    }

    override fun refreshMessages() {
        val roomId = _state.value.selectedRoomId ?: return
        if (privateKeyB64 == null) return
        viewModelScope.launch {
            try {
                val messages = api.messages(roomId)
                val decoded = messages.map(::decodeMessage)
                _state.update { it.copy(messages = decoded, error = null) }
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    override fun setTyping(isTypingNow: Boolean) {
        val roomId = _state.value.selectedRoomId ?: return
        if (!isTypingNow) {
            typingJob?.cancel()
            if (isTyping && realtime?.isConnected() == true) realtime?.stopTyping(roomId)
            isTyping = false
            return
        }
        if (!isTyping) {
            if (realtime?.isConnected() == true) {
                realtime?.startTyping(roomId)
                isTyping = true
            }
        }
        typingJob?.cancel()
        typingJob = viewModelScope.launch {
            delay(3_000)
            if (isTyping && realtime?.isConnected() == true) realtime?.stopTyping(roomId)
            isTyping = false
        }
    }

    override fun startCall(roomId: String, media: String) {
        val socket = realtime
        if (socket?.isConnected() != true) {
            _state.update { it.copy(error = "Reconnecting. Try the call again when Space is connected.") }
            return
        }
        try {
            socket.startCall(roomId, media)
        } catch (error: Exception) {
            publishError(error)
        }
    }

    override fun joinVoice(spaceId: String, channelId: String) {
        val socket = realtime
        if (socket?.isConnected() != true) {
            _state.update { it.copy(error = "Reconnecting. Try joining voice again when Space is connected.") }
            return
        }
        val muted = preferences.getBoolean("voice_muted_default", false)
        try {
            socket.joinVoice(spaceId, channelId, muted = muted)
        } catch (error: Exception) {
            publishError(error)
        }
    }

    override fun acceptCall(callId: String) {
        try {
            realtime?.acceptCall(callId) ?: throw IllegalStateException("Realtime connection is unavailable.")
        } catch (error: Exception) {
            publishError(error)
        }
    }

    override fun declineCall(callId: String) {
        try {
            realtime?.declineCall(callId) ?: throw IllegalStateException("Realtime connection is unavailable.")
            _state.update { it.copy(incomingCall = null) }
        } catch (error: Exception) {
            publishError(error)
        }
    }

    override fun toggleMute() {
        val active = _state.value.activeVoice ?: return
        val muted = !active.muted
        try {
            if (active.isCall) realtime?.callState(active.id, muted = muted)
            else activeVoiceRoom()?.let { (spaceId, channelId) ->
                realtime?.voiceState(spaceId, channelId, muted = muted)
            }
            mediaEngine?.setMuted(muted)
            _state.update { it.copy(activeVoice = active.copy(muted = muted)) }
        } catch (error: Exception) {
            publishError(error)
        }
    }

    override fun toggleDeafen() {
        val active = _state.value.activeVoice ?: return
        val deafened = !active.deafened
        try {
            if (active.isCall) realtime?.callState(active.id, deafened = deafened)
            else activeVoiceRoom()?.let { (spaceId, channelId) ->
                realtime?.voiceState(spaceId, channelId, deafened = deafened)
            }
            mediaEngine?.setDeafened(deafened)
            _state.update { it.copy(activeVoice = active.copy(deafened = deafened)) }
        } catch (error: Exception) {
            publishError(error)
        }
    }

    override fun toggleCamera() {
        val active = _state.value.activeVoice ?: return
        val enabled = !active.cameraOn
        try {
            if (active.isCall) realtime?.callState(active.id, camera = enabled)
            else activeVoiceRoom()?.let { (spaceId, channelId) ->
                realtime?.voiceState(spaceId, channelId, camera = enabled)
            }
            mediaEngine?.setCameraEnabled(enabled)
            _state.update { it.copy(activeVoice = active.copy(cameraOn = enabled)) }
            startCallForegroundService()
        } catch (error: Exception) {
            publishError(error)
        }
    }

    override fun flipCamera() {
        val engine = mediaEngine
        if (engine == null) {
            _state.update { it.copy(error = "The video connection is not ready yet.") }
            return
        }
        engine.switchCamera()
    }

    override fun cycleAudioOutput() {
        val active = _state.value.activeVoice ?: return
        val nextOutput = when (active.audioOutput) {
            "Speaker" -> "Earpiece"
            "Earpiece" -> "Bluetooth"
            else -> "Speaker"
        }
        val output = when (nextOutput) {
            "Earpiece" -> NativeWebRtcPeerEngine.AudioOutput.EARPIECE
            "Bluetooth" -> NativeWebRtcPeerEngine.AudioOutput.BLUETOOTH
            else -> NativeWebRtcPeerEngine.AudioOutput.SPEAKER
        }
        val engine = mediaEngine
        if (engine == null) {
            _state.update { it.copy(error = "Audio routing is available once the call connects.") }
            return
        }
        engine.selectAudioOutput(output)
        _state.update { it.copy(activeVoice = active.copy(audioOutput = nextOutput), error = null) }
    }

    override fun hangup() {
        val call = _state.value.activeVoice?.takeIf { it.isCall }
        if (call != null) {
            try {
                realtime?.endCall(call.id)
                closeMediaEngine()
                CallForegroundService.stop(getApplication())
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    override fun leaveVoice() {
        val room = activeVoiceRoom()
        if (room != null) {
            try {
                realtime?.leaveVoice(room.first, room.second)
                closeMediaEngine()
                CallForegroundService.stop(getApplication())
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    override fun markNotificationRead(notificationId: String?) {
        viewModelScope.launch {
            try {
                api.markNotificationRead(notificationId)
                _state.update { current ->
                    current.copy(
                        notifications = current.notifications.map {
                            if (notificationId == null || it.id == notificationId) it.copy(read = true) else it
                        }
                    )
                }
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    override fun openNotification(notification: NotificationSummary) {
        if (_state.value.isLoading || !_state.value.isAuthenticated) {
            pendingNotification = notification
            return
        }
        markNotificationRead(notification.id)
        val roomId = notification.roomId ?: return
        if (roomId.startsWith("space:")) {
            val parts = roomId.split(':')
            if (parts.size >= 3) {
                val space = _state.value.spaces.firstOrNull { it.id == parts[1] }
                if (space != null) {
                    pendingChannelSelection = parts[2]
                    selectSpace(space)
                    return
                }
            }
        }
        val conversation = _state.value.conversations.firstOrNull { it.roomId == roomId }
            ?: ConversationSummary(
                roomId = roomId,
                title = notification.groupName?.takeIf { it.isNotBlank() } ?: notification.title,
                avatarUrl = null,
                lastMessage = notification.body,
            )
        openConversation(conversation)
    }

    fun showIncomingCallFromAlert(callId: String, callerId: String, callerName: String, media: String) {
        if (callId.isBlank()) return
        _state.update { current ->
            if (current.incomingCall?.id == callId) current
            else current.copy(
                incomingCall = IncomingCallSummary(
                    id = callId,
                    caller = SpaceUser(
                        id = callerId,
                        username = callerName.ifBlank { "Space user" },
                        displayName = callerName.takeIf { it.isNotBlank() },
                        avatarUrl = null,
                    ),
                    media = media,
                )
            )
        }
    }

    fun respondToCallAlert(callId: String, accept: Boolean) {
        if (callId.isBlank()) return
        if (realtime?.isConnected() == true) {
            if (accept) acceptCall(callId) else declineCall(callId)
        } else {
            pendingIncomingCallAction = callId to accept
        }
    }

    fun endActiveCallFromAlert() {
        val active = _state.value.activeVoice ?: return
        if (active.isCall) hangup() else leaveVoice()
    }

    override fun unblockUser(userId: String) {
        viewModelScope.launch {
            try {
                api.unblockUser(userId)
                _state.update { current ->
                    current.copy(blockedUsers = current.blockedUsers.filterNot { it.id == userId })
                }
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    override fun blockUser(userId: String) {
        viewModelScope.launch {
            try {
                api.blockUser(userId)
                reloadWorkspace()
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    override fun setTheme(themeId: String) {
        preferences.edit().putString("theme_id", themeId).apply()
        _state.update { it.copy(themeId = themeId) }
    }

    override fun setTextScale(scale: Float) {
        val normalized = scale.coerceIn(0.9f, 1.2f)
        preferences.edit().putFloat("text_scale", normalized).apply()
        _state.update { it.copy(textScale = normalized) }
    }

    override fun clearCache() {
        viewModelScope.launch {
            try {
                crypto.clearLocalCache()
                _state.update { it.copy(messages = emptyList(), error = "Local message cache cleared.") }
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    override fun dismissError() {
        _state.update { it.copy(error = null) }
    }

    override fun logout() {
        viewModelScope.launch {
            try {
                closeMediaEngine()
                subscriptions.forEach(AutoCloseable::close)
                subscriptions.clear()
                CallForegroundService.stop(getApplication())
                preferences.getString("fcm_token", null)?.let { token ->
                    try {
                        api.unregisterPushToken(token)
                    } catch (error: Exception) {
                        Log.e("SpaceFirebase", "Could not unregister this device's push token during logout.", error)
                    }
                }
                preferences.edit().remove("fcm_token").apply()
                pendingNotification = null
                pendingIncomingCallAction = null
                sessionManager.logout()
                realtime = null
                privateKeyB64 = null
                publicKeyB64 = null
                bootstrapSnapshot = null
                selectedSpaceDetails = null
                _state.value = SpaceUiState(
                    serverUrl = _state.value.serverUrl,
                    themeId = _state.value.themeId,
                    textScale = _state.value.textScale,
                    isLoading = false,
                )
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    private suspend fun restoreExistingSession() {
        val session = credentials.activeSession() ?: return
        val bootstrap = api.bootstrap()
        bootstrapSnapshot = bootstrap
        val storedKeys = credentials.privateKeyPair(session.accountId)
        val publicKey = bootstrap.me.publicKey ?: storedKeys?.publicKeyB64
        val keysReady = if (storedKeys != null && publicKey != null) {
            if (crypto.verifyKeyPair(storedKeys.privateKeyB64, publicKey)) {
                privateKeyB64 = storedKeys.privateKeyB64
                publicKeyB64 = publicKey
                true
            } else false
        } else false
        _state.update {
            it.copy(
                isAuthenticated = true,
                user = bootstrap.me.toSpaceUser(),
                cryptoReady = keysReady,
                needsKeyUnlock = !keysReady,
            )
        }
        mapBootstrap(bootstrap)
        if (keysReady) connectRealtime()
    }

    private suspend fun loadOrRestoreKeys(password: String, user: UserProfile): Boolean {
        val accountId = credentials.activeAccountId()
            ?: throw IllegalStateException("Authentication did not store the account session.")
        val stored = credentials.privateKeyPair(accountId)
        val backup = api.keyBackup()
        if (!user.publicKey.isNullOrBlank() &&
            !backup.publicKey.isNullOrBlank() &&
            user.publicKey != backup.publicKey
        ) {
            throw IllegalStateException("The account public key and encrypted key backup do not match.")
        }

        val serverPublicKey = user.publicKey?.takeIf(String::isNotBlank)
            ?: backup.publicKey?.takeIf(String::isNotBlank)
        if (stored != null) {
            val storedPublicKey = serverPublicKey ?: stored.publicKeyB64
            if (crypto.verifyKeyPair(stored.privateKeyB64, storedPublicKey)) {
                val backupIsUsable = if (
                    !backup.encryptedPrivateKey.isNullOrBlank() &&
                    !backup.keySalt.isNullOrBlank() &&
                    backup.publicKey == storedPublicKey
                ) {
                    try {
                        val restored = crypto.restorePrivateKeyBackup(
                            EscrowBackup(storedPublicKey, backup.encryptedPrivateKey, backup.keySalt),
                            password,
                            storedPublicKey,
                        )
                        crypto.verifyKeyPair(restored, storedPublicKey)
                    } catch (_: Exception) {
                        false
                    }
                } else false

                if (!backupIsUsable) {
                    val replacement = crypto.encryptPrivateKeyBackup(
                        stored.privateKeyB64,
                        storedPublicKey,
                        password,
                    )
                    api.saveKeyBackup(
                        storedPublicKey,
                        replacement.encryptedPrivateKeyB64,
                        replacement.keySalt,
                    )
                }
                credentials.savePrivateKey(accountId, storedPublicKey, stored.privateKeyB64)
                privateKeyB64 = stored.privateKeyB64
                publicKeyB64 = storedPublicKey
                return true
            }
        }

        if (backup.encryptedPrivateKey.isNullOrBlank() || backup.keySalt.isNullOrBlank()) {
            if (!serverPublicKey.isNullOrBlank()) {
                throw IllegalStateException("This account has an encryption key but no recoverable key backup. Existing messages were not changed.")
            }
            createAccountKeys(password, user)
            return true
        }
        val publicKey = backup.publicKey?.takeIf(String::isNotBlank)
            ?: user.publicKey?.takeIf(String::isNotBlank)
            ?: throw IllegalStateException("The account encryption key is missing.")
        val privateKey = crypto.restorePrivateKeyBackup(
            EscrowBackup(publicKey, backup.encryptedPrivateKey, backup.keySalt),
            password,
            publicKey,
        )
        if (!crypto.verifyKeyPair(privateKey, publicKey)) {
            throw IllegalStateException("The account password did not unlock the encryption key.")
        }
        credentials.savePrivateKey(accountId, publicKey, privateKey)
        privateKeyB64 = privateKey
        publicKeyB64 = publicKey
        return true
    }

    private suspend fun createAccountKeys(password: String, user: UserProfile) {
        if (!user.publicKey.isNullOrBlank()) {
            throw IllegalStateException("An encryption key already exists for this account; refusing to replace it.")
        }
        val accountId = credentials.activeAccountId()
            ?: throw IllegalStateException("Authentication did not store the account session.")
        val pair = crypto.generateIdentityKeyPair()
        val backup = crypto.encryptPrivateKeyBackup(pair.privateKeyB64, pair.publicKeyB64, password)
        api.saveKeyBackup(pair.publicKeyB64, backup.encryptedPrivateKeyB64, backup.keySalt)
        credentials.savePrivateKey(accountId, pair.publicKeyB64, pair.privateKeyB64)
        privateKeyB64 = pair.privateKeyB64
        publicKeyB64 = pair.publicKeyB64
    }

    private suspend fun loadWorkspace(keysReady: Boolean) {
        val snapshot = api.bootstrap()
        bootstrapSnapshot = snapshot
        mapBootstrap(snapshot)
        _state.update {
            it.copy(
                isAuthenticated = true,
                user = snapshot.me.toSpaceUser(),
                needsKeyUnlock = !keysReady,
                cryptoReady = keysReady,
                isLoading = false,
            )
        }
        consumePendingNotification()
        loadPrivacySettings()
        loadFavoriteGifs()
        if (keysReady) connectRealtime()
    }

    private suspend fun reloadWorkspace() {
        val snapshot = api.bootstrap()
        bootstrapSnapshot = snapshot
        mapBootstrap(snapshot)
        _state.update { it.copy(user = snapshot.me.toSpaceUser(), isAuthenticated = true) }
        consumePendingNotification()
        loadFavoriteGifs()
        _state.value.selectedSpaceId?.let { id ->
            val selected = _state.value.spaces.firstOrNull { it.id == id }
            if (selected != null) selectSpace(selected)
        }
    }

    private fun loadFavoriteGifs() {
        viewModelScope.launch {
            try {
                val favoriteGifs = api.favoriteGifs()
                _state.update { it.copy(favoriteGifs = favoriteGifs) }
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    private fun consumePendingNotification() {
        if (!_state.value.isAuthenticated || _state.value.isLoading) return
        val notification = pendingNotification ?: return
        pendingNotification = null
        openNotification(notification)
    }

    private fun mapBootstrap(snapshot: BootstrapSnapshot) {
        val currentUserId = snapshot.me.userId
        val onlineIds = snapshot.onlineUsers.mapNotNull { it.toJsonObject().optString("userId").ifBlank { null } }.toSet()
        val spaces = snapshot.spaces.map { it.toUiSpace() }
        val conversationRows = (snapshot.conversations + snapshot.groups).distinctBy { item ->
            val json = item.toJsonObject()
            json.optString("roomId").ifBlank { json.optString("_id").ifBlank { json.optString("id") } }
        }
        val conversations = conversationRows.mapNotNull { row ->
            row.toConversation(currentUserId, onlineIds)
        }
        val friends = snapshot.friends.map { friend ->
            friend.toJsonObject().toSpaceUser().let { user ->
                user.copy(nickname = snapshot.me.friendNicknames[user.id])
            }
        }
        val pendingFriendRequests = snapshot.pendingRequests.map { it.toJsonObject().toSpaceUser() }
        val messageRequests = snapshot.messageRequests.mapNotNull { item ->
            val json = item.toJsonObject()
            val id = json.optString("id")
            val senderId = json.optString("senderId")
            if (id.isBlank() || senderId.isBlank()) return@mapNotNull null
            val encryptedContent = json.optString("content")
            val contentResult = try {
                if (!encryptedContent.trimStart().startsWith("{") ||
                    !JSONObject(encryptedContent).optBoolean("e2ee")
                ) {
                    throw IllegalArgumentException("This legacy request was not end-to-end encrypted.")
                }
                val plaintext = crypto.decryptMessage(
                    encryptedContent,
                    privateKeyB64 ?: throw IllegalStateException("Unlock your E2EE key to read requests."),
                    currentUserId,
                )
                val payload = JSONObject(plaintext)
                payload.optString("text").ifBlank { plaintext } to false
            } catch (_: Exception) {
                "This request could not be decrypted. Legacy plaintext requests cannot be accepted securely." to true
            }
            MessageRequestSummary(
                id = id,
                senderId = senderId,
                username = json.optString("username", "Space user"),
                content = contentResult.first,
                timestamp = parseTimestamp(json.optString("timestamp")),
                decryptionError = contentResult.second,
            )
        }
        val savedMessages = snapshot.starredMessages.mapNotNull(::mapSavedMessage)
        val notifications = snapshot.notifications.mapIndexed { index, row ->
            row.toNotification(index)
        }
        val activityUsers = snapshot.activityUsers.mapNotNull { row ->
            row.toJsonObject().toSpaceUser().takeIf { it.id.isNotBlank() && it.note != null }
        }
        val customEmojis = snapshot.availableAssets.toJsonObject()
            .optJSONArray("emojis")
            ?.let { emojis ->
                (0 until emojis.length()).mapNotNull { index ->
                    val emoji = emojis.optJSONObject(index) ?: return@mapNotNull null
                    val id = emoji.optString("id")
                    val name = emoji.optString("name")
                    val url = emoji.optString("url")
                    val spaceId = emoji.optString("spaceId")
                    if (name.isBlank() || url.isBlank() || spaceId.isBlank()) null
                    else CustomSpaceEmojiSummary(
                        id = id.ifBlank { "$spaceId:$name" },
                        name = name,
                        url = url,
                        spaceId = spaceId,
                        spaceName = emoji.optString("spaceName").ifBlank { "Space" },
                        animated = emoji.optBoolean("animated"),
                    )
                }
            }
            .orEmpty()
        val blockedUsers = snapshot.blockedUsers.map { row -> row.toJsonObject().toSpaceUser() }
        _state.update {
            it.copy(
                user = snapshot.me.toSpaceUser(),
                spaces = spaces,
                conversations = conversations,
                friends = friends,
                activityUsers = activityUsers,
                pendingFriendRequests = pendingFriendRequests,
                messageRequests = messageRequests,
                savedMessages = savedMessages,
                notifications = notifications,
                customEmojis = customEmojis,
                blockedUsers = blockedUsers,
                isAuthenticated = true,
            )
        }

        viewModelScope.launch {
            try {
                val latest = api.notifications()
                _state.update { current ->
                    current.copy(notifications = latest.mapIndexed { index, item ->
                        item.toNotification(index)
                    })
                }
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    private fun loadSavedMessages() {
        viewModelScope.launch {
            try {
                val saved = api.savedMessages().mapNotNull(::mapSavedMessage)
                _state.update { it.copy(savedMessages = saved) }
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    private fun mapSavedMessage(item: ApiObject): SavedMessageSummary? {
        val json = item.toJsonObject()
        val messageId = json.optString("messageId")
        if (messageId.isBlank()) return null
        return SavedMessageSummary(
            id = json.optString("id").ifBlank { json.optString("_id") },
            messageId = messageId,
            roomId = json.optString("roomId"),
            kind = json.optString("kind", "star"),
            preview = json.optString("preview"),
            senderName = json.optString("senderName", "Space user"),
            roomLabel = json.optString("roomLabel", "Conversation"),
            createdAt = parseTimestamp(json.optString("createdAt").takeIf { it != "null" }),
        )
    }

    private suspend fun configureServer(url: String) {
        val normalized = url.trim().trimEnd('/')
        if (normalized.isBlank() || !(normalized.startsWith("https://") || normalized.startsWith("http://"))) {
            throw IllegalArgumentException("Enter a valid HTTP or HTTPS Space server URL.")
        }
        api = createApi(normalized)
        preferences.edit().putString("server_url", normalized).apply()
        _state.update { it.copy(serverUrl = normalized) }
    }

    private fun connectRealtime() {
        if (realtime != null) return
        val client = SpaceRealtimeClient(credentials, _state.value.serverUrl)
        realtime = client
        registerPushToken()
        sessionManager.attachRealtime(client)
        subscriptions += client.onConnect {
            _state.update { it.copy(socketConnected = true) }
            val pendingAction = pendingIncomingCallAction
            if (pendingAction != null) {
                pendingIncomingCallAction = null
                if (pendingAction.second) acceptCall(pendingAction.first) else declineCall(pendingAction.first)
            }
            _state.value.selectedRoomId?.let { room -> client.joinRoom(room) }
            val active = _state.value.activeVoice
            if (active?.isCall == true) {
                client.reconnectCall(active.id)
            } else {
                activeVoiceRoom()?.let { (spaceId, channelId) ->
                    client.reconnectVoice(spaceId, channelId)
                }
            }
        }
        subscriptions += client.onDisconnect {
            closeMediaEngine()
            _state.update { it.copy(socketConnected = false) }
        }
        subscriptions += client.onConnectError { detail ->
            _state.update { it.copy(socketConnected = false, error = detail?.takeIf(String::isNotBlank) ?: "Realtime connection failed.") }
        }
        subscriptions += client.onMessageReceived(::handleRealtimeMessage)
        subscriptions += client.onTyping { update ->
            if (update.roomId == _state.value.selectedRoomId) {
                val username = update.username ?: update.userId ?: "Someone"
                _state.update { current ->
                    val users = current.typingUsers.filterNot { it == username }
                    current.copy(typingUsers = if (update.isTyping) users + username else users)
                }
            }
        }
        subscriptions += client.onMessageEvent("message:edited") { event ->
            handleMessageUpdate(event, edited = true)
        }
        subscriptions += client.onMessageEvent("message:deleted") { event ->
            val id = event.payload.optString("id")
            _state.update { current -> current.copy(messages = current.messages.filterNot { it.id == id }) }
        }
        subscriptions += client.onMessageEvent("message:reacted") {
            refreshMessages()
        }
        subscriptions += client.onSpaceEvent("space:member-added") { event ->
            val spaceId = event.payload.optString("spaceId")
            if (spaceId == _state.value.selectedSpaceId && _state.value.spaceSettings?.shareHistoryWithNewMembers == true) {
                viewModelScope.launch {
                    try {
                        val details = api.spaceDetails(spaceId).toJsonObject()
                        selectedSpaceDetails = details
                        shareEncryptedSpaceHistory(spaceId, details)
                    } catch (error: Exception) {
                        publishError(error)
                    }
                }
            }
        }
        subscriptions += client.onNotification { event ->
            val notification = ApiObject(event.payload.toString()).toNotification(0)
            val isNew = _state.value.notifications.none { it.id == notification.id }
            _state.update { current ->
                if (current.notifications.any { it.id == notification.id }) current
                else current.copy(notifications = listOf(notification) + current.notifications)
            }
            val currentUser = _state.value.user
            val messageAlerts = preferences.getBoolean("messageNotifications", true)
            val mentionsOnly = preferences.getBoolean("mentionsOnly", false)
            val isMention = notification.type.equals("mention", true)
            val shouldAlert = messageAlerts && (!mentionsOnly || isMention) &&
                currentUser?.status != "dnd" &&
                notification.id.isNotBlank() &&
                event.payload.optString("senderId") != currentUser?.id
            if (isNew && shouldAlert && preferences.getBoolean("desktopNotifications", true)) {
                LocalAlerts.message(
                    getApplication(),
                    notification.title,
                    notification.body,
                    preferences.getBoolean("soundEnabled", true),
                    notificationKey = notification.id,
                    roomId = notification.roomId,
                )
            }
        }
        subscriptions += client.onMessageEvent("friend_request_received") { event ->
            val user = event.payload.toSpaceUser()
            if (user.id.isNotBlank()) {
                _state.update { current ->
                    if (current.pendingFriendRequests.any { it.id == user.id }) current
                    else current.copy(pendingFriendRequests = listOf(user) + current.pendingFriendRequests)
                }
            }
            if (preferences.getBoolean("friendRequestNotifications", true) &&
                preferences.getBoolean("desktopNotifications", true) &&
                _state.value.user?.status != "dnd"
            ) {
                val name = user.displayName ?: user.username
                LocalAlerts.message(
                    getApplication(),
                    "Friend request",
                    "New request from $name",
                    preferences.getBoolean("soundEnabled", true),
                    notificationKey = "friend:${user.id}",
                    kind = "friend_request",
                )
            }
        }
        subscriptions += client.onMessageEvent("friend_request_accepted") {
            viewModelScope.launch { reloadWorkspace() }
        }
        subscriptions += client.onMessageEvent("friend_request_declined") {
            viewModelScope.launch { reloadWorkspace() }
        }
        subscriptions += client.onCallEvent("call:incoming", ::handleIncomingCall)
        subscriptions += client.onCallEvent("call:created", ::handleCallCreated)
        subscriptions += client.onCallEvent("call:joined", ::handleCallJoined)
        subscriptions += client.onCallEvent("call:updated", ::handleCallUpdated)
        subscriptions += client.onCallEvent("call:participant-updated") { event ->
            updateParticipantFromEvent(event, isCall = true)
        }
        subscriptions += client.onCallEvent("call:speaking") { event ->
            updateSpeaking(event, isCall = true)
        }
        subscriptions += client.onCallEvent("call:signal", ::handleCallSignal)
        subscriptions += client.onCallEvent("call:ended", ::handleCallEnded)
        subscriptions += client.onCallEvent("call:error") { event ->
            _state.update { it.copy(error = event.payload.optString("message").ifBlank { "Call could not be completed." }) }
        }
        subscriptions += client.onVoiceEvent("voice:joined", ::handleVoiceJoined)
        subscriptions += client.onVoiceEvent("voice:updated", ::handleVoiceUpdated)
        subscriptions += client.onVoiceEvent("voice:participant-updated") { event ->
            updateParticipantFromEvent(event, isCall = false)
        }
        subscriptions += client.onVoiceEvent("voice:speaking") { event ->
            updateSpeaking(event, isCall = false)
        }
        subscriptions += client.onVoiceEvent("voice:signal", ::handleVoiceSignal)
        subscriptions += client.onVoiceEvent("voice:left") { event ->
            val roomId = "voice:${event.payload.optString("spaceId")}:${event.payload.optString("channelId")}"
            updateVoiceChannelMembers(
                JSONObject()
                    .put("spaceId", event.payload.optString("spaceId"))
                    .put("channelId", event.payload.optString("channelId"))
                    .put("participants", JSONArray())
            )
            if (_state.value.activeVoice?.id == roomId) {
                closeMediaEngine()
                CallForegroundService.stop(getApplication())
                _state.update { it.copy(activeVoice = null) }
            }
        }
        subscriptions += client.onVoiceEvent("voice:error") { event ->
            _state.update { it.copy(error = event.payload.optString("message").ifBlank { "Could not join voice." }) }
        }
        client.connect()
    }

    private fun registerPushToken() {
        if (FirebaseApp.getApps(getApplication()).isEmpty()) return
        FirebaseMessaging.getInstance().token
            .addOnSuccessListener { token ->
                if (token.isBlank()) return@addOnSuccessListener
                viewModelScope.launch {
                    try {
                        api.registerPushToken(token)
                        preferences.edit().putString("fcm_token", token).apply()
                    } catch (error: Exception) {
                        Log.e("SpaceFirebase", "Could not register this device's push token.", error)
                    }
                }
            }
            .addOnFailureListener { error ->
                Log.e("SpaceFirebase", "Could not retrieve this device's push token.", error)
            }
    }

    private fun handleRealtimeMessage(message: RealtimeMessage) {
        if (message.roomId != _state.value.selectedRoomId) return
        viewModelScope.launch {
            try {
                val messageId = message.id ?: "live-${message.roomId}-${message.raw.optString("timestamp")}"
                val decoded = decodeMessage(
                    ChatMessage(
                        id = messageId,
                        roomId = message.roomId,
                        senderId = message.senderId,
                        senderName = message.senderName,
                        content = message.content,
                        timestamp = message.raw.optString("timestamp").ifBlank { null },
                        replyTo = message.raw.optString("replyTo").ifBlank { null },
                        reactions = null,
                        raw = ApiObject(message.raw.toString()),
                    )
                )
                _state.update { current ->
                    if (current.messages.any { it.id == decoded.id }) current
                    else current.copy(messages = current.messages + decoded)
                }
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    private fun handleMessageUpdate(event: RealtimeEvent, edited: Boolean) {
        val id = event.payload.optString("id")
        if (id.isBlank()) return
        if (!edited) return
        val roomId = event.payload.optString("roomId").ifBlank { _state.value.selectedRoomId.orEmpty() }
        if (roomId != _state.value.selectedRoomId) return
        viewModelScope.launch {
            try {
                val content = event.payload.optString("content")
                val oldMessage = _state.value.messages.firstOrNull { it.id == id }
                val decoded = decodeMessage(
                    ChatMessage(
                        id = id,
                        roomId = roomId,
                        senderId = oldMessage?.senderId,
                        senderName = oldMessage?.senderName,
                        content = content,
                        timestamp = oldMessage?.timestamp?.toString(),
                        replyTo = oldMessage?.replyTo,
                        reactions = null,
                        raw = ApiObject(event.payload.toString()),
                    )
                ).copy(edited = true)
                _state.update { current ->
                    current.copy(messages = current.messages.map { if (it.id == id) decoded else it })
                }
            } catch (error: Exception) {
                publishError(error)
            }
        }
    }

    private fun handleIncomingCall(event: RealtimeEvent) {
        val call = event.payload.optJSONObject("call") ?: return
        val caller = event.payload.optJSONObject("caller") ?: return
        val user = caller.toSpaceUser()
        val summary = IncomingCallSummary(
            id = call.optString("id"),
            caller = user,
            media = call.optString("media", "audio"),
        )
        _state.update { it.copy(incomingCall = summary) }
        if (preferences.getBoolean("callNotifications", true) &&
            preferences.getBoolean("desktopNotifications", true) &&
            _state.value.user?.status != "dnd"
        ) {
            LocalAlerts.incomingCall(
                getApplication(),
                "Incoming ${if (summary.media == "video") "video " else ""}call",
                "Call from ${summary.caller.displayName ?: summary.caller.username}",
                preferences.getBoolean("soundEnabled", true),
                callId = summary.id,
                callerId = summary.caller.id,
                callerName = summary.caller.displayName ?: summary.caller.username,
                media = summary.media,
            )
        }
    }

    private fun handleCallCreated(event: RealtimeEvent) {
        val call = event.payload.optJSONObject("call") ?: return
        val participants = parseCallParticipants(call)
        val userId = _state.value.user?.id
        val localParticipant = participants.firstOrNull { it.id == userId }
        _state.update {
            it.copy(
                activeVoice = ActiveVoiceSummary(
                    id = call.optString("id"),
                    title = call.optString("conversationName").ifBlank { "Call" },
                    startedAt = call.optLong("startedAt", System.currentTimeMillis()),
                    isCall = true,
                    participants = participants,
                    muted = localParticipant?.muted ?: false,
                    deafened = localParticipant?.deafened ?: false,
                    cameraOn = localParticipant?.cameraOn == true || shouldEnableCallCameraByDefault(call),
                ),
                incomingCall = null,
            )
        }
        startCallForegroundService()
        if (userId != null) connectCallMedia(call)
    }

    private fun handleCallJoined(event: RealtimeEvent) {
        val call = event.payload.optJSONObject("call") ?: return
        val participants = parseCallParticipants(call)
        val localParticipant = participants.firstOrNull { it.id == _state.value.user?.id }
        _state.update {
            it.copy(
                activeVoice = ActiveVoiceSummary(
                    id = call.optString("id"),
                    title = call.optString("conversationName").ifBlank { "Call" },
                    startedAt = call.optLong("startedAt", System.currentTimeMillis()),
                    isCall = true,
                    participants = participants,
                    muted = localParticipant?.muted ?: false,
                    deafened = localParticipant?.deafened ?: false,
                    cameraOn = localParticipant?.cameraOn == true || shouldEnableCallCameraByDefault(call),
                ),
                incomingCall = null,
            )
        }
        startCallForegroundService()
        connectCallMedia(call)
    }

    private fun handleCallUpdated(event: RealtimeEvent) {
        val call = event.payload.optJSONObject("call") ?: return
        val active = _state.value.activeVoice ?: return
        if (!active.isCall || active.id != call.optString("id")) return
        _state.update {
            it.copy(activeVoice = active.copy(participants = parseCallParticipants(call)))
        }
        connectCallMedia(call)
    }

    private fun handleCallEnded(event: RealtimeEvent) {
        val callId = event.payload.optJSONObject("call")?.optString("id")
            ?: event.payload.optString("callId")
        val current = _state.value
        val endedActive = callId.isNullOrBlank() || callId == current.activeVoice?.id
        val endedIncoming = callId.isNullOrBlank() || callId == current.incomingCall?.id
        if (!endedActive && !endedIncoming) return
        if (endedActive) {
            closeMediaEngine()
            CallForegroundService.stop(getApplication())
        }
        _state.update {
            it.copy(
                activeVoice = if (endedActive) null else it.activeVoice,
                incomingCall = if (endedIncoming) null else it.incomingCall,
            )
        }
    }

    private fun startCallForegroundService() {
        val active = _state.value.activeVoice ?: return
        try {
            CallForegroundService.start(getApplication(), active.title, active.cameraOn)
        } catch (error: Exception) {
            publishError(error)
        }
    }

    private fun handleVoiceJoined(event: RealtimeEvent) {
        val room = event.payload.optJSONObject("room") ?: return
        val spaceId = room.optString("spaceId")
        val channelId = room.optString("channelId")
        val channel = _state.value.channels.firstOrNull { it.id == channelId }
        val participants = parseRoomParticipants(room)
        val localParticipant = participants.firstOrNull { it.id == _state.value.user?.id }
        _state.update {
            it.copy(
                activeVoice = ActiveVoiceSummary(
                    id = "voice:$spaceId:$channelId",
                    title = channel?.name ?: room.optString("channelName").ifBlank { "Voice channel" },
                    startedAt = System.currentTimeMillis(),
                    isCall = false,
                    participants = participants,
                    muted = localParticipant?.muted ?: preferences.getBoolean("voice_muted_default", false),
                    deafened = localParticipant?.deafened ?: false,
                    cameraOn = localParticipant?.cameraOn ?: false,
                ),
                error = null,
            )
        }
        startCallForegroundService()
        updateVoiceChannelMembers(room)
        connectVoiceMedia(room)
    }

    private fun handleVoiceUpdated(event: RealtimeEvent) {
        val room = event.payload.optJSONObject("room") ?: event.payload
        updateVoiceChannelMembers(room)
        val active = _state.value.activeVoice ?: return
        if (active.isCall || active.id != "voice:${room.optString("spaceId")}:${room.optString("channelId")}") return
        _state.update { it.copy(activeVoice = active.copy(participants = parseRoomParticipants(room))) }
        connectVoiceMedia(room)
    }

    private fun updateVoiceChannelMembers(room: JSONObject) {
        val spaceId = room.optString("spaceId")
        val channelId = room.optString("channelId")
        if (spaceId != _state.value.selectedSpaceId || channelId.isBlank()) return
        val participants = parseRoomParticipants(room)
        _state.update { current ->
            current.copy(
                channels = current.channels.map { channel ->
                    if (channel.id == channelId) channel.copy(membersInVoice = participants) else channel
                }
            )
        }
    }

    private fun updateParticipantFromEvent(event: RealtimeEvent, isCall: Boolean) {
        val participant = event.payload.optJSONObject("participant")?.toSpaceUser() ?: return
        val active = _state.value.activeVoice ?: return
        if (active.isCall != isCall) return
        if (isCall && event.payload.optString("callId") != active.id) return
        if (!isCall) {
            val expected = activeVoiceRoom() ?: return
            if (event.payload.optString("spaceId") != expected.first ||
                event.payload.optString("channelId") != expected.second
            ) return
        }
        _state.update { current ->
            val voice = current.activeVoice ?: return@update current
            val updated = voice.participants.filterNot { it.id == participant.id } + participant
            current.copy(activeVoice = voice.copy(participants = updated))
        }
    }

    private fun updateSpeaking(event: RealtimeEvent, isCall: Boolean) {
        val userId = event.payload.optString("userId")
        val speaking = event.payload.optBoolean("speaking")
        if (!isCall && event.payload.optString("spaceId") == _state.value.selectedSpaceId) {
            val channelId = event.payload.optString("channelId")
            _state.update { current ->
                current.copy(
                    channels = current.channels.map { channel ->
                        if (channel.id != channelId) channel
                        else channel.copy(
                            membersInVoice = channel.membersInVoice.map {
                                if (it.id == userId) it.copy(speaking = speaking) else it
                            }
                        )
                    }
                )
            }
        }
        val active = _state.value.activeVoice ?: return
        if (active.isCall != isCall) return
        if (isCall && event.payload.optString("callId") != active.id) return
        if (!isCall) {
            val expected = activeVoiceRoom() ?: return
            if (event.payload.optString("spaceId") != expected.first ||
                event.payload.optString("channelId") != expected.second
            ) return
        }
        _state.update { current ->
            val voice = current.activeVoice ?: return@update current
            val participants = voice.participants.map {
                if (it.id == userId) it.copy(speaking = speaking) else it
            }
            current.copy(activeVoice = voice.copy(participants = participants))
        }
    }

    private fun connectCallMedia(call: JSONObject) {
        val callId = call.optString("id")
        val selfId = _state.value.user?.id ?: return
        if (callId.isBlank()) return
        val sessionId = "call:$callId"
        val participants = parseCallParticipants(call).map { it.id }.filter { it != selfId }
        val existing = mediaEngine
        if (mediaSessionId == sessionId && existing != null) {
            existing.reconcilePeers(participants)
            return
        }
        if (mediaSessionId == sessionId) return
        closeMediaEngine()
        mediaSessionId = sessionId
        viewModelScope.launch {
            try {
                val iceServers = loadIceServers()
                if (mediaSessionId != sessionId || _state.value.activeVoice?.id != callId) return@launch
                val cameraGranted = ContextCompat.checkSelfPermission(
                    getApplication(),
                    Manifest.permission.CAMERA,
                ) == PackageManager.PERMISSION_GRANTED
                val shouldStartCamera = _state.value.activeVoice?.cameraOn == true && cameraGranted
                val engine = NativeWebRtcPeerEngine(
                    context = getApplication(),
                    localUserId = selfId,
                    session = NativeWebRtcPeerEngine.Session.Call(callId),
                    iceServers = iceServers,
                    signalSender = NativeWebRtcPeerEngine.SignalSender { targetUserId, signal ->
                        realtime?.callSignal(callId, targetUserId, signal)
                    },
                    listener = createMediaListener(sessionId),
                    initiallyMuted = _state.value.activeVoice?.muted == true,
                    initiallyCameraEnabled = shouldStartCamera,
                )
                mediaEngine = engine
                val currentPeers = _state.value.activeVoice?.participants.orEmpty()
                    .map { it.id }.filter { it != selfId }
                engine.start(currentPeers)
                engine.selectAudioOutput(NativeWebRtcPeerEngine.AudioOutput.SPEAKER)
                deliverPendingSignals(sessionId, engine)
            } catch (error: Exception) {
                if (mediaSessionId == sessionId) {
                    mediaSessionId = null
                    _state.update { it.copy(error = "Call media could not start: ${errorMessage(error)}") }
                }
            }
        }
    }

    private fun connectVoiceMedia(room: JSONObject) {
        val spaceId = room.optString("spaceId")
        val channelId = room.optString("channelId")
        val selfId = _state.value.user?.id ?: return
        if (spaceId.isBlank() || channelId.isBlank()) return
        val sessionId = "voice:$spaceId:$channelId"
        val participants = parseRoomParticipants(room).map { it.id }.filter { it != selfId }
        val existing = mediaEngine
        if (mediaSessionId == sessionId && existing != null) {
            existing.reconcilePeers(participants)
            return
        }
        if (mediaSessionId == sessionId) return
        closeMediaEngine()
        mediaSessionId = sessionId
        viewModelScope.launch {
            try {
                val iceServers = loadIceServers()
                if (mediaSessionId != sessionId || _state.value.activeVoice?.id != sessionId) return@launch
                val activeVoice = _state.value.activeVoice
                val muted = activeVoice?.muted ?: preferences.getBoolean("voice_muted_default", false)
                val engine = NativeWebRtcPeerEngine(
                    context = getApplication(),
                    localUserId = selfId,
                    session = NativeWebRtcPeerEngine.Session.Voice(spaceId, channelId),
                    iceServers = iceServers,
                    signalSender = NativeWebRtcPeerEngine.SignalSender { targetUserId, signal ->
                        realtime?.voiceSignal(spaceId, channelId, targetUserId, signal)
                    },
                    listener = createMediaListener(sessionId),
                    initiallyMuted = muted,
                    initiallyCameraEnabled = activeVoice?.cameraOn == true,
                )
                mediaEngine = engine
                val currentPeers = _state.value.activeVoice?.participants.orEmpty()
                    .map { it.id }.filter { it != selfId }
                engine.start(currentPeers)
                engine.selectAudioOutput(NativeWebRtcPeerEngine.AudioOutput.SPEAKER)
                deliverPendingSignals(sessionId, engine)
            } catch (error: Exception) {
                if (mediaSessionId == sessionId) {
                    mediaSessionId = null
                    _state.update { it.copy(error = "Voice media could not start: ${errorMessage(error)}") }
                }
            }
        }
    }

    private suspend fun loadIceServers(): List<NativeWebRtcPeerEngine.IceServer> {
        val servers = api.iceServers().mapNotNull { item ->
            val json = item.toJsonObject()
            val urlsValue = json.opt("urls")
            val urls = when (urlsValue) {
                is JSONArray -> (0 until urlsValue.length()).mapNotNull { index ->
                    urlsValue.optString(index).takeIf { it.isNotBlank() }
                }
                is String -> listOf(urlsValue).filter { it.isNotBlank() }
                else -> emptyList()
            }
            if (urls.isEmpty()) return@mapNotNull null
            NativeWebRtcPeerEngine.IceServer(
                urls = urls,
                username = json.optString("username").takeIf { it.isNotBlank() },
                password = json.optString("credential").takeIf { it.isNotBlank() },
            )
        }
        if (servers.isEmpty()) throw IllegalStateException("The call service did not provide ICE servers.")
        return servers
    }

    private fun shouldEnableCallCameraByDefault(call: JSONObject): Boolean =
        call.optString("media") == "video" &&
            !preferences.getBoolean("camera_off_default", true) &&
            ContextCompat.checkSelfPermission(getApplication(), Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED

    private fun createApi(baseUrl: String): SpaceApiClient =
        SpaceApiClient(credentials, baseUrl) {
            viewModelScope.launch {
                try {
                    realtime?.updateAccessToken()
                } catch (error: Exception) {
                    publishError(error)
                }
            }
        }

    private fun createMediaListener(sessionId: String) = object : NativeWebRtcPeerEngine.Listener {
        override fun onLocalMediaState(state: NativeWebRtcPeerEngine.LocalMediaState) {
            if (mediaSessionId != sessionId) return
            _state.update { current ->
                val active = current.activeVoice ?: return@update current
                current.copy(
                    activeVoice = active.copy(
                        muted = state.muted,
                        deafened = state.deafened,
                        cameraOn = state.cameraEnabled,
                        localVideo = if (state.cameraEnabled) {
                            val engine = mediaEngine
                            val track = engine?.localVideoTrack()
                            val context = engine?.eglContext()
                            if (track != null && context != null) RemoteVideoSummary(track, context) else null
                        } else null,
                    )
                )
            }
        }

        override fun onRemoteMediaState(
            userId: String,
            state: NativeWebRtcPeerEngine.RemoteMediaState,
        ) {
            if (mediaSessionId != sessionId) return
            val eglContext = mediaEngine?.eglContext()
            _state.update { current ->
                val active = current.activeVoice ?: return@update current
                val streams = active.videoStreams.toMutableMap()
                val track = state.videoTrack
                if (track != null && eglContext != null && state.videoEnabled) {
                    streams[userId] = RemoteVideoSummary(track, eglContext)
                } else {
                    streams.remove(userId)
                }
                current.copy(activeVoice = active.copy(videoStreams = streams))
            }
        }

        override fun onPeerState(userId: String, state: NativeWebRtcPeerEngine.PeerState) {
            if (mediaSessionId != sessionId) return
            _state.update { current ->
                val active = current.activeVoice ?: return@update current
                val participants = active.participants.map { participant ->
                    if (participant.id == userId) participant.copy(status = state.name.lowercase()) else participant
                }
                current.copy(activeVoice = active.copy(participants = participants))
            }
        }

        override fun onError(userId: String?, message: String, cause: Throwable?) {
            if (mediaSessionId == sessionId) {
                _state.update { it.copy(error = message) }
            }
        }
    }

    private fun deliverPendingSignals(sessionId: String, engine: NativeWebRtcPeerEngine) {
        val queued = pendingMediaSignals.remove(sessionId).orEmpty()
        queued.forEach { (userId, signal) -> engine.receiveRemoteSignal(userId, signal) }
    }

    private fun handleCallSignal(event: RealtimeEvent) {
        val callId = event.payload.optString("callId")
        val sessionId = "call:$callId"
        queueOrDeliverSignal(
            sessionId,
            event.payload.optString("fromUserId"),
            event.payload.optJSONObject("signal"),
        )
    }

    private fun handleVoiceSignal(event: RealtimeEvent) {
        val sessionId = "voice:${event.payload.optString("spaceId")}:${event.payload.optString("channelId")}"
        queueOrDeliverSignal(
            sessionId,
            event.payload.optString("fromUserId"),
            event.payload.optJSONObject("signal"),
        )
    }

    private fun queueOrDeliverSignal(sessionId: String, userId: String, signal: JSONObject?) {
        if (userId.isBlank() || signal == null) return
        val engine = mediaEngine
        if (engine != null && mediaSessionId == sessionId) {
            engine.receiveRemoteSignal(userId, signal)
        } else {
            pendingMediaSignals.getOrPut(sessionId) { mutableListOf() }.add(userId to signal)
        }
    }

    private fun closeMediaEngine() {
        mediaEngine?.close()
        mediaEngine = null
        val oldSessionId = mediaSessionId
        mediaSessionId = null
        if (oldSessionId != null) pendingMediaSignals.remove(oldSessionId)
        _state.update { current ->
            current.copy(activeVoice = current.activeVoice?.copy(localVideo = null, videoStreams = emptyMap()))
        }
    }

    private fun parseCallParticipants(call: JSONObject): List<SpaceUser> {
        val participants = call.optJSONArray("participants") ?: return emptyList()
        return (0 until participants.length()).mapNotNull { index ->
            participants.optJSONObject(index)?.toSpaceUser()
        }
    }

    private fun parseRoomParticipants(room: JSONObject): List<SpaceUser> {
        val participants = room.optJSONArray("participants") ?: return emptyList()
        return (0 until participants.length()).mapNotNull { index ->
            participants.optJSONObject(index)?.toSpaceUser()
        }
    }

    private fun decodeMessage(message: ChatMessage): MessageSummary {
        val senderId = message.senderId.orEmpty()
        val senderName = message.senderName ?: senderId.ifBlank { "Space user" }
        val timestamp = parseTimestamp(message.timestamp)
        val reactions = message.reactions.orEmpty().map { it.toJsonObject().toReaction(_state.value.user?.id) }
        val plaintext = try {
            val privateKey = privateKeyB64
                ?: throw IllegalStateException("Unlock your encryption key to read messages.")
            crypto.decryptMessage(message.content, privateKey, _state.value.user?.id)
        } catch (error: Exception) {
            return MessageSummary(
                id = message.id ?: "unknown-${timestamp}",
                senderId = senderId,
                senderName = senderName,
                senderAvatar = null,
                text = "",
                timestamp = timestamp,
                edited = message.raw.toJsonObject().optBoolean("edited"),
                decryptionError = true,
                replyTo = message.replyTo,
                reactions = reactions,
            )
        }
        return try {
            val payload = JSONObject(plaintext)
            val attachmentList = mutableListOf<AttachmentSummary>()
            val array = payload.optJSONArray("attachments")
            if (array != null) {
                for (index in 0 until array.length()) {
                    array.optJSONObject(index)?.toAttachment()?.let(attachmentList::add)
                }
            }
            payload.optString("mediaUrl").takeIf { it.isNotBlank() }?.let { url ->
                attachmentList.add(
                    AttachmentSummary(
                        url = url,
                        mediaType = payload.optString("mediaType").ifBlank { "application/octet-stream" },
                        name = payload.optString("fileName"),
                        mediaKeyB64 = payload.optJSONObject("mediaEncryption")?.optString("key")?.takeIf { it.isNotBlank() },
                        mediaIvB64 = payload.optJSONObject("mediaEncryption")?.optString("iv")?.takeIf { it.isNotBlank() },
                        waveform = payload.optJSONArray("waveform").toIntSamples(),
                        durationMs = payload.optLong("durationMs").coerceAtLeast(0L),
                    )
                )
            }
            val reply = payload.optJSONObject("replyTo")?.optString("id")
                ?: message.replyTo
            MessageSummary(
                id = message.id ?: "unknown-${timestamp}",
                senderId = senderId,
                senderName = senderName,
                senderAvatar = findAvatar(senderId),
                text = payload.optString("text"),
                timestamp = timestamp,
                edited = message.raw.toJsonObject().optBoolean("edited"),
                replyTo = reply,
                reactions = reactions,
                attachments = attachmentList,
            )
        } catch (_: org.json.JSONException) {
            MessageSummary(
                id = message.id ?: "unknown-${timestamp}",
                senderId = senderId,
                senderName = senderName,
                senderAvatar = findAvatar(senderId),
                text = plaintext,
                timestamp = timestamp,
                edited = message.raw.toJsonObject().optBoolean("edited"),
                replyTo = message.replyTo,
                reactions = reactions,
            )
        }
    }

    private suspend fun encryptForRoom(roomId: String, plaintext: String): String {
        val selfId = _state.value.user?.id
            ?: throw IllegalStateException("Your account is not ready to send encrypted messages.")
        val senderKey = publicKeyB64
            ?: throw IllegalStateException("Your encryption key is not available.")
        if (roomId.startsWith("space:")) {
            val details = selectedSpaceDetails
                ?: throw IllegalStateException("Space membership is still loading. Try again.")
            val members = details.optJSONArray("members")
                ?: throw IllegalStateException("Space membership is unavailable.")
            val recipientKeys = linkedMapOf(selfId to senderKey)
            val missing = mutableListOf<String>()
            for (index in 0 until members.length()) {
                val member = members.optJSONObject(index) ?: continue
                val memberId = member.optString("userId").ifBlank { member.optString("id") }
                if (memberId.isBlank()) continue
                val memberPublicKey = member.optString("publicKey").takeIf { it.isNotBlank() }
                    ?: try {
                        api.publicKey(memberId)
                    } catch (error: SpaceApiException.Http) {
                        if (error.status == 404) null else throw error
                    }
                if (memberPublicKey == null) {
                    missing += member.optString("displayName").ifBlank {
                        member.optString("username").ifBlank { memberId }
                    }
                } else {
                    recipientKeys[memberId] = memberPublicKey
                }
            }
            if (missing.isNotEmpty()) {
                throw IllegalStateException("Message held for privacy. Missing encryption keys: ${missing.joinToString()}.")
            }
            if (recipientKeys.size < 2) {
                throw IllegalStateException("No other Space members have encryption keys yet.")
            }
            return crypto.encryptGroupMessage(plaintext, recipientKeys)
        }
        val groupMembers = conversationMembers(roomId)
        if (groupMembers.size > 2 || (groupMembers.size >= 2 && isGroupRoom(roomId))) {
            val recipientKeys = linkedMapOf(selfId to senderKey)
            val missing = mutableListOf<String>()
            for ((memberId, memberName, memberKey) in groupMembers) {
                if (memberId == selfId) continue
                val resolvedKey = memberKey ?: try {
                    api.publicKey(memberId)
                } catch (error: SpaceApiException.Http) {
                    if (error.status == 404) null else throw error
                }
                if (resolvedKey == null) missing += memberName.ifBlank { memberId }
                else recipientKeys[memberId] = resolvedKey
            }
            if (missing.isNotEmpty()) {
                throw IllegalStateException("Message held for privacy. Missing encryption keys: ${missing.joinToString()}.")
            }
            return crypto.encryptGroupMessage(plaintext, recipientKeys)
        }
        val otherUserId = roomId.split('_').firstOrNull { it != selfId }
            ?: throw IllegalStateException("This conversation has no other participant.")
        val recipientKey = api.publicKey(otherUserId)
        return crypto.encryptDirectMessage(plaintext, senderKey, recipientKey)
    }

    private suspend fun uploadUri(uri: Uri, forcedMimeType: String? = null): Triple<String, String, Int> {
        val resolver = getApplication<Application>().contentResolver
        val mimeType = forcedMimeType ?: resolver.getType(uri) ?: "application/octet-stream"
        val bytes = resolver.openInputStream(uri)?.use { input -> input.readBytes() }
            ?: throw IllegalStateException("Could not read the selected file.")
        if (bytes.isEmpty()) throw IllegalStateException("The selected file is empty.")
        val name = displayFileName(uri)
        val extension = name.substringAfterLast('.', "").ifBlank {
            when (mimeType) {
                "audio/mp4" -> "m4a"
                "image/jpeg" -> "jpg"
                "image/png" -> "png"
                "image/gif" -> "gif"
                else -> "bin"
            }
        }
        val uploaded = api.upload(bytes, extension)
        return Triple(uploaded.url, mimeType, bytes.size)
    }

    private suspend fun uploadEncryptedUri(uri: Uri, forcedMimeType: String? = null): EncryptedUploadedFile {
        val resolver = getApplication<Application>().contentResolver
        val mimeType = forcedMimeType ?: resolver.getType(uri) ?: "application/octet-stream"
        val bytes = resolver.openInputStream(uri)?.use { input ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(16 * 1024)
            var total = 0
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                total += count
                if (total > MAX_ENCRYPTED_ATTACHMENT_BYTES) {
                    throw IllegalArgumentException("Encrypted chat attachments must be 40 MB or smaller.")
                }
                output.write(buffer, 0, count)
            }
            output.toByteArray()
        } ?: throw IllegalStateException("Could not read the selected file.")
        if (bytes.isEmpty()) throw IllegalStateException("The selected file is empty.")

        val keyGenerator = KeyGenerator.getInstance("AES").apply { init(256) }
        val key = keyGenerator.generateKey().encoded
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
        val encryptedBytes = cipher.doFinal(bytes)
        val uploaded = api.upload(encryptedBytes, "enc")
        return EncryptedUploadedFile(
            url = uploaded.url,
            mediaType = mimeType,
            fileSize = bytes.size,
            keyB64 = Base64.encodeToString(key, Base64.NO_WRAP),
            ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP),
        )
    }

    private fun displayFileName(uri: Uri): String =
        uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: "attachment"

    private data class EncryptedUploadedFile(
        val url: String,
        val mediaType: String,
        val fileSize: Int,
        val keyB64: String,
        val ivB64: String,
    ) {
        fun encryptionMetadata() = JSONObject()
            .put("version", 1)
            .put("algorithm", "AES-256-GCM")
            .put("key", keyB64)
            .put("iv", ivB64)
    }

    private fun conversationMembers(roomId: String): List<Triple<String, String, String?>> {
        val snapshot = bootstrapSnapshot ?: return emptyList()
        val rows = snapshot.groups + snapshot.conversations
        val matching = rows.firstOrNull { row ->
            val json = row.toJsonObject()
            val ids = listOf(
                json.optString("roomId"),
                json.optString("_id"),
                json.optString("id"),
                json.optString("groupId"),
            )
            val normalizedRoom = roomId.removePrefix("group:").removePrefix("group_")
            ids.any { it == roomId || it == normalizedRoom || roomId == "group_$it" }
        } ?: return emptyList()
        val json = matching.toJsonObject()
        val members = json.optJSONArray("members") ?: json.optJSONArray("participants") ?: return emptyList()
        return (0 until members.length()).mapNotNull { index ->
            val value = members.opt(index)
            if (value is JSONObject) {
                val memberId = value.optString("userId").ifBlank {
                    value.optString("id").ifBlank { value.optString("_id") }
                }
                if (memberId.isBlank()) null
                else Triple(
                    memberId,
                    value.optString("displayName").ifBlank { value.optString("username") },
                    value.optString("publicKey").takeIf { it.isNotBlank() },
                )
            } else {
                val memberId = value?.toString()?.takeIf { it.isNotBlank() && it != "null" }
                memberId?.let { Triple(it, it, null) }
            }
        }
    }

    private fun isGroupRoom(roomId: String): Boolean {
        val snapshot = bootstrapSnapshot ?: return false
        val normalizedRoom = roomId.removePrefix("group:").removePrefix("group_")
        return snapshot.groups.any { row ->
            val json = row.toJsonObject()
            listOf(
                json.optString("roomId"),
                json.optString("_id"),
                json.optString("id"),
                json.optString("groupId"),
            ).any { it == roomId || it == normalizedRoom || roomId == "group_$it" }
        }
    }

    private fun appendMessage(message: ChatMessage) {
        val decoded = decodeMessage(message)
        _state.update { current ->
            if (current.messages.any { it.id == decoded.id }) current
            else current.copy(messages = current.messages + decoded)
        }
    }

    private fun leaveCurrentRoom() {
        val roomId = _state.value.selectedRoomId ?: return
        realtime?.leaveRoom(roomId)
    }

    private fun activeVoiceRoom(): Pair<String, String>? {
        val id = _state.value.activeVoice?.id ?: return null
        if (!id.startsWith("voice:")) return null
        val parts = id.split(':')
        if (parts.size < 3) return null
        return parts[1] to parts[2]
    }

    private fun loadSpaceEvents(spaceId: String) {
        viewModelScope.launch {
            try {
                val events = api.spaceEvents(spaceId).map { item ->
                    val json = item.toJsonObject()
                    val interested = json.optJSONArray("interestedUserIds")
                    SpaceEventSummary(
                        id = json.optString("id").ifBlank { json.optString("_id") },
                        name = json.optString("name", "Space event"),
                        description = json.optString("description"),
                        location = json.optString("location"),
                        startsAt = parseTimestamp(json.optString("scheduledStartAt").takeIf { it != "null" }),
                        endsAt = json.optString("scheduledEndAt")
                            .takeIf { it.isNotBlank() && it != "null" }
                            ?.let(::parseTimestamp),
                        createdBy = json.optString("createdBy"),
                        interestedUserIds = interested?.let { values ->
                            (0 until values.length()).mapNotNull { values.optString(it).takeIf(String::isNotBlank) }.toSet()
                        }.orEmpty(),
                    )
                }.filter { it.id.isNotBlank() }.sortedBy { it.startsAt }
                if (_state.value.selectedSpaceId == spaceId) {
                    _state.update { it.copy(spaceEvents = events, eventsLoading = false) }
                }
            } catch (error: Exception) {
                if (_state.value.selectedSpaceId == spaceId) {
                    _state.update { it.copy(eventsLoading = false) }
                    publishError(error)
                }
            }
        }
    }

    private fun currentSpacePermissions(space: JSONObject, userId: String?): Int {
        if (userId.isNullOrBlank()) return 0
        if (space.optString("ownerId") == userId) return Int.MAX_VALUE
        val members = space.optJSONArray("members") ?: return 0
        val member = (0 until members.length())
            .mapNotNull { members.optJSONObject(it) }
            .firstOrNull { it.optString("userId") == userId }
            ?: return 0
        val roleIds = member.optJSONArray("roleIds")?.let { values ->
            (0 until values.length()).mapNotNull { values.optString(it).takeIf(String::isNotBlank) }.toSet()
        }.orEmpty()
        val roles = space.optJSONArray("roles") ?: return 0
        val permissions = (0 until roles.length()).mapNotNull { roles.optJSONObject(it) }
            .filter { it.optString("id") in roleIds }
            .fold(0) { total, role -> total or role.optInt("permissions") }
        return if ((permissions and (1 shl 19)) != 0) Int.MAX_VALUE else permissions
    }

    private fun parseChannels(space: JSONObject): List<ChannelSummary> {
        val categories = space.optJSONArray("categories")
        val categoryNames = buildMap<String, String> {
            if (categories != null) {
                for (index in 0 until categories.length()) {
                    val category = categories.optJSONObject(index) ?: continue
                    val id = category.optString("id").ifBlank { category.optString("_id") }
                    if (id.isNotBlank()) put(id, category.optString("name", "Channels"))
                }
            }
        }
        val channels = space.optJSONArray("channels") ?: return emptyList()
        return (0 until channels.length()).mapNotNull { index ->
            val channel = channels.optJSONObject(index) ?: return@mapNotNull null
            val id = channel.optString("id").ifBlank { channel.optString("_id") }
            if (id.isBlank()) return@mapNotNull null
            val type = channel.optString("type").ifBlank { channel.optString("kind", "text") }
            val categoryId = channel.optString("categoryId")
            ChannelSummary(
                id = id,
                name = channel.optString("name").ifBlank { "channel" },
                kind = type,
                category = categoryNames[categoryId] ?: "Channels",
                forumTags = channel.optJSONArray("forumTags")?.let { tags ->
                    (0 until tags.length()).mapNotNull { tagIndex ->
                        tags.optString(tagIndex).takeIf(String::isNotBlank)
                    }
                }.orEmpty(),
                topic = channel.optString("topic"),
                categoryId = categoryId,
                permissionOverwrites = channel.optJSONArray("permissionOverwrites")?.let { values ->
                    (0 until values.length()).mapNotNull { overwriteIndex ->
                        val overwrite = values.optJSONObject(overwriteIndex) ?: return@mapNotNull null
                        val roleId = overwrite.optString("roleId")
                        if (roleId.isBlank()) return@mapNotNull null
                        ChannelPermissionOverwriteSummary(
                            roleId = roleId,
                            allow = overwrite.optInt("allow"),
                            deny = overwrite.optInt("deny"),
                        )
                    }
                }.orEmpty(),
            )
        }
    }

    private fun parseSpaceRoles(space: JSONObject): List<SpaceRoleSummary> {
        val roles = space.optJSONArray("roles") ?: return emptyList()
        return (0 until roles.length()).mapNotNull { index ->
            val role = roles.optJSONObject(index) ?: return@mapNotNull null
            val id = role.optString("id")
            if (id.isBlank()) return@mapNotNull null
            SpaceRoleSummary(
                id = id,
                name = role.optString("name").ifBlank { "Role" },
                permissions = role.optInt("permissions"),
                position = role.optInt("position"),
            )
        }.sortedBy(SpaceRoleSummary::position)
    }

    private fun parseSpaceCategories(space: JSONObject): List<SpaceCategorySummary> {
        val categories = space.optJSONArray("categories") ?: return emptyList()
        return (0 until categories.length()).mapNotNull { index ->
            val category = categories.optJSONObject(index) ?: return@mapNotNull null
            val id = category.optString("id").ifBlank { category.optString("_id") }
            if (id.isBlank()) return@mapNotNull null
            val overwrites = category.optJSONArray("permissionOverwrites")?.let { values ->
                (0 until values.length()).mapNotNull { overwriteIndex ->
                    val overwrite = values.optJSONObject(overwriteIndex) ?: return@mapNotNull null
                    val roleId = overwrite.optString("roleId")
                    if (roleId.isBlank()) return@mapNotNull null
                    ChannelPermissionOverwriteSummary(
                        roleId = roleId,
                        allow = overwrite.optInt("allow"),
                        deny = overwrite.optInt("deny"),
                    )
                }
            }.orEmpty()
            SpaceCategorySummary(
                id = id,
                name = category.optString("name").ifBlank { "Category" },
                permissionOverwrites = overwrites,
            )
        }
    }

    private fun parseMembers(space: JSONObject): List<SpaceUser> {
        val members = space.optJSONArray("members") ?: return emptyList()
        return (0 until members.length()).mapNotNull { index ->
            members.optJSONObject(index)?.toSpaceUser()
        }
    }

    private fun parseSpaceSettings(space: JSONObject): SpaceSettingsSummary =
        SpaceSettingsSummary(
            name = space.optString("name").ifBlank { "Space" },
            description = space.optString("description"),
            iconUrl = space.optString("icon"),
            bannerUrl = space.optString("banner"),
            isPublic = space.optBoolean("isPublic"),
            verificationLevel = space.optString("verificationLevel").ifBlank { "none" },
            defaultNotifications = space.optString("defaultNotifications").ifBlank { "all" },
            explicitContentFilter = space.optString("explicitContentFilter").ifBlank { "disabled" },
            widgetEnabled = space.optBoolean("widgetEnabled"),
            widgetChannelId = space.optString("widgetChannelId"),
            shareHistoryWithNewMembers = space.optBoolean("shareHistoryWithNewMembers"),
            welcomeChannelId = space.optString("welcomeChannelId"),
            welcomeMessageTemplate = space.optString("welcomeMessageTemplate"),
            autoRoleId = space.optString("autoRoleId"),
            systemChannelId = space.optString("systemChannelId"),
            rulesChannelId = space.optString("rulesChannelId"),
        )

    private fun parseSpaceAssets(space: JSONObject): List<SpaceAssetSummary> =
        listOf("emojis", "stickers").flatMap { kind ->
            val assets = space.optJSONArray(kind) ?: return@flatMap emptyList()
            (0 until assets.length()).mapNotNull { index ->
                val asset = assets.optJSONObject(index) ?: return@mapNotNull null
                val id = asset.optString("id")
                val url = asset.optString("url")
                if (id.isBlank() || url.isBlank()) return@mapNotNull null
                SpaceAssetSummary(
                    id = id,
                    name = asset.optString("name", kind.removeSuffix("s")),
                    url = url,
                    kind = kind,
                    animated = asset.optBoolean("animated"),
                    associatedEmoji = asset.optString("associatedEmoji"),
                )
            }
        }

    private suspend fun shareEncryptedSpaceHistory(spaceId: String, space: JSONObject) {
        val sourceUserId = _state.value.user?.id
            ?: throw IllegalStateException("Sign in again before sharing Space history.")
        val sourcePrivateKey = privateKeyB64
            ?: throw IllegalStateException("Unlock your encryption key before sharing Space history.")
        val members = space.optJSONArray("members") ?: return
        val channels = space.optJSONArray("channels") ?: return
        val packets = mutableListOf<MessageKeyPacket>()

        suspend fun flushPackets(targetUserId: String) {
            if (packets.isEmpty()) return
            api.shareSpaceHistoryKeys(spaceId, targetUserId, packets.toList())
            packets.clear()
        }

        suspend fun shareRoomHistory(
            roomId: String,
            joinedAt: Long,
            targetUserId: String,
            targetPublicKey: String,
        ) {
            val dateFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            var before = dateFormat.format(Date(joinedAt))
            var hasMore = true
            while (hasMore) {
                val page = api.messages(roomId, before = before, limit = 100)
                for (message in page) {
                    val messageId = message.id?.takeIf { it.isNotBlank() } ?: continue
                    val timestamp = message.timestamp?.takeIf { it.isNotBlank() } ?: continue
                    if (message.senderId == "system" || parseTimestamp(timestamp) >= joinedAt) continue
                    val envelope = try {
                        JSONObject(message.content)
                    } catch (_: org.json.JSONException) {
                        continue
                    }
                    if (envelope.optInt("v") != 3) continue
                    val keys = envelope.optJSONObject("keys") ?: continue
                    if (!keys.has(sourceUserId) || keys.has(targetUserId)) continue
                    val wrappedKey = withContext(Dispatchers.Default) {
                        crypto.rewrapGroupMessageKeyForRecipient(
                            message.content,
                            sourcePrivateKey,
                            sourceUserId,
                            targetPublicKey,
                        )
                    } ?: continue
                    packets += MessageKeyPacket(messageId, wrappedKey)
                    if (packets.size == 100) flushPackets(targetUserId)
                }
                if (page.size < 100) {
                    hasMore = false
                } else {
                    val oldest = page.lastOrNull()?.timestamp?.let(::parseTimestamp)
                    val cursor = oldest?.minus(1)
                    if (cursor == null || cursor >= parseTimestamp(before)) {
                        hasMore = false
                    } else {
                        before = dateFormat.format(Date(cursor))
                    }
                }
            }
        }

        var skippedMembersWithoutKeys = 0
        for (index in 0 until members.length()) {
            val target = members.optJSONObject(index) ?: continue
            val targetUserId = target.optString("userId")
            val joinedAtText = target.optString("joinedAt")
            if (targetUserId.isBlank() || targetUserId == sourceUserId || joinedAtText.isBlank()) continue
            val joinedAt = parseTimestamp(joinedAtText)
            if (joinedAt <= 0L) continue
            val attemptKey = "$spaceId:$targetUserId:$joinedAt"
            if (attemptKey in historyShareAttempts || !historyShareInFlight.add(attemptKey)) continue
            try {
                val targetPublicKey = target.optString("publicKey")
                if (targetPublicKey.isBlank()) {
                    skippedMembersWithoutKeys += 1
                    continue
                }
                for (channelIndex in 0 until channels.length()) {
                    val channel = channels.optJSONObject(channelIndex) ?: continue
                    val channelId = channel.optString("id").ifBlank { channel.optString("_id") }
                    if (channelId.isBlank() || channel.optString("type").equals("voice", true)) continue
                    val channelRoom = "space:$spaceId:$channelId"
                    shareRoomHistory(channelRoom, joinedAt, targetUserId, targetPublicKey)
                    val threads = api.channelThreads(spaceId, channelId, includeArchived = true)
                    for (threadItem in threads) {
                        val thread = threadItem.toJsonObject()
                        val threadId = thread.optString("id").ifBlank { thread.optString("_id") }
                        if (threadId.isBlank()) continue
                        val privateThread = thread.optBoolean("private")
                        val threadMembers = thread.optJSONArray("memberIds")?.let { ids ->
                            (0 until ids.length()).mapNotNull { ids.optString(it).takeIf(String::isNotBlank) }.toSet()
                        }.orEmpty()
                        if (privateThread && thread.optString("createdBy") != targetUserId && targetUserId !in threadMembers) continue
                        shareRoomHistory("$channelRoom:$threadId", joinedAt, targetUserId, targetPublicKey)
                    }
                }
                flushPackets(targetUserId)
                historyShareAttempts.add(attemptKey)
            } finally {
                historyShareInFlight.remove(attemptKey)
            }
        }
        if (skippedMembersWithoutKeys > 0) {
            publishError(
                IllegalStateException(
                    "Encrypted history was not shared with $skippedMembersWithoutKeys member(s) who haven't set up an encryption key.",
                ),
            )
        }
    }

    private fun findAvatar(userId: String): String? {
        val snapshot = bootstrapSnapshot ?: return null
        val candidates = snapshot.friends + snapshot.onlineUsers + snapshot.activityUsers
        return candidates.asSequence()
            .map { it.toJsonObject() }
            .firstOrNull { it.optString("userId") == userId }
            ?.optString("avatar")
            ?.takeIf { it.isNotBlank() }
    }

    private fun parseTimestamp(timestamp: String?): Long {
        if (timestamp.isNullOrBlank()) return System.currentTimeMillis()
        timestamp.toLongOrNull()?.let { return it }
        return try {
            SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSX", Locale.US).parse(timestamp)?.time
                ?: System.currentTimeMillis()
        } catch (_: Exception) {
            System.currentTimeMillis()
        }
    }

    private fun publishError(error: Throwable) {
        if (error is CancellationException) throw error
        val message = errorMessage(error)
        _state.update { it.copy(error = message) }
    }

    private fun errorMessage(error: Throwable): String =
        when (error) {
            is SpaceApiException -> error.message ?: "Space request failed."
            else -> error.message?.takeIf { it.isNotBlank() } ?: "Something went wrong. Please try again."
        }

    override fun onCleared() {
        typingJob?.cancel()
        friendSearchJob?.cancel()
        closeMediaEngine()
        subscriptions.forEach { it.close() }
        subscriptions.clear()
        realtime?.close()
        realtime = null
        super.onCleared()
    }
}

private fun UserProfile.toSpaceUser(): SpaceUser =
    SpaceUser(
        id = userId,
        username = username,
        displayName = displayName,
        avatarUrl = avatar,
        status = status,
        publicKey = publicKey,
        bannerUrl = banner,
        bio = bio,
        email = email,
        hasCompletedOnboarding = hasCompletedOnboarding ?: true,
        customActivity = customActivity,
        pronouns = pronouns,
        themeGradientColor1 = themeGradientColor1 ?: "#251435",
        themeGradientColor2 = themeGradientColor2 ?: "#4b174f",
        themeGradientAngle = themeGradientAngle,
        note = if (noteText != null || noteEmoji != null || noteGif != null) {
            AccountNote(
                text = noteText.orEmpty(),
                emoji = noteEmoji,
                gif = noteGif,
                expiresAt = noteExpiresAt,
                duration = noteDuration ?: "1day",
                customDurationMinutes = noteCustomDurationMinutes,
                customEmojiName = noteCustomEmojiName,
                customEmojiUrl = noteCustomEmojiUrl,
                customEmojiJson = noteCustomEmojiJson,
                songName = noteSongName,
                songArtists = noteSongArtists,
            )
        } else null,
    )

private fun ApiObject.toUiSpace(): SpaceSummary {
    val json = toJsonObject()
    return SpaceSummary(
        id = json.optString("id").ifBlank { json.optString("_id") },
        name = json.optString("name").ifBlank { "Space" },
        iconUrl = json.optString("icon").takeIf { it.isNotBlank() },
        bannerUrl = json.optString("banner").takeIf { it.isNotBlank() },
        ownerId = json.optString("ownerId").takeIf { it.isNotBlank() },
        unreadCount = json.optInt("unreadCount"),
        mentionCount = json.optInt("mentionCount"),
    )
}

private fun ApiObject.toConversation(currentUserId: String, onlineIds: Set<String>): ConversationSummary? {
    val json = toJsonObject()
    val roomId = json.optString("roomId").ifBlank { json.optString("_id").ifBlank { json.optString("id") } }
    if (roomId.isBlank()) return null
    val groupMembers = json.optJSONArray("members")?.let { members ->
        val nicknames = json.optJSONObject("nicknames")
        (0 until members.length()).mapNotNull { index ->
            val member = members.optJSONObject(index) ?: return@mapNotNull null
            val userId = member.optString("userId")
            if (userId.isBlank()) return@mapNotNull null
            GroupMemberSummary(
                userId = userId,
                username = member.optString("username").ifBlank { userId },
                displayName = member.optString("displayName").takeIf(String::isNotBlank),
                role = member.optString("role").ifBlank { "Member" },
                nickname = nicknames?.optString(userId)?.takeIf(String::isNotBlank),
            )
        }
    }.orEmpty()
    val participants = json.optJSONArray("participants")
    val other = if (participants == null) null else
        (0 until participants.length()).mapNotNull { participants.optJSONObject(it) }
            .firstOrNull { it.optString("userId") != currentUserId && it.optString("id") != currentUserId }
    val title = json.optString("name").ifBlank {
        other?.optString("displayName")?.takeIf { it.isNotBlank() }
            ?: other?.optString("username")?.takeIf { it.isNotBlank() }
            ?: json.optString("title").ifBlank { "Conversation" }
    }
    val lastMessage = json.optJSONObject("lastMessage")
    val lastPreview = lastMessage?.optString("text")?.takeIf { it.isNotBlank() }
        ?: json.optString("lastMessageText").takeIf { it.isNotBlank() }
    val participantId = other?.optString("userId").orEmpty()
    return ConversationSummary(
        roomId = roomId,
        title = title,
        avatarUrl = other?.optString("avatar")?.takeIf { it.isNotBlank() },
        lastMessage = lastPreview ?: if (lastMessage != null) "Encrypted message" else null,
        unreadCount = json.optInt("unreadCount"),
        online = participantId in onlineIds,
        isGroup = json.has("members"),
        groupDescription = json.optString("description"),
        groupMembers = groupMembers,
        allowMemberAdds = json.optBoolean("allowMemberAdds"),
        allowMemberEditInfo = json.optBoolean("allowMemberEditInfo"),
    )
}

private fun ApiObject.toNotification(index: Int): NotificationSummary {
    val json = toJsonObject()
    val timeValue = json.optString("createdAt").ifBlank { json.optString("timestamp") }
    val time = timeValue.toLongOrNull() ?: try {
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSX", Locale.US).parse(timeValue)?.time
            ?: System.currentTimeMillis()
    } catch (_: Exception) {
        System.currentTimeMillis()
    }
    val sender = json.optString("senderName")
    val type = json.optString("type").replace('_', ' ').ifBlank { "Space notification" }
    val group = json.optString("groupName")
    return NotificationSummary(
        id = json.optString("id").ifBlank { json.optString("_id").ifBlank { "notification-$index" } },
        title = json.optString("title").ifBlank {
            if (sender.isNotBlank()) "$sender · $type" else type
        },
        body = json.optString("body").ifBlank {
            json.optString("message").ifBlank {
                group.ifBlank { if (json.optString("type") == "mention") "Mentioned you" else "New direct message" }
            }
        },
        timestamp = time,
        read = json.optBoolean("read") || json.optString("readAt").isNotBlank(),
        type = json.optString("type"),
        roomId = json.optString("roomId").takeIf { it.isNotBlank() },
        groupName = json.optString("groupName").takeIf { it.isNotBlank() },
    )
}

private fun ApiObject.toSpaceEvent(): SpaceEventSummary {
    val json = toJsonObject()
    val interestedUsers = json.optJSONArray("interestedUserIds")
    return SpaceEventSummary(
        id = json.optString("id").ifBlank { json.optString("_id") },
        name = json.optString("name"),
        description = json.optString("description"),
        location = json.optString("location"),
        startsAt = parseSpaceEventTimestamp(json.optString("scheduledStartAt")),
        endsAt = json.optString("scheduledEndAt")
            .takeIf(String::isNotBlank)
            ?.let(::parseSpaceEventTimestamp),
        createdBy = json.optString("createdBy"),
        interestedUserIds = interestedUsers?.let { values ->
            (0 until values.length()).mapNotNull { values.optString(it).takeIf(String::isNotBlank) }.toSet()
        }.orEmpty(),
    )
}

private fun parseSpaceEventTimestamp(value: String): Long {
    value.toLongOrNull()?.let { return it }
    return try {
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSX", Locale.US).parse(value)?.time
            ?: System.currentTimeMillis()
    } catch (_: Exception) {
        System.currentTimeMillis()
    }
}

private fun JSONObject.toSpaceUser(): SpaceUser {
    val id = optString("userId").ifBlank { optString("id").ifBlank { optString("_id") } }
    val noteJson = optJSONObject("note")
    return SpaceUser(
        id = id,
        username = optString("username").ifBlank { id.ifBlank { "Space user" } },
        displayName = optString("displayName").takeIf { it.isNotBlank() },
        avatarUrl = optString("avatar").takeIf { it.isNotBlank() },
        status = optString("status").ifBlank {
            optString("connection").ifBlank { if (optBoolean("online")) "active" else "offline" }
        },
        publicKey = optString("publicKey").takeIf { it.isNotBlank() },
        bannerUrl = optString("banner").takeIf { it.isNotBlank() },
        bio = optString("bio").takeIf { it.isNotBlank() },
        speaking = optBoolean("speaking"),
        muted = optBoolean("muted"),
        deafened = optBoolean("deafened"),
        cameraOn = optBoolean("camera"),
        roleIds = optJSONArray("roleIds")?.let { values ->
            (0 until values.length()).mapNotNull { values.optString(it).takeIf(String::isNotBlank) }.toSet()
        }.orEmpty(),
        nickname = optString("nickname").takeIf(String::isNotBlank),
        pronouns = optString("pronouns").takeIf(String::isNotBlank),
        themeGradientColor1 = optJSONObject("themeGradient")?.optString("color1")?.takeIf(String::isNotBlank)
            ?: "#251435",
        themeGradientColor2 = optJSONObject("themeGradient")?.optString("color2")?.takeIf(String::isNotBlank)
            ?: "#4b174f",
        themeGradientAngle = optJSONObject("themeGradient")?.optInt("angle", 135) ?: 135,
        note = noteJson?.let { note ->
            AccountNote(
                text = note.optString("text"),
                emoji = note.optString("emoji").takeIf(String::isNotBlank),
                gif = note.optString("gif").takeIf(String::isNotBlank),
                expiresAt = note.optString("expiresAt").takeIf(String::isNotBlank),
                duration = note.optString("duration").takeIf(String::isNotBlank) ?: "1day",
                customDurationMinutes = if (note.has("customDurationMinutes")) note.optInt("customDurationMinutes") else null,
                customEmojiName = note.optJSONObject("customEmoji")?.optString("name")?.takeIf(String::isNotBlank),
                customEmojiUrl = note.optJSONObject("customEmoji")?.optString("url")?.takeIf(String::isNotBlank),
                customEmojiJson = note.optJSONObject("customEmoji")?.toString(),
                songName = note.optJSONObject("song")?.optString("name")?.takeIf(String::isNotBlank),
                songArtists = note.optJSONObject("song")?.optJSONArray("artists")?.let { artists ->
                    (0 until artists.length()).mapNotNull { artists.optJSONObject(it)?.optString("name")?.takeIf(String::isNotBlank) }
                        .joinToString(", ")
                        .takeIf(String::isNotBlank)
                },
                reactions = note.optJSONArray("reactions")?.let { reactions ->
                    (0 until reactions.length()).mapNotNull { reactions.optJSONObject(it)?.toNoteReactionSummary() }
                }.orEmpty(),
                myReaction = note.optJSONObject("myReaction")?.toNoteReactionSummary(),
            )
        },
    )
}

private fun JSONObject.toNoteReactionSummary(): NoteReactionSummary {
    val customEmoji = optJSONObject("customEmoji")
    return NoteReactionSummary(
        userId = optString("userId"),
        username = optString("username"),
        displayName = optString("displayName").takeIf(String::isNotBlank),
        avatarUrl = optString("avatar").takeIf(String::isNotBlank),
        emoji = optString("emoji").takeIf(String::isNotBlank),
        customEmojiName = customEmoji?.optString("name")?.takeIf(String::isNotBlank),
        customEmojiUrl = customEmoji?.optString("url")?.takeIf(String::isNotBlank),
        customEmojiAnimated = customEmoji?.optBoolean("animated") ?: false,
    )
}

private fun JSONObject.toReaction(userId: String?): ReactionSummary {
    val users = optJSONArray("users") ?: JSONArray()
    val reacted = if (userId == null) false else
        (0 until users.length()).any { users.optString(it) == userId }
    return ReactionSummary(
        emoji = optString("emoji"),
        count = optInt("count", users.length()),
        reactedByMe = reacted,
    )
}

private fun JSONObject.toAttachment(): AttachmentSummary? {
    val url = optString("mediaUrl").ifBlank { optString("url") }
    if (url.isBlank()) return null
    val encryption = optJSONObject("mediaEncryption")
    return AttachmentSummary(
        url = url,
        mediaType = optString("mediaType").ifBlank { "application/octet-stream" },
        name = optString("fileName").ifBlank { optString("name") },
        mediaKeyB64 = encryption?.optString("key")?.takeIf { it.isNotBlank() },
        mediaIvB64 = encryption?.optString("iv")?.takeIf { it.isNotBlank() },
        waveform = optJSONArray("waveform").toIntSamples(),
        durationMs = optLong("durationMs").coerceAtLeast(0L),
    )
}

private fun JSONArray?.toIntSamples(): List<Int> =
    this?.let { values -> (0 until values.length()).map { values.optInt(it).coerceIn(0, 100) } }.orEmpty()
