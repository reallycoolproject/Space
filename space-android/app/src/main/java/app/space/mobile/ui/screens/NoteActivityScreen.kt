package app.space.mobile.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import app.space.mobile.ui.CustomSpaceEmojiSummary
import app.space.mobile.ui.NoteReactionSummary
import app.space.mobile.ui.SpaceUiState
import app.space.mobile.ui.SpaceUser
import app.space.mobile.ui.theme.SpacePalette
import app.space.mobile.ui.theme.FrutigerActionButton as Button

private val noteQuickReactions = listOf("❤️", "🔥", "😂", "✨", "👍", "👀", "🎉", "💜")

@Composable
fun NoteActivityScreen(
    state: SpaceUiState,
    serverUrl: String,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onReact: (String, String, CustomSpaceEmojiSummary?) -> Unit,
    onReply: (SpaceUser, String) -> Unit,
) {
    var reactionOwner by remember { mutableStateOf<SpaceUser?>(null) }
    var replyTargets by remember { mutableStateOf<Set<String>>(emptySet()) }
    var replyDrafts by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    LaunchedEffect(Unit) { onRefresh() }

    Column(Modifier.fillMaxSize().background(SpacePalette.background)) {
        Row(
            modifier = Modifier.fillMaxWidth().background(SpacePalette.panel).padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Friends’ notes", color = SpacePalette.text, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            TextButton(onClick = onRefresh, enabled = !state.activityLoading) {
                Text("Refresh", color = SpacePalette.accentBright)
            }
            TextButton(onClick = onBack) { Text("Close", color = SpacePalette.secondary) }
        }
        when {
            state.activityLoading && state.activityUsers.isEmpty() ->
                CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally).padding(24.dp), color = SpacePalette.accentBright)
            state.activityUsers.isEmpty() ->
                Text("Friends’ active notes will appear here while they are online.", color = SpacePalette.secondary, fontSize = 13.sp, modifier = Modifier.padding(20.dp))
            else -> LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(state.activityUsers, key = { it.id }) { user ->
                    val note = user.note ?: return@items
                    val myReaction = note.myReaction
                    NoteActivityCard(
                        user = user,
                        serverUrl = serverUrl,
                        isOwnNote = user.id == state.user?.id,
                        quickReactions = noteQuickReactions,
                        customEmojis = state.customEmojis,
                        myReaction = myReaction,
                        replyOpen = user.id in replyTargets,
                        replyDraft = replyDrafts[user.id].orEmpty(),
                        onReaction = { emoji -> onReact(user.id, emoji, null) },
                        onCustomReaction = { emoji -> onReact(user.id, "", emoji) },
                        onToggleReply = {
                            replyTargets = if (user.id in replyTargets) replyTargets - user.id else replyTargets + user.id
                        },
                        onReplyDraft = { value -> replyDrafts = replyDrafts + (user.id to value.take(500)) },
                        onSendReply = {
                            val text = replyDrafts[user.id].orEmpty().trim()
                            if (text.isNotBlank()) {
                                val noteText = listOfNotNull(note.emoji, note.text.takeIf(String::isNotBlank)).joinToString(" ")
                                    .ifBlank { note.customEmojiName ?: "Status note" }
                                onReply(user, noteText)
                                replyDrafts = replyDrafts - user.id
                                replyTargets = replyTargets - user.id
                            }
                        },
                        onViewReactions = { reactionOwner = user },
                    )
                }
            }
        }
    }

    reactionOwner?.let { user ->
        NoteReactionsDialog(user, onDismiss = { reactionOwner = null })
    }
}

@Composable
private fun NoteActivityCard(
    user: SpaceUser,
    serverUrl: String,
    isOwnNote: Boolean,
    quickReactions: List<String>,
    customEmojis: List<CustomSpaceEmojiSummary>,
    myReaction: NoteReactionSummary?,
    replyOpen: Boolean,
    replyDraft: String,
    onReaction: (String) -> Unit,
    onCustomReaction: (CustomSpaceEmojiSummary) -> Unit,
    onToggleReply: () -> Unit,
    onReplyDraft: (String) -> Unit,
    onSendReply: () -> Unit,
    onViewReactions: () -> Unit,
) {
    val note = user.note ?: return
    Column(
        modifier = Modifier.fillMaxWidth().background(SpacePalette.panel, RoundedCornerShape(15.dp)).padding(13.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (!user.avatarUrl.isNullOrBlank()) {
                AsyncImage(user.avatarUrl, null, modifier = Modifier.size(40.dp).background(SpacePalette.raised, CircleShape))
            } else {
                Column(
                    modifier = Modifier.size(40.dp).background(SpacePalette.raised, CircleShape),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(user.username.take(1).uppercase(), color = SpacePalette.accentBright, fontWeight = FontWeight.Bold)
                }
            }
            Column(Modifier.weight(1f).padding(start = 9.dp)) {
                Text(user.displayName ?: user.username, color = SpacePalette.text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Text("@${user.username} · ${if (user.status == "inactive") "Idle" else "Online"}", color = SpacePalette.secondary, fontSize = 10.sp)
            }
            if (isOwnNote) {
                TextButton(onClick = onViewReactions) {
                    Text("${note.reactions.size} reactions", color = SpacePalette.accentBright, fontSize = 10.sp)
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            note.customEmojiUrl?.let { path ->
                val url = if (path.startsWith("http")) path else "${serverUrl.trimEnd('/')}/${path.trimStart('/')}"
                AsyncImage(url, note.customEmojiName, modifier = Modifier.size(22.dp))
            }
            note.emoji?.takeIf(String::isNotBlank)?.let { Text(it, fontSize = 21.sp) }
            if (note.text.isNotBlank()) Text(note.text, color = SpacePalette.text, fontSize = 13.sp)
        }
        note.gif?.takeIf(String::isNotBlank)?.let { gif ->
            val url = if (gif.startsWith("http")) gif else "${serverUrl.trimEnd('/')}/${gif.trimStart('/')}"
            AsyncImage(
                model = url,
                contentDescription = "Status note GIF",
                modifier = Modifier.fillMaxWidth().height(170.dp).background(SpacePalette.raised, RoundedCornerShape(10.dp)),
            )
        }
        note.songName?.takeIf(String::isNotBlank)?.let { Text("♫ $it ${note.songArtists.orEmpty()}", color = SpacePalette.secondary, fontSize = 11.sp) }
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            quickReactions.forEach { emoji ->
                val selected = myReaction?.emoji == emoji
                Text(
                    emoji,
                    modifier = Modifier.background(
                        if (selected) SpacePalette.accent.copy(alpha = 0.3f) else SpacePalette.raised,
                        RoundedCornerShape(8.dp),
                    ).clickable { onReaction(emoji) }.padding(horizontal = 7.dp, vertical = 5.dp),
                    fontSize = 14.sp,
                )
            }
        }
        if (customEmojis.isNotEmpty()) {
            Text("Custom Space emoji", color = SpacePalette.secondary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                customEmojis.take(8).forEach { emoji ->
                    val url = if (emoji.url.startsWith("http")) emoji.url else "${serverUrl.trimEnd('/')}/${emoji.url.trimStart('/')}"
                    AsyncImage(
                        model = url,
                        contentDescription = emoji.name,
                        modifier = Modifier.size(25.dp).clickable { onCustomReaction(emoji) },
                    )
                }
            }
        }
        if (!isOwnNote) {
            TextButton(onClick = onToggleReply) {
                Text(if (replyOpen) "Cancel reply" else "Reply in DM", color = SpacePalette.accentBright, fontSize = 11.sp)
            }
            if (replyOpen) {
                OutlinedTextField(
                    value = replyDraft,
                    onValueChange = onReplyDraft,
                    label = { Text("Write a reply") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = onSendReply,
                    enabled = replyDraft.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = SpacePalette.accent),
                ) {
                    Text("Open encrypted DM")
                }
            }
        }
    }
}

@Composable
private fun NoteReactionsDialog(user: SpaceUser, onDismiss: () -> Unit) {
    val reactions = user.note?.reactions.orEmpty()
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SpacePalette.panel,
        title = { Text("Reactions to ${if (user.id.isBlank()) "this note" else "your note"}", color = SpacePalette.text) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (reactions.isEmpty()) {
                    Text("No reactions yet.", color = SpacePalette.secondary, fontSize = 12.sp)
                } else {
                    reactions.forEach { reaction ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(reaction.customEmojiName ?: reaction.emoji.orEmpty(), color = SpacePalette.accentBright, fontSize = 16.sp)
                            Spacer(Modifier.width(10.dp))
                            Text(reaction.displayName ?: reaction.username, color = SpacePalette.text, fontSize = 12.sp)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done", color = SpacePalette.accentBright) } },
    )
}
