package app.getknit.knit.ui.camera

import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Pure, device-range-respecting zoom helper for CameraX photo capture.
 * Computes clamped hardware zoom ratios, valid preset stops for the active lens,
 * and consistent human-readable zoom labels (e.g. "0.5x", "1x", "1.4x", "2x").
 */
object CameraZoomPolicy {
    /** Clamps [requested] strictly to the active lens's supported `[minRatio, maxRatio]` hardware range. */
    fun clampRatio(
        requested: Float,
        minRatio: Float,
        maxRatio: Float,
    ): Float {
        val safeMin = minRatio.coerceAtLeast(0.1f)
        val safeMax = maxRatio.coerceAtLeast(safeMin)
        if (!requested.isFinite()) return 1f.coerceIn(safeMin, safeMax)
        return requested.coerceIn(safeMin, safeMax)
    }

    /** Applies a pinch [gestureZoomFactor] multiplicatively to [currentRatio] and clamps to hardware bounds. */
    fun applyPinch(
        currentRatio: Float,
        gestureZoomFactor: Float,
        minRatio: Float,
        maxRatio: Float,
    ): Float {
        if (!gestureZoomFactor.isFinite() || gestureZoomFactor <= 0f) {
            return clampRatio(currentRatio, minRatio, maxRatio)
        }
        return clampRatio(currentRatio * gestureZoomFactor, minRatio, maxRatio)
    }

    /** Returns whether the active camera lens actually supports zooming beyond a fixed focal length. */
    fun supportsZoom(
        minRatio: Float,
        maxRatio: Float,
    ): Boolean = (maxRatio - minRatio) > 0.05f

    /**
     * Builds the quick-select zoom stops supported by the current lens hardware.
     * Never invents stops outside `[minRatio, maxRatio]`.
     */
    fun presetStops(
        minRatio: Float,
        maxRatio: Float,
    ): List<Float> {
        if (!supportsZoom(minRatio, maxRatio)) return emptyList()
        val stops = mutableListOf<Float>()
        if (minRatio <= 0.65f) {
            stops += (minRatio * 10f).roundToInt() / 10f
        }
        val oneX = clampRatio(1f, minRatio, maxRatio)
        if (stops.none { abs(it - oneX) < 0.08f }) {
            stops += oneX
        }
        for (candidate in listOf(2f, 5f)) {
            if (maxRatio >= candidate - 0.05f && stops.none { abs(it - candidate) < 0.15f }) {
                stops += candidate.coerceAtMost(maxRatio)
            }
        }
        if (stops.size == 1 && maxRatio >= 1.4f) {
            stops += ((maxRatio * 10f).roundToInt() / 10f).coerceAtMost(maxRatio)
        }
        return stops
    }

    /** Formats a zoom ratio cleanly: whole numbers as `"1x"`, `"2x"`, decimals as `"0.5x"`, `"1.4x"`. */
    fun formatLabel(ratio: Float): String {
        val roundedTenths = (ratio.coerceAtLeast(0.1f) * 10f).roundToInt() / 10f
        val whole = roundedTenths.roundToInt().toFloat()
        return if (abs(roundedTenths - whole) < 0.05f) {
            "${whole.toInt()}x"
        } else {
            String.format(Locale.US, "%.1fx", roundedTenths)
        }
    }
}
