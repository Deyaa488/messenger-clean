package app.getknit.knit.data

/**
 * Wire-compatible invisible prefix codec for colored message bubbles.
 *
 * Only devices that unlock the hidden developer menu with the secret code can pick/send a custom
 * bubble color, while ANY recipient device (with or without the code) decodes and renders the
 * colored bubble automatically.
 */
object DevBubbleColorCodec {
    private val HEX_COLOR_REGEX = Regex("^#[0-9A-Fa-f]{6}$")
    private val WIRE_REGEX = Regex("^\\u2063BG:(#[0-9A-Fa-f]{6})\\u2063(.*)$", RegexOption.DOT_MATCHES_ALL)

    const val SECRET_CODE_NORMALIZED = "925260974141062876057060151173"

    data class DecodedMessage(
        val bubbleColor: String?,
        val text: String,
    )

    fun isValidSecretCode(input: String): Boolean {
        val digitsOnly = input.replace(Regex("\\s+"), "")
        return digitsOnly == SECRET_CODE_NORMALIZED
    }

    fun isValidHexColor(color: String?): Boolean = color != null && HEX_COLOR_REGEX.matches(color.trim())

    fun encode(
        bubbleColor: String?,
        text: String,
    ): String {
        val cleanColor = bubbleColor?.trim()
        return if (isValidHexColor(cleanColor)) {
            "\u2063BG:${cleanColor!!.uppercase()}\u2063$text"
        } else {
            text
        }
    }

    fun decode(rawBody: String): DecodedMessage {
        val match = WIRE_REGEX.matchEntire(rawBody) ?: return DecodedMessage(null, rawBody)
        return DecodedMessage(
            bubbleColor = match.groupValues[1].uppercase(),
            text = match.groupValues[2],
        )
    }
}
