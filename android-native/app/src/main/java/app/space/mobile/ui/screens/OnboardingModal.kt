package app.space.mobile.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.space.mobile.ui.SpaceUiState
import app.space.mobile.ui.SpaceViewModel
import app.space.mobile.ui.theme.AeroGlassCard
import app.space.mobile.ui.theme.AeroInputBox
import app.space.mobile.ui.theme.AquaPillButton
import app.space.mobile.ui.theme.LocalSpacePalette
import app.space.mobile.ui.theme.SpaceAvatar

/**
 * Web-parity first-run profile setup for accounts created without a display name.
 * Mirrors OnboardingModal.tsx: name, avatar upload, then POST /api/auth/onboarding/complete.
 */
@Composable
fun OnboardingModal(state: SpaceUiState, vm: SpaceViewModel) {
    val p = LocalSpacePalette.current
    var displayName by remember { mutableStateOf(state.user?.displayName ?: "") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) vm.uploadOnboardingAvatar(uri)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.82f))
            .systemBarsPadding()
            .imePadding(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 22.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AeroGlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp),
                shape = RoundedCornerShape(24.dp),
                padding = PaddingValues(22.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Person,
                        contentDescription = null,
                        tint = p.accent,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.size(8.dp))
                    Text(
                        text = "PROFILE SETUP",
                        color = p.accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 2.sp,
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "What should we call you?",
                    color = p.textPrimary,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (-0.6).sp,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "This is how other users will see you in chats.",
                    color = p.textSecondary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                )
                Spacer(Modifier.height(18.dp))
                AeroInputBox(
                    value = displayName,
                    onValueChange = { if (it.length <= 32) displayName = it },
                    placeholder = "e.g. Alex",
                )
                Spacer(Modifier.height(18.dp))
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    SpaceAvatar(
                        name = displayName,
                        avatarUrl = state.onboardingAvatarUrl,
                        size = 96.dp,
                        serverUrl = state.serverUrl,
                        modifier = Modifier.clickable { picker.launch("image/*") },
                    )
                    Spacer(Modifier.height(10.dp))
                    AquaPillButton(
                        text = if (state.onboardingBusy) "Uploading..." else "Choose Avatar",
                        onClick = { picker.launch("image/*") },
                        secondary = true,
                        compact = true,
                        enabled = !state.onboardingBusy,
                        leading = {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = p.accent,
                                modifier = Modifier.size(15.dp),
                            )
                        },
                    )
                }
                Spacer(Modifier.height(18.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = p.accent,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.size(9.dp))
                    Text(
                        text = "Display name is separate from your @username.",
                        color = p.textSecondary,
                        fontSize = 13.sp,
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Person,
                        contentDescription = null,
                        tint = p.accent,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.size(9.dp))
                    Text(
                        text = "Visible to everyone you chat with.",
                        color = p.textSecondary,
                        fontSize = 13.sp,
                    )
                }
                state.onboardingError?.let { error ->
                    Spacer(Modifier.height(14.dp))
                    AeroGlassCard(
                        padding = PaddingValues(10.dp),
                        borderColor = Color(0xFFF59E0B),
                    ) {
                        Text(error, color = p.textPrimary, fontSize = 12.sp)
                    }
                }
                Spacer(Modifier.height(20.dp))
                AquaPillButton(
                    text = if (state.onboardingBusy) "Setting up your profile..." else "Complete Setup",
                    onClick = { vm.completeOnboarding(displayName) },
                    enabled = displayName.isNotBlank() && !state.onboardingBusy,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
