package app.space.mobile.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import app.space.mobile.ui.SpaceUiState
import app.space.mobile.ui.theme.GlassPanel
import app.space.mobile.ui.theme.SpacePalette

@Composable
fun OnboardingScreen(
    state: SpaceUiState,
    onComplete: (String, Uri?) -> Unit,
) {
    var displayName by remember { mutableStateOf(state.user?.displayName.orEmpty()) }
    var avatar by remember { mutableStateOf<Uri?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { avatar = it }
    Box(
        modifier = Modifier.fillMaxSize().background(SpacePalette.background).imePadding(),
        contentAlignment = Alignment.Center,
    ) {
        GlassPanel(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("PROFILE SETUP", color = SpacePalette.accentBright, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 2.sp)
                Spacer(Modifier.height(9.dp))
                Text("What should we call you?", color = SpacePalette.text, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                Text("Your display name is separate from your username.", color = SpacePalette.secondary, fontSize = 12.sp)
                Spacer(Modifier.height(20.dp))
                Box(
                    modifier = Modifier.size(82.dp).clip(CircleShape).background(SpacePalette.raised).clickable { picker.launch("image/*") },
                    contentAlignment = Alignment.Center,
                ) {
                    if (avatar != null) {
                        AsyncImage(model = avatar, contentDescription = "Profile avatar", modifier = Modifier.fillMaxSize())
                    } else {
                        Icon(Icons.Rounded.AddAPhoto, "Choose avatar", tint = SpacePalette.accentBright, modifier = Modifier.size(27.dp))
                    }
                }
                Spacer(Modifier.height(16.dp))
                OutlinedTextField(
                    value = displayName,
                    onValueChange = { if (it.length <= 32) displayName = it },
                    label = { Text("Display name") },
                    placeholder = { Text("Display name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = SpacePalette.text,
                        unfocusedTextColor = SpacePalette.text,
                        focusedBorderColor = SpacePalette.accent,
                        unfocusedBorderColor = SpacePalette.border,
                    ),
                )
                state.onboardingError?.let {
                    Text(it, color = SpacePalette.danger, fontSize = 12.sp, modifier = Modifier.padding(top = 9.dp))
                }
                Button(
                    onClick = { onComplete(displayName.trim(), avatar) },
                    enabled = displayName.isNotBlank() && !state.onboardingBusy,
                    modifier = Modifier.fillMaxWidth().padding(top = 16.dp).height(48.dp),
                    shape = RoundedCornerShape(13.dp),
                ) {
                    if (state.onboardingBusy) CircularProgressIndicator(modifier = Modifier.size(19.dp), strokeWidth = 2.dp)
                    else Text("Continue", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
