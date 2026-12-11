package app.space.mobile.ui.sheets

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Reply
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import app.space.mobile.ui.ActiveRoomTarget
import app.space.mobile.ui.MainSheet
import app.space.mobile.ui.SpaceUiState
import app.space.mobile.ui.SpaceViewModel
import app.space.mobile.ui.theme.ALL_SPACE_THEMES
import app.space.mobile.ui.theme.AeroGlassCard
import app.space.mobile.ui.theme.AeroInputBox
import app.space.mobile.ui.theme.AquaPillButton
import app.space.mobile.ui.theme.LocalSpacePalette
import app.space.mobile.ui.theme.SpaceAvatar
import app.space.mobile.ui.theme.StatusChip

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpaceFeatureSheetHost(
    state: SpaceUiState,
    vm: SpaceViewModel,
) {
    if (state.activeSheet == MainSheet.NONE) return
    val p = LocalSpacePalette.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = { vm.closeSheet() },
        sheetState = sheetState,
        containerColor = p.panel,
        contentColor = p.textPrimary,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 640.dp)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = when (state.activeSheet) {
                        MainSheet.FRIENDS_HUB -> "Friends & Requests"
                        MainSheet.NOTIFICATIONS -> "Notifications"
                        MainSheet.PROFILE_SETTINGS -> "Profile, Themes & Vault"
                        MainSheet.SPACES_DISCOVERY -> "Explore & Join Spaces"
                        MainSheet.SUPPORT_TICKETS -> "Support Tickets"
                        MainSheet.NOTE_EDITOR -> "Your Note & Activity"
                        MainSheet.GROUP_CREATOR -> "New Encrypted Group"
                        MainSheet.SPACE_CREATOR -> "Create Community Space"
                        MainSheet.CREATE_CHANNEL -> "Create Space Channel"
                        MainSheet.ONE_TIME_REQUEST -> "One-Time Message Request"
                        MainSheet.MESSAGE_ACTIONS -> "Message Actions"
                        MainSheet.MEMBER_PROFILE -> "Member Profile"
                        MainSheet.REPORT_USER -> "Report User"
                        MainSheet.KEY_VAULT_SYNC -> "Cross-Device E2EE Sync"
                        MainSheet.SAVED_MESSAGES -> "Saved Messages & Pins"
                        MainSheet.NONE -> ""
                    },
                    color = p.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
                IconButton(onClick = { vm.closeSheet() }) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = p.textSecondary)
                }
            }

            when (state.activeSheet) {
                MainSheet.FRIENDS_HUB -> FriendsHubContent(state, vm)
                MainSheet.NOTIFICATIONS -> NotificationsContent(state, vm)
                MainSheet.PROFILE_SETTINGS -> ProfileSettingsContent(state, vm)
                MainSheet.SPACES_DISCOVERY -> SpacesDiscoveryContent(state, vm)
                MainSheet.SUPPORT_TICKETS -> SupportTicketsContent(state, vm)
                MainSheet.NOTE_EDITOR -> NoteEditorContent(state, vm)
                MainSheet.GROUP_CREATOR -> GroupCreatorContent(state, vm)
                MainSheet.SPACE_CREATOR -> SpaceCreatorContent(vm)
                MainSheet.CREATE_CHANNEL -> CreateChannelContent(state, vm)
                MainSheet.ONE_TIME_REQUEST -> OneTimeRequestContent(vm)
                MainSheet.MESSAGE_ACTIONS -> MessageActionsContent(state, vm)
                MainSheet.MEMBER_PROFILE -> MemberProfileContent(state, vm)
                MainSheet.REPORT_USER -> ReportUserContent(state, vm)
                MainSheet.KEY_VAULT_SYNC -> KeyVaultSyncContent(state, vm)
                MainSheet.SAVED_MESSAGES -> SavedMessagesContent(state, vm)
                MainSheet.NONE -> Unit
            }

            Spacer(Modifier.height(18.dp))
        }
    }
}

@Composable
private fun FriendsHubContent(state: SpaceUiState, vm: SpaceViewModel) {
    val p = LocalSpacePalette.current
    var search by remember { mutableStateOf("") }
    AeroInputBox(
        value = search,
        onValueChange = {
            search = it
            vm.searchUsers(it)
        },
        placeholder = "Search username to add friend...",
    )
    if (state.searchResults.isNotEmpty()) {
        state.searchResults.take(8).forEach { u ->
            AeroGlassCard(padding = PaddingValues(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    SpaceAvatar(name = u.displayName ?: u.username, avatarUrl = u.avatar, size = 34.dp, serverUrl = state.serverUrl)
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(u.displayName ?: u.username, color = p.textPrimary, fontWeight = FontWeight.Bold)
                        Text("@${u.username}", color = p.textSecondary, fontSize = 11.sp)
                    }
                    AquaPillButton(text = "Add", onClick = { vm.sendFriendRequest(u.userId) }, compact = true)
                }
            }
        }
    }

    if (state.friendRequests.isNotEmpty()) {
        Text("INCOMING FRIEND REQUESTS", color = p.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
        state.friendRequests.forEach { req ->
            AeroGlassCard(padding = PaddingValues(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text(req.displayName ?: req.username, color = p.textPrimary, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    AquaPillButton(text = "Accept", onClick = { vm.acceptFriend(req.userId) }, compact = true)
                    Spacer(Modifier.width(6.dp))
                    AquaPillButton(text = "Decline", onClick = { vm.rejectFriend(req.userId) }, secondary = true, compact = true)
                }
            }
        }
    }

    if (state.messageRequests.isNotEmpty()) {
        Text("ONE-TIME MESSAGE REQUESTS", color = p.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
        state.messageRequests.forEach { mr ->
            AeroGlassCard(padding = PaddingValues(10.dp)) {
                Text(mr.senderName ?: mr.senderUsername ?: mr.senderId, color = p.textPrimary, fontWeight = FontWeight.Bold)
                Text(mr.content, color = p.textSecondary, fontSize = 13.sp, modifier = Modifier.padding(vertical = 4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AquaPillButton(text = "Accept", onClick = { vm.actOnMessageRequest(mr.id, "accept") }, compact = true)
                    AquaPillButton(text = "Decline", onClick = { vm.actOnMessageRequest(mr.id, "reject") }, secondary = true, compact = true)
                    AquaPillButton(text = "Block", onClick = { vm.actOnMessageRequest(mr.id, "block") }, danger = true, compact = true)
                }
            }
        }
    }

    Text("FRIENDS (${state.friends.size})", color = p.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
    state.friends.forEach { f ->
        AeroGlassCard(padding = PaddingValues(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                SpaceAvatar(name = f.displayName ?: f.username, avatarUrl = f.avatar, size = 34.dp, status = if (f.online) "online" else "offline", serverUrl = state.serverUrl)
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(f.displayName ?: f.username, color = p.textPrimary, fontWeight = FontWeight.Bold)
                    Text("@${f.username}", color = p.textSecondary, fontSize = 11.sp)
                }
                AquaPillButton(text = "Chat", onClick = { vm.openDirectMessage(f); vm.closeSheet() }, compact = true)
                Spacer(Modifier.width(6.dp))
                AquaPillButton(text = "Info", onClick = { vm.openMemberProfile(f) }, secondary = true, compact = true)
            }
        }
    }

    if (state.blockedUsers.isNotEmpty()) {
        Text("BLOCKED (${state.blockedUsers.size})", color = p.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
        state.blockedUsers.forEach { b ->
            AeroGlassCard(padding = PaddingValues(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(b.displayName ?: b.username, color = p.textPrimary, modifier = Modifier.weight(1f))
                    AquaPillButton(text = "Unblock", onClick = { vm.unblockUser(b.userId) }, secondary = true, compact = true)
                }
            }
        }
    }
}

@Composable
private fun NotificationsContent(state: SpaceUiState, vm: SpaceViewModel) {
    val p = LocalSpacePalette.current
    if (state.notifications.isNotEmpty()) {
        AquaPillButton(text = "Mark All as Read", onClick = { vm.markAllNotificationsRead() }, compact = true)
    }
    if (state.notifications.isEmpty()) {
        AeroGlassCard { Text("You're all caught up — no alerts right now.", color = p.textSecondary) }
    } else {
        state.notifications.forEach { n ->
            AeroGlassCard(
                padding = PaddingValues(12.dp),
                borderColor = if (n.readAt.isNullOrBlank()) p.accent else p.glassBorder,
                modifier = Modifier.fillMaxWidth().clickable { vm.markNotificationRead(n.id) },
            ) {
                Text(n.groupName ?: n.senderName, color = p.textPrimary, fontWeight = FontWeight.Bold)
                Text("${n.type ?: "message"} • tap to mark read", color = p.textSecondary, fontSize = 12.sp)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProfileSettingsContent(state: SpaceUiState, vm: SpaceViewModel) {
    val p = LocalSpacePalette.current
    val clipboard = LocalClipboardManager.current
    val me = state.user ?: return
    var displayName by remember(me.userId) { mutableStateOf(me.displayName ?: "") }
    var bio by remember(me.userId) { mutableStateOf(me.bio ?: "") }
    var pronouns by remember(me.userId) { mutableStateOf(me.pronouns ?: "") }
    var activity by remember(me.userId) { mutableStateOf(me.customActivity ?: "") }
    var allowOneTime by remember(me.userId) { mutableStateOf(me.allowOneTimeMessages ?: true) }
    var allowGroups by remember(me.userId) { mutableStateOf(me.allowGroupAdds ?: true) }
    var oldPass by remember { mutableStateOf("") }
    var newPass by remember { mutableStateOf("") }
    var pickingBanner by remember { mutableStateOf(false) }
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) vm.uploadProfileImage(uri, pickingBanner)
    }

    AeroGlassCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SpaceAvatar(name = me.displayName ?: me.username, avatarUrl = me.avatar, size = 50.dp, status = me.status, serverUrl = state.serverUrl)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(me.displayName ?: me.username, color = p.textPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                Text("@${me.username} ${me.memberNumber?.let { "• Member #$it" } ?: ""}", color = p.textSecondary, fontSize = 12.sp)
            }
        }
        if (!me.banner.isNullOrBlank()) {
            Spacer(Modifier.height(8.dp))
            AsyncImage(
                model = if (me.banner!!.startsWith("http")) me.banner else "${state.serverUrl.trimEnd('/')}/${me.banner!!.trimStart('/')}",
                contentDescription = "Profile banner",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(72.dp)
                    .clip(RoundedCornerShape(12.dp)),
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AquaPillButton(
                text = if (state.uploadingMedia) "Uploading..." else "Avatar",
                onClick = {
                    pickingBanner = false
                    imagePicker.launch("image/*")
                },
                secondary = true,
                compact = true,
                modifier = Modifier.weight(1f),
            )
            AquaPillButton(
                text = "Banner",
                onClick = {
                    pickingBanner = true
                    imagePicker.launch("image/*")
                },
                secondary = true,
                compact = true,
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(10.dp))
        Text("STATUS", color = p.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
            listOf("active" to "Online", "idle" to "Idle", "dnd" to "DND", "invisible" to "Invisible").forEach { (id, label) ->
                AquaPillButton(text = label, onClick = { vm.updateStatus(id) }, secondary = me.status != id, compact = true)
            }
        }
    }

    // All 16 Authentic Space Themes
    AeroGlassCard {
        Text("16 FRUTIGER & Y2K THEMES", color = p.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.height(8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ALL_SPACE_THEMES.forEach { theme ->
                val selected = state.themeId == theme.id
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (selected) theme.accent else theme.surface,
                    border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) Color.White else theme.glassBorder),
                    modifier = Modifier.clickable { vm.setTheme(theme.id) },
                ) {
                    Text(
                        text = theme.label,
                        color = if (selected) theme.glossyButtonText else theme.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                    )
                }
            }
        }
    }

    // Cross-Device E2EE Sync Shortcut
    AquaPillButton(
        text = "Cross-Device E2EE Key Vault Sync",
        onClick = { vm.openSheet(MainSheet.KEY_VAULT_SYNC) },
        modifier = Modifier.fillMaxWidth(),
        leading = { Icon(Icons.Rounded.Lock, contentDescription = null, tint = p.glossyButtonText, modifier = Modifier.size(16.dp)) },
    )

    // Profile Fields
    AeroGlassCard {
        Text("EDIT PROFILE", color = p.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.height(6.dp))
        AeroInputBox(value = displayName, onValueChange = { displayName = it }, placeholder = "Display Name")
        Spacer(Modifier.height(8.dp))
        AeroInputBox(value = bio, onValueChange = { bio = it }, placeholder = "Bio", singleLine = false, maxLines = 3)
        Spacer(Modifier.height(8.dp))
        AeroInputBox(value = pronouns, onValueChange = { pronouns = it }, placeholder = "Pronouns")
        Spacer(Modifier.height(8.dp))
        AeroInputBox(value = activity, onValueChange = { activity = it }, placeholder = "Custom status activity")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = allowOneTime, onCheckedChange = { allowOneTime = it }, colors = CheckboxDefaults.colors(checkedColor = p.accent))
            Text("Allow one-time message requests", color = p.textPrimary, fontSize = 13.sp)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = allowGroups, onCheckedChange = { allowGroups = it }, colors = CheckboxDefaults.colors(checkedColor = p.accent))
            Text("Allow friends to add me to groups", color = p.textPrimary, fontSize = 13.sp)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AquaPillButton(
                text = "Save Profile",
                onClick = {
                    vm.updateProfile(displayName, bio, pronouns, allowOneTime, allowGroups)
                    vm.updateActivity(activity)
                },
                compact = true,
                modifier = Modifier.weight(1f),
            )
            AquaPillButton(
                text = "Tickets",
                onClick = { vm.openSheet(MainSheet.SUPPORT_TICKETS) },
                secondary = true,
                compact = true,
                modifier = Modifier.weight(1f),
            )
        }
    }

    // Security & Logout
    AeroGlassCard {
        Text("PASSWORD & SESSION", color = p.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.height(6.dp))
        AeroInputBox(value = oldPass, onValueChange = { oldPass = it }, placeholder = "Current password", visualTransformation = PasswordVisualTransformation())
        Spacer(Modifier.height(6.dp))
        AeroInputBox(value = newPass, onValueChange = { newPass = it }, placeholder = "New password", visualTransformation = PasswordVisualTransformation())
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AquaPillButton(text = "Update Password", onClick = { vm.changePassword(oldPass, newPass) }, secondary = true, compact = true, modifier = Modifier.weight(1f))
            AquaPillButton(text = "Log Out", onClick = { vm.logout() }, danger = true, compact = true, modifier = Modifier.weight(1f))
        }
        HorizontalDivider(color = p.border, modifier = Modifier.padding(vertical = 10.dp))
        Text("ACCOUNT RECOVERY KEY", color = p.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
        Text(
            "Generate a one-time key that can reset your password without losing encrypted chats. The server only stores an encrypted copy.",
            color = p.textSecondary,
            fontSize = 12.sp,
        )
        Spacer(Modifier.height(6.dp))
        AquaPillButton(
            text = "Generate Recovery Key",
            onClick = { vm.generateRecoveryKey() },
            secondary = true,
            compact = true,
        )
        state.generatedRecoveryKey?.let { key ->
            Spacer(Modifier.height(8.dp))
            AeroGlassCard(padding = PaddingValues(10.dp), borderColor = p.accentSecondary) {
                Text(key, color = p.textPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Save this key offline. It will not be shown again.", color = p.textSecondary, fontSize = 11.sp, modifier = Modifier.weight(1f))
                    IconButton(onClick = {
                        clipboard.setText(AnnotatedString(key))
                        vm.showBanner("Recovery key copied")
                    }) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy recovery key", tint = p.accent)
                    }
                }
            }
        }
    }

    var showDeleteConfirm by remember { mutableStateOf(false) }
    AeroPillRowDelete(onClick = { showDeleteConfirm = true })
    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete your Space account?") },
            text = { Text("This permanently removes your profile, messages, Spaces, and encrypted keys. This cannot be undone.") },
            confirmButton = {
                AquaPillButton(
                    text = "Delete Forever",
                    onClick = {
                        showDeleteConfirm = false
                        vm.deleteAccount()
                    },
                    danger = true,
                    compact = true,
                )
            },
            dismissButton = {
                AquaPillButton(text = "Cancel", onClick = { showDeleteConfirm = false }, secondary = true, compact = true)
            },
        )
    }
}

@Composable
private fun AeroPillRowDelete(onClick: () -> Unit) {
    AquaPillButton(
        text = "Delete Account Permanently",
        onClick = onClick,
        danger = true,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun KeyVaultSyncContent(state: SpaceUiState, vm: SpaceViewModel) {
    val p = LocalSpacePalette.current
    val clipboard = LocalClipboardManager.current
    var passphrase by remember { mutableStateOf("") }
    var importBundle by remember { mutableStateOf("") }
    var importPin by remember { mutableStateOf("") }
    var exportPin by remember { mutableStateOf("") }
    var backupPass by remember { mutableStateOf("") }

    state.vaultPromptMessage?.let { msg ->
        AeroGlassCard(borderColor = Color(0xFFF59E0B)) {
            Text(msg, color = p.textPrimary, fontSize = 13.sp)
        }
    }

    AeroGlassCard {
        Text("1. Unlock from Cloud Password Escrow", color = p.textPrimary, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        AeroInputBox(value = passphrase, onValueChange = { passphrase = it }, placeholder = "Account password used on laptop", visualTransformation = PasswordVisualTransformation())
        Spacer(Modifier.height(8.dp))
        AquaPillButton(text = "Unlock Laptop Keys via Rust", onClick = { vm.unlockVaultWithPassphrase(passphrase) }, modifier = Modifier.fillMaxWidth())
    }

    AeroGlassCard {
        Text("2. Import Browser SPACE-KEY-V1 or PIN Vault", color = p.textPrimary, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        AeroInputBox(value = importBundle, onValueChange = { importBundle = it }, placeholder = "Paste SPACE-KEY-V1:... or SPACE-VAULT-V1:...", singleLine = false, maxLines = 3)
        Spacer(Modifier.height(6.dp))
        AeroInputBox(value = importPin, onValueChange = { importPin = it }, placeholder = "PIN (only for SPACE-VAULT-V1)")
        Spacer(Modifier.height(8.dp))
        AquaPillButton(text = "Import & Verify Match", onClick = { vm.importVaultBundle(importBundle, importPin, passphrase) }, modifier = Modifier.fillMaxWidth())
    }

    AeroGlassCard {
        Text("3. Export Portable Key for Another Device", color = p.textPrimary, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        AeroInputBox(value = exportPin, onValueChange = { exportPin = it }, placeholder = "Optional Argon2id Recovery PIN")
        Spacer(Modifier.height(8.dp))
        AquaPillButton(text = "Generate Export Bundle", onClick = { vm.exportVaultBundle(exportPin) }, secondary = true, modifier = Modifier.fillMaxWidth())
        state.exportedVaultString?.let { exported ->
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(exported.take(42) + "...", color = p.accent, fontSize = 11.sp, modifier = Modifier.weight(1f))
                IconButton(onClick = {
                    clipboard.setText(AnnotatedString(exported))
                    vm.showBanner("Copied portable E2EE key to clipboard!")
                }) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy", tint = p.accent)
                }
            }
        }
        HorizontalDivider(color = p.border, modifier = Modifier.padding(vertical = 8.dp))
        AeroInputBox(value = backupPass, onValueChange = { backupPass = it }, placeholder = "Sync cloud backup password", visualTransformation = PasswordVisualTransformation())
        Spacer(Modifier.height(6.dp))
        AquaPillButton(text = "Save Cloud Backup", onClick = { vm.savePasswordEscrow(backupPass) }, secondary = true, compact = true)
    }
}

@Composable
private fun SpacesDiscoveryContent(state: SpaceUiState, vm: SpaceViewModel) {
    val p = LocalSpacePalette.current
    var query by remember { mutableStateOf("") }
    var inviteCode by remember { mutableStateOf("") }

    AeroGlassCard {
        Text("JOIN BY INVITE CODE", color = p.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            AeroInputBox(value = inviteCode, onValueChange = { inviteCode = it }, placeholder = "e.g. aB3x9K", modifier = Modifier.weight(1f))
            AquaPillButton(text = "Join", onClick = { vm.joinSpaceByInvite(inviteCode) }, compact = true)
        }
    }

    AeroInputBox(value = query, onValueChange = { query = it; vm.loadExploreSpaces(it) }, placeholder = "Search public Spaces...")

    state.exploreSpaces.forEach { sp ->
        AeroGlassCard(padding = PaddingValues(12.dp)) {
            Text(sp.name, color = p.textPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
            if (!sp.description.isNullOrBlank()) {
                Text(sp.description, color = p.textSecondary, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                StatusChip(text = "${sp.memberCount ?: 0} members", bg = p.glassStrong)
                Spacer(Modifier.weight(1f))
                AquaPillButton(text = "Join Public Space", onClick = { vm.joinPublicSpace(sp.stableId) }, compact = true)
            }
        }
    }
}

@Composable
private fun SpaceCreatorContent(vm: SpaceViewModel) {
    val p = LocalSpacePalette.current
    var name by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    var cat by remember { mutableStateOf("Community") }
    var isPub by remember { mutableStateOf(false) }

    AeroInputBox(value = name, onValueChange = { name = it }, placeholder = "Space Name")
    AeroInputBox(value = desc, onValueChange = { desc = it }, placeholder = "Description", singleLine = false, maxLines = 3)
    AeroInputBox(value = cat, onValueChange = { cat = it }, placeholder = "Category (Gaming, Tech, Music...)")
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = isPub, onCheckedChange = { isPub = it }, colors = CheckboxDefaults.colors(checkedColor = p.accent))
        Text("Publicly listed in Space Discovery", color = p.textPrimary, fontSize = 13.sp)
    }
    AquaPillButton(text = "Create Space", onClick = { vm.createSpace(name, desc, cat, isPub) }, modifier = Modifier.fillMaxWidth())
}

@Composable
private fun CreateChannelContent(state: SpaceUiState, vm: SpaceViewModel) {
    val sp = state.activeSpaceDetail ?: return
    var chName by remember { mutableStateOf("") }
    var chType by remember { mutableStateOf("text") }
    AeroInputBox(value = chName, onValueChange = { chName = it }, placeholder = "channel-name")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AquaPillButton(text = "# Text", onClick = { chType = "text" }, secondary = chType != "text", compact = true, modifier = Modifier.weight(1f))
        AquaPillButton(text = "🔊 Voice", onClick = { chType = "voice" }, secondary = chType != "voice", compact = true, modifier = Modifier.weight(1f))
    }
    AquaPillButton(text = "Create in ${sp.name}", onClick = { vm.createChannel(sp.stableId, chName, chType) }, modifier = Modifier.fillMaxWidth())
}

@Composable
private fun GroupCreatorContent(state: SpaceUiState, vm: SpaceViewModel) {
    val p = LocalSpacePalette.current
    var groupName by remember { mutableStateOf("") }
    val selectedIds = remember { mutableStateListOf<String>() }

    AeroInputBox(value = groupName, onValueChange = { groupName = it }, placeholder = "Group Chat Name")
    Text("SELECT FRIENDS (${selectedIds.size})", color = p.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    state.friends.forEach { f ->
        val checked = f.userId in selectedIds
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().clickable {
                if (checked) selectedIds.remove(f.userId) else selectedIds.add(f.userId)
            },
        ) {
            Checkbox(checked = checked, onCheckedChange = { if (it) selectedIds.add(f.userId) else selectedIds.remove(f.userId) }, colors = CheckboxDefaults.colors(checkedColor = p.accent))
            Text(f.displayName ?: f.username, color = p.textPrimary, fontSize = 14.sp)
        }
    }
    AquaPillButton(text = "Create Encrypted Group", onClick = { vm.createGroup(groupName, selectedIds.toList()) }, modifier = Modifier.fillMaxWidth())
}

private val NOTE_EMOJIS = listOf("✨", "🎵", "🎮", "☕", "💻", "🌙", "🚀", "❤️", "🔥", "🌊", "🍜", "🛸")
private val NOTE_GIFS = listOf(
    "https://media.giphy.com/media/JIX9t2j0ZTN9S/giphy.gif",
    "https://media.giphy.com/media/3oriO0OEd9QIDdllqo/giphy.gif",
    "https://media.giphy.com/media/13CoXDiaCcCoyk/giphy.gif",
    "https://media.giphy.com/media/ICOgUNjpvO0PC/giphy.gif",
)
private val NOTE_DURATIONS = listOf(
    "1hour" to "1 hour",
    "4hours" to "4 hours",
    "1day" to "1 day",
    "manual" to "Until cleared",
    "custom" to "Custom",
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NoteEditorContent(state: SpaceUiState, vm: SpaceViewModel) {
    val p = LocalSpacePalette.current
    val cur = state.user?.note
    var text by remember(cur) { mutableStateOf(cur?.text.orEmpty()) }
    var emoji by remember(cur) { mutableStateOf(cur?.emoji?.takeIf { it.isNotBlank() } ?: "✨") }
    var gif by remember(cur) { mutableStateOf(cur?.gif.orEmpty()) }
    var duration by remember(cur) {
        mutableStateOf(cur?.duration?.takeIf { key -> NOTE_DURATIONS.any { it.first == key } } ?: "1day")
    }
    var customMinutes by remember(cur) { mutableStateOf((cur?.customDurationMinutes ?: 60).toString()) }

    Text("MOOD EMOJI", color = p.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
    Spacer(Modifier.height(6.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
        NOTE_EMOJIS.forEach { e ->
            Surface(
                shape = RoundedCornerShape(50),
                color = if (emoji == e) p.accent else p.glassStrong,
                border = BorderStroke(1.dp, if (emoji == e) p.accent else p.glassBorder),
                modifier = Modifier.clickable { emoji = if (emoji == e) "" else e },
            ) {
                Text(e, fontSize = 16.sp, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
            }
        }
    }
    Spacer(Modifier.height(10.dp))
    AeroInputBox(value = text, onValueChange = { text = it }, placeholder = "What's on your mind?")
    Spacer(Modifier.height(8.dp))
    AeroInputBox(value = gif, onValueChange = { gif = it }, placeholder = "Paste a GIF URL (optional)")
    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
        NOTE_GIFS.forEach { url ->
            Box(
                modifier = Modifier
                    .width(86.dp)
                    .height(58.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { gif = if (gif == url) "" else url },
            ) {
                AsyncImage(
                    model = url,
                    contentDescription = "Note GIF",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize(),
                )
                if (gif == url) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(p.accent.copy(alpha = 0.38f)),
                    )
                }
            }
        }
    }
    Spacer(Modifier.height(12.dp))
    Text("EXPIRES", color = p.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
    Spacer(Modifier.height(6.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        NOTE_DURATIONS.forEach { (key, label) ->
            Surface(
                shape = RoundedCornerShape(50),
                color = if (duration == key) p.accent else p.glassStrong,
                border = BorderStroke(1.dp, if (duration == key) p.accent else p.glassBorder),
                modifier = Modifier.clickable { duration = key },
            ) {
                Text(
                    label,
                    color = if (duration == key) p.glossyButtonText else p.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                )
            }
        }
    }
    if (duration == "custom") {
        Spacer(Modifier.height(8.dp))
        AeroInputBox(
            value = customMinutes,
            onValueChange = { customMinutes = it.filter(Char::isDigit).take(7) },
            placeholder = "Custom duration in minutes (1 - 527040)",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        )
    }
    if (gif.isNotBlank()) {
        Spacer(Modifier.height(10.dp))
        AsyncImage(
            model = gif,
            contentDescription = "Note preview",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
                .clip(RoundedCornerShape(14.dp)),
        )
    }
    Spacer(Modifier.height(12.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AquaPillButton(
            text = if (cur == null) "Post Note" else "Update Note",
            onClick = {
                val minutes = customMinutes.toIntOrNull()?.coerceIn(1, 527_040)
                vm.saveNote(text, emoji, gif, duration, minutes)
            },
            modifier = Modifier.weight(1f),
        )
        AquaPillButton(text = "Clear", onClick = { vm.deleteNote() }, secondary = true, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun OneTimeRequestContent(vm: SpaceViewModel) {
    var targetId by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    AeroInputBox(value = targetId, onValueChange = { targetId = it }, placeholder = "Recipient User ID")
    AeroInputBox(value = message, onValueChange = { message = it }, placeholder = "Single introductory message...", singleLine = false, maxLines = 4)
    AquaPillButton(text = "Send Request", onClick = { vm.sendOneTimeMessage(targetId, message) }, modifier = Modifier.fillMaxWidth())
}

@Composable
private fun SupportTicketsContent(state: SpaceUiState, vm: SpaceViewModel) {
    val p = LocalSpacePalette.current
    var category by remember { mutableStateOf("account") }
    var subject by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    var email by remember { mutableStateOf(state.user?.email ?: "") }

    AeroInputBox(value = category, onValueChange = { category = it }, placeholder = "Category (account, bug, safety)")
    AeroInputBox(value = subject, onValueChange = { subject = it }, placeholder = "Subject")
    AeroInputBox(value = desc, onValueChange = { desc = it }, placeholder = "Describe what happened...", singleLine = false, maxLines = 4)
    AeroInputBox(value = email, onValueChange = { email = it }, placeholder = "Contact email")
    AquaPillButton(text = "Submit Ticket", onClick = { vm.submitSupportTicket(category, subject, desc, email) }, modifier = Modifier.fillMaxWidth())

    if (state.tickets.isNotEmpty()) {
        Text("RECENT TICKETS (${state.tickets.size})", color = p.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        state.tickets.forEach { t ->
            AeroGlassCard(padding = PaddingValues(10.dp)) {
                Text(t.toString().take(160), color = p.textSecondary, fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun MessageActionsContent(state: SpaceUiState, vm: SpaceViewModel) {
    val p = LocalSpacePalette.current
    val msg = state.selectedMessageForActions ?: return
    val clipboard = LocalClipboardManager.current
    val isMine = msg.senderId == state.user?.userId

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
        listOf("❤️", "😂", "🔥", "👍", "👀", "💯").forEach { emo ->
            Surface(
                shape = RoundedCornerShape(50),
                color = p.glassStrong,
                border = BorderStroke(1.dp, p.glassBorder),
                modifier = Modifier.clickable { vm.reactToMessage(msg.id, emo) },
            ) {
                Text(emo, fontSize = 20.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
            }
        }
    }
    AquaPillButton(
        text = "Reply",
        onClick = { vm.startReply(msg) },
        secondary = true,
        modifier = Modifier.fillMaxWidth(),
        leading = { Icon(Icons.Rounded.Reply, contentDescription = null, tint = p.textPrimary, modifier = Modifier.size(16.dp)) },
    )
    AquaPillButton(
        text = "Copy Text",
        onClick = {
            clipboard.setText(AnnotatedString(msg.decoded.text))
            vm.closeSheet()
            vm.showBanner("Copied message text")
        },
        secondary = true,
        modifier = Modifier.fillMaxWidth(),
        leading = { Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = p.textPrimary, modifier = Modifier.size(16.dp)) },
    )
    AquaPillButton(
        text = "Save Personal Bookmark",
        onClick = { vm.bookmarkPrivateMessage(msg) },
        secondary = true,
        modifier = Modifier.fillMaxWidth(),
        leading = { Icon(Icons.Rounded.Star, contentDescription = null, tint = p.accentSecondary, modifier = Modifier.size(16.dp)) },
    )
    if (state.activeRoom is ActiveRoomTarget.SpaceChannel) {
        AquaPillButton(
            text = "Pin in Channel",
            onClick = { vm.pinMessageToChannel(msg) },
            secondary = true,
            modifier = Modifier.fillMaxWidth(),
            leading = { Icon(Icons.Rounded.PushPin, contentDescription = null, tint = p.accent, modifier = Modifier.size(16.dp)) },
        )
    }
    if (isMine) {
        AquaPillButton(
            text = "Edit Message",
            onClick = { vm.startEdit(msg) },
            secondary = true,
            modifier = Modifier.fillMaxWidth(),
            leading = { Icon(Icons.Rounded.Edit, contentDescription = null, tint = p.accent, modifier = Modifier.size(16.dp)) },
        )
        AquaPillButton(
            text = "Delete Message",
            onClick = { vm.deleteMessage(msg.id) },
            danger = true,
            modifier = Modifier.fillMaxWidth(),
            leading = { Icon(Icons.Rounded.Delete, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp)) },
        )
    }
}

@Composable
private fun SavedMessagesContent(state: SpaceUiState, vm: SpaceViewModel) {
    val p = LocalSpacePalette.current
    val inSpaceChannel = state.activeRoom is ActiveRoomTarget.SpaceChannel
    var showPins by remember { mutableStateOf(false) }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        AquaPillButton(
            text = "My Saved (${state.savedMessages.size})",
            onClick = { showPins = false },
            secondary = showPins,
            compact = true,
        )
        if (inSpaceChannel) {
            AquaPillButton(
                text = "Channel Pins (${state.channelPins.size})",
                onClick = { showPins = true },
                secondary = !showPins,
                compact = true,
            )
        }
    }

    if (!showPins) {
        if (state.savedMessages.isEmpty()) {
            Text(
                "Tap and hold any message, then choose Save Personal Bookmark. Your stars appear here and survive across all devices.",
                color = p.textSecondary,
                fontSize = 13.sp,
            )
        }
        state.savedMessages.forEach { item ->
            AeroGlassCard(padding = PaddingValues(10.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = item.roomLabel?.takeIf { it.isNotBlank() } ?: "Conversation",
                        color = p.accentSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    Text(
                        text = item.preview?.takeIf { it.isNotBlank() } ?: "[No preview]",
                        color = p.textPrimary,
                        fontSize = 13.sp,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${item.senderName ?: "Unknown"} • ${item.messageCreatedAt?.take(10) ?: item.createdAt?.take(10) ?: ""}",
                        color = p.textSecondary,
                        fontSize = 10.sp,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        AquaPillButton(
                            text = "Jump",
                            onClick = {
                                vm.jumpToSavedRoom(
                                    roomId = item.roomId,
                                    messageId = item.messageId,
                                    spaceIdHint = item.spaceId,
                                    channelIdHint = item.channelId,
                                )
                            },
                            compact = true,
                        )
                        AquaPillButton(
                            text = "Remove",
                            onClick = { vm.removeSavedMessage(item) },
                            secondary = true,
                            compact = true,
                        )
                    }
                }
            }
        }
    } else {
        if (state.channelPins.isEmpty()) {
            Text("No pinned messages in this channel yet.", color = p.textSecondary, fontSize = 13.sp)
        }
        state.channelPins.forEach { pin ->
            AeroGlassCard(padding = PaddingValues(10.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "PINNED BY ${pin.pinnedByName?.uppercase() ?: "MEMBER"}",
                        color = p.accent,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    Text(
                        text = pin.preview?.takeIf { it.isNotBlank() } ?: "[No preview]",
                        color = p.textPrimary,
                        fontSize = 13.sp,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        AquaPillButton(
                            text = "Jump",
                            onClick = {
                                vm.jumpToSavedRoom(
                                    roomId = pin.roomId,
                                    messageId = pin.messageId,
                                    spaceIdHint = pin.spaceId,
                                    channelIdHint = pin.channelId,
                                )
                            },
                            compact = true,
                        )
                        AquaPillButton(
                            text = "Unpin",
                            onClick = { vm.removeChannelPin(pin) },
                            secondary = true,
                            compact = true,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MemberProfileContent(state: SpaceUiState, vm: SpaceViewModel) {
    val p = LocalSpacePalette.current
    val member = state.selectedMemberProfile ?: return
    var nickname by remember { mutableStateOf("") }

    AeroGlassCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SpaceAvatar(name = member.displayName ?: member.username, avatarUrl = member.avatar, size = 54.dp, status = member.status, serverUrl = state.serverUrl)
            Spacer(Modifier.width(12.dp))
            Column {
                Text(member.displayName ?: member.username, color = p.textPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
                Text("@${member.username}", color = p.textSecondary, fontSize = 12.sp)
                if (!member.bio.isNullOrBlank()) {
                    Text(member.bio, color = p.textPrimary, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
    }

    AquaPillButton(text = "Open Encrypted DM", onClick = { vm.openDirectMessage(member); vm.closeSheet() }, modifier = Modifier.fillMaxWidth())
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        AeroInputBox(value = nickname, onValueChange = { nickname = it }, placeholder = "Set friend nickname...", modifier = Modifier.weight(1f))
        AquaPillButton(text = "Save", onClick = { vm.setNickname(member.userId, nickname) }, secondary = true, compact = true)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AquaPillButton(text = "Block User", onClick = { vm.blockUser(member.userId) }, danger = true, compact = true, modifier = Modifier.weight(1f))
        AquaPillButton(text = "Report", onClick = { vm.openReportUser(member) }, secondary = true, compact = true, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun ReportUserContent(state: SpaceUiState, vm: SpaceViewModel) {
    val target = state.reportTargetUser ?: return
    var reason by remember { mutableStateOf("Harassment or spam") }
    var details by remember { mutableStateOf("") }
    AeroInputBox(value = reason, onValueChange = { reason = it }, placeholder = "Reason")
    AeroInputBox(value = details, onValueChange = { details = it }, placeholder = "Additional details", singleLine = false, maxLines = 4)
    AquaPillButton(text = "Submit Report for @${target.username}", onClick = { vm.submitUserReport(target.userId, reason, details) }, danger = true, modifier = Modifier.fillMaxWidth())
}
