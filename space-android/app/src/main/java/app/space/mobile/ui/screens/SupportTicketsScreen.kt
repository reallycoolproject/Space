package app.space.mobile.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.space.mobile.data.network.SupportTicket
import app.space.mobile.data.network.SupportTicketNote
import app.space.mobile.ui.SpaceUiState
import app.space.mobile.ui.theme.SpacePalette
import app.space.mobile.ui.theme.FrutigerActionButton as Button

@Composable
fun SupportTicketsScreen(
    state: SpaceUiState,
    serverUrl: String,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onCreate: (String, String, String, String, List<Uri>) -> Unit,
    onReply: (String, String, List<Uri>) -> Unit,
    onReopen: (String) -> Unit,
    onClearFeedback: () -> Unit,
) {
    var selectedTicketId by remember { mutableStateOf<String?>(null) }
    var creating by remember { mutableStateOf(false) }
    var selectedType by remember { mutableStateOf("other") }
    var selectedCategory by remember { mutableStateOf("minor") }
    var subject by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var reply by remember { mutableStateOf("") }
    var attachments by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var attachmentWarning by remember { mutableStateOf<String?>(null) }
    val selectedTicket = state.supportTickets.firstOrNull { it.id == selectedTicketId }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { picked ->
        if (picked.size > 5) {
            attachmentWarning = "Select no more than five files."
        } else {
            attachments = (attachments + picked).distinct()
            attachmentWarning = if (attachments.size > 5) "Select no more than five files." else null
        }
    }

    LaunchedEffect(state.user?.id) {
        if (state.user != null) onRefresh()
    }
    LaunchedEffect(state.supportMessage) {
        when (state.supportMessage) {
            "Ticket submitted. Customer service will respond here." -> {
                creating = false
                subject = ""
                description = ""
                attachments = emptyList()
            }
            "Reply sent." -> {
                reply = ""
                attachments = emptyList()
            }
        }
    }
    Column(
        modifier = Modifier.fillMaxSize().background(SpacePalette.background),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().background(SpacePalette.panel).padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                if (creating) "New support ticket" else selectedTicket?.subject ?: "Help & support",
                color = SpacePalette.text,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = {
                    if (creating || selectedTicket != null) {
                        creating = false
                        selectedTicketId = null
                        attachments = emptyList()
                    } else onBack()
                },
            ) {
                Text(if (creating || selectedTicket != null) "Back" else "Close", color = SpacePalette.accentBright)
            }
        }

        state.supportError?.let { FeedbackCard(it, isError = true) }
        state.supportMessage?.let { FeedbackCard(it, isError = false) }

        when {
            creating -> {
                LazyColumn(
                    modifier = Modifier,
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item {
                        Text(
                            "Send a private request to the Space customer-service team. Replies and status updates will appear here.",
                            color = SpacePalette.secondary,
                            fontSize = 13.sp,
                        )
                    }
                    item {
                        Text("Request type", color = SpacePalette.secondary, fontSize = 12.sp)
                        ChoiceRow(
                            options = listOf(
                                "other" to "Question",
                                "bug" to "Bug",
                                "suggestion" to "Suggestion",
                                "infrastructure" to "Service issue",
                                "csam" to "Safety concern",
                            ),
                            selected = selectedType,
                            onSelect = { selectedType = it },
                        )
                    }
                    item {
                        OutlinedTextField(
                            value = subject,
                            onValueChange = { subject = it.take(200) },
                            label = { Text("Subject") },
                            supportingText = { Text("${subject.length}/200") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    item {
                        OutlinedTextField(
                            value = description,
                            onValueChange = { description = it.take(10_000) },
                            label = { Text("Describe the issue") },
                            supportingText = { Text("${description.length}/10000") },
                            minLines = 5,
                            maxLines = 10,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    item {
                        Text("Priority category", color = SpacePalette.secondary, fontSize = 12.sp)
                        ChoiceRow(
                            options = listOf("minor" to "General", "major" to "Urgent"),
                            selected = selectedCategory,
                            onSelect = { selectedCategory = it },
                        )
                    }
                    item {
                        AttachmentPicker(
                            attachments = attachments,
                            warning = attachmentWarning,
                            onPick = { picker.launch(arrayOf("image/jpeg", "image/png", "image/gif", "application/pdf", "video/mp4", "video/webm")) },
                            onRemove = { uri -> attachments = attachments.filterNot { it == uri }; attachmentWarning = null },
                        )
                    }
                    item {
                        Button(
                            onClick = {
                                onCreate(selectedType, subject, description, selectedCategory, attachments)
                            },
                            enabled = !state.supportSubmitting && subject.isNotBlank() && description.isNotBlank() &&
                                subject.length <= 200 && description.length <= 10_000 && attachments.size <= 5,
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = SpacePalette.accent),
                        ) {
                            if (state.supportSubmitting) CircularProgressIndicator(modifier = Modifier.width(18.dp).height(18.dp), strokeWidth = 2.dp)
                            else Text("Submit ticket")
                        }
                    }
                }
            }
            selectedTicket != null -> {
                TicketDetail(
                    ticket = selectedTicket,
                    serverUrl = serverUrl,
                    reply = reply,
                    onReplyChange = { reply = it.take(5_000) },
                    attachments = attachments,
                    attachmentWarning = attachmentWarning,
                    submitting = state.supportSubmitting,
                    modifier = Modifier.weight(1f),
                    onPickAttachments = {
                        picker.launch(arrayOf("image/jpeg", "image/png", "image/gif", "application/pdf", "video/mp4", "video/webm"))
                    },
                    onRemoveAttachment = { uri -> attachments = attachments.filterNot { it == uri }; attachmentWarning = null },
                    onSendReply = {
                        onReply(selectedTicket.id, reply, attachments)
                    },
                    onReopen = { onReopen(selectedTicket.id) },
                )
            }
            else -> {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Your requests", color = SpacePalette.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    TextButton(onClick = onRefresh, enabled = !state.supportLoading) {
                        Text("Refresh", color = SpacePalette.accentBright)
                    }
                    Button(
                        onClick = { creating = true; onClearFeedback() },
                        colors = ButtonDefaults.buttonColors(containerColor = SpacePalette.accent),
                    ) {
                        Text("New")
                    }
                }
                if (state.supportLoading && state.supportTickets.isEmpty()) {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally).padding(24.dp), color = SpacePalette.accentBright)
                } else if (state.supportTickets.isEmpty()) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text("No support tickets yet.", color = SpacePalette.secondary, fontSize = 14.sp)
                        Spacer(Modifier.height(8.dp))
                        Text("Create a ticket to contact the customer-service team.", color = SpacePalette.secondary, fontSize = 12.sp)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(state.supportTickets, key = { it.id }) { ticket ->
                            TicketListItem(ticket) { selectedTicketId = ticket.id }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TicketListItem(ticket: SupportTicket, onClick: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth()
            .background(SpacePalette.panel, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(ticket.subject, color = SpacePalette.text, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(ticket.status.replace('_', ' '), color = statusColor(ticket.status), fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
        Text("${ticket.type.replace('_', ' ')} · ${ticket.priority} priority", color = SpacePalette.secondary, fontSize = 11.sp)
        Text(ticket.description, color = SpacePalette.secondary, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text("Updated ${ticket.updatedAt.take(10)} · ${ticket.notes.size} updates", color = SpacePalette.secondary, fontSize = 10.sp)
    }
}

@Composable
private fun TicketDetail(
    ticket: SupportTicket,
    serverUrl: String,
    reply: String,
    onReplyChange: (String) -> Unit,
    attachments: List<Uri>,
    attachmentWarning: String?,
    submitting: Boolean,
    modifier: Modifier = Modifier,
    onPickAttachments: () -> Unit,
    onRemoveAttachment: (Uri) -> Unit,
    onSendReply: () -> Unit,
    onReopen: () -> Unit,
) {
    val timeline = ticket.notes.sortedBy { it.timestamp }
    LazyColumn(
        modifier = modifier,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Column(
                modifier = Modifier.fillMaxWidth().background(SpacePalette.panel, RoundedCornerShape(14.dp)).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text("${ticket.type.replace('_', ' ')} · ${ticket.priority} priority · ${ticket.status.replace('_', ' ')}", color = statusColor(ticket.status), fontWeight = FontWeight.Bold, fontSize = 11.sp)
                Text(ticket.description, color = SpacePalette.text, fontSize = 13.sp)
                Text("Created ${ticket.createdAt.take(10)}", color = SpacePalette.secondary, fontSize = 10.sp)
                ticket.mediaUrls.forEach { url -> TicketAttachment(url, serverUrl) }
            }
        }
        item {
            Text("Conversation with customer service", color = SpacePalette.text, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }
        if (timeline.isEmpty()) {
            item { Text("No staff updates yet. Replies from customer service will appear here.", color = SpacePalette.secondary, fontSize = 12.sp) }
        } else {
            items(timeline) { note -> TicketNoteCard(note, serverUrl) }
        }
        if (ticket.status == "done" || ticket.status == "closed" || ticket.inTrash) {
            item {
                Button(
                    onClick = onReopen,
                    enabled = !submitting,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = SpacePalette.accent),
                ) {
                    Text("Reopen ticket")
                }
            }
        } else {
            item {
                OutlinedTextField(
                    value = reply,
                    onValueChange = onReplyChange,
                    label = { Text("Your reply") },
                    supportingText = { Text("${reply.length}/5000") },
                    minLines = 3,
                    maxLines = 7,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item {
                AttachmentPicker(attachments, attachmentWarning, onPickAttachments, onRemoveAttachment)
            }
            item {
                Button(
                    onClick = onSendReply,
                    enabled = !submitting && (reply.isNotBlank() || attachments.isNotEmpty()) && attachments.size <= 5,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = SpacePalette.accent),
                ) {
                    if (submitting) CircularProgressIndicator(modifier = Modifier.width(18.dp).height(18.dp), strokeWidth = 2.dp)
                    else Text("Send reply")
                }
            }
        }
    }
}

@Composable
private fun TicketNoteCard(note: SupportTicketNote, serverUrl: String) {
    Column(
        modifier = Modifier.fillMaxWidth()
            .background(if (note.type == "reply") SpacePalette.raised else SpacePalette.panel, RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Text(
            "${note.type.replace('_', ' ')} · ${note.author} · ${note.timestamp.take(16).replace('T', ' ')}",
            color = if (note.type == "reply") SpacePalette.accentBright else SpacePalette.secondary,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
        )
        if (note.content.isNotBlank()) Text(note.content, color = SpacePalette.text, fontSize = 12.sp)
        note.mediaUrls.forEach { url -> TicketAttachment(url, serverUrl) }
    }
}

@Composable
private fun TicketAttachment(url: String, serverUrl: String) {
    val uriHandler = LocalUriHandler.current
    val fullUrl = if (url.startsWith("http")) url else "${serverUrl.trimEnd('/')}/${
        url.trimStart('/')
    }"
    TextButton(onClick = { uriHandler.openUri(fullUrl) }) {
        Text("Open attachment", color = SpacePalette.accentBright, fontSize = 11.sp)
    }
}

@Composable
private fun AttachmentPicker(
    attachments: List<Uri>,
    warning: String?,
    onPick: () -> Unit,
    onRemove: (Uri) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        TextButton(onClick = onPick, enabled = attachments.size < 5) {
            Text("Attach files (${attachments.size}/5)", color = SpacePalette.accentBright)
        }
        attachments.forEach { uri ->
            Row(
                modifier = Modifier.fillMaxWidth().background(SpacePalette.panel, RoundedCornerShape(8.dp)).padding(horizontal = 9.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(uri.lastPathSegment?.substringAfterLast('/') ?: "Attachment", color = SpacePalette.text, fontSize = 11.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                TextButton(onClick = { onRemove(uri) }) { Text("Remove", color = SpacePalette.danger, fontSize = 10.sp) }
            }
        }
        warning?.let { Text(it, color = SpacePalette.warning, fontSize = 11.sp) }
        Text("Up to five JPEG, PNG, GIF, PDF, MP4, or WebM files.", color = SpacePalette.secondary, fontSize = 10.sp)
    }
}

@Composable
private fun ChoiceRow(
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        options.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { (value, label) ->
                    Text(
                        label,
                        color = if (selected == value) Color.White else SpacePalette.secondary,
                        fontSize = 11.sp,
                        fontWeight = if (selected == value) FontWeight.Bold else FontWeight.Medium,
                        modifier = Modifier.weight(1f)
                            .background(if (selected == value) SpacePalette.accent else SpacePalette.panel, RoundedCornerShape(9.dp))
                            .clickable { onSelect(value) }
                            .padding(horizontal = 10.dp, vertical = 11.dp),
                    )
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun FeedbackCard(text: String, isError: Boolean) {
    Text(
        text,
        color = if (isError) SpacePalette.warning else SpacePalette.success,
        fontSize = 12.sp,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp)
            .background(SpacePalette.panel, RoundedCornerShape(10.dp))
            .padding(10.dp),
    )
}

private fun statusColor(status: String): Color = when (status.lowercase()) {
    "done", "closed" -> SpacePalette.success
    "claimed", "in_progress" -> SpacePalette.accentBright
    else -> SpacePalette.warning
}
