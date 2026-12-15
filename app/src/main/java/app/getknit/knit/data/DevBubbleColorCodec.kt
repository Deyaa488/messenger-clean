package app.getknit.knit.data

/**
 * Wire-compatible invisible prefix codec for colored and animated message bubbles.
 *
 * Supports both solid hex colors (`#RRGGBB`) and animated/gradient/wave style tokens
 * (`FX:<style_id>`). Only devices that unlock the hidden developer menu with the secret code can
 * pick/send a custom style, while ANY recipient device (with or without the code) decodes and
 * renders the styled bubble automatically.
 */
object DevBubbleColorCodec {
    private val HEX_COLOR_REGEX = Regex("^#[0-9A-Fa-f]{6}$")
    private val FX_STYLE_REGEX = Regex("^FX:[a-z0-9_]{2,24}$")
    private val WIRE_REGEX =
        Regex("^\\u2063BG:(#[0-9A-Fa-f]{6}|FX:[a-z0-9_]{2,24})\\u2063(.*)$", RegexOption.DOT_MATCHES_ALL)
    private val INLINE_BG_REGEX =
        Regex("\\u2063?BG:(?:#[0-9A-Fa-f]{6}|FX:[a-z0-9_]{2,24})\\u2063?")

    const val SECRET_CODE_NORMALIZED = "925260974141062876057060151173"

    val ANIMATED_STYLES =
        setOf(
            "FX:grad_sunset",
            "FX:grad_ocean",
            "FX:grad_aurora",
            "FX:grad_gold",
            "FX:grad_cyber",
            "FX:wave_mint",
            "FX:wave_rose",
            "FX:wave_indigo",
            "FX:glass_prism",
            "FX:pulse_ember",
            "FX:stars_burst",
        )

    data class DecodedMessage(
        val bubbleColor: String?,
        val text: String,
    )

    fun isValidSecretCode(input: String): Boolean {
        val digitsOnly = input.replace(Regex("\\s+"), "")
        return digitsOnly == SECRET_CODE_NORMALIZED
    }

    fun isValidHexColor(color: String?): Boolean = color != null && HEX_COLOR_REGEX.matches(color.trim())

    fun isValidStyleToken(token: String?): Boolean {
        val t = token?.trim() ?: return false
        return HEX_COLOR_REGEX.matches(t) || FX_STYLE_REGEX.matches(t)
    }

    fun normalizeToken(token: String?): String? {
        val t = token?.trim() ?: return null
        return when {
            HEX_COLOR_REGEX.matches(t) -> t.uppercase()
            FX_STYLE_REGEX.matches(t) -> t
            else -> null
        }
    }

    fun encode(
        bubbleColor: String?,
        text: String,
    ): String {
        val normalized = normalizeToken(bubbleColor)
        return if (normalized != null) {
            "\u2063BG:$normalized\u2063$text"
        } else {
            text
        }
    }

    fun decode(rawBody: String): DecodedMessage {
        val match = WIRE_REGEX.matchEntire(rawBody) ?: return DecodedMessage(null, rawBody)
        val rawToken = match.groupValues[1]
        val normalized = normalizeToken(rawToken)
        return DecodedMessage(
            bubbleColor = normalized,
            text = match.groupValues[2],
        )
    }

    /** Strips all inline/nested bubble-color markers anywhere in [raw] (e.g. for notification previews). */
    fun strip(raw: String): String = INLINE_BG_REGEX.replace(raw, "")
}
