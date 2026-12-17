package app.space.mobile.ui.screens

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject
import app.space.mobile.ui.SpaceUiState
import app.space.mobile.ui.theme.SpacePalette
import app.space.mobile.ui.theme.mix
import app.space.mobile.ui.theme.AeroSwitch as Switch
import app.space.mobile.ui.theme.FrutigerActionButton as Button
import app.space.mobile.ui.theme.FrutigerIconButton

private val sections = listOf(
    "Account",
    "Appearance",
    "Chat & Media",
    "Voice & Video",
    "Notifications",
    "Privacy & Safety",
    "About & Diagnostics",
)

private val builtInThemes = listOf(
    "frutiger-aero",
    "frutiger-eco",
    "frutiger-aurora",
    "frutiger-metro",
    "frutiger-aqua",
    "frutiger-glacier",
    "frutiger-solar",
    "frutiger-technozen",
    "emo-rawr",
    "cyber-goth",
    "vaporwave",
    "scene-queen",
    "y2k",
    "dormant",
    "vector-bloom",
    "superflat-pop",
)

@Composable
fun SettingsScreen(
    state: SpaceUiState,
    onBack: () -> Unit,
    onLogout: () -> Unit,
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
    onDeleteAccount: () -> Unit,
    notificationPermissionGranted: Boolean,
    onRequestNotificationPermission: () -> Unit,
) {
    var section by remember { mutableStateOf("Account") }
    var confirmLogout by remember { mutableStateOf(false) }
    var changePasswordDialog by remember { mutableStateOf(false) }
    var deleteAccountDialog by remember { mutableStateOf(false) }
    var deleteAccountConfirmation by remember { mutableStateOf("") }
    var exportFeedback by remember { mutableStateOf<String?>(null) }
    var currentPassword by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    val selectedCustomColors = remember(state.themeId) { state.themeId.split(':') }
    var customBackground by remember(state.themeId) {
        mutableStateOf(selectedCustomColors.getOrNull(1)?.takeIf { it.matches(Regex("#[0-9A-Fa-f]{6}")) } ?: "#09080C")
    }
    var customPanel by remember(state.themeId) {
        mutableStateOf(selectedCustomColors.getOrNull(2)?.takeIf { it.matches(Regex("#[0-9A-Fa-f]{6}")) } ?: "#14101A")
    }
    var customAccent by remember(state.themeId) {
        mutableStateOf(selectedCustomColors.getOrNull(3)?.takeIf { it.matches(Regex("#[0-9A-Fa-f]{6}")) } ?: "#E50914")
    }
    var customActivity by remember(state.user?.customActivity) {
        mutableStateOf(state.user?.customActivity.orEmpty())
    }
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    var pendingExport by remember { mutableStateOf<String?>(null) }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val content = pendingExport
        pendingExport = null
        if (uri == null) {
            exportFeedback = "Export cancelled."
        } else if (content == null) {
            exportFeedback = "Export data was not ready. Try again."
        } else {
            try {
                val output = context.contentResolver.openOutputStream(uri)
                    ?: throw IllegalStateException("Android could not open the selected export location.")
                output.use { it.write(content.toByteArray(Charsets.UTF_8)) }
                exportFeedback = "Account data exported."
            } catch (error: Exception) {
                exportFeedback = error.message ?: "Could not write the account export."
            }
        }
    }
    LaunchedEffect(Unit) { onLoadPrivacySettings() }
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
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FrutigerIconButton(
                icon = Icons.Rounded.ArrowBack,
                contentDescription = "Back",
                onClick = onBack,
                tint = SpacePalette.text,
                size = 42.dp,
            )
            Text("Settings", color = SpacePalette.text, fontSize = 19.sp, fontWeight = FontWeight.Black)
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(SpacePalette.accent.copy(alpha = 0.30f)),
        )
        Column(modifier = Modifier.fillMaxSize()) {
            LazyRow(
                modifier = Modifier.fillMaxWidth().background(SpacePalette.surface.copy(alpha = 0.55f)),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(sections) { item ->
                    Text(
                        item,
                        color = if (section == item) Color.White else SpacePalette.secondary,
                        fontSize = 11.sp,
                        fontWeight = if (section == item) FontWeight.Black else FontWeight.SemiBold,
                        maxLines = 1,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(
                                if (section == item) {
                                    Brush.verticalGradient(
                                        listOf(
                                            SpacePalette.accent.mix(Color.White, 0.28f),
                                            SpacePalette.accent,
                                        ),
                                    )
                                } else {
                                    Brush.verticalGradient(listOf(SpacePalette.surfaceHover, SpacePalette.surface))
                                },
                            )
                            .border(
                                1.dp,
                                if (section == item) SpacePalette.accent.mix(Color.White, 0.35f) else SpacePalette.border,
                                RoundedCornerShape(999.dp),
                            )
                            .clickable { section = item }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 17.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item {
                    Text(section, color = SpacePalette.text, fontSize = 21.sp, fontWeight = FontWeight.Black)
                    Spacer(Modifier.height(8.dp))
                }
                when (section) {
                    "Account" -> {
                        item { SettingInfo("Profile", state.user?.displayName ?: state.user?.username ?: "Signed in") }
                        item { SettingInfo("Email", state.user?.email ?: "No email address is associated with this account.") }
                        item { SettingInfo("Encryption", if (state.cryptoReady) "Keys protected on this device" else "Key setup required") }
                        item { SettingInfo("Session", if (state.socketConnected) "Connected" else "Reconnecting") }
                        item {
                            Column(
                                modifier = Modifier.fillMaxWidth()
                                    .background(SpacePalette.panel, RoundedCornerShape(13.dp))
                                    .padding(13.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text("Presence", color = SpacePalette.secondary, fontSize = 12.sp)
                                listOf(
                                    "active" to "Online",
                                    "inactive" to "Idle",
                                    "dnd" to "Do not disturb",
                                    "offline" to "Invisible",
                                ).forEach { (value, label) ->
                                    SelectableSettingRow(
                                        title = label,
                                        selected = state.user?.status == value,
                                        onClick = { onUpdatePresenceStatus(value) },
                                    )
                                }
                            }
                        }
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                OutlinedTextField(
                                    value = customActivity,
                                    onValueChange = { if (it.length <= 100) customActivity = it },
                                    label = { Text("Custom activity") },
                                    supportingText = { Text("${customActivity.length}/100") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Button(
                                    onClick = { onUpdateCustomActivity(customActivity) },
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = ButtonDefaults.buttonColors(containerColor = SpacePalette.accent),
                                ) {
                                    Text("Save activity")
                                }
                            }
                        }
                        state.passwordChangeMessage?.let { message -> item { SettingInfo("Password", message) } }
                        item {
                            SettingsAction("Change password", "Refreshes the encrypted key backup for other devices", Icons.Rounded.Security) {
                                currentPassword = ""
                                newPassword = ""
                                changePasswordDialog = true
                            }
                        }
                        item {
                            SettingsAction("Key management", "Review key status and synced devices", Icons.Rounded.Key) {
                                section = "Privacy & Safety"
                            }
                        }
                        item {
                            Button(
                                onClick = { confirmLogout = true },
                                colors = ButtonDefaults.buttonColors(containerColor = SpacePalette.crimson),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Icon(Icons.Rounded.Logout, null)
                                Spacer(Modifier.width(8.dp))
                                Text("Log out")
                            }
                        }
                        item {
                            SettingsAction("Export account data", "Save your profile and local app preferences as JSON", Icons.Rounded.Key) {
                                val profile = state.user
                                val prefs = context.getSharedPreferences("space_settings_v2", Context.MODE_PRIVATE)
                                val export = JSONObject()
                                    .put("exportedAt", System.currentTimeMillis())
                                    .put(
                                        "profile",
                                        JSONObject()
                                            .put("userId", profile?.id)
                                            .put("username", profile?.username)
                                            .put("email", profile?.email)
                                            .put("displayName", profile?.displayName)
                                            .put("bio", profile?.bio)
                                            .put("avatar", profile?.avatarUrl)
                                            .put("banner", profile?.bannerUrl)
                                            .put("status", profile?.status)
                                            .put("customActivity", profile?.customActivity),
                                    )
                                    .put(
                                        "preferences",
                                        JSONObject()
                                            .put("theme", state.themeId)
                                            .put("textScale", state.textScale.toDouble())
                                            .put("compactMessages", prefs.getBoolean("compact_messages", false))
                                            .put("gifAutoplay", prefs.getBoolean("gif_autoplay", true))
                                            .put("voiceMessageSpeed", prefs.getString("voice_speed", "1x"))
                                            .put("messageNotifications", prefs.getBoolean("messageNotifications", true))
                                            .put("friendRequestNotifications", prefs.getBoolean("friendRequestNotifications", true))
                                            .put("callNotifications", prefs.getBoolean("callNotifications", true))
                                            .put("mentionsOnly", prefs.getBoolean("mentionsOnly", false))
                                            .put("soundEnabled", prefs.getBoolean("soundEnabled", true)),
                                    )
                                pendingExport = export.toString(2)
                                exportLauncher.launch("space-account-${profile?.id ?: "export"}.json")
                            }
                        }
                        exportFeedback?.let { feedback -> item { SettingInfo("Data export", feedback) } }
                        item {
                            Button(
                                onClick = {
                                    deleteAccountConfirmation = ""
                                    deleteAccountDialog = true
                                },
                                enabled = !state.accountDeletionBusy,
                                colors = ButtonDefaults.buttonColors(containerColor = SpacePalette.crimson),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Delete account permanently")
                            }
                        }
                    }
                    "Appearance" -> {
                        item {
                            Text("Space theme", color = SpacePalette.secondary, fontSize = 12.sp)
                            Spacer(Modifier.height(6.dp))
                            Column(
                                modifier = Modifier.fillMaxWidth()
                                    .background(SpacePalette.panel, RoundedCornerShape(13.dp))
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text("Custom palette", color = SpacePalette.text, fontWeight = FontWeight.SemiBold)
                                Text("Enter six-digit hex colors to create a custom theme saved on this device.", color = SpacePalette.secondary, fontSize = 11.sp)
                                OutlinedTextField(
                                    value = customBackground,
                                    onValueChange = { customBackground = it.take(7) },
                                    label = { Text("Background (#RRGGBB)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                OutlinedTextField(
                                    value = customPanel,
                                    onValueChange = { customPanel = it.take(7) },
                                    label = { Text("Panel (#RRGGBB)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                OutlinedTextField(
                                    value = customAccent,
                                    onValueChange = { customAccent = it.take(7) },
                                    label = { Text("Accent (#RRGGBB)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                val validCustomPalette = listOf(customBackground, customPanel, customAccent)
                                    .all { it.matches(Regex("#[0-9A-Fa-f]{6}")) }
                                Button(
                                    onClick = { onThemeChange("custom:$customBackground:$customPanel:$customAccent") },
                                    enabled = validCustomPalette,
                                    colors = ButtonDefaults.buttonColors(containerColor = SpacePalette.accent),
                                    modifier = Modifier.fillMaxWidth(),
                                ) { Text("Apply custom palette") }
                            }
                            builtInThemes.forEach { theme ->
                                SelectableSettingRow(
                                    title = theme.replace('-', ' ').replaceFirstChar { it.uppercase() },
                                    selected = state.themeId == theme,
                                    onClick = { onThemeChange(theme) },
                                )
                            }
                        }
                        item { LocalSliderSetting("Text scale", "text_scale", 0.9f, 1.2f, state.textScale, onTextScaleChange) }
                        item { LocalToggleSetting("Compact messages", "compact_messages", false) }
                    }
                    "Chat & Media" -> {
                        item { LocalToggleSetting("Auto-play GIFs", "gif_autoplay", true) }
                        item { LocalChoiceSetting("Voice message speed", "voice_speed", listOf("1x", "1.5x", "2x")) }
                    }
                    "Voice & Video" -> {
                        item { LocalToggleSetting("Join voice muted", "voice_muted_default", false) }
                        item { LocalToggleSetting("Join calls with camera off", "camera_off_default", true) }
                        item { SettingInfo("Audio output", "Managed by Android audio routing") }
                    }
                    "Notifications" -> {
                        item { LocalToggleSetting("Message alerts", "messageNotifications", true) }
                        item { LocalToggleSetting("Friend request alerts", "friendRequestNotifications", true) }
                        item { LocalToggleSetting("Incoming call alerts", "callNotifications", true) }
                        item { LocalToggleSetting("Mentions only", "mentionsOnly", false) }
                        item { LocalToggleSetting("Notification sounds", "soundEnabled", true) }
                        item { LocalToggleSetting("Android notifications", "desktopNotifications", true) }
                        item {
                            SettingInfo(
                                "System permission",
                                if (notificationPermissionGranted) {
                                    "Android notifications are allowed. Alerts arrive while Space remains connected."
                                } else {
                                    "Allow Android notifications to show alerts while Space remains connected."
                                },
                            )
                        }
                        item {
                            Button(
                                onClick = onRequestNotificationPermission,
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(containerColor = SpacePalette.accent),
                            ) {
                                Text(if (notificationPermissionGranted) "Notification permission granted" else "Enable Android notifications")
                            }
                        }
                        item {
                            SettingInfo("Remote push", "Alerts after Space is fully closed require server-side Firebase push configuration.")
                        }
                    }
                    "Privacy & Safety" -> {
                        item { SettingInfo("Encryption", "Space messages use the web-compatible encrypted envelope.") }
                        item { SettingInfo("Private key", if (state.cryptoReady) "Stored in Android Keystore" else "No unlocked key") }
                        item {
                            Column(
                                modifier = Modifier.fillMaxWidth()
                                    .background(SpacePalette.panel, RoundedCornerShape(13.dp))
                                    .padding(13.dp),
                                verticalArrangement = Arrangement.spacedBy(7.dp),
                            ) {
                                Text("E2EE recovery key", color = SpacePalette.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "Lets you reset a forgotten password and keep access to encrypted message history.",
                                    color = SpacePalette.secondary,
                                    fontSize = 11.sp,
                                )
                                Button(
                                    onClick = onCreateRecoveryKey,
                                    enabled = state.cryptoReady && !state.recoveryKeyBusy,
                                    colors = ButtonDefaults.buttonColors(containerColor = SpacePalette.accent),
                                ) {
                                    if (state.recoveryKeyBusy) {
                                        CircularProgressIndicator(modifier = Modifier.width(18.dp).height(18.dp), strokeWidth = 2.dp)
                                    } else {
                                        Text("Generate recovery key")
                                    }
                                }
                            }
                        }
                        item {
                            RemoteToggleSetting(
                                title = "Allow one-time message requests",
                                checked = state.oneTimeMessagesAllowed,
                                onToggle = onSetOneTimeMessagesAllowed,
                            )
                        }
                        item {
                            RemoteToggleSetting(
                                title = "Allow group additions",
                                checked = state.allowGroupAdds,
                                onToggle = onSetGroupAddsAllowed,
                            )
                        }
                        item { SettingInfo("Group-add exceptions", "Friends listed here may add you even when group additions are disabled.") }
                        items(state.friends, key = { "group-exception-${it.id}" }) { friend ->
                            Row(
                                modifier = Modifier.fillMaxWidth().background(SpacePalette.panel, RoundedCornerShape(13.dp)).padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(friend.displayName ?: friend.username, color = SpacePalette.text, fontSize = 12.sp)
                                    Text("@${friend.username}", color = SpacePalette.secondary, fontSize = 10.sp)
                                }
                                Switch(
                                    checked = friend.id in state.groupAddExceptions,
                                    onCheckedChange = { enabled ->
                                        val updated = state.groupAddExceptions.toMutableSet()
                                        if (enabled) updated.add(friend.id) else updated.remove(friend.id)
                                        onSetGroupAddExceptions(updated.toList())
                                    },
                                )
                            }
                        }
                        item {
                            Text("Blocked users", color = SpacePalette.secondary, fontSize = 12.sp)
                        }
                        if (state.blockedUsers.isEmpty()) {
                            item { SettingInfo("No blocked users", "People you block will appear here.") }
                        } else {
                            items(state.blockedUsers, key = { it.id }) { user ->
                                Row(
                                    modifier = Modifier.fillMaxWidth()
                                        .background(SpacePalette.panel, RoundedCornerShape(13.dp))
                                        .padding(start = 13.dp, end = 5.dp, top = 7.dp, bottom = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(user.displayName ?: user.username, color = SpacePalette.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                        Text("@${user.username}", color = SpacePalette.secondary, fontSize = 11.sp)
                                    }
                                    TextButton(onClick = { onUnblockUser(user.id) }) {
                                        Text("Unblock", color = SpacePalette.accentBright)
                                    }
                                }
                            }
                        }
                    }
                    else -> {
                        item { SettingInfo("Version", "2.0.0 · Android") }
                        item { SettingInfo("Connection", if (state.socketConnected) "Online" else "Offline") }
                        item { SettingInfo("Crypto core", if (state.cryptoReady) "Rust · UniFFI · AES-GCM / RSA-OAEP" else "Not initialized") }
                        item { SettingsAction("Clear local cache", "Remove cached message copies from this device", Icons.Rounded.CleaningServices, onClearCache) }
                    }
                }
            }
        }
    }

    if (confirmLogout) {
        AlertDialog(
            onDismissRequest = { confirmLogout = false },
            title = { Text("Log out of Space?") },
            text = { Text("This device's session will be cleared.") },
            confirmButton = {
                TextButton(onClick = { confirmLogout = false; onLogout() }) {
                    Text("Log out", color = SpacePalette.danger)
                }
            },
            dismissButton = { TextButton(onClick = { confirmLogout = false }) { Text("Cancel") } },
            containerColor = SpacePalette.panel,
        )
    }
    if (deleteAccountDialog) {
        AlertDialog(
            onDismissRequest = {
                if (!state.accountDeletionBusy) deleteAccountDialog = false
            },
            title = { Text("Delete Space account?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "This permanently deletes your account and cannot be undone. Enter your username to confirm.",
                        color = SpacePalette.warning,
                    )
                    OutlinedTextField(
                        value = deleteAccountConfirmation,
                        onValueChange = { deleteAccountConfirmation = it },
                        label = { Text("Username") },
                        singleLine = true,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteAccount()
                    },
                    enabled = !state.accountDeletionBusy &&
                        deleteAccountConfirmation == state.user?.username,
                ) {
                    if (state.accountDeletionBusy) {
                        CircularProgressIndicator(modifier = Modifier.width(18.dp).height(18.dp), strokeWidth = 2.dp)
                    } else {
                        Text("Delete permanently", color = SpacePalette.danger)
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { deleteAccountDialog = false },
                    enabled = !state.accountDeletionBusy,
                ) { Text("Cancel") }
            },
            containerColor = SpacePalette.panel,
        )
    }
    if (changePasswordDialog) {
        AlertDialog(
            onDismissRequest = {
                if (!state.passwordChangeBusy) changePasswordDialog = false
            },
            title = { Text("Change password") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Your E2EE backup will be re-encrypted for cross-device recovery.", color = SpacePalette.secondary, fontSize = 12.sp)
                    OutlinedTextField(
                        value = currentPassword,
                        onValueChange = { currentPassword = it },
                        label = { Text("Current password") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = newPassword,
                        onValueChange = { newPassword = it },
                        label = { Text("New password") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !state.passwordChangeBusy && currentPassword.isNotBlank() && newPassword.length >= 8,
                    onClick = {
                        onChangePassword(currentPassword, newPassword)
                        currentPassword = ""
                        newPassword = ""
                        changePasswordDialog = false
                    },
                ) {
                    if (state.passwordChangeBusy) CircularProgressIndicator(modifier = Modifier.width(18.dp).height(18.dp), strokeWidth = 2.dp)
                    else Text("Update password", color = SpacePalette.accentBright)
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !state.passwordChangeBusy,
                    onClick = { changePasswordDialog = false },
                ) { Text("Cancel") }
            },
            containerColor = SpacePalette.panel,
        )
    }
    state.recoveryKeyToShow?.let { recoveryKey ->
        AlertDialog(
            onDismissRequest = onClearRecoveryKey,
            title = { Text("Save your recovery key") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "This key is shown once. Store it somewhere safe; anyone with it can reset your password and decrypt your messages.",
                        color = SpacePalette.warning,
                        fontSize = 12.sp,
                    )
                    Text(
                        recoveryKey,
                        color = SpacePalette.text,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    clipboard.setText(AnnotatedString(recoveryKey))
                    onClearRecoveryKey()
                }) { Text("Copy and close", color = SpacePalette.accentBright) }
            },
            dismissButton = { TextButton(onClick = onClearRecoveryKey) { Text("Done") } },
            containerColor = SpacePalette.panel,
        )
    }
}

@Composable
private fun SettingInfo(title: String, description: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(
                Brush.verticalGradient(
                    listOf(SpacePalette.surface.copy(alpha = 0.60f), SpacePalette.panel.copy(alpha = 0.94f)),
                ),
            )
            .border(1.dp, SpacePalette.border, RoundedCornerShape(14.dp))
            .padding(13.dp),
    ) {
        Text(title, color = SpacePalette.text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Text(description, color = SpacePalette.secondary, fontSize = 11.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun SettingsAction(title: String, description: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(
                Brush.verticalGradient(
                    listOf(SpacePalette.surfaceHover.copy(alpha = 0.60f), SpacePalette.panel.copy(alpha = 0.94f)),
                ),
            )
            .border(1.dp, SpacePalette.border, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = SpacePalette.accentBright)
        Spacer(Modifier.width(12.dp))
        Column {
            Text(title, color = SpacePalette.text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Text(description, color = SpacePalette.secondary, fontSize = 11.sp)
        }
    }
}

@Composable
private fun SelectableSettingRow(title: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) SpacePalette.accent.copy(alpha = 0.16f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, color = SpacePalette.text, fontSize = 13.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.weight(1f))
        if (selected) Icon(Icons.Rounded.Check, null, tint = SpacePalette.accentBright)
    }
}

@Composable
private fun LocalToggleSetting(title: String, key: String, default: Boolean, onToggle: ((Boolean) -> Unit)? = null) {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("space_settings_v2", Context.MODE_PRIVATE) }
    var checked by remember(key) { mutableStateOf(prefs.getBoolean(key, default)) }
    Row(
        modifier = Modifier.fillMaxWidth().background(SpacePalette.panel, RoundedCornerShape(13.dp)).padding(start = 13.dp, end = 7.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, color = SpacePalette.text, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = {
                checked = it
                prefs.edit().putBoolean(key, it).apply()
                onToggle?.invoke(it)
            },
        )
    }
}

@Composable
private fun RemoteToggleSetting(title: String, checked: Boolean, onToggle: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().background(SpacePalette.panel, RoundedCornerShape(13.dp))
            .padding(start = 13.dp, end = 7.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, color = SpacePalette.text, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onToggle)
    }
}

@Composable
private fun LocalChoiceSetting(title: String, key: String, values: List<String>) {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("space_settings_v2", Context.MODE_PRIVATE) }
    var selected by remember(key) { mutableStateOf(prefs.getString(key, values.first()) ?: values.first()) }
    Column(
        modifier = Modifier.fillMaxWidth().background(SpacePalette.panel, RoundedCornerShape(13.dp)).padding(13.dp),
    ) {
        Text(title, color = SpacePalette.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.padding(top = 8.dp)) {
            values.forEach { value ->
                Text(
                    value,
                    color = if (selected == value) SpacePalette.text else SpacePalette.secondary,
                    fontSize = 10.sp,
                    modifier = Modifier
                        .background(if (selected == value) SpacePalette.accent.copy(alpha = 0.26f) else SpacePalette.surface, RoundedCornerShape(8.dp))
                        .clickable {
                            selected = value
                            prefs.edit().putString(key, value).apply()
                        }
                        .padding(horizontal = 8.dp, vertical = 7.dp),
                )
            }
        }
    }
}

@Composable
private fun LocalSliderSetting(
    title: String,
    key: String,
    min: Float,
    max: Float,
    default: Float,
    onValueChange: (Float) -> Unit,
) {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("space_settings_v2", Context.MODE_PRIVATE) }
    var value by remember(key) { mutableFloatStateOf(prefs.getFloat(key, default)) }
    Column(modifier = Modifier.fillMaxWidth().background(SpacePalette.panel, RoundedCornerShape(13.dp)).padding(13.dp)) {
        Text("$title · ${"%.0f".format(value * 100)}%", color = SpacePalette.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Slider(
            value = value,
            onValueChange = {
                value = it
                prefs.edit().putFloat(key, it).apply()
                onValueChange(it)
            },
            valueRange = min..max,
        )
    }
}
