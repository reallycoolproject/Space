package app.space.mobile.data.network

import org.json.JSONObject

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

sealed class SpaceApiException(message: String, cause: Throwable? = null) : Exception(message, cause) {
    data class Http(val status: Int, val serverMessage: String, val responseBody: String) :
        SpaceApiException("HTTP $status: $serverMessage")

    data class Transport(val detail: String, val original: Throwable) :
        SpaceApiException("Network request failed: $detail", original)

    data class InvalidResponse(val detail: String, val original: Throwable? = null) :
        SpaceApiException("Invalid API response: $detail", original)

    data class Rejected(val detail: String) : SpaceApiException(detail)
}
