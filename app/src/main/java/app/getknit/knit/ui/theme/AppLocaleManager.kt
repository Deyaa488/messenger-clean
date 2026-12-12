package app.getknit.knit.ui.theme

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.os.Handler
import android.os.Looper
import java.util.Locale

/**
 * Manages manual in-app language selection ("ar" or "en") independent of the device's system
 * locale, preventing unintended fallback to other system locales (such as French) on native
 * Compose settings screens and calls.
 */
object AppLocaleManager {
    private const val PREFS_NAME = "knit_app_locale"
    private const val KEY_LANG = "lang"

    const val LANG_AR = "ar"
    const val LANG_EN = "en"

    fun normalize(raw: String?): String =
        when (raw?.trim()?.lowercase(Locale.ROOT)?.substringBefore('-')?.substringBefore('_')) {
            LANG_EN -> LANG_EN
            else -> LANG_AR
        }

    fun getLanguage(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return normalize(prefs.getString(KEY_LANG, LANG_AR))
    }

    fun setLanguage(
        context: Context,
        lang: String,
    ): String {
        val normalized = normalize(lang)
        context
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LANG, normalized)
            .commit()
        return normalized
    }

    fun wrapContext(base: Context): Context {
        val lang = getLanguage(base)
        val locale = Locale.forLanguageTag(lang)
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        config.setLayoutDirection(locale)
        return base.createConfigurationContext(config)
    }

    fun applyAndRecreate(
        activity: Activity,
        lang: String,
    ) {
        val normalized = setLanguage(activity, lang)
        val locale = Locale.forLanguageTag(normalized)
        Locale.setDefault(locale)
        Handler(Looper.getMainLooper()).post {
            runCatching {
                activity.recreate()
            }
        }
    }
}
