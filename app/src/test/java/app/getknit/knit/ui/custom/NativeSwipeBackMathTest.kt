package app.getknit.knit.ui.custom

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NativeSwipeBackMathTest {

    @Test
    fun leadingEdgeDetectsLeftInLtrAndRightInRtl() {
        assertTrue(NativeSwipeBackMath.isInLeadingEdge(x = 20f, width = 1080f, edgeZonePx = 120f, isRtl = false))
        assertFalse(NativeSwipeBackMath.isInLeadingEdge(x = 200f, width = 1080f, edgeZonePx = 120f, isRtl = false))
        assertTrue(NativeSwipeBackMath.isInLeadingEdge(x = 1040f, width = 1080f, edgeZonePx = 120f, isRtl = true))
        assertFalse(NativeSwipeBackMath.isInLeadingEdge(x = 800f, width = 1080f, edgeZonePx = 120f, isRtl = true))
    }

    @Test
    fun clampTranslationPreventsOvershootAndWrongDirection() {
        assertEquals(0f, NativeSwipeBackMath.clampTranslation(-40f, 1000f, isRtl = false), 0.001f)
        assertEquals(320f, NativeSwipeBackMath.clampTranslation(320f, 1000f, isRtl = false), 0.001f)
        assertEquals(1000f, NativeSwipeBackMath.clampTranslation(1400f, 1000f, isRtl = false), 0.001f)

        assertEquals(0f, NativeSwipeBackMath.clampTranslation(40f, 1000f, isRtl = true), 0.001f)
        assertEquals(-320f, NativeSwipeBackMath.clampTranslation(-320f, 1000f, isRtl = true), 0.001f)
        assertEquals(-1000f, NativeSwipeBackMath.clampTranslation(-1400f, 1000f, isRtl = true), 0.001f)
    }

    @Test
    fun shouldCommitRespectsProgressThresholdAndDirectionalVelocity() {
        assertTrue(NativeSwipeBackMath.shouldCommit(0.35f, 0f, 1500f, isRtl = false))
        assertFalse(NativeSwipeBackMath.shouldCommit(0.15f, 300f, 1500f, isRtl = false))
        assertTrue(NativeSwipeBackMath.shouldCommit(0.12f, 1800f, 1500f, isRtl = false))

        assertTrue(NativeSwipeBackMath.shouldCommit(0.35f, 0f, 1500f, isRtl = true))
        assertFalse(NativeSwipeBackMath.shouldCommit(0.15f, 1800f, 1500f, isRtl = true))
        assertTrue(NativeSwipeBackMath.shouldCommit(0.12f, -1800f, 1500f, isRtl = true))
    }
}
