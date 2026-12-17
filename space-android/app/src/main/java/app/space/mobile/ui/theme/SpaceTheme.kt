package app.space.mobile.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.min

enum class AeroPattern { NONE, DOTS, GRID, SCANLINES, GLOWS }

private data class AeroTheme(
    val background: Color,
    val panel: Color,
    val surface: Color,
    val surfaceHover: Color,
    val border: Color,
    val accent: Color,
    val accentHover: Color,
    val accentSecondary: Color,
    val text: Color,
    val textSecondary: Color,
    val inputBackground: Color,
    val inputBorder: Color,
    val glass: Color,
    val glassBorder: Color,
    val glassStrong: Color,
    val success: Color,
    val warning: Color,
    val rose: Color,
    val pattern: AeroPattern = AeroPattern.NONE,
)

/**
 * Runtime mirror of the website's CSS custom properties.
 *
 * Every value in [themes] is copied from homepage/src/index.css and
 * homepage/src/contexts/ThemeContext.tsx so a Space looks the same in the
 * browser and on the phone.
 */
object SpacePalette {
    var themeId by mutableStateOf("frutiger-metro")
        private set
    var background by mutableStateOf(Color(0xFF1A1A2E))
        private set
    var panel by mutableStateOf(Color(0xFF16213E))
        private set
    var surface by mutableStateOf(Color(0xFF0F3460))
        private set
    var surfaceHover by mutableStateOf(Color(0xFF1A4A7A))
        private set
    var raised by mutableStateOf(Color(0xFF1B2A4A))
        private set
    var border by mutableStateOf(Color(0x2E0099FF))
        private set
    var borderAccent by mutableStateOf(Color(0x590099FF))
        private set
    var text by mutableStateOf(Color(0xFFF0F4FF))
        private set
    var secondary by mutableStateOf(Color(0xFF90B8E2))
        private set
    var accent by mutableStateOf(Color(0xFF0099FF))
        private set
    var accentHover by mutableStateOf(Color(0xFF33AEFF))
        private set
    var accentBright by mutableStateOf(Color(0xFF66C2FF))
        private set
    var accentSecondary by mutableStateOf(Color(0xFFE91E8C))
        private set
    var crimson by mutableStateOf(Color(0xFFFF1744))
        private set
    var success by mutableStateOf(Color(0xFF00E676))
        private set
    var warning by mutableStateOf(Color(0xFFFFAB40))
        private set
    var danger by mutableStateOf(Color(0xFFFF1744))
        private set
    var inputBackground by mutableStateOf(Color(0xFF0F3460))
        private set
    var inputBorder by mutableStateOf(Color(0x4D0099FF))
        private set
    var glass by mutableStateOf(Color(0x0F0099FF))
        private set
    var glassBorder by mutableStateOf(Color(0x330099FF))
        private set
    var glassStrong by mutableStateOf(Color(0x1A0099FF))
        private set
    var isLight by mutableStateOf(false)
        private set
    var pattern by mutableStateOf(AeroPattern.NONE)
        private set

    private val themes: Map<String, AeroTheme> = mapOf(
        // DEFAULT: Windows 8 / Metro cobalt.
        "frutiger-metro" to AeroTheme(
            background = Color(0xFF1A1A2E), panel = Color(0xFF16213E), surface = Color(0xFF0F3460),
            surfaceHover = Color(0xFF1A4A7A), border = Color(0x2E0099FF), accent = Color(0xFF0099FF),
            accentHover = Color(0xFF33AEFF), accentSecondary = Color(0xFFE91E8C), text = Color(0xFFF0F4FF),
            textSecondary = Color(0xFF90B8E2), inputBackground = Color(0xFF0F3460), inputBorder = Color(0x4D0099FF),
            glass = Color(0x0F0099FF), glassBorder = Color(0x330099FF), glassStrong = Color(0x1A0099FF),
            success = Color(0xFF00E676), warning = Color(0xFFFFAB40), rose = Color(0xFFFF1744), pattern = AeroPattern.GRID,
        ),
        // Windows Vista/7 sky gloss.
        "frutiger-aero" to AeroTheme(
            background = Color(0xFFD6F0FF), panel = Color(0xB8FFFFFF), surface = Color(0x8CFFFFFF),
            surfaceHover = Color(0xC7FFFFFF), border = Color(0x5964B5F6), accent = Color(0xFF0288D1),
            accentHover = Color(0xFF0277BD), accentSecondary = Color(0xFF76C442), text = Color(0xFF0A2540),
            textSecondary = Color(0xFF1B5E91), inputBackground = Color(0xA6FFFFFF), inputBorder = Color(0x8064B5F6),
            glass = Color(0x61FFFFFF), glassBorder = Color(0xA6FFFFFF), glassStrong = Color(0x8CFFFFFF),
            success = Color(0xFF66BB6A), warning = Color(0xFFFFA726), rose = Color(0xFFEF5350), pattern = AeroPattern.DOTS,
        ),
        "frutiger-eco" to AeroTheme(
            background = Color(0xFFE8F5E2), panel = Color(0xBFFFFFFF), surface = Color(0x94FFFFFF),
            surfaceHover = Color(0xD1FFFFFF), border = Color(0x40689F38), accent = Color(0xFF558B2F),
            accentHover = Color(0xFF689F38), accentSecondary = Color(0xFFF9A825), text = Color(0xFF1B3A0E),
            textSecondary = Color(0xFF33691E), inputBackground = Color(0xA6FFFFFF), inputBorder = Color(0x66689F38),
            glass = Color(0x6BFFFFFF), glassBorder = Color(0x9EFFFFFF), glassStrong = Color(0x94FFFFFF),
            success = Color(0xFF8BC34A), warning = Color(0xFFFFB300), rose = Color(0xFFE53935), pattern = AeroPattern.DOTS,
        ),
        "frutiger-aurora" to AeroTheme(
            background = Color(0xFF0A0E2A), panel = Color(0xE00F1437), surface = Color(0xBF141E46),
            surfaceHover = Color(0xD91E2D5A), border = Color(0x2E00FFC8), accent = Color(0xFF00E5CC),
            accentHover = Color(0xFF00BFA5), accentSecondary = Color(0xFFA855F7), text = Color(0xFFE8F4FF),
            textSecondary = Color(0xFF82C9E6), inputBackground = Color(0xCC141E46), inputBorder = Color(0x4000FFC8),
            glass = Color(0x0F00E5CC), glassBorder = Color(0x3300E5CC), glassStrong = Color(0x1A00E5CC),
            success = Color(0xFF69F0AE), warning = Color(0xFFFFCC02), rose = Color(0xFFFF4081), pattern = AeroPattern.GLOWS,
        ),
        "frutiger-aqua" to AeroTheme(
            background = Color(0xFFEEF4FB), panel = Color(0xD1F8FCFF), surface = Color(0xA6FFFFFF),
            surfaceHover = Color(0xE0FFFFFF), border = Color(0x3846A0DC), accent = Color(0xFF3B9EDA),
            accentHover = Color(0xFF2585C0), accentSecondary = Color(0xFF72B93E), text = Color(0xFF10243D),
            textSecondary = Color(0xFF245780), inputBackground = Color(0xBFFFFFFF), inputBorder = Color(0x5946A0DC),
            glass = Color(0x80FFFFFF), glassBorder = Color(0xB8FFFFFF), glassStrong = Color(0xADFFFFFF),
            success = Color(0xFF5CAE3C), warning = Color(0xFFE8972A), rose = Color(0xFFD94F5A), pattern = AeroPattern.GLOWS,
        ),
        "frutiger-glacier" to AeroTheme(
            background = Color(0xFFE6F4FA), panel = Color(0xD9F0FAFF), surface = Color(0xB8FFFFFF),
            surfaceHover = Color(0xEBFFFFFF), border = Color(0x668CD2F5), accent = Color(0xFF0EA5E9),
            accentHover = Color(0xFF0284C7), accentSecondary = Color(0xFF67E8F9), text = Color(0xFF0C2838),
            textSecondary = Color(0xFF1D5A7A), inputBackground = Color(0xCCFFFFFF), inputBorder = Color(0x808CD2F5),
            glass = Color(0x8CFFFFFF), glassBorder = Color(0xCCFFFFFF), glassStrong = Color(0xBFFFFFFF),
            success = Color(0xFF22C55E), warning = Color(0xFFF59E0B), rose = Color(0xFFEF4444), pattern = AeroPattern.GLOWS,
        ),
        "frutiger-solar" to AeroTheme(
            background = Color(0xFFFEF7E6), panel = Color(0xD9FFFAEE), surface = Color(0xBFFFFFFF),
            surfaceHover = Color(0xEBFFFFFF), border = Color(0x4DF59E0B), accent = Color(0xFFD97706),
            accentHover = Color(0xFFB45309), accentSecondary = Color(0xFF10B981), text = Color(0xFF351F03),
            textSecondary = Color(0xFF78490A), inputBackground = Color(0xD1FFFFFF), inputBorder = Color(0x73F59E0B),
            glass = Color(0x8CFFFFFF), glassBorder = Color(0xCCFFFFFF), glassStrong = Color(0xB8FFFFFF),
            success = Color(0xFF10B981), warning = Color(0xFFF59E0B), rose = Color(0xFFEF4444), pattern = AeroPattern.DOTS,
        ),
        "frutiger-technozen" to AeroTheme(
            background = Color(0xFFEDF2F0), panel = Color(0xD9F4F8F6), surface = Color(0xB8FFFFFF),
            surfaceHover = Color(0xE6FFFFFF), border = Color(0x474A856D), accent = Color(0xFF2D7A5B),
            accentHover = Color(0xFF205C44), accentSecondary = Color(0xFF5C9C82), text = Color(0xFF142921),
            textSecondary = Color(0xFF325749), inputBackground = Color(0xCCFFFFFF), inputBorder = Color(0x614A856D),
            glass = Color(0x85FFFFFF), glassBorder = Color(0xBFFFFFFF), glassStrong = Color(0xB3FFFFFF),
            success = Color(0xFF4D9A78), warning = Color(0xFFD9A441), rose = Color(0xFFD95C5C), pattern = AeroPattern.NONE,
        ),
        "emo-rawr" to AeroTheme(
            background = Color(0xFF0D0D0F), panel = Color(0xF2121218), surface = Color(0xEB18181E),
            surfaceHover = Color(0xF224242D), border = Color(0x59FF1493), accent = Color(0xFFFF1493),
            accentHover = Color(0xFFFF40A8), accentSecondary = Color(0xFF00F5FF), text = Color(0xFFFFFFFF),
            textSecondary = Color(0xFFF096C8), inputBackground = Color(0xF214141C), inputBorder = Color(0x80FF1493),
            glass = Color(0x14FF1493), glassBorder = Color(0x4DFF1493), glassStrong = Color(0x26FF1493),
            success = Color(0xFF00FF9D), warning = Color(0xFFFFCC00), rose = Color(0xFFFF003C), pattern = AeroPattern.NONE,
        ),
        "cyber-goth" to AeroTheme(
            background = Color(0xFF09080C), panel = Color(0xF20F0C14), surface = Color(0xEB14101A),
            surfaceHover = Color(0xF220192A), border = Color(0x59E50914), accent = Color(0xFFE50914),
            accentHover = Color(0xFFFF2E3A), accentSecondary = Color(0xFFA855F7), text = Color(0xFFFFFFFF),
            textSecondary = Color(0xFFE0A0B8), inputBackground = Color(0xF2120E18), inputBorder = Color(0x73E50914),
            glass = Color(0x14E50914), glassBorder = Color(0x47E50914), glassStrong = Color(0x24E50914),
            success = Color(0xFF39D353), warning = Color(0xFFFFB020), rose = Color(0xFFE50914), pattern = AeroPattern.NONE,
        ),
        "vaporwave" to AeroTheme(
            background = Color(0xFF1A102A), panel = Color(0xF01A102A), surface = Color(0xE626183A),
            surfaceHover = Color(0xF034224E), border = Color(0x4000F0FF), accent = Color(0xFF00F0FF),
            accentHover = Color(0xFF38F5FF), accentSecondary = Color(0xFFFF7A90), text = Color(0xFFFDF9FF),
            textSecondary = Color(0xFFCBB8E8), inputBackground = Color(0xEB201432), inputBorder = Color(0x6600F0FF),
            glass = Color(0x0F00F0FF), glassBorder = Color(0x3800F0FF), glassStrong = Color(0x1F00F0FF),
            success = Color(0xFF00FF9D), warning = Color(0xFFFFCC66), rose = Color(0xFFFF7A90), pattern = AeroPattern.GLOWS,
        ),
        "scene-queen" to AeroTheme(
            background = Color(0xFF0A0D0A), panel = Color(0xF20C140C), surface = Color(0xEB101A10),
            surfaceHover = Color(0xF2182618), border = Color(0x5939FF14), accent = Color(0xFF39FF14),
            accentHover = Color(0xFF5FFF3D), accentSecondary = Color(0xFFFF007F), text = Color(0xFFFFFFFF),
            textSecondary = Color(0xFF8CF77E), inputBackground = Color(0xF20E160E), inputBorder = Color(0x7339FF14),
            glass = Color(0x1439FF14), glassBorder = Color(0x4739FF14), glassStrong = Color(0x2439FF14),
            success = Color(0xFF39FF14), warning = Color(0xFFFFE600), rose = Color(0xFFFF007F), pattern = AeroPattern.NONE,
        ),
        "y2k" to AeroTheme(
            background = Color(0xFF08080F), panel = Color(0xFF0D0D1A), surface = Color(0xFF0A0A18),
            surfaceHover = Color(0xFF111128), border = Color(0x4000F0FF), accent = Color(0xFF00F0FF),
            accentHover = Color(0xFF00D4E8), accentSecondary = Color(0xFFFF00C8), text = Color(0xFFF0FBFF),
            textSecondary = Color(0xFF4DE3FF), inputBackground = Color(0xFF0A0A16), inputBorder = Color(0x5900F0FF),
            glass = Color(0x0A00F0FF), glassBorder = Color(0x4000F0FF), glassStrong = Color(0x1400F0FF),
            success = Color(0xFF00FF9D), warning = Color(0xFFFFE600), rose = Color(0xFFFF003C), pattern = AeroPattern.SCANLINES,
        ),
        "dormant" to AeroTheme(
            background = Color(0xFF0C1220), panel = Color(0xEB0E162A), surface = Color(0xD9121C36),
            surfaceHover = Color(0xEB1A284A), border = Color(0x2E388BFD), accent = Color(0xFF388BFD),
            accentHover = Color(0xFF58A6FF), accentSecondary = Color(0xFFBC8CFF), text = Color(0xFFE2ECFA),
            textSecondary = Color(0xFF7E9EC7), inputBackground = Color(0xE0121E3A), inputBorder = Color(0x38388BFD),
            glass = Color(0x0D388BFD), glassBorder = Color(0x2E388BFD), glassStrong = Color(0x17388BFD),
            success = Color(0xFF3FB950), warning = Color(0xFFE3B341), rose = Color(0xFFF85149), pattern = AeroPattern.GLOWS,
        ),
        "vector-bloom" to AeroTheme(
            background = Color(0xFFFFF0F8), panel = Color(0xC7FFFFFF), surface = Color(0x99FFFFFF),
            surfaceHover = Color(0xDBFFFFFF), border = Color(0x33F064B4), accent = Color(0xFFE0529C),
            accentHover = Color(0xFFC93E88), accentSecondary = Color(0xFFA78BFA), text = Color(0xFF2B0821),
            textSecondary = Color(0xFF872864), inputBackground = Color(0xADFFFFFF), inputBorder = Color(0x52F064B4),
            glass = Color(0x73FFFFFF), glassBorder = Color(0xADFFFFFF), glassStrong = Color(0x9EFFFFFF),
            success = Color(0xFF34D399), warning = Color(0xFFFBBF24), rose = Color(0xFFFB7185), pattern = AeroPattern.DOTS,
        ),
        "superflat-pop" to AeroTheme(
            background = Color(0xFFFFE8F5), panel = Color(0xFFFFF0FA), surface = Color(0xFFFFE0F0),
            surfaceHover = Color(0xFFFFD0E8), border = Color(0x38FF0080), accent = Color(0xFFFF0080),
            accentHover = Color(0xFFE6006D), accentSecondary = Color(0xFFFFE600), text = Color(0xFF1F0214),
            textSecondary = Color(0xFF9E0050), inputBackground = Color(0xFFFFF5FB), inputBorder = Color(0x59FF0080),
            glass = Color(0x0FFF0080), glassBorder = Color(0x38FF0080), glassStrong = Color(0x1AFF0080),
            success = Color(0xFF00E676), warning = Color(0xFFFFD600), rose = Color(0xFFFF4081), pattern = AeroPattern.DOTS,
        ),
    )

    fun applyTheme(id: String) {
        themeId = id
        val custom = parseCustomTheme(id)
        val theme = custom ?: themes[id] ?: themes.getValue("frutiger-metro")
        background = theme.background
        panel = theme.panel
        surface = theme.surface
        surfaceHover = theme.surfaceHover
        border = theme.border
        accent = theme.accent
        accentHover = theme.accentHover
        accentSecondary = theme.accentSecondary
        text = theme.text
        secondary = theme.textSecondary
        inputBackground = theme.inputBackground
        inputBorder = theme.inputBorder
        glass = theme.glass
        glassBorder = theme.glassBorder
        glassStrong = theme.glassStrong
        success = theme.success
        warning = theme.warning
        danger = theme.rose
        crimson = theme.rose
        isLight = theme.background.luminance() > 0.55f
        pattern = if (custom != null && !isLight) AeroPattern.NONE else theme.pattern
        raised = if (isLight) blend(theme.panel, theme.text, 0.06f) else blend(theme.panel, Color.White, 0.10f)
        accentBright = blend(theme.accent, Color.White, 0.30f)
        borderAccent = theme.accent.copy(alpha = 0.35f)
    }

    /** Custom themes keep the website's `custom:#bg:#panel:#accent` encoding. */
    private fun parseCustomTheme(id: String): AeroTheme? {
        if (!id.startsWith("custom:")) return null
        val parts = id.split(':')
        if (parts.size != 4) return null
        val background = parseHex(parts[1]) ?: return null
        val panel = parseHex(parts[2]) ?: return null
        val accent = parseHex(parts[3]) ?: return null
        val light = background.luminance() > 0.55f
        val text = if (light) Color(0xFF0B1726) else Color(0xFFF4F8FF)
        val secondary = blend(text, background, 0.42f)
        val surface = if (light) blend(panel, background, 0.32f) else blend(panel, background, 0.24f)
        val input = if (light) blend(panel, Color.White, 0.45f) else blend(background, Color.Black, 0.20f)
        return AeroTheme(
            background = background,
            panel = panel,
            surface = surface,
            surfaceHover = if (light) blend(panel, Color.White, 0.45f) else blend(surface, Color.White, 0.10f),
            border = accent.copy(alpha = 0.28f),
            accent = accent,
            accentHover = if (light) blend(accent, Color.Black, 0.16f) else blend(accent, Color.White, 0.18f),
            accentSecondary = blend(accent, Color.White, 0.55f),
            text = text,
            textSecondary = secondary,
            inputBackground = input,
            inputBorder = accent.copy(alpha = 0.45f),
            glass = if (light) Color.White.copy(alpha = 0.38f) else accent.copy(alpha = 0.08f),
            glassBorder = if (light) Color.White.copy(alpha = 0.65f) else accent.copy(alpha = 0.24f),
            glassStrong = if (light) Color.White.copy(alpha = 0.55f) else accent.copy(alpha = 0.14f),
            success = Color(0xFF39D98A),
            warning = Color(0xFFFFB020),
            rose = Color(0xFFFF4D5E),
            pattern = if (light) AeroPattern.DOTS else AeroPattern.NONE,
        )
    }

    private fun parseHex(value: String): Color? = runCatching {
        val cleaned = value.removePrefix("#")
        if (cleaned.length != 6) return null
        Color(0xFF000000 or cleaned.toLong(16))
    }.getOrNull()

    fun blend(base: Color, tint: Color, amount: Float): Color {
        val fraction = amount.coerceIn(0f, 1f)
        return Color(
            red = base.red + (tint.red - base.red) * fraction,
            green = base.green + (tint.green - base.green) * fraction,
            blue = base.blue + (tint.blue - base.blue) * fraction,
            alpha = base.alpha + (tint.alpha - base.alpha) * fraction,
        )
    }
}

/** Adds a tint on top of the current palette or the supplied base color. */
fun Color.mix(tint: Color, amount: Float): Color = Color(
    red = red + (tint.red - red) * amount.coerceIn(0f, 1f),
    green = green + (tint.green - green) * amount.coerceIn(0f, 1f),
    blue = blue + (tint.blue - blue) * amount.coerceIn(0f, 1f),
    alpha = alpha + (tint.alpha - alpha) * amount.coerceIn(0f, 1f),
)

@Composable
fun SpaceTheme(
    themeId: String = "frutiger-metro",
    textScale: Float = 1f,
    content: @Composable () -> Unit,
) {
    SideEffect { SpacePalette.applyTheme(themeId) }
    val density = LocalDensity.current
    val light = SpacePalette.isLight
    val scheme = if (light) {
        lightColorScheme(
            primary = SpacePalette.accent,
            onPrimary = Color.White,
            secondary = SpacePalette.accentSecondary,
            background = SpacePalette.background,
            surface = SpacePalette.panel,
            onBackground = SpacePalette.text,
            onSurface = SpacePalette.text,
            surfaceVariant = SpacePalette.surface,
            onSurfaceVariant = SpacePalette.secondary,
            error = SpacePalette.danger,
        )
    } else {
        darkColorScheme(
            primary = SpacePalette.accent,
            onPrimary = Color.White,
            secondary = SpacePalette.accentSecondary,
            background = SpacePalette.background,
            surface = SpacePalette.panel,
            onBackground = SpacePalette.text,
            onSurface = SpacePalette.text,
            surfaceVariant = SpacePalette.surface,
            onSurfaceVariant = SpacePalette.secondary,
            error = SpacePalette.danger,
        )
    }
    CompositionLocalProvider(
        LocalDensity provides Density(
            density = density.density,
            fontScale = density.fontScale * textScale.coerceIn(0.8f, 1.5f),
        ),
    ) {
        MaterialTheme(
            colorScheme = scheme,
            typography = AeroTypography,
            shapes = Shapes(
                extraSmall = RoundedCornerShape(10.dp),
                small = RoundedCornerShape(16.dp),
                medium = RoundedCornerShape(20.dp),
                large = RoundedCornerShape(24.dp),
                extraLarge = RoundedCornerShape(28.dp),
            ),
            content = content,
        )
    }
}

private val AeroTypography = Typography().run {
    copy(
        headlineLarge = headlineLarge.copy(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Black),
        headlineMedium = headlineMedium.copy(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.ExtraBold),
        titleLarge = titleLarge.copy(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold),
        titleMedium = titleMedium.copy(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold),
        bodyLarge = bodyLarge.copy(fontFamily = FontFamily.SansSerif),
        bodyMedium = bodyMedium.copy(fontFamily = FontFamily.SansSerif),
        labelLarge = labelLarge.copy(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold),
    )
}

/**
 * The website paints a base colour, a theme pattern and two blurred
 * atmosphere orbs behind the dashboard. This reproduces all three.
 */
@Composable
fun SpaceBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val atmosphere = rememberInfiniteTransition(label = "spaceAtmosphere")
    val drift by atmosphere.animateFloat(
        initialValue = -0.07f,
        targetValue = 0.07f,
        animationSpec = infiniteRepeatable(tween(18_000, easing = LinearEasing), RepeatMode.Reverse),
        label = "orbDrift",
    )
    val counterDrift by atmosphere.animateFloat(
        initialValue = 0.06f,
        targetValue = -0.06f,
        animationSpec = infiniteRepeatable(tween(23_000, easing = LinearEasing), RepeatMode.Reverse),
        label = "counterDrift",
    )
    val orbRadius = with(LocalDensity.current) { 900.dp.toPx() }
    Box(modifier = modifier.fillMaxSize().background(SpacePalette.background)) {
        androidx.compose.foundation.Canvas(Modifier.matchParentSize()) {
            val accent = SpacePalette.accent
            when (SpacePalette.pattern) {
                AeroPattern.DOTS -> {
                    val step = if (SpacePalette.themeId == "superflat-pop") 18.dp.toPx() else 24.dp.toPx()
                    val color = accent.copy(alpha = if (SpacePalette.isLight) 0.10f else 0.14f)
                    var y = 0f
                    while (y < size.height) {
                        var x = 0f
                        while (x < size.width) {
                            drawCircle(color, radius = 1.15.dp.toPx(), center = Offset(x, y))
                            x += step
                        }
                        y += step
                    }
                }
                AeroPattern.GRID -> {
                    val step = 28.dp.toPx()
                    val color = accent.copy(alpha = if (SpacePalette.isLight) 0.06f else 0.09f)
                    var x = 0f
                    while (x < size.width) {
                        drawLine(color, Offset(x, 0f), Offset(x, size.height), 1f)
                        x += step
                    }
                    var y = 0f
                    while (y < size.height) {
                        drawLine(color, Offset(0f, y), Offset(size.width, y), 1f)
                        y += step
                    }
                }
                AeroPattern.SCANLINES -> {
                    val color = Color.Black.copy(alpha = 0.06f)
                    var y = 0f
                    while (y < size.height) {
                        drawLine(color, Offset(0f, y), Offset(size.width, y), 1f)
                        y += 4.dp.toPx()
                    }
                }
                AeroPattern.GLOWS -> Unit
                AeroPattern.NONE -> Unit
            }
        }
        Box(
            Modifier
                .matchParentSize()
                .graphicsLayer {
                    translationX = size.width * drift
                    translationY = size.height * counterDrift
                }
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            SpacePalette.accent.copy(alpha = if (SpacePalette.isLight) 0.16f else 0.20f),
                            Color.Transparent,
                        ),
                        radius = orbRadius,
                    ),
                ),
        )
        Box(
            Modifier
                .matchParentSize()
                .graphicsLayer {
                    translationX = size.width * counterDrift
                    translationY = size.height * drift
                }
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            SpacePalette.accentSecondary.copy(alpha = if (SpacePalette.isLight) 0.10f else 0.14f),
                            Color.Transparent,
                        ),
                        radius = orbRadius * 0.92f,
                    ),
                ),
        )
        androidx.compose.foundation.Canvas(Modifier.matchParentSize()) {
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color.White.copy(alpha = if (SpacePalette.isLight) 0.34f else 0.06f), Color.Transparent),
                    startY = 0f,
                    endY = size.height * 0.32f,
                ),
            )
        }
        content()
    }
}

private fun Modifier.aeroInsetHighlight(strength: Float = 0.34f): Modifier = drawWithContent {
    drawContent()
    drawLine(
        color = Color.White.copy(alpha = strength),
        start = Offset(0f, 1f),
        end = Offset(size.width, 1f),
        strokeWidth = 1.dp.toPx(),
    )
}

/** Glass panel equivalent to `.glass-panel` / `.glass-panel-strong`. */
@Composable
fun AeroSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(14.dp),
    strong: Boolean = false,
    border: Color = if (strong) SpacePalette.glassBorder else SpacePalette.border,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    content: @Composable BoxScope.() -> Unit,
) {
    val top = if (strong) SpacePalette.glassStrong else SpacePalette.glass
    Box(
        modifier = modifier
            .shadow(6.dp, shape, clip = false)
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    0f to blendForSurface(top, Color.White, if (SpacePalette.isLight) 0.32f else 0.08f),
                    0.5f to top,
                    1f to SpacePalette.panel.copy(alpha = min(1f, top.alpha + 0.55f)),
                ),
            )
            .border(1.dp, border, shape)
            .aeroInsetHighlight(if (strong) 0.42f else 0.28f)
            .padding(contentPadding),
        content = content,
    )
}

private fun blendForSurface(base: Color, tint: Color, amount: Float): Color = base.mix(tint, amount)

/** Backwards-compatible glass column used by older screens. */
@Composable
fun GlassPanel(
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .shadow(10.dp, RoundedCornerShape(18.dp), clip = false)
            .clip(RoundedCornerShape(16.dp))
            .background(
                Brush.verticalGradient(
                    listOf(
                        SpacePalette.glassStrong.mix(Color.White, if (SpacePalette.isLight) 0.20f else 0.10f),
                        SpacePalette.glassStrong,
                        SpacePalette.panel.copy(alpha = if (SpacePalette.isLight) 0.76f else 0.84f),
                    ),
                ),
            )
            .border(1.dp, SpacePalette.glassBorder, RoundedCornerShape(16.dp))
            .aeroInsetHighlight(0.30f)
            .padding(padding),
        content = content,
    )
}

enum class AeroButtonTone { PRIMARY, SECONDARY, DANGER, SUCCESS }

/**
 * The website's `.frutiger-btn` / `.aqua-button` gloss:
 * light cap, saturated middle, darker foot, white inset highlight and a
 * dark bottom inset.
 */
@Composable
fun FrutigerButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tone: AeroButtonTone = AeroButtonTone.PRIMARY,
    leading: ImageVector? = null,
    shape: Shape = CircleShape,
    height: Dp = 46.dp,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed && enabled) 0.965f else 1f, tween(90), label = "buttonScale")
    val base = when (tone) {
        AeroButtonTone.PRIMARY -> SpacePalette.accent
        AeroButtonTone.SECONDARY -> blendTone()
        AeroButtonTone.DANGER -> Color(0xFFE53E3E)
        AeroButtonTone.SUCCESS -> Color(0xFF38A169)
    }
    val contentColor = when (tone) {
        AeroButtonTone.SECONDARY -> SpacePalette.text
        else -> Color.White
    }
    val fill = when (tone) {
        AeroButtonTone.SECONDARY -> Brush.verticalGradient(
            listOf(
                SpacePalette.surfaceHover.mix(Color.White, 0.30f),
                SpacePalette.surfaceHover,
                SpacePalette.surface,
            ),
        )
        else -> Brush.verticalGradient(
            0f to base.mix(Color.White, 0.34f),
            0.46f to base,
            1f to base.mix(Color.Black, 0.22f),
        )
    }
    Row(
        modifier = modifier
            .graphicsLayer { scaleX = scale; scaleY = scale; alpha = if (enabled) 1f else 0.55f }
            .defaultMinSize(minHeight = height)
            .clip(shape)
            .background(fill)
            .border(1.dp, if (tone == AeroButtonTone.SECONDARY) SpacePalette.border else base.mix(Color.White, 0.42f), shape)
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, onClick = onClick)
            .aeroInsetHighlight(0.70f)
            .drawWithContent {
                drawContent()
                drawLine(
                    color = Color.Black.copy(alpha = 0.22f),
                    start = Offset(0f, size.height - 1.dp.toPx()),
                    end = Offset(size.width, size.height - 1.dp.toPx()),
                    strokeWidth = 1.dp.toPx(),
                )
            }
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (leading != null) {
            Icon(leading, contentDescription = null, tint = contentColor, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(7.dp))
        }
        Text(
            text,
            color = contentColor,
            fontSize = 13.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.2.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(shadow = Shadow(Color.Black.copy(alpha = 0.32f), Offset(0f, 1f), 2f)),
        )
    }
}

private fun blendTone(): Color = SpacePalette.surface

/**
 * Material-compatible action button with the same glossy cap, inset edge,
 * rounded silhouette, and press response as the website's aqua buttons.
 */
@Composable
fun FrutigerActionButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = CircleShape,
    containerColor: Color = SpacePalette.accent,
    contentColor: Color = Color.White,
    disabledContainerColor: Color = SpacePalette.raised,
    disabledContentColor: Color = SpacePalette.secondary,
    border: BorderStroke? = null,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    interactionSource: MutableInteractionSource? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val interaction = interactionSource ?: remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.965f else 1f,
        animationSpec = tween(110),
        label = "aeroActionScale",
    )
    val baseColor = if (enabled) containerColor else disabledContainerColor
    val foregroundColor = if (enabled) contentColor else disabledContentColor
    val translucent = baseColor.alpha < 0.08f
    val fill = if (translucent) {
        Brush.verticalGradient(listOf(SpacePalette.surfaceHover, SpacePalette.surface))
    } else {
        Brush.verticalGradient(
            0f to baseColor.mix(Color.White, if (enabled) 0.46f else 0.24f),
            0.42f to baseColor.mix(Color.White, 0.12f),
            1f to baseColor.mix(Color.Black, 0.24f),
        )
    }
    Box(
        modifier = modifier
            .graphicsLayer { scaleX = scale; scaleY = scale; alpha = if (enabled) 1f else 0.58f }
            .defaultMinSize(minWidth = 64.dp, minHeight = 48.dp)
            .shadow(if (enabled) 6.dp else 0.dp, shape, clip = false)
            .clip(shape)
            .background(fill)
            .border(
                border ?: BorderStroke(
                    1.dp,
                    if (translucent) SpacePalette.glassBorder else baseColor.mix(Color.White, 0.56f),
                ),
                shape,
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .drawWithContent {
                drawContent()
                drawLine(
                    Color.White.copy(alpha = if (SpacePalette.isLight) 0.74f else 0.48f),
                    Offset(0f, 1.dp.toPx()),
                    Offset(size.width, 1.dp.toPx()),
                    1.dp.toPx(),
                )
                drawLine(
                    Color.Black.copy(alpha = 0.18f),
                    Offset(0f, size.height - 1.dp.toPx()),
                    Offset(size.width, size.height - 1.dp.toPx()),
                    1.dp.toPx(),
                )
            }
            .padding(contentPadding),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides foregroundColor) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                content = content,
            )
        }
    }
}

@Composable
fun FrutigerIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = SpacePalette.secondary,
    enabled: Boolean = true,
    size: Dp = 38.dp,
    iconSize: Dp = 21.dp,
    badge: String? = null,
    unreadDot: Boolean = false,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed && enabled) 0.90f else 1f,
        tween(110),
        label = "iconPressScale",
    )
    Box(modifier = modifier.size(size)) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .graphicsLayer { scaleX = scale; scaleY = scale; alpha = if (enabled) 1f else 0.5f }
                .shadow(3.dp, CircleShape, clip = false)
                .clip(CircleShape)
                .background(
                    if (pressed && enabled) {
                        Brush.verticalGradient(
                            listOf(SpacePalette.accent.mix(Color.White, 0.34f), SpacePalette.accent, SpacePalette.accent.mix(Color.Black, 0.16f)),
                        )
                    } else {
                        Brush.verticalGradient(
                            listOf(
                                SpacePalette.surfaceHover.mix(Color.White, if (SpacePalette.isLight) 0.38f else 0.10f),
                                SpacePalette.surfaceHover,
                                SpacePalette.surface,
                            ),
                        )
                    },
                )
                .border(1.dp, SpacePalette.glassBorder, CircleShape)
                .clickable(interactionSource = interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
                .aeroInsetHighlight(if (SpacePalette.isLight) 0.65f else 0.34f),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = contentDescription,
                tint = if (enabled) tint else tint.copy(alpha = 0.4f),
                modifier = Modifier.size(iconSize),
            )
        }
        if (!badge.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 2.dp, end = 1.dp)
                    .defaultMinSize(minWidth = 16.dp, minHeight = 16.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.verticalGradient(listOf(Color(0xFFFF6B81), Color(0xFFD90B2B))),
                    )
                    .border(1.dp, Color.White.copy(alpha = 0.55f), CircleShape)
                    .padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(badge, color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Black)
            }
        } else if (unreadDot) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 5.dp, end = 5.dp)
                    .size(8.dp)
                    .background(SpacePalette.accent, CircleShape)
                    .border(1.dp, SpacePalette.panel, CircleShape),
            )
        }
    }
}

@Composable
fun AeroChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leading: String? = null,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(
                if (selected) {
                    Brush.verticalGradient(
                        listOf(
                            SpacePalette.accent.mix(Color.White, 0.32f),
                            SpacePalette.accent,
                            SpacePalette.accent.mix(Color.Black, 0.18f),
                        ),
                    )
                } else {
                    Brush.verticalGradient(listOf(SpacePalette.surfaceHover, SpacePalette.surface))
                },
            )
            .border(
                1.dp,
                if (selected) SpacePalette.accent.mix(Color.White, 0.35f) else SpacePalette.border,
                RoundedCornerShape(999.dp),
            )
            .clickable(onClick = onClick)
            .aeroInsetHighlight(if (selected) 0.55f else 0.20f)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!leading.isNullOrBlank()) {
            Text(leading, fontSize = 12.sp)
            Spacer(Modifier.width(5.dp))
        }
        Text(
            text,
            color = if (selected) Color.White else SpacePalette.text,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

/** Glossy inset text field, matching `.matte-input` plus the site focus ring. */
@Composable
fun AeroTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    maxLines: Int = if (singleLine) 1 else 5,
    leading: ImageVector? = null,
    trailing: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Default,
    onDone: () -> Unit = {},
    shape: Shape = RoundedCornerShape(16.dp),
    visualTransformation: VisualTransformation = VisualTransformation.None,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val outline by animateColorAsState(
        targetValue = if (focused) SpacePalette.accent else SpacePalette.inputBorder,
        animationSpec = tween(150),
        label = "aeroFieldOutline",
    )
    Row(
        modifier = modifier
            .shadow(if (focused) 5.dp else 2.dp, shape, clip = false)
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(
                        SpacePalette.inputBackground.mix(Color.White, if (SpacePalette.isLight) 0.54f else 0.10f),
                        SpacePalette.inputBackground,
                        SpacePalette.inputBackground.mix(Color.Black, if (SpacePalette.isLight) 0.04f else 0.12f),
                    ),
                ),
            )
            .border(if (focused) 1.5.dp else 1.dp, outline, shape)
            .aeroInsetHighlight(0.18f)
            .padding(horizontal = 12.dp, vertical = if (singleLine) 11.dp else 9.dp),
        verticalAlignment = if (singleLine) Alignment.CenterVertically else Alignment.Top,
    ) {
        if (leading != null) {
            Icon(leading, null, tint = SpacePalette.secondary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) {
                Text(placeholder, color = SpacePalette.secondary.copy(alpha = 0.72f), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                enabled = enabled,
                singleLine = singleLine,
                maxLines = maxLines,
                textStyle = TextStyle(color = SpacePalette.text, fontSize = 14.sp, fontFamily = FontFamily.SansSerif),
                keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = imeAction),
                keyboardActions = KeyboardActions(onDone = { onDone() }),
                visualTransformation = visualTransformation,
                cursorBrush = Brush.verticalGradient(listOf(SpacePalette.accent, SpacePalette.accent)),
                interactionSource = interaction,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            trailing()
        }
    }
}

@Composable
fun AeroSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
) {
    val offset by animateDpAsState(if (checked) 22.dp else 1.dp, tween(160), label = "switchThumb")
    Box(
        modifier = Modifier
            .width(50.dp)
            .height(28.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(
                if (checked) {
                    Brush.verticalGradient(
                        listOf(
                            SpacePalette.accent.mix(Color.White, 0.28f),
                            SpacePalette.accent,
                        ),
                    )
                } else {
                    Brush.verticalGradient(listOf(SpacePalette.surface, SpacePalette.surfaceHover))
                },
            )
            .border(1.dp, if (checked) SpacePalette.accent.mix(Color.White, 0.35f) else SpacePalette.border, RoundedCornerShape(999.dp))
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(2.dp),
    ) {
        Box(
            modifier = Modifier
                .padding(start = offset)
                .size(24.dp)
                .clip(CircleShape)
                .background(Brush.verticalGradient(listOf(Color.White, Color(0xFFD9F1FB))))
                .border(1.dp, Color.White.copy(alpha = 0.85f), CircleShape),
        )
    }
}

/** Retro application window with traffic-light dots, per `.frutiger-window`. */
@Composable
fun FrutigerWindow(
    title: String,
    modifier: Modifier = Modifier,
    onClose: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .shadow(18.dp, RoundedCornerShape(16.dp), clip = false)
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF0B1329))
            .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(16.dp)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp)
                .background(
                    Brush.verticalGradient(listOf(Color(0xFF1E293B), Color(0xFF0F172A))),
                )
                .drawWithContent {
                    drawContent()
                    drawLine(
                        Color.White.copy(alpha = 0.06f),
                        Offset(0f, 1f),
                        Offset(size.width, 1f),
                        1.dp.toPx(),
                    )
                    drawLine(
                        Color(0xFF334155),
                        Offset(0f, size.height - 1.dp.toPx()),
                        Offset(size.width, size.height - 1.dp.toPx()),
                        1.dp.toPx(),
                    )
                }
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            listOf(Color(0xFFFF5F57), Color(0xFFFEBC2E), Color(0xFF28C840)).forEach { dot ->
                Box(
                    modifier = Modifier
                        .size(11.dp)
                        .background(
                            Brush.radialGradient(
                                colors = listOf(dot.mix(Color.White, 0.55f), dot),
                                center = Offset(7.dp.value, 4.dp.value),
                                radius = 10.dp.value,
                            ),
                            CircleShape,
                        )
                        .border(0.5.dp, Color.White.copy(alpha = 0.55f), CircleShape),
                )
                Spacer(Modifier.width(6.dp))
            }
            Spacer(Modifier.width(8.dp))
            Text(
                title,
                color = Color(0xFFF1F5F9),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (onClose != null) {
                FrutigerIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = "Close",
                    onClick = onClose,
                    tint = Color(0xFFCBD5E1),
                    size = 28.dp,
                    iconSize = 16.dp,
                )
            }
        }
        Column(Modifier.fillMaxWidth().padding(16.dp), content = content)
    }
}

/** Horizontal separator with a glassy highlight. */
@Composable
fun AeroDivider(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(
                Brush.horizontalGradient(
                    listOf(Color.Transparent, SpacePalette.border, Color.Transparent),
                ),
            ),
    )
}

/** Rounded tile used for Spaces in rails, grids and headers. */
@Composable
fun AeroTile(
    selected: Boolean = false,
    size: Dp = 46.dp,
    shape: Shape = RoundedCornerShape(if (selected) 14.dp else 22.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val fill = Brush.linearGradient(
        0f to SpacePalette.surfaceHover.mix(Color.White, 0.34f),
        0.48f to SpacePalette.surface,
        1f to SpacePalette.accent.copy(alpha = 0.16f),
    )
    Box(
        modifier = Modifier
            .size(size)
            .clip(shape)
            .background(fill)
            .border(
                1.dp,
                if (selected) SpacePalette.accent.mix(Color.White, 0.25f) else SpacePalette.accent.copy(alpha = 0.22f),
                shape,
            )
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .aeroInsetHighlight(0.55f),
        contentAlignment = Alignment.Center,
        content = content,
    )
}

/** Small count badge with the site's glossy pill. */
@Composable
fun CountBadge(count: Int, modifier: Modifier = Modifier, mention: Boolean = false) {
    if (count <= 0) return
    val base = if (mention) SpacePalette.crimson else SpacePalette.accent
    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 18.dp, minHeight = 18.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(Brush.verticalGradient(listOf(base.mix(Color.White, 0.35f), base, base.mix(Color.Black, 0.18f))))
            .border(1.dp, Color.White.copy(alpha = 0.55f), RoundedCornerShape(999.dp))
            .padding(horizontal = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            if (count > 99) "99+" else count.toString(),
            color = Color.White,
            fontSize = 9.sp,
            fontWeight = FontWeight.Black,
            style = TextStyle(shadow = Shadow(Color.Black.copy(alpha = 0.35f), Offset(0f, 1f), 1.5f)),
        )
    }
}

/** Section heading with the site's uppercase micro-label treatment. */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(),
        color = SpacePalette.secondary,
        fontSize = 10.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = 1.1.sp,
        modifier = modifier,
    )
}

@Composable
fun AeroScreenTitle(text: String, subtitle: String? = null, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(
            text,
            color = SpacePalette.text,
            fontSize = 24.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = (-0.3).sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(shadow = Shadow(Color.Black.copy(alpha = if (SpacePalette.isLight) 0.08f else 0.35f), Offset(0f, 1f), 3f)),
        )
        if (!subtitle.isNullOrBlank()) {
            Text(subtitle, color = SpacePalette.secondary, fontSize = 11.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Utility used by the pager-based navigation for a subtle 3D press. */
fun Modifier.pressScale(pressed: Boolean): Modifier = graphicsLayer {
    val scale = if (pressed) 0.97f else 1f
    scaleX = scale
    scaleY = scale
}
