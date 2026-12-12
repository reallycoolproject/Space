package app.space.mobile.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.space.mobile.ui.theme.GlassPanel
import app.space.mobile.ui.theme.SpacePalette

@Composable
fun AuthScreen(
    isSignUp: Boolean,
    busy: Boolean,
    error: String?,
    serverUrl: String,
    onSubmit: (identifierOrEmail: String, username: String, password: String, serverUrl: String) -> Unit,
    onModeChange: (Boolean) -> Unit,
    onServerUrlChange: (String) -> Unit,
    recoveryBusy: Boolean,
    recoveryError: String?,
    recoveryMessage: String?,
    onRecoverPassword: (String, String, String, String) -> Unit,
    onClearRecoveryNotice: () -> Unit,
) {
    var identifier by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var showPasswordRecovery by remember { mutableStateOf(false) }
    var recoveryIdentifier by remember { mutableStateOf("") }
    var recoveryKey by remember { mutableStateOf("") }
    var recoveryNewPassword by remember { mutableStateOf("") }
    var recoveryPasswordVisible by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    listOf(Color(0xFF2D1742), SpacePalette.background, Color(0xFF09080F))
                )
            )
            .imePadding(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(
                modifier = Modifier
                    .background(
                        Brush.linearGradient(listOf(SpacePalette.accent, SpacePalette.crimson)),
                        CircleShape,
                    )
                    .padding(2.dp)
                    .background(SpacePalette.panel, CircleShape)
                    .padding(horizontal = 17.dp, vertical = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("S", color = SpacePalette.text, fontSize = 34.sp, fontWeight = FontWeight.Black)
            }
            Spacer(Modifier.height(18.dp))
            Text("SPACE", color = SpacePalette.text, fontSize = 27.sp, fontWeight = FontWeight.Black, letterSpacing = 5.sp)
            Text(
                if (isSignUp) "Make your corner of the universe." else "Your people. Your spaces.",
                color = SpacePalette.secondary,
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(28.dp))

            GlassPanel(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(22.dp),
                ) {
                    Text(
                        when {
                            showPasswordRecovery -> "Reset password"
                            isSignUp -> "Create account"
                            else -> "Welcome back"
                        },
                        color = SpacePalette.text,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(18.dp))
                    if (showPasswordRecovery) {
                        AuthField(
                            value = recoveryIdentifier,
                            onValueChange = { recoveryIdentifier = it },
                            label = "Username or email",
                            placeholder = "Username or email",
                            icon = { Icon(Icons.Rounded.AlternateEmail, null) },
                            keyboardType = KeyboardType.Email,
                        )
                        Spacer(Modifier.height(12.dp))
                        AuthField(
                            value = recoveryKey,
                            onValueChange = { recoveryKey = it },
                            label = "Recovery key",
                            placeholder = "Enter your saved recovery key",
                            keyboardType = KeyboardType.Text,
                        )
                        Spacer(Modifier.height(12.dp))
                        AuthField(
                            value = recoveryNewPassword,
                            onValueChange = { recoveryNewPassword = it },
                            label = "New password",
                            placeholder = "At least 8 characters",
                            keyboardType = KeyboardType.Password,
                            passwordVisible = recoveryPasswordVisible,
                            togglePasswordVisibility = { recoveryPasswordVisible = !recoveryPasswordVisible },
                        )
                    } else if (isSignUp) {
                        AuthField(
                            value = identifier,
                            onValueChange = { identifier = it },
                            label = "Email",
                            placeholder = "Email address",
                            icon = { Icon(Icons.Rounded.AlternateEmail, null) },
                            keyboardType = KeyboardType.Email,
                        )
                        Spacer(Modifier.height(12.dp))
                        AuthField(
                            value = username,
                            onValueChange = { username = it },
                            label = "Username",
                            placeholder = "Choose a username",
                            keyboardType = KeyboardType.Text,
                        )
                    } else {
                        AuthField(
                            value = identifier,
                            onValueChange = { identifier = it },
                            label = "Username or email",
                            placeholder = "Username or email",
                            icon = { Icon(Icons.Rounded.AlternateEmail, null) },
                            keyboardType = KeyboardType.Email,
                        )
                    }
                    if (!showPasswordRecovery) {
                        Spacer(Modifier.height(12.dp))
                        AuthField(
                            value = password,
                            onValueChange = { password = it },
                            label = "Password",
                            placeholder = "Password",
                            icon = { Icon(Icons.Rounded.Lock, null) },
                            keyboardType = KeyboardType.Password,
                            passwordVisible = passwordVisible,
                            togglePasswordVisibility = { passwordVisible = !passwordVisible },
                        )
                    }
                    if (isSignUp && password.isNotEmpty() && password.length < 8) {
                        Spacer(Modifier.height(6.dp))
                        Text("Use at least 8 characters.", color = SpacePalette.warning, fontSize = 12.sp)
                    }
                    (if (showPasswordRecovery) recoveryError else error)?.let {
                        Spacer(Modifier.height(12.dp))
                        Text(it, color = SpacePalette.danger, fontSize = 13.sp)
                    }
                    if (showPasswordRecovery && !recoveryMessage.isNullOrBlank()) {
                        Spacer(Modifier.height(12.dp))
                        Text(recoveryMessage, color = SpacePalette.success, fontSize = 13.sp)
                    }
                    Spacer(Modifier.height(18.dp))
                    Button(
                        onClick = {
                            if (showPasswordRecovery) {
                                onRecoverPassword(recoveryIdentifier, recoveryKey, recoveryNewPassword, serverUrl.trim())
                            } else {
                                onSubmit(identifier.trim(), username.trim(), password, serverUrl.trim())
                            }
                        },
                        enabled = if (showPasswordRecovery) {
                            !recoveryBusy && recoveryMessage.isNullOrBlank() &&
                                recoveryIdentifier.isNotBlank() && recoveryKey.isNotBlank() && recoveryNewPassword.length >= 8
                        } else {
                            !busy && identifier.isNotBlank() && password.isNotBlank() &&
                                (!isSignUp || (username.length >= 3 && password.length >= 8))
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = RoundedCornerShape(15.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SpacePalette.accent,
                            contentColor = Color.White,
                            disabledContainerColor = SpacePalette.raised,
                            disabledContentColor = SpacePalette.secondary,
                        ),
                    ) {
                        if (busy || (showPasswordRecovery && recoveryBusy)) {
                            CircularProgressIndicator(modifier = Modifier.padding(4.dp), color = Color.White)
                        } else {
                            Text(
                                when {
                                    showPasswordRecovery -> "Reset password"
                                    isSignUp -> "Create account"
                                    else -> "Sign in"
                                },
                                fontWeight = FontWeight.Bold,
                            )
                            Spacer(Modifier.width(8.dp))
                            Icon(Icons.Rounded.ArrowForward, null)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    if (showPasswordRecovery) {
                        androidx.compose.material3.TextButton(
                            onClick = {
                                showPasswordRecovery = false
                                recoveryIdentifier = ""
                                recoveryKey = ""
                                recoveryNewPassword = ""
                                onClearRecoveryNotice()
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Back to sign in", color = SpacePalette.accentBright, textAlign = TextAlign.Center)
                        }
                    } else {
                        androidx.compose.material3.TextButton(
                            onClick = {
                                showPasswordRecovery = false
                                onClearRecoveryNotice()
                                onModeChange(!isSignUp)
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                if (isSignUp) "Already have an account? Sign in" else "New to Space? Create an account",
                                color = SpacePalette.accentBright,
                                textAlign = TextAlign.Center,
                            )
                        }
                        if (!isSignUp) {
                            androidx.compose.material3.TextButton(
                                onClick = {
                                    showPasswordRecovery = true
                                    recoveryIdentifier = identifier
                                    onClearRecoveryNotice()
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Forgot password?", color = SpacePalette.secondary)
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(20.dp))
            OutlinedTextField(
                value = serverUrl,
                onValueChange = onServerUrlChange,
                label = { Text("Server URL") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = authFieldColors(),
                textStyle = MaterialTheme.typography.bodySmall.copy(color = SpacePalette.secondary),
            )
        }
    }
}

@Composable
private fun AuthField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String,
    keyboardType: KeyboardType,
    icon: (@Composable () -> Unit)? = null,
    passwordVisible: Boolean = true,
    togglePasswordVisibility: (() -> Unit)? = null,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        placeholder = { Text(placeholder, color = SpacePalette.secondary.copy(alpha = 0.72f)) },
        leadingIcon = icon,
        trailingIcon = if (togglePasswordVisibility != null) {
            {
                IconButton(onClick = togglePasswordVisibility) {
                    Icon(
                        if (passwordVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                        contentDescription = if (passwordVisible) "Hide password" else "Show password",
                    )
                }
            }
        } else null,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        visualTransformation = if (keyboardType == KeyboardType.Password && !passwordVisible) {
            PasswordVisualTransformation()
        } else VisualTransformation.None,
        modifier = Modifier.fillMaxWidth(),
        colors = authFieldColors(),
    )
}

@Composable
private fun authFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = SpacePalette.text,
    unfocusedTextColor = SpacePalette.text,
    focusedBorderColor = SpacePalette.accent,
    unfocusedBorderColor = SpacePalette.border,
    focusedLabelColor = SpacePalette.accentBright,
    unfocusedLabelColor = SpacePalette.secondary,
    focusedLeadingIconColor = SpacePalette.accentBright,
    unfocusedLeadingIconColor = SpacePalette.secondary,
    focusedTrailingIconColor = SpacePalette.accentBright,
    unfocusedTrailingIconColor = SpacePalette.secondary,
    cursorColor = SpacePalette.accentBright,
)
