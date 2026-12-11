package app.space.mobile.ui.screens

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.space.mobile.calls.ActiveCallUiState
import app.space.mobile.data.network.UserDto
import app.space.mobile.ui.ActiveRoomTarget
import app.space.mobile.ui.ChatMessageUi
import app.space.mobile.ui.MainSheet
import app.space.mobile.ui.PayloadCodec
import app.space.mobile.ui.SpaceUiState
import app.space.mobile.ui.SpaceViewModel
import app.space.mobile.ui.theme.AeroGlassCard
import app.space.mobile.ui.theme.AeroInputBox
import app.space.mobile.ui.theme.AquaPillButton
import app.space.mobile.ui.theme.FrutigerBackdrop
import app.space.mobile.ui.theme.LocalSpacePalette
import app.space.mobile.ui.theme.SpaceAvatar
import app.space.mobile.ui.theme.StatusChip
import coil.compose.AsyncImage
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val QUICK_EMOJIS = listOf("❤️", "🔥", "😂", "👍", "✨", "🚀", "👀", "💯")
private val QUICK_GIFS = listOf(
    "https://media.giphy.com/media/JIX9t2j0ZTN9S/giphy.gif",
    "https://media.giphy.com/media/3oriO0OEd9QIDdllqo/giphy.gif",
    "https://media.giphy.com/media/13CoXDiaCcCoyk/giphy.gif",
    "https://media.giphy.com/media/ICOgUNjpvO0PC/giphy.gif",
)

@Composable
fun MainWorkspaceScreen(
    state: SpaceUiState,
    callState: ActiveCallUiState,
    socketConnected: Boolean,
    vm: SpaceViewModel,
) {
    val p = LocalSpacePalette.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(initialPage = 1, pageCount = { 3 })
    var lastSettledPage by remember { mutableStateOf(1) }

    LaunchedEffect(pagerState.currentPage) {
        if (pagerState.currentPage != lastSettledPage) {
            lastSettledPage = pagerState.currentPage
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    FrutigerBackdrop(
        modifier = Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .imePadding(),
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isWideTablet = maxWidth >= 860.dp

            Column(modifier = Modifier.fillMaxSize()) {
                // Global E2EE Vault Lock or Notification Banner
                state.bannerMessage?.let { msg ->
                    Surface(
                        color = p.accent.copy(alpha = 0.92f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { vm.clearBanner() },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = msg,
                                color = p.glossyButtonText,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f),
                            )
                            Icon(Icons.Rounded.Close, contentDescription = "Dismiss", tint = p.glossyButtonText, modifier = Modifier.size(16.dp))
                        }
                    }
                }

                if (state.needsKeyUnlock) {
                    Surface(
                        color = Color(0xFFD97706),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { vm.openSheet(MainSheet.KEY_VAULT_SYNC) },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.Lock, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Tap to unlock laptop E2EE keys & sync message history",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                if (callState.active) {
                    ActiveCallBar(callState = callState, vm = vm)
                }

                if (isWideTablet) {
                    // Tablet / Foldable multi-pane view with flexible weights
                    Row(modifier = Modifier.fillMaxSize()) {
                        Box(modifier = Modifier.weight(0.32f).fillMaxHeight()) {
                            LeftNavigationPane(
                                state = state,
                                socketConnected = socketConnected,
                                vm = vm,
                                onNavigateToChat = {},
                            )
                        }
                        Box(modifier = Modifier.weight(0.46f).fillMaxHeight()) {
                            CenterChatPane(
                                state = state,
                                socketConnected = socketConnected,
                                vm = vm,
                                onOpenLeft = {},
                                onOpenRight = {},
                            )
                        }
                        Box(modifier = Modifier.weight(0.22f).fillMaxHeight()) {
                            RightInspectorPane(state = state, vm = vm)
                        }
                    }
                } else {
                    // Phone Discord-style 3-pane swipe pager:
                    // 0 = Space rail + Channels/DMs, 1 = Active Chat, 2 = Members/Roles
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxSize(),
                    ) { page ->
                        when (page) {
                            0 -> LeftNavigationPane(
                                state = state,
                                socketConnected = socketConnected,
                                vm = vm,
                                onNavigateToChat = { scope.launch { pagerState.animateScrollToPage(1) } },
                            )
                            1 -> CenterChatPane(
                                state = state,
                                socketConnected = socketConnected,
                                vm = vm,
                                onOpenLeft = { scope.launch { pagerState.animateScrollToPage(0) } },
                                onOpenRight = { scope.launch { pagerState.animateScrollToPage(2) } },
                            )
                            else -> RightInspectorPane(state = state, vm = vm)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ActiveCallBar(
    callState: ActiveCallUiState,
    vm: SpaceViewModel,
) {
    val p = LocalSpacePalette.current
    Surface(
        color = p.onlineGreen.copy(alpha = 0.22f),
        border = BorderStroke(1.dp, p.onlineGreen),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${callState.label} • ${callState.statusText}",
                    color = p.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (callState.participants.isEmpty()) "Solo in room (LiveKit ready)" else "${callState.participants.size + 1} in call",
                    color = p.textSecondary,
                    fontSize = 11.sp,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                IconButton(onClick = { vm.toggleMic() }, modifier = Modifier.size(34.dp)) {
                    Icon(
                        if (callState.micEnabled) Icons.Rounded.Mic else Icons.Rounded.MicOff,
                        contentDescription = "Mic",
                        tint = if (callState.micEnabled) p.onlineGreen else Color(0xFFEF4444),
                    )
                }
                IconButton(onClick = { vm.toggleCamera() }, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Rounded.Videocam, contentDescription = "Camera", tint = if (callState.cameraEnabled) p.accent else p.textSecondary)
                }
                IconButton(onClick = { vm.endCall() }, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Rounded.CallEnd, contentDescription = "Hang up", tint = Color(0xFFEF4444))
                }
            }
        }
    }
}

@Composable
private fun LeftNavigationPane(
    state: SpaceUiState,
    socketConnected: Boolean,
    vm: SpaceViewModel,
    onNavigateToChat: () -> Unit,
) {
    val p = LocalSpacePalette.current
    val me = state.user
    val unreadNotifs = state.notifications.count { it.readAt.isNullOrBlank() }

    Row(modifier = Modifier.fillMaxSize()) {
        // Column 1: 64.dp Vertical Server / Space Rail
        Column(
            modifier = Modifier
                .width(64.dp)
                .fillMaxHeight()
                .background(p.panel)
                .border(BorderStroke(1.dp, p.glassBorder))
                .verticalScroll(rememberScrollState())
                .padding(vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Home DM Orb
            val inSpace = state.activeSpaceDetail != null && state.activeRoom is ActiveRoomTarget.SpaceChannel
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(if (!inSpace) 14.dp else 23.dp))
                    .background(if (!inSpace) p.accentGlossBrush else Brush.verticalGradient(listOf(p.glassStrong, p.surface)))
                    .border(1.5.dp, p.glassBorder, RoundedCornerShape(if (!inSpace) 14.dp else 23.dp))
                    .clickable {
                        vm.refreshBootstrap()
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "S",
                    color = if (!inSpace) p.glossyButtonText else p.textPrimary,
                    fontWeight = FontWeight.Black,
                    fontSize = 18.sp,
                )
            }

            // Notifications Bell
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(p.glassStrong)
                    .border(1.dp, p.glassBorder, CircleShape)
                    .clickable { vm.openSheet(MainSheet.NOTIFICATIONS) },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Notifications, contentDescription = "Alerts", tint = p.textPrimary, modifier = Modifier.size(20.dp))
                if (unreadNotifs > 0) {
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFFEF4444),
                        modifier = Modifier.align(Alignment.TopEnd).size(16.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(unreadNotifs.coerceAtMost(9).toString(), color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            HorizontalDivider(color = p.border, modifier = Modifier.width(34.dp))

            // Collapsible Colored Space Folders
            state.spaceFolders.forEach { folder ->
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(folder.colorHex).copy(alpha = 0.25f))
                            .border(1.dp, Color(folder.colorHex), RoundedCornerShape(14.dp))
                            .clickable { vm.toggleFolderCollapsed(folder.id) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.Folder, contentDescription = folder.name, tint = p.textPrimary, modifier = Modifier.size(20.dp))
                    }
                    if (!folder.collapsed) {
                        state.communitySpaces.filter { it.stableId in folder.spaceIds }.forEach { sp ->
                            SpaceRailItem(
                                name = sp.name,
                                iconUrl = sp.icon,
                                serverUrl = state.serverUrl,
                                selected = state.activeSpaceDetail?.stableId == sp.stableId,
                                onClick = { vm.selectSpace(sp.stableId) },
                            )
                        }
                    }
                }
            }

            // Unfoldered Community Spaces
            val folderedIds = state.spaceFolders.flatMap { it.spaceIds }.toSet()
            state.communitySpaces.filter { it.stableId !in folderedIds }.forEach { sp ->
                SpaceRailItem(
                    name = sp.name,
                    iconUrl = sp.icon,
                    serverUrl = state.serverUrl,
                    selected = state.activeSpaceDetail?.stableId == sp.stableId,
                    onClick = { vm.selectSpace(sp.stableId) },
                )
            }

            // Add / Create Space
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(p.glassStrong)
                    .border(1.dp, p.glassBorder, CircleShape)
                    .clickable { vm.openSheet(MainSheet.SPACE_CREATOR) },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Create Space", tint = p.accent)
            }

            // Explore Public Spaces & Invites
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(p.glassStrong)
                    .border(1.dp, p.glassBorder, CircleShape)
                    .clickable { vm.openSheet(MainSheet.SPACES_DISCOVERY) },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Explore, contentDescription = "Explore Spaces", tint = p.accentSecondary)
            }
        }

        // Column 2: Flexible Channels / DMs / Notes Story Strip + Pinned Status Bar
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .background(p.surface.copy(alpha = 0.55f)),
        ) {
            // Top Bar Actions
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(p.panel.copy(alpha = 0.88f))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = state.activeSpaceDetail?.name ?: "Direct Messages",
                        color = p.textPrimary,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (socketConnected) "Live E2EE Sync Connected" else "Offline Cache Ready",
                        color = if (socketConnected) p.onlineGreen else p.textSecondary,
                        fontSize = 11.sp,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(onClick = { vm.openSavedMessages() }, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.Bookmark, contentDescription = "Saved Messages", tint = p.accentSecondary, modifier = Modifier.size(19.dp))
                    }
                    IconButton(onClick = { vm.openSheet(MainSheet.FRIENDS_HUB) }, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.People, contentDescription = "Friends", tint = p.textPrimary, modifier = Modifier.size(19.dp))
                    }
                    IconButton(onClick = { vm.openSheet(MainSheet.GROUP_CREATOR) }, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.Group, contentDescription = "New Group", tint = p.textPrimary, modifier = Modifier.size(19.dp))
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Active Space Channels Section (if a Space is selected)
                val activeSpace = state.activeSpaceDetail
                if (activeSpace != null) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("SPACE CHANNELS", color = p.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (activeSpace.ownerId == me?.userId) {
                                    Text(
                                        text = "+ Channel",
                                        color = p.accent,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.clickable { vm.openSheet(MainSheet.CREATE_CHANNEL) },
                                    )
                                }
                                Text(
                                    text = "Leave",
                                    color = Color(0xFFEF4444),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.clickable { vm.leaveSpace(activeSpace.stableId) },
                                )
                            }
                        }
                    }
                    items(activeSpace.channels.orEmpty(), key = { "ch_${it.id}" }) { ch ->
                        val isCurrent = (state.activeRoom as? ActiveRoomTarget.SpaceChannel)?.channelId == ch.id
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isCurrent) p.accent.copy(alpha = 0.22f) else p.glassBg,
                            border = BorderStroke(1.dp, if (isCurrent) p.accent else p.glassBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    vm.openSpaceChannel(activeSpace, ch)
                                    if (ch.type != "voice") onNavigateToChat()
                                },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    if (ch.type == "voice") Icons.Rounded.VolumeUp else Icons.Rounded.Tag,
                                    contentDescription = null,
                                    tint = if (isCurrent) p.accent else p.textSecondary,
                                    modifier = Modifier.size(17.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = ch.name,
                                    color = p.textPrimary,
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 14.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    item { HorizontalDivider(color = p.border, modifier = Modifier.padding(vertical = 4.dp)) }
                }

                // Rich Notes Story Strip
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("NOTES & STATUS", color = p.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                        Text(
                            text = "+ Set Note",
                            color = p.accent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.clickable { vm.openSheet(MainSheet.NOTE_EDITOR) },
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val noteOwners = buildList {
                            if (me != null) add(me)
                            addAll(
                                state.friends.filter { u ->
                                    val n = u.note
                                    n != null && (
                                        !n.text.isNullOrBlank() ||
                                            !n.emoji.isNullOrBlank() ||
                                            !n.gif.isNullOrBlank() ||
                                            !n.customEmoji?.url.isNullOrBlank()
                                        )
                                }
                            )
                        }.distinctBy { it.userId }
                        items(noteOwners, key = { "note_${it.userId}" }) { u ->
                            val note = u.note
                            AeroGlassCard(
                                padding = PaddingValues(8.dp),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .widthIn(min = 96.dp, max = 140.dp)
                                    .clickable {
                                        if (u.userId == me?.userId) vm.openSheet(MainSheet.NOTE_EDITOR)
                                        else vm.openDirectMessage(u).also { onNavigateToChat() }
                                    },
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    SpaceAvatar(name = u.displayName ?: u.username, avatarUrl = u.avatar, size = 28.dp, status = if (u.online) "online" else null, serverUrl = state.serverUrl)
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = u.displayName ?: u.username,
                                        color = p.textPrimary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = when {
                                        note == null -> u.customActivity ?: "Share a note"
                                        !note.text.isNullOrBlank() -> "${note.emoji.orEmpty()} ${note.text}".trim()
                                        !note.gif.isNullOrBlank() -> "Shared a GIF"
                                        else -> note.emoji ?: "Shared a note"
                                    },
                                    color = p.textSecondary,
                                    fontSize = 11.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (!note?.gif.isNullOrBlank()) {
                                    Spacer(Modifier.height(5.dp))
                                    AsyncImage(
                                        model = note?.gif,
                                        contentDescription = "Note GIF",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(64.dp)
                                            .clip(RoundedCornerShape(9.dp)),
                                    )
                                }
                                if (note != null && u.userId != me?.userId) {
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = "❤️ ${note.reactions.size}".trim(),
                                        color = p.accent,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.clickable { vm.reactToNote(u.userId, "❤️") },
                                    )
                                }
                            }
                        }
                    }
                }

                // Quick Actions Row (Friends badge + One-time message + Support)
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        AquaPillButton(
                            text = if (state.friendRequests.isNotEmpty()) "Requests (${state.friendRequests.size})" else "Add Friend",
                            onClick = { vm.openSheet(MainSheet.FRIENDS_HUB) },
                            compact = true,
                        )
                        AquaPillButton(
                            text = "One-Time DM",
                            onClick = { vm.openSheet(MainSheet.ONE_TIME_REQUEST) },
                            secondary = true,
                            compact = true,
                        )
                        AquaPillButton(
                            text = "Support",
                            onClick = { vm.openSheet(MainSheet.SUPPORT_TICKETS) },
                            secondary = true,
                            compact = true,
                        )
                    }
                }

                // Group Chats
                if (state.groupChats.isNotEmpty()) {
                    item {
                        Text("GROUP CHATS", color = p.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                    }
                    items(state.groupChats, key = { "grp_${it.id}" }) { grp ->
                        val isCurrent = (state.activeRoom as? ActiveRoomTarget.GroupChat)?.groupId == grp.id
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isCurrent) p.accent.copy(alpha = 0.22f) else p.glassBg,
                            border = BorderStroke(1.dp, if (isCurrent) p.accent else p.glassBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    vm.openGroupChat(grp)
                                    onNavigateToChat()
                                },
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                SpaceAvatar(name = grp.name, avatarUrl = grp.icon, size = 36.dp, serverUrl = state.serverUrl)
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(grp.name, color = p.textPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${grp.members?.size ?: 0} members • E2EE v3", color = p.textSecondary, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }

                // Direct Message Conversations / Friends
                item {
                    Text("DIRECT MESSAGES", color = p.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                }
                val dmPeers = buildList {
                    state.conversations.forEach { c -> (c.otherUser ?: c.user)?.let { add(it) } }
                    addAll(state.friends)
                }.distinctBy { it.userId }.filter { it.userId != me?.userId }

                if (dmPeers.isEmpty()) {
                    item {
                        AeroGlassCard(padding = PaddingValues(12.dp)) {
                            Text("No DM threads yet. Add a friend or explore a Space!", color = p.textSecondary, fontSize = 13.sp)
                        }
                    }
                } else {
                    items(dmPeers, key = { "dm_${it.userId}" }) { peer ->
                        val roomId = me?.userId?.let { vm.vault.dmRoomId(it, peer.userId) }.orEmpty()
                        val isCurrent = (state.activeRoom as? ActiveRoomTarget.DirectMessage)?.peerUserId == peer.userId
                        val preview = state.conversationPreviews[roomId] ?: peer.customActivity ?: "@${peer.username}"
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isCurrent) p.accent.copy(alpha = 0.22f) else p.glassBg,
                            border = BorderStroke(1.dp, if (isCurrent) p.accent else p.glassBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    vm.openDirectMessage(peer)
                                    onNavigateToChat()
                                },
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                SpaceAvatar(
                                    name = peer.displayName ?: peer.username,
                                    avatarUrl = peer.avatar,
                                    size = 38.dp,
                                    status = if (peer.online) (peer.status ?: "online") else "offline",
                                    serverUrl = state.serverUrl,
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = peer.displayName ?: peer.username,
                                        color = p.textPrimary,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = preview,
                                        color = p.textSecondary,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Pinned Bottom User Profile & Status Bar
            if (me != null) {
                Surface(
                    color = p.panel,
                    border = BorderStroke(1.dp, p.glassBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { vm.openSheet(MainSheet.PROFILE_SETTINGS) },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SpaceAvatar(
                            name = me.displayName ?: me.username,
                            avatarUrl = me.avatar,
                            size = 36.dp,
                            status = me.status ?: "active",
                            serverUrl = state.serverUrl,
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(me.displayName ?: me.username, color = p.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(me.customActivity?.takeIf { it.isNotBlank() } ?: "@${me.username}", color = p.textSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Icon(Icons.Rounded.Settings, contentDescription = "Settings", tint = p.accent, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun SpaceRailItem(
    name: String,
    iconUrl: String?,
    serverUrl: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val p = LocalSpacePalette.current
    val shape = RoundedCornerShape(if (selected) 14.dp else 23.dp)
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(shape)
            .background(if (selected) p.accentGlossBrush else Brush.verticalGradient(listOf(p.glassStrong, p.surface)))
            .border(if (selected) 2.dp else 1.dp, if (selected) Color.White else p.glassBorder, shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (!iconUrl.isNullOrBlank()) {
            val full = if (iconUrl.startsWith("http")) iconUrl else "${serverUrl.trimEnd('/')}/${iconUrl.trimStart('/')}"
            AsyncImage(model = full, contentDescription = name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Text(
                text = name.trim().take(2).uppercase(),
                color = if (selected) p.glossyButtonText else p.textPrimary,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 13.sp,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CenterChatPane(
    state: SpaceUiState,
    socketConnected: Boolean,
    vm: SpaceViewModel,
    onOpenLeft: () -> Unit,
    onOpenRight: () -> Unit,
) {
    val p = LocalSpacePalette.current
    val context = LocalContext.current
    var composerText by remember(state.activeRoom, state.editingMessage) {
        mutableStateOf(state.editingMessage?.decoded?.text ?: "")
    }
    var showMediaTray by remember { mutableStateOf(false) }
    val feedState = rememberLazyListState()
    val jumpTargetId = state.pendingJumpMessageId
    LaunchedEffect(jumpTargetId, state.messages.size, state.isLoadingMessages) {
        if (!jumpTargetId.isNullOrBlank()) {
            val index = state.messages.indexOfFirst { it.id == jumpTargetId }
            if (index >= 0) {
                feedState.scrollToItem(index)
                kotlinx.coroutines.delay(1600)
                vm.consumeJumpTarget()
            } else if (!state.isLoadingMessages) {
                vm.consumeJumpTarget()
            }
        }
    }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                val cr = context.contentResolver
                val mime = cr.getType(uri) ?: "application/octet-stream"
                var name = "attachment"
                cr.query(uri, null, null, null, null)?.use { cursor ->
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0 && cursor.moveToFirst()) name = cursor.getString(idx) ?: name
                }
                val bytes = cr.openInputStream(uri)?.use { it.readBytes() } ?: return@runCatching
                vm.uploadAndSendMedia(bytes, name, mime, composerText.trim())
                composerText = ""
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Active Chat Top Bar
        Surface(
            color = p.panel.copy(alpha = 0.92f),
            border = BorderStroke(1.dp, p.glassBorder),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onOpenLeft, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Rounded.Menu, contentDescription = "Channels & DMs", tint = p.textPrimary)
                }
                Column(modifier = Modifier.weight(1f).padding(horizontal = 6.dp)) {
                    Text(
                        text = when (val r = state.activeRoom) {
                            is ActiveRoomTarget.DirectMessage -> r.peerName
                            is ActiveRoomTarget.GroupChat -> r.name
                            is ActiveRoomTarget.SpaceChannel -> "#${r.channelName} • ${r.spaceName}"
                            null -> "Welcome to Space"
                        },
                        color = p.textPrimary,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = when (val r = state.activeRoom) {
                            is ActiveRoomTarget.DirectMessage -> "${r.peerStatus ?: "offline"} • E2EE"
                            is ActiveRoomTarget.GroupChat -> "Encrypted Group • Swipe right for DMs"
                            is ActiveRoomTarget.SpaceChannel -> "Space Channel • Swipe left for Members"
                            null -> "Swipe right for Spaces, DMs & Notes"
                        },
                        color = p.textSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (state.activeRoom is ActiveRoomTarget.SpaceChannel) {
                    IconButton(onClick = { vm.openSavedMessages() }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Rounded.PushPin, contentDescription = "Pinned Messages", tint = p.accentSecondary)
                    }
                }
                if (state.activeRoom != null) {
                    IconButton(onClick = { vm.startVoiceCall(withVideo = false) }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Rounded.Call, contentDescription = "Voice Call", tint = p.onlineGreen)
                    }
                    IconButton(onClick = { vm.startVoiceCall(withVideo = true) }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Rounded.Videocam, contentDescription = "Video Call", tint = p.accent)
                    }
                }
                IconButton(onClick = onOpenRight, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Rounded.People, contentDescription = "Members Drawer", tint = p.textPrimary)
                }
            }
        }

        // Message Feed or Empty Landing Card
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (state.activeRoom == null) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    AeroGlassCard(padding = PaddingValues(18.dp)) {
                        Text("Your Space Workspace", color = p.textPrimary, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Swipe right anywhere to browse your Spaces, Colored Folders, Notes Story Strip, Group Chats, and DMs — or tap a shortcut below.",
                            color = p.textSecondary,
                            fontSize = 13.sp,
                        )
                        Spacer(Modifier.height(12.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            AquaPillButton(text = "Open Spaces & DMs", onClick = onOpenLeft, compact = true)
                            AquaPillButton(text = "Friends (${state.friends.size})", onClick = { vm.openSheet(MainSheet.FRIENDS_HUB) }, secondary = true, compact = true)
                            AquaPillButton(text = "Explore Spaces", onClick = { vm.openSheet(MainSheet.SPACES_DISCOVERY) }, secondary = true, compact = true)
                            AquaPillButton(text = "Vault Sync & Settings", onClick = { vm.openSheet(MainSheet.PROFILE_SETTINGS) }, secondary = true, compact = true)
                        }
                    }

                    state.friends.take(5).forEach { peer ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = p.glassStrong,
                            border = BorderStroke(1.dp, p.glassBorder),
                            modifier = Modifier.fillMaxWidth().clickable { vm.openDirectMessage(peer) },
                        ) {
                            Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                SpaceAvatar(name = peer.displayName ?: peer.username, avatarUrl = peer.avatar, size = 38.dp, status = if (peer.online) "online" else "offline", serverUrl = state.serverUrl)
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(peer.displayName ?: peer.username, color = p.textPrimary, fontWeight = FontWeight.Bold)
                                    Text("Tap to open encrypted DM", color = p.textSecondary, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    state = feedState,
                    reverseLayout = true,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(state.messages, key = { it.id }) { msg ->
                        MessageRowItem(
                            msg = msg,
                            isMine = msg.senderId == state.user?.userId,
                            serverUrl = state.serverUrl,
                            highlighted = state.pendingJumpMessageId == msg.id,
                            onLongPress = { vm.openMessageActions(msg) },
                            onReact = { emoji -> vm.reactToMessage(msg.id, emoji) },
                        )
                    }
                    if (state.isLoadingMessages) {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(8.dp),
                                horizontalArrangement = Arrangement.Center,
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = p.accent)
                            }
                        }
                    }
                }
            }
        }

        // Typing Indicator
        state.typingLabel?.let { label ->
            Text(
                text = label,
                color = p.accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 3.dp),
            )
        }

        // Docked Responsive Composer
        if (state.activeRoom != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(p.panel.copy(alpha = 0.95f))
                    .border(BorderStroke(1.dp, p.glassBorder))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            ) {
                val replyOrEdit = state.editingMessage ?: state.replyingTo
                if (replyOrEdit != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 6.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(p.accent.copy(alpha = 0.14f))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (state.editingMessage != null) "Editing message" else "Replying to ${replyOrEdit.senderName}",
                            color = p.textPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = "Cancel",
                            tint = p.textSecondary,
                            modifier = Modifier.size(16.dp).clickable { vm.cancelComposerMode() },
                        )
                    }
                }

                AnimatedVisibility(visible = showMediaTray) {
                    Column(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            QUICK_EMOJIS.forEach { emo ->
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = p.glassStrong,
                                    border = BorderStroke(1.dp, p.glassBorder),
                                    modifier = Modifier.clickable { composerText += emo },
                                ) {
                                    Text(emo, fontSize = 16.sp, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            AquaPillButton(
                                text = if (state.uploadingMedia) "Uploading..." else "Attach Photo/File",
                                onClick = { filePicker.launch(arrayOf("*/*")) },
                                secondary = true,
                                compact = true,
                            )
                            QUICK_GIFS.forEachIndexed { idx, gif ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = p.glassStrong,
                                    border = BorderStroke(1.dp, p.glassBorder),
                                    modifier = Modifier.clickable {
                                        vm.sendMessage(composerText.trim(), gifUrl = gif)
                                        composerText = ""
                                        showMediaTray = false
                                    },
                                ) {
                                    Text("GIF #${idx + 1}", color = p.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp))
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    IconButton(onClick = { showMediaTray = !showMediaTray }, modifier = Modifier.size(38.dp)) {
                        Icon(Icons.Rounded.AttachFile, contentDescription = "Attachments & GIFs", tint = p.accent)
                    }
                    AeroInputBox(
                        value = composerText,
                        onValueChange = {
                            composerText = it
                            vm.emitTyping(it.isNotEmpty())
                        },
                        placeholder = "Encrypted message...",
                        singleLine = false,
                        maxLines = 4,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = {
                            if (composerText.isNotBlank()) {
                                vm.sendMessage(composerText)
                                composerText = ""
                                vm.emitTyping(false)
                            }
                        },
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(p.accentGlossBrush),
                    ) {
                        Icon(Icons.Rounded.Send, contentDescription = "Send", tint = p.glossyButtonText, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun MessageRowItem(
    msg: ChatMessageUi,
    isMine: Boolean,
    serverUrl: String,
    highlighted: Boolean = false,
    onLongPress: () -> Unit,
    onReact: (String) -> Unit,
) {
    val p = LocalSpacePalette.current
    val haptic = LocalHapticFeedback.current
    val timeStr = remember(msg.timestampMs) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(msg.timestampMs))
    }

    AeroGlassCard(
        padding = PaddingValues(11.dp),
        shape = RoundedCornerShape(16.dp),
        borderColor = when {
            highlighted -> p.accentSecondary
            isMine -> p.accent.copy(alpha = 0.55f)
            else -> p.glassBorder
        },
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = {},
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongPress()
                },
            ),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            SpaceAvatar(name = msg.senderName, avatarUrl = null, size = 32.dp, serverUrl = serverUrl)
            Spacer(Modifier.width(9.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = msg.senderName,
                        color = if (isMine) p.accent else p.textPrimary,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = if (msg.edited) "$timeStr • edited" else timeStr,
                        color = p.textSecondary,
                        fontSize = 10.sp,
                    )
                }

                if (!msg.replyTo.isNullOrBlank()) {
                    Text("↩ Replying to message", color = p.accent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }

                if (msg.decoded.text.isNotBlank()) {
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = msg.decoded.text,
                        color = p.textPrimary,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                    )
                }

                val mediaLink = msg.decoded.gifUrl ?: msg.decoded.mediaUrl
                if (!mediaLink.isNullOrBlank()) {
                    val fullMedia = if (mediaLink.startsWith("http") || mediaLink.startsWith("data:")) mediaLink else "${serverUrl.trimEnd('/')}/${mediaLink.trimStart('/')}"
                    Spacer(Modifier.height(6.dp))
                    if (msg.decoded.isVoice) {
                        StatusChip(text = "🎙 Voice Note (${msg.decoded.voiceDurationSec ?: 0}s)", bg = p.accent.copy(alpha = 0.2f))
                    } else if (msg.decoded.gifUrl != null || msg.decoded.mediaType?.startsWith("image/") == true || fullMedia.endsWith(".png") || fullMedia.endsWith(".jpg") || fullMedia.endsWith(".gif") || fullMedia.endsWith(".webp")) {
                        AsyncImage(
                            model = fullMedia,
                            contentDescription = msg.decoded.fileName ?: "Attachment",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(180.dp)
                                .clip(RoundedCornerShape(12.dp)),
                        )
                    } else {
                        StatusChip(text = "📎 ${msg.decoded.fileName ?: "Attachment"}", bg = p.glassStrong)
                    }
                }

                if (msg.reactions.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    val grouped = msg.reactions.groupBy { it.emoji }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        grouped.forEach { (emoji, list) ->
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = p.glassStrong,
                                border = BorderStroke(1.dp, p.glassBorder),
                                modifier = Modifier.clickable { onReact(emoji) },
                            ) {
                                Text(
                                    text = "$emoji ${list.size}",
                                    color = p.textPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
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
private fun RightInspectorPane(
    state: SpaceUiState,
    vm: SpaceViewModel,
) {
    val p = LocalSpacePalette.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(p.surface.copy(alpha = 0.65f)),
    ) {
        Surface(
            color = p.panel,
            border = BorderStroke(1.dp, p.glassBorder),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = if (state.activeSpaceDetail != null) "Space Members & Roles" else "People & Directory",
                    color = p.textPrimary,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 15.sp,
                )
                StatusChip(
                    text = "${if (state.activeSpaceDetail != null) state.activeSpaceMembers.size else state.friends.size}",
                    bg = p.accent.copy(alpha = 0.2f),
                )
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val space = state.activeSpaceDetail
            if (space != null) {
                if (!space.roles.isNullOrEmpty()) {
                    item {
                        Text("ROLES IN ${space.name.uppercase()}", color = p.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                    }
                    items(space.roles, key = { "role_${it.id}" }) { role ->
                        StatusChip(text = "${role.name} (${role.permissions})", bg = p.glassStrong)
                    }
                }
                item {
                    Text("MEMBERS", color = p.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                }
                items(state.activeSpaceMembers, key = { "sm_${it.userId}" }) { member ->
                    val dto = UserDto(
                        userId = member.userId,
                        username = member.username ?: member.userId.take(8),
                        displayName = member.displayName ?: member.nickname,
                        avatar = member.avatar,
                        status = member.status ?: "active",
                    )
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = p.glassStrong,
                        border = BorderStroke(1.dp, p.glassBorder),
                        modifier = Modifier.fillMaxWidth().clickable { vm.openMemberProfile(dto) },
                    ) {
                        Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            SpaceAvatar(name = dto.displayName ?: dto.username, avatarUrl = dto.avatar, size = 34.dp, status = dto.status, serverUrl = state.serverUrl)
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(dto.displayName ?: dto.username, color = p.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                Text("@${dto.username}", color = p.textSecondary, fontSize = 11.sp)
                            }
                        }
                    }
                }
            } else {
                item {
                    Text("FRIENDS (${state.friends.size})", color = p.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                }
                items(state.friends, key = { "rf_${it.userId}" }) { friend ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = p.glassStrong,
                        border = BorderStroke(1.dp, p.glassBorder),
                        modifier = Modifier.fillMaxWidth().clickable { vm.openMemberProfile(friend) },
                    ) {
                        Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            SpaceAvatar(name = friend.displayName ?: friend.username, avatarUrl = friend.avatar, size = 34.dp, status = if (friend.online) "online" else "offline", serverUrl = state.serverUrl)
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(friend.displayName ?: friend.username, color = p.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                Text(friend.customActivity?.takeIf { it.isNotBlank() } ?: "@${friend.username}", color = p.textSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}
