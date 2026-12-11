package app.space.mobile.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import app.space.mobile.ui.ChannelSummary
import app.space.mobile.ui.SpaceSummary
import app.space.mobile.ui.theme.SpacePalette

@Composable
fun SpaceRail(
    spaces: List<SpaceSummary>,
    selectedSpaceId: String?,
    onHome: () -> Unit,
    onSelectSpace: (SpaceSummary) -> Unit,
    onAddSpace: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxHeight()
            .width(66.dp)
            .background(Color(0xF40C0B12))
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        RailButton(icon = Icons.Rounded.Home, label = "Home", selected = selectedSpaceId == null, onClick = onHome)
        Spacer(Modifier.height(9.dp))
        Box(Modifier.width(30.dp).height(1.dp).background(SpacePalette.border))
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            items(spaces, key = { it.id }) { space ->
                SpaceRailIcon(
                    space = space,
                    selected = selectedSpaceId == space.id,
                    onClick = { onSelectSpace(space) },
                )
            }
        }
        RailButton(icon = Icons.Rounded.Add, label = "Create or join", selected = false, onClick = onAddSpace, accent = true)
    }
}

@Composable
private fun RailButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    accent: Boolean = false,
) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(RoundedCornerShape(if (selected) 16.dp else 24.dp))
            .background(
                when {
                    selected -> SpacePalette.accent.copy(alpha = 0.26f)
                    accent -> SpacePalette.raised
                    else -> Color.Transparent
                }
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = label,
            tint = if (accent) SpacePalette.accentBright else if (selected) SpacePalette.text else SpacePalette.secondary,
        )
    }
}

@Composable
private fun SpaceRailIcon(space: SpaceSummary, selected: Boolean, onClick: () -> Unit) {
    Box {
        Surface(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(if (selected) 15.dp else 24.dp))
                .clickable(onClick = onClick),
            shape = RoundedCornerShape(if (selected) 15.dp else 24.dp),
            color = if (selected) SpacePalette.accent.copy(alpha = 0.28f) else SpacePalette.surface,
            border = androidx.compose.foundation.BorderStroke(
                1.dp,
                if (selected) SpacePalette.accent else SpacePalette.border,
            ),
        ) {
            if (space.iconUrl.isNullOrBlank()) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        space.name.take(1).uppercase(),
                        color = if (selected) SpacePalette.accentBright else SpacePalette.text,
                        fontWeight = FontWeight.Bold,
                    )
                }
            } else {
                AsyncImage(
                    model = space.iconUrl,
                    contentDescription = space.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.clip(RoundedCornerShape(if (selected) 15.dp else 24.dp)),
                )
            }
        }
        if (space.unreadCount > 0 || space.mentionCount > 0) {
            Badge(
                modifier = Modifier.align(Alignment.BottomEnd),
                containerColor = if (space.mentionCount > 0) SpacePalette.crimson else SpacePalette.accent,
            ) {
                Text(
                    text = if (space.mentionCount > 0) space.mentionCount.coerceAtMost(99).toString() else "",
                    fontSize = 9.sp,
                )
            }
        }
    }
}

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
) {
    val categories = channels.groupBy { it.category.ifBlank { "Channels" } }
    val collapsedCategories = remember(spaceName) { mutableStateMapOf<String, Boolean>() }
    Column(
        modifier = modifier
            .fillMaxHeight()
            .width(264.dp)
            .background(Color(0xF6100E17)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp)
                .clickable(onClick = onSpaceSettings)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                spaceName.ifBlank { "Your Spaces" },
                color = SpacePalette.text,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text("⌄", color = SpacePalette.secondary, fontSize = 20.sp)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(SpacePalette.border))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onInvite)
                .padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Group, null, tint = SpacePalette.accentBright, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(12.dp))
            Text("Invite people", color = SpacePalette.accentBright, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onEvents)
                .padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.CalendarMonth, null, tint = SpacePalette.secondary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(12.dp))
            Text("Events", color = SpacePalette.text, fontSize = 14.sp)
        }
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 20.dp),
        ) {
            categories.forEach { (category, categoryChannels) ->
                item(key = "cat-$category") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { collapsedCategories[category] = collapsedCategories[category] != true }
                            .padding(start = 16.dp, end = 12.dp, top = 14.dp, bottom = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            category.uppercase(),
                            color = SpacePalette.secondary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 1.sp,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            if (collapsedCategories[category] == true) "›" else "⌄",
                            color = SpacePalette.secondary,
                            fontSize = 17.sp,
                        )
                    }
                }
                if (collapsedCategories[category] != true) {
                    items(categoryChannels, key = { it.id }) { channel ->
                        ChannelRow(
                            channel = channel,
                            selected = channel.id == selectedChannelId,
                            onClick = { onSelectChannel(channel) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChannelRow(channel: ChannelSummary, selected: Boolean, onClick: () -> Unit) {
    val voice = channel.kind.equals("voice", ignoreCase = true)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 1.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) SpacePalette.raised else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            if (voice) Icons.Rounded.VolumeUp else Icons.Rounded.Tag,
            contentDescription = if (voice) "Voice channel" else "Text channel",
            tint = if (selected) SpacePalette.text else SpacePalette.secondary,
            modifier = Modifier.size(17.dp),
        )
        Spacer(Modifier.width(9.dp))
        Text(
            channel.name,
            color = if (selected) SpacePalette.text else if (channel.unreadCount > 0) SpacePalette.text else SpacePalette.secondary,
            fontSize = 14.sp,
            fontWeight = if (channel.unreadCount > 0) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (channel.mentions > 0) {
            Text(
                channel.mentions.coerceAtMost(99).toString(),
                color = Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .background(SpacePalette.crimson, CircleShape)
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
    }
    if (voice && channel.membersInVoice.isNotEmpty()) {
        Column(modifier = Modifier.padding(start = 34.dp, bottom = 4.dp)) {
            channel.membersInVoice.forEach { member ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("●", color = SpacePalette.success, fontSize = 9.sp)
                    Spacer(Modifier.width(7.dp))
                    Text(
                        member.displayName ?: member.username,
                        color = SpacePalette.secondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (member.status == "speaking") {
                        Text("◉", color = SpacePalette.success, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}
