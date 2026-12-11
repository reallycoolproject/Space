package app.space.mobile

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.space.mobile.ui.SpaceViewModel
import app.space.mobile.ui.screens.AuthScreen
import app.space.mobile.ui.screens.MainWorkspaceScreen
import app.space.mobile.ui.screens.OnboardingModal
import app.space.mobile.ui.sheets.SpaceFeatureSheetHost
import app.space.mobile.ui.theme.FrutigerBackdrop
import app.space.mobile.ui.theme.LocalSpacePalette
import app.space.mobile.ui.theme.SpaceTheme

class MainActivity : ComponentActivity() {
    private val viewModel: SpaceViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        setContent {
            val state by viewModel.state.collectAsState()
            val callState by viewModel.callState.collectAsState()
            val socketConnected by viewModel.socketConnected.collectAsState()

            val permissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestMultiplePermissions()
            ) {}

            LaunchedEffect(state.isAuthenticated) {
                if (state.isAuthenticated) {
                    val perms = buildList {
                        add(Manifest.permission.RECORD_AUDIO)
                        add(Manifest.permission.CAMERA)
                        if (Build.VERSION.SDK_INT >= 33) {
                            add(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }
                    permissionLauncher.launch(perms.toTypedArray())
                }
            }

            SpaceTheme(themeId = state.themeId) {
                val palette = LocalSpacePalette.current
                when {
                    state.isInitializing -> {
                        FrutigerBackdrop(modifier = Modifier.fillMaxSize()) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = "SPACE",
                                        color = palette.accent,
                                        fontWeight = FontWeight.Black,
                                        fontSize = 28.sp,
                                        letterSpacing = 3.sp,
                                    )
                                    Spacer(Modifier.height(14.dp))
                                    CircularProgressIndicator(color = palette.accent)
                                }
                            }
                        }
                    }
                    !state.isAuthenticated -> {
                        AuthScreen(state = state, vm = viewModel)
                    }
                    else -> {
                        MainWorkspaceScreen(
                            state = state,
                            callState = callState,
                            socketConnected = socketConnected,
                            vm = viewModel,
                        )
                        if (state.user != null && !state.user!!.hasCompletedOnboarding && !state.needsKeyUnlock) {
                            OnboardingModal(state = state, vm = viewModel)
                        }
                    }
                }
                SpaceFeatureSheetHost(state = state, vm = viewModel)
            }
        }
    }
}
