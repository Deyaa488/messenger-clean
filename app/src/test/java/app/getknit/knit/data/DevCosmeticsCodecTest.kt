package app.getknit.knit.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DevCosmeticsCodecTest {
    @Test
    fun roundTrip_allCustomFields_andCleanBioPreservedForRecipients() {
        val cosmetics =
            DevCosmetics(
                badge = true,
                glowPrimary = "#00E5FF",
                glowSecondary = "#FFD700",
                glowSpeed = 3,
                title = "Lead Architect",
                particles = true,
                frame = "royal_gold",
                profileEffect = "gold_burst",
                holdGradient = "cyber_rgb",
            )
        val wire = DevCosmeticsCodec.attachToText("Hello mesh!", cosmetics)
        assertTrue("Wire text must carry invisible FX marker", wire.contains("\u2063FX:"))
        assertTrue("Wire text must preserve user's visible bio", wire.endsWith("Hello mesh!"))

        val decoded = DevCosmeticsCodec.decode(wire)
        assertEquals("Hello mesh!", decoded.cleanText)
        assertNotNull(decoded.cosmetics)
        assertEquals(cosmetics, decoded.cosmetics)
    }

    @Test
    fun plainBioWithoutCosmetics_returnsNullCosmeticsAndOriginalText() {
        val decoded = DevCosmeticsCodec.decode("Available now")
        assertNull(decoded.cosmetics)
        assertEquals("Available now", decoded.cleanText)
    }

    @Test
    fun invalidFrameOrEffect_fallsBackSafelyToNone() {
        val decoded = DevCosmeticsCodec.decode("\u2063FX:b=1|fr=hacked|pe=evil|pt=0\u2063Hi")
        assertEquals("Hi", decoded.cleanText)
        val fx = decoded.cosmetics!!
        assertTrue(fx.badge)
        assertEquals("none", fx.frame)
        assertEquals("none", fx.profileEffect)
        assertFalse(fx.particles)
    }
}
