package app.getknit.knit.ui.chat

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/**
 * Pixel-accurate color, bubble, and specular Liquid Glass tokens mirroring `index.html` `#chat`
 * across all 4 Wavon themes:
 * - Light
 * - Dark (Wavon Black & Electric Blue)
 * - Dark AMOLED True Black
 * - Liquid Glass (floating translucent header & composer capsules with specular highlights)
 */
@Immutable
data class ChatPalette(
    val chatBackground: Color,
    val headerBackground: Color,
    val headerBorder: Color,
    val surface: Color,
    val surface2: Color,
    val surface3: Color,
    val pillBackground: Color,
    val pillBackgroundTop: Color,
    val pillBackgroundBottom: Color,
    val pillBorder: Color,
    val specularTop: Color,
    val specularBottom: Color,
    val divider: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val accent: Color,
    val accentDark: Color,
    val green: Color,
    val red: Color,
    val gold: Color,
    val sentBubbleStart: Color,
    val sentBubbleEnd: Color,
    val sentBubbleText: Color,
    val receivedBubble: Color,
    val receivedBubbleBorder: Color,
    val receivedBubbleText: Color,
    val replySentBg: Color,
    val replySentBorder: Color,
    val replyReceivedBg: Color,
    val replyReceivedBorder: Color,
    val tinySentBg: Color,
    val tinySentBorder: Color,
    val tinySentText: Color,
    val tinyReceivedBg: Color,
    val tinyReceivedBorder: Color,
    val tinyReceivedText: Color,
    val reactionBg: Color,
    val reactionBorder: Color,
    val reactionMineBg: Color,
    val reactionMineBorder: Color,
    val dateDividerBg: Color,
    val dateDividerText: Color,
    val unreadDividerLine: Color,
    val searchHighlightBg: Color,
    val isDark: Boolean,
    val isAmoled: Boolean,
    val isLiquidGlass: Boolean,
) {
    fun sentBubbleBrush(): Brush =
        Brush.linearGradient(
            colors = listOf(sentBubbleStart, sentBubbleEnd),
        )

    fun glassCapsuleBrush(): Brush =
        Brush.verticalGradient(
            colors = listOf(pillBackgroundTop, pillBackground, pillBackgroundBottom),
        )

    fun glassBorderBrush(): Brush =
        Brush.verticalGradient(
            colors = listOf(specularTop, pillBorder, specularBottom),
        )
}

@Composable
fun rememberChatPalette(
    isDark: Boolean,
    isAmoled: Boolean,
    isLiquidGlass: Boolean,
): ChatPalette =
    when {
        isDark && isAmoled ->
            ChatPalette(
                chatBackground = Color(0xFF000000),
                headerBackground = if (isLiquidGlass) Color(0xCC0A111D) else Color(0xF0000000),
                headerBorder = Color(0x1EFFFFFF),
                surface = Color(0xFF0B1018),
                surface2 = Color(0xFF141B26),
                surface3 = Color(0xFF1F2937),
                pillBackground = if (isLiquidGlass) Color(0xCC111927) else Color(0xFF141B26),
                pillBackgroundTop = if (isLiquidGlass) Color(0xE01C283C) else Color(0xFF141B26),
                pillBackgroundBottom = if (isLiquidGlass) Color(0xC20B111C) else Color(0xFF141B26),
                pillBorder = if (isLiquidGlass) Color(0x38FFFFFF) else Color(0x1EFFFFFF),
                specularTop = if (isLiquidGlass) Color(0x70FFFFFF) else Color(0x1EFFFFFF),
                specularBottom = if (isLiquidGlass) Color(0x1AFFFFFF) else Color(0x1EFFFFFF),
                divider = Color(0x1EFFFFFF),
                textPrimary = Color(0xFFF1F5F9),
                textSecondary = Color(0xFF94A3B8),
                textTertiary = Color(0xFF64748B),
                accent = Color(0xFF0A84FF),
                accentDark = Color(0xFF0066CC),
                green = Color(0xFF30D158),
                red = Color(0xFFFF453A),
                gold = Color(0xFFF59E0B),
                sentBubbleStart = Color(0xFF0A84FF),
                sentBubbleEnd = Color(0xFF0066CC),
                sentBubbleText = Color(0xFFFFFFFF),
                receivedBubble = Color(0xFF14161A),
                receivedBubbleBorder = Color(0x14FFFFFF),
                receivedBubbleText = Color(0xFFF2F2F7),
                replySentBg = Color(0x29FFFFFF),
                replySentBorder = Color(0xB8FFFFFF),
                replyReceivedBg = Color(0x1A0A84FF),
                replyReceivedBorder = Color(0xFF0A84FF),
                tinySentBg = Color(0x2E0A84FF),
                tinySentBorder = Color(0x380A84FF),
                tinySentText = Color(0xA678B4FF),
                tinyReceivedBg = Color(0x0FFFFFFF),
                tinyReceivedBorder = Color(0x0DFFFFFF),
                tinyReceivedText = Color(0x66FFFFFF),
                reactionBg = Color(0xE81C1C1E),
                reactionBorder = Color(0x1EFFFFFF),
                reactionMineBg = Color(0x290A84FF),
                reactionMineBorder = Color(0x8C0A84FF),
                dateDividerBg = Color(0xCC141B26),
                dateDividerText = Color(0xFF94A3B8),
                unreadDividerLine = Color(0x590A84FF),
                searchHighlightBg = Color(0x66FFD60A),
                isDark = true,
                isAmoled = true,
                isLiquidGlass = isLiquidGlass,
            )

        isDark ->
            ChatPalette(
                chatBackground = Color(0xFF0A0F1A),
                headerBackground = if (isLiquidGlass) Color(0xC20D1526) else Color(0xE80E1626),
                headerBorder = Color(0x1FFFFFFF),
                surface = Color(0xFF131D2E),
                surface2 = Color(0xFF1B273B),
                surface3 = Color(0xFF26344B),
                pillBackground = if (isLiquidGlass) Color(0xCC182438) else Color(0xFF1B273B),
                pillBackgroundTop = if (isLiquidGlass) Color(0xE2243550) else Color(0xFF1B273B),
                pillBackgroundBottom = if (isLiquidGlass) Color(0xC2101A2B) else Color(0xFF1B273B),
                pillBorder = if (isLiquidGlass) Color(0x40FFFFFF) else Color(0x22FFFFFF),
                specularTop = if (isLiquidGlass) Color(0x7AFFFFFF) else Color(0x22FFFFFF),
                specularBottom = if (isLiquidGlass) Color(0x1EFFFFFF) else Color(0x22FFFFFF),
                divider = Color(0x1FFFFFFF),
                textPrimary = Color(0xFFF8FAFC),
                textSecondary = Color(0xFF94A3B8),
                textTertiary = Color(0xFF64748B),
                accent = Color(0xFF0A84FF),
                accentDark = Color(0xFF0066CC),
                green = Color(0xFF30D158),
                red = Color(0xFFFF453A),
                gold = Color(0xFFF59E0B),
                sentBubbleStart = Color(0xFF0A84FF),
                sentBubbleEnd = Color(0xFF0066CC),
                sentBubbleText = Color(0xFFFFFFFF),
                receivedBubble = Color(0xFF1E293B),
                receivedBubbleBorder = Color(0x14FFFFFF),
                receivedBubbleText = Color(0xFFF2F2F7),
                replySentBg = Color(0x29FFFFFF),
                replySentBorder = Color(0xB8FFFFFF),
                replyReceivedBg = Color(0x1A0A84FF),
                replyReceivedBorder = Color(0xFF0A84FF),
                tinySentBg = Color(0x2E0A84FF),
                tinySentBorder = Color(0x380A84FF),
                tinySentText = Color(0xA678B4FF),
                tinyReceivedBg = Color(0x0FFFFFFF),
                tinyReceivedBorder = Color(0x0DFFFFFF),
                tinyReceivedText = Color(0x66FFFFFF),
                reactionBg = Color(0xF01C2638),
                reactionBorder = Color(0x22FFFFFF),
                reactionMineBg = Color(0x290A84FF),
                reactionMineBorder = Color(0x8C0A84FF),
                dateDividerBg = Color(0xD9162133),
                dateDividerText = Color(0xFF94A3B8),
                unreadDividerLine = Color(0x590A84FF),
                searchHighlightBg = Color(0x66FFD60A),
                isDark = true,
                isAmoled = false,
                isLiquidGlass = isLiquidGlass,
            )

        else ->
            ChatPalette(
                chatBackground = Color(0xFFF8FAFC),
                headerBackground = if (isLiquidGlass) Color(0xD6FFFFFF) else Color(0xF2FFFFFF),
                headerBorder = Color(0x140F172A),
                surface = Color(0xFFFFFFFF),
                surface2 = Color(0xFFF2F2F7),
                surface3 = Color(0xFFE5E5EA),
                pillBackground = if (isLiquidGlass) Color(0xD8FFFFFF) else Color(0xFFF2F2F7),
                pillBackgroundTop = if (isLiquidGlass) Color(0xF5FFFFFF) else Color(0xFFF2F2F7),
                pillBackgroundBottom = if (isLiquidGlass) Color(0xC8F1F5F9) else Color(0xFFF2F2F7),
                pillBorder = if (isLiquidGlass) Color(0xA6FFFFFF) else Color(0x160F172A),
                specularTop = if (isLiquidGlass) Color(0xFFFFFFFF) else Color(0x160F172A),
                specularBottom = if (isLiquidGlass) Color(0x55CBD5E1) else Color(0x160F172A),
                divider = Color(0x140F172A),
                textPrimary = Color(0xFF1C1C1E),
                textSecondary = Color(0xFF8E8E93),
                textTertiary = Color(0xFFC7C7CC),
                accent = Color(0xFF0A84FF),
                accentDark = Color(0xFF0066CC),
                green = Color(0xFF22C55E),
                red = Color(0xFFFF3B30),
                gold = Color(0xFFD97706),
                sentBubbleStart = Color(0xFF0A84FF),
                sentBubbleEnd = Color(0xFF0066CC),
                sentBubbleText = Color(0xFFFFFFFF),
                receivedBubble = Color(0xFFFFFFFF),
                receivedBubbleBorder = Color(0x100F172A),
                receivedBubbleText = Color(0xFF1C1C1E),
                replySentBg = Color(0x29FFFFFF),
                replySentBorder = Color(0xB8FFFFFF),
                replyReceivedBg = Color(0x140A84FF),
                replyReceivedBorder = Color(0xFF0A84FF),
                tinySentBg = Color(0x1C0A84FF),
                tinySentBorder = Color(0x240A84FF),
                tinySentText = Color(0x8C0A84FF),
                tinyReceivedBg = Color(0x0A000000),
                tinyReceivedBorder = Color(0x0D000000),
                tinyReceivedText = Color(0x6B000000),
                reactionBg = Color(0xF5FFFFFF),
                reactionBorder = Color(0x140F172A),
                reactionMineBg = Color(0x240A84FF),
                reactionMineBorder = Color(0x8C0A84FF),
                dateDividerBg = Color(0xE8E2E8F0),
                dateDividerText = Color(0xFF475569),
                unreadDividerLine = Color(0x590A84FF),
                searchHighlightBg = Color(0x66FFD60A),
                isDark = false,
                isAmoled = false,
                isLiquidGlass = isLiquidGlass,
            )
    }

/**
 * Resolves optional developer custom bubble color/gradient tokens into a Compose [Brush].
 */
fun resolveDevBubbleBrush(token: String?): Brush? {
    val clean = token?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: return null
    val normalized = clean.removePrefix("fx:")
    return when {
        normalized == "grad_sunset" || normalized == "sunset" ->
            Brush.linearGradient(listOf(Color(0xFFF97316), Color(0xFFE11D48), Color(0xFF9333EA)))
        normalized == "grad_ocean" || normalized == "ocean" ->
            Brush.linearGradient(listOf(Color(0xFF0284C7), Color(0xFF0D9488), Color(0xFF2563EB)))
        normalized == "grad_aurora" || normalized == "aurora" ->
            Brush.linearGradient(listOf(Color(0xFF10B981), Color(0xFF6366F1), Color(0xFFEC4899)))
        normalized == "grad_gold" || normalized == "gold" || normalized == "royal_gold" ->
            Brush.linearGradient(listOf(Color(0xFFB45309), Color(0xFFF59E0B), Color(0xFFFDE047)))
        normalized == "grad_cyber" ->
            Brush.linearGradient(listOf(Color(0xFF7C3AED), Color(0xFFEC4899), Color(0xFF06B6D4)))
        normalized == "wave_mint" || normalized == "emerald" || normalized == "green" ->
            Brush.linearGradient(listOf(Color(0xFF0D9488), Color(0xFF10B981), Color(0xFF34D399)))
        normalized == "wave_rose" || normalized == "crimson" || normalized == "rose" || normalized == "red" ->
            Brush.linearGradient(listOf(Color(0xFFDB2777), Color(0xFFF43F5E), Color(0xFFFB7185)))
        normalized == "wave_indigo" || normalized == "purple" || normalized == "violet" || normalized == "plasma_violet" ->
            Brush.linearGradient(listOf(Color(0xFF4338CA), Color(0xFF6366F1), Color(0xFF818CF8)))
        normalized == "glass_prism" ->
            Brush.linearGradient(listOf(Color(0xE638BDF8), Color(0xE0A855F7), Color(0xE6F472B6)))
        normalized == "pulse_ember" ->
            Brush.linearGradient(listOf(Color(0xFF9A3412), Color(0xFFEA580C), Color(0xFFF97316)))
        normalized == "obsidian" || normalized == "midnight" ->
            Brush.linearGradient(listOf(Color(0xFF1E293B), Color(0xFF0F172A)))
        clean.startsWith("#") -> {
            runCatching {
                val parsed = Color(android.graphics.Color.parseColor(clean))
                Brush.linearGradient(listOf(parsed, parsed.copy(alpha = 0.92f)))
            }.getOrNull()
        }
        else -> null
    }
}
