package app.getknit.knit.notifications

import app.getknit.knit.data.CommunityModerationCodec
import app.getknit.knit.data.DeleteForEveryoneCodec
import app.getknit.knit.data.DevBubbleColorCodec
import app.getknit.knit.data.DevCosmeticsCodec
import app.getknit.knit.data.VIEW_ONCE_MARKER
import app.getknit.knit.update.UpdateAnnouncementCodec

/**
 * Sanitizes incoming message bodies before posting them to Android system notifications.
 *
 * Guarantees that NO raw protocol/cosmetic markup (`FX:...`, `\u2063BG:...`, `\u2063TINY:...`,
 * `\u2063VIEWONCE\u2063`) EVER leaks into the notification shade or lockscreen, while providing a
 * clean visual hint when a message carries a custom color or special effect.
 */
object NotificationTextFormatter {
    private val TINY_TAG_REGEX = Regex("\\u2063TINY(?::\\d+:?)?\\u2063?")

    /**
     * Returns `true` for invisible protocol control frames (`READ`, `DEL`, `MOD`) that must NEVER
     * post a user-facing notification.
     */
    fun isControlMessage(rawBody: String): Boolean {
        val t = rawBody.trim()
        return t.contains("\u2063READ\u2063") ||
            DeleteForEveryoneCodec.isDeleteControl(t) ||
            CommunityModerationCodec.isModControl(t) ||
            UpdateAnnouncementCodec.isUpdateControl(t)
    }

    /**
     * Strips all internal formatting/cosmetic metadata (`FX:...`, `BG:...`, `TINY:...`) regardless
     * of order or nesting (including inside quoted reaction previews) so notifications always show
     * the clean, actual message text without leaking markup or injecting synthetic prefixes.
     */
    fun formatForNotification(
        rawBody: String,
        isEnglish: Boolean = false,
    ): String {
        if (rawBody.contains(VIEW_ONCE_MARKER)) {
            return if (isEnglish) "📷 View-once photo" else "📷 صورة للعرض لمرة واحدة"
        }
        val afterFx = DevCosmeticsCodec.strip(DevCosmeticsCodec.decode(rawBody).cleanText)
        val afterBg = DevBubbleColorCodec.strip(DevBubbleColorCodec.decode(afterFx).text)
        val afterTiny = TINY_TAG_REGEX.replace(afterBg, "")
        // Second pass handles any inverted nesting order (e.g. TINY before BG/FX)
        return DevBubbleColorCodec.strip(DevCosmeticsCodec.strip(afterTiny)).replace("\u2063", "").trim()
    }
}
