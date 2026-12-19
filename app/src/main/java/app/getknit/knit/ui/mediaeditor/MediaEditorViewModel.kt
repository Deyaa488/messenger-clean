package app.getknit.knit.ui.mediaeditor

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicLong

/**
 * Pure Kotlin UDF state holder for the native Jetpack Compose Media Editor.
 *
 * Manages multi-photo batches, crop, 90-degree rotation, freehand drawing + undo,
 * multi-touch transformable emoji & text overlays (drag + two-finger pinch scale & rotate),
 * per-photo View Once, and smart batch-first + per-photo override HD selection.
 */
class MediaEditorStateHolder(
    lowQualitySettingEnabled: Boolean = false,
) {
    private val nextId = AtomicLong(1L)

    private val _uiState =
        MutableStateFlow(
            MediaEditorUiState(lowQualitySettingEnabled = lowQualitySettingEnabled),
        )
    val uiState: StateFlow<MediaEditorUiState> = _uiState.asStateFlow()

    fun setLowQualitySettingEnabled(enabled: Boolean) {
        _uiState.update { it.copy(lowQualitySettingEnabled = enabled) }
    }

    fun loadItems(inputs: List<MediaEditorInput>) {
        val mapped =
            inputs.map { input ->
                MediaEditItem(
                    token = input.token,
                    uri = input.uri,
                    inMemoryBytes = input.inMemoryBytes,
                    displayName = input.displayName,
                    sizeBytes = input.sizeBytes,
                    mime = input.mime,
                )
            }
        _uiState.update {
            it.copy(
                items = mapped,
                activeIndex = 0,
                activeTool = EditorTool.NONE,
                selectedOverlayId = null,
                isSending = false,
            )
        }
    }

    fun selectItem(index: Int) {
        _uiState.update { state ->
            if (index !in state.items.indices) return@update state
            state.copy(
                activeIndex = index,
                selectedOverlayId = null,
            )
        }
    }

    /** Removes item at [index] and returns its staged token (or null if out of bounds). */
    fun removeItem(index: Int): String? {
        var removedToken: String? = null
        _uiState.update { state ->
            if (index !in state.items.indices) return@update state
            removedToken = state.items[index].token
            val nextList = state.items.toMutableList().apply { removeAt(index) }
            val nextIndex =
                when {
                    nextList.isEmpty() -> 0
                    state.activeIndex >= nextList.size -> nextList.lastIndex
                    index < state.activeIndex -> (state.activeIndex - 1).coerceAtLeast(0)
                    else -> state.activeIndex
                }
            state.copy(
                items = nextList,
                activeIndex = nextIndex,
                selectedOverlayId = null,
            )
        }
        return removedToken
    }

    fun selectTool(tool: EditorTool) {
        _uiState.update { state ->
            val toggled = if (state.activeTool == tool) EditorTool.NONE else tool
            state.copy(
                activeTool = toggled,
                selectedOverlayId = if (toggled == EditorTool.DRAW || toggled == EditorTool.CROP) null else state.selectedOverlayId,
            )
        }
    }

    fun rotateActive90() {
        updateActiveItem { item ->
            item.copy(rotationSteps = (item.rotationSteps + 1) % 4)
        }
    }

    fun updateCrop(crop: CropRect) {
        updateActiveItem { item ->
            item.copy(crop = crop.clamped())
        }
    }

    fun resetCrop() {
        updateActiveItem { item ->
            item.copy(crop = CropRect())
        }
    }

    fun setDrawColor(colorArgb: Int) {
        _uiState.update { it.copy(drawColorArgb = colorArgb) }
    }

    fun startStroke(point: NormalizedPoint) {
        val state = _uiState.value
        val clamped = NormalizedPoint(point.x.coerceIn(0f, 1f), point.y.coerceIn(0f, 1f))
        val stroke =
            DrawStroke(
                id = nextId.getAndIncrement(),
                colorArgb = state.drawColorArgb,
                points = listOf(clamped),
            )
        updateActiveItem { item ->
            item.copy(strokes = item.strokes + stroke)
        }
    }

    fun appendStrokePoint(point: NormalizedPoint) {
        val clamped = NormalizedPoint(point.x.coerceIn(0f, 1f), point.y.coerceIn(0f, 1f))
        updateActiveItem { item ->
            val last = item.strokes.lastOrNull() ?: return@updateActiveItem item
            val updated = last.copy(points = last.points + clamped)
            item.copy(strokes = item.strokes.dropLast(1) + updated)
        }
    }

    fun undoLastStroke() {
        updateActiveItem { item ->
            if (item.strokes.isEmpty()) item else item.copy(strokes = item.strokes.dropLast(1))
        }
    }

    fun setTextColor(colorArgb: Int) {
        _uiState.update { it.copy(textColorArgb = colorArgb) }
    }

    fun addTextOverlay(rawText: String): Long? {
        val clean = rawText.trim().take(MediaEditorPalette.MAX_TEXT_LENGTH)
        if (clean.isEmpty()) return null
        val id = nextId.getAndIncrement()
        val color = _uiState.value.textColorArgb
        val overlay =
            EditorOverlay.TextOverlay(
                id = id,
                text = clean,
                colorArgb = color,
                x = 0.5f,
                y = 0.5f,
                scale = 1f,
                rotationDeg = 0f,
            )
        updateActiveItem(selectOverlayId = id) { item ->
            item.copy(overlays = item.overlays + overlay)
        }
        return id
    }

    fun addEmojiOverlay(emoji: String): Long? {
        val clean = emoji.trim()
        if (clean.isEmpty()) return null
        val id = nextId.getAndIncrement()
        val overlay =
            EditorOverlay.EmojiOverlay(
                id = id,
                emoji = clean,
                x = 0.5f,
                y = 0.5f,
                scale = 1f,
                rotationDeg = 0f,
            )
        updateActiveItem(selectOverlayId = id) { item ->
            item.copy(overlays = item.overlays + overlay)
        }
        return id
    }

    fun selectOverlay(overlayId: Long?) {
        _uiState.update { it.copy(selectedOverlayId = overlayId) }
    }

    /**
     * Applies normalized translation ([dx], [dy]), pinch [scaleFactor], and two-finger [rotationDeltaDeg]
     * to the overlay identified by [overlayId]. Works identically for both Emoji and Text overlays.
     */
    fun transformOverlay(
        overlayId: Long,
        dx: Float,
        dy: Float,
        scaleFactor: Float,
        rotationDeltaDeg: Float,
    ) {
        updateActiveItem(selectOverlayId = overlayId) { item ->
            val idx = item.overlays.indexOfFirst { it.id == overlayId }
            if (idx < 0) return@updateActiveItem item
            val target = item.overlays[idx]
            val nextX = (target.x + dx).coerceIn(0.03f, 0.97f)
            val nextY = (target.y + dy).coerceIn(0.03f, 0.97f)
            val nextScale =
                (target.scale * scaleFactor).coerceIn(EditorOverlay.MIN_SCALE, EditorOverlay.MAX_SCALE)
            val nextRot = (target.rotationDeg + rotationDeltaDeg) % 360f
            val updated = target.withTransform(x = nextX, y = nextY, scale = nextScale, rotationDeg = nextRot)
            val mutable = item.overlays.toMutableList()
            mutable[idx] = updated
            item.copy(overlays = mutable)
        }
    }

    /** Deletes the currently selected overlay, or falls back to removing the most recently added overlay. */
    fun deleteSelectedOrLastOverlay() {
        val selectedId = _uiState.value.selectedOverlayId
        updateActiveItem(clearSelectedOverlay = true) { item ->
            if (item.overlays.isEmpty()) return@updateActiveItem item
            val nextOverlays =
                if (selectedId != null && item.overlays.any { it.id == selectedId }) {
                    item.overlays.filterNot { it.id == selectedId }
                } else {
                    item.overlays.dropLast(1)
                }
            item.copy(overlays = nextOverlays)
        }
    }

    fun toggleViewOnceForActive() {
        updateActiveItem { item ->
            item.copy(viewOnce = !item.viewOnce)
        }
    }

    /**
     * Smart HD button behavior:
     * - When NO photo in the batch currently has HD enabled, tapping HD enables HD for ALL photos in the batch.
     * - Once HD is active on the batch, tapping HD on a specific photo toggles HD for THAT photo only
     *   (so you can turn HD off for one photo while keeping HD on for the rest, or turn it back on).
     */
    fun onHdButtonClicked() {
        _uiState.update { state ->
            if (state.items.isEmpty()) return@update state
            val anyHd = state.items.any { it.isHd }
            val updatedItems =
                if (!anyHd) {
                    state.items.map { it.copy(isHd = true) }
                } else {
                    state.items.mapIndexed { idx, item ->
                        if (idx == state.activeIndex) item.copy(isHd = !item.isHd) else item
                    }
                }
            state.copy(items = updatedItems)
        }
    }

    /** Long-pressing HD toggles HD on/off for the entire batch at once. */
    fun onHdButtonLongPressed() {
        _uiState.update { state ->
            if (state.items.isEmpty()) return@update state
            val targetHd = !state.allHdEnabled
            state.copy(items = state.items.map { it.copy(isHd = targetHd) })
        }
    }

    fun setSending(sending: Boolean) {
        _uiState.update { it.copy(isSending = sending) }
    }

    private fun updateActiveItem(
        selectOverlayId: Long? = null,
        clearSelectedOverlay: Boolean = false,
        transform: (MediaEditItem) -> MediaEditItem,
    ) {
        _uiState.update { state ->
            val idx = state.activeIndex
            if (idx !in state.items.indices) return@update state
            val updatedList = state.items.toMutableList()
            updatedList[idx] = transform(updatedList[idx])
            state.copy(
                items = updatedList,
                selectedOverlayId =
                    when {
                        clearSelectedOverlay -> null
                        selectOverlayId != null -> selectOverlayId
                        else -> state.selectedOverlayId
                    },
            )
        }
    }
}
