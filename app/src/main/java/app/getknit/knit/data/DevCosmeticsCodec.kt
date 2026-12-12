package app.getknit.knit.data

import kotlinx.serialization.Serializable

/**
 * Wire-compatible invisible cosmetic metadata codec (`\u2063FX:...\u2063`).
 *
 * Encoded inside the developer's synced profile status (`bio`) and optionally prepended to
 * outgoing messages so EVERY peer (in 1:1 chats, groups, Connected Devices, and when opening the
 * developer's profile) automatically decodes and renders the developer's visual effects, while
 * normal users never see raw metadata text.
 */
@Serializable
data class DevCosmetics(
    val badge: Boolean = false,
    val glowPrimary: String = "#1D9BF0",
    val glowSecondary: String = "#F59E0B",
    val glowSpeed: Int = 2,
    val title: String = "Developer",
    val particles: Boolean = true,
    val frame: String = "none",
    val profileEffect: String = "none",
    val holdGradient: String = "gold_blue",
) {
    fun hasAnyEffect(): Boolean =
        badge || frame != "none" || profileEffect != "none" || holdGradient != "gold_blue"
}

object DevCosmeticsCodec {
    private val HEX_REGEX = Regex("^#[0-9A-Fa-f]{6}$")
    private val MARKER_REGEX = Regex("\\u2063FX:([^\\u2063]{1,220})\\u2063")
    private val UNTERMINATED_MARKER_REGEX =
        Regex("\\u2063?FX:(?:(?:b|c1|c2|sp|t|pt|fr|pe|hg)=[^|\\u2063\\s]{1,32}(?:\\|)?)+\\u2063?")

    val ALLOWED_FRAMES =
        setOf("none", "neon_blue", "royal_gold", "aurora", "crimson_pulse", "cyber_rgb", "emerald_ring", "plasma_violet")
    val ALLOWED_PROFILE_EFFECTS =
        setOf("none", "gold_burst", "aurora_wave", "star_orbit", "neon_rings", "prism_shimmer")
    val ALLOWED_HOLD_GRADIENTS =
        setOf("gold_blue", "aurora_mix", "fire_sunset", "cyber_rgb", "emerald_cyan")

    data class DecodedText(
        val cosmetics: DevCosmetics?,
        val cleanText: String,
    )

    private fun sanitizeHex(
        raw: String?,
        fallback: String,
    ): String {
        val trimmed = raw?.trim() ?: return fallback
        return if (HEX_REGEX.matches(trimmed)) trimmed.uppercase() else fallback
    }

    private fun sanitizeTitle(raw: String?): String {
        val cleaned =
            (raw ?: "Developer")
                .replace("|", "")
                .replace("\u2063", "")
                .replace("=", "")
                .trim()
                .take(28)
        return cleaned.ifBlank { "Developer" }
    }

    fun encodeTag(cosmetics: DevCosmetics?): String {
        if (cosmetics == null || !cosmetics.hasAnyEffect()) return ""
        val parts = mutableListOf<String>()
        if (cosmetics.badge) parts.add("b=1")
        val c1 = sanitizeHex(cosmetics.glowPrimary, "#1D9BF0")
        val c2 = sanitizeHex(cosmetics.glowSecondary, "#F59E0B")
        if (c1 != "#1D9BF0") parts.add("c1=$c1")
        if (c2 != "#F59E0B") parts.add("c2=$c2")
        val sp = cosmetics.glowSpeed.coerceIn(1, 3)
        if (sp != 2) parts.add("sp=$sp")
        val title = sanitizeTitle(cosmetics.title)
        if (title != "Developer") parts.add("t=$title")
        if (!cosmetics.particles) parts.add("pt=0")
        if (cosmetics.frame in ALLOWED_FRAMES && cosmetics.frame != "none") parts.add("fr=${cosmetics.frame}")
        if (cosmetics.profileEffect in ALLOWED_PROFILE_EFFECTS && cosmetics.profileEffect != "none") {
            parts.add("pe=${cosmetics.profileEffect}")
        }
        if (cosmetics.holdGradient in ALLOWED_HOLD_GRADIENTS && cosmetics.holdGradient != "gold_blue") {
            parts.add("hg=${cosmetics.holdGradient}")
        }
        if (parts.isEmpty()) return ""
        return "\u2063FX:${parts.joinToString("|")}\u2063"
    }

    fun attachToText(
        cleanText: String,
        cosmetics: DevCosmetics?,
    ): String {
        val stripped = strip(cleanText)
        val tag = encodeTag(cosmetics)
        return if (tag.isEmpty()) stripped else "$tag$stripped"
    }

    /**
     * Attaches cosmetics to a profile status while guaranteeing the closing `\u2063` marker is
     * never truncated by [maxLength] (e.g. `TextLimits.STATUS = 100`).
     */
    fun attachToProfileStatus(
        cleanBio: String,
        cosmetics: DevCosmetics?,
        maxLength: Int = 100,
    ): String {
        val stripped = strip(cleanBio).trim()
        val tag = encodeTag(cosmetics)
        if (tag.isEmpty()) return stripped.take(maxLength)
        if (tag.length >= maxLength) return tag.take(maxLength)
        val remaining = (maxLength - tag.length).coerceAtLeast(0)
        return tag + stripped.take(remaining)
    }

    fun strip(raw: String): String =
        UNTERMINATED_MARKER_REGEX.replace(MARKER_REGEX.replace(raw, ""), "")

    /**
     * Formats the peer-renamed system notice with proper BiDi isolation (`\u2068...\u2069`)
     * so Latin display names never scramble Arabic word order.
     */
    fun formatPeerRenamedNotice(
        fromName: String,
        toName: String,
        isEnglish: Boolean,
    ): String {
        val f = fromName.trim().ifBlank { "?" }
        val t = toName.trim().ifBlank { "?" }
        return if (isEnglish) {
            "ℹ️ $f changed their name to $t"
        } else {
            "ℹ️ قام \u2068$f\u2069 بتغيير اسمه إلى \u2068$t\u2069"
        }
    }

    fun decode(raw: String): DecodedText {
        val match = MARKER_REGEX.find(raw) ?: return DecodedText(null, raw)
        val payload = match.groupValues[1]
        var badge = false
        var c1 = "#1D9BF0"
        var c2 = "#F59E0B"
        var sp = 2
        var title = "Developer"
        var particles = true
        var frame = "none"
        var pe = "none"
        var hg = "gold_blue"

        for (token in payload.split("|")) {
            val eq = token.indexOf('=')
            if (eq <= 0) continue
            val k = token.substring(0, eq)
            val v = token.substring(eq + 1)
            when (k) {
                "b" -> badge = (v == "1")
                "c1" -> c1 = sanitizeHex(v, c1)
                "c2" -> c2 = sanitizeHex(v, c2)
                "sp" -> sp = v.toIntOrNull()?.coerceIn(1, 3) ?: sp
                "t" -> title = sanitizeTitle(v)
                "pt" -> particles = (v != "0")
                "fr" -> if (v in ALLOWED_FRAMES) frame = v
                "pe" -> if (v in ALLOWED_PROFILE_EFFECTS) pe = v
                "hg" -> if (v in ALLOWED_HOLD_GRADIENTS) hg = v
            }
        }
        val clean = MARKER_REGEX.replace(raw, "")
        return DecodedText(
            cosmetics =
                DevCosmetics(
                    badge = badge,
                    glowPrimary = c1,
                    glowSecondary = c2,
                    glowSpeed = sp,
                    title = title,
                    particles = particles,
                    frame = frame,
                    profileEffect = pe,
                    holdGradient = hg,
                ),
            cleanText = clean,
        )
    }
}
