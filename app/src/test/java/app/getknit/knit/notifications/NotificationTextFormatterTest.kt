package app.getknit.knit.notifications

import app.getknit.knit.data.DevBubbleColorCodec
import app.getknit.knit.data.DevCosmetics
import app.getknit.knit.data.DevCosmeticsCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class NotificationTextFormatterTest {
    @Test
    fun normalMessageUnchanged() {
        assertEquals("Hello world", NotificationTextFormatter.formatForNotification("Hello world"))
    }

    @Test
    fun coloredBubbleShowsCleanActualTextWithoutMarkupOrPrefix() {
        val wire = DevBubbleColorCodec.encode("#E11D48", "Dinner at 8?")
        val formatted = NotificationTextFormatter.formatForNotification(wire, isEnglish = true)
        assertEquals("Dinner at 8?", formatted)
        assertFalse(formatted.contains("BG:"))
        assertFalse(formatted.contains("#E11D48"))
    }

    @Test
    fun animatedFxAndCosmeticsShowCleanActualText() {
        val colored = DevBubbleColorCodec.encode("FX:stars_burst", "Happy birthday!")
        val wire = DevCosmeticsCodec.attachToText(colored, DevCosmetics(badge = true, frame = "neon_blue"))
        val formatted = NotificationTextFormatter.formatForNotification(wire, isEnglish = true)
        assertEquals("Happy birthday!", formatted)
        assertFalse(formatted.contains("FX:"))
        assertFalse(formatted.contains("BG:"))
    }

    @Test
    fun nestedTinyAndQuotedReactionStripInternalTags() {
        val nested = "\u2063TINY:60\u2063\u2063BG:#0A84FF\u2063Secret note"
        assertEquals("Secret note", NotificationTextFormatter.formatForNotification(nested))

        val quotedReaction = "Reacted 👍 to \"\u2063BG:FX:grad_sunset\u2063Great job\""
        assertEquals("Reacted 👍 to \"Great job\"", NotificationTextFormatter.formatForNotification(quotedReaction))
    }
}
