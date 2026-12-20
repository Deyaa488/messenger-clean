package app.getknit.knit.ui.chat

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.EmojiFoodBeverage
import androidx.compose.material.icons.outlined.EmojiNature
import androidx.compose.material.icons.outlined.EmojiObjects
import androidx.compose.material.icons.outlined.EmojiPeople
import androidx.compose.material.icons.outlined.EmojiSymbols
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.getknit.knit.ui.theme.AppEmojiFont
import java.text.BreakIterator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ChatEmojiEntry(
    val emoji: String,
    val groupId: Int,
    val searchIndex: String,
)

private object ChatEmojiCatalogCache {
    @Volatile
    private var cached: List<ChatEmojiEntry>? = null

    private const val PREFS_NAME = "knit_native_emoji_prefs"
    private const val KEY_RECENTS = "recent_emojis_v1"
    private const val MAX_RECENTS = 32

    suspend fun load(context: Context): List<ChatEmojiEntry> {
        cached?.let { return it }
        return withContext(Dispatchers.IO) {
            cached?.let { return@withContext it }
            val list = ArrayList<ChatEmojiEntry>(2000)
            runCatching {
                context.assets.open("emoji/emoji_en.tsv").bufferedReader(Charsets.UTF_8).use { reader ->
                    reader.forEachLine { line ->
                        if (line.isNotEmpty() && !(line.startsWith("#") && '\t' !in line)) {
                            val parts = line.split('\t')
                            if (parts.size >= 4 && parts[2] == "0") {
                                val emoji = parts[0]
                                val groupId = parts[1].toIntOrNull() ?: 0
                                val name = parts[3]
                                val keywords = parts.getOrNull(4).orEmpty()
                                list.add(
                                    ChatEmojiEntry(
                                        emoji = emoji,
                                        groupId = groupId,
                                        searchIndex = "$name $keywords".lowercase(),
                                    ),
                                )
                            }
                        }
                    }
                }
            }
            if (list.isEmpty()) {
                // Minimal guaranteed fallback
                listOf("😀", "😂", "❤️", "🔥", "👍", "🙏", "🎉", "😍", "😢", "😮", "😡", "✨")
                    .forEach { list.add(ChatEmojiEntry(it, 0, it)) }
            }
            cached = list
            list
        }
    }

    fun getRecents(context: Context): List<String> {
        val raw =
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_RECENTS, "")
                .orEmpty()
        if (raw.isBlank()) return emptyList()
        return raw.split('\u001F').filter { it.isNotEmpty() }
    }

    fun recordRecent(context: Context, emoji: String): List<String> {
        val current = getRecents(context).toMutableList()
        current.remove(emoji)
        current.add(0, emoji)
        val trimmed = current.take(MAX_RECENTS)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_RECENTS, trimmed.joinToString("\u001F"))
            .apply()
        return trimmed
    }
}

/**
 * Deletes exactly one user-perceived grapheme cluster (handling multi-codepoint ZWJ,
 * skin-tone modifiers, flags, and keycap emojis cleanly).
 */
private fun isSkinToneModifier(cp: Int): Boolean = cp in 0x1F3FB..0x1F3FF
private fun isRegionalIndicator(cp: Int): Boolean = cp in 0x1F1E6..0x1F1FF
private fun isTagSpec(cp: Int): Boolean = cp in 0xE0020..0xE007F
private fun isEmojiExtend(cp: Int): Boolean =
    cp == 0xFE0F || cp == 0xFE0E || cp == 0x20E3 || isSkinToneModifier(cp) || isTagSpec(cp)

fun deleteLastGrapheme(text: String): String {
    if (text.isEmpty()) return text
    var i = text.length
    val lastCp = Character.codePointBefore(text, i)
    val lastIsEmojiCluster =
        isEmojiExtend(lastCp) || isRegionalIndicator(lastCp) || lastCp > 0xFFFF

    if (!lastIsEmojiCluster) {
        val it = BreakIterator.getCharacterInstance()
        it.setText(text)
        val end = it.last()
        val prev = it.previous()
        return if (prev != BreakIterator.DONE && prev in 0 until end) {
            text.substring(0, prev)
        } else {
            text.dropLast(1)
        }
    }

    // Handle Regional Indicator flag pairs (count trailing indicators; drop 2 if even >=2, else 1)
    if (isRegionalIndicator(lastCp)) {
        var count = 0
        var scan = i
        while (scan > 0) {
            val cp = Character.codePointBefore(text, scan)
            if (!isRegionalIndicator(cp)) break
            count++
            scan -= Character.charCount(cp)
        }
        val dropCount = if (count >= 2 && count % 2 == 0) 2 else 1
        repeat(dropCount) {
            val cp = Character.codePointBefore(text, i)
            i -= Character.charCount(cp)
        }
        return text.substring(0, i)
    }

    // Walk backward through ZWJ-linked emoji cluster (variation selectors, keycaps, skin tones, tags)
    while (i > 0) {
        // Consume trailing extenders (VS16, keycap U+20E3, skin tones, tag sequences)
        while (i > 0) {
            val cp = Character.codePointBefore(text, i)
            if (!isEmojiExtend(cp)) break
            i -= Character.charCount(cp)
        }
        // Consume the base codepoint of this segment
        if (i > 0) {
            val baseCp = Character.codePointBefore(text, i)
            i -= Character.charCount(baseCp)
        }
        // If immediately preceded by ZWJ (U+200D), consume ZWJ and continue to previous linked emoji
        if (i > 0 && Character.codePointBefore(text, i) == 0x200D) {
            i -= 1
            continue
        }
        break
    }
    return text.substring(0, i.coerceAtLeast(0))
}

private data class EmojiCategoryTab(
    val id: Int, // -1 = recents, 0..8 = Unicode groups
    val icon: ImageVector,
)

private val EMOJI_CATEGORY_TABS =
    listOf(
        EmojiCategoryTab(-1, Icons.Outlined.Schedule),
        EmojiCategoryTab(0, Icons.Outlined.EmojiEmotions),
        EmojiCategoryTab(1, Icons.Outlined.EmojiPeople),
        EmojiCategoryTab(2, Icons.Outlined.EmojiNature),
        EmojiCategoryTab(3, Icons.Outlined.EmojiFoodBeverage),
        EmojiCategoryTab(4, Icons.Outlined.DirectionsCar),
        EmojiCategoryTab(5, Icons.Outlined.EmojiEvents),
        EmojiCategoryTab(6, Icons.Outlined.EmojiObjects),
        EmojiCategoryTab(7, Icons.Outlined.EmojiSymbols),
        EmojiCategoryTab(8, Icons.Outlined.Flag),
    )

/**
 * Native Jetpack Compose Apple Color Emoji Picker mirroring `#emojiPicker` in `index.html`:
 * - Rises smoothly from bottom (`emojiKbUp` 160ms).
 * - 300.dp height, rounded search bar, 8-column grid with 40.dp AppleColorEmoji cells.
 * - Category tabs (Recent + 9 Unicode groups) and grapheme-aware Backspace button.
 */
@Composable
fun ChatEmojiPickerPanel(
    visible: Boolean,
    palette: ChatPalette,
    emojiFont: FontFamily?,
    isEnglish: Boolean,
    onSelectEmoji: (String) -> Unit,
    onBackspace: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val catalog by produceState<List<ChatEmojiEntry>>(initialValue = emptyList(), key1 = visible) {
        if (visible && value.isEmpty()) {
            value = ChatEmojiCatalogCache.load(context)
        }
    }
    var recents by remember(visible) { mutableStateOf(ChatEmojiCatalogCache.getRecents(context)) }
    var selectedCategory by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }

    val displayedEmojis =
        remember(catalog, recents, selectedCategory, searchQuery) {
            val q = searchQuery.trim().lowercase()
            when {
                q.isNotEmpty() -> catalog.filter { it.searchIndex.contains(q) }.map { it.emoji }.distinct()
                selectedCategory == -1 -> recents.distinct()
                else -> catalog.filter { it.groupId == selectedCategory }.map { it.emoji }.distinct()
            }
        }

    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(tween(160)) { it / 2 } + fadeIn(tween(140)),
        exit = slideOutVertically(tween(130)) { it / 2 } + fadeOut(tween(110)),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(300.dp)
                    .background(if (palette.isLiquidGlass) palette.headerBackground else palette.surface),
        ) {
            HorizontalDivider(color = palette.divider)

            // Search row
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .height(36.dp)
                            .clip(CircleShape)
                            .background(palette.surface2)
                            .border(1.dp, palette.divider, CircleShape)
                            .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = null,
                        tint = palette.textSecondary,
                        modifier = Modifier.size(16.dp),
                    )
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        singleLine = true,
                        textStyle = TextStyle(color = palette.textPrimary, fontSize = 13.sp),
                        cursorBrush = SolidColor(palette.accent),
                        modifier = Modifier.weight(1f),
                        decorationBox = { inner ->
                            if (searchQuery.isEmpty()) {
                                Text(
                                    text = if (isEnglish) "Search emoji..." else "ابحث عن إيموجي...",
                                    color = palette.textSecondary,
                                    fontSize = 13.sp,
                                )
                            }
                            inner()
                        },
                    )
                    if (searchQuery.isNotEmpty()) {
                        Box(
                            modifier =
                                Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .clickable { searchQuery = "" },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = null,
                                tint = palette.textSecondary,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                }
            }

            // 8-column Emoji Grid
            LazyVerticalGrid(
                columns = GridCells.Fixed(8),
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                items(
                    items = displayedEmojis,
                    key = { "${selectedCategory}_$it" },
                    contentType = { "emoji_cell" },
                ) { emoji ->
                    val styled = remember(emoji, emojiFont) { AppEmojiFont.styleEmojis(emoji, emojiFont) }
                    Box(
                        modifier =
                            Modifier
                                .height(40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    recents = ChatEmojiCatalogCache.recordRecent(context, emoji)
                                    onSelectEmoji(emoji)
                                },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = styled,
                            fontSize = 24.sp,
                            lineHeight = 26.sp,
                        )
                    }
                }
            }

            HorizontalDivider(color = palette.divider)

            // Bottom Category Tabs + Backspace
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                        .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                EMOJI_CATEGORY_TABS.forEach { tab ->
                    val isSelected = searchQuery.isBlank() && selectedCategory == tab.id
                    Box(
                        modifier =
                            Modifier
                                .weight(1f)
                                .height(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isSelected) palette.accent.copy(alpha = 0.16f) else Color.Transparent)
                                .clickable {
                                    searchQuery = ""
                                    selectedCategory = tab.id
                                },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = null,
                            tint = if (isSelected) palette.accent else palette.textSecondary,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
                Box(
                    modifier =
                        Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onBackspace),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.Backspace,
                        contentDescription = if (isEnglish) "Delete" else "حذف",
                        tint = palette.textSecondary,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }
        }
    }
}
