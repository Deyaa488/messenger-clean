package app.getknit.knit.ui.mediaeditor

import android.content.Context

/**
 * Temporary feature flag gating the native Jetpack Compose Media Editor during Phases 1–4.
 *
 * Defaults to `true` (native Compose editor active) and can be toggled via `knit_dev_local`
 * (`native_media_editor_enabled`) for instant A/B comparison or fallback during testing.
 * Removed completely in Phase 5 once the legacy HTML `#mediaEditorModal` is archived and deleted.
 */
object NativeMediaEditorFeatureFlag {
    private const val PREFS_NAME = "knit_dev_local"
    private const val KEY_ENABLED = "native_media_editor_enabled"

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
