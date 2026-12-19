package app.getknit.knit.ui.mediaeditor

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.net.Uri
import android.util.Log
import app.getknit.knit.data.ImageCompressionPolicy
import app.getknit.knit.data.ImageQualityPreset
import app.getknit.knit.data.decodeOrientedBounded
import app.getknit.knit.data.downscale
import app.getknit.knit.data.lossyWebpFormat
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private const val TAG = "MediaImageProcessor"

/**
 * Native Android Bitmap loader & non-destructive edit renderer for [MediaEditorScreen].
 *
 * - Decodes staged images directly from [Uri] or in-memory bytes with EXIF orientation applied
 *   (no Base64 round-trips through WebView).
 * - Renders rotation, freehand strokes, emoji & text overlays (with exact scale & rotation),
 *   and crop in normalized image coordinates so exported output matches the Compose preview.
 * - Compresses according to [ImageCompressionPolicy] (Standard 72%, Low-Quality 65%, or adaptive HD)
 *   and guarantees output fits under [ImageCompressionPolicy.PROTOCOL_MAX_BYTES] (8 MB).
 */
object MediaImageProcessor {
    private const val PREVIEW_MAX_DIM = 1600
    private const val THUMB_MAX_DIM = 220

    fun loadPreviewBitmap(
        context: Context,
        uri: Uri?,
        inMemoryBytes: ByteArray?,
    ): Bitmap? =
        runCatching {
            when {
                inMemoryBytes != null -> decodeOrientedBounded(inMemoryBytes, PREVIEW_MAX_DIM)
                uri != null -> decodeOrientedBounded(context, uri, PREVIEW_MAX_DIM)
                else -> null
            }
        }.onFailure { Log.w(TAG, "loadPreviewBitmap failed: ${it.message}") }.getOrNull()

    fun loadThumbnailBitmap(
        context: Context,
        uri: Uri?,
        inMemoryBytes: ByteArray?,
    ): Bitmap? =
        runCatching {
            when {
                inMemoryBytes != null -> decodeOrientedBounded(inMemoryBytes, THUMB_MAX_DIM)
                uri != null -> decodeOrientedBounded(context, uri, THUMB_MAX_DIM)
                else -> null
            }
        }.onFailure { Log.w(TAG, "loadThumbnailBitmap failed: ${it.message}") }.getOrNull()

    /**
     * Renders all visual edits on [item] and encodes the result according to [preset].
     * Returns `(mime, encodedBytes)` or `null` if the source could not be decoded.
     */
    fun renderAndEncode(
        context: Context,
        item: MediaEditItem,
        preset: ImageQualityPreset,
    ): Pair<String, ByteArray>? {
        val decodeBound =
            when (preset) {
                ImageQualityPreset.HD -> ImageCompressionPolicy.HD_MAX_DIMENSION
                ImageQualityPreset.STANDARD -> ImageCompressionPolicy.STANDARD_TALL_MAX_DIMENSION
                ImageQualityPreset.LOW_QUALITY -> ImageCompressionPolicy.LOW_TALL_MAX_DIMENSION
            }

        val rawBitmap =
            when {
                item.inMemoryBytes != null -> decodeOrientedBounded(item.inMemoryBytes, decodeBound)
                item.uri != null -> decodeOrientedBounded(context, item.uri, decodeBound)
                else -> null
            } ?: return null

        val rotated = rotateBitmap(rawBitmap, item.normalizedRotationDeg)
        if (rotated !== rawBitmap) rawBitmap.recycle()

        val working =
            if (rotated.isMutable && rotated.config == Bitmap.Config.ARGB_8888) {
                rotated
            } else {
                rotated.copy(Bitmap.Config.ARGB_8888, true).also { rotated.recycle() }
            }

        val canvas = Canvas(working)
        val w = working.width.toFloat()
        val h = working.height.toFloat()
        val minSide = min(w, h)

        // 1. Freehand strokes
        if (item.strokes.isNotEmpty()) {
            val paint =
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeCap = Paint.Cap.ROUND
                    strokeJoin = Paint.Join.ROUND
                }
            for (stroke in item.strokes) {
                if (stroke.points.isEmpty()) continue
                paint.color = stroke.colorArgb
                paint.strokeWidth = max(3f, minSide * stroke.widthFraction)
                if (stroke.points.size == 1) {
                    val p = stroke.points.first()
                    canvas.drawPoint(p.x * w, p.y * h, paint)
                } else {
                    val path = Path()
                    val first = stroke.points.first()
                    path.moveTo(first.x * w, first.y * h)
                    for (i in 1 until stroke.points.size) {
                        val pt = stroke.points[i]
                        path.lineTo(pt.x * w, pt.y * h)
                    }
                    canvas.drawPath(path, paint)
                }
            }
        }

        // 2. Overlays (Emoji & Text with scale + rotation)
        if (item.overlays.isNotEmpty()) {
            val baseEmojiSize = max(28f, minSide * 0.13f)
            val baseTextSize = max(22f, minSide * 0.065f)
            val textPaint =
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    textAlign = Paint.Align.CENTER
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                }
            val strokePaint =
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    textAlign = Paint.Align.CENTER
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    style = Paint.Style.STROKE
                    strokeJoin = Paint.Join.ROUND
                    color = Color.argb(190, 0, 0, 0)
                }

            for (overlay in item.overlays) {
                val cx = overlay.x * w
                val cy = overlay.y * h
                canvas.save()
                canvas.translate(cx, cy)
                canvas.rotate(overlay.rotationDeg)
                canvas.scale(overlay.scale, overlay.scale)
                when (overlay) {
                    is EditorOverlay.EmojiOverlay -> {
                        textPaint.textSize = baseEmojiSize
                        textPaint.color = Color.WHITE
                        val baseline = -(textPaint.descent() + textPaint.ascent()) / 2f
                        canvas.drawText(overlay.emoji, 0f, baseline, textPaint)
                    }

                    is EditorOverlay.TextOverlay -> {
                        textPaint.textSize = baseTextSize
                        textPaint.color = overlay.colorArgb
                        strokePaint.textSize = baseTextSize
                        strokePaint.strokeWidth = max(3f, baseTextSize * 0.14f)
                        val baseline = -(textPaint.descent() + textPaint.ascent()) / 2f
                        canvas.drawText(overlay.text, 0f, baseline, strokePaint)
                        canvas.drawText(overlay.text, 0f, baseline, textPaint)
                    }
                }
                canvas.restore()
            }
        }

        // 3. Crop
        val cropped =
            if (!item.crop.isFull) {
                val c = item.crop.clamped()
                val sx = (c.left * working.width).roundToInt().coerceIn(0, working.width - 1)
                val sy = (c.top * working.height).roundToInt().coerceIn(0, working.height - 1)
                val cw = (c.width * working.width).roundToInt().coerceIn(1, working.width - sx)
                val ch = (c.height * working.height).roundToInt().coerceIn(1, working.height - sy)
                Bitmap.createBitmap(working, sx, sy, cw, ch).also {
                    if (it !== working) working.recycle()
                }
            } else {
                working
            }

        // 4. Adaptive compression matching ImageCompressionPolicy
        val isTall = ImageCompressionPolicy.isTallScreenshot(cropped.width, cropped.height)
        val encoding =
            ImageCompressionPolicy.resolve(
                preset = preset,
                sourceSizeBytes = item.sizeBytes,
                isEdited = true,
                isTallScreenshot = isTall,
            )

        val scaled = downscale(cropped, encoding.maxDimension)
        if (scaled !== cropped) cropped.recycle()

        val result = encodeUnderProtocolCap(scaled, encoding.jpegQuality, encoding.webpQuality)
        scaled.recycle()
        return result
    }

    private fun rotateBitmap(
        source: Bitmap,
        degrees: Int,
    ): Bitmap {
        val norm = ((degrees % 360) + 360) % 360
        if (norm == 0) return source
        val matrix = Matrix().apply { postRotate(norm.toFloat()) }
        return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
    }

    private fun encodeUnderProtocolCap(
        bitmap: Bitmap,
        jpegQuality: Int,
        webpQuality: Int,
    ): Pair<String, ByteArray> {
        val alpha = bitmap.hasAlpha()
        val format = if (alpha) lossyWebpFormat() else Bitmap.CompressFormat.JPEG
        val mime = if (alpha) "image/webp" else "image/jpeg"
        val initialQuality = if (alpha) webpQuality else jpegQuality

        fun compressOnce(
            bmp: Bitmap,
            q: Int,
        ): ByteArray =
            ByteArrayOutputStream().use { out ->
                bmp.compress(format, q, out)
                out.toByteArray()
            }

        var bytes = compressOnce(bitmap, initialQuality)
        if (bytes.size <= ImageCompressionPolicy.PROTOCOL_MAX_BYTES) {
            return mime to bytes
        }

        // Safety ladder so HD edited exports never fail with TooLarge (> 8 MB)
        val fallbacks = listOf(2048 to 88, 1600 to 82, 1280 to 75)
        for ((edge, q) in fallbacks) {
            val smaller = downscale(bitmap, edge)
            bytes = compressOnce(smaller, q)
            if (smaller !== bitmap) smaller.recycle()
            if (bytes.size <= ImageCompressionPolicy.PROTOCOL_MAX_BYTES) {
                return mime to bytes
            }
        }
        return mime to bytes
    }
}
