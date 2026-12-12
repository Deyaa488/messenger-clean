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

    @Test
    fun attachToProfileStatus_survivesTextLimitsCleanReceived_andNeverLeaksRawFx() {
        val cosmetics =
            DevCosmetics(
                badge = true,
                glowPrimary = "#FF0000",
                glowSecondary = "#0000FF",
                glowSpeed = 1,
                frame = "royal_gold",
                profileEffect = "aurora_wave",
            )
        val wire = DevCosmeticsCodec.attachToProfileStatus("Haaahhaaaa", cosmetics, app.getknit.knit.TextLimits.STATUS)
        assertTrue(wire.length <= app.getknit.knit.TextLimits.STATUS)

        val received = app.getknit.knit.TextLimits.cleanReceived(wire, app.getknit.knit.TextLimits.STATUS)
        val decoded = DevCosmeticsCodec.decode(received)
        assertEquals("Haaahhaaaa", decoded.cleanText)
        assertFalse(decoded.cleanText.contains("FX:"))
        assertNotNull(decoded.cosmetics)
        assertEquals("royal_gold", decoded.cosmetics?.frame)
        assertEquals("aurora_wave", decoded.cosmetics?.profileEffect)
    }

    @Test
    fun formatPeerRenamedNotice_usesProperArabicBidiIsolationAndEnglish() {
        val ar = DevCosmeticsCodec.formatPeerRenamedNotice("Deyaa", "Developer", isEnglish = false)
        assertTrue(ar.contains("قام"))
        assertTrue(ar.contains("\u2068Deyaa\u2069"))
        assertTrue(ar.contains("\u2068Developer\u2069"))
        assertTrue(ar.contains("بتغيير اسمه إلى"))

        val en = DevCosmeticsCodec.formatPeerRenamedNotice("Deyaa", "Developer", isEnglish = true)
        assertEquals("ℹ️ Deyaa changed their name to Developer", en)
    }
}
