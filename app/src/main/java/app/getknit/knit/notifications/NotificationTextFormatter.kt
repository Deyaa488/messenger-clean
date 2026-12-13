package app.getknit.knit.notifications

import app.getknit.knit.data.CommunityModerationCodec
import app.getknit.knit.data.DeleteForEveryoneCodec
import app.getknit.knit.data.DevBubbleColorCodec
import app.getknit.knit.data.DevCosmeticsCodec
import app.getknit.knit.data.VIEW_ONCE_MARKER

/**
 * Sanitizes incoming message bodies before posting them to Android system notifications.
 *
 * Guarantees that NO raw protocol/cosmetic markup (`FX:...`, `\u2063BG:...`, `\u2063TINY:...`,
 * `\u2063VIEWONCE\u2063`) EVER leaks into the notification shade or lockscreen, while providing a
 * clean visual hint when a message carries a custom color or special effect.
 */
object NotificationTextFormatter {
    private val TINY_PREFIX_REGEX = Regex("^\\u2063TINY:(?:\\d+:?)?\\u2063?")

    /**
     * Returns `true` for invisible protocol control frames (`READ`, `DEL`, `MOD`) that must NEVER
     * post a user-facing notification.
     */
    fun isControlMessage(rawBody: String): Boolean {
        val t = rawBody.trim()
        return t.contains("\u2063READ\u2063") ||
            DeleteForEveryoneCodec.isDeleteControl(t) ||
            CommunityModerationCodec.isModControl(t)
    }

    fun formatForNotification(
        rawBody: String,
        isEnglish: Boolean = false,
    ): String {
        if (rawBody.contains(VIEW_ONCE_MARKER)) {
            return if (isEnglish) "📷 View-once photo" else "📷 صورة للعرض لمرة واحدة"
        }
        val fxDecoded = DevCosmeticsCodec.decode(rawBody)
        val afterFx = DevCosmeticsCodec.strip(fxDecoded.cleanText)
        val colorDecoded = DevBubbleColorCodec.decode(afterFx)
        val cleanText = TINY_PREFIX_REGEX.replace(colorDecoded.text, "").trim()

        val token = colorDecoded.bubbleColor
        return when {
            token == "FX:stars_burst" ->
                if (cleanText.isNotEmpty()) "✨ $cleanText" else if (isEnglish) "✨ Special effect message" else "✨ رسالة بتأثير خاص"
            token != null ->
                if (cleanText.isNotEmpty()) "🎨 $cleanText" else if (isEnglish) "🎨 Styled message" else "🎨 رسالة منسّقة"
            else -> cleanText
        }
    }
}
