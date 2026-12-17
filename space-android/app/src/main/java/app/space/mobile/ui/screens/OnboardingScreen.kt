package app.space.mobile.ui.screens

import android.net.Uri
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import app.space.mobile.ui.SpaceUiState
import app.space.mobile.ui.theme.AeroTextField
import app.space.mobile.ui.theme.FrutigerButton
import app.space.mobile.ui.theme.SpaceBackdrop
import app.space.mobile.ui.theme.SpacePalette
import app.space.mobile.ui.theme.mix

/**
 * Mobile port of homepage/src/components/OnboardingModal.tsx:
 * serif display headings, bordered panel, avatar ring, benefit list and the
 * glossy primary button.
 */
@Composable
fun OnboardingScreen(
    state: SpaceUiState,
    onComplete: (String, Uri?) -> Unit,
) {
    var displayName by remember { mutableStateOf(state.user?.displayName.orEmpty()) }
    var avatar by remember { mutableStateOf<Uri?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { avatar = it }
    SpaceBackdrop(modifier = Modifier.imePadding()) {
        Box(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            val shape = RoundedCornerShape(24.dp)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
                    .clip(shape)
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                SpacePalette.panel.mix(Color.White, if (SpacePalette.isLight) 0.35f else 0.08f),
                                SpacePalette.panel,
                            ),
                        ),
                    )
                    .border(2.dp, SpacePalette.border, shape)
                    .verticalScroll(rememberScrollState()),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(SpacePalette.surface.copy(alpha = 0.72f))
                        .padding(20.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Person, null, tint = SpacePalette.accent, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(7.dp))
                        Text(
                            "PROFILE SETUP",
                            color = SpacePalette.accent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 2.sp,
                            fontFamily = FontFamily.Serif,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "What should we call you?",
                        color = SpacePalette.text,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = (-0.4).sp,
                        fontFamily = FontFamily.Serif,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "This is how you'll appear across Space. You can always change it later.",
                        color = SpacePalette.secondary,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                    )
                }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(SpacePalette.border),
                )
                Column(
                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier = Modifier
                            .size(92.dp)
                            .clip(CircleShape)
                            .background(SpacePalette.surface)
                            .border(3.dp, SpacePalette.border, CircleShape)
                            .clickable { picker.launch("image/*") },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (avatar != null) {
                            AsyncImage(
                                model = avatar,
                                contentDescription = "Profile avatar",
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Text(
                                (displayName.trim().take(1).ifBlank { "?" }).uppercase(),
                                color = SpacePalette.secondary,
                                fontSize = 32.sp,
                                fontWeight = FontWeight.Black,
                                fontFamily = FontFamily.Serif,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(SpacePalette.accent)
                                .border(2.dp, SpacePalette.panel, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.AddAPhoto, "Choose avatar", tint = Color.White, modifier = Modifier.size(14.dp))
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                    AeroTextField(
                        value = displayName,
                        onValueChange = { if (it.length <= 32) displayName = it },
                        placeholder = "Display name",
                        leading = Icons.Rounded.Fingerprint,
                        modifier = Modifier.fillMaxWidth(),
                        onDone = {
                            if (displayName.isNotBlank() && !state.onboardingBusy) {
                                onComplete(displayName.trim(), avatar)
                            }
                        },
                    )
                    state.onboardingError?.let {
                        Text(
                            it,
                            color = SpacePalette.danger,
                            fontSize = 12.sp,
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                            textAlign = TextAlign.Start,
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        BenefitRow(Icons.Rounded.Lock, "Display name is separate from your @username.")
                        BenefitRow(Icons.Rounded.Visibility, "Visible to everyone you chat with.")
                    }
                    Spacer(Modifier.height(20.dp))
                    FrutigerButton(
                        text = if (state.onboardingBusy) "Setting up your profile…" else "Continue",
                        onClick = { onComplete(displayName.trim(), avatar) },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = displayName.isNotBlank() && !state.onboardingBusy,
                        height = 48.dp,
                    )
                }
            }
        }
    }
}

@Composable
private fun BenefitRow(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = SpacePalette.accent, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(9.dp))
        Text(text, color = SpacePalette.secondary, fontSize = 12.sp, lineHeight = 16.sp)
    }
}
