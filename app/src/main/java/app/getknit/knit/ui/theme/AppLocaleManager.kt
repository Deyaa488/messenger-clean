package app.getknit.knit.ui.theme

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

/**
 * Manages manual in-app language selection ("ar" or "en") independent of the device's system
 * locale, applying changes immediately across both WebView and native Compose screens via
 * [languageFlow] without requiring an Activity restart.
 */
object AppLocaleManager {
    private const val PREFS_NAME = "knit_app_locale"
    private const val KEY_LANG = "lang"

    const val LANG_AR = "ar"
    const val LANG_EN = "en"

    private val _languageFlow = MutableStateFlow(LANG_AR)
    val languageFlow: StateFlow<String> = _languageFlow.asStateFlow()

    fun normalize(raw: String?): String =
        when (raw?.trim()?.lowercase(Locale.ROOT)?.substringBefore('-')?.substringBefore('_')) {
            LANG_EN -> LANG_EN
            else -> LANG_AR
        }

    fun getLanguage(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val lang = normalize(prefs.getString(KEY_LANG, LANG_AR))
        if (_languageFlow.value != lang) {
            _languageFlow.value = lang
        }
        return lang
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
        val locale = Locale.forLanguageTag(normalized)
        Locale.setDefault(locale)
        _languageFlow.value = normalized
        return normalized
    }

    fun wrapContext(
        base: Context,
        explicitLang: String? = null,
    ): Context {
        val lang = explicitLang?.let(::normalize) ?: getLanguage(base)
        val locale = Locale.forLanguageTag(lang)
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        config.setLayoutDirection(locale)
        return base.createConfigurationContext(config)
    }

    fun applyImmediately(
        context: Context,
        lang: String,
    ): String = setLanguage(context, lang)

    fun applyAndRecreate(
        activity: Activity,
        lang: String,
    ) {
        applyImmediately(activity, lang)
    }
}
