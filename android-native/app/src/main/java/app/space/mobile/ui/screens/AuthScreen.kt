package app.space.mobile.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.space.mobile.ui.MainSheet
import app.space.mobile.ui.SpaceUiState
import app.space.mobile.ui.SpaceViewModel
import app.space.mobile.ui.theme.ALL_SPACE_THEMES
import app.space.mobile.ui.theme.AeroGlassCard
import app.space.mobile.ui.theme.AeroInputBox
import app.space.mobile.ui.theme.AquaPillButton
import app.space.mobile.ui.theme.FrutigerBackdrop
import app.space.mobile.ui.theme.LocalSpacePalette
import app.space.mobile.ui.theme.StatusChip
import java.security.SecureRandom

private enum class AuthTab { LOGIN, SIGNUP, RECOVER }

@Composable
fun AuthScreen(
    state: SpaceUiState,
    vm: SpaceViewModel,
) {
    val p = LocalSpacePalette.current
    var tab by remember { mutableStateOf(AuthTab.LOGIN) }
    var serverExpanded by remember { mutableStateOf(false) }
    var serverInput by remember(state.serverUrl) { mutableStateOf(state.serverUrl) }

    // Login state
    var loginId by remember { mutableStateOf("") }
    var loginPass by remember { mutableStateOf("") }
    var showLoginPass by remember { mutableStateOf(false) }

    // Signup state
    var suUsername by remember { mutableStateOf("") }
    var suEmail by remember { mutableStateOf("") }
    var suDisplay by remember { mutableStateOf("") }
    var suPass by remember { mutableStateOf("") }
    var suRecovery by remember { mutableStateOf("") }

    // Recover state
    var recUsername by remember { mutableStateOf("") }
    var recKey by remember { mutableStateOf("") }
    var recNewPass by remember { mutableStateOf("") }

    FrutigerBackdrop(
        modifier = Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .imePadding(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Brand + Theme Preview Ribbon
            AeroGlassCard(padding = PaddingValues(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "SPACE",
                            color = p.accent,
                            fontWeight = FontWeight.Black,
                            fontSize = 24.sp,
                            letterSpacing = 2.sp,
                        )
                        Text(
                            text = "Zero-Knowledge E2EE Chat • Rust + Compose",
                            color = p.textSecondary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    StatusChip(
                        text = ALL_SPACE_THEMES.firstOrNull { it.id == state.themeId }?.eraTag ?: "Aero",
                        bg = p.accent.copy(alpha = 0.22f),
                    )
                }

                Spacer(Modifier.height(10.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ALL_SPACE_THEMES.take(8).forEach { theme ->
                        val selected = theme.id == state.themeId
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (selected) theme.accent else p.surface,
                            border = BorderStroke(1.dp, if (selected) Color.White else p.glassBorder),
                            modifier = Modifier.clickable { vm.setTheme(theme.id) },
                        ) {
                            Text(
                                text = theme.label,
                                color = if (selected) theme.glossyButtonText else p.textPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                        }
                    }
                }
            }

            // Wi-Fi Server Connection Card (Rust probed + LAN discovery)
            AeroGlassCard(padding = PaddingValues(12.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { serverExpanded = !serverExpanded },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Wifi,
                            contentDescription = "Server",
                            tint = if (state.serverProbeResult?.ok == true) p.onlineGreen else p.accent,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = state.serverUrl,
                                color = p.textPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = when {
                                    state.isProbingServer -> "Probing server via Rust..."
                                    state.serverProbeResult?.ok == true -> "Connected (${state.serverProbeResult.latencyMs} ms)"
                                    state.serverProbeResult != null -> state.serverProbeResult.error ?: "Unreachable"
                                    else -> "Tap to configure Wi-Fi / LAN server"
                                },
                                color = if (state.serverProbeResult?.ok == true) p.onlineGreen else p.textSecondary,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    AquaPillButton(
                        text = if (serverExpanded) "Hide" else "Server",
                        onClick = { serverExpanded = !serverExpanded },
                        secondary = true,
                        compact = true,
                    )
                }

                AnimatedVisibility(visible = serverExpanded) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AeroInputBox(
                            value = serverInput,
                            onValueChange = { serverInput = it },
                            placeholder = "http://192.168.1.8:3000",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            AquaPillButton(
                                text = if (state.isProbingServer) "Testing..." else "Connect & Test",
                                onClick = { vm.probeServer(serverInput) },
                                enabled = !state.isProbingServer,
                                compact = true,
                                modifier = Modifier.weight(1f),
                            )
                            AquaPillButton(
                                text = if (state.isScanningLan) "Scanning Wi-Fi..." else "Auto-Discover LAN",
                                onClick = { vm.scanLocalWifi() },
                                enabled = !state.isScanningLan,
                                secondary = true,
                                compact = true,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        state.discoveredServers.forEach { hit ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = p.glassStrong,
                                border = BorderStroke(1.dp, p.glassBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        serverInput = hit.url
                                        vm.probeServer(hit.url)
                                    },
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(hit.url, color = p.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    Text("${hit.latencyMs}ms", color = p.onlineGreen, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            // Auth Card
            AeroGlassCard(padding = PaddingValues(16.dp)) {
                // Mode Tabs
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AuthTab.entries.forEach { item ->
                        val active = tab == item
                        AquaPillButton(
                            text = when (item) {
                                AuthTab.LOGIN -> "Sign In"
                                AuthTab.SIGNUP -> "Sign Up"
                                AuthTab.RECOVER -> "Recover"
                            },
                            onClick = { tab = item },
                            secondary = !active,
                            compact = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))

                state.authError?.let { err ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFEF4444).copy(alpha = 0.18f),
                        border = BorderStroke(1.dp, Color(0xFFEF4444)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp),
                    ) {
                        Text(err, color = p.textPrimary, fontSize = 13.sp, modifier = Modifier.padding(10.dp))
                    }
                }

                state.authNotice?.let { notice ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = p.onlineGreen.copy(alpha = 0.18f),
                        border = BorderStroke(1.dp, p.onlineGreen),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp),
                    ) {
                        Text(notice, color = p.textPrimary, fontSize = 13.sp, modifier = Modifier.padding(10.dp))
                    }
                }

                when (tab) {
                    AuthTab.LOGIN -> {
                        Text("Username or Email", color = p.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(4.dp))
                        AeroInputBox(
                            value = loginId,
                            onValueChange = { loginId = it },
                            placeholder = "dxamm5 or user@domain.com",
                        )
                        Spacer(Modifier.height(10.dp))
                        Text("Password", color = p.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(4.dp))
                        AeroInputBox(
                            value = loginPass,
                            onValueChange = { loginPass = it },
                            placeholder = "Enter password",
                            visualTransformation = if (showLoginPass) VisualTransformation.None else PasswordVisualTransformation(),
                            trailing = {
                                Text(
                                    text = if (showLoginPass) "Hide" else "Show",
                                    color = p.accent,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.clickable { showLoginPass = !showLoginPass },
                                )
                            },
                        )
                        Spacer(Modifier.height(14.dp))
                        AquaPillButton(
                            text = if (state.isLoadingAuth) "Signing In & Syncing E2EE..." else "Log In to Space",
                            onClick = { vm.login(loginId, loginPass) },
                            enabled = !state.isLoadingAuth,
                            modifier = Modifier.fillMaxWidth(),
                            leading = {
                                if (state.isLoadingAuth) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = p.glossyButtonText)
                                } else {
                                    Icon(Icons.Rounded.Lock, contentDescription = null, tint = p.glossyButtonText, modifier = Modifier.size(16.dp))
                                }
                            },
                        )
                    }

                    AuthTab.SIGNUP -> {
                        Text("Username", color = p.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(4.dp))
                        AeroInputBox(
                            value = suUsername,
                            onValueChange = {
                                suUsername = it
                                vm.checkUsernameAvailable(it)
                            },
                            placeholder = "unique_handle",
                        )
                        state.usernameCheckMessage?.let { msg ->
                            Text(
                                text = msg,
                                color = if (state.usernameCheckValid == true) p.onlineGreen else Color(0xFFEF4444),
                                fontSize = 11.sp,
                                modifier = Modifier.padding(top = 3.dp),
                            )
                        }

                        Spacer(Modifier.height(10.dp))
                        Text("Real Email (verified domain & MX)", color = p.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(4.dp))
                        AeroInputBox(
                            value = suEmail,
                            onValueChange = { suEmail = it },
                            placeholder = "you@proton.me or gmail.com",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            trailing = {
                                Text(
                                    text = "Verify",
                                    color = p.accent,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.clickable { vm.checkEmailAvailable(suEmail) },
                                )
                            },
                        )
                        state.emailCheckMessage?.let { msg ->
                            Text(
                                text = msg,
                                color = if (state.emailCheckValid == true) p.onlineGreen else Color(0xFFEF4444),
                                fontSize = 11.sp,
                                modifier = Modifier.padding(top = 3.dp),
                            )
                        }

                        Spacer(Modifier.height(10.dp))
                        Text("Display Name", color = p.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(4.dp))
                        AeroInputBox(value = suDisplay, onValueChange = { suDisplay = it }, placeholder = "How friends see you")

                        Spacer(Modifier.height(10.dp))
                        Text("Password (HIBP breach check enabled)", color = p.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(4.dp))
                        AeroInputBox(
                            value = suPass,
                            onValueChange = {
                                suPass = it
                                vm.checkPasswordBreach(it)
                            },
                            placeholder = "Minimum 6 characters",
                            visualTransformation = PasswordVisualTransformation(),
                        )

                        if (state.pwnedBreachCount > 0) {
                            Spacer(Modifier.height(8.dp))
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xFFF59E0B).copy(alpha = 0.22f),
                                border = BorderStroke(1.dp, Color(0xFFF59E0B)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(
                                        text = "Breach Warning: This password appeared in ${state.pwnedBreachCount} known data breaches. Space does NOT hold responsibility if you use a breached password, though our support team will still help if needed.",
                                        color = p.textPrimary,
                                        fontSize = 12.sp,
                                    )
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Checkbox(
                                            checked = state.ignorePwnedWarning,
                                            onCheckedChange = { vm.setIgnorePwnedWarning(it) },
                                            colors = CheckboxDefaults.colors(checkedColor = p.accent),
                                        )
                                        Text(
                                            text = "Ignore breach warning & continue anyway",
                                            color = p.textPrimary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(10.dp))
                        Text("Account Recovery Key", color = p.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(4.dp))
                        AeroInputBox(
                            value = suRecovery,
                            onValueChange = { suRecovery = it },
                            placeholder = "Secret recovery phrase",
                            trailing = {
                                IconButton(
                                    onClick = { suRecovery = generateReadableRecoveryKey() },
                                    modifier = Modifier.size(24.dp),
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = "Generate", tint = p.accent)
                                }
                            },
                        )

                        Spacer(Modifier.height(14.dp))
                        val blockedByPwned = state.pwnedBreachCount > 0 && !state.ignorePwnedWarning
                        AquaPillButton(
                            text = if (state.isLoadingAuth) "Creating Account..." else "Create Space Account",
                            onClick = {
                                vm.signup(suUsername, suEmail, suPass, suDisplay, suRecovery, state.ignorePwnedWarning)
                            },
                            enabled = !state.isLoadingAuth && !blockedByPwned,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    AuthTab.RECOVER -> {
                        Text("Username", color = p.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(4.dp))
                        AeroInputBox(value = recUsername, onValueChange = { recUsername = it }, placeholder = "Your handle")
                        Spacer(Modifier.height(10.dp))
                        Text("Recovery Key", color = p.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(4.dp))
                        AeroInputBox(value = recKey, onValueChange = { recKey = it }, placeholder = "Saved recovery key")
                        Spacer(Modifier.height(10.dp))
                        Text("New Password", color = p.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(4.dp))
                        AeroInputBox(
                            value = recNewPass,
                            onValueChange = { recNewPass = it },
                            placeholder = "New strong password",
                            visualTransformation = PasswordVisualTransformation(),
                        )
                        Spacer(Modifier.height(14.dp))
                        AquaPillButton(
                            text = if (state.isLoadingAuth) "Resetting..." else "Reset Password",
                            onClick = { vm.resetPasswordWithRecovery(recUsername, recKey, recNewPass) },
                            enabled = !state.isLoadingAuth,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            // Support Footer
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
            ) {
                AquaPillButton(
                    text = "Need Help? Support Tickets",
                    onClick = { vm.openSheet(MainSheet.SUPPORT_TICKETS) },
                    secondary = true,
                    compact = true,
                )
            }
        }
    }
}

private fun generateReadableRecoveryKey(): String {
    val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    val rng = SecureRandom()
    return (1..4).joinToString("-") {
        (1..4).map { chars[rng.nextInt(chars.length)] }.joinToString("")
    }
}
