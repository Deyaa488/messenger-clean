package app.getknit.knit.ui.home

import android.content.Context

/**
 * Temporary feature flag gating the native Jetpack Compose Home Screen (conversations list /
 * first-entry UI replacing `#sidebar`) during Phases 1–4.
 *
 * Defaults to `true` so the native Compose home screen opens immediately when launching the app,
 * and can be toggled in `knit_dev_local` (`native_home_enabled`) for A/B comparison.
 * Removed in Phase 5 after full phone verification and archival of legacy HTML `#sidebar`.
 */
object NativeHomeFeatureFlag {
    private const val PREFS_NAME = "knit_dev_local"
    private const val KEY_ENABLED = "native_home_enabled"

    fun isEnabled(context: Context): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_ENABLED, true)
    }

    fun setEnabled(
        context: Context,
        enabled: Boolean,
    ) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ENABLED, enabled)
            .apply()
    }
}
