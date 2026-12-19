package app.getknit.knit.data.settings

import android.content.Context

/**
 * TEMPORARY development & comparison feature flag for the native Compose Settings screen migration.
 *
 * Allows instant rollback to the legacy HTML `#settingsModal` while building and comparing
 * Phases 1–4. This file and all references to it are scheduled for permanent removal in Phase 5
 * once the native Settings screen is verified across Light, Dark, and AMOLED modes.
 */
object NativeSettingsFeatureFlag {
    private const val PREFS_NAME = "wavon_native_settings_flag_tmp"
    private const val KEY_OVERRIDE = "use_native_settings_override"

    /**
     * Default flag value. Kept `false` during Phase 1–3 until `AppSettingsScreen` is fully wired
     * in Phase 4, then flipped to `true` for comparison before permanent deletion in Phase 5.
     */
    const val DEFAULT_ENABLED: Boolean = false

    fun isEnabled(context: Context): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return if (prefs.contains(KEY_OVERRIDE)) {
            prefs.getBoolean(KEY_OVERRIDE, DEFAULT_ENABLED)
        } else {
            DEFAULT_ENABLED
        }
    }

    fun setOverride(
        context: Context,
        enabled: Boolean,
    ) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_OVERRIDE, enabled)
            .apply()
    }

    fun clearOverride(context: Context) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_OVERRIDE)
            .apply()
    }
}
