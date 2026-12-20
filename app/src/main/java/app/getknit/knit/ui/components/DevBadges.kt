package app.getknit.knit.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.getknit.knit.data.DevCosmeticsCodec
import app.getknit.knit.data.peer.PeerEntity

/**
 * Set of node IDs carrying the verified blue developer cosmetic badge (`DevCosmetics.badge == true`),
 * decoded once from `peer.status` (plus the current user's own `SettingsStore.status`) and provided at
 * the root of [app.getknit.knit.ui.KnitApp].
 *
 * Kept strictly separate from [LocalPeerBadges] so Knit's cryptographic supporter badge system is untouched.
 */
val LocalDevBadges = compositionLocalOf<Set<String>> { emptySet() }

/** Returns `true` when [nodeId] currently holds the blue verification badge in [LocalDevBadges]. */
@Composable
fun hasDevVerifiedBadge(nodeId: String?): Boolean =
    !nodeId.isNullOrBlank() && nodeId in LocalDevBadges.current

/** Pure resolver used at app root (and in unit tests) to compute the set of verified node IDs without repeated recomposition work. */
fun resolveDevVerifiedNodeIds(
    peers: List<PeerEntity>,
    ownNodeId: String?,
    ownStatus: String?,
    adminVerifiedNodeIds: Set<String> = emptySet(),
): Set<String> {
    val result = HashSet<String>(adminVerifiedNodeIds.size + 4)
    for (id in adminVerifiedNodeIds) {
        if (id.isNotBlank()) result.add(id)
    }
    for (p in peers) {
        if (p.status.isNotEmpty() && DevCosmeticsCodec.decode(p.status).cosmetics?.badge == true) {
            result.add(p.nodeId)
        }
    }
    if (!ownNodeId.isNullOrBlank() && !ownStatus.isNullOrEmpty() && DevCosmeticsCodec.decode(ownStatus).cosmetics?.badge == true) {
        result.add(ownNodeId)
    }
    return result
}

private val DEV_BADGE_BLUE = Color(0xFF1D9BF0)

/** Crisp inline blue verification badge matching the custom HTML interface. */
@Composable
fun DevVerifiedBadgeIcon(
    modifier: Modifier = Modifier,
    size: Dp = 18.dp,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val c = Offset(w / 2f, h / 2f)
        val glowRadius = maxOf(w, h) * 0.78f
        drawCircle(
            brush =
                Brush.radialGradient(
                    colorStops =
                        arrayOf(
                            0.0f to Color(0xFF38BDF8).copy(alpha = 0.36f),
                            0.52f to DEV_BADGE_BLUE.copy(alpha = 0.16f),
                            1.0f to Color.Transparent,
                        ),
                    center = c,
                    radius = glowRadius,
                ),
            radius = glowRadius,
            center = c,
        )
        val radius = minOf(w, h) * 0.46f
        drawCircle(
            color = DEV_BADGE_BLUE,
            radius = radius,
            center = c,
        )
        val checkPath =
            Path().apply {
                moveTo(w * 0.30f, h * 0.51f)
                lineTo(w * 0.44f, h * 0.65f)
                lineTo(w * 0.72f, h * 0.36f)
            }
        drawPath(
            path = checkPath,
            color = Color.White,
            style = Stroke(width = w * 0.13f, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}
