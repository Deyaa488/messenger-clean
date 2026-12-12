package app.getknit.knit.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DevBubbleColorCodecTest {
    @Test
    fun secretCode_matchesExactCodeWithOrWithoutSpaces_andRejectsWrongCodes() {
        assertTrue(DevBubbleColorCodec.isValidSecretCode("92526 09741 41062 87605 70601 51173"))
        assertTrue(DevBubbleColorCodec.isValidSecretCode("925260974141062876057060151173"))
        assertFalse(DevBubbleColorCodec.isValidSecretCode("92526 09741 41062 87605 70601 51174"))
        assertFalse(DevBubbleColorCodec.isValidSecretCode(""))
    }

    @Test
    fun bubbleColorWireCodec_roundTripsForAnyRecipient_andLeavesNormalTextUntouched() {
        val wire = DevBubbleColorCodec.encode("#ec4899", "slm cv hamdo lah")
        val decoded = DevBubbleColorCodec.decode(wire)
        assertEquals("#EC4899", decoded.bubbleColor)
        assertEquals("slm cv hamdo lah", decoded.text)

        val plain = DevBubbleColorCodec.decode("hello world")
        assertNull(plain.bubbleColor)
        assertEquals("hello world", plain.text)

        val invalid = DevBubbleColorCodec.encode("red;drop", "safe text")
        assertEquals("safe text", invalid)
    }
}
