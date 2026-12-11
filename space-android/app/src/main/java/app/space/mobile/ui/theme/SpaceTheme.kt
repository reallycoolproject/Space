package app.space.mobile.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

object SpacePalette {
    var background by mutableStateOf(Color(0xFF08070D))
        private set
    var panel by mutableStateOf(Color(0xFF100E17))
        private set
    var surface by mutableStateOf(Color(0xFF17131F))
        private set
    var raised by mutableStateOf(Color(0xFF211A2D))
        private set
    var border by mutableStateOf(Color(0x1FFFFFFF))
        private set
    var borderAccent by mutableStateOf(Color(0x55B777FF))
        private set
    var text by mutableStateOf(Color(0xFFF7F2FC))
        private set
    var secondary by mutableStateOf(Color(0xFFAAA2B5))
        private set
    var accent by mutableStateOf(Color(0xFFB36BFF))
        private set
    var accentBright by mutableStateOf(Color(0xFFD19AFF))
        private set
    var crimson by mutableStateOf(Color(0xFFFF426D))
        private set
    var success by mutableStateOf(Color(0xFF5BE49B))
        private set
    var warning by mutableStateOf(Color(0xFFFFC56E))
        private set
    var danger by mutableStateOf(Color(0xFFFF6175))
        private set

    fun applyTheme(themeId: String) {
        val (primary, secondaryAccent) = when (themeId) {
            "frutiger-metro" -> Color(0xFF0099FF) to Color(0xFFE91E8C)
            "y2k" -> Color(0xFFD06BFF) to Color(0xFFFF3F88)
            else -> Color(0xFFB36BFF) to Color(0xFFFF426D)
        }
        accent = primary
        accentBright = when (themeId) {
            "frutiger-metro" -> Color(0xFF65C5FF)
            "y2k" -> Color(0xFFE4A0FF)
            else -> Color(0xFFD19AFF)
        }
        crimson = secondaryAccent
        borderAccent = primary.copy(alpha = 0.34f)
        raised = Color(0xFF211A2D)
    }
}

private val DarkColors = darkColorScheme(
    primary = SpacePalette.accent,
    onPrimary = Color.White,
    secondary = SpacePalette.crimson,
    background = SpacePalette.background,
    surface = SpacePalette.panel,
    onBackground = SpacePalette.text,
    onSurface = SpacePalette.text,
    error = SpacePalette.danger,
)

@Composable
fun SpaceTheme(
    themeId: String = "cyber-goth",
    textScale: Float = 1f,
    content: @Composable () -> Unit,
) {
    SideEffect { SpacePalette.applyTheme(themeId) }
    val density = LocalDensity.current
    CompositionLocalProvider(
        LocalDensity provides density.copy(fontScale = density.fontScale * textScale.coerceIn(0.8f, 1.5f)),
    ) {
        MaterialTheme(
            colorScheme = DarkColors.copy(
                primary = SpacePalette.accent,
                secondary = SpacePalette.crimson,
                background = SpacePalette.background,
                surface = SpacePalette.panel,
                onBackground = SpacePalette.text,
                onSurface = SpacePalette.text,
            ),
            typography = MaterialTheme.typography,
            content = content,
        )
    }
}

@Composable
fun SpaceBackdrop(content: @Composable BoxScope.() -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF100B19), SpacePalette.background, Color(0xFF09080F))
                )
            ),
        content = content,
    )
}

@Composable
fun GlassPanel(
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(16.dp),
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    androidx.compose.foundation.layout.Column(
        modifier = modifier
            .background(
                Brush.linearGradient(
                    listOf(Color(0xDD21192D), Color(0xCC12101A), Color(0xEE100E17))
                ),
                RoundedCornerShape(22.dp),
            )
            .border(1.dp, SpacePalette.borderAccent, RoundedCornerShape(22.dp))
            .padding(padding),
        content = content,
    )
}
