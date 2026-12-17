package app.space.mobile.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import app.space.mobile.ui.ChannelSummary
import app.space.mobile.ui.SpaceSummary
import app.space.mobile.ui.theme.AeroDivider
import app.space.mobile.ui.theme.AeroTile
import app.space.mobile.ui.theme.CountBadge
import app.space.mobile.ui.theme.SectionLabel
import app.space.mobile.ui.theme.SpacePalette
import app.space.mobile.ui.theme.mix

/**
 * Vertical Spaces rail, matching the website's 64px dashboard rail:
 * rounded glass tiles on a frosted column with a left accent selection pill.
 */
@Composable
fun SpaceRail(
    spaces: List<SpaceSummary>,
    selectedSpaceId: String?,
    onHome: () -> Unit,
    onSelectSpace: (SpaceSummary) -> Unit,
    onAddSpace: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    Column(
        modifier = modifier
            .fillMaxHeight()
            .width(68.dp)
            .background(
                Brush.verticalGradient(
                    listOf(
                        SpacePalette.panel.mix(Color.Black, 0.16f),
                        SpacePalette.panel.mix(Color.Black, 0.04f),
                        SpacePalette.surface.copy(alpha = 0.92f),
                    ),
                ),
            )
            .drawWithContent {
                drawContent()
                drawLine(
                    color = SpacePalette.border,
                    start = Offset(size.width - 1f, 0f),
                    end = Offset(size.width - 1f, size.height),
                    strokeWidth = 1.dp.toPx(),
                )
                drawLine(
                    color = Color.White.copy(alpha = if (SpacePalette.isLight) 0.30f else 0.05f),
                    start = Offset(0f, 0f),
                    end = Offset(size.width, 0f),
                    strokeWidth = 1.dp.toPx(),
                )
            }
            .padding(top = 8.dp, bottom = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        RailTile(
            selected = selectedSpaceId == null,
            onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                onHome()
            },
        ) {
            Icon(
                Icons.Rounded.Home,
                contentDescription = "Home",
                tint = if (selectedSpaceId == null) Color.White else SpacePalette.secondary,
                modifier = Modifier.size(21.dp),
            )
        }
        Spacer(Modifier.height(8.dp))
        Box(Modifier.width(28.dp).height(1.dp).background(SpacePalette.border))
        Spacer(Modifier.height(4.dp))
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            contentPadding = PaddingValues(vertical = 4.dp),
        ) {
            items(spaces, key = { it.id }) { space ->
                SpaceRailIcon(
                    space = space,
                    selected = selectedSpaceId == space.id,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onSelectSpace(space)
                    },
                )
            }
        }
        RailTile(
            selected = false,
            onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                onAddSpace()
            },
            accent = true,
        ) {
            Icon(
                Icons.Rounded.Add,
                contentDescription = "Create or join a Space",
                tint = SpacePalette.accentBright,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun RailTile(
    selected: Boolean,
    onClick: () -> Unit,
    accent: Boolean = false,
    content: @Composable () -> Unit,
) {
    Box(Modifier.size(52.dp), contentAlignment = Alignment.Center) {
        if (selected) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .offset(x = (-8).dp)
                    .width(4.dp)
                    .height(26.dp)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.White.copy(alpha = 0.85f), SpacePalette.accent, SpacePalette.accent.mix(Color.Black, 0.2f)),
                        ),
                        RoundedCornerShape(2.dp),
                    ),
            )
        }
        AeroTile(
            selected = selected,
            size = 44.dp,
            shape = RoundedCornerShape(if (selected) 14.dp else 16.dp),
            onClick = onClick,
        ) {
            if (accent) {
                Box(contentAlignment = Alignment.Center) { content() }
            } else {
                content()
            }
        }
    }
}

@Composable
private fun SpaceRailIcon(space: SpaceSummary, selected: Boolean, onClick: () -> Unit) {
    Box(Modifier.size(52.dp), contentAlignment = Alignment.Center) {
        if (selected) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .offset(x = (-8).dp)
                    .width(4.dp)
                    .height(26.dp)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.White.copy(alpha = 0.85f), SpacePalette.accent, SpacePalette.accent.mix(Color.Black, 0.2f)),
                        ),
                        RoundedCornerShape(2.dp),
                    ),
            )
        }
        val shape = RoundedCornerShape(if (selected) 14.dp else 16.dp)
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(shape)
                .background(
                    Brush.linearGradient(
                        listOf(
                            SpacePalette.surfaceHover.mix(Color.White, 0.24f),
                            SpacePalette.surface,
                        ),
                    ),
                )
                .border(
                    1.dp,
                    if (selected) SpacePalette.accent.mix(Color.White, 0.35f) else SpacePalette.border,
                    shape,
                )
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            if (space.iconUrl.isNullOrBlank()) {
                Text(
                    space.name.take(1).uppercase(),
                    color = if (selected) SpacePalette.accentBright else SpacePalette.text,
                    fontWeight = FontWeight.Black,
                    fontSize = 16.sp,
                )
            } else {
                AsyncImage(
                    model = space.iconUrl,
                    contentDescription = space.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize(),
                )
            }
        }
        if (space.mentionCount > 0) {
            CountBadge(
                count = space.mentionCount,
                mention = true,
                modifier = Modifier.align(Alignment.BottomEnd).offset(x = (-2).dp, y = (-2).dp),
            )
        } else if (space.unreadCount > 0) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .offset(y = (-1).dp)
                    .size(7.dp)
                    .background(Color.White, CircleShape)
                    .border(1.dp, SpacePalette.accent, CircleShape),
            )
        }
    }
}

/**
 * Channel sidebar, styled like the website's dashboard sidebar:
 * frosted panel, glossy selected channel, uppercase category labels.
 *
 * [onBrowseSpaces] adds a mobile-only footer action so phones can switch
 * Spaces without a permanent rail. [onClose] is optional user dismissal.
 */
@Composable
fun ChannelDrawer(
    spaceName: String,
    channels: List<ChannelSummary>,
    selectedChannelId: String?,
    onSelectChannel: (ChannelSummary) -> Unit,
    onInvite: () -> Unit,
    onEvents: () -> Unit,
    onSpaceSettings: () -> Unit,
    modifier: Modifier = Modifier,
    memberCount: Int = 0,
    onBrowseSpaces: (() -> Unit)? = null,
    onClose: (() -> Unit)? = null,
) {
    val categories = channels.groupBy { it.category.ifBlank { "Channels" } }
    val collapsedCategories = remember(spaceName) { mutableStateMapOf<String, Boolean>() }
    val haptics = LocalHapticFeedback.current
    Column(
        modifier = modifier
            .fillMaxHeight()
            .width(282.dp)
            .background(
                Brush.verticalGradient(
                    listOf(
                        SpacePalette.panel.mix(Color.White, if (SpacePalette.isLight) 0.30f else 0.05f),
                        SpacePalette.panel,
                        SpacePalette.surface.copy(alpha = 0.97f),
                    ),
                ),
            )
            .border(1.dp, SpacePalette.glassBorder, RoundedCornerShape(topEnd = 18.dp, bottomEnd = 18.dp))
            .clip(RoundedCornerShape(topEnd = 18.dp, bottomEnd = 18.dp))
            .drawWithContent {
                drawContent()
                drawLine(
                    color = Color.White.copy(alpha = if (SpacePalette.isLight) 0.55f else 0.10f),
                    start = Offset(0f, 1f),
                    end = Offset(size.width, 1f),
                    strokeWidth = 1.dp.toPx(),
                )
            },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .clickable(onClick = onSpaceSettings)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AeroTile(size = 36.dp, shape = RoundedCornerShape(11.dp)) {
                Text(
                    spaceName.take(1).uppercase().ifBlank { "S" },
                    color = SpacePalette.accentBright,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Black,
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    spaceName.ifBlank { "Your Spaces" },
                    color = SpacePalette.text,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    if (memberCount > 0) "$memberCount members" else "Channels",
                    color = SpacePalette.secondary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                )
            }
            Icon(
                Icons.Rounded.KeyboardArrowDown,
                contentDescription = "Space settings",
                tint = SpacePalette.secondary,
                modifier = Modifier.size(19.dp),
            )
            if (onClose != null) {
                Spacer(Modifier.width(2.dp))
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onClose),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.ChevronRight,
                        contentDescription = "Close channels",
                        tint = SpacePalette.secondary,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }
        }
        AeroDivider()
        DrawerAction(
            icon = Icons.Rounded.Group,
            label = "Invite people",
            tint = SpacePalette.accentBright,
            onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                onInvite()
            },
        )
        DrawerAction(
            icon = Icons.Rounded.CalendarMonth,
            label = "Events",
            tint = SpacePalette.secondary,
            onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                onEvents()
            },
        )
        Box(Modifier.fillMaxWidth().padding(horizontal = 10.dp).height(1.dp).background(SpacePalette.border.copy(alpha = 0.6f)))
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(top = 4.dp, bottom = 16.dp),
        ) {
            categories.forEach { (category, categoryChannels) ->
                item(key = "cat-$category") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { collapsedCategories[category] = collapsedCategories[category] != true }
                            .padding(start = 14.dp, end = 12.dp, top = 14.dp, bottom = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SectionLabel(category, Modifier.weight(1f))
                        Icon(
                            if (collapsedCategories[category] == true) Icons.Rounded.ChevronRight else Icons.Rounded.ExpandMore,
                            contentDescription = if (collapsedCategories[category] == true) "Expand" else "Collapse",
                            tint = SpacePalette.secondary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
                if (collapsedCategories[category] != true) {
                    items(categoryChannels, key = { it.id }) { channel ->
                        ChannelRow(
                            channel = channel,
                            selected = channel.id == selectedChannelId,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onSelectChannel(channel)
                            },
                        )
                    }
                }
            }
        }
        if (onBrowseSpaces != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onBrowseSpaces)
                    .padding(horizontal = 14.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Home, contentDescription = null, tint = SpacePalette.accentBright, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(10.dp))
                Text("Browse Spaces", color = SpacePalette.accentBright, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = SpacePalette.secondary, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun DrawerAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(17.dp))
        Spacer(Modifier.width(10.dp))
        Text(label, color = if (tint == SpacePalette.secondary) SpacePalette.text else tint, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun ChannelRow(channel: ChannelSummary, selected: Boolean, onClick: () -> Unit) {
    val voice = channel.kind.equals("voice", ignoreCase = true)
    val shape = RoundedCornerShape(10.dp)
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 1.dp)
                .clip(shape)
                .then(
                    if (selected) {
                        Modifier
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        SpacePalette.accent.mix(Color.White, 0.30f),
                                        SpacePalette.accent,
                                        SpacePalette.accent.mix(Color.Black, 0.16f),
                                    ),
                                ),
                            )
                            .border(1.dp, SpacePalette.accent.mix(Color.White, 0.38f), shape)
                    } else {
                        Modifier
                    },
                )
                .clickable(onClick = onClick)
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                if (voice) Icons.Rounded.VolumeUp else Icons.Rounded.Tag,
                contentDescription = if (voice) "Voice channel" else "Text channel",
                tint = if (selected) Color.White else SpacePalette.secondary,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                channel.name,
                color = when {
                    selected -> Color.White
                    channel.unreadCount > 0 -> SpacePalette.text
                    else -> SpacePalette.secondary
                },
                fontSize = 13.sp,
                fontWeight = if (selected || channel.unreadCount > 0) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (channel.mentions > 0) {
                CountBadge(count = channel.mentions, mention = true)
            } else if (!selected && channel.unreadCount > 0) {
                Box(Modifier.size(6.dp).background(Color.White, CircleShape))
            }
        }
        if (voice && channel.membersInVoice.isNotEmpty()) {
            Column(modifier = Modifier.padding(start = 36.dp, end = 8.dp, bottom = 4.dp)) {
                channel.membersInVoice.forEach { member ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(6.dp).background(SpacePalette.success, CircleShape))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            member.displayName ?: member.username,
                            color = SpacePalette.secondary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (member.status == "speaking") {
                            Box(Modifier.size(6.dp).background(SpacePalette.accentBright, CircleShape))
                        }
                    }
                }
            }
        }
    }
}
