package app.space.mobile.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.space.mobile.ui.SpaceUiState
import app.space.mobile.ui.theme.GlassPanel
import app.space.mobile.ui.theme.SpacePalette

@Composable
fun KeyUnlockScreen(state: SpaceUiState, onUnlock: (String) -> Unit) {
    var passphrase by remember { mutableStateOf("") }
    Box(
        modifier = Modifier.fillMaxSize().background(SpacePalette.background).imePadding(),
        contentAlignment = Alignment.Center,
    ) {
        GlassPanel(modifier = Modifier.fillMaxWidth().padding(20.dp)) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(Icons.Rounded.Lock, null, tint = SpacePalette.accentBright, modifier = Modifier.height(32.dp))
                Spacer(Modifier.height(12.dp))
                Text("Unlock encrypted chats", color = SpacePalette.text, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                Text("Enter your account password to restore your Space key.", color = SpacePalette.secondary, fontSize = 12.sp)
                Spacer(Modifier.height(16.dp))
                OutlinedTextField(
                    value = passphrase,
                    onValueChange = { passphrase = it },
                    label = { Text("Account password") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = SpacePalette.text,
                        unfocusedTextColor = SpacePalette.text,
                        focusedBorderColor = SpacePalette.accent,
                        unfocusedBorderColor = SpacePalette.border,
                    ),
                )
                state.authError?.let { Text(it, color = SpacePalette.danger, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp)) }
                Button(
                    onClick = { onUnlock(passphrase) },
                    enabled = passphrase.isNotBlank() && !state.authBusy,
                    modifier = Modifier.fillMaxWidth().padding(top = 15.dp).height(48.dp),
                    shape = RoundedCornerShape(13.dp),
                ) {
                    if (state.authBusy) CircularProgressIndicator(modifier = Modifier.height(19.dp), strokeWidth = 2.dp, color = Color.White)
                    else Text("Unlock", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
