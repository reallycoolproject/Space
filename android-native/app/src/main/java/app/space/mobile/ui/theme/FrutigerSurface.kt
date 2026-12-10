package app.space.mobile.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage

/**
 * Full-screen authentic Space Frutiger Aero / Y2K atmospheric backdrop with
 * glossy radial horizon orbs rather than flat minimalism.
 */
@Composable
fun FrutigerBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val p = LocalSpacePalette.current
    Box(
        modifier = modifier
            .background(p.backgroundBrush)
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(p.accent.copy(alpha = if (p.isLight) 0.22f else 0.24f), Color.Transparent),
                        center = Offset(size.width * 0.14f, size.height * 0.08f),
                        radius = size.maxDimension * 0.55f,
                    ),
                    radius = size.maxDimension * 0.55f,
                    center = Offset(size.width * 0.14f, size.height * 0.08f),
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(p.accentSecondary.copy(alpha = if (p.isLight) 0.18f else 0.16f), Color.Transparent),
                        center = Offset(size.width * 0.88f, size.height * 0.86f),
                        radius = size.maxDimension * 0.52f,
                    ),
                    radius = size.maxDimension * 0.52f,
                    center = Offset(size.width * 0.88f, size.height * 0.86f),
                )
            },
        content = content,
    )
}

/**
 * Glossy 2000s-2010s Aero glass container with specular top sheen and crisp bevel border.
 */
@Composable
fun AeroGlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(18.dp),
    padding: PaddingValues = PaddingValues(14.dp),
    borderColor: Color? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val p = LocalSpacePalette.current
    val resolvedBorder = borderColor ?: p.glassBorder
    Column(
        modifier = modifier
            .shadow(elevation = if (p.isLight) 6.dp else 10.dp, shape = shape, clip = false)
            .clip(shape)
            .background(p.cardBrush)
            .border(BorderStroke(1.dp, resolvedBorder), shape)
            .drawBehind {
                // Specular top highlight bar (classic Aero gel shine)
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = if (p.isLight) 0.55f else 0.18f),
                            Color.Transparent,
                        ),
                        startY = 0f,
                        endY = size.height * 0.36f,
                    ),
                )
            }
            .padding(padding),
        content = content,
    )
}

/**
 * Glossy Aqua / Vista gel pill button with high-contrast label ink on every theme.
 */
@Composable
fun AquaPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    secondary: Boolean = false,
    danger: Boolean = false,
    compact: Boolean = false,
    leading: (@Composable RowScope.() -> Unit)? = null,
) {
    val p = LocalSpacePalette.current
    val shape = RoundedCornerShape(50)
    val brush = when {
        danger -> Brush.verticalGradient(listOf(Color(0xFFEF4444), Color(0xFFB91C1C)))
        secondary -> Brush.verticalGradient(listOf(p.glassStrong, p.surface))
        else -> p.accentGlossBrush
    }
    val textColor = when {
        danger -> Color.White
        secondary -> p.textPrimary
        else -> p.glossyButtonText
    }
    val borderColor = when {
        danger -> Color(0xFFFCA5A5).copy(alpha = 0.6f)
        secondary -> p.glassBorder
        else -> Color.White.copy(alpha = if (p.isLight) 0.65f else 0.35f)
    }
    Row(
        modifier = modifier
            .heightIn(min = if (compact) 34.dp else 44.dp)
            .clip(shape)
            .background(if (enabled) brush else Brush.verticalGradient(listOf(p.border, p.border)))
            .border(BorderStroke(1.dp, borderColor), shape)
            .drawBehind {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color.White.copy(alpha = 0.42f), Color.Transparent),
                        startY = 0f,
                        endY = size.height * 0.48f,
                    ),
                )
            }
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = if (compact) 12.dp else 18.dp, vertical = if (compact) 6.dp else 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) {
            leading()
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text = text,
            color = if (enabled) textColor else p.textSecondary,
            fontSize = if (compact) 12.sp else 14.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun AeroInputBox(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    maxLines: Int = if (singleLine) 1 else 5,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    trailing: (@Composable () -> Unit)? = null,
) {
    val p = LocalSpacePalette.current
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .clip(shape)
            .background(p.inputBg)
            .border(1.dp, p.inputBorder, shape)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    color = p.textSecondary.copy(alpha = 0.78f),
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = singleLine,
                maxLines = maxLines,
                visualTransformation = visualTransformation,
                keyboardOptions = keyboardOptions,
                keyboardActions = keyboardActions,
                cursorBrush = SolidColor(p.accent),
                textStyle = LocalTextStyle.current.copy(
                    color = p.inputText,
                    fontSize = 14.sp,
                ),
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
fun SpaceAvatar(
    name: String,
    avatarUrl: String?,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    status: String? = null,
    serverUrl: String = "",
) {
    val p = LocalSpacePalette.current
    val resolvedUrl = when {
        avatarUrl.isNullOrBlank() -> null
        avatarUrl.startsWith("http://") || avatarUrl.startsWith("https://") || avatarUrl.startsWith("data:") -> avatarUrl
        serverUrl.isNotBlank() -> "${serverUrl.trimEnd('/')}/${avatarUrl.trimStart('/')}"
        else -> null
    }
    Box(modifier = modifier.size(size)) {
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(p.accentGlossBrush)
                .border(1.5.dp, p.glassBorder, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (resolvedUrl != null) {
                AsyncImage(
                    model = resolvedUrl,
                    contentDescription = name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(size).clip(CircleShape),
                )
            } else {
                Text(
                    text = name.trim().take(2).uppercase().ifEmpty { "?" },
                    color = p.glossyButtonText,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = (size.value * 0.36f).sp,
                )
            }
        }
        if (!status.isNullOrBlank()) {
            val dotColor = when (status.lowercase()) {
                "online" -> p.onlineGreen
                "idle" -> p.idleAmber
                "dnd" -> p.dndRed
                else -> Color(0xFF6B7280)
            }
            Surface(
                shape = CircleShape,
                color = dotColor,
                border = BorderStroke(2.dp, p.panel),
                modifier = Modifier
                    .size((size.value * 0.34f).coerceIn(10f, 15f).dp)
                    .align(Alignment.BottomEnd),
            ) {}
        }
    }
}

@Composable
fun StatusChip(
    text: String,
    bg: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = bg,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
        modifier = modifier,
    ) {
        Text(
            text = text,
            color = contrastInkOn(bg),
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
        )
    }
}
