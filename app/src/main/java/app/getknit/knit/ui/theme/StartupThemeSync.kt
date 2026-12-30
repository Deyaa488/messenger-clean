package app.getknit.knit.ui.theme

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color

/**
 * Synchronous, zero-lag theme surface color helper used at cold start (Activity window + WebView)
 * so launching from RAM never flashes white in Dark/AMOLED mode or black in Light mode.
 */
object StartupThemeSync {
    private const val PREFS = "knit_ui_theme_sync"
    private const val KEY_THEME = "theme"
    private const val KEY_AMOLED = "amoled"

    private const val COLOR_LIGHT = Color.WHITE
    private val COLOR_DARK = Color.parseColor("#0F172A")
    private const val COLOR_AMOLED = Color.BLACK

    fun saveTheme(
        context: Context,
        isDark: Boolean,
    ) {
        context
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_THEME, if (isDark) "dark" else "light")
            .apply()
    }

    fun saveThemeMode(
        context: Context,
        mode: ThemeMode,
    ) {
        val raw =
            when (mode) {
                ThemeMode.Dark -> "dark"
                ThemeMode.Light -> "light"
                ThemeMode.System -> "system"
            }
        context
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_THEME, raw)
            .apply()
    }

    fun saveAmoled(
        context: Context,
        enabled: Boolean,
    ) {
        context
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_AMOLED, enabled)
            .apply()
    }

    fun isDarkPreferred(context: Context): Boolean {
        val saved = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_THEME, null)
        return when (saved) {
            "dark" -> true
            "light" -> false
            else ->
                (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                    Configuration.UI_MODE_NIGHT_YES
        }
    }

    fun isAmoledPreferred(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_AMOLED, false)

    fun resolveSurfaceColor(context: Context): Int =
        if (!isDarkPreferred(context)) {
            COLOR_LIGHT
        } else if (isAmoledPreferred(context)) {
            COLOR_AMOLED
        } else {
            COLOR_DARK
        }
}
