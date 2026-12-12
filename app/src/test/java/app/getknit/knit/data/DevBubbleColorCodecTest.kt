package app.getknit.knit.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DevBubbleColorCodecTest {
    @Test
    fun secretCodeValidation_acceptsWithOrWithoutSpaces() {
        assertTrue(DevBubbleColorCodec.isValidSecretCode("92526 09741 41062 87605 70601 51173"))
        assertTrue(DevBubbleColorCodec.isValidSecretCode("925260974141062876057060151173"))
        assertFalse(DevBubbleColorCodec.isValidSecretCode("92526 09741 00000 87605 70601 51173"))
    }

    @Test
    fun encodeAndDecode_solidHexColor_visibleToAnyRecipient() {
        val wire = DevBubbleColorCodec.encode("#e11d48", "Hello world")
        val decoded = DevBubbleColorCodec.decode(wire)
        assertEquals("#E11D48", decoded.bubbleColor)
        assertEquals("Hello world", decoded.text)
    }

    @Test
    fun encodeAndDecode_animatedGradientAndWaveStyles_visibleToAnyRecipient() {
        for (style in DevBubbleColorCodec.ANIMATED_STYLES) {
            val wire = DevBubbleColorCodec.encode(style, "Animated message")
            val decoded = DevBubbleColorCodec.decode(wire)
            assertEquals(style, decoded.bubbleColor)
            assertEquals("Animated message", decoded.text)
        }
    }

    @Test
    fun plainMessage_decodesWithNullColor() {
        val decoded = DevBubbleColorCodec.decode("Normal text")
        assertNull(decoded.bubbleColor)
        assertEquals("Normal text", decoded.text)
    }

    @Test
    fun starsBurstToken_roundTripsCleanlyAsOptionalPerMessageEffect() {
        val wire = DevBubbleColorCodec.encode("FX:stars_burst", "Happy birthday!")
        val decoded = DevBubbleColorCodec.decode(wire)
        assertEquals("FX:stars_burst", decoded.bubbleColor)
        assertEquals("Happy birthday!", decoded.text)
    }
}
