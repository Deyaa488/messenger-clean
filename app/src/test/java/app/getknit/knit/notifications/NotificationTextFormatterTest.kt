package app.getknit.knit.notifications

import app.getknit.knit.data.CommunityModerationCodec
import app.getknit.knit.data.DeleteForEveryoneCodec
import app.getknit.knit.data.DevBubbleColorCodec
import app.getknit.knit.data.DevCosmetics
import app.getknit.knit.data.DevCosmeticsCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationTextFormatterTest {
    @Test
    fun styledAndCosmeticMessage_neverLeaksRawFxOrBgCodesInNotification() {
        val fx = DevCosmetics(badge = true, frame = "royal_gold", profileEffect = "gold_burst")
        val styled = DevBubbleColorCodec.encode("FX:grad_aurora", "أهلا بك في التطبيق")
        val fullWire = DevCosmeticsCodec.attachToText(styled, fx)

        val shown = NotificationTextFormatter.formatForNotification(fullWire, isEnglish = false)
        assertFalse("Must never leak FX:", shown.contains("FX:"))
        assertFalse("Must never leak BG:", shown.contains("BG:"))
        assertEquals("🎨 أهلا بك في التطبيق", shown)
    }

    @Test
    fun starsBurstMessage_showsSparkleHintWithoutRawCodes() {
        val wire = DevBubbleColorCodec.encode("FX:stars_burst", "Happy Eid!")
        val shown = NotificationTextFormatter.formatForNotification(wire, isEnglish = true)
        assertFalse(shown.contains("FX:"))
        assertEquals("✨ Happy Eid!", shown)
    }

    @Test
    fun controlMessages_areSuppressedFromNotifications() {
        assertTrue(NotificationTextFormatter.isControlMessage("\u2063READ\u2063"))
        assertTrue(NotificationTextFormatter.isControlMessage(DeleteForEveryoneCodec.encode("msg_1")))
        assertTrue(
            NotificationTextFormatter.isControlMessage(
                CommunityModerationCodec.encode(CommunityModerationCodec.Command.Promote("peer_1")),
            ),
        )
        assertFalse(NotificationTextFormatter.isControlMessage("Hello!"))
    }
}
