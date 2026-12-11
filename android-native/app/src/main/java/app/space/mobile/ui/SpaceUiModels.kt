package app.space.mobile.ui

import app.space.mobile.data.network.MessageDto
import app.space.mobile.data.network.ReactionDto
import com.google.gson.Gson
import com.google.gson.JsonParser

data class SpaceFolderUi(
    val id: String,
    val name: String,
    val colorHex: Long,
    val spaceIds: List<String> = emptyList(),
    val collapsed: Boolean = false,
)

data class DecodedMessageContent(
    val text: String = "",
    val mediaUrl: String? = null,
    val mediaType: String? = null,
    val fileName: String? = null,
    val fileSize: Long? = null,
    val gifUrl: String? = null,
    val stickerUrl: String? = null,
    val isVoice: Boolean = false,
    val voiceDurationSec: Int? = null,
)

data class ChatMessageUi(
    val id: String,
    val roomId: String,
    val senderId: String,
    val senderName: String,
    val rawContent: String,
    val decoded: DecodedMessageContent,
    val createdAt: String?,
    val timestampMs: Long,
    val edited: Boolean = false,
    val replyTo: String? = null,
    val reactions: List<ReactionDto> = emptyList(),
    val mentions: List<String> = emptyList(),
    val isSystemMessage: Boolean = false,
)

sealed interface ActiveRoomTarget {
    data class DirectMessage(
        val roomId: String,
        val peerUserId: String,
        val peerName: String,
        val peerAvatar: String?,
        val peerStatus: String?,
        val peerPublicKey: String?,
    ) : ActiveRoomTarget

    data class GroupChat(
        val groupId: String,
        val name: String,
        val icon: String?,
    ) : ActiveRoomTarget

    data class SpaceChannel(
        val spaceId: String,
        val spaceName: String,
        val channelId: String,
        val channelName: String,
        val channelType: String,
        val slowmodeSeconds: Int = 0,
    ) : ActiveRoomTarget
}

enum class MainSheet {
    NONE,
    FRIENDS_HUB,
    NOTIFICATIONS,
    PROFILE_SETTINGS,
    SPACES_DISCOVERY,
    SUPPORT_TICKETS,
    NOTE_EDITOR,
    GROUP_CREATOR,
    SPACE_CREATOR,
    CREATE_CHANNEL,
    ONE_TIME_REQUEST,
    MESSAGE_ACTIONS,
    MEMBER_PROFILE,
    REPORT_USER,
    KEY_VAULT_SYNC,
    SAVED_MESSAGES,
}

object PayloadCodec {
    private val gson = Gson()

    fun decodePlaintext(plaintext: String): DecodedMessageContent {
        val trimmed = plaintext.trim()
        if (!trimmed.startsWith("{")) {
            return DecodedMessageContent(text = plaintext)
        }
        return runCatching {
            val obj = JsonParser.parseString(trimmed).asJsonObject
            val type = obj.get("type")?.asString
            val text = when {
                obj.has("text") && !obj.get("text").isJsonNull -> obj.get("text").asString
                obj.has("message") && !obj.get("message").isJsonNull -> obj.get("message").asString
                else -> ""
            }
            val mediaUrl = obj.get("mediaUrl")?.takeIf { !it.isJsonNull }?.asString
                ?: obj.get("fileUrl")?.takeIf { !it.isJsonNull }?.asString
                ?: obj.get("audioUrl")?.takeIf { !it.isJsonNull }?.asString
                ?: obj.get("url")?.takeIf { !it.isJsonNull }?.asString
            val mediaType = obj.get("mediaType")?.takeIf { !it.isJsonNull }?.asString
            val gifUrl = obj.get("gifUrl")?.takeIf { !it.isJsonNull }?.asString
                ?: obj.get("gif")?.takeIf { !it.isJsonNull }?.asString
            val stickerUrl = obj.get("stickerUrl")?.takeIf { !it.isJsonNull }?.asString
            val fileName = obj.get("fileName")?.takeIf { !it.isJsonNull }?.asString
            val fileSize = obj.get("fileSize")?.takeIf { !it.isJsonNull }?.asLong
            val isVoice = type == "voice" || mediaType?.startsWith("audio/") == true || obj.has("audioUrl")
            val voiceDuration = obj.get("duration")?.takeIf { !it.isJsonNull }?.asInt
            DecodedMessageContent(
                text = text,
                mediaUrl = mediaUrl,
                mediaType = mediaType,
                fileName = fileName,
                fileSize = fileSize,
                gifUrl = gifUrl,
                stickerUrl = stickerUrl,
                isVoice = isVoice,
                voiceDurationSec = voiceDuration,
            )
        }.getOrDefault(DecodedMessageContent(text = plaintext))
    }

    fun encodeTextPayload(
        text: String,
        mediaUrl: String? = null,
        mediaType: String? = null,
        fileName: String? = null,
        gifUrl: String? = null,
    ): String {
        val map = linkedMapOf<String, Any?>()
        if (text.isNotBlank()) map["text"] = text
        if (!gifUrl.isNullOrBlank()) {
            map["gifUrl"] = gifUrl
            map["type"] = "gif"
        }
        if (!mediaUrl.isNullOrBlank()) {
            map["mediaUrl"] = mediaUrl
            if (!mediaType.isNullOrBlank()) map["mediaType"] = mediaType
            if (!fileName.isNullOrBlank()) map["fileName"] = fileName
            if (mediaType?.startsWith("audio/") == true) map["type"] = "voice"
        }
        if (map.isEmpty()) map["text"] = text
        return gson.toJson(map)
    }

    fun parseTimestampMs(raw: String?): Long {
        if (raw.isNullOrBlank()) return System.currentTimeMillis()
        return runCatching { java.time.Instant.parse(raw).toEpochMilli() }
            .getOrElse { System.currentTimeMillis() }
    }

    fun previewLabel(dto: MessageDto?, decrypted: String?): String {
        val plain = decrypted ?: dto?.content ?: return "No messages yet"
        val decoded = decodePlaintext(plain)
        return when {
            decoded.text.isNotBlank() -> decoded.text
            !decoded.gifUrl.isNullOrBlank() -> "Sent a GIF"
            decoded.isVoice -> "Voice note"
            !decoded.mediaUrl.isNullOrBlank() -> decoded.fileName ?: "Attachment"
            else -> "Encrypted message"
        }
    }
}
