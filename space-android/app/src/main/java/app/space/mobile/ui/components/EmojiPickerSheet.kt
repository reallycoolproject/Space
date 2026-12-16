package app.space.mobile.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import app.space.mobile.ui.CustomSpaceEmojiSummary
import app.space.mobile.ui.theme.SpacePalette

private val emojiCategories = linkedMapOf(
    "Recent" to "",
    "Smileys" to "😀 😃 😄 😁 😆 😅 😂 🤣 🥲 🥹 ☺️ 😊 😇 🙂 🙃 😉 😌 😍 🥰 😘 😗 😙 😚 😋 😛 😝 😜 🤪 🤨 🧐 🤓 😎 🥸 🤩 🥳 😏 😒 😞 😔 😟 😕 🙁 ☹️ 😣 😖 😫 😩 🥺 😢 😭 😤 😠 😡 🤬 🤯 😳 🥵 🥶 😱 😨 😰 😥 😓 🤗 🤔 🫣 🤭 🫢 🤫 🤥 😶 😐 😑 😬 🫠 🙄 😯 😦 😧 😮 😲 🥱 😴 🤤 😪 😵 🫥 🤐 🥴 🤢 🤮 🤧 😷 🤒 🤕",
    "People" to "👋 🤚 🖐️ ✋ 🖖 🫱 🫲 🫳 🫴 👌 🤌 🤏 ✌️ 🤞 🫰 🤟 🤘 🤙 👈 👉 👆 👇 ☝️ 🫵 👍 👎 ✊ 👊 🤛 🤜 👏 🙌 🫶 🤝 🙏 ✍️ 💅 💪 🦾 🦿 🦵 🦶 👂 🦻 👃 🧠 🫀 🫁 🦷 🦴 👀 👁️ 👅 👄 🧑 👶 🧒 👦 👧 🧑‍🦱 🧔 👩 👨 🧓 👴 👵",
    "Animals" to "🐶 🐱 🐭 🐹 🐰 🦊 🐻 🐼 🐻‍❄️ 🐨 🐯 🦁 🐮 🐷 🐸 🐵 🙈 🙉 🙊 🐒 🐔 🐧 🐦 🐤 🦆 🦅 🦉 🦇 🐺 🐗 🐴 🦄 🐝 🪲 🐛 🦋 🐌 🐞 🐜 🪰 🪱 🦎 🐍 🐢 🐙 🦑 🦀 🦞 🦐 🦭 🐬 🐳 🐋 🦈 🐊 🐅 🐆 🦓 🦍 🦧 🐘 🦛 🦏 🐪 🦒 🦘 🦬 🐃 🐂 🐄 🐎 🐖 🐏 🐑 🦌 🐕 🦮 🐈 🐓 🦃 🦚 🦜 🦢 🦩 🕊️ 🐇 🦝 🦨 🦡 🦦 🦥 🐁 🐀 🐿️ 🦔",
    "Food" to "🍏 🍎 🍐 🍊 🍋 🍌 🍉 🍇 🍓 🫐 🍈 🍒 🍑 🥭 🍍 🥥 🥝 🍅 🥑 🥦 🥬 🥒 🌶️ 🫑 🌽 🥕 🫒 🧄 🧅 🥔 🍠 🥐 🥯 🍞 🥖 🥨 🧀 🥚 🍳 🧈 🥞 🧇 🥓 🥩 🍗 🍖 🌭 🍔 🍟 🍕 🫓 🥪 🥙 🧆 🌮 🌯 🫔 🥗 🥘 🫕 🍝 🍜 🍲 🍛 🍣 🍱 🥟 🦪 🍤 🍙 🍚 🍘 🍥 🥠 🥮 🍢 🍡 🍧 🍨 🍦 🥧 🧁 🍰 🎂 🍮 🍭 🍬 🍫 🍿 🍩 🍪 🥛 ☕ 🧋 🧃 🥤 🍵 🧉 🍺 🍻 🥂 🍷 🥃",
    "Activities" to "⚽ 🏀 🏈 ⚾ 🥎 🎾 🏐 🏉 🥏 🎱 🪀 🏓 🏸 🏒 🏑 🥍 🏏 🪃 🥅 ⛳ 🪁 🏹 🎣 🤿 🥊 🥋 🎽 🛹 🛼 🛷 ⛸️ 🥌 🎿 ⛷️ 🏂 🪂 🏋️ 🤼 🤸 ⛹️ 🤺 🏇 🧘 🏄 🏊 🤽 🚣 🧗 🚵 🚴 🏆 🥇 🥈 🥉 🏅 🎖️ 🏵️ 🎗️ 🎫 🎟️ 🎪 🤹 🎭 🩰 🎨 🎬 🎤 🎧 🎼 🎹 🥁 🎷 🎺 🎸 🪕 🎻 🎲 ♟️ 🎯 🎳 🎮 🎰 🧩",
    "Travel" to "🚗 🚕 🚙 🚌 🚎 🏎️ 🚓 🚑 🚒 🚐 🛻 🚚 🚛 🚜 🛵 🏍️ 🚲 🛴 🚏 🛣️ 🛤️ ⛽ 🛞 🚨 🚥 🚦 🛑 🚧 ⚓ 🛟 ⛵ 🛶 🚤 🛳️ ⛴️ 🚢 ✈️ 🛩️ 🛫 🛬 🪂 💺 🚁 🚟 🚠 🚡 🛰️ 🚀 🛸 🌍 🌎 🌏 🌐 🗺️ 🧭 🏔️ ⛰️ 🌋 🗻 🏕️ 🏖️ 🏜️ 🏝️ 🏞️ 🏟️ 🏛️ 🏗️ 🏘️ 🏚️ 🏠 🏡 🏢 🏣 🏤 🏥 🏦 🏨 🏩 🏪 🏫 🏬 🏭 🏯 🏰 ⛪ 🕌 🛕 🕍 ⛩️",
    "Objects" to "⌚ 📱 💻 ⌨️ 🖥️ 🖨️ 🖱️ 🖲️ 🕹️ 💽 💾 💿 📀 📼 📷 📸 📹 🎥 📽️ 🎞️ 📞 ☎️ 📟 📠 🔋 🪫 🔌 💡 🔦 🕯️ 🪔 🧯 🛢️ 💸 💵 💴 💶 💷 🪙 💰 💳 💎 ⚖️ 🪜 🧰 🪛 🔧 🔨 ⚒️ 🛠️ ⛏️ 🪚 🔩 ⚙️ 🧱 ⛓️ 🧲 🔫 💣 🧨 🪓 🔪 🗡️ ⚔️ 🛡️ 🚬 ⚰️ 🪦 ⚱️ 🏺 🔮 📿 🧿 🪬 💈 ⚗️ 🔭 🔬 🕳️ 💊 🩹 🩺 🩻 🩼 🧬 🦠 🧫 🧪 🌡️ 🧹 🪠 🧽 🧼 🪥 🧴 🛎️ 🔑 🗝️ 🚪 🪑 🛋️ 🛏️ 🛌 🧸 🪆",
    "Symbols" to "❤️ 🧡 💛 💚 💙 💜 🖤 🤍 🤎 💔 ❣️ 💕 💞 💓 💗 💖 💘 💝 💟 ☮️ ✝️ ☪️ 🕉️ ☸️ ✡️ 🔯 🕎 ☯️ ☦️ 🛐 ⛎ ♈ ♉ ♊ ♋ ♌ ♍ ♎ ♏ ♐ ♑ ♒ ♓ 🆔 ⚛️ 🉑 ☢️ ☣️ 📴 📳 🈶 🈚 🈸 🈺 🈷️ ✴️ 🆚 💮 🉐 ㊙️ ㊗️ 🈴 🈵 🈹 🈲 🅰️ 🅱️ 🆎 🅾️ 🆑 🅿️ 🆘 ❌ ⭕ 🛑 ⛔ 📛 🚫 💯 💢 ♨️ 🚷 🚯 🚳 🚱 🔞 📵 🚭 ❗ ❕ ❓ ❔ ‼️ ⁉️ 🔅 🔆 🔱 ⚜️ 🔰 ♻️ ✅ ✳️ ❇️ ✴️ 💹 🌐 🔠 🔡 🔢 🔣 🔤 🅰️ 🆕 🆓 🆙 🆗 🆒 🆖 🆚 🔴 🟠 🟡 🟢 🔵 🟣 🟤 ⚫ ⚪ 🟥 🟧 🟨 🟩 🟦 🟪 🟫 ⬛ ⬜",
    "Flags" to "🏁 🚩 🎌 🏴 🏳️ 🏳️‍🌈 🏳️‍⚧️ 🇺🇸 🇬🇧 🇨🇦 🇦🇺 🇳🇿 🇮🇪 🇫🇷 🇩🇪 🇮🇹 🇪🇸 🇵🇹 🇳🇱 🇧🇪 🇨🇭 🇦🇹 🇸🇪 🇳🇴 🇩🇰 🇫🇮 🇮🇸 🇵🇱 🇺🇦 🇷🇺 🇹🇷 🇬🇷 🇯🇵 🇰🇷 🇨🇳 🇮🇳 🇵🇰 🇧🇷 🇲🇽 🇦🇷 🇨🇱 🇨🇴 🇿🇦 🇪🇬 🇳🇬 🇰🇪 🇸🇦 🇦🇪 🇮🇱 🇹🇭 🇻🇳 🇵🇭 🇮🇩 🇲🇾 🇸🇬 🇹🇼 🇭🇰 🇺🇳",
    "Space" to "🌌 🌠 🌟 ⭐ ✨ ☄️ 🪐 🌑 🌒 🌓 🌔 🌕 🌖 🌗 🌘 🌙 🌚 🌛 🌜 🌝 🌞 🛰️ 🚀 🛸 👽 🛞 💫 🌈 🪄 🧙 🧝 🧛 🧟 🧞 🧚",
)

private val emojiSearchTerms = mapOf(
    "😀" to "grinning smile happy face",
    "😃" to "smile happy face",
    "😄" to "smile happy face",
    "😁" to "grin happy face",
    "😆" to "laugh happy face",
    "😅" to "sweat laugh",
    "😂" to "laugh cry tears joy",
    "🤣" to "rolling laugh funny",
    "🥹" to "holding back tears touched",
    "😊" to "smile blush happy",
    "😍" to "heart eyes love",
    "🥰" to "hearts love",
    "😘" to "kiss love",
    "😎" to "sunglasses cool",
    "🤔" to "thinking question",
    "🙄" to "eye roll",
    "😭" to "cry sad tears",
    "😤" to "angry frustrated",
    "😡" to "angry mad",
    "🤯" to "mind blown shock",
    "🥳" to "party celebrate birthday",
    "😴" to "sleep tired",
    "🤢" to "sick nauseous",
    "👋" to "wave hello goodbye",
    "👍" to "thumbs up like yes",
    "👎" to "thumbs down dislike no",
    "👏" to "clap applause",
    "🙌" to "hands celebrate",
    "🙏" to "pray please thanks",
    "💪" to "strong muscle",
    "🫶" to "heart hands love",
    "❤️" to "red heart love",
    "🧡" to "orange heart",
    "💛" to "yellow heart",
    "💚" to "green heart",
    "💙" to "blue heart",
    "💜" to "purple heart",
    "🖤" to "black heart",
    "🤍" to "white heart",
    "💔" to "broken heart",
    "🔥" to "fire hot lit",
    "✨" to "sparkles stars magic",
    "⭐" to "star favorite",
    "🎉" to "party popper celebration",
    "🎂" to "cake birthday",
    "✅" to "check yes done",
    "❌" to "cross no wrong",
    "🚀" to "rocket space launch",
    "🌌" to "galaxy space milky way",
    "🪐" to "planet space saturn",
    "👽" to "alien extraterrestrial",
    "🐱" to "cat kitten pet",
    "🐶" to "dog puppy pet",
    "🐻" to "bear animal",
    "🦊" to "fox animal",
    "🍕" to "pizza food",
    "🍔" to "burger hamburger food",
    "🍟" to "fries food",
    "☕" to "coffee drink",
    "🎮" to "video game controller",
    "🎵" to "music note song",
    "🎧" to "headphones music",
    "⚽" to "soccer football sport",
    "🏀" to "basketball sport",
    "✈️" to "airplane travel flight",
    "🚗" to "car vehicle drive",
    "🏳️‍🌈" to "rainbow pride flag",
    "🏳️‍⚧️" to "transgender pride flag",
)

@Composable
@OptIn(ExperimentalMaterial3Api::class)
fun EmojiPickerSheet(
    customEmojis: List<CustomSpaceEmojiSummary> = emptyList(),
    onDismiss: () -> Unit,
    onEmojiSelected: (String) -> Unit,
) {
    val context = LocalContext.current
    val recentPrefs = remember(context) { context.getSharedPreferences("space_settings_v2", android.content.Context.MODE_PRIVATE) }
    val recent = remember(context) {
        mutableStateListOf<String>().apply {
            addAll(recentPrefs.getString("recent_emojis", "").orEmpty().split('|').filter { it.isNotBlank() })
        }
    }
    val names = emojiCategories.keys.toList() + if (customEmojis.isNotEmpty()) listOf("Space") else emptyList()
    var selectedCategory by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    val category = names[selectedCategory.coerceIn(names.indices)]
    val matchingCustomEmojis = customEmojis.filter {
        query.isBlank() ||
            it.name.contains(query.trim(), ignoreCase = true) ||
            it.spaceName.contains(query.trim(), ignoreCase = true)
    }
    val allByCategory = emojiCategories.entries.map { (name, value) ->
        name to if (name == "Recent") recent.toList() else value.split(" ").filter { it.isNotBlank() }
    }
    val emojis = if (query.isBlank()) {
        allByCategory.firstOrNull { it.first == category }?.second.orEmpty()
    } else {
        allByCategory.flatMap { (name, values) ->
            values.filter { emoji ->
                name.contains(query.trim(), ignoreCase = true) ||
                    emoji.contains(query.trim(), ignoreCase = true) ||
                    emojiSearchTerms[emoji]?.contains(query.trim(), ignoreCase = true) == true
            }
        }.distinct()
    }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = SpacePalette.panel) {
        Column(modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp)) {
            Text("Emoji", color = SpacePalette.text, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 20.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search emoji") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = SpacePalette.text,
                    unfocusedTextColor = SpacePalette.text,
                    focusedBorderColor = SpacePalette.accent,
                    unfocusedBorderColor = SpacePalette.border,
                ),
            )
            ScrollableTabRow(
                selectedTabIndex = selectedCategory,
                containerColor = SpacePalette.panel,
                contentColor = SpacePalette.accentBright,
                edgePadding = 12.dp,
            ) {
                names.forEachIndexed { index, name ->
                    Tab(
                        selected = selectedCategory == index,
                        onClick = { selectedCategory = index },
                        text = { Text(name, maxLines = 1) },
                    )
                }
            }
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 44.dp),
                modifier = Modifier.heightIn(max = 340.dp).padding(horizontal = 12.dp),
                contentPadding = PaddingValues(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                items(emojis) { emoji ->
                    Text(
                        emoji,
                        fontSize = 26.sp,
                        modifier = Modifier
                            .clickable {
                                recent.remove(emoji)
                                recent.add(0, emoji)
                                while (recent.size > 18) recent.removeAt(recent.lastIndex)
                                recentPrefs.edit().putString("recent_emojis", recent.joinToString("|")).apply()
                                onEmojiSelected(emoji)
                                onDismiss()
                            }
                            .padding(7.dp),
                    )
                }
            }
            if (category == "Space" || (query.isNotBlank() && matchingCustomEmojis.isNotEmpty())) {
                Text(
                    if (category == "Space") "Space emoji" else "Custom Space emoji",
                    color = SpacePalette.secondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 16.dp, top = 7.dp, bottom = 5.dp),
                )
                if (matchingCustomEmojis.isEmpty()) {
                    Text(
                        "No matching Space emoji.",
                        color = SpacePalette.secondary,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 54.dp),
                        modifier = Modifier.heightIn(max = 220.dp).padding(horizontal = 12.dp),
                        contentPadding = PaddingValues(vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        items(matchingCustomEmojis, key = { it.id }) { emoji ->
                            AsyncImage(
                                model = emoji.url,
                                contentDescription = ":${emoji.name}: · ${emoji.spaceName}",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .clickable {
                                        onEmojiSelected(":sp${emoji.spaceId}_${emoji.name}:")
                                        onDismiss()
                                    }
                                    .padding(8.dp)
                                    .fillMaxWidth()
                                    .heightIn(min = 38.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
