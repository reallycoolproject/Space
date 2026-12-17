package app.space.mobile.ui.screens

import android.content.Context
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GifBox
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Reply
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.VideoCall
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.io.File
import kotlin.math.abs
import kotlin.math.sin
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import app.space.mobile.ui.GifSummary
import app.space.mobile.ui.ConversationSummary
import app.space.mobile.ui.GroupMemberSummary
import app.space.mobile.ui.MessageSummary
import app.space.mobile.ui.ReactionSummary
import app.space.mobile.ui.SpaceUiState
import app.space.mobile.ui.SpaceThreadSummary
import app.space.mobile.ui.SpaceUser
import app.space.mobile.ui.components.EmojiPickerSheet
import app.space.mobile.ui.components.VoiceRecorderController
import app.space.mobile.ui.theme.AeroTile
import app.space.mobile.ui.theme.FrutigerActionButton as Button
import app.space.mobile.ui.theme.FrutigerIconButton
import app.space.mobile.ui.theme.SpacePalette
import app.space.mobile.ui.theme.mix

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ChatScreen(
    state: SpaceUiState,
    channelTitle: String,
    onOpenChannelDrawer: () -> Unit,
    onOpenMembers: () -> Unit,
    onStartCall: (String) -> Unit,
    onSend: (text: String, attachments: List<Uri>, gifUrl: String?) -> Unit,
    onSearchGifs: (String, (List<GifSummary>, String?) -> Unit) -> Unit,
    onToggleFavoriteGif: (String) -> Unit,
    onVoiceSend: (uri: Uri, durationMs: Long, waveform: List<Int>) -> Unit,
    onReply: (MessageSummary?) -> Unit,
    onReact: (MessageSummary, String) -> Unit,
    onEdit: (MessageSummary, String) -> Unit,
    onDelete: (MessageSummary) -> Unit,
    onTranslateMessage: (MessageSummary) -> Unit,
    onClearTranslation: () -> Unit,
    onForwardMessage: (MessageSummary, String, (Result<Unit>) -> Unit) -> Unit,
    onToggleSavedMessage: (MessageSummary) -> Unit,
    onToggleChannelPin: (MessageSummary) -> Unit,
    onOpenThread: (SpaceThreadSummary) -> Unit,
    onCloseThread: () -> Unit,
    onCreateThread: (MessageSummary) -> Unit,
    onCreateForumPost: (String, List<String>) -> Unit,
    onSetThreadArchived: (String, Boolean) -> Unit,
    onSetThreadLocked: (String, Boolean) -> Unit,
    onDeleteThread: (String) -> Unit,
    onRetryDecryption: () -> Unit,
    onTyping: (Boolean) -> Unit,
    onInviteGroupMembers: (String, List<String>) -> Unit,
    onUpdateGroupSettings: (String, String, String, Boolean?, Boolean?) -> Unit,
    onKickGroupMember: (String, String) -> Unit,
    onUpdateGroupRole: (String, String, String) -> Unit,
    onSetGroupNickname: (String, String, String) -> Unit,
    onLeaveGroup: (String) -> Unit,
    onClearPendingMessageDraft: () -> Unit,
    onBrowseSpaces: () -> Unit = {},
    onCloseConversation: () -> Unit = {},
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val settings = remember(context) { context.getSharedPreferences("space_settings_v2", Context.MODE_PRIVATE) }
    val compactMessages = remember { settings.getBoolean("compact_messages", false) }
    val autoPlayGifs = remember { settings.getBoolean("gif_autoplay", true) }
    val selectedChannel = state.channels.firstOrNull { it.id == state.selectedChannelId }
    val activeGroup = state.conversations.firstOrNull {
        it.roomId == state.selectedRoomId && it.isGroup
    }
    val canOpenThreads = state.selectedSpaceId != null &&
        selectedChannel != null &&
        state.selectedThreadId == null &&
        selectedChannel?.kind?.equals("voice", ignoreCase = true) != true
    val canStartThread = canOpenThreads &&
        selectedChannel?.kind?.equals("forum", ignoreCase = true) != true
    val listState = rememberLazyListState()
    var draft by remember(state.selectedRoomId) { mutableStateOf("") }
    var attachments by remember(state.selectedRoomId) { mutableStateOf<List<Uri>>(emptyList()) }
    var attachmentWarning by remember(state.selectedRoomId) { mutableStateOf<String?>(null) }
    var selectedForActions by remember { mutableStateOf<MessageSummary?>(null) }
    var translationPrompt by remember { mutableStateOf<MessageSummary?>(null) }
    var forwardMessage by remember { mutableStateOf<MessageSummary?>(null) }
    var forwardSearch by remember(forwardMessage?.id) { mutableStateOf("") }
    var forwardingUserId by remember { mutableStateOf<String?>(null) }
    var forwardError by remember { mutableStateOf<String?>(null) }
    var showThreadList by remember { mutableStateOf(false) }
    var pendingThreadDelete by remember { mutableStateOf<SpaceThreadSummary?>(null) }
    var showGroupManagement by remember { mutableStateOf(false) }
    var showHeaderMenu by remember { mutableStateOf(false) }
    var showForumPostDialog by remember { mutableStateOf(false) }
    var forumPostTitle by remember { mutableStateOf("") }
    var forumPostTags by remember { mutableStateOf(emptySet<String>()) }
    var reactionTarget by remember { mutableStateOf<MessageSummary?>(null) }
    var showEmojiPicker by remember { mutableStateOf(false) }
    var showGifPicker by remember { mutableStateOf(false) }
    var showDeleteConfirmation by remember { mutableStateOf<MessageSummary?>(null) }
    var messageBeingEdited by remember { mutableStateOf<MessageSummary?>(null) }
    var recording by remember { mutableStateOf(false) }
    var recordingDuration by remember { mutableLongStateOf(0L) }
    var pendingVoice by remember { mutableStateOf<Triple<Uri, Long, List<Int>>?>(null) }
    var waveformSamples by remember { mutableStateOf<List<Int>>(emptyList()) }
    var recorderError by remember { mutableStateOf<String?>(null) }
    val recorder = remember(context) { VoiceRecorderController(context) }
    val attachmentPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { picked ->
        val combined = (attachments + picked).distinct()
        if (combined.size > 5) {
            attachmentWarning = "A message can include up to five files."
        } else {
            attachments = combined
            attachmentWarning = null
        }
    }
    val microphonePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            runCatching { recorder.start() }
                .onSuccess { recording = true; recorderError = null; waveformSamples = emptyList() }
                .onFailure { recorderError = it.message ?: "Could not start recording." }
        } else {
            recorderError = "Microphone permission is required to record."
        }
    }

    DisposableEffect(recorder) {
        onDispose { recorder.cancel() }
    }
    LaunchedEffect(recording) {
        if (recording) {
            while (recording) {
                recordingDuration = recorder.elapsedDurationMs()
                waveformSamples = (waveformSamples + recorder.normalizedAmplitude()).takeLast(48)
                delay(100)
            }
        }
    }
    LaunchedEffect(state.messages.size, state.selectedRoomId) {
        if (state.messages.isNotEmpty()) listState.animateScrollToItem(state.messages.lastIndex)
    }
    LaunchedEffect(state.pendingMessageDraft, state.selectedRoomId) {
        state.pendingMessageDraft?.let { pending ->
            draft = pending
            onClearPendingMessageDraft()
        }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            SpacePalette.panel.mix(Color.White, if (SpacePalette.isLight) 0.35f else 0.05f),
                            SpacePalette.panel,
                            SpacePalette.panel.mix(Color.Black, 0.14f),
                        ),
                    ),
                )
                .drawWithContent {
                    drawContent()
                    drawLine(
                        color = SpacePalette.accent.copy(alpha = 0.30f),
                        start = Offset(0f, size.height - 1.dp.toPx()),
                        end = Offset(size.width, size.height - 1.dp.toPx()),
                        strokeWidth = 1.dp.toPx(),
                    )
                    drawLine(
                        color = Color.White.copy(alpha = if (SpacePalette.isLight) 0.5f else 0.07f),
                        start = Offset(0f, 1.dp.toPx()),
                        end = Offset(size.width, 1.dp.toPx()),
                        strokeWidth = 1.dp.toPx(),
                    )
                }
                .padding(start = 6.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val inThread = state.selectedThreadId != null
            val directMessage = state.selectedSpaceId == null && state.selectedRoomId != null
            FrutigerIconButton(
                icon = if (inThread || directMessage) Icons.Rounded.ArrowBack else Icons.Rounded.Menu,
                contentDescription = if (inThread) "Back to channel" else if (directMessage) "Back to messages" else "Channels",
                onClick = when {
                    inThread -> onCloseThread
                    directMessage -> onCloseConversation
                    else -> onOpenChannelDrawer
                },
                size = 40.dp,
                iconSize = 21.dp,
            )
            AeroTile(size = 30.dp, shape = RoundedCornerShape(9.dp)) {
                Icon(
                    when (selectedChannel?.kind?.lowercase()) {
                        "voice" -> Icons.Rounded.VolumeUp
                        "forum" -> Icons.Rounded.Forum
                        else -> Icons.Rounded.Tag
                    },
                    contentDescription = null,
                    tint = SpacePalette.accentBright,
                    modifier = Modifier.size(15.dp),
                )
            }
            Spacer(Modifier.width(8.dp))
            Column(
                modifier = Modifier.weight(1f).clickable(onClick = onOpenChannelDrawer).padding(vertical = 8.dp),
            ) {
                Text(channelTitle, color = SpacePalette.text, fontSize = 15.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    if (state.socketConnected) "Connected" else "Reconnecting…",
                    color = if (state.socketConnected) SpacePalette.success else SpacePalette.warning,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            FrutigerIconButton(
                icon = Icons.Rounded.Call,
                contentDescription = "Start call",
                onClick = { onStartCall("audio") },
                enabled = state.selectedRoomId != null,
                tint = SpacePalette.accentBright,
                size = 38.dp,
                iconSize = 19.dp,
            )
            FrutigerIconButton(
                icon = Icons.Rounded.VideoCall,
                contentDescription = "Start video call",
                onClick = { onStartCall("video") },
                enabled = state.selectedRoomId != null,
                tint = SpacePalette.accentBright,
                size = 38.dp,
                iconSize = 20.dp,
            )
            Box {
                FrutigerIconButton(
                    icon = Icons.Rounded.MoreVert,
                    contentDescription = "More actions",
                    onClick = { showHeaderMenu = true },
                    size = 38.dp,
                    iconSize = 20.dp,
                )
                DropdownMenu(
                    expanded = showHeaderMenu,
                    onDismissRequest = { showHeaderMenu = false },
                    containerColor = SpacePalette.panel,
                ) {
                    DropdownMenuItem(
                        text = { Text("Members", color = SpacePalette.text, fontSize = 13.sp) },
                        leadingIcon = { Icon(Icons.Rounded.Groups, null, tint = SpacePalette.secondary, modifier = Modifier.size(18.dp)) },
                        onClick = { showHeaderMenu = false; onOpenMembers() },
                    )
                    if (canOpenThreads) {
                        DropdownMenuItem(
                            text = { Text("Threads", color = SpacePalette.text, fontSize = 13.sp) },
                            leadingIcon = { Icon(Icons.Rounded.Forum, null, tint = SpacePalette.secondary, modifier = Modifier.size(18.dp)) },
                            onClick = { showHeaderMenu = false; showThreadList = true },
                        )
                    }
                    if (selectedChannel?.kind?.equals("forum", ignoreCase = true) == true) {
                        DropdownMenuItem(
                            text = { Text("New forum post", color = SpacePalette.text, fontSize = 13.sp) },
                            leadingIcon = { Icon(Icons.Rounded.Add, null, tint = SpacePalette.accentBright, modifier = Modifier.size(18.dp)) },
                            onClick = {
                                showHeaderMenu = false
                                forumPostTitle = ""
                                forumPostTags = emptySet()
                                showForumPostDialog = true
                            },
                        )
                    }
                    if (activeGroup != null) {
                        DropdownMenuItem(
                            text = { Text("Group settings", color = SpacePalette.text, fontSize = 13.sp) },
                            leadingIcon = { Icon(Icons.Rounded.MoreHoriz, null, tint = SpacePalette.secondary, modifier = Modifier.size(18.dp)) },
                            onClick = { showHeaderMenu = false; showGroupManagement = true },
                        )
                    }
                    if (state.selectedSpaceId != null) {
                        DropdownMenuItem(
                            text = { Text("Switch Space", color = SpacePalette.text, fontSize = 13.sp) },
                            leadingIcon = { Icon(Icons.Rounded.Home, null, tint = SpacePalette.secondary, modifier = Modifier.size(18.dp)) },
                            onClick = { showHeaderMenu = false; onBrowseSpaces() },
                        )
                    }
                }
            }
        }
        if (state.selectedRoomId.isNullOrBlank()) {
            EmptyChat(onOpenChannelDrawer)
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                state = listState,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(if (compactMessages) 0.dp else 3.dp),
            ) {
                itemsIndexed(state.messages, key = { _, message -> message.id }) { index, message ->
                    val previous = state.messages.getOrNull(index - 1)
                    val isNewDay = previous == null || !sameDay(previous.timestamp, message.timestamp)
                    if (isNewDay) DateDivider(message.timestamp)
                    MessageItem(
                        message = message,
                        customEmojis = state.customEmojis,
                        ownMessage = message.senderId == state.user?.id,
                        grouped = previous?.senderId == message.senderId && !isNewDay,
                        onLongPress = { selectedForActions = message },
                        onReply = { onReply(message) },
                        onReact = { emoji -> onReact(message, emoji) },
                        onAddReaction = {
                            reactionTarget = message
                            showEmojiPicker = true
                        },
                        onRetry = onRetryDecryption,
                        autoPlayGifs = autoPlayGifs,
                    )
                }
            }
        }
        state.replyTo?.let { reply ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(SpacePalette.surfaceHover, SpacePalette.panel),
                        ),
                    )
                    .drawWithContent {
                        drawContent()
                        drawLine(
                            color = SpacePalette.accent,
                            start = Offset(0f, 0f),
                            end = Offset(0f, size.height),
                            strokeWidth = 3.dp.toPx(),
                        )
                    }
                    .padding(start = 14.dp, end = 6.dp, top = 7.dp, bottom = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Reply, null, tint = SpacePalette.accentBright, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Replying to ${reply.senderName}", color = SpacePalette.accentBright, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Text(reply.text, color = SpacePalette.secondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton(onClick = { onReply(null) }) {
                    Icon(Icons.Rounded.Close, "Cancel reply", tint = SpacePalette.secondary, modifier = Modifier.size(17.dp))
                }
            }
        }
        if (recording || pendingVoice != null) {
            VoiceRecordingBar(
                recording = recording,
                durationMs = if (recording) recordingDuration else pendingVoice?.second ?: 0L,
                waveform = waveformSamples,
                previewUrl = pendingVoice?.first?.toString(),
                error = recorderError,
                onCancel = {
                    recorder.cancel()
                    recording = false
                    pendingVoice?.first?.path?.let { java.io.File(it).delete() }
                    pendingVoice = null
                    recorderError = null
                    waveformSamples = emptyList()
                },
                onStop = {
                    runCatching { recorder.finish() }
                        .onSuccess { pendingVoice = Triple(it.first, it.second, waveformSamples); recording = false }
                        .onFailure { recording = false; recorderError = it.message ?: "Could not save recording." }
                },
                onSend = {
                    pendingVoice?.let { onVoiceSend(it.first, it.second, it.third) }
                    pendingVoice = null
                    waveformSamples = emptyList()
                },
            )
        } else {
            if (state.typingUsers.isNotEmpty()) {
                Text(
                    "${state.typingUsers.take(2).joinToString()} ${if (state.typingUsers.size == 1) "is" else "are"} typing…",
                    color = SpacePalette.secondary,
                    fontSize = 10.sp,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            Composer(
                draft = draft,
                attachments = attachments,
                attachmentWarning = attachmentWarning,
                isSending = state.isSending,
                editing = messageBeingEdited != null,
                onDraftChange = {
                    draft = it
                    onTyping(it.isNotBlank())
                },
                onAttach = { attachmentPicker.launch(arrayOf("*/*")) },
                onRemoveAttachment = { uri ->
                    attachments = attachments - uri
                    attachmentWarning = null
                },
                onEmoji = { showEmojiPicker = true },
                onGif = { showGifPicker = true },
                onVoice = {
                    microphonePermission.launch(android.Manifest.permission.RECORD_AUDIO)
                },
                onSend = {
                    val edit = messageBeingEdited
                    if (edit != null) {
                        onEdit(edit, draft)
                        messageBeingEdited = null
                    } else if (draft.isNotBlank() || attachments.isNotEmpty()) {
                        onSend(draft.trim(), attachments, null)
                    }
                    draft = ""
                    attachments = emptyList()
                    attachmentWarning = null
                    onTyping(false)
                },
                onCancelEdit = {
                    messageBeingEdited = null
                    draft = ""
                },
            )
        }
    }

    selectedForActions?.let { message ->
        ModalBottomSheet(
            onDismissRequest = { selectedForActions = null },
            containerColor = SpacePalette.panel,
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 4.dp)) {
                Text("Message actions", color = SpacePalette.text, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                ActionRow("React", "＋") {
                    reactionTarget = message
                    showEmojiPicker = true
                    selectedForActions = null
                }
                ActionRow("Reply", "↩") { onReply(message); selectedForActions = null }
                ActionRow("Copy", "▢") {
                    clipboard.setText(AnnotatedString(message.text))
                    selectedForActions = null
                }
                if (message.text.isNotBlank()) {
                    ActionRow("Translate message", "文") {
                        translationPrompt = message
                        selectedForActions = null
                    }
                }
                if (!message.decryptionError && (message.text.isNotBlank() || message.attachments.isNotEmpty())) {
                    ActionRow("Forward message", "➦") {
                        forwardMessage = message
                        forwardError = null
                        selectedForActions = null
                    }
                }
                if (message.senderId == state.user?.id) {
                    ActionRow("Edit", "✎") {
                        messageBeingEdited = message
                        draft = message.text
                        selectedForActions = null
                    }
                    ActionRow("Delete", "⌫", SpacePalette.danger) {
                        showDeleteConfirmation = message
                        selectedForActions = null
                    }
                }
                if (canStartThread) {
                    ActionRow("Start thread", "↳") {
                        onCreateThread(message)
                        selectedForActions = null
                    }
                }
                val isSaved = state.savedMessages.any { it.messageId == message.id && it.kind == "star" }
                ActionRow(if (isSaved) "Remove from Saved" else "Save message", "☆") {
                    onToggleSavedMessage(message)
                    selectedForActions = null
                }
                if (state.selectedSpaceId != null && (state.spacePermissions and (1 shl 7)) != 0) {
                    val isPinned = message.id in state.channelPinnedMessageIds
                    ActionRow(if (isPinned) "Unpin from channel" else "Pin in channel", "⌖") {
                        onToggleChannelPin(message)
                        selectedForActions = null
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }
    translationPrompt?.let { message ->
        AlertDialog(
            onDismissRequest = { translationPrompt = null },
            title = { Text("Translate message?") },
            text = {
                Text(
                    "Translation sends the decrypted message text to the Space server and third-party translation services. Continue only if you’re comfortable sharing this message.",
                    color = SpacePalette.secondary,
                    fontSize = 13.sp,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        translationPrompt = null
                        onTranslateMessage(message)
                    },
                ) { Text("Translate") }
            },
            dismissButton = { TextButton(onClick = { translationPrompt = null }) { Text("Cancel") } },
            containerColor = SpacePalette.panel,
        )
    }
    if (translationPrompt == null && state.translationMessageId != null) {
        AlertDialog(
            onDismissRequest = onClearTranslation,
            title = { Text("Message translation") },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (state.translationLoading) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = SpacePalette.accent)
                            Text("Translating…", color = SpacePalette.secondary)
                        }
                    }
                    state.translationError?.let { error ->
                        Text(error, color = SpacePalette.danger, fontSize = 13.sp)
                    }
                    state.translatedText?.let { translated ->
                        state.translationSourceLanguage?.let { language ->
                            Text("Detected language: $language", color = SpacePalette.secondary, fontSize = 11.sp)
                        }
                        Text(translated, color = SpacePalette.text, fontSize = 14.sp)
                    }
                }
            },
            confirmButton = { TextButton(onClick = onClearTranslation) { Text("Done") } },
            containerColor = SpacePalette.panel,
        )
    }
    forwardMessage?.let { message ->
        ModalBottomSheet(
            onDismissRequest = {
                if (forwardingUserId == null) {
                    forwardMessage = null
                    forwardError = null
                }
            },
            containerColor = SpacePalette.panel,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Forward message", color = SpacePalette.text, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                OutlinedTextField(
                    value = forwardSearch,
                    onValueChange = { forwardSearch = it },
                    label = { Text("Search friends") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                forwardError?.let { Text(it, color = SpacePalette.danger, fontSize = 12.sp) }
                val matchingFriends = state.friends.filter { friend ->
                    friend.id != state.user?.id &&
                        (friend.username.contains(forwardSearch, ignoreCase = true) ||
                            friend.displayName.orEmpty().contains(forwardSearch, ignoreCase = true))
                }
                if (matchingFriends.isEmpty()) {
                    Text("No matching friends.", color = SpacePalette.secondary, fontSize = 13.sp)
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                        items(matchingFriends, key = { it.id }) { friend ->
                            Row(
                                modifier = Modifier.fillMaxWidth().clickable(enabled = forwardingUserId == null) {
                                    forwardingUserId = friend.id
                                    forwardError = null
                                    onForwardMessage(message, friend.id) { result ->
                                        result.onSuccess {
                                            forwardMessage = null
                                            forwardError = null
                                        }.onFailure { error ->
                                            forwardError = error.message ?: "Could not forward this message."
                                        }
                                        forwardingUserId = null
                                    }
                                }.padding(vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(friend.displayName ?: friend.username, color = SpacePalette.text, fontSize = 13.sp)
                                    Text("@${friend.username}", color = SpacePalette.secondary, fontSize = 11.sp)
                                }
                                if (forwardingUserId == friend.id) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = SpacePalette.accent)
                                } else {
                                    Text("Send", color = SpacePalette.accentBright, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
    if (showThreadList) {
        ModalBottomSheet(
            onDismissRequest = { showThreadList = false },
            containerColor = SpacePalette.panel,
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 4.dp)) {
                Text("Channel threads", color = SpacePalette.text, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Spacer(Modifier.height(8.dp))
                if (state.threadsLoading) {
                    CircularProgressIndicator(color = SpacePalette.accent, modifier = Modifier.size(24.dp))
                } else {
                    if (state.threads.isEmpty()) {
                        Text("No threads", color = SpacePalette.secondary, fontSize = 13.sp)
                    }
                    state.threads.forEach { thread ->
                        Column(Modifier.fillMaxWidth()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(
                                    Modifier.weight(1f).clickable {
                                        if (!thread.archived) {
                                            onOpenThread(thread)
                                            showThreadList = false
                                        }
                                    }.padding(vertical = 8.dp),
                                ) {
                                    Text(thread.title, color = if (thread.archived) SpacePalette.secondary else SpacePalette.text, fontSize = 14.sp)
                                    Text(
                                        when {
                                            thread.archived -> "Archived"
                                            thread.locked -> "Locked"
                                            else -> "Active"
                                        },
                                        color = SpacePalette.secondary,
                                        fontSize = 10.sp,
                                    )
                                }
                                val canManageThreads = (state.spacePermissions and (1 shl 23)) != 0
                                if (canManageThreads || thread.createdBy == state.user?.id) {
                                    TextButton(onClick = { onSetThreadArchived(thread.id, !thread.archived) }) {
                                        Text(if (thread.archived) "Restore" else "Archive", color = SpacePalette.accentBright, fontSize = 11.sp)
                                    }
                                }
                                if (canManageThreads) {
                                    TextButton(onClick = { onSetThreadLocked(thread.id, !thread.locked) }) {
                                        Text(if (thread.locked) "Unlock" else "Lock", color = SpacePalette.warning, fontSize = 11.sp)
                                    }
                                    TextButton(onClick = { pendingThreadDelete = thread }) {
                                        Text("Delete", color = SpacePalette.danger, fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }
    if (showGroupManagement && activeGroup != null) {
        GroupManagementSheet(
            group = activeGroup,
            friends = state.friends,
            currentUserId = state.user?.id,
            onDismiss = { showGroupManagement = false },
            onInvite = onInviteGroupMembers,
            onSave = onUpdateGroupSettings,
            onKick = onKickGroupMember,
            onRole = onUpdateGroupRole,
            onNickname = onSetGroupNickname,
            onLeave = {
                onLeaveGroup(activeGroup.roomId)
                showGroupManagement = false
            },
        )
    }
    val forumChannel = selectedChannel?.takeIf { it.kind.equals("forum", ignoreCase = true) }
    if (showForumPostDialog && forumChannel != null) {
        AlertDialog(
            onDismissRequest = { showForumPostDialog = false },
            title = { Text("New forum post") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = forumPostTitle,
                        onValueChange = { if (it.length <= 100) forumPostTitle = it },
                        label = { Text("Post title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (forumChannel.forumTags.isNotEmpty()) {
                        Text("Tags (up to 5)", color = SpacePalette.secondary, fontSize = 12.sp)
                        forumChannel.forumTags.forEach { tag ->
                            val checked = tag in forumPostTags
                            Row(
                                Modifier.fillMaxWidth().clickable {
                                    forumPostTags = if (checked) forumPostTags - tag
                                    else if (forumPostTags.size < 5) forumPostTags + tag else forumPostTags
                                },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { selected ->
                                        forumPostTags = if (selected && forumPostTags.size < 5) {
                                            forumPostTags + tag
                                        } else forumPostTags - tag
                                    },
                                )
                                Text(tag, color = SpacePalette.text, fontSize = 13.sp)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = forumPostTitle.isNotBlank(),
                    onClick = {
                        onCreateForumPost(forumPostTitle.trim(), forumPostTags.toList())
                        showForumPostDialog = false
                    },
                ) { Text("Create post") }
            },
            dismissButton = { TextButton(onClick = { showForumPostDialog = false }) { Text("Cancel") } },
            containerColor = SpacePalette.panel,
        )
    }
    pendingThreadDelete?.let { thread ->
        AlertDialog(
            onDismissRequest = { pendingThreadDelete = null },
            title = { Text("Delete thread?") },
            text = { Text("This permanently removes the thread and its history.") },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteThread(thread.id)
                    pendingThreadDelete = null
                }) { Text("Delete", color = SpacePalette.danger) }
            },
            dismissButton = { TextButton(onClick = { pendingThreadDelete = null }) { Text("Cancel") } },
            containerColor = SpacePalette.panel,
        )
    }
    showEmojiPicker.let { visible ->
        if (visible) {
            EmojiPickerSheet(
                customEmojis = state.customEmojis,
                onDismiss = { showEmojiPicker = false },
                onEmojiSelected = { emoji ->
                    val target = reactionTarget
                    if (target != null) onReact(target, emoji) else draft += emoji
                    reactionTarget = null
                },
            )
        }
    }
    if (showGifPicker) {
        GifPickerSheet(
            onSearch = onSearchGifs,
            favoriteGifUrls = state.favoriteGifs,
            onToggleFavorite = onToggleFavoriteGif,
            onDismiss = { showGifPicker = false },
            onSelect = { gif ->
                onSend("", emptyList(), gif)
                showGifPicker = false
            },
        )
    }
    showDeleteConfirmation?.let { message ->
        AlertDialog(
            onDismissRequest = { showDeleteConfirmation = null },
            title = { Text("Delete message?") },
            text = { Text("This message will be removed for everyone in this conversation.") },
            confirmButton = {
                TextButton(onClick = {
                    onDelete(message)
                    showDeleteConfirmation = null
                }) { Text("Delete", color = SpacePalette.danger) }
            },
            dismissButton = { TextButton(onClick = { showDeleteConfirmation = null }) { Text("Cancel") } },
            containerColor = SpacePalette.panel,
        )
    }
}

@Composable
private fun EmptyChat(onOpenChannels: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().clickable(onClick = onOpenChannels).padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        AeroTile(size = 64.dp, shape = RoundedCornerShape(20.dp)) {
            Icon(Icons.Rounded.Tag, null, tint = SpacePalette.accentBright, modifier = Modifier.size(28.dp))
        }
        Spacer(Modifier.height(14.dp))
        Text("Choose a channel", color = SpacePalette.text, fontWeight = FontWeight.Black, fontSize = 18.sp)
        Spacer(Modifier.height(3.dp))
        Text("Open your Space list to jump into a conversation.", color = SpacePalette.secondary, fontSize = 12.sp)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GroupManagementSheet(
    group: ConversationSummary,
    friends: List<app.space.mobile.ui.SpaceUser>,
    currentUserId: String?,
    onDismiss: () -> Unit,
    onInvite: (String, List<String>) -> Unit,
    onSave: (String, String, String, Boolean?, Boolean?) -> Unit,
    onKick: (String, String) -> Unit,
    onRole: (String, String, String) -> Unit,
    onNickname: (String, String, String) -> Unit,
    onLeave: () -> Unit,
) {
    val currentMember = group.groupMembers.firstOrNull { it.userId == currentUserId }
    val isOwner = currentMember?.role == "Owner"
    var name by remember(group.roomId) { mutableStateOf(group.title) }
    var description by remember(group.roomId) { mutableStateOf(group.groupDescription) }
    var allowMemberAdds by remember(group.roomId) { mutableStateOf(group.allowMemberAdds) }
    var allowMemberEditInfo by remember(group.roomId) { mutableStateOf(group.allowMemberEditInfo) }
    var selectedInvites by remember(group.roomId) { mutableStateOf(emptySet<String>()) }
    var nicknameDrafts by remember(group.roomId) {
        mutableStateOf(group.groupMembers.associate { it.userId to (it.nickname ?: "") })
    }
    var kickTarget by remember { mutableStateOf<GroupMemberSummary?>(null) }
    var transferTarget by remember { mutableStateOf<GroupMemberSummary?>(null) }
    var confirmLeave by remember { mutableStateOf(false) }
    val availableFriends = friends.filterNot { friend ->
        group.groupMembers.any { it.userId == friend.id }
    }
    val canInvite = currentMember != null && (currentMember.role != "Member" || group.allowMemberAdds)
    val remainingSlots = (10 - group.groupMembers.size).coerceAtLeast(0)

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = SpacePalette.panel) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Group settings", color = SpacePalette.text, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            OutlinedTextField(
                value = name,
                onValueChange = { if (it.length <= 100) name = it },
                label = { Text("Group name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = description,
                onValueChange = { if (it.length <= 500) description = it },
                label = { Text("Description") },
                modifier = Modifier.fillMaxWidth(),
            )
            if (isOwner) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = allowMemberAdds, onCheckedChange = { allowMemberAdds = it })
                    Text("Members can invite friends", color = SpacePalette.text, fontSize = 13.sp)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = allowMemberEditInfo, onCheckedChange = { allowMemberEditInfo = it })
                    Text("Members can edit group details", color = SpacePalette.text, fontSize = 13.sp)
                }
            }
            val canEditDetails = isOwner || currentMember?.role == "Admin" || group.allowMemberEditInfo
            if (canEditDetails && (name != group.title || description != group.groupDescription ||
                    (isOwner && (allowMemberAdds != group.allowMemberAdds || allowMemberEditInfo != group.allowMemberEditInfo)))) {
                Button(
                    onClick = {
                        onSave(
                            group.roomId,
                            name.trim(),
                            description.trim(),
                            if (isOwner) allowMemberAdds else null,
                            if (isOwner) allowMemberEditInfo else null,
                        )
                    },
                    enabled = name.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = SpacePalette.accent),
                ) {
                    Text("Save group details")
                }
            }

            Text("Members · ${group.groupMembers.size}/10", color = SpacePalette.text, fontWeight = FontWeight.SemiBold)
            group.groupMembers.forEach { member ->
                val canKick = currentMember?.role == "Owner" && member.userId != currentUserId ||
                    currentMember?.role == "Admin" && member.role == "Member"
                Column(
                    Modifier.fillMaxWidth().background(SpacePalette.surface, RoundedCornerShape(12.dp)).padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                member.nickname?.takeIf(String::isNotBlank)
                                    ?: member.displayName?.takeIf(String::isNotBlank)
                                    ?: member.username,
                                color = SpacePalette.text,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                            )
                            Text("${member.username} · ${member.role}", color = SpacePalette.secondary, fontSize = 11.sp)
                        }
                        if (isOwner && member.userId != currentUserId && member.role != "Owner") {
                            TextButton(onClick = {
                                onRole(group.roomId, member.userId, if (member.role == "Admin") "Member" else "Admin")
                            }) {
                                Text(if (member.role == "Admin") "Demote" else "Make admin", color = SpacePalette.accentBright, fontSize = 11.sp)
                            }
                            TextButton(onClick = { transferTarget = member }) {
                                Text("Transfer", color = SpacePalette.warning, fontSize = 11.sp)
                            }
                        }
                        if (canKick) {
                            TextButton(onClick = { kickTarget = member }) {
                                Text("Remove", color = SpacePalette.danger, fontSize = 11.sp)
                            }
                        }
                    }
                    val canEditNickname = isOwner || currentMember?.role == "Admin" || member.userId == currentUserId
                    if (canEditNickname) {
                        val nicknameValue = nicknameDrafts[member.userId].orEmpty()
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = nicknameValue,
                                onValueChange = { value ->
                                    nicknameDrafts = nicknameDrafts + (member.userId to value.take(32))
                                },
                                modifier = Modifier.weight(1f),
                                label = { Text("Nickname") },
                                singleLine = true,
                            )
                            if (nicknameValue != (member.nickname ?: "")) {
                                TextButton(onClick = { onNickname(group.roomId, member.userId, nicknameValue.trim()) }) {
                                    Text("Save", color = SpacePalette.accentBright)
                                }
                            }
                        }
                    }
                }
            }

            if (canInvite && remainingSlots > 0 && availableFriends.isNotEmpty()) {
                Text("Invite friends", color = SpacePalette.text, fontWeight = FontWeight.SemiBold)
                availableFriends.forEach { friend ->
                    val checked = friend.id in selectedInvites
                    Row(
                        Modifier.fillMaxWidth().clickable {
                            selectedInvites = if (checked) {
                                selectedInvites - friend.id
                            } else if (selectedInvites.size < remainingSlots) {
                                selectedInvites + friend.id
                            } else selectedInvites
                        },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { selected ->
                                selectedInvites = if (selected && selectedInvites.size < remainingSlots) {
                                    selectedInvites + friend.id
                                } else selectedInvites - friend.id
                            },
                        )
                        Text(friend.displayName ?: friend.username, color = SpacePalette.text, fontSize = 13.sp)
                    }
                }
                Button(
                    onClick = {
                        onInvite(group.roomId, selectedInvites.toList())
                        selectedInvites = emptySet()
                    },
                    enabled = selectedInvites.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(containerColor = SpacePalette.accent),
                ) {
                    Text("Invite selected")
                }
            }
            TextButton(onClick = { confirmLeave = true }) {
                Text("Leave group", color = SpacePalette.danger)
            }
            Spacer(Modifier.height(20.dp))
        }
        kickTarget?.let { target ->
            AlertDialog(
                onDismissRequest = { kickTarget = null },
                title = { Text("Remove ${target.username}?") },
                text = { Text("They will no longer be able to read or send messages in this group.") },
                confirmButton = {
                    TextButton(onClick = {
                        onKick(group.roomId, target.userId)
                        kickTarget = null
                    }) { Text("Remove", color = SpacePalette.danger) }
                },
                dismissButton = { TextButton(onClick = { kickTarget = null }) { Text("Cancel") } },
                containerColor = SpacePalette.panel,
            )
        }
        transferTarget?.let { target ->
            AlertDialog(
                onDismissRequest = { transferTarget = null },
                title = { Text("Transfer group ownership?") },
                text = { Text("${target.displayName ?: target.username} will become the owner, and you will become an admin.") },
                confirmButton = {
                    TextButton(onClick = {
                        onRole(group.roomId, target.userId, "Owner")
                        transferTarget = null
                    }) { Text("Transfer", color = SpacePalette.warning) }
                },
                dismissButton = { TextButton(onClick = { transferTarget = null }) { Text("Cancel") } },
                containerColor = SpacePalette.panel,
            )
        }
        if (confirmLeave) {
            AlertDialog(
                onDismissRequest = { confirmLeave = false },
                title = { Text("Leave this group?") },
                text = { Text("You will need an invitation to join again.") },
                confirmButton = {
                    TextButton(onClick = {
                        confirmLeave = false
                        onLeave()
                    }) { Text("Leave", color = SpacePalette.danger) }
                },
                dismissButton = { TextButton(onClick = { confirmLeave = false }) { Text("Cancel") } },
                containerColor = SpacePalette.panel,
            )
        }
    }
}

@Composable
private fun DateDivider(timestamp: Long) {
    val label = remember(timestamp) {
        SimpleDateFormat("EEEE, MMM d", Locale.getDefault()).format(Date(timestamp))
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.weight(1f).height(1.dp).background(
                Brush.horizontalGradient(listOf(Color.Transparent, SpacePalette.border)),
            ),
        )
        Box(
            modifier = Modifier
                .padding(horizontal = 8.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(SpacePalette.panel.copy(alpha = 0.72f))
                .border(1.dp, SpacePalette.border.copy(alpha = 0.8f), RoundedCornerShape(999.dp))
                .padding(horizontal = 9.dp, vertical = 3.dp),
        ) {
            Text(label, color = SpacePalette.secondary, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
        }
        Box(
            Modifier.weight(1f).height(1.dp).background(
                Brush.horizontalGradient(listOf(SpacePalette.border, Color.Transparent)),
            ),
        )
    }
}

@Composable
private fun MessageItem(
    message: MessageSummary,
    customEmojis: List<app.space.mobile.ui.CustomSpaceEmojiSummary>,
    ownMessage: Boolean,
    grouped: Boolean,
    onLongPress: () -> Unit,
    onReply: () -> Unit,
    onReact: (String) -> Unit,
    onAddReaction: () -> Unit,
    onRetry: () -> Unit,
    autoPlayGifs: Boolean,
) {
    var horizontalDistance by remember(message.id) { mutableFloatStateOf(0f) }
    var playGif by remember(message.id) { mutableStateOf(false) }
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pointerInput(message.id) {
                detectHorizontalDragGestures(
                    onHorizontalDrag = { _, dragAmount -> horizontalDistance += dragAmount },
                    onDragEnd = {
                        if (horizontalDistance > 80.dp.toPx()) {
                            onReply()
                            val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? android.os.Vibrator
                            if (android.os.Build.VERSION.SDK_INT >= 26) {
                                vibrator?.vibrate(android.os.VibrationEffect.createOneShot(16, 45))
                            }
                        }
                        horizontalDistance = 0f
                    },
                    onDragCancel = { horizontalDistance = 0f },
                )
            }
            .padding(top = if (grouped) 1.dp else 12.dp, bottom = 1.dp),
        verticalAlignment = Alignment.Top,
    ) {
        if (grouped) {
            Spacer(Modifier.width(40.dp))
        } else {
            Avatar(url = message.senderAvatar, name = message.senderName, size = 34.dp)
            Spacer(Modifier.width(8.dp))
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(14.dp))
                .background(
                    if (ownMessage) {
                        Brush.verticalGradient(
                            listOf(
                                SpacePalette.accent.copy(alpha = 0.11f),
                                SpacePalette.accent.copy(alpha = 0.04f),
                            ),
                        )
                    } else {
                        Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent))
                    },
                )
                .combinedMessagePress {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongPress()
                }
                .padding(horizontal = 9.dp, vertical = 5.dp),
        ) {
            if (!grouped) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        message.senderName,
                        color = if (ownMessage) SpacePalette.accentBright else SpacePalette.text,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Black,
                    )
                    Spacer(Modifier.width(7.dp))
                    Text(SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(message.timestamp)), color = SpacePalette.secondary.copy(alpha = 0.75f), fontSize = 9.5.sp)
                    if (message.edited) Text("  edited", color = SpacePalette.secondary, fontSize = 9.sp)
                }
            }
            if (message.decryptionError) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 5.dp).background(SpacePalette.warning.copy(alpha = 0.1f), RoundedCornerShape(9.dp)).padding(9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Couldn't decrypt this message.", color = SpacePalette.warning, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    TextButton(onClick = onRetry) { Text("Retry", color = SpacePalette.accentBright, fontSize = 11.sp) }
                }
            } else {
                if (message.text.isNotBlank()) {
                    val richText = remember(message.text, customEmojis) {
                        message.text.withCustomSpaceEmojis(customEmojis)
                    }
                    Text(
                        richText.first,
                        inlineContent = richText.second,
                        color = SpacePalette.text.copy(alpha = 0.95f),
                        fontSize = 14.5.sp,
                        lineHeight = 20.sp,
                    )
                }
                message.attachments.forEach { media ->
                    ChatAttachment(
                        media = media,
                        autoPlayGif = autoPlayGifs || playGif,
                        onPlayGif = { playGif = true },
                    )
                }
                if (message.reactions.isNotEmpty()) {
                    Row(modifier = Modifier.padding(top = 5.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        message.reactions.forEach { reaction ->
                            ReactionChip(reaction = reaction, onClick = { onReact(reaction.emoji) })
                        }
                        AddReactionChip(onClick = onAddReaction)
                    }
                } else {
                    AddReactionChip(onClick = onAddReaction, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
    }
}

private fun String.withCustomSpaceEmojis(
    customEmojis: List<app.space.mobile.ui.CustomSpaceEmojiSummary>,
): Pair<AnnotatedString, Map<String, InlineTextContent>> {
    val tokens = customEmojis.associateBy { ":sp${it.spaceId}_${it.name}:" }
    val inlineContent = mutableMapOf<String, InlineTextContent>()
    val annotated = buildAnnotatedString {
        val tokenRegex = Regex(":[^\\s:]+:")
        var cursor = 0
        tokenRegex.findAll(this@withCustomSpaceEmojis).forEach { match ->
            val emoji = tokens[match.value] ?: return@forEach
            append(this@withCustomSpaceEmojis.substring(cursor, match.range.first))
            val contentId = "space-emoji-${emoji.id}"
            appendInlineContent(contentId, match.value)
            inlineContent[contentId] = InlineTextContent(
                Placeholder(1.15.em, 1.15.em, PlaceholderVerticalAlign.Center),
            ) {
                AsyncImage(
                    model = emoji.url,
                    contentDescription = ":${emoji.name}:",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            cursor = match.range.last + 1
        }
        append(this@withCustomSpaceEmojis.substring(cursor))
    }
    return annotated to inlineContent
}

@OptIn(ExperimentalFoundationApi::class)
private fun Modifier.combinedMessagePress(onLongPress: () -> Unit): Modifier =
    combinedClickable(
        onClick = {},
        onLongClick = onLongPress,
    )

@Composable
private fun ReactionChip(reaction: ReactionSummary, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(
                if (reaction.reactedByMe) {
                    Brush.verticalGradient(
                        listOf(SpacePalette.accent.copy(alpha = 0.30f), SpacePalette.accent.copy(alpha = 0.16f)),
                    )
                } else {
                    Brush.verticalGradient(listOf(SpacePalette.surfaceHover, SpacePalette.surface))
                },
            )
            .border(
                1.dp,
                if (reaction.reactedByMe) SpacePalette.accent.copy(alpha = 0.55f) else SpacePalette.border,
                RoundedCornerShape(999.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(reaction.emoji, fontSize = 13.sp)
        Spacer(Modifier.width(4.dp))
        Text(reaction.count.toString(), color = if (reaction.reactedByMe) SpacePalette.accentBright else SpacePalette.secondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun AddReactionChip(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(SpacePalette.surface.copy(alpha = 0.6f))
            .border(1.dp, SpacePalette.border, RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Icon(Icons.Rounded.Add, "Add reaction", tint = SpacePalette.secondary, modifier = Modifier.size(14.dp))
    }
}

@Composable
private fun Avatar(url: String?, name: String, size: androidx.compose.ui.unit.Dp) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(
                Brush.linearGradient(
                    listOf(
                        SpacePalette.accent.mix(Color.White, 0.30f),
                        SpacePalette.accent.mix(Color.Black, 0.22f),
                    ),
                ),
            )
            .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (url.isNullOrBlank()) {
            Text(name.take(1).uppercase(), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Black)
        } else {
            AsyncImage(
                model = url,
                contentDescription = name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun Composer(
    draft: String,
    attachments: List<Uri>,
    attachmentWarning: String?,
    isSending: Boolean,
    editing: Boolean,
    onDraftChange: (String) -> Unit,
    onAttach: () -> Unit,
    onRemoveAttachment: (Uri) -> Unit,
    onEmoji: () -> Unit,
    onGif: () -> Unit,
    onVoice: () -> Unit,
    onSend: () -> Unit,
    onCancelEdit: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    listOf(
                        SpacePalette.panel.mix(Color.White, if (SpacePalette.isLight) 0.30f else 0.04f),
                        SpacePalette.panel,
                        SpacePalette.panel.mix(Color.Black, 0.10f),
                    ),
                ),
            )
            .drawWithContent {
                drawContent()
                drawLine(
                    color = SpacePalette.accent.copy(alpha = 0.35f),
                    start = Offset(0f, 0f),
                    end = Offset(size.width, 0f),
                    strokeWidth = 1.dp.toPx(),
                )
                drawLine(
                    color = Color.White.copy(alpha = if (SpacePalette.isLight) 0.5f else 0.08f),
                    start = Offset(0f, 1.dp.toPx()),
                    end = Offset(size.width, 1.dp.toPx()),
                    strokeWidth = 1.dp.toPx(),
                )
            }
            .padding(horizontal = 8.dp, vertical = 8.dp),
    ) {
        if (editing) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 5.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(SpacePalette.accent.copy(alpha = 0.12f))
                    .padding(start = 10.dp, end = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Editing message", color = SpacePalette.accentBright, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                IconButton(onClick = onCancelEdit, modifier = Modifier.size(30.dp)) { Icon(Icons.Rounded.Close, "Cancel edit", tint = SpacePalette.secondary, modifier = Modifier.size(16.dp)) }
            }
        }
        attachments.forEach { attachment ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 4.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(SpacePalette.surfaceHover.copy(alpha = 0.7f))
                    .border(1.dp, SpacePalette.border, RoundedCornerShape(10.dp))
                    .padding(start = 9.dp, end = 2.dp, top = 3.dp, bottom = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.AttachFile, null, tint = SpacePalette.accentBright, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    attachment.lastPathSegment?.substringAfterLast('/') ?: "Attachment selected",
                    color = SpacePalette.text,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { onRemoveAttachment(attachment) }, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Rounded.Close, "Remove attachment", tint = SpacePalette.secondary, modifier = Modifier.size(15.dp))
                }
            }
        }
        attachmentWarning?.let { Text(it, color = SpacePalette.warning, fontSize = 11.sp) }
        val fieldShape = RoundedCornerShape(22.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(fieldShape)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            SpacePalette.inputBackground.mix(Color.Black, if (SpacePalette.isLight) 0f else 0.16f),
                            SpacePalette.inputBackground,
                        ),
                    ),
                )
                .border(1.dp, SpacePalette.inputBorder, fieldShape)
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(SpacePalette.surfaceHover.copy(alpha = 0.75f))
                    .clickable(onClick = onAttach),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Add, "Attach file", tint = SpacePalette.accentBright, modifier = Modifier.size(19.dp))
            }
            Box(modifier = Modifier.weight(1f).padding(horizontal = 8.dp, vertical = 8.dp)) {
                if (draft.isEmpty()) {
                    Text("Message", color = SpacePalette.secondary.copy(alpha = 0.75f), fontSize = 14.sp)
                }
                BasicTextField(
                    value = draft,
                    onValueChange = onDraftChange,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = SpacePalette.text, fontSize = 14.sp),
                    maxLines = 5,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Default),
                    keyboardActions = KeyboardActions(),
                    cursorBrush = Brush.verticalGradient(listOf(SpacePalette.accent, SpacePalette.accent)),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            FrutigerIconButton(
                icon = Icons.Rounded.GifBox,
                contentDescription = "Choose GIF",
                onClick = onGif,
                tint = SpacePalette.accentBright,
                size = 32.dp,
                iconSize = 19.dp,
            )
            FrutigerIconButton(
                icon = Icons.Rounded.EmojiEmotions,
                contentDescription = "Choose emoji",
                onClick = onEmoji,
                tint = SpacePalette.secondary,
                size = 32.dp,
                iconSize = 19.dp,
            )
            if (draft.isBlank() && attachments.isEmpty()) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.verticalGradient(
                                listOf(SpacePalette.surfaceHover.mix(Color.White, 0.28f), SpacePalette.surface),
                            ),
                        )
                        .border(1.dp, SpacePalette.border, CircleShape)
                        .clickable(onClick = onVoice),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Mic, "Record voice message", tint = SpacePalette.secondary, modifier = Modifier.size(18.dp))
                }
            } else {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    SpacePalette.accent.mix(Color.White, 0.34f),
                                    SpacePalette.accent,
                                    SpacePalette.accent.mix(Color.Black, 0.20f),
                                ),
                            ),
                        )
                        .border(1.dp, SpacePalette.accent.mix(Color.White, 0.45f), CircleShape)
                        .clickable(enabled = !isSending, onClick = onSend),
                    contentAlignment = Alignment.Center,
                ) {
                    if (isSending) {
                        CircularProgressIndicator(modifier = Modifier.size(17.dp), strokeWidth = 2.dp, color = Color.White)
                    } else {
                        Icon(Icons.Rounded.Send, "Send message", tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun VoiceRecordingBar(
    recording: Boolean,
    durationMs: Long,
    waveform: List<Int>,
    previewUrl: String?,
    error: String?,
    onCancel: () -> Unit,
    onStop: () -> Unit,
    onSend: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().background(SpacePalette.panel).padding(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().background(SpacePalette.surface, RoundedCornerShape(15.dp)).padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(if (recording) Icons.Rounded.Mic else Icons.Rounded.MicOff, null, tint = if (recording) SpacePalette.crimson else SpacePalette.accent)
            Spacer(Modifier.width(7.dp))
            Text(
                if (recording) "Recording · ${formatDuration(durationMs)}" else "Voice message · ${formatDuration(durationMs)}",
                color = SpacePalette.text,
                fontSize = 13.sp,
                modifier = Modifier.weight(1f),
            )
            Row(
                modifier = Modifier.weight(0.8f).height(24.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                waveform.takeLast(18).forEach { sample ->
                    Box(
                        modifier = Modifier
                            .width(2.dp)
                            .height((4 + sample * 0.18f).dp)
                            .background(SpacePalette.accentBright, RoundedCornerShape(2.dp)),
                    )
                }
            }
            IconButton(onClick = onCancel) { Icon(Icons.Rounded.Close, "Cancel recording", tint = SpacePalette.danger) }
            IconButton(onClick = if (recording) onStop else onSend) {
                Icon(if (recording) Icons.Rounded.Stop else Icons.Rounded.Send, if (recording) "Finish recording" else "Send voice message", tint = SpacePalette.accentBright)
            }
        }
        if (!recording && previewUrl != null) {
            VoiceAudioPlayer(previewUrl, waveform, durationMs)
        }
        error?.let { Text(it, color = SpacePalette.danger, fontSize = 12.sp, modifier = Modifier.padding(top = 5.dp)) }
    }
}

@Composable
private fun ActionRow(label: String, symbol: String, color: Color = SpacePalette.text, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(symbol, color = color, fontSize = 18.sp, modifier = Modifier.width(32.dp))
        Text(label, color = color, fontSize = 15.sp)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GifPickerSheet(
    onSearch: (String, (List<GifSummary>, String?) -> Unit) -> Unit,
    favoriteGifUrls: Set<String>,
    onToggleFavorite: (String) -> Unit,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<GifSummary>>(emptyList()) }
    var activeCategory by remember { mutableStateOf("Trending") }
    var loading by remember { mutableStateOf(false) }
    var gifError by remember { mutableStateOf<String?>(null) }
    var searchRequestId by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()

    fun search(term: String) {
        val requestId = ++searchRequestId
        loading = true
        gifError = null
        scope.launch {
            delay(250)
            onSearch(term) { gifs, error ->
                if (requestId == searchRequestId) {
                    results = gifs
                    gifError = error
                    loading = false
                }
            }
        }
    }

    LaunchedEffect(Unit) { search("") }
    LaunchedEffect(favoriteGifUrls, activeCategory) {
        if (activeCategory == "Favorites") {
            results = favoriteGifUrls.map { url ->
                GifSummary(title = "Favorite GIF", url = url, preview = url)
            }
        }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = SpacePalette.panel) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp)) {
            Text("GIFs", color = SpacePalette.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = query,
                    onValueChange = {
                        query = it
                        activeCategory = "Search"
                        search(it)
                    },
                    placeholder = { Text("Search GIFs") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = SpacePalette.text,
                        unfocusedTextColor = SpacePalette.text,
                        focusedBorderColor = SpacePalette.accent,
                        unfocusedBorderColor = SpacePalette.border,
                    ),
                )
            }
            androidx.compose.foundation.lazy.LazyRow(
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 6.dp),
            ) {
                items(listOf("Trending", "Favorites", "Anime", "Reaction", "Space", "Pets")) { category ->
                    Text(
                        category,
                        color = if (activeCategory == category) SpacePalette.accentBright else SpacePalette.secondary,
                        fontSize = 11.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(SpacePalette.surface)
                            .clickable {
                                activeCategory = category
                                if (category == "Favorites") {
                                    searchRequestId += 1
                                    loading = false
                                    gifError = null
                                } else {
                                    query = if (category == "Trending") "" else category.lowercase()
                                    search(query)
                                }
                            }
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                    )
                }
            }
            gifError?.let { Text(it, color = SpacePalette.warning, fontSize = 12.sp, modifier = Modifier.padding(vertical = 6.dp)) }
            if (loading) {
                Box(Modifier.fillMaxWidth().height(220.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = SpacePalette.accent)
                }
            } else {
                if (results.isEmpty()) {
                    Text(
                        if (activeCategory == "Favorites") "Favorite a GIF to find it here." else "No GIFs found.",
                        color = SpacePalette.secondary,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(vertical = 14.dp),
                    )
                }
                androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
                    columns = androidx.compose.foundation.lazy.grid.GridCells.Fixed(2),
                    modifier = Modifier.height(330.dp).padding(top = 10.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(results) { gif ->
                        Box {
                            AsyncImage(
                                model = gif.preview,
                                contentDescription = gif.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxWidth().height(120.dp).clip(RoundedCornerShape(12.dp)).clickable { onSelect(gif.url) },
                            )
                            IconButton(
                                onClick = { onToggleFavorite(gif.url) },
                                modifier = Modifier.align(Alignment.TopEnd).padding(2.dp).size(34.dp),
                            ) {
                                Icon(
                                    imageVector = if (gif.url in favoriteGifUrls) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                    contentDescription = if (gif.url in favoriteGifUrls) "Remove favorite GIF" else "Favorite GIF",
                                    tint = if (gif.url in favoriteGifUrls) SpacePalette.crimson else Color.White,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatAttachment(
    media: app.space.mobile.ui.AttachmentSummary,
    autoPlayGif: Boolean,
    onPlayGif: () -> Unit,
) {
    val context = LocalContext.current
    val inlineAudio = media.url.startsWith("data:", ignoreCase = true) &&
        (media.mediaType == "audio" || media.mediaType.startsWith("audio/"))
    var resolvedFile by remember(media.url, media.mediaKeyB64) { mutableStateOf<File?>(null) }
    var failure by remember(media.url, media.mediaKeyB64) { mutableStateOf<String?>(null) }
    val keyB64 = media.mediaKeyB64
    val ivB64 = media.mediaIvB64
    val encrypted = !keyB64.isNullOrBlank() && !ivB64.isNullOrBlank()
    var decryptAttempt by remember(media.url, keyB64, ivB64) { mutableIntStateOf(0) }

    LaunchedEffect(media.url, keyB64, ivB64, decryptAttempt) {
        if (inlineAudio) {
            try {
                resolvedFile = withContext(Dispatchers.IO) {
                    decodeInlineAudio(media.url, context.cacheDir)
                }
                failure = null
            } catch (error: Exception) {
                failure = error.message ?: "Could not read this voice message."
            }
            return@LaunchedEffect
        }
        if (keyB64.isNullOrBlank() || ivB64.isNullOrBlank()) return@LaunchedEffect
        try {
            resolvedFile = withContext(Dispatchers.IO) {
                val request = Request.Builder().url(media.url).get().build()
                val ciphertext = OkHttpClient().newCall(request).execute().use { response ->
                    if (!response.isSuccessful) error("Attachment download failed with HTTP ${response.code}.")
                    response.body?.bytes() ?: error("Attachment download returned no data.")
                }
                val key = Base64.decode(keyB64, Base64.DEFAULT)
                val iv = Base64.decode(ivB64, Base64.DEFAULT)
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
                val plaintext = cipher.doFinal(ciphertext)
                val extension = media.mediaType.substringAfter('/', "bin").substringBefore(';')
                    .replace(Regex("[^A-Za-z0-9]"), "")
                    .take(8)
                    .ifBlank { "bin" }
                File.createTempFile("space-dec-", ".$extension", context.cacheDir).apply {
                    writeBytes(plaintext)
                }
            }
            failure = null
        } catch (error: Exception) {
            failure = error.message ?: "Could not decrypt this attachment."
        }
    }

    DisposableEffect(resolvedFile) {
        onDispose { resolvedFile?.delete() }
    }

    if ((encrypted || inlineAudio) && resolvedFile == null) {
        if (failure != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (encrypted) "Couldn't decrypt attachment." else "Couldn't read voice message.",
                    color = SpacePalette.warning,
                    fontSize = 12.sp,
                )
                TextButton(onClick = { failure = null; decryptAttempt += 1 }) {
                    Text("Retry", color = SpacePalette.accentBright, fontSize = 12.sp)
                }
            }
        } else {
            CircularProgressIndicator(
                modifier = Modifier.padding(vertical = 8.dp).size(20.dp),
                color = SpacePalette.accent,
                strokeWidth = 2.dp,
            )
        }
        return
    }
    val url = resolvedFile?.let { Uri.fromFile(it).toString() } ?: media.url
    val isGif = media.mediaType.contains("gif", ignoreCase = true) ||
        media.url.substringBefore("?").endsWith(".gif", ignoreCase = true)
    when {
        media.mediaType.startsWith("audio/") || media.mediaType == "audio" ->
            VoiceAudioPlayer(url, media.waveform, media.durationMs)
        media.mediaType.startsWith("video/") -> MessageVideoPlayer(url)
        isGif && !autoPlayGif -> Surface(
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp).height(90.dp).clickable(onClick = onPlayGif),
            color = SpacePalette.surface,
            shape = RoundedCornerShape(13.dp),
        ) {
            Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.PlayArrow, null, tint = SpacePalette.accentBright)
                Text("Play GIF", color = SpacePalette.text, fontSize = 12.sp)
            }
        }
        else -> AsyncImage(
            model = url,
            contentDescription = media.name.ifBlank { if (isGif) "Animated GIF" else "Message attachment" },
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp).height(210.dp).clip(RoundedCornerShape(13.dp)),
        )
    }
}

private fun decodeInlineAudio(dataUrl: String, cacheDirectory: File): File {
    val comma = dataUrl.indexOf(',')
    require(dataUrl.startsWith("data:", ignoreCase = true) && comma > 5) {
        "Voice message data is malformed."
    }
    val metadata = dataUrl.substring(5, comma)
    require(metadata.split(';').any { it.equals("base64", ignoreCase = true) }) {
        "This voice message uses an unsupported encoding."
    }
    val mimeType = metadata.substringBefore(';').lowercase(Locale.ROOT)
    require(dataUrl.length - comma - 1 <= MAX_INLINE_AUDIO_BYTES * 4 / 3 + 8) {
        "Voice messages larger than 40 MB cannot be played."
    }
    val encodedAudio = dataUrl.substring(comma + 1)
    val audio = try {
        Base64.decode(encodedAudio, Base64.DEFAULT)
    } catch (error: IllegalArgumentException) {
        throw IllegalArgumentException("Voice message data is malformed.", error)
    }
    require(audio.isNotEmpty()) { "This voice message is empty." }
    require(audio.size <= MAX_INLINE_AUDIO_BYTES) {
        "Voice messages larger than 40 MB cannot be played."
    }
    val extension = when (mimeType) {
        "audio/webm" -> "webm"
        "audio/ogg" -> "ogg"
        "audio/mp4", "audio/m4a" -> "m4a"
        "audio/mpeg", "audio/mp3" -> "mp3"
        else -> "audio"
    }
    return File.createTempFile("space-voice-", ".$extension", cacheDirectory).apply {
        try {
            writeBytes(audio)
        } catch (error: Exception) {
            delete()
            throw error
        }
    }
}

private const val MAX_INLINE_AUDIO_BYTES = 40 * 1024 * 1024

@Composable
private fun MessageVideoPlayer(url: String) {
    val context = LocalContext.current
    val player = remember(url) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(Uri.parse(url)))
            prepare()
        }
    }
    DisposableEffect(player) {
        onDispose { player.release() }
    }
    AndroidView(
        factory = { viewContext ->
            PlayerView(viewContext).apply {
                this.player = player
                useController = true
            }
        },
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp).height(210.dp).clip(RoundedCornerShape(13.dp)),
    )
}

@Composable
private fun VoiceAudioPlayer(
    url: String,
    waveform: List<Int> = emptyList(),
    durationMs: Long = 0L,
) {
    val context = LocalContext.current
    var playing by remember(url) { mutableStateOf(false) }
    var position by remember(url) { mutableFloatStateOf(0f) }
    var duration by remember(url, durationMs) {
        mutableFloatStateOf(durationMs.coerceAtLeast(1L).toFloat())
    }
    val settings = remember(context) { context.getSharedPreferences("space_settings_v2", Context.MODE_PRIVATE) }
    val initialSpeed = remember(url) {
        when (settings.getString("voice_speed", "1x")) {
            "1.5x" -> 1.5f
            "2x" -> 2f
            else -> 1f
        }
    }
    var speed by remember(url) { mutableFloatStateOf(initialSpeed) }
    var prepared by remember(url) { mutableStateOf(false) }
    var playbackError by remember(url) { mutableStateOf<String?>(null) }
    val player = remember(url) { ExoPlayer.Builder(context.applicationContext).build() }

    DisposableEffect(player, url) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                prepared = playbackState == Player.STATE_READY
                if (playbackState == Player.STATE_READY) {
                    player.duration.takeIf { it > 0L }?.let { duration = it.toFloat() }
                } else if (playbackState == Player.STATE_ENDED) {
                    position = 0f
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                playing = isPlaying
            }

            override fun onPlayerError(error: PlaybackException) {
                playbackError = error.errorCodeName
                prepared = false
                playing = false
            }
        }
        player.addListener(listener)
        player.setMediaItem(MediaItem.fromUri(Uri.parse(url)))
        player.prepare()
        player.setPlaybackSpeed(speed)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }
    LaunchedEffect(player, playing) {
        while (playing) {
            position = player.currentPosition.coerceAtLeast(0L).toFloat()
            delay(120)
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(
                Brush.verticalGradient(
                    listOf(
                        SpacePalette.accent.mix(Color.White, if (SpacePalette.isLight) 0.30f else 0.18f),
                        SpacePalette.panel,
                        SpacePalette.surface,
                    ),
                ),
            )
            .border(1.dp, SpacePalette.accent.mix(Color.White, 0.30f), RoundedCornerShape(14.dp))
            .padding(horizontal = 9.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = {
            if (player.isPlaying) {
                player.pause()
            } else if (prepared) {
                if (player.playbackState == Player.STATE_ENDED) {
                    player.seekTo(0L)
                }
                player.play()
            } else if (playbackError != null) {
                playbackError = null
                player.prepare()
            }
        }) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                SpacePalette.accent.mix(Color.White, 0.45f),
                                SpacePalette.accent,
                                SpacePalette.accent.mix(Color.Black, 0.24f),
                            ),
                        ),
                    )
                    .border(1.dp, Color.White.copy(alpha = 0.48f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    if (playing) "Pause voice message" else "Play voice message",
                    tint = Color.White,
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                if (playing) "SPACE VOICE · PLAYING" else "SPACE VOICE",
                color = SpacePalette.secondary,
                fontSize = 8.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 1.2.sp,
            )
            Row(
                modifier = Modifier.fillMaxWidth().height(27.dp).padding(horizontal = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val bars = waveform.takeIf { it.isNotEmpty() } ?: List(40) { index ->
                    (20 + abs(sin(index * 0.55)) * 55).toInt()
                }
                bars.forEachIndexed { index, sample ->
                    val progress = position / duration.coerceAtLeast(1f)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight((0.18f + sample.coerceIn(0, 100) / 125f).coerceIn(0.18f, 1f))
                            .background(
                                if (index.toFloat() / bars.size <= progress) SpacePalette.accentBright else SpacePalette.secondary.copy(alpha = 0.65f),
                                RoundedCornerShape(2.dp),
                            ),
                    )
                }
            }
            Slider(
                value = position.coerceIn(0f, duration),
                onValueChange = { position = it },
                onValueChangeFinished = { player.seekTo(position.toLong()) },
                valueRange = 0f..duration.coerceAtLeast(1f),
            )
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${formatDuration(position.toLong())} / ${formatDuration(duration.toLong())}",
                    color = SpacePalette.text,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                playbackError?.let {
                    Text(
                        "Audio playback failed (${it})",
                        color = SpacePalette.warning,
                        fontSize = 9.sp,
                        maxLines = 1,
                    )
                }
            }
        }
        TextButton(onClick = {
            speed = when (speed) { 1f -> 1.5f; 1.5f -> 2f; else -> 1f }
            settings.edit().putString("voice_speed", "${speed}x").apply()
            player.setPlaybackSpeed(speed)
        }) {
            Text("${speed}x", color = SpacePalette.accentBright, fontSize = 11.sp)
        }
    }
}

private fun sameDay(first: Long, second: Long): Boolean {
    val format = SimpleDateFormat("yyyyMMdd", Locale.ROOT)
    return format.format(Date(first)) == format.format(Date(second))
}

private fun formatDuration(ms: Long): String {
    val seconds = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(seconds / 60, seconds % 60)
}
