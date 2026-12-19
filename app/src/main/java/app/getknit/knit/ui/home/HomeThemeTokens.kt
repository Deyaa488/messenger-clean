package app.getknit.knit.ui.home

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * Pixel-accurate color tokens mirroring `index.html` `#sidebar` across all 4 app themes:
 * - Light
 * - Dark (Wavon Black & Electric Blue)
 * - Dark AMOLED True Black
 * - Liquid Glass (floating translucent capsules)
 */
@Immutable
data class HomePalette(
    val background: Color,
    val headerBackground: Color,
    val surface: Color,
    val surface2: Color,
    val pillBackground: Color,
    val pillBorder: Color,
    val divider: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val accent: Color,
    val accentContainer: Color,
    val green: Color,
    val red: Color,
    val activeTabBg: Color,
    val activeTabText: Color,
    val isLiquidGlass: Boolean,
)

@Composable
fun rememberHomePalette(
    isDark: Boolean,
    isAmoled: Boolean,
    isLiquidGlass: Boolean,
): HomePalette =
    when {
        isDark && isAmoled ->
            HomePalette(
                background = Color(0xFF000000),
                headerBackground = if (isLiquidGlass) Color(0xCC000000) else Color(0xFF000000),
                surface = Color(0xFF080C12),
                surface2 = Color(0xFF111824),
                pillBackground = if (isLiquidGlass) Color(0xCC111927) else Color(0xFF111824),
                pillBorder = if (isLiquidGlass) Color(0x38FFFFFF) else Color(0x1EFFFFFF),
                divider = Color(0x1EFFFFFF),
                textPrimary = Color(0xFFF1F5F9),
                textSecondary = Color(0xFF94A3B8),
                textTertiary = Color(0xFF64748B),
                accent = Color(0xFF389BFF),
                accentContainer = Color(0x28389BFF),
                green = Color(0xFF30D158),
                red = Color(0xFFFF453A),
                activeTabBg = Color(0xFFF1F5F9),
                activeTabText = Color(0xFF000000),
                isLiquidGlass = isLiquidGlass,
            )

        isDark ->
            HomePalette(
                background = Color(0xFF070C15),
                headerBackground = if (isLiquidGlass) Color(0xCC0A111D) else Color(0xFF0B1220),
                surface = Color(0xFF0F172A),
                surface2 = Color(0xFF162133),
                pillBackground = if (isLiquidGlass) Color(0xCC182438) else Color(0xFF162133),
                pillBorder = if (isLiquidGlass) Color(0x40FFFFFF) else Color(0x22FFFFFF),
                divider = Color(0x1FFFFFFF),
                textPrimary = Color(0xFFF8FAFC),
                textSecondary = Color(0xFF94A3B8),
                textTertiary = Color(0xFF64748B),
                accent = Color(0xFF389BFF),
                accentContainer = Color(0x2B389BFF),
                green = Color(0xFF30D158),
                red = Color(0xFFFF453A),
                activeTabBg = Color(0xFFF8FAFC),
                activeTabText = Color(0xFF070C15),
                isLiquidGlass = isLiquidGlass,
            )

        else ->
            HomePalette(
                background = Color(0xFFFFFFFF),
                headerBackground = if (isLiquidGlass) Color(0xD8FFFFFF) else Color(0xFFF8FAFC),
                surface = Color(0xFFFFFFFF),
                surface2 = Color(0xFFF1F5F9),
                pillBackground = if (isLiquidGlass) Color(0xD8FFFFFF) else Color(0xFFF1F5F9),
                pillBorder = if (isLiquidGlass) Color(0x99FFFFFF) else Color(0x160F172A),
                divider = Color(0x140F172A),
                textPrimary = Color(0xFF0F172A),
                textSecondary = Color(0xFF64748B),
                textTertiary = Color(0xFF94A3B8),
                accent = Color(0xFF0A84FF),
                accentContainer = Color(0x1F0A84FF),
                green = Color(0xFF22C55E),
                red = Color(0xFFFF3B30),
                activeTabBg = Color(0xFF0F172A),
                activeTabText = Color(0xFFFFFFFF),
                isLiquidGlass = isLiquidGlass,
            )
    }
