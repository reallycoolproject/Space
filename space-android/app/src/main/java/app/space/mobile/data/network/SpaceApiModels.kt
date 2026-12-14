package app.space.mobile.data.network

import org.json.JSONObject
import java.io.InputStream

data class UserProfile(
    val userId: String,
    val username: String,
    val email: String?,
    val displayName: String?,
    val avatar: String?,
    val publicKey: String?,
    val encryptedPrivateKey: String?,
    val keySalt: String?,
    val hasCompletedOnboarding: Boolean?,
    val bio: String? = null,
    val banner: String? = null,
    val status: String = "active",
    val customActivity: String? = null,
    val friendNicknames: Map<String, String> = emptyMap(),
    val pronouns: String? = null,
    val themeGradientColor1: String? = null,
    val themeGradientColor2: String? = null,
    val themeGradientAngle: Int = 135,
    val noteText: String? = null,
    val noteEmoji: String? = null,
    val noteGif: String? = null,
    val noteExpiresAt: String? = null,
    val noteDuration: String? = null,
    val noteCustomDurationMinutes: Int? = null,
    val noteCustomEmojiName: String? = null,
    val noteCustomEmojiUrl: String? = null,
    val noteCustomEmojiJson: String? = null,
    val noteSongName: String? = null,
    val noteSongArtists: String? = null,
)

data class AuthenticationResult(val user: UserProfile)

data class ApiObject internal constructor(val json: String) {
    fun toJsonObject(): JSONObject = JSONObject(json)
}

data class SpaceSummary(
    val id: String,
    val name: String,
    val description: String?,
    val icon: String?,
    val ownerId: String?,
    val raw: ApiObject
)

data class ChatMessage(
    val id: String?,
    val roomId: String,
    val senderId: String?,
    val senderName: String?,
    val content: String,
    val timestamp: String?,
    val replyTo: String?,
    val reactions: List<ApiObject>?,
    val raw: ApiObject
)

data class BootstrapSnapshot(
    val me: UserProfile,
    val onlineUsers: List<ApiObject>,
    val friends: List<ApiObject>,
    val conversations: List<ApiObject>,
    val notifications: List<ApiObject>,
    val groups: List<ApiObject>,
    val spaces: List<ApiObject>,
    val pendingRequests: List<ApiObject>,
    val blockedUsers: List<ApiObject>,
    val messageRequests: List<ApiObject>,
    val starredMessages: List<ApiObject>,
    val activityUsers: List<ApiObject>,
    val availableAssets: ApiObject
)

data class EncryptedKeyBackup(
    val publicKey: String?,
    val encryptedPrivateKey: String?,
    val keySalt: String?,
    val recoveryEncryptedPrivateKey: String?,
    val recoveryKeySalt: String?
)

data class RecoveryResetChallenge(
    val resetToken: String,
    val encryptedPrivateKey: String,
    val keySalt: String,
    val publicKey: String,
)

data class UploadedFile(val url: String)

data class SupportTicketNote(
    val type: String,
    val content: String,
    val author: String,
    val timestamp: String,
    val mediaUrls: List<String>,
)

data class SupportTicket(
    val id: String,
    val subject: String,
    val description: String,
    val type: String,
    val category: String,
    val priority: String,
    val status: String,
    val claimedBy: String?,
    val mediaUrls: List<String>,
    val notes: List<SupportTicketNote>,
    val createdAt: String,
    val updatedAt: String,
    val inTrash: Boolean,
)

data class TicketUploadPart(
    val fileName: String,
    val contentType: String,
    val openStream: () -> InputStream?,
)

data class MessageKeyPacket(
    val messageId: String,
    val wrappedKey: String,
)

data class MessageTranslation(
    val translatedText: String,
    val detectedSourceLanguage: String?,
)

sealed class SpaceApiException(message: String, cause: Throwable? = null) : Exception(message, cause) {
    data class Http(val status: Int, val serverMessage: String, val responseBody: String) :
        SpaceApiException("HTTP $status: $serverMessage")

    data class Transport(val detail: String, val original: Throwable) :
        SpaceApiException("Network request failed: $detail", original)

    data class InvalidResponse(val detail: String, val original: Throwable? = null) :
        SpaceApiException("Invalid API response: $detail", original)

    data class Rejected(val detail: String) : SpaceApiException(detail)
}
