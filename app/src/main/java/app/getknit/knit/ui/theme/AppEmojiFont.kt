package app.getknit.knit.ui.theme

import android.content.Context
import android.graphics.Typeface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation

/**
 * Loads the bundled `assets/web/fonts/AppleColorEmoji.ttf` once and applies it strictly to
 * Unicode emoji runs so Arabic/Latin text keeps the crisp system typeface while all emojis
 * across native Jetpack Compose screens match the Apple Color Emoji font used inside chat.
 */
object AppEmojiFont {
    private const val ASSET_PATH = "web/fonts/AppleColorEmoji.ttf"

    @Volatile
    private var loaded: Boolean = false

    @Volatile
    private var cachedTypeface: Typeface? = null

    @Volatile
    private var cachedFontFamily: FontFamily? = null

    fun getTypeface(context: Context): Typeface? {
        if (loaded) return cachedTypeface
        synchronized(this) {
            if (loaded) return cachedTypeface
            val tf =
                runCatching {
                    Typeface.createFromAsset(context.applicationContext.assets, ASSET_PATH)
                }.getOrNull()
            cachedTypeface = tf
            cachedFontFamily = tf?.let { FontFamily(it) }
            loaded = true
            return cachedTypeface
        }
    }

    fun getFontFamily(context: Context): FontFamily? {
        if (!loaded) getTypeface(context)
        return cachedFontFamily
    }

    fun isEmojiCodePoint(cp: Int): Boolean =
        (cp in 0x1F300..0x1FAFF) || // Misc Symbols & Pictographs, Emoticons, Transport, Supplemental, Extended-A
            (cp in 0x1F000..0x1F2FF) || // Mahjong, Playing Cards, Enclosed Alphanumeric Supplement
            (cp in 0x2600..0x27BF) || // Misc Symbols & Dingbats
            (cp in 0x2300..0x23FF) || // Misc Technical (watch, hourglass, keyboard, etc.)
            (cp in 0x2B00..0x2BFF) || // Misc Symbols and Arrows
            cp == 0x203C || cp == 0x2049 ||
            cp == 0x2122 || cp == 0x2139 ||
            (cp in 0x2194..0x21AA) ||
            cp == 0x25AA || cp == 0x25AB || cp == 0x25B6 || cp == 0x25C0 ||
            (cp in 0x25FB..0x25FE) ||
            cp == 0x00A9 || cp == 0x00AE ||
            cp == 0x3030 || cp == 0x303D || cp == 0x3297 || cp == 0x3299

    private fun isEmojiJoinerOrModifier(cp: Int): Boolean =
        cp == 0x200D || // Zero-Width Joiner
            cp == 0xFE0F || // Variation Selector-16 (emoji presentation)
            cp == 0xFE0E ||
            cp == 0x20E3 || // Combining Enclosing Keycap
            (cp in 0x1F3FB..0x1F3FF) || // Skin tone modifiers
            (cp in 0xE0020..0xE007F) // Tag characters (flags)

    private fun isKeycapBase(cp: Int): Boolean =
        (cp in '0'.code..'9'.code) || cp == '#'.code || cp == '*'.code

    private fun keycapLengthAt(text: String, index: Int): Int {
        val n = text.length
        if (index >= n || !isKeycapBase(text[index].code)) return 0
        if (index + 1 < n && text[index + 1].code == 0x20E3) return 2
        if (index + 2 < n && text[index + 1].code == 0xFE0F && text[index + 2].code == 0x20E3) return 3
        return 0
    }

    fun hasPotentialEmoji(text: String): Boolean {
        var i = 0
        val n = text.length
        while (i < n) {
            if (keycapLengthAt(text, i) > 0) return true
            val c = text[i]
            if (Character.isHighSurrogate(c) || c.code >= 0x203C) {
                val cp = Character.codePointAt(text, i)
                if (isEmojiCodePoint(cp)) return true
                i += Character.charCount(cp)
            } else {
                i++
            }
        }
        return false
    }

    fun styleEmojis(
        text: String,
        emojiFont: FontFamily?,
    ): AnnotatedString {
        if (emojiFont == null || text.isEmpty() || !hasPotentialEmoji(text)) {
            return AnnotatedString(text)
        }
        return buildAnnotatedString {
            append(text)
            val span = SpanStyle(fontFamily = emojiFont)
            var i = 0
            val n = text.length
            while (i < n) {
                val kcLen = keycapLengthAt(text, i)
                if (kcLen > 0) {
                    addStyle(span, i, i + kcLen)
                    i += kcLen
                    continue
                }
                val cp = Character.codePointAt(text, i)
                val step = Character.charCount(cp)
                if (isEmojiCodePoint(cp)) {
                    val start = i
                    var end = i + step
                    while (end < n) {
                        val nextCp = Character.codePointAt(text, end)
                        val nextStep = Character.charCount(nextCp)
                        if (isEmojiCodePoint(nextCp) || isEmojiJoinerOrModifier(nextCp)) {
                            end += nextStep
                        } else {
                            break
                        }
                    }
                    addStyle(span, start, end)
                    i = end
                } else {
                    i += step
                }
            }
        }
    }
}

@Composable
fun rememberAppEmojiFontFamily(context: Context): FontFamily? =
    remember(context) { AppEmojiFont.getFontFamily(context) }

class EmojiVisualTransformation(
    private val emojiFont: FontFamily?,
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText =
        TransformedText(
            text = AppEmojiFont.styleEmojis(text.text, emojiFont),
            offsetMapping = OffsetMapping.Identity,
        )
}
