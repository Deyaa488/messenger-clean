package app.getknit.knit.data

import android.content.Context

/**
 * Wire-compatible Delete-for-Everyone control codec (`\u2063DEL:<targetMsgId>\u2063`) and
 * persistent tombstone store.
 *
 * Security / ownership rule:
 * Because Knit is a decentralized E2EE mesh without a central server, ONLY the original sender of
 * a message can delete it for everyone (`requesterNodeId == originalSenderNodeId`). Every peer
 * enforces this check locally so no other user can forge a delete against someone else's message.
 * Because the control frame travels over the exact same mesh/Bluetooth/Wi-Fi/Relay spool as normal
 * messages, offline peers automatically receive and apply the deletion as soon as they reconnect.
 */
object DeleteForEveryoneCodec {
    private val WIRE_REGEX = Regex("^\\u2063DEL:([^\\u2063\\s]{1,128})\\u2063$")

    fun isDeleteControl(raw: String): Boolean = raw.startsWith("\u2063DEL:") && raw.endsWith("\u2063")

    fun encode(targetMessageId: String): String = "\u2063DEL:${targetMessageId.trim()}\u2063"

    fun decodeTargetId(raw: String): String? = WIRE_REGEX.matchEntire(raw.trim())?.groupValues?.get(1)

    fun canDeleteForEveryone(
        requesterNodeId: String,
        originalSenderNodeId: String,
    ): Boolean = requesterNodeId.isNotBlank() && requesterNodeId == originalSenderNodeId
}

class DeletedMessagesStore(
    context: Context,
) {
    private val prefs = context.getSharedPreferences("knit_deleted_for_everyone_v1", Context.MODE_PRIVATE)
    private val lock = Any()

    fun markDeleted(messageId: String) {
        if (messageId.isBlank()) return
        synchronized(lock) {
            val current = prefs.getStringSet(KEY_IDS, emptySet()).orEmpty().toMutableSet()
            if (current.add(messageId)) {
                prefs.edit().putStringSet(KEY_IDS, current).apply()
            }
        }
    }

    fun isDeleted(messageId: String): Boolean =
        synchronized(lock) {
            messageId in prefs.getStringSet(KEY_IDS, emptySet()).orEmpty()
        }

    fun allDeletedIds(): Set<String> =
        synchronized(lock) {
            prefs.getStringSet(KEY_IDS, emptySet()).orEmpty().toSet()
        }

    companion object {
        private const val KEY_IDS = "deleted_msg_ids"
    }
}
