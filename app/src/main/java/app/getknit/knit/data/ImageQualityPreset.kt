package app.getknit.knit.data

import kotlin.math.max
import kotlin.math.min

/**
 * User-selectable photo upload quality tier.
 *
 * - [STANDARD]: Balanced fast compression (default when HD is off and low-quality setting is off).
 * - [LOW_QUALITY]: Maximum speed compression (65% quality, when "Send photos at lowest quality" is ON in Settings).
 * - [HD]: Adaptive high-definition mode:
 *   - `< 2.5 MB` unedited -> pass-through original bytes (EXIF-stripped) with zero re-compression.
 *   - `< 2.5 MB` edited -> full detail up to 2560px at 96% quality.
 *   - `2.5 MB .. 5 MB` or `> 5 MB` -> high-res up to 2560px at 92% quality (capped safely under 8 MB protocol limit).
 */
enum class ImageQualityPreset {
    STANDARD,
    LOW_QUALITY,
    HD,
}

data class ResolvedImageEncoding(
    val maxDimension: Int,
    val jpegQuality: Int,
    val webpQuality: Int,
    val allowOriginalPassThrough: Boolean,
)

object ImageCompressionPolicy {
    const val HD_ORIGINAL_PASS_THROUGH_MAX_BYTES: Long = 2_500_000L
    const val HD_MEDIUM_MAX_BYTES: Long = 5_000_000L
    const val PROTOCOL_MAX_BYTES: Int = 8 * 1024 * 1024

    const val STANDARD_MAX_DIMENSION: Int = 1024
    const val STANDARD_TALL_MAX_DIMENSION: Int = 1600
    const val STANDARD_QUALITY: Int = 72

    const val LOW_MAX_DIMENSION: Int = 800
    const val LOW_TALL_MAX_DIMENSION: Int = 1280
    const val LOW_QUALITY: Int = 65

    const val HD_ORIGINAL_MAX_DIMENSION: Int = 4096
    const val HD_MAX_DIMENSION: Int = 2560
    const val HD_SMALL_EDITED_QUALITY: Int = 96
    const val HD_LARGE_QUALITY: Int = 92

    private const val TALL_SCREENSHOT_RATIO: Float = 2.05f

    fun isTallScreenshot(
        width: Int,
        height: Int,
    ): Boolean {
        if (width <= 0 || height <= 0) return false
        val longEdge = max(width, height).toFloat()
        val shortEdge = min(width, height).toFloat()
        return (longEdge / shortEdge) >= TALL_SCREENSHOT_RATIO
    }

    fun defaultNonHdPreset(lowQualitySettingEnabled: Boolean): ImageQualityPreset =
        if (lowQualitySettingEnabled) ImageQualityPreset.LOW_QUALITY else ImageQualityPreset.STANDARD

    fun resolve(
        preset: ImageQualityPreset,
        sourceSizeBytes: Long,
        isEdited: Boolean,
        isTallScreenshot: Boolean = false,
    ): ResolvedImageEncoding =
        when (preset) {
            ImageQualityPreset.LOW_QUALITY ->
                ResolvedImageEncoding(
                    maxDimension = if (isTallScreenshot) LOW_TALL_MAX_DIMENSION else LOW_MAX_DIMENSION,
                    jpegQuality = LOW_QUALITY,
                    webpQuality = LOW_QUALITY,
                    allowOriginalPassThrough = false,
                )

            ImageQualityPreset.STANDARD ->
                ResolvedImageEncoding(
                    maxDimension = if (isTallScreenshot) STANDARD_TALL_MAX_DIMENSION else STANDARD_MAX_DIMENSION,
                    jpegQuality = STANDARD_QUALITY,
                    webpQuality = STANDARD_QUALITY,
                    allowOriginalPassThrough = false,
                )

            ImageQualityPreset.HD -> {
                val withinOriginalThreshold = sourceSizeBytes in 1L..HD_ORIGINAL_PASS_THROUGH_MAX_BYTES
                if (!isEdited && withinOriginalThreshold) {
                    ResolvedImageEncoding(
                        maxDimension = HD_ORIGINAL_MAX_DIMENSION,
                        jpegQuality = HD_SMALL_EDITED_QUALITY,
                        webpQuality = HD_SMALL_EDITED_QUALITY,
                        allowOriginalPassThrough = true,
                    )
                } else if (isEdited && sourceSizeBytes in 0L..HD_ORIGINAL_PASS_THROUGH_MAX_BYTES) {
                    ResolvedImageEncoding(
                        maxDimension = HD_MAX_DIMENSION,
                        jpegQuality = HD_SMALL_EDITED_QUALITY,
                        webpQuality = HD_SMALL_EDITED_QUALITY,
                        allowOriginalPassThrough = false,
                    )
                } else {
                    ResolvedImageEncoding(
                        maxDimension = HD_MAX_DIMENSION,
                        jpegQuality = HD_LARGE_QUALITY,
                        webpQuality = HD_LARGE_QUALITY,
                        allowOriginalPassThrough = false,
                    )
                }
            }
        }
}
