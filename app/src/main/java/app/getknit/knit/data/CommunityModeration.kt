package app.getknit.knit.data

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Strict two-tier Community moderation engine + wire codec (`\u2063MOD:...\u2063`).
 *
 * Hierarchy (ZERO escalation possible):
 * - Tier 1: Developer ONLY (the holder of the secret code). Exclusively authorized to `PROMOTE`
 *   and `DEMOTE` moderators and view the moderation audit log.
 * - Tier 2: Moderator (Copper Shield). Exclusively authorized to:
 *     (a) Mute a member in Community for a fixed duration in `{4, 8, 24, 72}` hours (auto-expires).
 *     (b) Pin / Unpin messages in Community/groups.
 *   Moderators can NEVER promote/demote anyone or mute the developer.
 */
object CommunityModerationCodec {
    val ALLOWED_MUTE_HOURS = setOf(4, 8, 24, 72)

    private val WIRE_REGEX = Regex("^\\u2063MOD:([A-Z]+):([^\\u2063]{1,220})\\u2063$")

    sealed class Command {
        data class Promote(
            val targetNodeId: String,
        ) : Command()

        data class Demote(
            val targetNodeId: String,
        ) : Command()

        data class Mute(
            val targetNodeId: String,
            val durationHours: Int,
            val expiresAtMs: Long,
        ) : Command()

        data class Pin(
            val conversationId: String,
            val messageId: String,
        ) : Command()

        data class Unpin(
            val conversationId: String,
            val messageId: String,
        ) : Command()
    }

    fun isModControl(raw: String): Boolean = raw.startsWith("\u2063MOD:") && raw.endsWith("\u2063")

    fun encode(cmd: Command): String =
        when (cmd) {
            is Command.Promote -> "\u2063MOD:PROMOTE:${sanitizeId(cmd.targetNodeId)}\u2063"
            is Command.Demote -> "\u2063MOD:DEMOTE:${sanitizeId(cmd.targetNodeId)}\u2063"
            is Command.Mute -> {
                val h = if (cmd.durationHours in ALLOWED_MUTE_HOURS) cmd.durationHours else 4
                "\u2063MOD:MUTE:${sanitizeId(cmd.targetNodeId)}|$h|${cmd.expiresAtMs}\u2063"
            }
            is Command.Pin -> "\u2063MOD:PIN:${sanitizeId(cmd.conversationId)}|${sanitizeId(cmd.messageId)}\u2063"
            is Command.Unpin -> "\u2063MOD:UNPIN:${sanitizeId(cmd.conversationId)}|${sanitizeId(cmd.messageId)}\u2063"
        }

    fun decode(raw: String): Command? {
        val m = WIRE_REGEX.matchEntire(raw.trim()) ?: return null
        val op = m.groupValues[1]
        val payload = m.groupValues[2]
        return when (op) {
            "PROMOTE" -> payload.takeIf { it.isNotBlank() }?.let { Command.Promote(it) }
            "DEMOTE" -> payload.takeIf { it.isNotBlank() }?.let { Command.Demote(it) }
            "MUTE" -> {
                val parts = payload.split("|")
                if (parts.size < 3) return null
                val target = parts[0].trim()
                val hours = parts[1].toIntOrNull() ?: return null
                val expires = parts[2].toLongOrNull() ?: return null
                if (target.isBlank() || hours !in ALLOWED_MUTE_HOURS || expires <= 0L) return null
                Command.Mute(target, hours, expires)
            }
            "PIN" -> {
                val parts = payload.split("|")
                if (parts.size < 2) return null
                val conv = parts[0].trim()
                val msgId = parts[1].trim()
                if (conv.isBlank() || msgId.isBlank()) null else Command.Pin(conv, msgId)
            }
            "UNPIN" -> {
                val parts = payload.split("|")
                if (parts.size < 2) return null
                val conv = parts[0].trim()
                val msgId = parts[1].trim()
                if (conv.isBlank() || msgId.isBlank()) null else Command.Unpin(conv, msgId)
            }
            else -> null
        }
    }

    private fun sanitizeId(s: String): String = s.replace("|", "").replace("\u2063", "").trim()
}

@Serializable
data class MuteRecord(
    val targetNodeId: String,
    val mutedByNodeId: String,
    val durationHours: Int,
    val expiresAtMs: Long,
)

@Serializable
data class ModLogEntry(
    val ts: Long,
    val actorNodeId: String,
    val actorName: String,
    val action: String,
    val targetId: String,
    val detail: String = "",
)

@Serializable
data class ModerationSnapshot(
    val developerNodeId: String? = null,
    val moderators: Set<String> = emptySet(),
    val mutes: Map<String, MuteRecord> = emptyMap(),
    val pinnedByConv: Map<String, List<String>> = emptyMap(),
    val auditLog: List<ModLogEntry> = emptyList(),
)

interface ModerationStorage {
    fun load(): String?

    fun save(json: String)
}

class SharedPrefsModerationStorage(
    context: Context,
) : ModerationStorage {
    private val prefs = context.getSharedPreferences("knit_community_moderation_v1", Context.MODE_PRIVATE)

    override fun load(): String? = prefs.getString("state_json", null)

    override fun save(json: String) {
        prefs.edit().putString("state_json", json).apply()
    }
}

/**
 * Stateful, thread-safe Community moderation policy enforcer.
 * Enforces strict 2-tier authority, automatic mute expiry, message pinning, and developer-only audit logging.
 */
class CommunityModerationEngine(
    private val storage: ModerationStorage,
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val lock = Any()

    @Volatile
    private var state: ModerationSnapshot =
        storage.load()?.let { raw ->
            runCatching { json.decodeFromString<ModerationSnapshot>(raw) }.getOrNull()
        } ?: ModerationSnapshot()

    fun setDeveloperNodeId(nodeId: String) {
        if (nodeId.isBlank()) return
        synchronized(lock) {
            if (state.developerNodeId != nodeId) {
                state = state.copy(developerNodeId = nodeId)
                persistLocked()
            }
        }
    }

    fun isDeveloper(nodeId: String?): Boolean = !nodeId.isNullOrBlank() && state.developerNodeId == nodeId

    fun isModerator(nodeId: String?): Boolean = !nodeId.isNullOrBlank() && nodeId in state.moderators

    fun canModerate(nodeId: String?): Boolean = isDeveloper(nodeId) || isModerator(nodeId)

    /** Returns the active [MuteRecord] if [nodeId] is still muted at [nowMs], automatically expiring old mutes. */
    fun activeMuteFor(
        nodeId: String,
        nowMs: Long = System.currentTimeMillis(),
    ): MuteRecord? {
        synchronized(lock) {
            val rec = state.mutes[nodeId] ?: return null
            if (nowMs >= rec.expiresAtMs) {
                val updated = state.mutes.toMutableMap().apply { remove(nodeId) }
                state = state.copy(mutes = updated)
                persistLocked()
                return null
            }
            return rec
        }
    }

    fun pinnedMessages(conversationId: String): List<String> = state.pinnedByConv[conversationId].orEmpty()

    fun snapshot(
        includeAuditLog: Boolean,
        nowMs: Long = System.currentTimeMillis(),
    ): ModerationSnapshot {
        synchronized(lock) {
            val activeMutes = state.mutes.filterValues { nowMs < it.expiresAtMs }
            if (activeMutes.size != state.mutes.size) {
                state = state.copy(mutes = activeMutes)
                persistLocked()
            }
            return if (includeAuditLog) state else state.copy(auditLog = emptyList())
        }
    }

    /**
     * Applies a received or locally-issued moderation [cmd] sent by [senderNodeId].
     * Returns `true` if authorized and applied, `false` if rejected by strict 2-tier policy.
     */
    fun applyCommand(
        senderNodeId: String,
        senderName: String,
        senderIsDeveloperAuthority: Boolean,
        cmd: CommunityModerationCodec.Command,
        nowMs: Long = System.currentTimeMillis(),
    ): Boolean {
        synchronized(lock) {
            if (senderIsDeveloperAuthority && state.developerNodeId.isNullOrBlank()) {
                state = state.copy(developerNodeId = senderNodeId)
            }
            val actorIsDev = senderIsDeveloperAuthority || (state.developerNodeId == senderNodeId)
            val actorIsMod = senderNodeId in state.moderators

            when (cmd) {
                is CommunityModerationCodec.Command.Promote -> {
                    // STRICT TIER 1 ONLY: moderators and normal users can NEVER promote anyone.
                    if (!actorIsDev) return false
                    if (cmd.targetNodeId == senderNodeId) return false
                    val newMods = state.moderators + cmd.targetNodeId
                    val entry =
                        ModLogEntry(
                            ts = nowMs,
                            actorNodeId = senderNodeId,
                            actorName = senderName,
                            action = "PROMOTE",
                            targetId = cmd.targetNodeId,
                            detail = "Promoted to Moderator",
                        )
                    state = state.copy(moderators = newMods, auditLog = (listOf(entry) + state.auditLog).take(150))
                    persistLocked()
                    return true
                }

                is CommunityModerationCodec.Command.Demote -> {
                    // STRICT TIER 1 ONLY: moderators and normal users can NEVER demote anyone.
                    if (!actorIsDev) return false
                    val newMods = state.moderators - cmd.targetNodeId
                    val entry =
                        ModLogEntry(
                            ts = nowMs,
                            actorNodeId = senderNodeId,
                            actorName = senderName,
                            action = "DEMOTE",
                            targetId = cmd.targetNodeId,
                            detail = "Revoked Moderator role",
                        )
                    state = state.copy(moderators = newMods, auditLog = (listOf(entry) + state.auditLog).take(150))
                    persistLocked()
                    return true
                }

                is CommunityModerationCodec.Command.Mute -> {
                    // TIER 1 or TIER 2 ONLY; cannot mute the developer.
                    if (!actorIsDev && !actorIsMod) return false
                    if (cmd.targetNodeId == state.developerNodeId) return false
                    if (cmd.durationHours !in CommunityModerationCodec.ALLOWED_MUTE_HOURS) return false
                    if (nowMs >= cmd.expiresAtMs) return false
                    val rec =
                        MuteRecord(
                            targetNodeId = cmd.targetNodeId,
                            mutedByNodeId = senderNodeId,
                            durationHours = cmd.durationHours,
                            expiresAtMs = cmd.expiresAtMs,
                        )
                    val newMutes = state.mutes.toMutableMap().apply { put(cmd.targetNodeId, rec) }
                    val entry =
                        ModLogEntry(
                            ts = nowMs,
                            actorNodeId = senderNodeId,
                            actorName = senderName,
                            action = "MUTE",
                            targetId = cmd.targetNodeId,
                            detail = "${cmd.durationHours}h",
                        )
                    state = state.copy(mutes = newMutes, auditLog = (listOf(entry) + state.auditLog).take(150))
                    persistLocked()
                    return true
                }

                is CommunityModerationCodec.Command.Pin -> {
                    if (!actorIsDev && !actorIsMod) return false
                    val existing = state.pinnedByConv[cmd.conversationId].orEmpty()
                    val updatedList = (listOf(cmd.messageId) + existing.filter { it != cmd.messageId }).take(10)
                    val newMap = state.pinnedByConv.toMutableMap().apply { put(cmd.conversationId, updatedList) }
                    val entry =
                        ModLogEntry(
                            ts = nowMs,
                            actorNodeId = senderNodeId,
                            actorName = senderName,
                            action = "PIN",
                            targetId = cmd.messageId,
                            detail = cmd.conversationId,
                        )
                    state = state.copy(pinnedByConv = newMap, auditLog = (listOf(entry) + state.auditLog).take(150))
                    persistLocked()
                    return true
                }

                is CommunityModerationCodec.Command.Unpin -> {
                    if (!actorIsDev && !actorIsMod) return false
                    val existing = state.pinnedByConv[cmd.conversationId].orEmpty()
                    val updatedList = existing.filter { it != cmd.messageId }
                    val newMap = state.pinnedByConv.toMutableMap().apply { put(cmd.conversationId, updatedList) }
                    val entry =
                        ModLogEntry(
                            ts = nowMs,
                            actorNodeId = senderNodeId,
                            actorName = senderName,
                            action = "UNPIN",
                            targetId = cmd.messageId,
                            detail = cmd.conversationId,
                        )
                    state = state.copy(pinnedByConv = newMap, auditLog = (listOf(entry) + state.auditLog).take(150))
                    persistLocked()
                    return true
                }
            }
        }
    }

    private fun persistLocked() {
        storage.save(json.encodeToString(state))
    }
}
