package app.space.mobile.ui

import android.Manifest
import android.os.Build
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.height
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.space.mobile.ui.screens.AuthScreen
import app.space.mobile.ui.screens.KeyUnlockScreen
import app.space.mobile.ui.screens.OnboardingScreen
import app.space.mobile.ui.screens.WorkspaceScreen
import app.space.mobile.ui.theme.SpaceBackdrop
import app.space.mobile.ui.theme.SpacePalette

@Composable
fun SpaceApp(state: SpaceUiState, actions: SpaceActions) {
    val context = LocalContext.current
    val settings = remember(context) {
        context.getSharedPreferences("space_settings_v2", android.content.Context.MODE_PRIVATE)
    }
    var pendingPermissionAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    val audioPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) pendingPermissionAction?.invoke()
        pendingPermissionAction = null
    }
    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) pendingPermissionAction?.invoke()
        pendingPermissionAction = null
    }
    val bluetoothPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) actions.cycleAudioOutput()
    }
    var notificationPermissionGranted by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < 33 ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        )
    }
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notificationPermissionGranted = granted
        settings.edit().putBoolean("desktopNotifications", granted).apply()
    }

    fun withAudioPermission(action: () -> Unit) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            action()
        } else {
            pendingPermissionAction = action
            audioPermission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    fun withCameraPermission(action: () -> Unit) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            action()
        } else {
            pendingPermissionAction = action
            cameraPermission.launch(Manifest.permission.CAMERA)
        }
    }

    fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT < 33) {
            notificationPermissionGranted = true
            settings.edit().putBoolean("desktopNotifications", true).apply()
        } else if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) {
            notificationPermissionGranted = true
            settings.edit().putBoolean("desktopNotifications", true).apply()
        } else {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    Box(
        modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars),
    ) {
        when {
            state.isLoading -> SpaceBackdrop {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    androidx.compose.foundation.layout.Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("SPACE", color = SpacePalette.accentBright, fontSize = 28.sp, fontWeight = FontWeight.Black, letterSpacing = 4.sp)
                        Spacer(Modifier.height(15.dp))
                        CircularProgressIndicator(color = SpacePalette.accent)
                    }
                }
            }
            !state.isAuthenticated -> AuthScreen(
                isSignUp = state.isSignUp,
                busy = state.authBusy,
                error = state.authError,
                serverUrl = state.serverUrl,
                onSubmit = { identifier, username, password, serverUrl ->
                    if (state.isSignUp) actions.signUp(identifier, username, password, serverUrl)
                    else actions.signIn(identifier, password, serverUrl)
                },
                onModeChange = actions::setSignUpMode,
                onServerUrlChange = actions::setServerUrl,
                recoveryBusy = state.recoveryBusy,
                recoveryError = state.recoveryError,
                recoveryMessage = state.recoveryMessage,
                onRecoverPassword = actions::recoverPassword,
                onClearRecoveryNotice = actions::clearPasswordRecoveryNotice,
            )
            state.needsKeyUnlock -> KeyUnlockScreen(state, actions::unlockKeys)
            state.user != null && !state.user.hasCompletedOnboarding -> OnboardingScreen(
                state = state,
                onComplete = actions::completeOnboarding,
            )
            else -> WorkspaceScreen(
                state = state,
                onDestination = actions::selectDestination,
                onHome = actions::selectHome,
                onCloseConversation = actions::closeConversation,
                onSelectSpace = actions::selectSpace,
                onSelectChannel = actions::selectChannel,
                onOpenConversation = actions::openConversation,
                onCreateGroup = actions::createGroup,
                onInviteGroupMembers = actions::inviteGroupMembers,
                onUpdateGroupSettings = actions::updateGroupSettings,
                onKickGroupMember = actions::kickGroupMember,
                onUpdateGroupRole = actions::updateGroupRole,
                onSetGroupNickname = actions::setGroupNickname,
                onLeaveGroup = actions::leaveGroup,
                onSearchUsers = actions::searchUsers,
                onSearchPublicSpaces = actions::searchPublicSpaces,
                onJoinPublicSpace = actions::joinPublicSpace,
                onLeaveSpace = actions::leaveSpace,
                onSearchGifs = actions::searchGifs,
                onToggleFavoriteGif = actions::toggleFavoriteGif,
                onSendFriendRequest = actions::sendFriendRequest,
                onRespondToFriendRequest = actions::respondToFriendRequest,
                onRemoveFriend = actions::removeFriend,
                onSetFriendNickname = actions::setFriendNickname,
                onRespondToMessageRequest = actions::respondToMessageRequest,
                onSendOneTimeMessage = actions::sendOneTimeMessage,
                onInviteSpace = actions::inviteToSpace,
                onJoinVoice = { spaceId, channelId -> withAudioPermission { actions.joinVoice(spaceId, channelId) } },
                onMessageMember = actions::openMemberMessage,
                onCreateSpace = actions::createSpace,
                onJoinSpace = actions::joinSpace,
                onCreateSpaceChannel = actions::createSpaceChannel,
                onUpdateSpaceChannel = actions::updateSpaceChannel,
                onReorderSpaceChannel = actions::reorderSpaceChannel,
                onReorderSpaceCategory = actions::reorderSpaceCategory,
                onDeleteSpaceChannel = actions::deleteSpaceChannel,
                onUpdateSpaceSettings = actions::updateSpaceSettings,
                onDeleteCurrentSpace = actions::deleteCurrentSpace,
                onUploadSpaceAsset = actions::uploadSpaceAsset,
                onDeleteSpaceAsset = actions::deleteSpaceAsset,
                onSetSpaceMemberNickname = actions::setSpaceMemberNickname,
                onCreateSpaceCategory = actions::createSpaceCategory,
                onDeleteSpaceCategory = actions::deleteSpaceCategory,
                onUpdateSpaceCategory = actions::updateSpaceCategory,
                onSyncSpaceCategoryChannels = actions::syncSpaceCategoryChannels,
                onTransferSpaceOwnership = actions::transferSpaceOwnership,
                onCreateSpaceRole = actions::createSpaceRole,
                onUpdateSpaceRole = actions::updateSpaceRole,
                onDeleteSpaceRole = actions::deleteSpaceRole,
                onLoadSpaceBans = actions::loadSpaceBans,
                onUnbanSpaceMember = actions::unbanSpaceMember,
                onLoadSpaceAudit = actions::loadSpaceAudit,
                onLoadSpaceInvites = actions::loadSpaceInvites,
                onDeleteSpaceInvite = actions::deleteSpaceInvite,
                onLoadChannelInvites = actions::loadChannelInvites,
                onCreateChannelInvite = actions::createChannelInvite,
                onDeleteChannelInvite = actions::deleteChannelInvite,
                onSetInvitesPaused = actions::setInvitesPaused,
                onLoadSpaceWebhooks = actions::loadSpaceWebhooks,
                onCreateSpaceWebhook = actions::createSpaceWebhook,
                onDeleteSpaceWebhook = actions::deleteSpaceWebhook,
                onClearTransientAdminSecret = actions::clearTransientAdminSecret,
                onSend = actions::sendMessage,
                onVoiceSend = actions::sendVoiceMessage,
                onReply = actions::setReply,
                onReact = actions::react,
                onEdit = actions::editMessage,
                onDelete = actions::deleteMessage,
                onTranslateMessage = actions::translateMessage,
                onClearTranslation = actions::clearTranslation,
                onForwardMessage = actions::forwardMessage,
                onToggleSavedMessage = actions::toggleSavedMessage,
                onToggleChannelPin = actions::toggleChannelPin,
                onRemoveSavedMessage = actions::removeSavedMessage,
                onOpenThread = actions::openThread,
                onCloseThread = actions::closeThread,
                onCreateThread = actions::createThread,
                onCreateForumPost = actions::createForumPost,
                onSetThreadArchived = actions::setThreadArchived,
                onSetThreadLocked = actions::setThreadLocked,
                onDeleteThread = actions::deleteThread,
                onCreateSpaceEvent = actions::createSpaceEvent,
                onUpdateSpaceEvent = actions::updateSpaceEvent,
                onRespondToSpaceEvent = actions::respondToSpaceEvent,
                onDeleteSpaceEvent = actions::deleteSpaceEvent,
                onKickSpaceMember = actions::kickSpaceMember,
                onBanSpaceMember = actions::banSpaceMember,
                onTimeoutSpaceMember = actions::timeoutSpaceMember,
                onSetSpaceMemberRoles = actions::setSpaceMemberRoles,
                onRetryDecryption = actions::refreshMessages,
                onTyping = actions::setTyping,
                onStartCall = { roomId, media ->
                    if (media == "video") {
                        withCameraPermission {
                            withAudioPermission { actions.startCall(roomId, media) }
                        }
                    } else {
                        withAudioPermission { actions.startCall(roomId, media) }
                    }
                },
                onAcceptCall = { callId ->
                    withAudioPermission {
                        val cameraOnByDefault = !settings.getBoolean("camera_off_default", true)
                        if (state.incomingCall?.media == "video" && cameraOnByDefault) {
                            withCameraPermission { actions.acceptCall(callId) }
                        } else {
                            actions.acceptCall(callId)
                        }
                    }
                },
                onDeclineCall = actions::declineCall,
                onToggleMute = actions::toggleMute,
                onToggleDeafen = actions::toggleDeafen,
                onToggleCamera = { withCameraPermission(actions::toggleCamera) },
                onFlipCamera = actions::flipCamera,
                onCycleAudioOutput = {
                    if (
                        android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S &&
                        state.activeVoice?.audioOutput == "Earpiece" &&
                        ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
                    ) {
                        bluetoothPermission.launch(Manifest.permission.BLUETOOTH_CONNECT)
                    } else {
                        actions.cycleAudioOutput()
                    }
                },
                onHangup = actions::hangup,
                onLeaveVoice = actions::leaveVoice,
                onMarkNotificationRead = actions::markNotificationRead,
                onOpenNotification = actions::openNotification,
                notificationPermissionGranted = notificationPermissionGranted,
                onRequestNotificationPermission = ::requestNotificationPermission,
                onLogout = actions::logout,
                onEditProfile = actions::updateProfile,
                onThemeChange = actions::setTheme,
                onTextScaleChange = actions::setTextScale,
                onClearCache = actions::clearCache,
                onUnblockUser = actions::unblockUser,
                onLoadPrivacySettings = actions::loadPrivacySettings,
                onSetOneTimeMessagesAllowed = actions::setOneTimeMessagesAllowed,
                onSetGroupAddsAllowed = actions::setGroupAddsAllowed,
                onSetGroupAddExceptions = actions::setGroupAddExceptions,
                onChangePassword = actions::changePassword,
                onCreateRecoveryKey = actions::createRecoveryKey,
                onClearRecoveryKey = actions::clearRecoveryKey,
                onUpdatePresenceStatus = actions::updatePresenceStatus,
                onUpdateCustomActivity = actions::updateCustomActivity,
                onUpdateMyNote = actions::updateMyNote,
                onDeleteMyNote = actions::deleteMyNote,
                onDeleteAccount = actions::deleteAccount,
                onBlockUser = actions::blockUser,
                onDismissError = actions::dismissError,
                onLoadSupportTickets = actions::loadSupportTickets,
                onCreateSupportTicket = actions::createSupportTicket,
                onReplyToSupportTicket = actions::replyToSupportTicket,
                onReopenSupportTicket = actions::reopenSupportTicket,
                onClearSupportFeedback = actions::clearSupportFeedback,
                onLoadNoteActivity = actions::loadNoteActivity,
                onReactToNote = actions::reactToNote,
                onReplyToNote = actions::replyToNote,
                onClearPendingMessageDraft = actions::clearPendingMessageDraft,
            )
        }
    }
}
