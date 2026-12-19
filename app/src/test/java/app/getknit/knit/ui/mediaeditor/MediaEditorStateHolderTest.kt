package app.getknit.knit.ui.mediaeditor

import app.getknit.knit.data.ImageQualityPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaEditorStateHolderTest {
    private fun sampleInputs(count: Int = 3): List<MediaEditorInput> =
        (1..count).map { idx ->
            MediaEditorInput(
                token = "tok_$idx",
                uri = null,
                inMemoryBytes = byteArrayOf(1, 2, 3),
                displayName = "photo_$idx.jpg",
                sizeBytes = 1_000_000L * idx,
                mime = "image/jpeg",
            )
        }

    @Test
    fun `smart hd button enables all on first tap then toggles individual photo on subsequent taps`() {
        val holder = MediaEditorStateHolder(lowQualitySettingEnabled = true)
        holder.loadItems(sampleInputs(3))

        // Initially none are HD -> effective preset follows low-quality setting (65%)
        assertFalse(holder.uiState.value.anyHdEnabled)
        assertEquals(ImageQualityPreset.LOW_QUALITY, holder.uiState.value.items[0].effectiveQualityPreset(true))

        // First tap on HD -> enables HD for ALL 3 photos in batch
        holder.onHdButtonClicked()
        assertTrue(holder.uiState.value.allHdEnabled)
        assertEquals(ImageQualityPreset.HD, holder.uiState.value.items[0].effectiveQualityPreset(true))
        assertEquals(ImageQualityPreset.HD, holder.uiState.value.items[1].effectiveQualityPreset(true))
        assertEquals(ImageQualityPreset.HD, holder.uiState.value.items[2].effectiveQualityPreset(true))

        // Switch to photo #2 and tap HD -> turns OFF HD for photo #2 ONLY
        holder.selectItem(1)
        holder.onHdButtonClicked()
        assertTrue(holder.uiState.value.items[0].isHd)
        assertFalse(holder.uiState.value.items[1].isHd)
        assertTrue(holder.uiState.value.items[2].isHd)

        // Tap HD again on photo #2 -> turns HD back ON for photo #2
        holder.onHdButtonClicked()
        assertTrue(holder.uiState.value.allHdEnabled)

        // Long-press toggles entire batch OFF
        holder.onHdButtonLongPressed()
        assertFalse(holder.uiState.value.anyHdEnabled)
    }

    @Test
    fun `emoji and text overlays both support two-finger scale rotate and drag with clamping`() {
        val holder = MediaEditorStateHolder()
        holder.loadItems(sampleInputs(1))

        val emojiId = holder.addEmojiOverlay("🔥")
        val textId = holder.addTextOverlay("Wavon")
        assertNotNull(emojiId)
        assertNotNull(textId)

        holder.transformOverlay(emojiId!!, dx = 0.2f, dy = -0.15f, scaleFactor = 2.0f, rotationDeltaDeg = 30f)
        holder.transformOverlay(textId!!, dx = -0.1f, dy = 0.25f, scaleFactor = 0.5f, rotationDeltaDeg = -45f)

        val overlays = holder.uiState.value.activeItem!!.overlays
        val emoji = overlays.first { it.id == emojiId }
        val text = overlays.first { it.id == textId }

        assertEquals(0.7f, emoji.x, 0.001f)
        assertEquals(0.35f, emoji.y, 0.001f)
        assertEquals(2.0f, emoji.scale, 0.001f)
        assertEquals(30f, emoji.rotationDeg, 0.001f)

        assertEquals(0.4f, text.x, 0.001f)
        assertEquals(0.75f, text.y, 0.001f)
        assertEquals(0.5f, text.scale, 0.001f)
        assertEquals(-45f, text.rotationDeg, 0.001f)

        // Clamp upper scale bound
        holder.transformOverlay(emojiId, dx = 0f, dy = 0f, scaleFactor = 10f, rotationDeltaDeg = 0f)
        assertEquals(EditorOverlay.MAX_SCALE, holder.uiState.value.activeItem!!.overlays.first { it.id == emojiId }.scale, 0.001f)
    }

    @Test
    fun `crop clamping rotation draw undo and per-photo viewOnce work cleanly`() {
        val holder = MediaEditorStateHolder()
        holder.loadItems(sampleInputs(2))

        assertFalse(holder.uiState.value.activeItem!!.hasVisualEdits)

        holder.rotateActive90()
        assertEquals(90, holder.uiState.value.activeItem!!.normalizedRotationDeg)
        assertTrue(holder.uiState.value.activeItem!!.hasVisualEdits)

        holder.updateCrop(CropRect(left = -0.5f, top = 0.2f, right = 1.5f, bottom = 0.8f))
        val crop = holder.uiState.value.activeItem!!.crop
        assertEquals(0f, crop.left, 0.001f)
        assertEquals(1f, crop.right, 0.001f)

        holder.startStroke(NormalizedPoint(0.1f, 0.1f))
        holder.appendStrokePoint(NormalizedPoint(0.5f, 0.5f))
        assertEquals(1, holder.uiState.value.activeItem!!.strokes.size)
        holder.undoLastStroke()
        assertEquals(0, holder.uiState.value.activeItem!!.strokes.size)

        holder.toggleViewOnceForActive()
        assertTrue(holder.uiState.value.items[0].viewOnce)
        assertFalse(holder.uiState.value.items[1].viewOnce)

        val removed = holder.removeItem(0)
        assertEquals("tok_1", removed)
        assertEquals(1, holder.uiState.value.items.size)
        assertEquals("tok_2", holder.uiState.value.activeItem!!.token)
    }
}
