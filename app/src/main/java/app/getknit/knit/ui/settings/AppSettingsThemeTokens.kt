package app.getknit.knit.ui.settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color

/**
 * Exact visual palette tokens mirrored from `app/src/main/assets/web/index.html`
 * for Light, Dark, AMOLED True Black, and Liquid Glass surfaces.
 */
@Immutable
data class AppSettingsPalette(
    val background: Color,
    val headerBackground: Color,
    val cardBackground: Color,
    val cardBorder: Color,
    val divider: Color,
    val surface2: Color,
    val surface3: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val accent: Color,
    val accentContainer: Color,
    val green: Color,
    val red: Color,
    val redContainer: Color,
    val toggleOffTrack: Color,
    val toggleThumb: Color,
)

object AppSettingsPalettes {
    val Accent = Color(0xFF0A84FF)
    val Green = Color(0xFF30D158)
    val Red = Color(0xFFFF453A)

    val Light =
        AppSettingsPalette(
            background = Color(0xFFF5F5F7),
            headerBackground = Color(0xFFFFFFFF),
            cardBackground = Color(0xFFFFFFFF),
            cardBorder = Color(0x14000000),
            divider = Color(0x12000000),
            surface2 = Color(0xFFF2F2F7),
            surface3 = Color(0xFFE5E5EA),
            textPrimary = Color(0xFF1C1C1E),
            textSecondary = Color(0xFF8E8E93),
            textTertiary = Color(0xFFC7C7CC),
            accent = Accent,
            accentContainer = Color(0x1A0A84FF),
            green = Green,
            red = Red,
            redContainer = Color(0x16FF453A),
            toggleOffTrack = Color(0xFFD1D1D6),
            toggleThumb = Color(0xFFFFFFFF),
        )

    val Dark =
        AppSettingsPalette(
            background = Color(0xFF000000),
            headerBackground = Color(0xFF1C1C1E),
            cardBackground = Color(0xFF262629),
            cardBorder = Color(0x14FFFFFF),
            divider = Color(0x14FFFFFF),
            surface2 = Color(0xFF2C2C2E),
            surface3 = Color(0xFF3A3A3C),
            textPrimary = Color(0xFFF2F2F7),
            textSecondary = Color(0xFF98989D),
            textTertiary = Color(0xFF5A5A5E),
            accent = Accent,
            accentContainer = Color(0x260A84FF),
            green = Green,
            red = Red,
            redContainer = Color(0x24FF453A),
            toggleOffTrack = Color(0xFF3A3A3C),
            toggleThumb = Color(0xFFFFFFFF),
        )

    val Amoled =
        AppSettingsPalette(
            background = Color(0xFF000000),
            headerBackground = Color(0xFF0B0B0D),
            cardBackground = Color(0xFF141416),
            cardBorder = Color(0x17FFFFFF),
            divider = Color(0x14FFFFFF),
            surface2 = Color(0xFF141416),
            surface3 = Color(0xFF1E1E22),
            textPrimary = Color(0xFFF5F5F7),
            textSecondary = Color(0xFF98989D),
            textTertiary = Color(0xFF5A5A5E),
            accent = Accent,
            accentContainer = Color(0x280A84FF),
            green = Green,
            red = Red,
            redContainer = Color(0x24FF453A),
            toggleOffTrack = Color(0xFF2C2C2E),
            toggleThumb = Color(0xFFFFFFFF),
        )
}

@Composable
fun rememberAnimatedAppSettingsPalette(
    isDark: Boolean,
    isAmoled: Boolean,
    isLiquidGlass: Boolean,
): AppSettingsPalette {
    val target =
        when {
            !isDark -> AppSettingsPalettes.Light
            isAmoled -> AppSettingsPalettes.Amoled
            else -> AppSettingsPalettes.Dark
        }
    val glassAdjusted =
        if (!isLiquidGlass) {
            target
        } else if (!isDark) {
            target.copy(
                cardBackground = Color(0xEBFFFFFF),
                cardBorder = Color(0x220A84FF),
            )
        } else {
            target.copy(
                cardBackground = if (isAmoled) Color(0xE0141416) else Color(0xE0262629),
                cardBorder = Color(0x26FFFFFF),
            )
        }

    val spec = tween<Color>(durationMillis = 220)
    val bg by animateColorAsState(glassAdjusted.background, spec, label = "settingsBg")
    val headerBg by animateColorAsState(glassAdjusted.headerBackground, spec, label = "settingsHeaderBg")
    val cardBg by animateColorAsState(glassAdjusted.cardBackground, spec, label = "settingsCardBg")
    val cardBorder by animateColorAsState(glassAdjusted.cardBorder, spec, label = "settingsCardBorder")
    val surface2 by animateColorAsState(glassAdjusted.surface2, spec, label = "settingsSurface2")
    val textPrimary by animateColorAsState(glassAdjusted.textPrimary, spec, label = "settingsTextPrimary")
    val textSecondary by animateColorAsState(glassAdjusted.textSecondary, spec, label = "settingsTextSecondary")

    return glassAdjusted.copy(
        background = bg,
        headerBackground = headerBg,
        cardBackground = cardBg,
        cardBorder = cardBorder,
        surface2 = surface2,
        textPrimary = textPrimary,
        textSecondary = textSecondary,
    )
}
