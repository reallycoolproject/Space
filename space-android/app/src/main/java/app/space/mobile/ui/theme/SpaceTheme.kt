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

    private data class ThemeColors(
        val background: String,
        val panel: String,
        val surface: String,
        val raised: String,
        val text: String,
        val secondary: String,
        val accent: String,
        val accentBright: String,
        val accentSecondary: String,
    )

    private val themes = mapOf(
        "frutiger-aero" to ThemeColors("#D6F0FF", "#E8F7FF", "#D7EEFA", "#C8E7F7", "#0A2540", "#1B5E91", "#0288D1", "#33A9E8", "#76C442"),
        "frutiger-eco" to ThemeColors("#E8F5E2", "#F1F8ED", "#E2F0DB", "#D2E8C6", "#1B3A0E", "#33691E", "#558B2F", "#7CB342", "#F9A825"),
        "frutiger-aurora" to ThemeColors("#0A0E2A", "#11183D", "#18234B", "#202E5D", "#E8F4FF", "#82C9E6", "#00E5CC", "#63F5E2", "#A855F7"),
        "frutiger-metro" to ThemeColors("#1A1A2E", "#16213E", "#0F3460", "#1A4A7A", "#F0F4FF", "#90B8E2", "#0099FF", "#65C5FF", "#E91E8C"),
        "frutiger-aqua" to ThemeColors("#EEF4FB", "#F8FCFF", "#E8F3FC", "#DCECF8", "#10243D", "#245780", "#3B9EDA", "#66BCEB", "#72B93E"),
        "frutiger-glacier" to ThemeColors("#E6F4FA", "#F0FAFF", "#E0F2F9", "#CDEAF5", "#0C2838", "#1D5A7A", "#0EA5E9", "#38BDF8", "#67E8F9"),
        "frutiger-solar" to ThemeColors("#FEF7E6", "#FFFAEE", "#FDF1D8", "#F8E8C4", "#351F03", "#78490A", "#D97706", "#F59E0B", "#10B981"),
        "frutiger-technozen" to ThemeColors("#EDF2F0", "#F4F8F6", "#E7EFEB", "#D7E5DE", "#142921", "#325749", "#2D7A5B", "#4D9A78", "#5C9C82"),
        "emo-rawr" to ThemeColors("#0D0D0F", "#121218", "#18181E", "#24242D", "#FFFFFF", "#F096C8", "#FF1493", "#FF5AAE", "#00F5FF"),
        "cyber-goth" to ThemeColors("#09080C", "#0F0C14", "#14101A", "#20192A", "#FFFFFF", "#E0A0B8", "#E50914", "#FF2E3A", "#A855F7"),
        "vaporwave" to ThemeColors("#1A102A", "#1A102A", "#26183A", "#34224E", "#FDF9FF", "#CBB8E8", "#00F0FF", "#38F5FF", "#FF7A90"),
        "scene-queen" to ThemeColors("#0A0D0A", "#0C140C", "#101A10", "#182618", "#FFFFFF", "#8CF77E", "#39FF14", "#69FF4B", "#FF007F"),
        "y2k" to ThemeColors("#08080F", "#0D0D1A", "#0A0A18", "#111128", "#F0FBFF", "#4DE3FF", "#00F0FF", "#66F5FF", "#FF00C8"),
        "dormant" to ThemeColors("#0C1220", "#0E162A", "#121C34", "#1A284A", "#E2ECFA", "#7E9EC7", "#388BFD", "#58A6FF", "#BC8CFF"),
        "vector-bloom" to ThemeColors("#FFF0F8", "#FFFFFF", "#FFF5FA", "#F9E6F0", "#2B0821", "#872864", "#E0529C", "#EC77B4", "#A78BFA"),
        "superflat-pop" to ThemeColors("#FFE8F5", "#FFF0FA", "#FFE0F0", "#FFD0E8", "#1F0214", "#9E0050", "#FF0080", "#FF4DA6", "#FFE600"),
    )

    fun applyTheme(themeId: String) {
        val customColors = themeId.split(':').takeIf {
            themeId.startsWith("custom:") &&
                it.size == 4 &&
                it.drop(1).all { value -> value.matches(Regex("#[0-9A-Fa-f]{6}")) }
        }
        val colors = themes[themeId] ?: themes.getValue("cyber-goth")
        background = Color(android.graphics.Color.parseColor(customColors?.get(1) ?: colors.background))
        panel = Color(android.graphics.Color.parseColor(customColors?.get(2) ?: colors.panel))
        surface = Color(android.graphics.Color.parseColor(customColors?.get(2) ?: colors.surface))
        raised = Color(android.graphics.Color.parseColor(colors.raised))
        text = Color(android.graphics.Color.parseColor(colors.text))
        secondary = Color(android.graphics.Color.parseColor(colors.secondary))
        accent = Color(android.graphics.Color.parseColor(customColors?.get(3) ?: colors.accent))
        accentBright = Color(android.graphics.Color.parseColor(customColors?.get(3) ?: colors.accentBright))
        crimson = Color(android.graphics.Color.parseColor(colors.accentSecondary))
        border = accent.copy(alpha = 0.18f)
        borderAccent = accent.copy(alpha = 0.34f)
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
                    listOf(SpacePalette.panel, SpacePalette.background, SpacePalette.background)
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
                    listOf(SpacePalette.raised, SpacePalette.surface, SpacePalette.panel)
                ),
                RoundedCornerShape(22.dp),
            )
            .border(1.dp, SpacePalette.borderAccent, RoundedCornerShape(22.dp))
            .padding(padding),
        content = content,
    )
}
