package app.getknit.knit.data

import android.content.SharedPreferences

/**
 * Persists explicit user pin/unpin choices per conversation so unpinning the Community ("nearby")
 * room stays permanently unpinned across full app restarts instead of reverting to hardcoded true.
 */
class ConversationPinStore(
    private val prefs: SharedPreferences,
) {
    private fun keyFor(conversationId: String): String = "pin_$conversationId"

    fun isPinned(
        conversationId: String,
        defaultPinned: Boolean,
    ): Boolean {
        val key = keyFor(conversationId)
        return if (prefs.contains(key)) {
            prefs.getBoolean(key, defaultPinned)
        } else {
            defaultPinned
        }
    }

    fun setPinned(
        conversationId: String,
        pinned: Boolean,
    ) {
        prefs.edit().putBoolean(keyFor(conversationId), pinned).commit()
    }
}
