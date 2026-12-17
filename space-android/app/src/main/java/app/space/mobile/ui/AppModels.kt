package app.space.mobile.ui

import org.webrtc.EglBase
import org.webrtc.VideoTrack
import app.space.mobile.data.network.SupportTicket

data class SpaceUser(
    val id: String,
    val username: String,
    val displayName: String?,
    val avatarUrl: String?,
    val status: String = "active",
    val publicKey: String? = null,
    val bannerUrl: String? = null,
    val bio: String? = null,
    val email: String? = null,
    val hasCompletedOnboarding: Boolean = true,
    val speaking: Boolean = false,
    val muted: Boolean = false,
    val deafened: Boolean = false,
    val cameraOn: Boolean = false,
    val roleIds: Set<String> = emptySet(),
    val nickname: String? = null,
    val customActivity: String? = null,
    val pronouns: String? = null,
    val themeGradientColor1: String = "#251435",
    val themeGradientColor2: String = "#4b174f",
    val themeGradientAngle: Int = 135,
    val note: AccountNote? = null,
)

data class AccountNote(
    val text: String = "",
    val emoji: String? = null,
    val gif: String? = null,
    val expiresAt: String? = null,
    val duration: String = "1day",
    val customDurationMinutes: Int? = null,
    val customEmojiName: String? = null,
    val customEmojiUrl: String? = null,
    val customEmojiJson: String? = null,
    val songName: String? = null,
    val songArtists: String? = null,
    val reactions: List<NoteReactionSummary> = emptyList(),
    val myReaction: NoteReactionSummary? = null,
)

data class NoteReactionSummary(
    val userId: String,
    val username: String,
    val displayName: String?,
    val avatarUrl: String?,
    val emoji: String?,
    val customEmojiName: String?,
    val customEmojiUrl: String?,
    val customEmojiAnimated: Boolean,
)

data class SpaceSummary(
    val id: String,
    val name: String,
    val iconUrl: String?,
    val ownerId: String? = null,
    val unreadCount: Int = 0,
    val mentionCount: Int = 0,
    val bannerUrl: String? = null,
)

data class SpaceSettingsSummary(
    val name: String,
    val description: String,
    val iconUrl: String = "",
    val bannerUrl: String = "",
    val isPublic: Boolean,
    val verificationLevel: String,
    val defaultNotifications: String,
    val explicitContentFilter: String,
    val widgetEnabled: Boolean,
    val widgetChannelId: String,
    val shareHistoryWithNewMembers: Boolean,
    val welcomeChannelId: String,
    val welcomeMessageTemplate: String,
    val autoRoleId: String,
    val systemChannelId: String,
    val rulesChannelId: String,
)

data class SpaceSettingsUpdate(
    val name: String? = null,
    val description: String? = null,
    val isPublic: Boolean? = null,
    val verificationLevel: String? = null,
    val defaultNotifications: String? = null,
    val explicitContentFilter: String? = null,
    val widgetEnabled: Boolean? = null,
    val widgetChannelId: String? = null,
    val shareHistoryWithNewMembers: Boolean? = null,
    val welcomeChannelId: String? = null,
    val welcomeMessageTemplate: String? = null,
    val autoRoleId: String? = null,
    val systemChannelId: String? = null,
    val rulesChannelId: String? = null,
)

data class PublicSpaceSummary(
    val id: String,
    val name: String,
    val description: String,
    val iconUrl: String?,
    val bannerUrl: String?,
    val category: String,
    val tags: List<String>,
    val memberCount: Int,
    val channelCount: Int,
)

data class ChannelSummary(
    val id: String,
    val name: String,
    val kind: String,
    val category: String = "Channels",
    val unreadCount: Int = 0,
    val mentions: Int = 0,
    val membersInVoice: List<SpaceUser> = emptyList(),
    val forumTags: List<String> = emptyList(),
    val topic: String = "",
    val categoryId: String = "",
    val permissionOverwrites: List<ChannelPermissionOverwriteSummary> = emptyList(),
)

data class ChannelPermissionOverwriteSummary(
    val roleId: String,
    val allow: Int,
    val deny: Int,
)

data class SpaceRoleSummary(
    val id: String,
    val name: String,
    val permissions: Int,
    val position: Int,
)

data class SpaceCategorySummary(
    val id: String,
    val name: String,
    val permissionOverwrites: List<ChannelPermissionOverwriteSummary> = emptyList(),
)

data class SpaceBanSummary(
    val userId: String,
    val username: String,
    val displayName: String?,
    val reason: String,
)

data class SpaceAuditSummary(
    val id: String,
    val actorName: String,
    val action: String,
    val targetId: String,
    val details: String,
    val createdAt: Long,
)

data class SpaceInviteSummary(
    val code: String,
    val creatorId: String,
    val channelId: String?,
    val uses: Int,
    val maxUses: Int?,
    val expiresAt: Long?,
)

data class SpaceWebhookSummary(
    val id: String,
    val name: String,
    val channelId: String,
    val createdAt: Long,
)

data class SpaceThreadSummary(
    val id: String,
    val title: String,
    val archived: Boolean,
    val locked: Boolean = false,
    val createdBy: String = "",
)

data class SpaceEventSummary(
    val id: String,
    val name: String,
    val description: String,
    val location: String,
    val startsAt: Long,
    val endsAt: Long?,
    val createdBy: String,
    val interestedUserIds: Set<String>,
)

data class SavedMessageSummary(
    val id: String,
    val messageId: String,
    val roomId: String,
    val kind: String,
    val preview: String,
    val senderName: String,
    val roomLabel: String,
    val createdAt: Long,
)

data class ReactionSummary(
    val emoji: String,
    val count: Int,
    val reactedByMe: Boolean,
)

data class CustomSpaceEmojiSummary(
    val id: String,
    val name: String,
    val url: String,
    val spaceId: String,
    val spaceName: String,
    val animated: Boolean = false,
)

data class SpaceAssetSummary(
    val id: String,
    val name: String,
    val url: String,
    val kind: String,
    val animated: Boolean = false,
    val associatedEmoji: String = "",
)

data class GifSummary(
    val title: String,
    val url: String,
    val preview: String,
)

data class AttachmentSummary(
    val url: String,
    val mediaType: String,
    val name: String = "",
    val mediaKeyB64: String? = null,
    val mediaIvB64: String? = null,
    val waveform: List<Int> = emptyList(),
    val durationMs: Long = 0L,
)

data class MessageSummary(
    val id: String,
    val senderId: String,
    val senderName: String,
    val senderAvatar: String?,
    val text: String,
    val timestamp: Long,
    val edited: Boolean = false,
    val decryptionError: Boolean = false,
    val replyTo: String? = null,
    val reactions: List<ReactionSummary> = emptyList(),
    val attachments: List<AttachmentSummary> = emptyList(),
    val isSystemMessage: Boolean = false,
)

data class ConversationSummary(
    val roomId: String,
    val title: String,
    val avatarUrl: String?,
    val lastMessage: String?,
    val unreadCount: Int = 0,
    val online: Boolean = false,
    val isGroup: Boolean = false,
    val groupDescription: String = "",
    val groupMembers: List<GroupMemberSummary> = emptyList(),
    val allowMemberAdds: Boolean = false,
    val allowMemberEditInfo: Boolean = false,
)

data class GroupMemberSummary(
    val userId: String,
    val username: String,
    val displayName: String?,
    val role: String,
    val nickname: String?,
)

data class MessageRequestSummary(
    val id: String,
    val senderId: String,
    val username: String,
    val content: String,
    val timestamp: Long,
    val decryptionError: Boolean = false,
)

data class NotificationSummary(
    val id: String,
    val title: String,
    val body: String,
    val timestamp: Long,
    val read: Boolean,
    val type: String = "",
    val roomId: String? = null,
    val groupName: String? = null,
)

enum class AppDestination { SPACES, MESSAGES, NOTIFICATIONS, YOU }

data class ActiveVoiceSummary(
    val id: String,
    val title: String,
    val startedAt: Long,
    val isCall: Boolean,
    val muted: Boolean = false,
    val deafened: Boolean = false,
    val cameraOn: Boolean = false,
    val audioOutput: String = "Speaker",
    val participants: List<SpaceUser> = emptyList(),
    val localVideo: RemoteVideoSummary? = null,
    val videoStreams: Map<String, RemoteVideoSummary> = emptyMap(),
)

data class RemoteVideoSummary(val track: VideoTrack, val eglContext: EglBase.Context)

data class IncomingCallSummary(
    val id: String,
    val caller: SpaceUser,
    val media: String,
)

data class SpaceUiState(
    val isLoading: Boolean = true,
    val isAuthenticated: Boolean = false,
    val authBusy: Boolean = false,
    val authError: String? = null,
    val onboardingError: String? = null,
    val onboardingBusy: Boolean = false,
    val needsKeyUnlock: Boolean = false,
    val isSignUp: Boolean = false,
    val serverUrl: String = "",
    val user: SpaceUser? = null,
    val destination: AppDestination = AppDestination.SPACES,
    val spaces: List<SpaceSummary> = emptyList(),
    val publicSpaces: List<PublicSpaceSummary> = emptyList(),
    val exploreLoading: Boolean = false,
    val exploreError: String? = null,
    val selectedSpaceId: String? = null,
    val spaceSettings: SpaceSettingsSummary? = null,
    val spaceAssets: List<SpaceAssetSummary> = emptyList(),
    val spacePermissions: Int = 0,
    val channels: List<ChannelSummary> = emptyList(),
    val spaceRoles: List<SpaceRoleSummary> = emptyList(),
    val spaceCategories: List<SpaceCategorySummary> = emptyList(),
    val spaceBans: List<SpaceBanSummary> = emptyList(),
    val spaceBansLoaded: Boolean = false,
    val spaceAuditLogs: List<SpaceAuditSummary> = emptyList(),
    val spaceInvites: List<SpaceInviteSummary> = emptyList(),
    val invitesPaused: Boolean = false,
    val spaceWebhooks: List<SpaceWebhookSummary> = emptyList(),
    val oneTimeMessagesAllowed: Boolean = true,
    val allowGroupAdds: Boolean = true,
    val groupAddExceptions: Set<String> = emptySet(),
    val passwordChangeBusy: Boolean = false,
    val passwordChangeMessage: String? = null,
    val recoveryBusy: Boolean = false,
    val recoveryError: String? = null,
    val recoveryMessage: String? = null,
    val recoveryKeyBusy: Boolean = false,
    val recoveryKeyToShow: String? = null,
    val accountDeletionBusy: Boolean = false,
    val supportTickets: List<SupportTicket> = emptyList(),
    val supportLoading: Boolean = false,
    val supportSubmitting: Boolean = false,
    val supportError: String? = null,
    val supportMessage: String? = null,
    val newlyCreatedInviteCode: String? = null,
    val newlyCreatedWebhookUrl: String? = null,
    val selectedChannelId: String? = null,
    val selectedThreadId: String? = null,
    val selectedThreadTitle: String? = null,
    val threads: List<SpaceThreadSummary> = emptyList(),
    val threadsLoading: Boolean = false,
    val spaceEvents: List<SpaceEventSummary> = emptyList(),
    val eventsLoading: Boolean = false,
    val selectedRoomId: String? = null,
    val messages: List<MessageSummary> = emptyList(),
    val favoriteGifs: Set<String> = emptySet(),
    val typingUsers: List<String> = emptyList(),
    val conversations: List<ConversationSummary> = emptyList(),
    val messageRequests: List<MessageRequestSummary> = emptyList(),
    val savedMessages: List<SavedMessageSummary> = emptyList(),
    val channelPinnedMessageIds: Set<String> = emptySet(),
    val translationMessageId: String? = null,
    val translationOriginal: String? = null,
    val translatedText: String? = null,
    val translationSourceLanguage: String? = null,
    val translationLoading: Boolean = false,
    val translationError: String? = null,
    val friends: List<SpaceUser> = emptyList(),
    val activityUsers: List<SpaceUser> = emptyList(),
    val activityLoading: Boolean = false,
    val pendingFriendRequests: List<SpaceUser> = emptyList(),
    val friendSearchResults: List<SpaceUser> = emptyList(),
    val sentFriendRequestIds: Set<String> = emptySet(),
    val notifications: List<NotificationSummary> = emptyList(),
    val customEmojis: List<CustomSpaceEmojiSummary> = emptyList(),
    val members: List<SpaceUser> = emptyList(),
    val blockedUsers: List<SpaceUser> = emptyList(),
    val socketConnected: Boolean = false,
    val activeVoice: ActiveVoiceSummary? = null,
    val incomingCall: IncomingCallSummary? = null,
    val themeId: String = "frutiger-metro",
    val textScale: Float = 1f,
    val replyTo: MessageSummary? = null,
    val pendingMessageDraft: String? = null,
    val isSending: Boolean = false,
    val error: String? = null,
    val cryptoReady: Boolean = false,
)
