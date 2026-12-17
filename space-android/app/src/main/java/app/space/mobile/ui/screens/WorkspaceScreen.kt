package app.space.mobile.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Slider
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.FlipCameraAndroid
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VideoCall
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.viewinterop.AndroidView
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoTrack
import coil.compose.AsyncImage
import app.space.mobile.ui.ActiveVoiceSummary
import app.space.mobile.ui.AppDestination
import app.space.mobile.ui.ChannelSummary
import app.space.mobile.ui.ChannelPermissionOverwriteSummary
import app.space.mobile.ui.SpaceCategorySummary
import app.space.mobile.ui.ConversationSummary
import app.space.mobile.ui.IncomingCallSummary
import app.space.mobile.ui.GifSummary
import app.space.mobile.ui.PublicSpaceSummary
import app.space.mobile.ui.MessageSummary
import app.space.mobile.ui.NotificationSummary
import app.space.mobile.ui.SpaceSummary
import app.space.mobile.ui.SpaceEventSummary
import app.space.mobile.ui.SavedMessageSummary
import app.space.mobile.ui.SpaceThreadSummary
import app.space.mobile.ui.SpaceRoleSummary
import app.space.mobile.ui.SpaceUiState
import app.space.mobile.ui.SpaceUser
import app.space.mobile.ui.CustomSpaceEmojiSummary
import app.space.mobile.ui.SpaceSettingsUpdate
import app.space.mobile.ui.components.ChannelDrawer
import app.space.mobile.ui.components.SpaceRail
import app.space.mobile.ui.theme.AeroChip
import app.space.mobile.ui.theme.AeroScreenTitle
import app.space.mobile.ui.theme.AeroTile
import app.space.mobile.ui.theme.CountBadge
import app.space.mobile.ui.theme.FrutigerButton
import app.space.mobile.ui.theme.FrutigerActionButton as Button
import app.space.mobile.ui.theme.FrutigerIconButton
import app.space.mobile.ui.theme.SpaceBackdrop
import app.space.mobile.ui.theme.SpacePalette
import app.space.mobile.ui.theme.mix
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun WorkspaceScreen(
    state: SpaceUiState,
    onDestination: (AppDestination) -> Unit,
    onHome: () -> Unit,
    onCloseConversation: () -> Unit,
    onSelectSpace: (SpaceSummary) -> Unit,
    onSelectChannel: (ChannelSummary) -> Unit,
    onOpenConversation: (ConversationSummary) -> Unit,
    onCreateGroup: (String, List<String>) -> Unit,
    onInviteGroupMembers: (String, List<String>) -> Unit,
    onUpdateGroupSettings: (String, String, String, Boolean?, Boolean?) -> Unit,
    onKickGroupMember: (String, String) -> Unit,
    onUpdateGroupRole: (String, String, String) -> Unit,
    onSetGroupNickname: (String, String, String) -> Unit,
    onLeaveGroup: (String) -> Unit,
    onSearchUsers: (String) -> Unit,
    onSearchPublicSpaces: (String, String?) -> Unit,
    onJoinPublicSpace: (String) -> Unit,
    onLeaveSpace: (String) -> Unit,
    onSearchGifs: (String, (List<GifSummary>, String?) -> Unit) -> Unit,
    onToggleFavoriteGif: (String) -> Unit,
    onSendFriendRequest: (String) -> Unit,
    onRespondToFriendRequest: (String, Boolean) -> Unit,
    onRemoveFriend: (String) -> Unit,
    onSetFriendNickname: (String, String) -> Unit,
    onRespondToMessageRequest: (String, Boolean) -> Unit,
    onSendOneTimeMessage: (String, String) -> Unit,
    onInviteSpace: (String) -> Unit,
    onJoinVoice: (String, String) -> Unit,
    onMessageMember: (SpaceUser) -> Unit,
    onCreateSpace: (String) -> Unit,
    onJoinSpace: (String) -> Unit,
    onUpdateSpaceEvent: (String, String, String, String, Long, Long?) -> Unit,
    onCreateSpaceChannel: (String, String, String) -> Unit,
    onUpdateSpaceChannel: (String, String, String, String, List<String>?, List<ChannelPermissionOverwriteSummary>?) -> Unit,
    onReorderSpaceChannel: (String, Int) -> Unit,
    onReorderSpaceCategory: (String, Int) -> Unit,
    onDeleteSpaceChannel: (String) -> Unit,
    onUpdateSpaceSettings: (SpaceSettingsUpdate) -> Unit,
    onDeleteCurrentSpace: () -> Unit,
    onUploadSpaceAsset: (String, String, String, android.net.Uri) -> Unit,
    onDeleteSpaceAsset: (String, String) -> Unit,
    onSetSpaceMemberNickname: (String, String, String) -> Unit,
    onCreateSpaceCategory: (String) -> Unit,
    onDeleteSpaceCategory: (String) -> Unit,
    onUpdateSpaceCategory: (String, String, List<ChannelPermissionOverwriteSummary>) -> Unit,
    onSyncSpaceCategoryChannels: (String) -> Unit,
    onTransferSpaceOwnership: (String) -> Unit,
    onCreateSpaceRole: (String, Int) -> Unit,
    onUpdateSpaceRole: (String, String, Int) -> Unit,
    onDeleteSpaceRole: (String) -> Unit,
    onLoadSpaceBans: (String) -> Unit,
    onUnbanSpaceMember: (String, String) -> Unit,
    onLoadSpaceAudit: (String) -> Unit,
    onLoadSpaceInvites: (String) -> Unit,
    onDeleteSpaceInvite: (String) -> Unit,
    onLoadChannelInvites: (String) -> Unit,
    onCreateChannelInvite: (String) -> Unit,
    onDeleteChannelInvite: (String, String) -> Unit,
    onSetInvitesPaused: (String, Boolean) -> Unit,
    onLoadSpaceWebhooks: (String) -> Unit,
    onCreateSpaceWebhook: (String, String) -> Unit,
    onDeleteSpaceWebhook: (String) -> Unit,
    onClearTransientAdminSecret: () -> Unit,
    onSend: (String, List<android.net.Uri>, String?) -> Unit,
    onVoiceSend: (android.net.Uri, Long, List<Int>) -> Unit,
    onReply: (MessageSummary?) -> Unit,
    onReact: (MessageSummary, String) -> Unit,
    onEdit: (MessageSummary, String) -> Unit,
    onDelete: (MessageSummary) -> Unit,
    onTranslateMessage: (MessageSummary) -> Unit,
    onClearTranslation: () -> Unit,
    onForwardMessage: (MessageSummary, String, (Result<Unit>) -> Unit) -> Unit,
    onToggleSavedMessage: (MessageSummary) -> Unit,
    onToggleChannelPin: (MessageSummary) -> Unit,
    onRemoveSavedMessage: (String, String) -> Unit,
    onOpenThread: (SpaceThreadSummary) -> Unit,
    onCloseThread: () -> Unit,
    onCreateThread: (MessageSummary) -> Unit,
    onCreateForumPost: (String, List<String>) -> Unit,
    onSetThreadArchived: (String, Boolean) -> Unit,
    onSetThreadLocked: (String, Boolean) -> Unit,
    onDeleteThread: (String) -> Unit,
    onCreateSpaceEvent: (String, String, String, Long, Long?) -> Unit,
    onRespondToSpaceEvent: (String, Boolean) -> Unit,
    onDeleteSpaceEvent: (String) -> Unit,
    onKickSpaceMember: (String, String) -> Unit,
    onBanSpaceMember: (String, String) -> Unit,
    onTimeoutSpaceMember: (String, String, Int) -> Unit,
    onSetSpaceMemberRoles: (String, String, List<String>) -> Unit,
    onRetryDecryption: () -> Unit,
    onTyping: (Boolean) -> Unit,
    onStartCall: (String, String) -> Unit,
    onAcceptCall: (String) -> Unit,
    onDeclineCall: (String) -> Unit,
    onToggleMute: () -> Unit,
    onToggleDeafen: () -> Unit,
    onToggleCamera: () -> Unit,
    onFlipCamera: () -> Unit,
    onCycleAudioOutput: () -> Unit,
    onHangup: () -> Unit,
    onLeaveVoice: () -> Unit,
    onMarkNotificationRead: (String?) -> Unit,
    onOpenNotification: (NotificationSummary) -> Unit,
    notificationPermissionGranted: Boolean,
    onRequestNotificationPermission: () -> Unit,
    onLogout: () -> Unit,
    onEditProfile: (String, String, String, String, String, Int, Uri?, Uri?) -> Unit,
    onThemeChange: (String) -> Unit,
    onTextScaleChange: (Float) -> Unit,
    onClearCache: () -> Unit,
    onUnblockUser: (String) -> Unit,
    onLoadPrivacySettings: () -> Unit,
    onSetOneTimeMessagesAllowed: (Boolean) -> Unit,
    onSetGroupAddsAllowed: (Boolean) -> Unit,
    onSetGroupAddExceptions: (List<String>) -> Unit,
    onChangePassword: (String, String) -> Unit,
    onCreateRecoveryKey: () -> Unit,
    onClearRecoveryKey: () -> Unit,
    onUpdatePresenceStatus: (String) -> Unit,
    onUpdateCustomActivity: (String) -> Unit,
    onUpdateMyNote: (String, String, String, String, Int?) -> Unit,
    onDeleteMyNote: () -> Unit,
    onDeleteAccount: () -> Unit,
    onBlockUser: (String) -> Unit,
    onDismissError: () -> Unit,
    onLoadSupportTickets: () -> Unit,
    onCreateSupportTicket: (String, String, String, String, List<Uri>) -> Unit,
    onReplyToSupportTicket: (String, String, List<Uri>) -> Unit,
    onReopenSupportTicket: (String) -> Unit,
    onClearSupportFeedback: () -> Unit,
    onLoadNoteActivity: () -> Unit,
    onReactToNote: (String, String, CustomSpaceEmojiSummary?) -> Unit,
    onReplyToNote: (SpaceUser, String) -> Unit,
    onClearPendingMessageDraft: () -> Unit,
) {
    var channelDrawerOpen by remember { mutableStateOf(false) }
    var membersOpen by remember { mutableStateOf(false) }
    var expandedCall by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showSupportTickets by remember { mutableStateOf(false) }
    var showNoteActivity by remember { mutableStateOf(false) }
    var showSpaceManagement by remember { mutableStateOf(false) }
    var showSavedMessages by remember { mutableStateOf(false) }
    var addSpaceDialog by remember { mutableStateOf(false) }
    var createSpaceDialog by remember { mutableStateOf(false) }
    var joinSpaceDialog by remember { mutableStateOf(false) }
    var showEvents by remember { mutableStateOf(false) }
    var horizontalDistance by remember { mutableFloatStateOf(0f) }
    var horizontalStartX by remember { mutableFloatStateOf(0f) }
    val haptics = LocalHapticFeedback.current
    val canNavigateBack = channelDrawerOpen || membersOpen || showSettings || showSavedMessages ||
        showSupportTickets || showNoteActivity || showEvents || showSpaceManagement || expandedCall ||
        state.selectedThreadId != null ||
        (state.destination == AppDestination.MESSAGES && !state.selectedRoomId.isNullOrBlank()) ||
        (state.destination == AppDestination.SPACES && state.selectedSpaceId != null) ||
        state.destination != AppDestination.SPACES
    BackHandler(enabled = canNavigateBack) {
        when {
            showNoteActivity -> showNoteActivity = false
            showSupportTickets -> showSupportTickets = false
            showSettings -> showSettings = false
            showSavedMessages -> showSavedMessages = false
            showEvents -> showEvents = false
            showSpaceManagement -> showSpaceManagement = false
            expandedCall -> expandedCall = false
            membersOpen -> membersOpen = false
            channelDrawerOpen -> channelDrawerOpen = false
            state.selectedThreadId != null -> onCloseThread()
            state.destination == AppDestination.MESSAGES && !state.selectedRoomId.isNullOrBlank() -> onCloseConversation()
            state.destination == AppDestination.SPACES && state.selectedSpaceId != null -> onHome()
            state.destination != AppDestination.SPACES -> onDestination(AppDestination.SPACES)
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val wideLayout = maxWidth >= 760.dp
        val drawerWidth = if (wideLayout) {
            minOf(maxWidth * 0.86f, 340.dp)
        } else {
            minOf(282.dp, maxWidth - 68.dp)
        }
        val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
        SpaceBackdrop {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .imePadding()
                    .pointerInput(state.destination, channelDrawerOpen, membersOpen) {
                        val edgeWidth = 28.dp.toPx()
                        detectHorizontalDragGestures(
                            onDragStart = { horizontalStartX = it.x },
                            onHorizontalDrag = { _, amount -> horizontalDistance += amount },
                            onDragEnd = {
                                if (
                                    horizontalDistance > 80.dp.toPx() &&
                                    horizontalStartX < edgeWidth &&
                                    state.destination == AppDestination.SPACES
                                ) {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    channelDrawerOpen = true
                                } else if (
                                    horizontalDistance < -80.dp.toPx() &&
                                    horizontalStartX > size.width - edgeWidth
                                ) {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    membersOpen = true
                                }
                                horizontalDistance = 0f
                            },
                            onDragCancel = { horizontalDistance = 0f },
                        )
                    },
            ) {
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when {
                showNoteActivity -> NoteActivityScreen(
                    state = state,
                    serverUrl = state.serverUrl,
                    onBack = { showNoteActivity = false },
                    onRefresh = onLoadNoteActivity,
                    onReact = onReactToNote,
                    onReply = { user, noteText ->
                        showNoteActivity = false
                        onReplyToNote(user, noteText)
                    },
                )
                showSupportTickets -> SupportTicketsScreen(
                    state = state,
                    serverUrl = state.serverUrl,
                    onBack = { showSupportTickets = false },
                    onRefresh = onLoadSupportTickets,
                    onCreate = onCreateSupportTicket,
                    onReply = onReplyToSupportTicket,
                    onReopen = onReopenSupportTicket,
                    onClearFeedback = onClearSupportFeedback,
                )
                showSettings -> SettingsScreen(
                    state = state,
                    onBack = { showSettings = false },
                    onLogout = onLogout,
                    onThemeChange = onThemeChange,
                    onTextScaleChange = onTextScaleChange,
                    onClearCache = onClearCache,
                    onUnblockUser = onUnblockUser,
                    onLoadPrivacySettings = onLoadPrivacySettings,
                    onSetOneTimeMessagesAllowed = onSetOneTimeMessagesAllowed,
                    onSetGroupAddsAllowed = onSetGroupAddsAllowed,
                    onSetGroupAddExceptions = onSetGroupAddExceptions,
                    onChangePassword = onChangePassword,
                    onCreateRecoveryKey = onCreateRecoveryKey,
                    onClearRecoveryKey = onClearRecoveryKey,
                    onUpdatePresenceStatus = onUpdatePresenceStatus,
                    onUpdateCustomActivity = onUpdateCustomActivity,
                    onDeleteAccount = onDeleteAccount,
                    notificationPermissionGranted = notificationPermissionGranted,
                    onRequestNotificationPermission = onRequestNotificationPermission,
                )
                showSavedMessages -> SavedMessagesScreen(
                    messages = state.savedMessages,
                    onBack = { showSavedMessages = false },
                    onRemove = onRemoveSavedMessage,
                )
                state.destination == AppDestination.SPACES -> {
                    if (state.selectedSpaceId == null) {
                        SpaceWelcome(
                            state = state,
                            onSelectSpace = {
                                onSelectSpace(it)
                                channelDrawerOpen = true
                            },
                            onAddSpace = { addSpaceDialog = true },
                            onSearchPublicSpaces = onSearchPublicSpaces,
                            onJoinPublicSpace = onJoinPublicSpace,
                        )
                    } else {
                        val space = state.spaces.firstOrNull { it.id == state.selectedSpaceId }
                        Row(Modifier.fillMaxSize()) {
                            SpaceRail(
                                spaces = state.spaces,
                                selectedSpaceId = state.selectedSpaceId,
                                onHome = onHome,
                                onSelectSpace = {
                                    onSelectSpace(it)
                                    channelDrawerOpen = true
                                },
                                onAddSpace = { addSpaceDialog = true },
                            )
                            ChatScreen(
                                state = state,
                                channelTitle = state.selectedThreadTitle
                                    ?: state.channels.firstOrNull { it.id == state.selectedChannelId }?.name
                                    ?: space?.name ?: "Space",
                                onOpenChannelDrawer = { channelDrawerOpen = !channelDrawerOpen },
                                onOpenMembers = { membersOpen = true },
                                onOpenThread = onOpenThread,
                                onCloseThread = onCloseThread,
                                onCreateThread = onCreateThread,
                                onCreateForumPost = onCreateForumPost,
                                onSetThreadArchived = onSetThreadArchived,
                                onSetThreadLocked = onSetThreadLocked,
                                onDeleteThread = onDeleteThread,
                                onStartCall = { media ->
                                    val selected = state.channels.firstOrNull { it.id == state.selectedChannelId }
                                    val room = state.selectedRoomId
                                    if (selected != null && selected.kind.equals("voice", true) && state.selectedSpaceId != null) {
                                        onJoinVoice(state.selectedSpaceId, selected.id)
                                    } else if (!room.isNullOrBlank()) onStartCall(room, media)
                                },
                                onSend = onSend,
                                onClearPendingMessageDraft = onClearPendingMessageDraft,
                                onSearchGifs = onSearchGifs,
                                onToggleFavoriteGif = onToggleFavoriteGif,
                                onVoiceSend = onVoiceSend,
                                onReply = onReply,
                                onReact = onReact,
                                onEdit = onEdit,
                                onDelete = onDelete,
                                onTranslateMessage = onTranslateMessage,
                                onClearTranslation = onClearTranslation,
                                onForwardMessage = onForwardMessage,
                                onToggleSavedMessage = onToggleSavedMessage,
                                onToggleChannelPin = onToggleChannelPin,
                                onRetryDecryption = onRetryDecryption,
                                onTyping = onTyping,
                                onInviteGroupMembers = onInviteGroupMembers,
                                onUpdateGroupSettings = onUpdateGroupSettings,
                                onKickGroupMember = onKickGroupMember,
                                onUpdateGroupRole = onUpdateGroupRole,
                                onSetGroupNickname = onSetGroupNickname,
                                onLeaveGroup = onLeaveGroup,
                                onBrowseSpaces = onHome,
                            )
                        }
                    }
                }
                state.destination == AppDestination.MESSAGES -> {
                    if (state.selectedRoomId.isNullOrBlank()) {
                        ConversationList(
                            state = state,
                            onSelect = onOpenConversation,
                            onCreateGroup = onCreateGroup,
                            onMessageUser = onMessageMember,
                            onSearchUsers = onSearchUsers,
                            onSendFriendRequest = onSendFriendRequest,
                            onRespondToFriendRequest = onRespondToFriendRequest,
                            onRemoveFriend = onRemoveFriend,
                            onSetFriendNickname = onSetFriendNickname,
                            onRespondToMessageRequest = onRespondToMessageRequest,
                            onSendOneTimeMessage = onSendOneTimeMessage,
                        )
                    } else {
                        ChatScreen(
                            state = state,
                            channelTitle = state.conversations.firstOrNull { it.roomId == state.selectedRoomId }?.title ?: "Direct message",
                            onOpenChannelDrawer = { channelDrawerOpen = !channelDrawerOpen },
                            onOpenMembers = { membersOpen = true },
                            onStartCall = { media -> onStartCall(state.selectedRoomId.orEmpty(), media) },
                            onSend = onSend,
                            onClearPendingMessageDraft = onClearPendingMessageDraft,
                            onSearchGifs = onSearchGifs,
                            onToggleFavoriteGif = onToggleFavoriteGif,
                            onVoiceSend = onVoiceSend,
                            onReply = onReply,
                            onReact = onReact,
                            onEdit = onEdit,
                            onDelete = onDelete,
                            onTranslateMessage = onTranslateMessage,
                            onClearTranslation = onClearTranslation,
                            onForwardMessage = onForwardMessage,
                            onToggleSavedMessage = onToggleSavedMessage,
                            onToggleChannelPin = onToggleChannelPin,
                            onOpenThread = {},
                            onCloseThread = {},
                            onCreateThread = {},
                            onCreateForumPost = { _, _ -> },
                            onSetThreadArchived = { _, _ -> },
                            onSetThreadLocked = { _, _ -> },
                            onDeleteThread = {},
                            onRetryDecryption = onRetryDecryption,
                            onTyping = onTyping,
                            onInviteGroupMembers = onInviteGroupMembers,
                            onUpdateGroupSettings = onUpdateGroupSettings,
                            onKickGroupMember = onKickGroupMember,
                            onUpdateGroupRole = onUpdateGroupRole,
                            onSetGroupNickname = onSetGroupNickname,
                            onLeaveGroup = onLeaveGroup,
                            onCloseConversation = onCloseConversation,
                        )
                    }
                }
                state.destination == AppDestination.NOTIFICATIONS ->                 NotificationList(state.notifications, onMarkNotificationRead, onOpenNotification)
                else -> ProfileScreen(
                    user = state.user,
                    serverUrl = state.serverUrl,
                    onOpenSettings = { showSettings = true },
                    onOpenSavedMessages = { showSavedMessages = true },
                    onOpenSupport = {
                        showSupportTickets = true
                    },
                    onOpenNoteActivity = { showNoteActivity = true },
                    onEditProfile = onEditProfile,
                    onUpdateMyNote = onUpdateMyNote,
                    onDeleteMyNote = onDeleteMyNote,
                    onLogout = onLogout,
                )
            }

            androidx.compose.animation.AnimatedVisibility(
                visible = channelDrawerOpen && state.destination == AppDestination.SPACES && state.selectedSpaceId != null,
                enter = fadeIn(tween(130)) + slideInHorizontally(tween(210)) { -it },
                exit = fadeOut(tween(110)) + slideOutHorizontally(tween(170)) { -it },
                modifier = Modifier.matchParentSize(),
            ) {
                Box(Modifier.fillMaxSize()) {
                    Box(
                        Modifier
                            .matchParentSize()
                            .background(Color.Black.copy(alpha = 0.46f))
                            .clickable { channelDrawerOpen = false },
                    )
                    Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                        Spacer(Modifier.width(68.dp))
                        ChannelDrawer(
                            spaceName = state.spaces.firstOrNull { it.id == state.selectedSpaceId }?.name ?: "Space",
                            channels = state.channels,
                            selectedChannelId = state.selectedChannelId,
                            onSelectChannel = {
                                onSelectChannel(it)
                                if (it.kind.equals("voice", ignoreCase = true)) {
                                    state.selectedSpaceId?.let { spaceId -> onJoinVoice(spaceId, it.id) }
                                }
                                channelDrawerOpen = false
                            },
                            onInvite = { state.selectedSpaceId?.let(onInviteSpace) },
                            onEvents = { channelDrawerOpen = false; showEvents = true },
                            onSpaceSettings = { channelDrawerOpen = false; showSpaceManagement = true },
                            modifier = Modifier.width(drawerWidth),
                            memberCount = state.members.size,
                            onBrowseSpaces = {
                                channelDrawerOpen = false
                                onHome()
                            },
                            onClose = { channelDrawerOpen = false },
                        )
                    }
                }
            }
            androidx.compose.animation.AnimatedVisibility(
                visible = channelDrawerOpen && state.destination == AppDestination.MESSAGES,
                enter = fadeIn(tween(130)) + slideInHorizontally(tween(210)) { -it },
                exit = fadeOut(tween(110)) + slideOutHorizontally(tween(170)) { -it },
                modifier = Modifier.matchParentSize(),
            ) {
                Box(Modifier.fillMaxSize()) {
                    Box(
                        Modifier
                            .matchParentSize()
                            .background(Color.Black.copy(alpha = 0.46f))
                            .clickable { channelDrawerOpen = false },
                    )
                    ConversationList(
                        state = state,
                        onSelect = {
                            onOpenConversation(it)
                            channelDrawerOpen = false
                        },
                        onCreateGroup = onCreateGroup,
                        onMessageUser = {
                            onMessageMember(it)
                            channelDrawerOpen = false
                        },
                        onSearchUsers = onSearchUsers,
                        onSendFriendRequest = onSendFriendRequest,
                        onRespondToFriendRequest = onRespondToFriendRequest,
                        onRemoveFriend = onRemoveFriend,
                        onSetFriendNickname = onSetFriendNickname,
                        onRespondToMessageRequest = onRespondToMessageRequest,
                        onSendOneTimeMessage = onSendOneTimeMessage,
                        modifier = Modifier.width(drawerWidth),
                    )
                }
            }
            androidx.compose.animation.AnimatedVisibility(
                visible = membersOpen,
                enter = fadeIn(tween(130)) + slideInHorizontally(tween(210)) { it },
                exit = fadeOut(tween(110)) + slideOutHorizontally(tween(170)) { it },
                modifier = Modifier.matchParentSize(),
            ) {
                Box(Modifier.fillMaxSize()) {
                    Box(
                        Modifier
                            .matchParentSize()
                            .background(Color.Black.copy(alpha = 0.46f))
                            .clickable { membersOpen = false },
                    )
                    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.End) {
                        MembersDrawer(
                            members = state.members,
                            spaceId = state.selectedSpaceId,
                            permissions = state.spacePermissions,
                            currentUserId = state.user?.id,
                            onClose = { membersOpen = false },
                            onMessageMember = {
                                onMessageMember(it)
                                membersOpen = false
                            },
                            onBlockUser = onBlockUser,
                            onKickMember = onKickSpaceMember,
                            onBanMember = onBanSpaceMember,
                            onTimeoutMember = onTimeoutSpaceMember,
                            roles = state.spaceRoles,
                            onSetMemberRoles = onSetSpaceMemberRoles,
                            onSetNickname = onSetSpaceMemberNickname,
                        )
                    }
                }
            }
            if (showEvents) {
                SpaceEventsSheet(
                    events = state.spaceEvents,
                    loading = state.eventsLoading,
                    currentUserId = state.user?.id,
                    canCreateEvents = (state.spacePermissions and (1 shl 24)) != 0,
                    canManageEvents = (state.spacePermissions and (1 shl 25)) != 0,
                    onDismiss = { showEvents = false },
                    onCreate = onCreateSpaceEvent,
                    onUpdate = onUpdateSpaceEvent,
                    onRespond = onRespondToSpaceEvent,
                    onDelete = onDeleteSpaceEvent,
                )
            }
            if (showSpaceManagement) {
                SpaceManagementSheet(
                    state = state,
                    onDismiss = { showSpaceManagement = false },
                    onCreateChannel = onCreateSpaceChannel,
                    onUpdateChannel = onUpdateSpaceChannel,
                    onReorderChannel = onReorderSpaceChannel,
                    onReorderCategory = onReorderSpaceCategory,
                    onDeleteChannel = onDeleteSpaceChannel,
                    onUpdateSpaceSettings = onUpdateSpaceSettings,
                    onDeleteSpace = onDeleteCurrentSpace,
                    onUploadAsset = onUploadSpaceAsset,
                    onDeleteAsset = onDeleteSpaceAsset,
                    onCreateCategory = onCreateSpaceCategory,
                    onDeleteCategory = onDeleteSpaceCategory,
                    onUpdateCategory = onUpdateSpaceCategory,
                    onSyncCategoryChannels = onSyncSpaceCategoryChannels,
                    onTransferOwnership = onTransferSpaceOwnership,
                    onCreateRole = onCreateSpaceRole,
                    onUpdateRole = onUpdateSpaceRole,
                    onDeleteRole = onDeleteSpaceRole,
                    onLoadBans = onLoadSpaceBans,
                    onUnban = onUnbanSpaceMember,
                    onLeaveSpace = onLeaveSpace,
                    onLoadAudit = onLoadSpaceAudit,
                    onLoadInvites = onLoadSpaceInvites,
                    onDeleteSpaceInvite = onDeleteSpaceInvite,
                    onLoadChannelInvites = onLoadChannelInvites,
                    onCreateInvite = onCreateChannelInvite,
                    onDeleteInvite = onDeleteChannelInvite,
                    onSetInvitesPaused = onSetInvitesPaused,
                    onLoadWebhooks = onLoadSpaceWebhooks,
                    onCreateWebhook = onCreateSpaceWebhook,
                    onDeleteWebhook = onDeleteSpaceWebhook,
                    onClearSecret = onClearTransientAdminSecret,
                )
            }
            state.incomingCall?.let { incoming ->
                IncomingCallOverlay(
                    call = incoming,
                    onAccept = { onAcceptCall(incoming.id) },
                    onDecline = { onDeclineCall(incoming.id) },
                )
            }
            if (expandedCall && state.activeVoice != null) {
                ActiveCallOverlay(
                    call = state.activeVoice,
                    onMute = onToggleMute,
                    onDeafen = onToggleDeafen,
                    onCamera = onToggleCamera,
                    onFlipCamera = onFlipCamera,
                    onAudioOutput = onCycleAudioOutput,
                    onMinimize = { expandedCall = false },
                    onHangup = onHangup,
                    onLeaveVoice = onLeaveVoice,
                )
            }
            if (addSpaceDialog) {
                AlertDialog(
                    onDismissRequest = { addSpaceDialog = false },
                    title = { Text("Spaces") },
                    text = { Text("Create a community or join one with an invite code.") },
                    confirmButton = {
                        TextButton(onClick = { addSpaceDialog = false; createSpaceDialog = true }) { Text("Create") }
                    },
                    dismissButton = {
                        TextButton(onClick = { addSpaceDialog = false; joinSpaceDialog = true }) { Text("Join") }
                    },
                    containerColor = SpacePalette.panel,
                )
            }
            if (createSpaceDialog) {
                SpaceTextDialog(
                    title = "Create a Space",
                    label = "Space name",
                    action = "Create",
                    onDismiss = { createSpaceDialog = false },
                    onSubmit = { name -> onCreateSpace(name); createSpaceDialog = false },
                )
            }
            if (joinSpaceDialog) {
                SpaceTextDialog(
                    title = "Join a Space",
                    label = "Invite code",
                    action = "Join",
                    onDismiss = { joinSpaceDialog = false },
                    onSubmit = { code -> onJoinSpace(code); joinSpaceDialog = false },
                )
            }
        }

        state.error?.let { error ->
            Row(
                modifier = Modifier.fillMaxWidth().background(SpacePalette.crimson.copy(alpha = 0.14f)).padding(horizontal = 14.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(error, color = SpacePalette.danger, fontSize = 12.sp, modifier = Modifier.weight(1f))
                IconButton(onClick = onDismissError, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Rounded.Close, "Dismiss error", tint = SpacePalette.danger, modifier = Modifier.size(16.dp))
                }
            }
        }

        if (!imeVisible) {
            state.activeVoice?.let { voice ->
                ActiveVoiceStrip(
                    call = voice,
                    onExpand = { expandedCall = true },
                    onMute = onToggleMute,
                    onDisconnect = if (voice.isCall) onHangup else onLeaveVoice,
                )
            }
            BottomNavigation(state = state, onDestination = {
                showSettings = false
                showSavedMessages = false
                channelDrawerOpen = false
                membersOpen = false
                onDestination(it)
            })
        }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AdminSettingToggle(
    title: String,
    checked: Boolean,
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().background(SpacePalette.surface, RoundedCornerShape(10.dp)).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, color = if (enabled) SpacePalette.text else SpacePalette.secondary, fontSize = 11.sp, modifier = Modifier.weight(1f))
        Checkbox(checked = checked, onCheckedChange = onToggle, enabled = enabled)
    }
}

@Composable
private fun AdminChoiceRow(
    title: String,
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(title, color = SpacePalette.secondary, fontSize = 11.sp)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            items(options) { (value, label) ->
                Text(
                    label,
                    color = if (selected == value) SpacePalette.text else SpacePalette.secondary,
                    fontSize = 10.sp,
                    modifier = Modifier.background(
                        if (selected == value) SpacePalette.accent.copy(alpha = 0.3f) else SpacePalette.surface,
                        RoundedCornerShape(8.dp),
                    ).clickable { onSelect(value) }.padding(horizontal = 8.dp, vertical = 7.dp),
                )
            }
        }
    }
}

@Composable
private fun AdminChannelChoice(
    title: String,
    channels: List<ChannelSummary>,
    selected: String,
    onSelect: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(title, color = SpacePalette.secondary, fontSize = 11.sp)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            item {
                Text(
                    "None",
                    color = if (selected.isBlank()) SpacePalette.text else SpacePalette.secondary,
                    fontSize = 10.sp,
                    modifier = Modifier.background(SpacePalette.surface, RoundedCornerShape(8.dp))
                        .clickable { onSelect("") }.padding(horizontal = 8.dp, vertical = 7.dp),
                )
            }
            items(channels, key = ChannelSummary::id) { channel ->
                Text(
                    "#${channel.name}",
                    color = if (selected == channel.id) SpacePalette.text else SpacePalette.secondary,
                    fontSize = 10.sp,
                    modifier = Modifier.background(
                        if (selected == channel.id) SpacePalette.accent.copy(alpha = 0.3f) else SpacePalette.surface,
                        RoundedCornerShape(8.dp),
                    ).clickable { onSelect(channel.id) }.padding(horizontal = 8.dp, vertical = 7.dp),
                )
            }
        }
    }
}

@Composable
private fun AdminRoleChoice(
    title: String,
    roles: List<SpaceRoleSummary>,
    selected: String,
    onSelect: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(title, color = SpacePalette.secondary, fontSize = 11.sp)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            item {
                Text(
                    "None",
                    color = if (selected.isBlank()) SpacePalette.text else SpacePalette.secondary,
                    fontSize = 10.sp,
                    modifier = Modifier.background(SpacePalette.surface, RoundedCornerShape(8.dp))
                        .clickable { onSelect("") }.padding(horizontal = 8.dp, vertical = 7.dp),
                )
            }
            items(roles, key = SpaceRoleSummary::id) { role ->
                Text(
                    role.name,
                    color = if (selected == role.id) SpacePalette.text else SpacePalette.secondary,
                    fontSize = 10.sp,
                    modifier = Modifier.background(
                        if (selected == role.id) SpacePalette.accent.copy(alpha = 0.3f) else SpacePalette.surface,
                        RoundedCornerShape(8.dp),
                    ).clickable { onSelect(role.id) }.padding(horizontal = 8.dp, vertical = 7.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SpaceManagementSheet(
    state: SpaceUiState,
    onDismiss: () -> Unit,
    onCreateChannel: (String, String, String) -> Unit,
    onUpdateChannel: (String, String, String, String, List<String>?, List<ChannelPermissionOverwriteSummary>?) -> Unit,
    onReorderChannel: (String, Int) -> Unit,
    onReorderCategory: (String, Int) -> Unit,
    onDeleteChannel: (String) -> Unit,
    onUpdateSpaceSettings: (SpaceSettingsUpdate) -> Unit,
    onDeleteSpace: () -> Unit,
    onUploadAsset: (String, String, String, android.net.Uri) -> Unit,
    onDeleteAsset: (String, String) -> Unit,
    onCreateCategory: (String) -> Unit,
    onDeleteCategory: (String) -> Unit,
    onUpdateCategory: (String, String, List<ChannelPermissionOverwriteSummary>) -> Unit,
    onSyncCategoryChannels: (String) -> Unit,
    onTransferOwnership: (String) -> Unit,
    onCreateRole: (String, Int) -> Unit,
    onUpdateRole: (String, String, Int) -> Unit,
    onDeleteRole: (String) -> Unit,
    onLoadBans: (String) -> Unit,
    onUnban: (String, String) -> Unit,
    onLeaveSpace: (String) -> Unit,
    onLoadAudit: (String) -> Unit,
    onLoadInvites: (String) -> Unit,
    onDeleteSpaceInvite: (String) -> Unit,
    onLoadChannelInvites: (String) -> Unit,
    onCreateInvite: (String) -> Unit,
    onDeleteInvite: (String, String) -> Unit,
    onSetInvitesPaused: (String, Boolean) -> Unit,
    onLoadWebhooks: (String) -> Unit,
    onCreateWebhook: (String, String) -> Unit,
    onDeleteWebhook: (String) -> Unit,
    onClearSecret: () -> Unit,
) {
    val spaceId = state.selectedSpaceId ?: return
    val canManageChannels = (state.spacePermissions and (1 shl 15)) != 0
    val canManageRoles = (state.spacePermissions and (1 shl 16)) != 0
    val canManageBans = (state.spacePermissions and (1 shl 13)) != 0
    val canCreateInvite = (state.spacePermissions and (1 shl 14)) != 0
    val canManageSpace = (state.spacePermissions and (1 shl 18)) != 0
    val canManageWebhooks = (state.spacePermissions and (1 shl 26)) != 0
    val canManageAssets = (state.spacePermissions and (1 shl 17)) != 0
    val isSpaceOwner = state.spaces.firstOrNull { it.id == spaceId }?.ownerId == state.user?.id
    val permissionOptions = listOf(
        "View channels" to (1 shl 0),
        "Send messages" to (1 shl 1),
        "Read message history" to (1 shl 2),
        "Add reactions" to (1 shl 3),
        "Attach files" to (1 shl 4),
        "Embed links" to (1 shl 5),
        "Mention everyone" to (1 shl 6),
        "Manage messages" to (1 shl 7),
        "Connect to voice" to (1 shl 8),
        "Speak in voice" to (1 shl 9),
        "Change nickname" to (1 shl 10),
        "Manage nicknames" to (1 shl 11),
        "Kick members" to (1 shl 12),
        "Ban members" to (1 shl 13),
        "Create invites" to (1 shl 14),
        "Manage channels" to (1 shl 15),
        "Manage roles" to (1 shl 16),
        "Manage emojis and stickers" to (1 shl 17),
        "Manage Space" to (1 shl 18),
        "Create public threads" to (1 shl 20),
        "Create private threads" to (1 shl 21),
        "Send in threads" to (1 shl 22),
        "Manage threads" to (1 shl 23),
        "Create events" to (1 shl 24),
        "Manage events" to (1 shl 25),
        "Manage webhooks" to (1 shl 26),
        "Moderate members" to (1 shl 27),
        "Use external emojis" to (1 shl 28),
        "Send stickers" to (1 shl 29),
    )
    var channelName by remember(spaceId) { mutableStateOf("") }
    var channelType by remember(spaceId) { mutableStateOf("text") }
    var categoryId by remember(spaceId) { mutableStateOf("") }
    var categoryName by remember(spaceId) { mutableStateOf("") }
    var roleName by remember(spaceId) { mutableStateOf("") }
    var rolePermissions by remember(spaceId) { mutableIntStateOf(0) }
    var pendingDelete by remember { mutableStateOf<Triple<String, String, String>?>(null) }
    var confirmLeave by remember { mutableStateOf(false) }
    var editingChannel by remember { mutableStateOf<ChannelSummary?>(null) }
    var editingCategory by remember { mutableStateOf<SpaceCategorySummary?>(null) }
    var editingRole by remember { mutableStateOf<SpaceRoleSummary?>(null) }
    var editRoleName by remember { mutableStateOf("") }
    var editRolePermissions by remember { mutableIntStateOf(0) }
    var editChannelName by remember { mutableStateOf("") }
    var editChannelTopic by remember { mutableStateOf("") }
    var editChannelCategory by remember { mutableStateOf("") }
    var editChannelTags by remember { mutableStateOf("") }
    var editCategoryName by remember { mutableStateOf("") }
    var selectedAdminChannelId by remember { mutableStateOf<String?>(null) }
    var webhookName by remember { mutableStateOf("") }
    var transferTargetUserId by remember { mutableStateOf("") }
    var confirmOwnershipTransfer by remember { mutableStateOf(false) }
    var confirmDeleteSpace by remember { mutableStateOf(false) }
    var assetKind by remember(spaceId) { mutableStateOf("emojis") }
    var assetName by remember(spaceId) { mutableStateOf("") }
    var assetAssociatedEmoji by remember(spaceId) { mutableStateOf("") }
    var spaceImageKind by remember(spaceId) { mutableStateOf("icon") }
    val assetPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null && assetName.isNotBlank()) {
            onUploadAsset(assetKind, assetName.trim(), assetAssociatedEmoji.trim(), uri)
            assetName = ""
            assetAssociatedEmoji = ""
        }
    }
    val spaceImagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) onUploadAsset(spaceImageKind, "", "", uri)
    }
    val settings = state.spaceSettings
    var editSpaceName by remember(spaceId, settings?.name) { mutableStateOf(settings?.name.orEmpty()) }
    var editSpaceDescription by remember(spaceId, settings?.description) { mutableStateOf(settings?.description.orEmpty()) }
    var editWelcomeTemplate by remember(spaceId, settings?.welcomeMessageTemplate) { mutableStateOf(settings?.welcomeMessageTemplate.orEmpty()) }
    val clipboard = LocalClipboardManager.current

    LaunchedEffect(spaceId, canManageSpace) {
        if (canManageSpace) {
            onLoadInvites(spaceId)
            onLoadAudit(spaceId)
        }
    }
    var selectedOverwriteRoleId by remember { mutableStateOf("everyone") }
    var overwriteDrafts by remember { mutableStateOf<Map<String, ChannelPermissionOverwriteSummary>>(emptyMap()) }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = SpacePalette.panel) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            Text(
                state.spaces.firstOrNull { it.id == spaceId }?.name?.let { "$it settings" } ?: "Space settings",
                color = SpacePalette.text,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
            )
            if (!canManageChannels && !canManageRoles && !canManageBans && !canManageSpace && !canManageWebhooks && !canManageAssets && !canCreateInvite) {
                Text("You don't have permission to manage this Space.", color = SpacePalette.secondary, fontSize = 13.sp)
            }
            if (canManageSpace && settings != null) {
                Text("Overview & settings", color = SpacePalette.text, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (settings.iconUrl.isNotBlank()) {
                        AsyncImage(
                            if (settings.iconUrl.startsWith("http")) settings.iconUrl else "${state.serverUrl.trimEnd('/')}/${settings.iconUrl.trimStart('/')}",
                            "Space icon",
                            modifier = Modifier.size(44.dp),
                        )
                    }
                    Column(Modifier.weight(1f)) {
                        Text("Space icon and banner", color = SpacePalette.text, fontSize = 12.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = {
                                spaceImageKind = "icon"
                                spaceImagePicker.launch("image/*")
                            }) { Text("Upload icon") }
                            TextButton(onClick = {
                                spaceImageKind = "banner"
                                spaceImagePicker.launch("image/*")
                            }) { Text("Upload banner") }
                        }
                    }
                }
                if (settings.bannerUrl.isNotBlank()) {
                    AsyncImage(
                        if (settings.bannerUrl.startsWith("http")) settings.bannerUrl else "${state.serverUrl.trimEnd('/')}/${settings.bannerUrl.trimStart('/')}",
                        "Space banner",
                        modifier = Modifier.fillMaxWidth().height(80.dp),
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    )
                }
                OutlinedTextField(
                    value = editSpaceName,
                    onValueChange = { editSpaceName = it.take(100) },
                    label = { Text("Space name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = editSpaceDescription,
                    onValueChange = { editSpaceDescription = it.take(1000) },
                    label = { Text("Description") },
                    minLines = 2,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = {
                        onUpdateSpaceSettings(SpaceSettingsUpdate(name = editSpaceName.trim(), description = editSpaceDescription))
                    },
                    enabled = editSpaceName.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = SpacePalette.accent),
                ) { Text("Save Space details") }
                AdminSettingToggle(
                    title = "List Space publicly",
                    checked = settings.isPublic,
                    enabled = isSpaceOwner,
                    onToggle = { onUpdateSpaceSettings(SpaceSettingsUpdate(isPublic = it)) },
                )
                AdminChoiceRow(
                    title = "Verification level",
                    options = listOf("none" to "None", "low" to "Low", "medium" to "Medium", "high" to "High"),
                    selected = settings.verificationLevel,
                    onSelect = { onUpdateSpaceSettings(SpaceSettingsUpdate(verificationLevel = it)) },
                )
                AdminChoiceRow(
                    title = "Default notifications",
                    options = listOf("all" to "All messages", "mentions" to "Mentions only"),
                    selected = settings.defaultNotifications,
                    onSelect = { onUpdateSpaceSettings(SpaceSettingsUpdate(defaultNotifications = it)) },
                )
                Text(
                    "Content filtering is unavailable for end-to-end encrypted messages; their contents cannot be scanned by the server.",
                    color = SpacePalette.secondary,
                    fontSize = 11.sp,
                )
                AdminSettingToggle(
                    title = "Enable public widget",
                    checked = settings.widgetEnabled,
                    enabled = isSpaceOwner && settings.isPublic,
                    onToggle = { onUpdateSpaceSettings(SpaceSettingsUpdate(widgetEnabled = it)) },
                )
                AdminChannelChoice(
                    title = "Widget channel",
                    channels = state.channels.filterNot { it.kind.equals("voice", true) },
                    selected = settings.widgetChannelId,
                    onSelect = { onUpdateSpaceSettings(SpaceSettingsUpdate(widgetChannelId = it)) },
                )
                AdminSettingToggle(
                    title = "Share encrypted history with new members",
                    checked = settings.shareHistoryWithNewMembers,
                    enabled = isSpaceOwner,
                    onToggle = { onUpdateSpaceSettings(SpaceSettingsUpdate(shareHistoryWithNewMembers = it)) },
                )
                Text(
                    "History sharing is enabled per Space. Only messages that can be securely re-wrapped for the new member will become readable.",
                    color = SpacePalette.secondary,
                    fontSize = 10.sp,
                )
                AdminChannelChoice(
                    title = "Welcome channel",
                    channels = state.channels.filterNot { it.kind.equals("voice", true) },
                    selected = settings.welcomeChannelId,
                    onSelect = { onUpdateSpaceSettings(SpaceSettingsUpdate(welcomeChannelId = it)) },
                )
                AdminChannelChoice(
                    title = "Rules channel",
                    channels = state.channels.filterNot { it.kind.equals("voice", true) },
                    selected = settings.rulesChannelId,
                    onSelect = { onUpdateSpaceSettings(SpaceSettingsUpdate(rulesChannelId = it)) },
                )
                AdminChannelChoice(
                    title = "System channel",
                    channels = state.channels.filterNot { it.kind.equals("voice", true) },
                    selected = settings.systemChannelId,
                    onSelect = { onUpdateSpaceSettings(SpaceSettingsUpdate(systemChannelId = it)) },
                )
                AdminRoleChoice(
                    title = "Automatic member role",
                    roles = state.spaceRoles.filterNot { it.id == "everyone" },
                    selected = settings.autoRoleId,
                    onSelect = { onUpdateSpaceSettings(SpaceSettingsUpdate(autoRoleId = it)) },
                )
                OutlinedTextField(
                    value = editWelcomeTemplate,
                    onValueChange = { editWelcomeTemplate = it.take(500) },
                    label = { Text("Welcome message template") },
                    supportingText = { Text("Use {user} and {space} placeholders.") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = { onUpdateSpaceSettings(SpaceSettingsUpdate(welcomeMessageTemplate = editWelcomeTemplate)) },
                    colors = ButtonDefaults.buttonColors(containerColor = SpacePalette.accent),
                ) { Text("Save welcome message") }
                if (isSpaceOwner) {
                    Button(
                        onClick = { confirmDeleteSpace = true },
                        colors = ButtonDefaults.buttonColors(containerColor = SpacePalette.crimson),
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Delete Space permanently") }
                }
            }
            if (canManageChannels) {
                Text("Channels", color = SpacePalette.text, fontWeight = FontWeight.SemiBold)
                OutlinedTextField(
                    value = channelName,
                    onValueChange = { if (it.length <= 100) channelName = it },
                    label = { Text("New channel name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(listOf("text", "voice", "announcement", "forum")) { type ->
                        Text(
                            type.replaceFirstChar { it.uppercase() },
                            color = if (channelType == type) SpacePalette.text else SpacePalette.secondary,
                            modifier = Modifier
                                .background(
                                    if (channelType == type) SpacePalette.accent.copy(alpha = 0.25f) else SpacePalette.surface,
                                    RoundedCornerShape(8.dp),
                                )
                                .clickable { channelType = type }
                                .padding(horizontal = 9.dp, vertical = 6.dp),
                            fontSize = 11.sp,
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Category", color = SpacePalette.secondary, fontSize = 12.sp)
                    Text(
                        "None",
                        color = if (categoryId.isBlank()) SpacePalette.accentBright else SpacePalette.secondary,
                        modifier = Modifier.clickable { categoryId = "" }.padding(5.dp),
                        fontSize = 11.sp,
                    )
                    state.spaceCategories.forEach { category ->
                        Text(
                            category.name,
                            color = if (categoryId == category.id) SpacePalette.accentBright else SpacePalette.secondary,
                            modifier = Modifier.clickable { categoryId = category.id }.padding(5.dp),
                            fontSize = 11.sp,
                        )
                    }
                }
                Button(
                    onClick = {
                        onCreateChannel(channelName.trim(), channelType, categoryId)
                        channelName = ""
                    },
                    enabled = channelName.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = SpacePalette.accent),
                ) { Text("Create channel") }
                state.channels.forEach { channel ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { onReorderChannel(channel.id, -1) }) { Text("↑", color = SpacePalette.secondary) }
                        TextButton(onClick = { onReorderChannel(channel.id, 1) }) { Text("↓", color = SpacePalette.secondary) }
                        Text("# ${channel.name} · ${channel.kind}", color = SpacePalette.text, modifier = Modifier.weight(1f), fontSize = 12.sp)
                        if (canCreateInvite) {
                            TextButton(onClick = {
                                selectedAdminChannelId = channel.id
                                onLoadChannelInvites(channel.id)
                            }) { Text("Invites", color = SpacePalette.accentBright, fontSize = 10.sp) }
                        }
                        if (canManageWebhooks) {
                            TextButton(onClick = {
                                selectedAdminChannelId = channel.id
                                onLoadWebhooks(channel.id)
                            }) { Text("Hooks", color = SpacePalette.accentBright, fontSize = 10.sp) }
                        }
                        TextButton(onClick = {
                            editingChannel = channel
                            editChannelName = channel.name
                            editChannelTopic = channel.topic
                            editChannelCategory = channel.categoryId
                            editChannelTags = channel.forumTags.joinToString(", ")
                            selectedOverwriteRoleId = "everyone"
                            overwriteDrafts = channel.permissionOverwrites.associateBy { it.roleId }
                        }) {
                            Text("Edit", color = SpacePalette.accentBright, fontSize = 11.sp)
                        }
                        TextButton(onClick = { pendingDelete = Triple("channel", channel.id, channel.name) }) {
                            Text("Delete", color = SpacePalette.danger, fontSize = 11.sp)
                        }
                    }
                }
                OutlinedTextField(
                    value = categoryName,
                    onValueChange = { if (it.length <= 100) categoryName = it },
                    label = { Text("New category name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = {
                        onCreateCategory(categoryName.trim())
                        categoryName = ""
                    },
                    enabled = categoryName.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = SpacePalette.accent),
                ) { Text("Create category") }
                state.spaceCategories.forEach { category ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { onReorderCategory(category.id, -1) }) { Text("↑", color = SpacePalette.secondary) }
                        TextButton(onClick = { onReorderCategory(category.id, 1) }) { Text("↓", color = SpacePalette.secondary) }
                        Text(category.name, color = SpacePalette.text, modifier = Modifier.weight(1f), fontSize = 12.sp)
                        TextButton(onClick = {
                            editingCategory = category
                            editCategoryName = category.name
                            selectedOverwriteRoleId = "everyone"
                            overwriteDrafts = category.permissionOverwrites.associateBy { it.roleId }
                        }) {
                            Text("Permissions", color = SpacePalette.accentBright, fontSize = 10.sp)
                        }
                        TextButton(onClick = { onSyncCategoryChannels(category.id) }) {
                            Text("Sync", color = SpacePalette.secondary, fontSize = 10.sp)
                        }
                        TextButton(onClick = { pendingDelete = Triple("category", category.id, category.name) }) {
                            Text("Delete", color = SpacePalette.danger, fontSize = 11.sp)
                        }
                    }
                }
            }
            if (canManageRoles) {
                Text("Roles", color = SpacePalette.text, fontWeight = FontWeight.SemiBold)
                OutlinedTextField(
                    value = roleName,
                    onValueChange = { if (it.length <= 100) roleName = it },
                    label = { Text("New role name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                permissionOptions.forEach { (label, bit) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = (rolePermissions and bit) != 0,
                            onCheckedChange = { enabled ->
                                rolePermissions = if (enabled) (rolePermissions or bit) else (rolePermissions and bit.inv())
                            },
                        )
                        Text(label, color = SpacePalette.text, fontSize = 12.sp)
                    }
                }
                Button(
                    onClick = {
                        onCreateRole(roleName.trim(), rolePermissions)
                        roleName = ""
                        rolePermissions = 0
                    },
                    enabled = roleName.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = SpacePalette.accent),
                ) { Text("Create role") }
                state.spaceRoles.filterNot { it.id == "everyone" }.forEach { role ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(role.name, color = SpacePalette.text, modifier = Modifier.weight(1f), fontSize = 12.sp)
                        TextButton(onClick = {
                            editingRole = role
                            editRoleName = role.name
                            editRolePermissions = role.permissions
                        }) {
                            Text("Edit", color = SpacePalette.accentBright, fontSize = 11.sp)
                        }
                        TextButton(onClick = { pendingDelete = Triple("role", role.id, role.name) }) {
                            Text("Delete", color = SpacePalette.danger, fontSize = 11.sp)
                        }
                    }
                }
            }
            if (canManageAssets) {
                Text("Custom emoji and stickers", color = SpacePalette.text, fontWeight = FontWeight.SemiBold)
                Text(
                    "Emoji must be square PNG, WebP, or GIF images up to 256 KB. Stickers must be exactly 320 x 320 pixels and up to 512 KB.",
                    color = SpacePalette.secondary,
                    fontSize = 10.sp,
                )
                AdminChoiceRow(
                    title = "Asset type",
                    options = listOf("emojis" to "Emoji", "stickers" to "Sticker"),
                    selected = assetKind,
                    onSelect = { assetKind = it },
                )
                OutlinedTextField(
                    value = assetName,
                    onValueChange = { assetName = it.take(32) },
                    label = { Text("Asset name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (assetKind == "stickers") {
                    OutlinedTextField(
                        value = assetAssociatedEmoji,
                        onValueChange = { assetAssociatedEmoji = it.take(16) },
                        label = { Text("Associated emoji") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Button(
                    onClick = { assetPicker.launch("image/*") },
                    enabled = assetName.isNotBlank() && (assetKind != "stickers" || assetAssociatedEmoji.isNotBlank()),
                    colors = ButtonDefaults.buttonColors(containerColor = SpacePalette.accent),
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Choose image and upload") }
                if (state.spaceAssets.isEmpty()) {
                    Text("No custom emoji or stickers.", color = SpacePalette.secondary, fontSize = 11.sp)
                }
                state.spaceAssets.forEach { asset ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AsyncImage(
                            model = if (asset.url.startsWith("http")) asset.url else "${state.serverUrl.trimEnd('/')}/${asset.url.trimStart('/')}",
                            contentDescription = asset.name,
                            modifier = Modifier.size(30.dp),
                        )
                        Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                            Text(asset.name, color = SpacePalette.text, fontSize = 12.sp)
                            Text(asset.kind.removeSuffix("s"), color = SpacePalette.secondary, fontSize = 10.sp)
                        }
                        TextButton(onClick = { onDeleteAsset(asset.kind, asset.id) }) {
                            Text("Delete", color = SpacePalette.danger, fontSize = 11.sp)
                        }
                    }
                }
            }
            if (canManageBans) {
                Text("Banned members", color = SpacePalette.text, fontWeight = FontWeight.SemiBold)
                TextButton(onClick = { onLoadBans(spaceId) }) {
                    Text("Refresh ban list", color = SpacePalette.accentBright)
                }
                if (state.spaceBans.isEmpty()) {
                    Text(
                        if (state.spaceBansLoaded) "No banned members." else "Load the current ban list.",
                        color = SpacePalette.secondary,
                        fontSize = 12.sp,
                    )
                }
                state.spaceBans.forEach { ban ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(ban.displayName?.takeIf(String::isNotBlank) ?: ban.username, color = SpacePalette.text, fontSize = 12.sp)
                            if (ban.reason.isNotBlank()) Text(ban.reason, color = SpacePalette.secondary, fontSize = 10.sp)
                        }
                        TextButton(onClick = { onUnban(spaceId, ban.userId) }) {
                            Text("Unban", color = SpacePalette.accentBright, fontSize = 11.sp)
                        }
                    }
                }
            }
            if (canManageSpace) {
                Text("Space invites", color = SpacePalette.text, fontWeight = FontWeight.SemiBold)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (state.invitesPaused) "Invites paused" else "Invites active", color = SpacePalette.secondary, modifier = Modifier.weight(1f), fontSize = 12.sp)
                    if (state.spaces.firstOrNull { it.id == spaceId }?.ownerId == state.user?.id) {
                        TextButton(onClick = { onSetInvitesPaused(spaceId, !state.invitesPaused) }) {
                            Text(if (state.invitesPaused) "Resume" else "Pause", color = SpacePalette.accentBright)
                        }
                    }
                    TextButton(onClick = { onLoadInvites(spaceId); onLoadAudit(spaceId) }) {
                        Text("Refresh", color = SpacePalette.secondary)
                    }
                }
                state.spaceInvites.forEach { invite ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "${invite.code} · ${invite.uses} uses" + (invite.maxUses?.let { "/$it" } ?: ""),
                            color = SpacePalette.text,
                            modifier = Modifier.weight(1f),
                            fontSize = 11.sp,
                        )
                        TextButton(onClick = {
                            clipboard.setText(AnnotatedString(invite.code))
                        }) { Text("Copy", color = SpacePalette.accentBright, fontSize = 10.sp) }
                        if (invite.channelId != null && canCreateInvite) {
                            TextButton(onClick = { onDeleteInvite(invite.channelId, invite.code) }) {
                                Text("Revoke", color = SpacePalette.danger, fontSize = 10.sp)
                            }
                        } else if (invite.channelId == null && canManageSpace) {
                            TextButton(onClick = { onDeleteSpaceInvite(invite.code) }) {
                                Text("Revoke", color = SpacePalette.danger, fontSize = 10.sp)
                            }
                        }
                    }
                }
            }
            if (selectedAdminChannelId != null && (canCreateInvite || canManageWebhooks)) {
                val targetChannelId = selectedAdminChannelId!!
                Text("Channel tools · ${state.channels.firstOrNull { it.id == targetChannelId }?.name ?: "Channel"}", color = SpacePalette.text, fontWeight = FontWeight.SemiBold)
                if (canCreateInvite) {
                    Button(
                        onClick = { onCreateInvite(targetChannelId) },
                        colors = ButtonDefaults.buttonColors(containerColor = SpacePalette.accent),
                    ) { Text("Create channel invite") }
                    state.spaceInvites.filter { it.channelId == targetChannelId }.forEach { invite ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${invite.code} · ${invite.uses} uses", color = SpacePalette.text, modifier = Modifier.weight(1f), fontSize = 11.sp)
                            TextButton(onClick = { clipboard.setText(AnnotatedString(invite.code)) }) {
                                Text("Copy", color = SpacePalette.accentBright, fontSize = 10.sp)
                            }
                            TextButton(onClick = { onDeleteInvite(targetChannelId, invite.code) }) {
                                Text("Revoke", color = SpacePalette.danger, fontSize = 10.sp)
                            }
                        }
                    }
                }
                if (canManageWebhooks) {
                    OutlinedTextField(
                        value = webhookName,
                        onValueChange = { if (it.length <= 80) webhookName = it },
                        label = { Text("New webhook name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        onClick = {
                            onCreateWebhook(targetChannelId, webhookName.trim())
                            webhookName = ""
                        },
                        enabled = webhookName.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = SpacePalette.accent),
                    ) { Text("Create webhook") }
                    state.spaceWebhooks.filter { it.channelId == targetChannelId }.forEach { webhook ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(webhook.name, color = SpacePalette.text, modifier = Modifier.weight(1f), fontSize = 12.sp)
                            TextButton(onClick = { onDeleteWebhook(webhook.id) }) {
                                Text("Delete", color = SpacePalette.danger, fontSize = 10.sp)
                            }
                        }
                    }
                }
            }
            if (canManageSpace) {
                Text("Audit history", color = SpacePalette.text, fontWeight = FontWeight.SemiBold)
                TextButton(onClick = { onLoadAudit(spaceId) }) { Text("Refresh audit log", color = SpacePalette.accentBright) }
                state.spaceAuditLogs.forEach { entry ->
                    Column(Modifier.fillMaxWidth().background(SpacePalette.surface, RoundedCornerShape(9.dp)).padding(8.dp)) {
                        Text("${entry.action} · ${entry.actorName}", color = SpacePalette.text, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        if (entry.targetId.isNotBlank()) Text("Target ${entry.targetId}", color = SpacePalette.secondary, fontSize = 10.sp)
                        Text(SimpleDateFormat("MMM d, yyyy h:mm a", Locale.getDefault()).format(Date(entry.createdAt)), color = SpacePalette.secondary, fontSize = 9.sp)
                    }
                }
            }
            if (state.spaces.firstOrNull { it.id == spaceId }?.ownerId == state.user?.id) {
                Text("Ownership", color = SpacePalette.text, fontWeight = FontWeight.SemiBold)
                Text(
                    "Transfer permanent control of this Space to another current member.",
                    color = SpacePalette.secondary,
                    fontSize = 11.sp,
                )
                state.members.filterNot { it.id == state.user?.id }.forEach { member ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            member.displayName ?: member.username,
                            color = SpacePalette.text,
                            modifier = Modifier.weight(1f),
                            fontSize = 12.sp,
                        )
                        TextButton(onClick = {
                            transferTargetUserId = member.id
                            confirmOwnershipTransfer = true
                        }) { Text("Transfer", color = SpacePalette.danger, fontSize = 10.sp) }
                    }
                }
                if (state.members.size <= 1) {
                    Text("Add another member before transferring ownership.", color = SpacePalette.secondary, fontSize = 11.sp)
                }
            }
            TextButton(
                onClick = { confirmLeave = true },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Leave Space", color = SpacePalette.danger)
            }
            Spacer(Modifier.height(20.dp))
        }
        pendingDelete?.let { (kind, id, label) ->
            AlertDialog(
                onDismissRequest = { pendingDelete = null },
                title = { Text("Delete $label?") },
                text = { Text("This change cannot be undone.") },
                confirmButton = {
                    TextButton(onClick = {
                        when (kind) {
                            "channel" -> onDeleteChannel(id)
                            "category" -> onDeleteCategory(id)
                            "role" -> onDeleteRole(id)
                        }
                        pendingDelete = null
                    }) { Text("Delete", color = SpacePalette.danger) }
                },
                dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Cancel") } },
                containerColor = SpacePalette.panel,
            )
        }
        editingChannel?.let { channel ->
            AlertDialog(
                onDismissRequest = { editingChannel = null },
                title = { Text("Edit #${channel.name}") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        OutlinedTextField(
                            value = editChannelName,
                            onValueChange = { if (it.length <= 100) editChannelName = it },
                            label = { Text("Channel name") },
                            singleLine = true,
                        )
                        OutlinedTextField(
                            value = editChannelTopic,
                            onValueChange = { if (it.length <= 1024) editChannelTopic = it },
                            label = { Text("Topic") },
                            minLines = 2,
                            maxLines = 4,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Category", color = SpacePalette.secondary, fontSize = 11.sp)
                            Text(
                                "None",
                                color = if (editChannelCategory.isBlank()) SpacePalette.accentBright else SpacePalette.secondary,
                                modifier = Modifier.clickable { editChannelCategory = "" }.padding(4.dp),
                                fontSize = 10.sp,
                            )
                            state.spaceCategories.forEach { category ->
                                Text(
                                    category.name,
                                    color = if (editChannelCategory == category.id) SpacePalette.accentBright else SpacePalette.secondary,
                                    modifier = Modifier.clickable { editChannelCategory = category.id }.padding(4.dp),
                                    fontSize = 10.sp,
                                )
                            }
                        }
                        if (channel.kind.equals("forum", true)) {
                            OutlinedTextField(
                                value = editChannelTags,
                                onValueChange = { if (it.length <= 500) editChannelTags = it },
                                label = { Text("Forum tags, comma separated") },
                                minLines = 2,
                            )
                        }
                        Text("Channel permissions", color = SpacePalette.text, fontWeight = FontWeight.SemiBold)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            items(listOf(SpaceRoleSummary("everyone", "@everyone", 0, 0)) + state.spaceRoles.filterNot { it.id == "everyone" }) { role ->
                                Text(
                                    role.name,
                                    color = if (selectedOverwriteRoleId == role.id) SpacePalette.accentBright else SpacePalette.secondary,
                                    modifier = Modifier
                                        .background(SpacePalette.surface, RoundedCornerShape(8.dp))
                                        .clickable { selectedOverwriteRoleId = role.id }
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    fontSize = 10.sp,
                                )
                            }
                        }
                        val currentOverwrite = overwriteDrafts[selectedOverwriteRoleId]
                            ?: ChannelPermissionOverwriteSummary(selectedOverwriteRoleId, 0, 0)
                        permissionOptions.forEach { (label, bit) ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(label, color = SpacePalette.text, modifier = Modifier.weight(1f), fontSize = 11.sp)
                                Text("Allow", color = SpacePalette.secondary, fontSize = 10.sp)
                                Checkbox(
                                    checked = (currentOverwrite.allow and bit) != 0,
                                    onCheckedChange = { enabled ->
                                        val updated = currentOverwrite.copy(
                                            allow = if (enabled) currentOverwrite.allow or bit else currentOverwrite.allow and bit.inv(),
                                            deny = if (enabled) currentOverwrite.deny and bit.inv() else currentOverwrite.deny,
                                        )
                                        overwriteDrafts = overwriteDrafts + (selectedOverwriteRoleId to updated)
                                    },
                                )
                                Text("Deny", color = SpacePalette.secondary, fontSize = 10.sp)
                                Checkbox(
                                    checked = (currentOverwrite.deny and bit) != 0,
                                    onCheckedChange = { enabled ->
                                        val updated = currentOverwrite.copy(
                                            deny = if (enabled) currentOverwrite.deny or bit else currentOverwrite.deny and bit.inv(),
                                            allow = if (enabled) currentOverwrite.allow and bit.inv() else currentOverwrite.allow,
                                        )
                                        overwriteDrafts = overwriteDrafts + (selectedOverwriteRoleId to updated)
                                    },
                                )
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        enabled = editChannelName.isNotBlank(),
                        onClick = {
                            val tags = if (channel.kind.equals("forum", true)) {
                                editChannelTags.split(',').map { it.trim() }.filter(String::isNotBlank)
                            } else null
                            onUpdateChannel(
                                channel.id,
                                editChannelName.trim(),
                                editChannelTopic,
                                editChannelCategory,
                                tags,
                                overwriteDrafts.values.filter { it.allow != 0 || it.deny != 0 },
                            )
                            editingChannel = null
                        },
                    ) { Text("Save") }
                },
                dismissButton = { TextButton(onClick = { editingChannel = null }) { Text("Cancel") } },
                containerColor = SpacePalette.panel,
            )
        }
        editingCategory?.let { category ->
            AlertDialog(
                onDismissRequest = { editingCategory = null },
                title = { Text("Edit ${category.name} permissions") },
                text = {
                    Column(
                        Modifier.height(420.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        OutlinedTextField(
                            value = editCategoryName,
                            onValueChange = { if (it.length <= 100) editCategoryName = it },
                            label = { Text("Category name") },
                            singleLine = true,
                        )
                        Text("Category permission overwrites", color = SpacePalette.text, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Saving changes overwrites only this category. Use Sync to apply them to its channels.",
                            color = SpacePalette.secondary,
                            fontSize = 10.sp,
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            items(listOf(SpaceRoleSummary("everyone", "@everyone", 0, 0)) + state.spaceRoles.filterNot { it.id == "everyone" }) { role ->
                                Text(
                                    role.name,
                                    color = if (selectedOverwriteRoleId == role.id) SpacePalette.accentBright else SpacePalette.secondary,
                                    modifier = Modifier
                                        .background(SpacePalette.surface, RoundedCornerShape(8.dp))
                                        .clickable { selectedOverwriteRoleId = role.id }
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    fontSize = 10.sp,
                                )
                            }
                        }
                        val currentOverwrite = overwriteDrafts[selectedOverwriteRoleId]
                            ?: ChannelPermissionOverwriteSummary(selectedOverwriteRoleId, 0, 0)
                        permissionOptions.forEach { (label, bit) ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(label, color = SpacePalette.text, modifier = Modifier.weight(1f), fontSize = 11.sp)
                                Text("Allow", color = SpacePalette.secondary, fontSize = 10.sp)
                                Checkbox(
                                    checked = (currentOverwrite.allow and bit) != 0,
                                    onCheckedChange = { enabled ->
                                        val updated = currentOverwrite.copy(
                                            allow = if (enabled) currentOverwrite.allow or bit else currentOverwrite.allow and bit.inv(),
                                            deny = if (enabled) currentOverwrite.deny and bit.inv() else currentOverwrite.deny,
                                        )
                                        overwriteDrafts = overwriteDrafts + (selectedOverwriteRoleId to updated)
                                    },
                                )
                                Text("Deny", color = SpacePalette.secondary, fontSize = 10.sp)
                                Checkbox(
                                    checked = (currentOverwrite.deny and bit) != 0,
                                    onCheckedChange = { enabled ->
                                        val updated = currentOverwrite.copy(
                                            deny = if (enabled) currentOverwrite.deny or bit else currentOverwrite.deny and bit.inv(),
                                            allow = if (enabled) currentOverwrite.allow and bit.inv() else currentOverwrite.allow,
                                        )
                                        overwriteDrafts = overwriteDrafts + (selectedOverwriteRoleId to updated)
                                    },
                                )
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        enabled = editCategoryName.isNotBlank(),
                        onClick = {
                            onUpdateCategory(
                                category.id,
                                editCategoryName.trim(),
                                overwriteDrafts.values.filter { it.allow != 0 || it.deny != 0 },
                            )
                            editingCategory = null
                        },
                    ) { Text("Save") }
                },
                dismissButton = { TextButton(onClick = { editingCategory = null }) { Text("Cancel") } },
                containerColor = SpacePalette.panel,
            )
        }
        if (confirmOwnershipTransfer) {
            val target = state.members.firstOrNull { it.id == transferTargetUserId }
            AlertDialog(
                onDismissRequest = { confirmOwnershipTransfer = false },
                title = { Text("Transfer Space ownership?") },
                text = {
                    Text(
                        "This gives ${target?.displayName ?: target?.username ?: "the selected member"} permanent ownership. You will no longer be the owner.",
                        color = SpacePalette.warning,
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            onTransferOwnership(transferTargetUserId)
                            confirmOwnershipTransfer = false
                            transferTargetUserId = ""
                        },
                        enabled = target != null,
                    ) { Text("Transfer ownership", color = SpacePalette.danger) }
                },
                dismissButton = {
                    TextButton(onClick = { confirmOwnershipTransfer = false; transferTargetUserId = "" }) {
                        Text("Cancel")
                    }
                },
                containerColor = SpacePalette.panel,
            )
        }
        if (confirmDeleteSpace) {
            AlertDialog(
                onDismissRequest = { confirmDeleteSpace = false },
                title = { Text("Delete this Space permanently?") },
                text = {
                    Text(
                        "This removes the Space, its channels, messages, threads, and events for all members. This cannot be undone.",
                        color = SpacePalette.warning,
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            onDeleteSpace()
                            confirmDeleteSpace = false
                            onDismiss()
                        },
                    ) { Text("Delete Space", color = SpacePalette.danger) }
                },
                dismissButton = { TextButton(onClick = { confirmDeleteSpace = false }) { Text("Cancel") } },
                containerColor = SpacePalette.panel,
            )
        }
        editingRole?.let { role ->
            AlertDialog(
                onDismissRequest = { editingRole = null },
                title = { Text("Edit ${role.name}") },
                text = {
                    Column(
                        Modifier.height(380.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        OutlinedTextField(
                            value = editRoleName,
                            onValueChange = { if (it.length <= 100) editRoleName = it },
                            label = { Text("Role name") },
                            singleLine = true,
                        )
                        permissionOptions.forEach { (label, bit) ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(
                                    checked = (editRolePermissions and bit) != 0,
                                    onCheckedChange = { enabled ->
                                        editRolePermissions = if (enabled) {
                                            editRolePermissions or bit
                                        } else {
                                            editRolePermissions and bit.inv()
                                        }
                                    },
                                )
                                Text(label, color = SpacePalette.text, fontSize = 12.sp)
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        enabled = editRoleName.isNotBlank(),
                        onClick = {
                            onUpdateRole(role.id, editRoleName.trim(), editRolePermissions)
                            editingRole = null
                        },
                    ) { Text("Save") }
                },
                dismissButton = { TextButton(onClick = { editingRole = null }) { Text("Cancel") } },
                containerColor = SpacePalette.panel,
            )
        }
        state.newlyCreatedInviteCode?.let { code ->
            val inviteLink = "${state.serverUrl.trimEnd('/')}/?invite=${android.net.Uri.encode(code)}"
            AlertDialog(
                onDismissRequest = onClearSecret,
                title = { Text("Invite link created") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Share this link to invite someone to the Space.", color = SpacePalette.secondary, fontSize = 12.sp)
                        Text(inviteLink, color = SpacePalette.text, fontSize = 11.sp)
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        clipboard.setText(AnnotatedString(inviteLink))
                        onClearSecret()
                    }) { Text("Copy link") }
                },
                dismissButton = { TextButton(onClick = onClearSecret) { Text("Done") } },
                containerColor = SpacePalette.panel,
            )
        }
        state.newlyCreatedWebhookUrl?.let { webhookUrl ->
            AlertDialog(
                onDismissRequest = onClearSecret,
                title = { Text("Webhook credential") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Save this URL now. It won't be shown again.", color = SpacePalette.warning, fontSize = 12.sp)
                        Text(webhookUrl, color = SpacePalette.text, fontSize = 10.sp)
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        clipboard.setText(AnnotatedString(webhookUrl))
                        onClearSecret()
                    }) { Text("Copy URL") }
                },
                dismissButton = { TextButton(onClick = onClearSecret) { Text("Done") } },
                containerColor = SpacePalette.panel,
            )
        }
        if (confirmLeave) {
            AlertDialog(
                onDismissRequest = { confirmLeave = false },
                title = { Text("Leave this Space?") },
                text = { Text("You will lose access to its channels. The Space owner must transfer ownership before leaving.") },
                confirmButton = {
                    TextButton(onClick = {
                        onLeaveSpace(spaceId)
                        confirmLeave = false
                        onDismiss()
                    }) { Text("Leave", color = SpacePalette.danger) }
                },
                dismissButton = { TextButton(onClick = { confirmLeave = false }) { Text("Cancel") } },
                containerColor = SpacePalette.panel,
            )
        }
    }
}

@Composable
private fun BottomNavigation(state: SpaceUiState, onDestination: (AppDestination) -> Unit) {
    val haptics = LocalHapticFeedback.current
    val items = listOf(
        Triple(AppDestination.SPACES, "Spaces", Icons.Rounded.Home),
        Triple(AppDestination.MESSAGES, "Chats", Icons.Rounded.ChatBubbleOutline),
        Triple(AppDestination.NOTIFICATIONS, "Alerts", Icons.Rounded.Notifications),
        Triple(AppDestination.YOU, "You", Icons.Rounded.Person),
    )
    val unreadAlerts = state.notifications.count { !it.read }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    listOf(
                        SpacePalette.panel.mix(Color.White, if (SpacePalette.isLight) 0.35f else 0.04f),
                        SpacePalette.panel,
                        SpacePalette.panel.mix(Color.Black, 0.20f),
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
                    color = Color.White.copy(alpha = if (SpacePalette.isLight) 0.45f else 0.08f),
                    start = Offset(0f, 1.dp.toPx()),
                    end = Offset(size.width, 1.dp.toPx()),
                    strokeWidth = 1.dp.toPx(),
                )
            },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(58.dp).padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEach { (destination, title, icon) ->
                val selected = state.destination == destination
                val iconScale by animateFloatAsState(
                    targetValue = if (selected) 1.12f else 1f,
                    animationSpec = tween(180),
                    label = "navigationIconScale-${destination.name}",
                )
                val iconTint by animateColorAsState(
                    targetValue = if (selected) Color.White else SpacePalette.secondary,
                    animationSpec = tween(160),
                    label = "navigationIconTint-${destination.name}",
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onDestination(destination)
                        }
                        .padding(vertical = 5.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Box(
                            modifier = Modifier
                                .height(27.dp)
                                .fillMaxWidth(0.72f)
                                .clip(RoundedCornerShape(9.dp))
                                .then(
                                    if (selected) {
                                        Modifier
                                            .background(
                                                Brush.verticalGradient(
                                                    listOf(
                                                        SpacePalette.accent.mix(Color.White, 0.30f),
                                                        SpacePalette.accent,
                                                        SpacePalette.accent.mix(Color.Black, 0.16f),
                                                    ),
                                                ),
                                            )
                                            .border(1.dp, SpacePalette.accent.mix(Color.White, 0.35f), RoundedCornerShape(9.dp))
                                    } else {
                                        Modifier
                                    },
                                ),
                        )
                        Icon(
                            icon,
                            contentDescription = title,
                            tint = iconTint,
                            modifier = Modifier.size(19.dp).scale(iconScale),
                        )
                        if (destination == AppDestination.NOTIFICATIONS && unreadAlerts > 0) {
                            CountBadge(
                                count = unreadAlerts,
                                mention = true,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .offset(x = 26.dp, y = (-5).dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(
                        title,
                        color = if (selected) SpacePalette.text else SpacePalette.secondary,
                        fontSize = 9.sp,
                        fontWeight = if (selected) FontWeight.Black else FontWeight.SemiBold,
                        letterSpacing = 0.2.sp,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun SpaceWelcome(
    state: SpaceUiState,
    onSelectSpace: (SpaceSummary) -> Unit,
    onAddSpace: () -> Unit,
    onSearchPublicSpaces: (String, String?) -> Unit,
    onJoinPublicSpace: (String) -> Unit,
) {
    var exploring by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(exploring) {
        if (exploring) onSearchPublicSpaces(query, category)
    }
    Column(modifier = Modifier.fillMaxSize()) {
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
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                if (exploring) "Explore Spaces" else "Home",
                color = SpacePalette.text,
                fontSize = 19.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = (-0.2).sp,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = {
                exploring = !exploring
                if (!exploring) {
                    query = ""
                    category = null
                }
            }) {
                Icon(Icons.Rounded.Explore, "Explore Spaces", tint = if (exploring) SpacePalette.accentBright else SpacePalette.secondary)
            }
        }
        if (exploring) {
            Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it; onSearchPublicSpaces(it, category) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text("Search public Spaces") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = SpacePalette.text,
                        unfocusedTextColor = SpacePalette.text,
                        focusedBorderColor = SpacePalette.accent,
                        unfocusedBorderColor = SpacePalette.border,
                    ),
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp), modifier = Modifier.padding(vertical = 8.dp)) {
                    items(listOf("All", "Gaming", "Music", "Education", "Science", "Entertainment", "Technology", "Art & Design", "Other")) { label ->
                        val selected = if (label == "All") category == null else category == label
                        AeroChip(
                            text = label,
                            selected = selected,
                            onClick = {
                                category = if (label == "All") null else label
                                onSearchPublicSpaces(query, category)
                            },
                        )
                    }
                }
                when {
                    state.exploreLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = SpacePalette.accent)
                    }
                    state.exploreError != null -> Text(state.exploreError, color = SpacePalette.warning, fontSize = 13.sp)
                    state.publicSpaces.isEmpty() -> Text("No public Spaces found.", color = SpacePalette.secondary, fontSize = 13.sp)
                    else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(state.publicSpaces, key = PublicSpaceSummary::id) { space ->
                            PublicSpaceCard(space, onJoin = { onJoinPublicSpace(space.id) })
                        }
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                AeroScreenTitle(
                    "Good to see you, ${state.user?.displayName ?: state.user?.username ?: "traveler"}",
                    "Pick a Space to jump into your channels.",
                )
                if (state.spaces.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .clip(RoundedCornerShape(20.dp))
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        SpacePalette.surfaceHover.copy(alpha = 0.55f),
                                        SpacePalette.panel.copy(alpha = 0.92f),
                                    ),
                                ),
                            )
                            .border(1.dp, SpacePalette.glassBorder, RoundedCornerShape(20.dp))
                            .clickable(onClick = onAddSpace)
                            .padding(20.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            AeroTile(size = 56.dp, shape = RoundedCornerShape(18.dp)) {
                                Icon(Icons.Rounded.Explore, null, tint = SpacePalette.accentBright, modifier = Modifier.size(26.dp))
                            }
                            Text("Create or join a Space", color = SpacePalette.text, fontWeight = FontWeight.Black, fontSize = 15.sp, modifier = Modifier.padding(top = 12.dp))
                            Text("Your communities will appear here.", color = SpacePalette.secondary, fontSize = 12.sp)
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(state.spaces, key = { it.id }) { space ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(
                                                SpacePalette.surfaceHover.copy(alpha = 0.60f),
                                                SpacePalette.panel.copy(alpha = 0.94f),
                                            ),
                                        ),
                                    )
                                    .border(1.dp, SpacePalette.border, RoundedCornerShape(16.dp))
                                    .clickable { onSelectSpace(space) }
                                    .padding(11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                AeroTile(size = 48.dp, shape = RoundedCornerShape(14.dp)) {
                                    if (!space.iconUrl.isNullOrBlank()) {
                                        AsyncImage(
                                            space.iconUrl,
                                            space.name,
                                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    } else {
                                        Text(space.name.take(1).uppercase(), color = SpacePalette.accentBright, fontWeight = FontWeight.Black, fontSize = 17.sp)
                                    }
                                }
                                Column(Modifier.weight(1f).padding(start = 11.dp)) {
                                    Text(space.name, color = SpacePalette.text, fontSize = 14.5.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("Open channels", color = SpacePalette.secondary, fontSize = 10.5.sp)
                                }
                                if (space.mentionCount > 0) {
                                    CountBadge(count = space.mentionCount, mention = true)
                                } else if (space.unreadCount > 0) {
                                    Text("${space.unreadCount} new", color = SpacePalette.accentBright, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                        item { TextButtonLike("＋  Create or Join Space", onAddSpace) }
                        item { TextButtonLike("Explore public Spaces", { exploring = true }) }
                    }
                }
            }
        }
    }
}

@Composable
private fun PublicSpaceCard(space: PublicSpaceSummary, onJoin: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(
                        SpacePalette.surfaceHover.copy(alpha = 0.60f),
                        SpacePalette.panel.copy(alpha = 0.95f),
                    ),
                ),
            )
            .border(1.dp, SpacePalette.border, shape),
    ) {
        if (!space.bannerUrl.isNullOrBlank()) {
            AsyncImage(
                model = space.bannerUrl,
                contentDescription = "${space.name} banner",
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().height(104.dp),
            )
        }
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            AeroTile(size = 44.dp, shape = RoundedCornerShape(13.dp)) {
                if (!space.iconUrl.isNullOrBlank()) {
                    AsyncImage(
                        space.iconUrl,
                        space.name,
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Text(space.name.take(1).uppercase(), color = SpacePalette.accentBright, fontWeight = FontWeight.Black)
                }
            }
            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                Text(space.name, color = SpacePalette.text, fontSize = 14.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${space.category} · ${space.memberCount} members · ${space.channelCount} channels", color = SpacePalette.secondary, fontSize = 10.sp)
            }
            FrutigerButton(
                text = "Join",
                onClick = onJoin,
                height = 34.dp,
                shape = RoundedCornerShape(10.dp),
            )
        }
        if (space.description.isNotBlank()) {
            Text(space.description, color = SpacePalette.secondary, fontSize = 12.sp, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 10.dp))
        }
    }
}

@Composable
private fun ConversationList(
    state: SpaceUiState,
    onSelect: (ConversationSummary) -> Unit,
    onCreateGroup: (String, List<String>) -> Unit,
    onMessageUser: (SpaceUser) -> Unit,
    onSearchUsers: (String) -> Unit,
    onSendFriendRequest: (String) -> Unit,
    onRespondToFriendRequest: (String, Boolean) -> Unit,
    onRemoveFriend: (String) -> Unit,
    onSetFriendNickname: (String, String) -> Unit,
    onRespondToMessageRequest: (String, Boolean) -> Unit,
    onSendOneTimeMessage: (String, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showFriends by remember { mutableStateOf(false) }
    var showRequests by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var oneTimeRecipient by remember { mutableStateOf<SpaceUser?>(null) }
    var oneTimeDraft by remember { mutableStateOf("") }
    var showCreateGroup by remember { mutableStateOf(false) }
    var groupName by remember { mutableStateOf("") }
    var selectedGroupMembers by remember { mutableStateOf<Set<String>>(emptySet()) }
    var friendToManage by remember { mutableStateOf<SpaceUser?>(null) }
    var friendToRemove by remember { mutableStateOf<SpaceUser?>(null) }
    var nicknameDraft by remember { mutableStateOf("") }
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        SpacePalette.panel.mix(Color.White, if (SpacePalette.isLight) 0.26f else 0.04f),
                        SpacePalette.panel,
                        SpacePalette.surface.copy(alpha = 0.98f),
                    ),
                ),
            ),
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
                }
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                if (showRequests) "Requests" else if (showFriends) "Friends" else "Messages",
                color = SpacePalette.text,
                fontSize = 19.sp,
                fontWeight = FontWeight.Black,
                modifier = Modifier.weight(1f),
                maxLines = 1,
            )
            FrutigerIconButton(
                icon = Icons.Rounded.Search,
                contentDescription = "Find people",
                onClick = { showFriends = true; showRequests = false },
                size = 38.dp,
                iconSize = 19.dp,
                tint = if (showFriends) SpacePalette.accentBright else SpacePalette.secondary,
            )
            FrutigerIconButton(
                icon = Icons.Rounded.Add,
                contentDescription = "Start a chat",
                onClick = {
                    showFriends = false
                    showRequests = false
                    showCreateGroup = true
                },
                size = 38.dp,
                iconSize = 20.dp,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            AeroChip("Chats", selected = !showFriends && !showRequests, onClick = { showFriends = false; showRequests = false })
            AeroChip("Friends", selected = showFriends, onClick = { showFriends = true; showRequests = false })
            AeroChip("Requests ${state.messageRequests.size}", selected = showRequests, onClick = { showFriends = false; showRequests = true })
        }
        if (showRequests) {
            if (state.messageRequests.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("No pending message requests.", color = SpacePalette.secondary, fontSize = 13.sp)
                }
            } else {
                LazyColumn(
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(state.messageRequests, key = { it.id }) { request ->
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    Brush.verticalGradient(
                                        listOf(SpacePalette.surface.copy(alpha = 0.60f), SpacePalette.panel.copy(alpha = 0.95f)),
                                    ),
                                )
                                .border(1.dp, SpacePalette.border, RoundedCornerShape(14.dp))
                                .padding(12.dp),
                        ) {
                            Text("@${request.username}", color = SpacePalette.accentBright, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text(request.content, color = SpacePalette.text, fontSize = 13.sp, modifier = Modifier.padding(top = 5.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 5.dp)) {
                                if (!request.decryptionError) {
                                    TextButtonLike("Accept", { onRespondToMessageRequest(request.id, true) }, color = SpacePalette.success)
                                } else {
                                    Text("Not encrypted", color = SpacePalette.warning, fontSize = 11.sp)
                                }
                                TextButtonLike("Decline", { onRespondToMessageRequest(request.id, false) }, color = SpacePalette.danger)
                            }
                        }
                    }
                }
            }
        } else if (showFriends) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Find a friend") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { onSearchUsers(searchQuery) }, enabled = searchQuery.trim().length >= 2) {
                    Icon(Icons.Rounded.Search, "Search people", tint = SpacePalette.accentBright)
                }
            }
            if (searchQuery.trim().length == 1) {
                Text("Enter at least 2 characters to search.", color = SpacePalette.secondary, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp))
            }
            LazyColumn(
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 5.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (state.pendingFriendRequests.isNotEmpty()) {
                    item { MemberGroupLabel("PENDING · ${state.pendingFriendRequests.size}") }
                    items(state.pendingFriendRequests, key = { "request-${it.id}" }) { user ->
                        FriendRow(user = user, action = "Accept", onAction = { onRespondToFriendRequest(user.id, true) }, secondaryAction = "Decline", onSecondaryAction = { onRespondToFriendRequest(user.id, false) })
                    }
                }
                if (state.friendSearchResults.isNotEmpty()) {
                    item { MemberGroupLabel("SEARCH RESULTS") }
                    items(state.friendSearchResults, key = { "search-${it.id}" }) { user ->
                        val sent = user.id in state.sentFriendRequestIds
                        val isFriend = state.friends.any { friend -> friend.id == user.id }
                        FriendRow(
                            user = user,
                            action = if (isFriend) "Message" else if (sent) "Sent" else "Add",
                            onAction = {
                                when {
                                    isFriend -> onMessageUser(user)
                                    !sent -> onSendFriendRequest(user.id)
                                }
                            },
                            secondaryAction = if (isFriend || sent) null else "Message",
                            onSecondaryAction = if (isFriend || sent) null else ({
                                oneTimeRecipient = user
                                oneTimeDraft = ""
                                showFriends = false
                                showRequests = false
                            }),
                            enabled = isFriend || !sent,
                        )
                    }
                }
                item { MemberGroupLabel("YOUR FRIENDS · ${state.friends.size}") }
                items(state.friends, key = { "friend-${it.id}" }) { user ->
                    FriendRow(
                        user = user,
                        action = "Message",
                        onAction = { onMessageUser(user) },
                        secondaryAction = "Manage",
                        onSecondaryAction = {
                            friendToManage = user
                            nicknameDraft = user.nickname.orEmpty()
                        },
                    )
                }
                if (state.friends.isEmpty() && state.pendingFriendRequests.isEmpty() && state.friendSearchResults.isEmpty()) {
                    item {
                        Text("Search by username to find people, or accept incoming friend requests here.", color = SpacePalette.secondary, fontSize = 12.sp, modifier = Modifier.padding(vertical = 12.dp))
                    }
                }
            }
        } else {
            TextButtonLike("＋  Create group chat", {
                showCreateGroup = true
                groupName = ""
                selectedGroupMembers = emptySet()
            }, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
            if (state.conversations.isEmpty() && !showCreateGroup && oneTimeRecipient == null) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text("Your conversations will appear here.", color = SpacePalette.secondary, fontSize = 13.sp)
                }
            } else {
            LazyColumn(
                contentPadding = androidx.compose.foundation.layout.PaddingValues(10.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                items(state.conversations, key = { it.roomId }) { conversation ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(15.dp))
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        SpacePalette.surfaceHover.copy(alpha = 0.55f),
                                        SpacePalette.panel.copy(alpha = 0.94f),
                                    ),
                                ),
                            )
                            .border(1.dp, SpacePalette.border, RoundedCornerShape(15.dp))
                            .clickable { onSelect(conversation) }
                            .padding(horizontal = 9.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AeroTile(size = 46.dp, shape = RoundedCornerShape(15.dp)) {
                            if (!conversation.avatarUrl.isNullOrBlank()) {
                                AsyncImage(
                                    conversation.avatarUrl,
                                    conversation.title,
                                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                Text(conversation.title.take(1).uppercase(), color = SpacePalette.accentBright, fontWeight = FontWeight.Black)
                            }
                        }
                        Column(Modifier.weight(1f).padding(start = 11.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(conversation.title, color = SpacePalette.text, fontSize = 14.sp, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (conversation.online) Text("●", color = SpacePalette.success, fontSize = 9.sp)
                            }
                            Text(conversation.lastMessage ?: "Start a conversation", color = SpacePalette.secondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (conversation.unreadCount > 0) {
                            CountBadge(count = conversation.unreadCount)
                        }
                    }
                    }
                }
                oneTimeRecipient?.let { recipient ->
                    AlertDialog(
                        onDismissRequest = { oneTimeRecipient = null },
                        title = { Text("Message @${recipient.username}") },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("This request is encrypted to both account keys. It can only be read by you and the recipient.", color = SpacePalette.secondary, fontSize = 12.sp)
                                OutlinedTextField(
                                    value = oneTimeDraft,
                                    onValueChange = { if (it.length <= 2000) oneTimeDraft = it },
                                    placeholder = { Text("Write a message") },
                                    minLines = 3,
                                    maxLines = 6,
                                )
                            }
                        },
                        confirmButton = {
                            TextButton(
                                enabled = oneTimeDraft.isNotBlank(),
                                onClick = {
                                    onSendOneTimeMessage(recipient.id, oneTimeDraft)
                                    oneTimeRecipient = null
                                    oneTimeDraft = ""
                                },
                            ) { Text("Send encrypted request") }
                        },
                        dismissButton = { TextButton(onClick = { oneTimeRecipient = null }) { Text("Cancel") } },
                        containerColor = SpacePalette.panel,
                    )
                }
                if (showCreateGroup) {
                    AlertDialog(
                        onDismissRequest = { showCreateGroup = false },
                        title = { Text("Create a group chat") },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = groupName,
                                    onValueChange = { if (it.length <= 60) groupName = it },
                                    label = { Text("Group name") },
                                    singleLine = true,
                                )
                                Text("Choose up to 9 friends", color = SpacePalette.secondary, fontSize = 11.sp)
                                LazyColumn(
                                    modifier = Modifier.fillMaxWidth().height(220.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    items(state.friends, key = { "group-${it.id}" }) { friend ->
                                        val checked = friend.id in selectedGroupMembers
                                        Row(
                                            Modifier.fillMaxWidth().clickable {
                                                selectedGroupMembers = if (checked) {
                                                    selectedGroupMembers - friend.id
                                                } else if (selectedGroupMembers.size < 9) {
                                                    selectedGroupMembers + friend.id
                                                } else selectedGroupMembers
                                            }.padding(vertical = 3.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Checkbox(
                                                checked = checked,
                                                onCheckedChange = { selected ->
                                                    selectedGroupMembers = if (selected) {
                                                        if (selectedGroupMembers.size < 9) selectedGroupMembers + friend.id else selectedGroupMembers
                                                    } else selectedGroupMembers - friend.id
                                                },
                                            )
                                            Text(friend.displayName ?: friend.username, color = SpacePalette.text, fontSize = 13.sp)
                                        }
                                    }
                                }
                            }
                        },
                        confirmButton = {
                            TextButton(
                                enabled = groupName.isNotBlank() && selectedGroupMembers.isNotEmpty(),
                                onClick = {
                                    onCreateGroup(groupName.trim(), selectedGroupMembers.toList())
                                    showCreateGroup = false
                                },
                            ) { Text("Create") }
                        },
                        dismissButton = { TextButton(onClick = { showCreateGroup = false }) { Text("Cancel") } },
                        containerColor = SpacePalette.panel,
                    )
                }
            }
        }
        friendToManage?.let { friend ->
            AlertDialog(
                onDismissRequest = { friendToManage = null },
                title = { Text("Manage ${friend.displayName ?: friend.username}") },
                text = {
                    OutlinedTextField(
                        value = nicknameDraft,
                        onValueChange = { if (it.length <= 64) nicknameDraft = it },
                        label = { Text("Friend nickname") },
                        singleLine = true,
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        onSetFriendNickname(friend.id, nicknameDraft)
                        friendToManage = null
                    }) { Text("Save nickname") }
                },
                dismissButton = {
                    Row {
                        TextButton(onClick = {
                            friendToRemove = friend
                            friendToManage = null
                        }) { Text("Remove friend", color = SpacePalette.danger) }
                        TextButton(onClick = { friendToManage = null }) { Text("Cancel") }
                    }
                },
                containerColor = SpacePalette.panel,
            )
        }
        friendToRemove?.let { friend ->
            AlertDialog(
                onDismissRequest = { friendToRemove = null },
                title = { Text("Remove friend?") },
                text = { Text("This removes ${friend.displayName ?: friend.username} from your friends list.") },
                confirmButton = {
                    TextButton(onClick = {
                        onRemoveFriend(friend.id)
                        friendToRemove = null
                    }) { Text("Remove", color = SpacePalette.danger) }
                },
                dismissButton = { TextButton(onClick = { friendToRemove = null }) { Text("Cancel") } },
                containerColor = SpacePalette.panel,
            )
        }
    }
}

@Composable
private fun FriendRow(
    user: SpaceUser,
    action: String,
    onAction: () -> Unit,
    secondaryAction: String? = null,
    onSecondaryAction: (() -> Unit)? = null,
    enabled: Boolean = true,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(13.dp))
            .background(
                Brush.verticalGradient(
                    listOf(SpacePalette.surface.copy(alpha = 0.55f), SpacePalette.panel.copy(alpha = 0.94f)),
                ),
            )
            .border(1.dp, SpacePalette.border, RoundedCornerShape(13.dp))
            .padding(start = 7.dp, end = 5.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AeroTile(size = 36.dp, shape = RoundedCornerShape(12.dp)) {
            if (!user.avatarUrl.isNullOrBlank()) {
                AsyncImage(
                    user.avatarUrl,
                    user.username,
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Text((user.displayName ?: user.username).take(1).uppercase(), color = SpacePalette.accentBright, fontSize = 12.sp, fontWeight = FontWeight.Black)
            }
        }
        Column(Modifier.weight(1f).padding(start = 9.dp)) {
            Text(user.nickname?.takeIf { it.isNotBlank() } ?: user.displayName ?: user.username, color = SpacePalette.text, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("@${user.username}", color = SpacePalette.secondary, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (secondaryAction != null && onSecondaryAction != null) {
            TextButton(onClick = onSecondaryAction) { Text(secondaryAction, color = SpacePalette.secondary, fontSize = 10.sp) }
        }
        TextButton(onClick = onAction, enabled = enabled) {
            Text(action, color = if (enabled) SpacePalette.accentBright else SpacePalette.secondary, fontSize = 10.sp)
        }
    }
}

@Composable
private fun NotificationList(
    notifications: List<NotificationSummary>,
    onRead: (String?) -> Unit,
    onOpen: (NotificationSummary) -> Unit,
) {
    var mentionsOnly by remember { mutableStateOf(false) }
    val visibleNotifications = notifications.filter { !mentionsOnly || it.type.equals("mention", true) }
    Column(modifier = Modifier.fillMaxSize()) {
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
                }
                .padding(horizontal = 17.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Notifications", color = SpacePalette.text, fontSize = 19.sp, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
            TextButtonLike("Mark all read", { onRead(null) })
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(false to "All", true to "Mentions").forEach { (mentions, label) ->
                AeroChip(
                    text = label,
                    selected = mentionsOnly == mentions,
                    onClick = { mentionsOnly = mentions },
                )
            }
        }
        if (visibleNotifications.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("You're all caught up.", color = SpacePalette.secondary) }
        } else {
            LazyColumn(contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp)) {
                items(visibleNotifications, key = { it.id }) { item ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                Brush.verticalGradient(
                                    if (item.read) {
                                        listOf(SpacePalette.surface.copy(alpha = 0.55f), SpacePalette.panel.copy(alpha = 0.92f))
                                    } else {
                                        listOf(SpacePalette.accent.copy(alpha = 0.20f), SpacePalette.panel.copy(alpha = 0.95f))
                                    },
                                ),
                            )
                            .border(
                                1.dp,
                                if (item.read) SpacePalette.border else SpacePalette.accent.copy(alpha = 0.45f),
                                RoundedCornerShape(14.dp),
                            )
                            .clickable { onOpen(item) }
                            .padding(13.dp),
                    ) {
                        Text(item.title, color = SpacePalette.text, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text(item.body, color = SpacePalette.secondary, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileScreen(
    user: SpaceUser?,
    serverUrl: String,
    onOpenSettings: () -> Unit,
    onOpenSavedMessages: () -> Unit,
    onOpenSupport: () -> Unit,
    onOpenNoteActivity: () -> Unit,
    onEditProfile: (String, String, String, String, String, Int, Uri?, Uri?) -> Unit,
    onUpdateMyNote: (String, String, String, String, Int?) -> Unit,
    onDeleteMyNote: () -> Unit,
    onLogout: () -> Unit,
) {
    var editProfile by remember { mutableStateOf(false) }
    var editNote by remember { mutableStateOf(false) }
    var displayName by remember(user?.id) { mutableStateOf(user?.displayName.orEmpty()) }
    var bio by remember(user?.id) { mutableStateOf(user?.bio.orEmpty()) }
    var pronouns by remember(user?.id) { mutableStateOf(user?.pronouns.orEmpty()) }
    var gradientColor1 by remember(user?.id) { mutableStateOf(user?.themeGradientColor1 ?: "#251435") }
    var gradientColor2 by remember(user?.id) { mutableStateOf(user?.themeGradientColor2 ?: "#4b174f") }
    var gradientAngle by remember(user?.id) { mutableFloatStateOf((user?.themeGradientAngle ?: 135).toFloat()) }
    var avatarUri by remember(user?.id) { mutableStateOf<Uri?>(null) }
    var bannerUri by remember(user?.id) { mutableStateOf<Uri?>(null) }
    var noteText by remember(user?.id, user?.note?.text) { mutableStateOf(user?.note?.text.orEmpty()) }
    var noteEmoji by remember(user?.id, user?.note?.emoji) { mutableStateOf(user?.note?.emoji.orEmpty()) }
    var noteGif by remember(user?.id, user?.note?.gif) { mutableStateOf(user?.note?.gif.orEmpty()) }
    var noteDuration by remember(user?.id, user?.note?.duration) {
        mutableStateOf(user?.note?.duration ?: "1day")
    }
    var noteCustomMinutes by remember(user?.id, user?.note?.customDurationMinutes) {
        mutableStateOf(user?.note?.customDurationMinutes?.toString() ?: "60")
    }
    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { avatarUri = it }
    val bannerPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { bannerUri = it }
    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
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
                }
                .padding(horizontal = 17.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("You", color = SpacePalette.text, fontSize = 19.sp, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
            IconButton(onClick = onOpenSettings) { Icon(Icons.Rounded.Settings, "Settings", tint = SpacePalette.accentBright) }
        }
        Column(
            Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(
                    Brush.verticalGradient(
                        listOf(
                            SpacePalette.surfaceHover.copy(alpha = 0.55f),
                            SpacePalette.panel.copy(alpha = 0.96f),
                        ),
                    ),
                )
                .border(1.dp, SpacePalette.border, RoundedCornerShape(20.dp)),
        ) {
            if (!user?.bannerUrl.isNullOrBlank()) {
                AsyncImage(user?.bannerUrl, null, modifier = Modifier.fillMaxWidth().height(112.dp), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
            } else {
                Box(
                    Modifier.fillMaxWidth().height(100.dp).background(
                        Brush.linearGradient(
                            colors = listOf(
                                colorFromHex(gradientColor1, Color(0xFF251435)),
                                colorFromHex(gradientColor2, Color(0xFF4B174F)),
                            ),
                            start = Offset.Zero,
                            end = Offset(
                                x = (kotlin.math.cos(Math.toRadians(gradientAngle.toDouble())) * 1000).toFloat(),
                                y = (kotlin.math.sin(Math.toRadians(gradientAngle.toDouble())) * 1000).toFloat(),
                            ),
                        ),
                    ),
                )
            }
            Row(Modifier.fillMaxWidth().padding(15.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    SpacePalette.accent.mix(Color.White, 0.30f),
                                    SpacePalette.accent.mix(Color.Black, 0.24f),
                                ),
                            ),
                        )
                        .border(2.dp, Color.White.copy(alpha = 0.30f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (!user?.avatarUrl.isNullOrBlank()) {
                        AsyncImage(user?.avatarUrl, null, modifier = Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                    } else {
                        Text(user?.username?.take(1)?.uppercase() ?: "S", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Black)
                    }
                }
                Column(Modifier.padding(start = 12.dp)) {
                    Text(user?.displayName ?: user?.username ?: "Space user", color = SpacePalette.text, fontSize = 18.sp, fontWeight = FontWeight.Black)
                    Text("@${user?.username ?: "username"}", color = SpacePalette.secondary, fontSize = 13.sp)
                }
            }
            user?.bio?.takeIf { it.isNotBlank() }?.let {
                Text(it, color = SpacePalette.secondary, fontSize = 13.sp, modifier = Modifier.padding(start = 15.dp, end = 15.dp, bottom = 14.dp))
            }
            user?.pronouns?.takeIf { it.isNotBlank() }?.let {
                Text(it, color = SpacePalette.secondary, fontSize = 12.sp, modifier = Modifier.padding(start = 15.dp, end = 15.dp, bottom = 12.dp))
            }
            user?.note?.let { note ->
                if (note.emoji?.isNotBlank() == true || note.text.isNotBlank()) {
                    Text(
                        listOfNotNull(note.emoji?.takeIf(String::isNotBlank), note.text.takeIf(String::isNotBlank)).joinToString(" "),
                        color = SpacePalette.text,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(start = 15.dp, end = 15.dp, bottom = 10.dp),
                    )
                }
                note.customEmojiUrl?.takeIf(String::isNotBlank)?.let { emojiUrl ->
                    val imageUrl = if (emojiUrl.startsWith("/")) "${serverUrl.trimEnd('/')}$emojiUrl" else emojiUrl
                    AsyncImage(
                        model = imageUrl,
                        contentDescription = note.customEmojiName ?: "Custom note emoji",
                        modifier = Modifier.size(36.dp).padding(start = 12.dp, bottom = 4.dp),
                    )
                }
                note.songName?.takeIf(String::isNotBlank)?.let { songName ->
                    Text(
                        listOfNotNull("♫ $songName", note.songArtists?.takeIf(String::isNotBlank)).joinToString(" · "),
                        color = SpacePalette.secondary,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(start = 15.dp, end = 15.dp, bottom = 8.dp),
                    )
                }
                note.gif?.takeIf(String::isNotBlank)?.let { gif ->
                    val imageUrl = if (gif.startsWith("/")) "${serverUrl.trimEnd('/')}$gif" else gif
                    AsyncImage(
                        model = imageUrl,
                        contentDescription = "Profile note GIF",
                        modifier = Modifier.fillMaxWidth().height(150.dp).padding(horizontal = 12.dp, vertical = 6.dp),
                        contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                    )
                }
            }
        }
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButtonLike("Edit profile", { editProfile = true }, modifier = Modifier.fillMaxWidth())
            TextButtonLike(
                if (user?.note != null) "Edit note" else "Set a note",
                {
                    noteText = user?.note?.text.orEmpty()
                    noteEmoji = user?.note?.emoji.orEmpty()
                    noteGif = user?.note?.gif.orEmpty()
                    noteDuration = user?.note?.duration ?: "1day"
                    noteCustomMinutes = user?.note?.customDurationMinutes?.toString() ?: "60"
                    editNote = true
                },
                modifier = Modifier.fillMaxWidth(),
            )
            ProfileAction(Icons.Rounded.Star, "Saved messages", "Your private bookmarks", onOpenSavedMessages)
            ProfileAction(Icons.Rounded.Explore, "Friends’ notes", "See activity and react to notes", onOpenNoteActivity)
            ProfileAction(Icons.Rounded.ChatBubbleOutline, "Help & support", "Submit and follow up on tickets", onOpenSupport)
            ProfileAction(Icons.Rounded.Settings, "Settings", "Account, appearance, chat and privacy", onOpenSettings)
        }
        Spacer(Modifier.height(16.dp))
        TextButtonLike("Log out", onLogout, modifier = Modifier.padding(16.dp))
    }
    if (editProfile) {
        AlertDialog(
            onDismissRequest = { editProfile = false },
            title = { Text("Edit profile") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = displayName,
                        onValueChange = { if (it.length <= 32) displayName = it },
                        label = { Text("Display name") },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = bio,
                        onValueChange = { if (it.length <= 190) bio = it },
                        label = { Text("About me") },
                        minLines = 2,
                        maxLines = 4,
                    )
                    OutlinedTextField(
                        value = pronouns,
                        onValueChange = { if (it.length <= 50) pronouns = it },
                        label = { Text("Pronouns") },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = gradientColor1,
                        onValueChange = { if (it.length <= 7) gradientColor1 = it },
                        label = { Text("Card gradient · first color (#RRGGBB)") },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = gradientColor2,
                        onValueChange = { if (it.length <= 7) gradientColor2 = it },
                        label = { Text("Card gradient · second color (#RRGGBB)") },
                        singleLine = true,
                    )
                    Text("Gradient angle · ${gradientAngle.toInt()}°", color = SpacePalette.secondary, fontSize = 12.sp)
                    Slider(value = gradientAngle, onValueChange = { gradientAngle = it }, valueRange = 0f..360f)
                    TextButtonLike(
                        avatarUri?.lastPathSegment?.let { "Avatar selected: $it" } ?: "Choose avatar",
                        { avatarPicker.launch("image/*") },
                    )
                    TextButtonLike(
                        bannerUri?.lastPathSegment?.let { "Banner selected: $it" } ?: "Choose banner",
                        { bannerPicker.launch("image/*") },
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onEditProfile(
                        displayName.trim(),
                        bio.trim(),
                        pronouns.trim(),
                        gradientColor1.trim(),
                        gradientColor2.trim(),
                        gradientAngle.toInt(),
                        avatarUri,
                        bannerUri,
                    )
                    editProfile = false
                }, enabled = displayName.isNotBlank() &&
                    Regex("^#[0-9A-Fa-f]{6}$").matches(gradientColor1) &&
                    Regex("^#[0-9A-Fa-f]{6}$").matches(gradientColor2)) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editProfile = false }) { Text("Cancel") } },
            containerColor = SpacePalette.panel,
        )
    }
    if (editNote) {
        AlertDialog(
            onDismissRequest = { editNote = false },
            title = { Text(if (user?.note == null) "Set a note" else "Edit note") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = noteText,
                        onValueChange = { if (it.length <= 150) noteText = it },
                        label = { Text("Note") },
                        minLines = 2,
                        maxLines = 4,
                    )
                    OutlinedTextField(
                        value = noteEmoji,
                        onValueChange = { if (it.length <= 16) noteEmoji = it },
                        label = { Text("Emoji (optional)") },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = noteGif,
                        onValueChange = { if (it.length <= 2048) noteGif = it },
                        label = { Text("GIF URL (optional)") },
                        singleLine = true,
                    )
                    Text("Visible for", color = SpacePalette.secondary, fontSize = 12.sp)
                    if (user?.note?.songName != null || user?.note?.customEmojiUrl != null) {
                        Text(
                            "Attached song and custom emoji remain with this note when edited.",
                            color = SpacePalette.secondary,
                            fontSize = 11.sp,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("1hour", "4hours", "1day", "custom", "manual").forEach { duration ->
                            TextButton(onClick = { noteDuration = duration }) {
                                Text(
                                    when (duration) {
                                        "1hour" -> "1h"
                                        "4hours" -> "4h"
                                        "1day" -> "1 day"
                                        "custom" -> "Custom"
                                        else -> "Never"
                                    },
                                    color = if (noteDuration == duration) SpacePalette.accentBright else SpacePalette.secondary,
                                    fontSize = 11.sp,
                                )
                            }
                        }
                    }
                    if (noteDuration == "custom") {
                        OutlinedTextField(
                            value = noteCustomMinutes,
                            onValueChange = { value ->
                                if (value.length <= 6 && value.all(Char::isDigit)) noteCustomMinutes = value
                            },
                            label = { Text("Duration in minutes (1-527040)") },
                            singleLine = true,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onUpdateMyNote(
                            noteText.trim(),
                            noteEmoji.trim(),
                            noteGif.trim(),
                            noteDuration,
                            if (noteDuration == "custom") noteCustomMinutes.toIntOrNull() else null,
                        )
                        editNote = false
                    },
                    enabled = (
                        noteText.isNotBlank() ||
                            noteEmoji.isNotBlank() ||
                            noteGif.isNotBlank() ||
                            user?.note?.customEmojiUrl != null ||
                            user?.note?.songName != null
                        ) &&
                        (noteDuration != "custom" || noteCustomMinutes.toIntOrNull()?.let { it in 1..527040 } == true),
                ) { Text("Save") }
            },
            dismissButton = {
                Row {
                    if (user?.note != null) {
                        TextButton(onClick = {
                            onDeleteMyNote()
                            editNote = false
                        }) { Text("Delete", color = SpacePalette.danger) }
                    }
                    TextButton(onClick = { editNote = false }) { Text("Cancel") }
                }
            },
            containerColor = SpacePalette.panel,
        )
    }
}

private fun colorFromHex(value: String, fallback: Color): Color {
    val hex = value.removePrefix("#")
    val parsed = if (hex.length == 6) hex.toLongOrNull(16) else null
    if (parsed == null) return fallback
    return Color(
        red = ((parsed shr 16) and 0xFF).toFloat() / 255f,
        green = ((parsed shr 8) and 0xFF).toFloat() / 255f,
        blue = (parsed and 0xFF).toFloat() / 255f,
    )
}

@Composable
private fun SavedMessagesScreen(
    messages: List<SavedMessageSummary>,
    onBack: () -> Unit,
    onRemove: (String, String) -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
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
                }
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButtonLike("Back", onBack)
            Text("Saved messages", color = SpacePalette.text, fontSize = 17.sp, fontWeight = FontWeight.Black)
        }
        if (messages.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Messages you save will appear here.", color = SpacePalette.secondary, fontSize = 13.sp)
            }
        } else {
            LazyColumn(
                contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(messages, key = { it.id.ifBlank { it.messageId } }) { saved ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                Brush.verticalGradient(
                                    listOf(SpacePalette.surface.copy(alpha = 0.58f), SpacePalette.panel.copy(alpha = 0.95f)),
                                ),
                            )
                            .border(1.dp, SpacePalette.border, RoundedCornerShape(14.dp))
                            .padding(12.dp),
                    ) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(saved.roomLabel, color = SpacePalette.accentBright, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                Text("From ${saved.senderName}", color = SpacePalette.secondary, fontSize = 11.sp)
                                Text(saved.preview, color = SpacePalette.text, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
                            }
                            TextButton(onClick = { onRemove(saved.messageId, saved.kind) }) {
                                Text("Remove", color = SpacePalette.danger, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileAction(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(
                Brush.verticalGradient(
                    listOf(SpacePalette.surfaceHover.copy(alpha = 0.55f), SpacePalette.panel.copy(alpha = 0.94f)),
                ),
            )
            .border(1.dp, SpacePalette.border, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = SpacePalette.accentBright)
        Column(Modifier.padding(start = 12.dp)) {
            Text(title, color = SpacePalette.text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Text(subtitle, color = SpacePalette.secondary, fontSize = 11.sp)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SpaceEventsSheet(
    events: List<SpaceEventSummary>,
    loading: Boolean,
    currentUserId: String?,
    canCreateEvents: Boolean,
    canManageEvents: Boolean,
    onDismiss: () -> Unit,
    onCreate: (String, String, String, Long, Long?) -> Unit,
    onUpdate: (String, String, String, String, Long, Long?) -> Unit,
    onRespond: (String, Boolean) -> Unit,
    onDelete: (String) -> Unit,
) {
    val context = LocalContext.current
    var creating by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var location by remember { mutableStateOf("") }
    var startsAt by remember {
        mutableLongStateOf(
            Calendar.getInstance().apply {
                add(Calendar.HOUR_OF_DAY, 1)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        )
    }
    var endsAt by remember { mutableStateOf<Long?>(null) }
    var editingEvent by remember { mutableStateOf<SpaceEventSummary?>(null) }
    var editName by remember { mutableStateOf("") }
    var editDescription by remember { mutableStateOf("") }
    var editLocation by remember { mutableStateOf("") }
    var editStartsAt by remember { mutableLongStateOf(0L) }
    var editEndsAt by remember { mutableStateOf<Long?>(null) }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = SpacePalette.panel) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Space events", color = SpacePalette.text, fontSize = 19.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                if (canCreateEvents) TextButton(onClick = { creating = true }) { Text("Create") }
            }
            if (loading) {
                Box(Modifier.fillMaxWidth().padding(vertical = 28.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = SpacePalette.accent)
                }
            } else if (events.isEmpty()) {
                Text("No upcoming events", color = SpacePalette.secondary, fontSize = 13.sp, modifier = Modifier.padding(vertical = 18.dp))
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().height(360.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    items(events, key = { it.id }) { event ->
                        Surface(
                            color = SpacePalette.surface,
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Column(Modifier.fillMaxWidth().padding(13.dp)) {
                                Text(event.name, color = SpacePalette.text, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                Text(
                                    SimpleDateFormat("EEE, MMM d 'at' h:mm a", Locale.getDefault()).format(Date(event.startsAt)),
                                    color = SpacePalette.accentBright,
                                    fontSize = 12.sp,
                                    modifier = Modifier.padding(top = 4.dp),
                                )
                                event.endsAt?.let { end ->
                                    Text(
                                        "Ends ${SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(end))}",
                                        color = SpacePalette.secondary,
                                        fontSize = 11.sp,
                                    )
                                }
                                if (event.location.isNotBlank()) {
                                    Text(event.location, color = SpacePalette.secondary, fontSize = 12.sp, modifier = Modifier.padding(top = 3.dp))
                                }
                                if (event.description.isNotBlank()) {
                                    Text(event.description, color = SpacePalette.secondary, fontSize = 12.sp, modifier = Modifier.padding(top = 5.dp))
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    TextButton(onClick = {
                                        onRespond(event.id, currentUserId !in event.interestedUserIds)
                                    }) {
                                        Text(
                                            if (currentUserId in event.interestedUserIds) "Interested · ${event.interestedUserIds.size}" else "I'm interested · ${event.interestedUserIds.size}",
                                            color = if (currentUserId in event.interestedUserIds) SpacePalette.accentBright else SpacePalette.secondary,
                                        )
                                    }
                                    Spacer(Modifier.weight(1f))
                                    if (currentUserId == event.createdBy || canManageEvents) {
                                        TextButton(onClick = {
                                            editingEvent = event
                                            editName = event.name
                                            editDescription = event.description
                                            editLocation = event.location
                                            editStartsAt = event.startsAt
                                            editEndsAt = event.endsAt
                                        }) {
                                            Text("Edit", color = SpacePalette.accentBright)
                                        }
                                        TextButton(onClick = { onDelete(event.id) }) {
                                            Text("Cancel event", color = SpacePalette.danger)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (creating) {
        AlertDialog(
            onDismissRequest = { creating = false },
            title = { Text("Create an event") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { if (it.length <= 100) name = it },
                        label = { Text("Event name") },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = location,
                        onValueChange = { if (it.length <= 200) location = it },
                        label = { Text("Location (optional)") },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = description,
                        onValueChange = { if (it.length <= 2000) description = it },
                        label = { Text("Description (optional)") },
                        minLines = 2,
                        maxLines = 4,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = {
                            val calendar = Calendar.getInstance().apply { timeInMillis = startsAt }
                            android.app.DatePickerDialog(
                                context,
                                { _, year, month, day ->
                                    calendar.set(year, month, day)
                                    startsAt = calendar.timeInMillis
                                },
                                calendar.get(Calendar.YEAR),
                                calendar.get(Calendar.MONTH),
                                calendar.get(Calendar.DAY_OF_MONTH),
                            ).show()
                        }) { Text("Choose date") }
                        TextButton(onClick = {
                            val calendar = Calendar.getInstance().apply { timeInMillis = startsAt }
                            android.app.TimePickerDialog(
                                context,
                                { _, hour, minute ->
                                    calendar.set(Calendar.HOUR_OF_DAY, hour)
                                    calendar.set(Calendar.MINUTE, minute)
                                    startsAt = calendar.timeInMillis
                                },
                                calendar.get(Calendar.HOUR_OF_DAY),
                                calendar.get(Calendar.MINUTE),
                                android.text.format.DateFormat.is24HourFormat(context),
                            ).show()
                        }) { Text(SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(Date(startsAt))) }
                    }
                }
                OptionalEventEndPicker(startsAt, endsAt) { endsAt = it }
            },
            confirmButton = {
                TextButton(
                    enabled = name.isNotBlank() && startsAt > System.currentTimeMillis() &&
                        (endsAt == null || endsAt!! > startsAt),
                    onClick = {
                        onCreate(name.trim(), description.trim(), location.trim(), startsAt, endsAt)
                        name = ""
                        description = ""
                        location = ""
                        endsAt = null
                        creating = false
                    },
                ) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { creating = false }) { Text("Cancel") } },
            containerColor = SpacePalette.panel,
        )
    }
    editingEvent?.let { event ->
        AlertDialog(
            onDismissRequest = { editingEvent = null },
            title = { Text("Edit event") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = editName,
                        onValueChange = { if (it.length <= 100) editName = it },
                        label = { Text("Event name") },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = editLocation,
                        onValueChange = { if (it.length <= 200) editLocation = it },
                        label = { Text("Location (optional)") },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = editDescription,
                        onValueChange = { if (it.length <= 2000) editDescription = it },
                        label = { Text("Description (optional)") },
                        minLines = 2,
                        maxLines = 4,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = {
                            val calendar = Calendar.getInstance().apply { timeInMillis = editStartsAt }
                            android.app.DatePickerDialog(
                                context,
                                { _, year, month, day ->
                                    calendar.set(year, month, day)
                                    editStartsAt = calendar.timeInMillis
                                },
                                calendar.get(Calendar.YEAR),
                                calendar.get(Calendar.MONTH),
                                calendar.get(Calendar.DAY_OF_MONTH),
                            ).show()
                        }) { Text("Choose date") }
                        TextButton(onClick = {
                            val calendar = Calendar.getInstance().apply { timeInMillis = editStartsAt }
                            android.app.TimePickerDialog(
                                context,
                                { _, hour, minute ->
                                    calendar.set(Calendar.HOUR_OF_DAY, hour)
                                    calendar.set(Calendar.MINUTE, minute)
                                    editStartsAt = calendar.timeInMillis
                                },
                                calendar.get(Calendar.HOUR_OF_DAY),
                                calendar.get(Calendar.MINUTE),
                                android.text.format.DateFormat.is24HourFormat(context),
                            ).show()
                        }) {
                            Text(SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(Date(editStartsAt)))
                        }
                    }
                    OptionalEventEndPicker(editStartsAt, editEndsAt) { editEndsAt = it }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = editName.isNotBlank() && editStartsAt > System.currentTimeMillis() &&
                        (editEndsAt == null || editEndsAt!! > editStartsAt),
                    onClick = {
                        onUpdate(event.id, editName.trim(), editDescription.trim(), editLocation.trim(), editStartsAt, editEndsAt)
                        editingEvent = null
                    },
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editingEvent = null }) { Text("Cancel") } },
            containerColor = SpacePalette.panel,
        )
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun MembersDrawer(
    members: List<SpaceUser>,
    spaceId: String?,
    permissions: Int,
    currentUserId: String?,
    onClose: () -> Unit,
    onMessageMember: (SpaceUser) -> Unit,
    onBlockUser: (String) -> Unit,
    onKickMember: (String, String) -> Unit,
    onBanMember: (String, String) -> Unit,
    onTimeoutMember: (String, String, Int) -> Unit,
    roles: List<SpaceRoleSummary>,
    onSetMemberRoles: (String, String, List<String>) -> Unit,
    onSetNickname: (String, String, String) -> Unit,
) {
    var selectedMember by remember { mutableStateOf<SpaceUser?>(null) }
    var pendingBlock by remember { mutableStateOf<SpaceUser?>(null) }
    var pendingModeration by remember { mutableStateOf<Pair<SpaceUser, String>?>(null) }
    Column(
        modifier = Modifier
            .fillMaxHeight()
            .width(300.dp)
            .background(
                Brush.horizontalGradient(
                    listOf(
                        SpacePalette.panel.mix(Color.White, if (SpacePalette.isLight) 0.28f else 0.04f),
                        SpacePalette.panel,
                        SpacePalette.surface.copy(alpha = 0.97f),
                    ),
                ),
            )
            .border(1.dp, SpacePalette.glassBorder, RoundedCornerShape(topStart = 18.dp, bottomStart = 18.dp))
            .clip(RoundedCornerShape(topStart = 18.dp, bottomStart = 18.dp))
            .padding(horizontal = 12.dp),
    ) {
        Row(Modifier.fillMaxWidth().height(58.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Members · ${members.size}", color = SpacePalette.text, fontWeight = FontWeight.Black, fontSize = 16.sp, modifier = Modifier.weight(1f))
            TextButtonLike("Close", onClose)
        }
        val online = members.filter { it.status != "offline" }
        val offline = members.filter { it.status == "offline" }
        LazyColumn {
            if (online.isNotEmpty()) item { MemberGroupLabel("ONLINE — ${online.size}") }
            items(online) { MemberRow(it, onClick = { selectedMember = it }) }
            if (offline.isNotEmpty()) item { MemberGroupLabel("OFFLINE — ${offline.size}") }
            items(offline) { MemberRow(it, onClick = { selectedMember = it }) }
        }
    }
    selectedMember?.let { member ->
        var selectedRoleIds by remember(member.id) { mutableStateOf(member.roleIds) }
        androidx.compose.material3.ModalBottomSheet(
            onDismissRequest = { selectedMember = null },
            containerColor = SpacePalette.panel,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.size(76.dp).background(SpacePalette.raised, CircleShape), contentAlignment = Alignment.Center) {
                    Text((member.displayName ?: member.username).take(1).uppercase(), color = SpacePalette.accentBright, fontSize = 25.sp, fontWeight = FontWeight.Bold)
                }
                Text(member.displayName ?: member.username, color = SpacePalette.text, fontSize = 19.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp))
                Text("@${member.username}", color = SpacePalette.secondary, fontSize = 13.sp)
                member.bio?.takeIf { it.isNotBlank() }?.let {
                    Text(it, color = SpacePalette.secondary, fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp))
                }
                Button(onClick = { onMessageMember(member); selectedMember = null }, modifier = Modifier.fillMaxWidth().padding(top = 18.dp)) {
                    Text("Message")
                }
                TextButtonLike(
                    "Block user",
                    { pendingBlock = member; selectedMember = null },
                    modifier = Modifier.fillMaxWidth(),
                    color = SpacePalette.danger,
                )
                val canKick = (permissions and (1 shl 12)) != 0
                val canBan = (permissions and (1 shl 13)) != 0
                val canTimeout = (permissions and (1 shl 27)) != 0
                val canChangeOwnNickname = member.id == currentUserId && (permissions and (1 shl 10)) != 0
                val canManageNicknames = member.id != currentUserId && (permissions and (1 shl 11)) != 0
                if (spaceId != null && (canChangeOwnNickname || canManageNicknames)) {
                    var nicknameDraft by remember(member.id, member.nickname) { mutableStateOf(member.nickname.orEmpty()) }
                    OutlinedTextField(
                        value = nicknameDraft,
                        onValueChange = { nicknameDraft = it.take(32) },
                        label = { Text("Space nickname") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        onClick = {
                            onSetNickname(spaceId, member.id, nicknameDraft.trim())
                            selectedMember = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Save nickname") }
                }
                if (spaceId != null && member.id != currentUserId) {
                    if (canKick) {
                        TextButtonLike(
                            "Kick from Space",
                            { pendingModeration = member to "kick"; selectedMember = null },
                            modifier = Modifier.fillMaxWidth(),
                            color = SpacePalette.warning,
                        )
                    }
                    if (canBan) {
                        TextButtonLike(
                            "Ban from Space",
                            { pendingModeration = member to "ban"; selectedMember = null },
                            modifier = Modifier.fillMaxWidth(),
                            color = SpacePalette.danger,
                        )
                    }
                    if (canTimeout) {
                        TextButtonLike(
                            "Timeout for 1 hour",
                            { pendingModeration = member to "timeout"; selectedMember = null },
                            modifier = Modifier.fillMaxWidth(),
                            color = SpacePalette.warning,
                        )
                    }
                }
                if (spaceId != null && (permissions and (1 shl 16)) != 0) {
                    Text("Roles", color = SpacePalette.text, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 12.dp))
                    roles.filterNot { it.id == "everyone" }.forEach { role ->
                        val checked = role.id in selectedRoleIds
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                selectedRoleIds = if (checked) selectedRoleIds - role.id else selectedRoleIds + role.id
                            },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { selected ->
                                    selectedRoleIds = if (selected) selectedRoleIds + role.id else selectedRoleIds - role.id
                                },
                            )
                            Text(role.name, color = SpacePalette.text, fontSize = 13.sp)
                        }
                    }
                    Button(
                        onClick = {
                            onSetMemberRoles(spaceId, member.id, selectedRoleIds.toList())
                            selectedMember = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Save roles")
                    }
                }
            }
        }
    }
    pendingBlock?.let { member ->
        AlertDialog(
            onDismissRequest = { pendingBlock = null },
            title = { Text("Block @${member.username}?") },
            text = { Text("They will no longer be able to message you. You can unblock them later in Privacy & Safety settings.") },
            confirmButton = {
                TextButton(onClick = {
                    onBlockUser(member.id)
                    pendingBlock = null
                }) { Text("Block", color = SpacePalette.danger) }
            },
            dismissButton = { TextButton(onClick = { pendingBlock = null }) { Text("Cancel") } },
            containerColor = SpacePalette.panel,
        )
    }
    pendingModeration?.let { (member, action) ->
        val actionName = when (action) {
            "kick" -> "Kick"
            "ban" -> "Ban"
            else -> "Timeout"
        }
        AlertDialog(
            onDismissRequest = { pendingModeration = null },
            title = { Text("$actionName @${member.username}?") },
            text = {
                Text(
                    when (action) {
                        "kick" -> "They will be removed from this Space and may rejoin if they have an invite."
                        "ban" -> "They will be removed and blocked from rejoining this Space."
                        else -> "They will be unable to send messages for one hour."
                    }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val targetSpaceId = spaceId
                    if (targetSpaceId != null) {
                        when (action) {
                            "kick" -> onKickMember(targetSpaceId, member.id)
                            "ban" -> onBanMember(targetSpaceId, member.id)
                            else -> onTimeoutMember(targetSpaceId, member.id, 60)
                        }
                    }
                    pendingModeration = null
                }) { Text(actionName, color = if (action == "ban") SpacePalette.danger else SpacePalette.accentBright) }
            },
            dismissButton = { TextButton(onClick = { pendingModeration = null }) { Text("Cancel") } },
            containerColor = SpacePalette.panel,
        )
    }
}

@Composable
private fun MemberGroupLabel(label: String) {
    Text(label, color = SpacePalette.secondary, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp))
}

@Composable
private fun OptionalEventEndPicker(
    startsAt: Long,
    endsAt: Long?,
    onChange: (Long?) -> Unit,
) {
    val context = LocalContext.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = {
            val initial = endsAt ?: (startsAt + 60 * 60 * 1000L)
            val calendar = Calendar.getInstance().apply { timeInMillis = initial }
            android.app.DatePickerDialog(
                context,
                { _, year, month, day ->
                    calendar.set(year, month, day)
                    onChange(calendar.timeInMillis)
                },
                calendar.get(Calendar.YEAR),
                calendar.get(Calendar.MONTH),
                calendar.get(Calendar.DAY_OF_MONTH),
            ).show()
        }) {
            Text(
                endsAt?.let { "Ends ${SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(Date(it))}" }
                    ?: "Add end time",
            )
        }
        if (endsAt != null) {
            TextButton(onClick = {
                val calendar = Calendar.getInstance().apply { timeInMillis = endsAt }
                android.app.TimePickerDialog(
                    context,
                    { _, hour, minute ->
                        calendar.set(Calendar.HOUR_OF_DAY, hour)
                        calendar.set(Calendar.MINUTE, minute)
                        onChange(calendar.timeInMillis)
                    },
                    calendar.get(Calendar.HOUR_OF_DAY),
                    calendar.get(Calendar.MINUTE),
                    android.text.format.DateFormat.is24HourFormat(context),
                ).show()
            }) { Text("Time") }
            TextButton(onClick = { onChange(null) }) { Text("Clear") }
        }
    }
    if (endsAt != null && endsAt <= startsAt) {
        Text("End time must be after the start.", color = SpacePalette.danger, fontSize = 11.sp)
    }
}

@Composable
private fun MemberRow(member: SpaceUser, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(30.dp).background(SpacePalette.raised, CircleShape), contentAlignment = Alignment.Center) {
            Text((member.displayName ?: member.username).take(1).uppercase(), color = SpacePalette.accentBright, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
        Column(Modifier.padding(start = 9.dp)) {
            Text(member.displayName ?: member.username, color = SpacePalette.text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Text("@${member.username}", color = SpacePalette.secondary, fontSize = 10.sp)
        }
    }
}

@Composable
private fun ActiveVoiceStrip(call: ActiveVoiceSummary, onExpand: () -> Unit, onMute: () -> Unit, onDisconnect: () -> Unit) {
    var now by remember(call.id) { mutableLongStateOf(System.currentTimeMillis()) }
    androidx.compose.runtime.LaunchedEffect(call.id) {
        while (true) {
            now = System.currentTimeMillis()
            kotlinx.coroutines.delay(1000)
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    listOf(
                        SpacePalette.surfaceHover.mix(Color.White, 0.10f),
                        SpacePalette.surface,
                        SpacePalette.panel,
                    ),
                ),
            )
            .drawWithContent {
                drawContent()
                drawLine(
                    color = SpacePalette.accent,
                    start = Offset(0f, 0f),
                    end = Offset(size.width, 0f),
                    strokeWidth = 2.dp.toPx(),
                )
            }
            .clickable(onClick = onExpand)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AeroTile(size = 34.dp, shape = RoundedCornerShape(10.dp)) {
            Icon(
                if (call.isCall) Icons.Rounded.VideoCall else Icons.Rounded.VolumeUp,
                null,
                tint = SpacePalette.success,
                modifier = Modifier.size(18.dp),
            )
        }
        Column(Modifier.weight(1f).padding(start = 9.dp)) {
            Text(call.title, color = SpacePalette.text, fontSize = 12.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${call.participants.size} connected · ${elapsed(call.startedAt, now)}", color = SpacePalette.success, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
        }
        IconButton(onClick = onMute, modifier = Modifier.size(38.dp)) {
            Icon(if (call.muted) Icons.Rounded.MicOff else Icons.Rounded.Mic, "Mute toggle", tint = SpacePalette.text, modifier = Modifier.size(19.dp))
        }
        IconButton(onClick = onDisconnect, modifier = Modifier.size(38.dp)) {
            Icon(Icons.Rounded.CallEnd, "Disconnect", tint = SpacePalette.danger, modifier = Modifier.size(19.dp))
        }
    }
}

@Composable
private fun ActiveCallOverlay(
    call: ActiveVoiceSummary,
    onMute: () -> Unit,
    onDeafen: () -> Unit,
    onCamera: () -> Unit,
    onFlipCamera: () -> Unit,
    onAudioOutput: () -> Unit,
    onMinimize: () -> Unit,
    onHangup: () -> Unit,
    onLeaveVoice: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        SpacePalette.background.mix(Color.Black, 0.50f),
                        SpacePalette.panel.mix(Color.Black, 0.34f),
                        SpacePalette.background.mix(Color.Black, 0.62f),
                    ),
                ),
            )
            .padding(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(if (call.isCall) "Call" else "Voice channel", color = SpacePalette.secondary, fontSize = 13.sp, modifier = Modifier.weight(1f))
            TextButtonLike("Minimize", onMinimize)
        }
        Spacer(Modifier.weight(1f))
        Text(call.title, color = SpacePalette.text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text("${call.participants.size} connected · ${elapsed(call.startedAt)}", color = SpacePalette.secondary, fontSize = 13.sp)
        Text(
            "DTLS-SRTP media · identity not verified · signaling relayed by Space",
            color = SpacePalette.secondary,
            fontSize = 10.sp,
            maxLines = 2,
            modifier = Modifier.padding(top = 5.dp),
        )
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth().padding(top = 18.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 16.dp),
        ) {
            call.localVideo?.let { local ->
                item(key = "local-video") {
                    Column(
                        modifier = Modifier.fillMaxWidth().background(SpacePalette.panel, RoundedCornerShape(18.dp)).padding(10.dp),
                    ) {
                        RemoteVideoTile(
                            track = local.track,
                            eglContext = local.eglContext,
                            modifier = Modifier.fillMaxWidth().height(220.dp),
                        )
                        Text("You", color = SpacePalette.text, fontSize = 12.sp, modifier = Modifier.padding(top = 7.dp))
                    }
                }
            }
            items(call.participants) { member ->
                val stream = call.videoStreams[member.id]
                if (stream != null) {
                    Column(
                        modifier = Modifier.fillMaxWidth().background(SpacePalette.panel, RoundedCornerShape(18.dp)).padding(10.dp),
                    ) {
                        RemoteVideoTile(
                            track = stream.track,
                            eglContext = stream.eglContext,
                            modifier = Modifier.fillMaxWidth().height(220.dp),
                        )
                        Text(
                            member.displayName ?: member.username,
                            color = SpacePalette.text,
                            fontSize = 14.sp,
                            modifier = Modifier.padding(start = 4.dp, top = 8.dp),
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth().background(SpacePalette.panel, RoundedCornerShape(18.dp)).padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(56.dp).background(SpacePalette.raised, CircleShape), contentAlignment = Alignment.Center) {
                            Text((member.displayName ?: member.username).take(1).uppercase(), color = SpacePalette.accentBright, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        }
                        Text(member.displayName ?: member.username, color = SpacePalette.text, fontSize = 14.sp, modifier = Modifier.weight(1f).padding(start = 12.dp))
                        if (member.speaking) Text("Speaking", color = SpacePalette.success, fontSize = 11.sp)
                        else Text(member.status, color = SpacePalette.secondary, fontSize = 11.sp)
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            CallControl(if (call.muted) "Unmute" else "Mute", if (call.muted) Icons.Rounded.MicOff else Icons.Rounded.Mic, onMute)
            CallControl(if (call.deafened) "Undeafen" else "Deafen", if (call.deafened) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp, onDeafen)
            CallControl(if (call.cameraOn) "Camera off" else "Camera on", Icons.Rounded.VideoCall, onCamera)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            CallControl("Flip", Icons.Rounded.FlipCameraAndroid, onFlipCamera)
            CallControl("Audio: ${call.audioOutput}", Icons.Rounded.VolumeUp, onAudioOutput)
            Button(
                onClick = if (call.isCall) onHangup else onLeaveVoice,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = SpacePalette.danger),
            ) { Text("End") }
        }
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun RemoteVideoTile(track: VideoTrack, eglContext: org.webrtc.EglBase.Context, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val renderer = androidx.compose.runtime.remember(track, eglContext) { SurfaceViewRenderer(context) }
    DisposableEffect(track, renderer) {
        renderer.init(eglContext, null)
        renderer.setEnableHardwareScaler(true)
        renderer.setMirror(false)
        track.addSink(renderer)
        onDispose {
            track.removeSink(renderer)
            renderer.release()
        }
    }
    AndroidView(factory = { renderer }, modifier = modifier.clip(RoundedCornerShape(14.dp)))
}

@Composable
private fun CallControl(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(onClick = onClick, modifier = Modifier.size(56.dp).background(SpacePalette.raised, CircleShape)) {
            Icon(icon, label, tint = SpacePalette.text)
        }
        Text(label, color = SpacePalette.secondary, fontSize = 10.sp)
    }
}

@Composable
private fun IncomingCallOverlay(call: IncomingCallSummary, onAccept: () -> Unit, onDecline: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        SpacePalette.background.mix(Color.Black, 0.45f),
                        SpacePalette.panel.mix(Color.Black, 0.30f),
                        SpacePalette.background.mix(Color.Black, 0.60f),
                    ),
                ),
            )
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(if (call.media == "video") "Incoming video call" else "Incoming call", color = SpacePalette.secondary, fontSize = 14.sp)
        Spacer(Modifier.height(15.dp))
        Box(Modifier.size(90.dp).background(SpacePalette.raised, CircleShape), contentAlignment = Alignment.Center) {
            Text((call.caller.displayName ?: call.caller.username).take(1).uppercase(), color = SpacePalette.accentBright, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        }
        Text(call.caller.displayName ?: call.caller.username, color = SpacePalette.text, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 15.dp))
        Spacer(Modifier.height(32.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Button(onClick = onDecline, shape = CircleShape, colors = ButtonDefaults.buttonColors(containerColor = SpacePalette.danger)) { Text("Decline") }
            Button(onClick = onAccept, shape = CircleShape, colors = ButtonDefaults.buttonColors(containerColor = SpacePalette.success)) { Text("Accept") }
        }
    }
}

@Composable
private fun SpaceTextDialog(title: String, label: String, action: String, onDismiss: () -> Unit, onSubmit: (String) -> Unit) {
    var value by remember(title) { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                label = { Text(label) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = SpacePalette.text,
                    unfocusedTextColor = SpacePalette.text,
                    focusedBorderColor = SpacePalette.accent,
                    unfocusedBorderColor = SpacePalette.border,
                ),
            )
        },
        confirmButton = { TextButton(onClick = { if (value.isNotBlank()) onSubmit(value.trim()) }, enabled = value.isNotBlank()) { Text(action) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        containerColor = SpacePalette.panel,
    )
}

@Composable
private fun TextButtonLike(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = SpacePalette.accentBright,
) {
    Text(text, color = color, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = modifier.clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 8.dp))
}

private fun elapsed(startedAt: Long, now: Long = System.currentTimeMillis()): String {
    val seconds = ((now - startedAt) / 1000).coerceAtLeast(0)
    return "%d:%02d".format(seconds / 60, seconds % 60)
}
