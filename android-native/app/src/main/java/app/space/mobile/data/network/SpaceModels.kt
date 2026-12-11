package app.space.mobile.data.network

import com.google.gson.JsonElement
import com.google.gson.annotations.SerializedName

data class ApiBasicResponse(
    val ok: Boolean = false,
    val message: String? = null
)

data class AuthResponse(
    val ok: Boolean = false,
    val token: String? = null,
    val refreshToken: String? = null,
    val user: UserDto? = null,
    val message: String? = null,
    val isPwned: Boolean = false,
    val breachCount: Int = 0
)

data class RefreshResponse(
    val ok: Boolean = false,
    val token: String? = null,
    val refreshToken: String? = null,
    val message: String? = null
)

data class KeyBackupResponse(
    val ok: Boolean = false,
    val publicKey: String? = null,
    val encryptedPrivateKey: String? = null,
    val keySalt: String? = null,
    val recoveryEncryptedPrivateKey: String? = null,
    val recoveryKeySalt: String? = null,
    val message: String? = null
)

data class CheckFieldResponse(
    val ok: Boolean = false,
    val available: Boolean? = null,
    val isPwned: Boolean = false,
    val breachCount: Int = 0,
    val message: String? = null
)

data class BadgeDto(
    val id: String = "",
    val name: String = "",
    val description: String? = null,
    val icon: String? = null,
    val memberNumber: Int? = null
)

data class NoteCustomEmojiDto(
    val name: String? = null,
    val url: String? = null,
    val animated: Boolean = false,
    val spaceId: String? = null,
    val spaceName: String? = null
)

data class NoteReactionDto(
    val userId: String = "",
    val username: String = "",
    val displayName: String? = null,
    val avatar: String? = null,
    val emoji: String? = null,
    val customEmoji: NoteCustomEmojiDto? = null,
    val createdAt: String? = null
)

data class UserNoteDto(
    val text: String? = null,
    val emoji: String? = null,
    val customEmoji: NoteCustomEmojiDto? = null,
    val gif: String? = null,
    val duration: String? = null,
    val customDurationMinutes: Int? = null,
    val createdAt: String? = null,
    val expiresAt: String? = null,
    val reactions: List<NoteReactionDto> = emptyList(),
    val myReaction: NoteReactionDto? = null
)

data class UserDto(
    @SerializedName("_id") val mongoId: String? = null,
    val userId: String = "",
    val username: String = "",
    val email: String? = null,
    val displayName: String? = null,
    val avatar: String? = null,
    val banner: String? = null,
    val bio: String? = null,
    val pronouns: String? = null,
    val status: String? = "active",
    val online: Boolean = false,
    val hasCompletedOnboarding: Boolean = false,
    val publicKey: String? = null,
    val encryptedPrivateKey: String? = null,
    val keySalt: String? = null,
    val customActivity: String? = null,
    val note: UserNoteDto? = null,
    val badges: List<BadgeDto>? = null,
    val memberNumber: Int? = null,
    val allowOneTimeMessages: Boolean? = true,
    val allowGroupAdds: Boolean? = true,
    val nicknames: List<NicknameDto>? = null,
    val oneTimeMessageAcceptedUsers: List<String>? = null
)

data class NicknameDto(
    val userId: String = "",
    val nickname: String = ""
)

data class ReactionDto(
    val emoji: String = "",
    val userId: String = "",
    val username: String = ""
)

data class MessageDto(
    @SerializedName("_id") val mongoId: String? = null,
    val id: String? = null,
    val roomId: String? = null,
    val senderId: String = "",
    val senderName: String = "",
    val content: String = "",
    val createdAt: String? = null,
    val timestamp: String? = null,
    val clientMsgId: String? = null,
    val replyTo: String? = null,
    val reactions: List<ReactionDto>? = null,
    val mentions: List<String>? = null,
    val edited: Boolean = false,
    val isSystemMessage: Boolean = false
) {
    val stableId: String get() = id ?: mongoId ?: "${senderId}_${createdAt ?: timestamp ?: System.currentTimeMillis()}"
}

data class ConversationDto(
    val roomId: String? = null,
    val otherUser: UserDto? = null,
    val user: UserDto? = null,
    val lastMessage: MessageDto? = null,
    val unreadCount: Int = 0,
    val updatedAt: String? = null
)

data class GroupDto(
    @SerializedName("_id") val id: String = "",
    val name: String = "",
    val icon: String? = null,
    val description: String? = null,
    val createdBy: String? = null,
    val members: List<UserDto>? = null,
    val updatedAt: String? = null
)

data class SpaceChannelDto(
    val id: String = "",
    val name: String = "",
    val type: String = "text",
    val topic: String? = null,
    val categoryId: String? = null,
    val slowmodeSeconds: Int? = 0
)

data class SpaceCategoryDto(
    val id: String = "",
    val name: String = "",
    val parentId: String? = null
)

data class SpaceRoleDto(
    val id: String = "",
    val name: String = "",
    val color: String? = null,
    val permissions: Long = 0L,
    val position: Int = 0
)

data class SpaceMemberDto(
    val userId: String = "",
    val username: String? = null,
    val displayName: String? = null,
    val avatar: String? = null,
    val nickname: String? = null,
    val status: String? = null,
    val publicKey: String? = null,
    val roleIds: List<String>? = null,
    val timeoutUntil: String? = null
)

data class SpaceDto(
    @SerializedName("_id") val id: String? = null,
    val spaceId: String? = null,
    val name: String = "",
    val description: String? = null,
    val icon: String? = null,
    val banner: String? = null,
    val category: String? = null,
    val isPublic: Boolean = false,
    val ownerId: String? = null,
    val memberCount: Int? = null,
    val members: List<JsonElement>? = null,
    val channels: List<SpaceChannelDto>? = null,
    val categories: List<SpaceCategoryDto>? = null,
    val roles: List<SpaceRoleDto>? = null
) {
    val stableId: String get() = id ?: spaceId ?: ""
}

data class NotificationDto(
    val id: String = "",
    val roomId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val groupName: String? = null,
    val type: String? = null,
    val messageId: String? = null,
    val createdAt: String? = null,
    val readAt: String? = null
)

data class MessageRequestDto(
    val id: String = "",
    val senderId: String = "",
    val senderUsername: String? = null,
    val senderName: String? = null,
    val content: String = "",
    val status: String? = null
)

data class BootstrapResponse(
    val ok: Boolean = false,
    val onlineUsers: List<UserDto>? = null,
    val friends: List<UserDto>? = null,
    val groups: List<GroupDto>? = null,
    val spaces: List<SpaceDto>? = null,
    val pendingRequests: List<UserDto>? = null,
    val messageRequests: List<MessageRequestDto>? = null,
    val activityUsers: List<UserDto>? = null,
    val blockedUsers: List<UserDto>? = null,
    val notifications: List<NotificationDto>? = null,
    val conversations: List<ConversationDto>? = null,
    val starredMessages: List<SavedMessageDto>? = null,
    val me: UserDto? = null
)

data class SavedMessageDto(
    val id: String = "",
    val messageId: String = "",
    val roomId: String = "",
    val kind: String = "",
    val preview: String? = null,
    val senderId: String? = null,
    val senderName: String? = null,
    val roomLabel: String? = null,
    val spaceId: String? = null,
    val channelId: String? = null,
    val threadId: String? = null,
    val messageCreatedAt: String? = null,
    val createdAt: String? = null,
)

data class SavedMessagesResponse(
    val ok: Boolean = false,
    val items: List<SavedMessageDto>? = null,
    val message: String? = null,
)

data class ChannelPinDto(
    val id: String = "",
    val messageId: String = "",
    val roomId: String = "",
    val spaceId: String? = null,
    val channelId: String? = null,
    val preview: String? = null,
    val senderId: String? = null,
    val senderName: String? = null,
    val pinnedByName: String? = null,
    val messageCreatedAt: String? = null,
    val pinnedAt: String? = null,
)

data class ChannelPinsResponse(
    val ok: Boolean = false,
    val pins: List<ChannelPinDto>? = null,
    val message: String? = null,
)

data class SpaceDetailResponse(
    val ok: Boolean = false,
    val space: SpaceDto? = null,
    val message: String? = null
)

data class MessagesResponse(
    val ok: Boolean = false,
    val messages: List<MessageDto>? = null,
    val message: String? = null
)

data class SendMessageResponse(
    val ok: Boolean = false,
    val data: MessageDto? = null,
    val message: MessageDto? = null,
    val error: String? = null
)

data class SearchUsersResponse(
    val ok: Boolean = false,
    val users: List<UserDto>? = null
)

data class PublicKeyResponse(
    val ok: Boolean = false,
    val publicKey: String? = null,
    val message: String? = null
)

data class ExploreSpacesResponse(
    val ok: Boolean = false,
    val spaces: List<SpaceDto>? = null
)

data class UploadResponse(
    val ok: Boolean = false,
    val url: String? = null,
    val fileUrl: String? = null,
    val filename: String? = null,
    val message: String? = null
)

data class LiveKitTokenResponse(
    val ok: Boolean = false,
    val token: String? = null,
    val message: String? = null
)

data class TicketsResponse(
    val ok: Boolean = false,
    val ticket: JsonElement? = null,
    val tickets: List<JsonElement>? = null,
    val message: String? = null
)
