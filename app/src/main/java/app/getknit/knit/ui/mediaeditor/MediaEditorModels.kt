package app.getknit.knit.ui.mediaeditor

import android.net.Uri
import androidx.compose.runtime.Immutable
import app.getknit.knit.data.ImageQualityPreset

enum class EditorTool {
    NONE,
    CROP,
    DRAW,
    TEXT,
    EMOJI,
}

@Immutable
data class NormalizedPoint(
    val x: Float,
    val y: Float,
)

@Immutable
data class DrawStroke(
    val id: Long,
    val colorArgb: Int,
    val widthFraction: Float = 0.011f,
    val points: List<NormalizedPoint>,
)

@Immutable
data class CropRect(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 1f,
    val bottom: Float = 1f,
) {
    val width: Float get() = (right - left).coerceAtLeast(0f)
    val height: Float get() = (bottom - top).coerceAtLeast(0f)
    val isFull: Boolean
        get() = left <= EPSILON && top <= EPSILON && right >= 1f - EPSILON && bottom >= 1f - EPSILON

    fun clamped(): CropRect {
        val l = left.coerceIn(0f, 1f - MIN_SIZE)
        val t = top.coerceIn(0f, 1f - MIN_SIZE)
        val r = right.coerceIn(l + MIN_SIZE, 1f)
        val b = bottom.coerceIn(t + MIN_SIZE, 1f)
        return CropRect(l, t, r, b)
    }

    companion object {
        const val MIN_SIZE: Float = 0.10f
        private const val EPSILON: Float = 0.002f
    }
}

@Immutable
sealed interface EditorOverlay {
    val id: Long
    val x: Float
    val y: Float
    val scale: Float
    val rotationDeg: Float

    fun withTransform(
        x: Float = this.x,
        y: Float = this.y,
        scale: Float = this.scale,
        rotationDeg: Float = this.rotationDeg,
    ): EditorOverlay

    @Immutable
    data class EmojiOverlay(
        override val id: Long,
        val emoji: String,
        override val x: Float = 0.5f,
        override val y: Float = 0.5f,
        override val scale: Float = 1f,
        override val rotationDeg: Float = 0f,
    ) : EditorOverlay {
        override fun withTransform(
            x: Float,
            y: Float,
            scale: Float,
            rotationDeg: Float,
        ): EditorOverlay = copy(x = x, y = y, scale = scale, rotationDeg = rotationDeg)
    }

    @Immutable
    data class TextOverlay(
        override val id: Long,
        val text: String,
        val colorArgb: Int,
        override val x: Float = 0.5f,
        override val y: Float = 0.5f,
        override val scale: Float = 1f,
        override val rotationDeg: Float = 0f,
    ) : EditorOverlay {
        override fun withTransform(
            x: Float,
            y: Float,
            scale: Float,
            rotationDeg: Float,
        ): EditorOverlay = copy(x = x, y = y, scale = scale, rotationDeg = rotationDeg)
    }

    companion object {
        const val MIN_SCALE: Float = 0.35f
        const val MAX_SCALE: Float = 4.5f
    }
}

@Immutable
data class MediaEditorInput(
    val token: String,
    val uri: Uri?,
    val inMemoryBytes: ByteArray?,
    val displayName: String,
    val sizeBytes: Long,
    val mime: String,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is MediaEditorInput) return false
        return token == other.token &&
            uri == other.uri &&
            displayName == other.displayName &&
            sizeBytes == other.sizeBytes &&
            mime == other.mime
    }

    override fun hashCode(): Int = token.hashCode()
}

@Immutable
data class MediaEditItem(
    val token: String,
    val uri: Uri?,
    val inMemoryBytes: ByteArray?,
    val displayName: String,
    val sizeBytes: Long,
    val mime: String,
    val rotationSteps: Int = 0,
    val crop: CropRect = CropRect(),
    val strokes: List<DrawStroke> = emptyList(),
    val overlays: List<EditorOverlay> = emptyList(),
    val viewOnce: Boolean = false,
    val isHd: Boolean = false,
) {
    val normalizedRotationDeg: Int get() = ((rotationSteps % 4) + 4) % 4 * 90

    val hasVisualEdits: Boolean
        get() = (rotationSteps % 4 != 0) || !crop.isFull || strokes.isNotEmpty() || overlays.isNotEmpty()

    fun effectiveQualityPreset(lowQualitySettingEnabled: Boolean): ImageQualityPreset =
        if (isHd) {
            ImageQualityPreset.HD
        } else if (lowQualitySettingEnabled) {
            ImageQualityPreset.LOW_QUALITY
        } else {
            ImageQualityPreset.STANDARD
        }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is MediaEditItem) return false
        return token == other.token &&
            uri == other.uri &&
            displayName == other.displayName &&
            sizeBytes == other.sizeBytes &&
            mime == other.mime &&
            rotationSteps == other.rotationSteps &&
            crop == other.crop &&
            strokes == other.strokes &&
            overlays == other.overlays &&
            viewOnce == other.viewOnce &&
            isHd == other.isHd
    }

    override fun hashCode(): Int {
        var result = token.hashCode()
        result = 31 * result + rotationSteps
        result = 31 * result + crop.hashCode()
        result = 31 * result + strokes.hashCode()
        result = 31 * result + overlays.hashCode()
        result = 31 * result + viewOnce.hashCode()
        result = 31 * result + isHd.hashCode()
        return result
    }
}

@Immutable
data class MediaEditorUiState(
    val items: List<MediaEditItem> = emptyList(),
    val activeIndex: Int = 0,
    val activeTool: EditorTool = EditorTool.NONE,
    val drawColorArgb: Int = MediaEditorPalette.DRAW_COLORS.first(),
    val textColorArgb: Int = MediaEditorPalette.TEXT_COLORS.first(),
    val selectedOverlayId: Long? = null,
    val isSending: Boolean = false,
    val lowQualitySettingEnabled: Boolean = false,
) {
    val activeItem: MediaEditItem? get() = items.getOrNull(activeIndex)
    val anyHdEnabled: Boolean get() = items.any { it.isHd }
    val allHdEnabled: Boolean get() = items.isNotEmpty() && items.all { it.isHd }
}

data class MediaEditorSendItem(
    val token: String,
    val displayName: String,
    val mime: String,
    val viewOnce: Boolean,
    val qualityPreset: ImageQualityPreset,
    val editedBytes: ByteArray?,
)

object MediaEditorPalette {
    val DRAW_COLORS: List<Int> =
        listOf(
            0xFFFFFFFF.toInt(),
            0xFFEF4444.toInt(),
            0xFFFACC15.toInt(),
            0xFF22C55E.toInt(),
            0xFF38BDF8.toInt(),
            0xFF111827.toInt(),
        )

    val TEXT_COLORS: List<Int> =
        listOf(
            0xFFFFFFFF.toInt(),
            0xFFFACC15.toInt(),
            0xFFEF4444.toInt(),
            0xFF38BDF8.toInt(),
            0xFF111827.toInt(),
        )

    val QUICK_EMOJIS: List<String> =
        listOf("❤️", "🔥", "😂", "😍", "👍", "✨", "🎉", "😎", "🥳", "🙏", "💯", "🚀")

    const val MAX_TEXT_LENGTH: Int = 80
}
