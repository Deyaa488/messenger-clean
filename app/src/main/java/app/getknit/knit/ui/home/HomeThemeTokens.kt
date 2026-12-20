package app.getknit.knit.ui.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/**
 * Pixel-accurate color and specular glass tokens mirroring `index.html` `#sidebar`
 * across all 4 app themes:
 * - Light
 * - Dark (Wavon Black & Electric Blue)
 * - Dark AMOLED True Black
 * - Liquid Glass (floating translucent capsules with specular highlights & layered depth)
 */
@Immutable
data class HomePalette(
    val background: Color,
    val headerBackground: Color,
    val surface: Color,
    val surface2: Color,
    val pillBackground: Color,
    val pillBackgroundTop: Color,
    val pillBackgroundBottom: Color,
    val pillBorder: Color,
    val outerBorder: Color,
    val specularTop: Color,
    val specularBottom: Color,
    val divider: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val accent: Color,
    val accentContainer: Color,
    val green: Color,
    val red: Color,
    val gold: Color,
    val activeTabBg: Color,
    val activeTabText: Color,
    val activeRowBg: Color,
    val activeRowBorder: Color,
    val scrubPillBg: Color,
    val scrubPillDangerBg: Color,
    val menuBg: Color,
    val menuScrim: Color,
    val isDark: Boolean,
    val isLiquidGlass: Boolean,
) {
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
fun rememberHomePalette(
    isDark: Boolean,
    isAmoled: Boolean,
    isLiquidGlass: Boolean,
): HomePalette =
    when {
        isDark && isAmoled ->
            HomePalette(
                background = Color(0xFF000000),
                headerBackground = if (isLiquidGlass) Color(0xBB05080F) else Color(0xFF000000),
                surface = Color(0xFF080C12),
                surface2 = Color(0xFF111824),
                pillBackground = if (isLiquidGlass) Color(0xCC111927) else Color(0xFF111824),
                pillBackgroundTop = if (isLiquidGlass) Color(0xE01C283C) else Color(0xFF111824),
                pillBackgroundBottom = if (isLiquidGlass) Color(0xC20B111C) else Color(0xFF111824),
                pillBorder = if (isLiquidGlass) Color(0x38FFFFFF) else Color(0x1EFFFFFF),
                outerBorder = if (isLiquidGlass) Color(0x55000000) else Color(0x12FFFFFF),
                specularTop = if (isLiquidGlass) Color(0x70FFFFFF) else Color(0x1EFFFFFF),
                specularBottom = if (isLiquidGlass) Color(0x1AFFFFFF) else Color(0x1EFFFFFF),
                divider = Color(0x1EFFFFFF),
                textPrimary = Color(0xFFF1F5F9),
                textSecondary = Color(0xFF94A3B8),
                textTertiary = Color(0xFF64748B),
                accent = Color(0xFF389BFF),
                accentContainer = Color(0x28389BFF),
                green = Color(0xFF30D158),
                red = Color(0xFFFF453A),
                gold = Color(0xFFF59E0B),
                activeTabBg = if (isLiquidGlass) Color(0xFF0A84FF) else Color(0xFFF1F5F9),
                activeTabText = if (isLiquidGlass) Color(0xFFFFFFFF) else Color(0xFF000000),
                activeRowBg = if (isLiquidGlass) Color(0x28FFFFFF) else Color(0x1A389BFF),
                activeRowBorder = if (isLiquidGlass) Color(0x38FFFFFF) else Color(0x2E389BFF),
                scrubPillBg = if (isLiquidGlass) Color(0x38389BFF) else Color(0x26389BFF),
                scrubPillDangerBg = Color(0x2EFF453A),
                menuBg = if (isLiquidGlass) Color(0xE6101827) else Color(0xFF111824),
                menuScrim = Color(0x7A000000),
                isDark = true,
                isLiquidGlass = isLiquidGlass,
            )

        isDark ->
            HomePalette(
                background = Color(0xFF070C15),
                headerBackground = if (isLiquidGlass) Color(0xBA0A111D) else Color(0xFF0B1220),
                surface = Color(0xFF0F172A),
                surface2 = Color(0xFF162133),
                pillBackground = if (isLiquidGlass) Color(0xCC182438) else Color(0xFF162133),
                pillBackgroundTop = if (isLiquidGlass) Color(0xE2243550) else Color(0xFF162133),
                pillBackgroundBottom = if (isLiquidGlass) Color(0xC2101A2B) else Color(0xFF162133),
                pillBorder = if (isLiquidGlass) Color(0x40FFFFFF) else Color(0x22FFFFFF),
                outerBorder = if (isLiquidGlass) Color(0x55000000) else Color(0x12FFFFFF),
                specularTop = if (isLiquidGlass) Color(0x7AFFFFFF) else Color(0x22FFFFFF),
                specularBottom = if (isLiquidGlass) Color(0x1EFFFFFF) else Color(0x22FFFFFF),
                divider = Color(0x1FFFFFFF),
                textPrimary = Color(0xFFF8FAFC),
                textSecondary = Color(0xFF94A3B8),
                textTertiary = Color(0xFF64748B),
                accent = Color(0xFF389BFF),
                accentContainer = Color(0x2B389BFF),
                green = Color(0xFF30D158),
                red = Color(0xFFFF453A),
                gold = Color(0xFFF59E0B),
                activeTabBg = if (isLiquidGlass) Color(0xFF0A84FF) else Color(0xFFF8FAFC),
                activeTabText = if (isLiquidGlass) Color(0xFFFFFFFF) else Color(0xFF070C15),
                activeRowBg = if (isLiquidGlass) Color(0x26FFFFFF) else Color(0x1A389BFF),
                activeRowBorder = if (isLiquidGlass) Color(0x3DFFFFFF) else Color(0x2E389BFF),
                scrubPillBg = if (isLiquidGlass) Color(0x38389BFF) else Color(0x28389BFF),
                scrubPillDangerBg = Color(0x2EFF453A),
                menuBg = if (isLiquidGlass) Color(0xE8131E30) else Color(0xFF131D2E),
                menuScrim = Color(0x70000000),
                isDark = true,
                isLiquidGlass = isLiquidGlass,
            )

        else ->
            HomePalette(
                background = Color(0xFFFFFFFF),
                headerBackground = if (isLiquidGlass) Color(0xCCFFFFFF) else Color(0xFFF8FAFC),
                surface = Color(0xFFFFFFFF),
                surface2 = Color(0xFFF1F5F9),
                pillBackground = if (isLiquidGlass) Color(0xD8FFFFFF) else Color(0xFFF1F5F9),
                pillBackgroundTop = if (isLiquidGlass) Color(0xF5FFFFFF) else Color(0xFFF1F5F9),
                pillBackgroundBottom = if (isLiquidGlass) Color(0xC8F1F5F9) else Color(0xFFF1F5F9),
                pillBorder = if (isLiquidGlass) Color(0xA6FFFFFF) else Color(0x160F172A),
                outerBorder = if (isLiquidGlass) Color(0x180F172A) else Color(0x100F172A),
                specularTop = if (isLiquidGlass) Color(0xFFFFFFFF) else Color(0x160F172A),
                specularBottom = if (isLiquidGlass) Color(0x55CBD5E1) else Color(0x160F172A),
                divider = Color(0x140F172A),
                textPrimary = Color(0xFF0F172A),
                textSecondary = Color(0xFF64748B),
                textTertiary = Color(0xFF94A3B8),
                accent = Color(0xFF0A84FF),
                accentContainer = Color(0x1F0A84FF),
                green = Color(0xFF22C55E),
                red = Color(0xFFFF3B30),
                gold = Color(0xFFD97706),
                activeTabBg = if (isLiquidGlass) Color(0xFF0A84FF) else Color(0xFF0F172A),
                activeTabText = Color(0xFFFFFFFF),
                activeRowBg = if (isLiquidGlass) Color(0xD9FFFFFF) else Color(0x140A84FF),
                activeRowBorder = if (isLiquidGlass) Color(0xAAFFFFFF) else Color(0x280A84FF),
                scrubPillBg = if (isLiquidGlass) Color(0x240A84FF) else Color(0x1F0A84FF),
                scrubPillDangerBg = Color(0x20FF3B30),
                menuBg = if (isLiquidGlass) Color(0xEBFFFFFF) else Color(0xFFFFFFFF),
                menuScrim = Color(0x42080C14),
                isDark = false,
                isLiquidGlass = isLiquidGlass,
            )
    }
