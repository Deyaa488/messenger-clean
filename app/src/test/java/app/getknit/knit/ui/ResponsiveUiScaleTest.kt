package app.getknit.knit.ui

import app.getknit.knit.ui.custom.clampWebViewTextZoom
import app.getknit.knit.ui.theme.clampFontScale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ResponsiveUiScaleTest {
    @Test
    fun composeFontScale_isClampedBetweenMinAndMax() {
        assertEquals(0.85f, clampFontScale(0.5f), 0.0001f)
        assertEquals(0.85f, clampFontScale(0.85f), 0.0001f)
        assertEquals(1.0f, clampFontScale(1.0f), 0.0001f)
        assertEquals(1.15f, clampFontScale(1.15f), 0.0001f)
        assertEquals(1.15f, clampFontScale(1.5f), 0.0001f)
        assertEquals(1.15f, clampFontScale(2.0f), 0.0001f)
    }

    @Test
    fun webViewTextZoom_isClampedBetweenMinAndMax() {
        assertEquals(85, clampWebViewTextZoom(60))
        assertEquals(85, clampWebViewTextZoom(85))
        assertEquals(100, clampWebViewTextZoom(100))
        assertEquals(115, clampWebViewTextZoom(115))
        assertEquals(115, clampWebViewTextZoom(160))
        assertEquals(115, clampWebViewTextZoom(200))
    }

    @Test
    fun webUiCss_clampsNormalUiAndPreservesTinyTextSystem() {
        val candidates =
            listOf(
                File("src/main/assets/web/index.html"),
                File("app/src/main/assets/web/index.html"),
            )
        val html = candidates.firstOrNull { it.exists() }?.readText(Charsets.UTF_8)
        assertTrue("index.html asset must exist", html != null)
        val content = html!!
        assertTrue(
            "Normal message bubbles must exclude tiny-text from clamp override",
            content.contains(".msg-bubble:not(:has(.tiny-text))"),
        )
        assertTrue(
            "Composer input must exclude tiny-mode from clamp override",
            content.contains(".composer-input:not(.tiny-mode)"),
        )
        assertTrue(
            "Tiny text base rule must remain intact",
            content.contains(".tiny-text[data-tiny-k]"),
        )
    }

    @Test
    fun messageBubble_usesStandardWordWrap_andNeverShrinksInsideMsgContainer() {
        val candidates =
            listOf(
                File("src/main/assets/web/index.html"),
                File("app/src/main/assets/web/index.html"),
            )
        val content = candidates.first { it.exists() }.readText(Charsets.UTF_8)
        val bubbleRule =
            content.substringAfter(".msg-bubble:not(:has(.tiny-text)) {").substringBefore("}")
        assertTrue("Bubble must use max-width: 100% relative to .msg", bubbleRule.contains("max-width: 100%;"))
        assertTrue("Bubble must use word-break: normal", bubbleRule.contains("word-break: normal;"))
        assertTrue("Bubble must use overflow-wrap: break-word", bubbleRule.contains("overflow-wrap: break-word;"))
    }
}
