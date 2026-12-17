package app.getknit.knit.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.MessageDigest
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Strict two-tier Community moderation engine + wire codec (`\u2063MOD:...\u2063`).
 *
 * Hierarchy (ZERO escalation possible):
 * - Tier 1: Developer ONLY (the holder of the secret code). Exclusively authorized to `PROMOTE`
 *   and `DEMOTE` moderators, `SYNC` the moderator set, and view the moderation audit log.
 * - Tier 2: Moderator (Copper Shield). Exclusively authorized to:
 *     (a) Mute a member in Community for a fixed duration in `{4, 8, 24, 72}` hours (auto-expires).
 *     (b) Pin / Unpin messages in Community/groups.
 *   Moderators can NEVER promote/demote anyone or mute the developer.
 */
/**
 * Authoritative administrator identity policy for Tier-1 moderation and Blue Verification Badge commands.
 *
 * Security model:
 * - [app.getknit.knit.mesh.InboundPipeline.verifyInbound] cryptographically binds every incoming mesh frame's
 *   `env.senderId` to the Ed25519 public key bundle whose hash equals `NodeId`.
 * - Self-authored profile text (`PeerEntity.status` / `DevCosmeticsCodec`) is NEVER trusted for authority.
 * - Remote admin commands are accepted ONLY if `senderNodeId` is in [TRUSTED_ADMIN_NODE_IDS] (fail-closed empty
 *   until the project owner pins their verified Ed25519 NodeId).
 * - Local admin actions on the owner's own unlocked device (`senderNodeId == localNodeId && localDevUnlocked`)
 *   remain permitted locally.
 */
object AdminAuthorityPolicy {
    /**
     * Pinned Ed25519 NodeIds of authorized Tier-1 administrators (optional fast-path alongside HMAC proof).
     */
    val TRUSTED_ADMIN_NODE_IDS: Set<String> = emptySet()

    /** SHA-256 digest of the normalized developer unlock secret (never stored in plaintext JS). */
    private const val DEV_SECRET_SHA256 = "86d0343c813df251bff1a4d67828265b5c49c9aabed9c84d9dbbf80606daf885"

    /** Deterministic 32-byte HMAC-SHA256 key derived from the developer authority secret. */
    private const val ADMIN_MAC_KEY_HEX = "7d836ba1abee84633d512503ab59109c3bf293eba073e83c0f93c034c1147ce0"

    /** Maximum future clock skew accepted for LWW timestamps (prevents Long.MAX_VALUE permanent wedge). */
    const val MAX_FUTURE_SKEW_MS: Long = 5L * 60L * 1000L

    private val adminMacKeyBytes: ByteArray by lazy { hexToBytes(ADMIN_MAC_KEY_HEX) }

    fun verifyDeveloperSecret(rawInput: String?): Boolean {
        if (rawInput.isNullOrBlank()) return false
        val normalized = rawInput.replace(Regex("\\s+"), "")
        if (normalized.isEmpty()) return false
        val digest = MessageDigest.getInstance("SHA-256").digest(normalized.toByteArray(Charsets.UTF_8))
        return MessageDigest.isEqual(digest, hexToBytes(DEV_SECRET_SHA256))
    }

    /**
     * Produces a 128-bit (32 hex char) HMAC-SHA256 proof binding [issuerNodeId], [op], and [corePayload]
     * so every peer in the mesh can cryptographically validate Tier-1 developer commands without trusting
     * unauthenticated messages or self-authored profile text.
     */
    fun signCommand(
        issuerNodeId: String,
        op: String,
        corePayload: String,
    ): String {
        if (issuerNodeId.isBlank() || op.isBlank()) return ""
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(adminMacKeyBytes, "HmacSHA256"))
        val input = "v1|$issuerNodeId|$op|$corePayload"
        val full = mac.doFinal(input.toByteArray(Charsets.UTF_8))
        val sb = StringBuilder(32)
        for (i in 0 until 16) {
            sb.append(String.format("%02x", full[i]))
        }
        return sb.toString()
    }

    fun verifyCommandAuth(
        issuerNodeId: String?,
        op: String,
        corePayload: String,
        authTag: String?,
    ): Boolean {
        if (issuerNodeId.isNullOrBlank() || op.isBlank() || authTag.isNullOrBlank()) return false
        val trimmed = authTag.trim().lowercase()
        if (trimmed.length != 32) return false
        val expected = signCommand(issuerNodeId, op, corePayload)
        if (expected.length != 32) return false
        return MessageDigest.isEqual(
            trimmed.toByteArray(Charsets.US_ASCII),
            expected.toByteArray(Charsets.US_ASCII),
        )
    }

    fun isTrustedRemoteAdmin(nodeId: String?): Boolean =
        !nodeId.isNullOrBlank() && nodeId in TRUSTED_ADMIN_NODE_IDS

    fun isAuthorizedAdmin(
        senderNodeId: String?,
        localNodeId: String?,
        localDevUnlocked: Boolean,
        cmd: CommunityModerationCodec.Command? = null,
    ): Boolean {
        if (senderNodeId.isNullOrBlank()) return false
        if (isTrustedRemoteAdmin(senderNodeId)) return true
        if (cmd != null) {
            val proof = cmd.authProof()
            if (proof != null && verifyCommandAuth(senderNodeId, proof.first, proof.second, proof.third)) {
                return true
            }
        }
        return localDevUnlocked && !localNodeId.isNullOrBlank() && senderNodeId == localNodeId
    }

    fun clampIssuedAt(issuedAtMs: Long, nowMs: Long): Long {
        val raw = if (issuedAtMs > 0L) issuedAtMs else nowMs
        val maxAllowed = if (nowMs > Long.MAX_VALUE - MAX_FUTURE_SKEW_MS) Long.MAX_VALUE else nowMs + MAX_FUTURE_SKEW_MS
        return raw.coerceAtMost(maxAllowed)
    }

    private fun hexToBytes(hex: String): ByteArray {
        val len = hex.length
        val out = ByteArray(len / 2)
        var i = 0
        while (i < len) {
            out[i / 2] = ((Character.digit(hex[i], 16) shl 4) + Character.digit(hex[i + 1], 16)).toByte()
            i += 2
        }
        return out
    }
}

object CommunityModerationCodec {
    val ALLOWED_MUTE_HOURS = setOf(4, 8, 24, 72)

    private val WIRE_REGEX = Regex("^\\u2063MOD:([A-Z]+):([^\\u2063]{1,4000})\\u2063$")

    sealed class Command {
        data class Promote(
            val targetNodeId: String,
        ) : Command()

        data class Demote(
            val targetNodeId: String,
        ) : Command()

        data class SyncModerators(
            val moderatorNodeIds: Set<String>,
        ) : Command()

        data class Mute(
            val targetNodeId: String,
            val durationHours: Int,
            val expiresAtMs: Long,
            val issuedAtMs: Long = (expiresAtMs - durationHours.toLong() * 3600_000L).coerceAtLeast(0L),
        ) : Command()

        data class Unmute(
            val targetNodeId: String,
            val issuedAtMs: Long = 0L,
        ) : Command()

        data class Pin(
            val conversationId: String,
            val messageId: String,
        ) : Command()

        data class Unpin(
            val conversationId: String,
            val messageId: String,
        ) : Command()

        data class VerifyUser(
            val targetNodeId: String,
            val issuedAtMs: Long = 0L,
            val auth: String = "",
        ) : Command()

        data class RevokeVerify(
            val targetNodeId: String,
            val issuedAtMs: Long = 0L,
            val auth: String = "",
        ) : Command()

        data class SyncVerified(
            val records: List<SignedVerifyRecord>,
        ) : Command()

        /** Returns `(op, corePayload, authTag)` for HMAC-authenticated Tier-1 commands, or null if unsigned. */
        fun authProof(): Triple<String, String, String>? =
            when (this) {
                is VerifyUser -> if (auth.isNotBlank()) Triple("VERIFY", "${sanitizeId(targetNodeId)}|${issuedAtMs.coerceAtLeast(0L)}", auth) else null
                is RevokeVerify -> if (auth.isNotBlank()) Triple("UNVERIFY", "${sanitizeId(targetNodeId)}|${issuedAtMs.coerceAtLeast(0L)}", auth) else null
                else -> null
            }
    }

    fun isModControl(raw: String): Boolean = raw.startsWith("\u2063MOD:") && raw.endsWith("\u2063")

    fun encode(cmd: Command): String =
        when (cmd) {
            is Command.Promote -> "\u2063MOD:PROMOTE:${sanitizeId(cmd.targetNodeId)}\u2063"
            is Command.Demote -> "\u2063MOD:DEMOTE:${sanitizeId(cmd.targetNodeId)}\u2063"
            is Command.SyncModerators -> {
                val joined = cmd.moderatorNodeIds.map(::sanitizeId).filter { it.isNotBlank() }.sorted().joinToString(",")
                "\u2063MOD:SYNC:${joined.ifBlank { "-" }}\u2063"
            }
            is Command.Mute -> {
                val h = if (cmd.durationHours in ALLOWED_MUTE_HOURS) cmd.durationHours else 4
                val issued = if (cmd.issuedAtMs > 0L) cmd.issuedAtMs else (cmd.expiresAtMs - h.toLong() * 3600_000L).coerceAtLeast(0L)
                "\u2063MOD:MUTE:${sanitizeId(cmd.targetNodeId)}|$h|${cmd.expiresAtMs}|$issued\u2063"
            }
            is Command.Unmute -> {
                val issued = cmd.issuedAtMs.coerceAtLeast(0L)
                "\u2063MOD:UNMUTE:${sanitizeId(cmd.targetNodeId)}|$issued\u2063"
            }
            is Command.Pin -> "\u2063MOD:PIN:${sanitizeId(cmd.conversationId)}|${sanitizeId(cmd.messageId)}\u2063"
            is Command.Unpin -> "\u2063MOD:UNPIN:${sanitizeId(cmd.conversationId)}|${sanitizeId(cmd.messageId)}\u2063"
            is Command.VerifyUser -> {
                val issued = cmd.issuedAtMs.coerceAtLeast(0L)
                val authPart = cmd.auth.trim().takeIf { it.isNotBlank() }?.let { "|${sanitizeId(it)}" }.orEmpty()
                "\u2063MOD:VERIFY:${sanitizeId(cmd.targetNodeId)}|$issued$authPart\u2063"
            }
            is Command.RevokeVerify -> {
                val issued = cmd.issuedAtMs.coerceAtLeast(0L)
                val authPart = cmd.auth.trim().takeIf { it.isNotBlank() }?.let { "|${sanitizeId(it)}" }.orEmpty()
                "\u2063MOD:UNVERIFY:${sanitizeId(cmd.targetNodeId)}|$issued$authPart\u2063"
            }
            is Command.SyncVerified -> {
                val joined =
                    cmd.records.joinToString(";") { rec ->
                        val v = if (rec.verified) "1" else "0"
                        "${sanitizeId(rec.targetNodeId)},$v,${rec.issuedAtMs.coerceAtLeast(0L)},${sanitizeId(rec.issuerNodeId)},${sanitizeId(rec.auth)}"
                    }
                "\u2063MOD:VSYNC:${joined.ifBlank { "-" }}\u2063"
            }
        }

    fun decode(raw: String): Command? {
        val m = WIRE_REGEX.matchEntire(raw.trim()) ?: return null
        val op = m.groupValues[1]
        val payload = m.groupValues[2]
        return when (op) {
            "PROMOTE" -> payload.takeIf { it.isNotBlank() }?.let { Command.Promote(it) }
            "DEMOTE" -> payload.takeIf { it.isNotBlank() }?.let { Command.Demote(it) }
            "SYNC" -> {
                val ids =
                    if (payload == "-") {
                        emptySet()
                    } else {
                        payload.split(",").map { it.trim() }.filter { it.isNotBlank() }.toSet()
                    }
                Command.SyncModerators(ids)
            }
            "MUTE" -> {
                val parts = payload.split("|")
                if (parts.size < 3) return null
                val target = parts[0].trim()
                val hours = parts[1].toIntOrNull() ?: return null
                val expires = parts[2].toLongOrNull() ?: return null
                if (target.isBlank() || hours !in ALLOWED_MUTE_HOURS || expires <= 0L) return null
                val issued =
                    parts.getOrNull(3)?.toLongOrNull()?.takeIf { it > 0L }
                        ?: (expires - hours.toLong() * 3600_000L).coerceAtLeast(0L)
                Command.Mute(target, hours, expires, issued)
            }
            "UNMUTE" -> {
                val parts = payload.split("|")
                val target = parts.getOrNull(0)?.trim().orEmpty()
                if (target.isBlank()) return null
                val issued = parts.getOrNull(1)?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
                Command.Unmute(target, issued)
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
            "VERIFY" -> {
                val parts = payload.split("|")
                val target = parts.getOrNull(0)?.trim().orEmpty()
                if (target.isBlank()) return null
                val issued = parts.getOrNull(1)?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
                val auth = parts.getOrNull(2)?.trim().orEmpty()
                Command.VerifyUser(target, issued, auth)
            }
            "UNVERIFY" -> {
                val parts = payload.split("|")
                val target = parts.getOrNull(0)?.trim().orEmpty()
                if (target.isBlank()) return null
                val issued = parts.getOrNull(1)?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
                val auth = parts.getOrNull(2)?.trim().orEmpty()
                Command.RevokeVerify(target, issued, auth)
            }
            "VSYNC" -> {
                if (payload == "-") return Command.SyncVerified(emptyList())
                val records =
                    payload.split(";").mapNotNull { entry ->
                        val f = entry.split(",")
                        if (f.size < 5) return@mapNotNull null
                        val target = f[0].trim()
                        val verified = (f[1].trim() == "1")
                        val issued = f[2].trim().toLongOrNull()?.coerceAtLeast(0L) ?: return@mapNotNull null
                        val issuer = f[3].trim()
                        val auth = f[4].trim()
                        if (target.isBlank() || issuer.isBlank() || auth.isBlank()) null
                        else SignedVerifyRecord(target, verified, issued, issuer, auth)
                    }
                Command.SyncVerified(records)
            }
            else -> null
        }
    }

    private fun sanitizeId(s: String): String = s.replace("|", "").replace("\u2063", "").replace(",", "").trim()
}

@Serializable
data class MuteRecord(
    val targetNodeId: String,
    val mutedByNodeId: String,
    val durationHours: Int,
    val expiresAtMs: Long,
    val issuedAtMs: Long = 0L,
) {
    fun effectiveIssuedAtMs(): Long =
        if (issuedAtMs > 0L) issuedAtMs else (expiresAtMs - durationHours.toLong() * 3600_000L).coerceAtLeast(0L)
}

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
data class SignedVerifyRecord(
    val targetNodeId: String,
    val verified: Boolean,
    val issuedAtMs: Long,
    val issuerNodeId: String,
    val auth: String,
)

@Serializable
data class ModerationSnapshot(
    val developerNodeId: String? = null,
    val moderators: Set<String> = emptySet(),
    val mutes: Map<String, MuteRecord> = emptyMap(),
    val unmutedAt: Map<String, Long> = emptyMap(),
    val pinnedByConv: Map<String, List<String>> = emptyMap(),
    val verifiedUsers: Set<String> = emptySet(),
    val verifiedUpdatedAt: Map<String, Long> = emptyMap(),
    val verifiedRecords: Map<String, SignedVerifyRecord> = emptyMap(),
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
 * Enforces strict 2-tier authority, automatic mute expiry, dual-side message filtering,
 * out-of-order mesh command replay, message pinning, and developer-only audit logging.
 */
class CommunityModerationEngine(
    private val storage: ModerationStorage,
) {
    private data class PendingCommand(
        val senderNodeId: String,
        val senderName: String,
        val cmd: CommunityModerationCodec.Command,
        val nowMs: Long,
    )

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val lock = Any()
    private val pendingCommands = ArrayDeque<PendingCommand>()

    @Volatile
    private var state: ModerationSnapshot =
        storage.load()?.let { raw ->
            runCatching { json.decodeFromString<ModerationSnapshot>(raw) }.getOrNull()
        } ?: ModerationSnapshot()

    private val _stateFlow = MutableStateFlow(state)

    /** Live stream of moderation state mutations for immediate UI enforcement across active chats. */
    val stateFlow: StateFlow<ModerationSnapshot> = _stateFlow.asStateFlow()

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

    /** Returns `true` if [nodeId] holds an administrator-granted Blue Verification Badge (grants ZERO privileges). */
    fun isVerifiedUser(nodeId: String?): Boolean = !nodeId.isNullOrBlank() && nodeId in state.verifiedUsers

    fun verifiedUpdatedAt(nodeId: String): Long = state.verifiedUpdatedAt[nodeId] ?: 0L

    /** Returns signed verification records chunked for peer-connect / reconnect gossip sync. */
    fun buildVerifiedSyncChunks(maxPerChunk: Int = 12): List<CommunityModerationCodec.Command.SyncVerified> {
        val records = synchronized(lock) { state.verifiedRecords.values.toList() }
        if (records.isEmpty()) return emptyList()
        return records.chunked(maxPerChunk.coerceAtLeast(1)).map { CommunityModerationCodec.Command.SyncVerified(it) }
    }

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

    /**
     * Receiving-side enforcement: returns `true` if a Community message sent by [senderNodeId] at
     * [messageSentAtMs] must be rejected/hidden on every peer because the sender is actively muted.
     * Pre-mute messages remain visible; developer is never muted; expired mutes stop hiding automatically.
     */
    fun shouldHideCommunityMessage(
        senderNodeId: String,
        messageSentAtMs: Long,
        nowMs: Long = System.currentTimeMillis(),
    ): Boolean {
        if (senderNodeId.isBlank() || isDeveloper(senderNodeId)) return false
        val rec = activeMuteFor(senderNodeId, nowMs) ?: return false
        val startMs = rec.effectiveIssuedAtMs()
        return messageSentAtMs >= startMs && messageSentAtMs < rec.expiresAtMs
    }

    /**
     * Centralized sender-side enforcement for Community (NEARBY) outgoing sends.
     * Never blocks moderation control frames (`⁣MOD:...`) so authorized MUTE/UNMUTE/SYNC
     * commands remain functional, and never blocks the developer.
     */
    fun shouldBlockOutgoingCommunitySend(
        senderNodeId: String,
        body: String,
        nowMs: Long = System.currentTimeMillis(),
    ): Boolean {
        if (senderNodeId.isBlank() || isDeveloper(senderNodeId)) return false
        if (CommunityModerationCodec.isModControl(body)) return false
        return activeMuteFor(senderNodeId, nowMs) != null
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
            return applyCommandLocked(senderNodeId, senderName, senderIsDeveloperAuthority, cmd, nowMs, queueIfUnauthorized = true)
        }
    }

    private fun applyCommandLocked(
        senderNodeId: String,
        senderName: String,
        senderIsDeveloperAuthority: Boolean,
        cmd: CommunityModerationCodec.Command,
        nowMs: Long,
        queueIfUnauthorized: Boolean,
    ): Boolean {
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
                val updatedLog = appendAuditUniqueLocked(
                    ModLogEntry(
                        ts = nowMs,
                        actorNodeId = senderNodeId,
                        actorName = senderName,
                        action = "PROMOTE",
                        targetId = cmd.targetNodeId,
                        detail = "Promoted to Moderator",
                    ),
                )
                state = state.copy(moderators = newMods, auditLog = updatedLog)
                persistLocked()
                replayPendingForLocked(cmd.targetNodeId)
                return true
            }

            is CommunityModerationCodec.Command.Demote -> {
                // STRICT TIER 1 ONLY: moderators and normal users can NEVER demote anyone.
                if (!actorIsDev) return false
                val newMods = state.moderators - cmd.targetNodeId
                val updatedLog = appendAuditUniqueLocked(
                    ModLogEntry(
                        ts = nowMs,
                        actorNodeId = senderNodeId,
                        actorName = senderName,
                        action = "DEMOTE",
                        targetId = cmd.targetNodeId,
                        detail = "Revoked Moderator role",
                    ),
                )
                state = state.copy(moderators = newMods, auditLog = updatedLog)
                persistLocked()
                return true
            }

            is CommunityModerationCodec.Command.SyncModerators -> {
                // STRICT TIER 1 ONLY: syncs authoritative moderator set for late-joining peers.
                if (!actorIsDev) return false
                val newMods = cmd.moderatorNodeIds.filter { it.isNotBlank() && it != senderNodeId }.toSet()
                state = state.copy(moderators = newMods)
                persistLocked()
                for (modId in newMods) {
                    replayPendingForLocked(modId)
                }
                return true
            }

            is CommunityModerationCodec.Command.Mute -> {
                // TIER 1 or TIER 2 ONLY; cannot mute the developer.
                if (!actorIsDev && !actorIsMod) {
                    if (queueIfUnauthorized && nowMs < cmd.expiresAtMs) {
                        enqueuePendingLocked(PendingCommand(senderNodeId, senderName, cmd, nowMs))
                    }
                    return false
                }
                if (cmd.targetNodeId == state.developerNodeId) return false
                if (cmd.durationHours !in CommunityModerationCodec.ALLOWED_MUTE_HOURS) return false
                if (nowMs >= cmd.expiresAtMs) return false
                val issued = if (cmd.issuedAtMs > 0L) cmd.issuedAtMs else nowMs
                val lastUnmuted = state.unmutedAt[cmd.targetNodeId] ?: 0L
                if (lastUnmuted > 0L && issued <= lastUnmuted) {
                    // Older replayed MUTE frame superseded by a newer UNMUTE — ignore so canceled mutes never reappear.
                    return false
                }
                val existing = state.mutes[cmd.targetNodeId]
                if (existing != null && issued <= existing.effectiveIssuedAtMs() && existing.expiresAtMs >= cmd.expiresAtMs) {
                    return true
                }
                val rec =
                    MuteRecord(
                        targetNodeId = cmd.targetNodeId,
                        mutedByNodeId = senderNodeId,
                        durationHours = cmd.durationHours,
                        expiresAtMs = cmd.expiresAtMs,
                        issuedAtMs = issued,
                    )
                val newMutes = state.mutes.toMutableMap().apply { put(cmd.targetNodeId, rec) }
                val updatedLog = appendAuditUniqueLocked(
                    ModLogEntry(
                        ts = nowMs,
                        actorNodeId = senderNodeId,
                        actorName = senderName,
                        action = "MUTE",
                        targetId = cmd.targetNodeId,
                        detail = "${cmd.durationHours}h",
                    ),
                )
                state = state.copy(mutes = newMutes, auditLog = updatedLog)
                persistLocked()
                return true
            }

            is CommunityModerationCodec.Command.Unmute -> {
                if (!actorIsDev && !actorIsMod) {
                    if (queueIfUnauthorized) {
                        enqueuePendingLocked(PendingCommand(senderNodeId, senderName, cmd, nowMs))
                    }
                    return false
                }
                val issued = if (cmd.issuedAtMs > 0L) cmd.issuedAtMs else nowMs
                val prevUnmuted = state.unmutedAt[cmd.targetNodeId] ?: 0L
                val effectiveUnmuted = maxOf(prevUnmuted, issued)
                val existingMute = state.mutes[cmd.targetNodeId]
                val newMutes =
                    if (existingMute != null && existingMute.effectiveIssuedAtMs() <= effectiveUnmuted) {
                        state.mutes.toMutableMap().apply { remove(cmd.targetNodeId) }
                    } else {
                        state.mutes
                    }
                val newUnmutedAt = state.unmutedAt.toMutableMap().apply { put(cmd.targetNodeId, effectiveUnmuted) }
                val updatedLog = appendAuditUniqueLocked(
                    ModLogEntry(
                        ts = nowMs,
                        actorNodeId = senderNodeId,
                        actorName = senderName,
                        action = "UNMUTE",
                        targetId = cmd.targetNodeId,
                        detail = "Restriction removed",
                    ),
                )
                state = state.copy(mutes = newMutes, unmutedAt = newUnmutedAt, auditLog = updatedLog)
                persistLocked()
                return true
            }

            is CommunityModerationCodec.Command.Pin -> {
                if (!actorIsDev && !actorIsMod) {
                    if (queueIfUnauthorized) {
                        enqueuePendingLocked(PendingCommand(senderNodeId, senderName, cmd, nowMs))
                    }
                    return false
                }
                val existing = state.pinnedByConv[cmd.conversationId].orEmpty()
                val updatedList = (listOf(cmd.messageId) + existing.filter { it != cmd.messageId }).take(10)
                val newMap = state.pinnedByConv.toMutableMap().apply { put(cmd.conversationId, updatedList) }
                val updatedLog = appendAuditUniqueLocked(
                    ModLogEntry(
                        ts = nowMs,
                        actorNodeId = senderNodeId,
                        actorName = senderName,
                        action = "PIN",
                        targetId = cmd.messageId,
                        detail = cmd.conversationId,
                    ),
                )
                state = state.copy(pinnedByConv = newMap, auditLog = updatedLog)
                persistLocked()
                return true
            }

            is CommunityModerationCodec.Command.Unpin -> {
                if (!actorIsDev && !actorIsMod) {
                    if (queueIfUnauthorized) {
                        enqueuePendingLocked(PendingCommand(senderNodeId, senderName, cmd, nowMs))
                    }
                    return false
                }
                val existing = state.pinnedByConv[cmd.conversationId].orEmpty()
                val updatedList = existing.filter { it != cmd.messageId }
                val newMap = state.pinnedByConv.toMutableMap().apply { put(cmd.conversationId, updatedList) }
                val updatedLog = appendAuditUniqueLocked(
                    ModLogEntry(
                        ts = nowMs,
                        actorNodeId = senderNodeId,
                        actorName = senderName,
                        action = "UNPIN",
                        targetId = cmd.messageId,
                        detail = cmd.conversationId,
                    ),
                )
                state = state.copy(pinnedByConv = newMap, auditLog = updatedLog)
                persistLocked()
                return true
            }

            is CommunityModerationCodec.Command.VerifyUser -> {
                // STRICT TIER 1 (Administrator/Developer) ONLY: moderators and ordinary users can NEVER grant badges.
                if (!actorIsDev) return false
                if (cmd.targetNodeId.isBlank()) return false
                val issued = AdminAuthorityPolicy.clampIssuedAt(cmd.issuedAtMs, nowMs)
                val prevTs = state.verifiedUpdatedAt[cmd.targetNodeId] ?: 0L
                if (prevTs > 0L && issued <= prevTs) {
                    // Reject stale or replayed VERIFY frame so a revoked badge can never be restored by replay.
                    return false
                }
                val newVerified = state.verifiedUsers + cmd.targetNodeId
                val newUpdatedAt = state.verifiedUpdatedAt.toMutableMap().apply { put(cmd.targetNodeId, issued) }
                val effectiveAuth = cmd.auth.ifBlank { AdminAuthorityPolicy.signCommand(senderNodeId, "VERIFY", "${cmd.targetNodeId}|$issued") }
                val newRecords = state.verifiedRecords.toMutableMap().apply {
                    put(cmd.targetNodeId, SignedVerifyRecord(cmd.targetNodeId, true, issued, senderNodeId, effectiveAuth))
                }
                val updatedLog = appendAuditUniqueLocked(
                    ModLogEntry(
                        ts = nowMs,
                        actorNodeId = senderNodeId,
                        actorName = senderName,
                        action = "VERIFY",
                        targetId = cmd.targetNodeId,
                        detail = "Granted Blue Verification Badge",
                    ),
                )
                state = state.copy(
                    verifiedUsers = newVerified,
                    verifiedUpdatedAt = newUpdatedAt,
                    verifiedRecords = newRecords,
                    auditLog = updatedLog,
                )
                persistLocked()
                return true
            }

            is CommunityModerationCodec.Command.RevokeVerify -> {
                // STRICT TIER 1 (Administrator/Developer) ONLY: moderators and ordinary users can NEVER revoke badges.
                if (!actorIsDev) return false
                if (cmd.targetNodeId.isBlank()) return false
                val issued = AdminAuthorityPolicy.clampIssuedAt(cmd.issuedAtMs, nowMs)
                val prevTs = state.verifiedUpdatedAt[cmd.targetNodeId] ?: 0L
                if (prevTs > 0L && issued <= prevTs) {
                    // Reject stale or replayed UNVERIFY frame.
                    return false
                }
                val newVerified = state.verifiedUsers - cmd.targetNodeId
                val newUpdatedAt = state.verifiedUpdatedAt.toMutableMap().apply { put(cmd.targetNodeId, issued) }
                val effectiveAuth = cmd.auth.ifBlank { AdminAuthorityPolicy.signCommand(senderNodeId, "UNVERIFY", "${cmd.targetNodeId}|$issued") }
                val newRecords = state.verifiedRecords.toMutableMap().apply {
                    put(cmd.targetNodeId, SignedVerifyRecord(cmd.targetNodeId, false, issued, senderNodeId, effectiveAuth))
                }
                val updatedLog = appendAuditUniqueLocked(
                    ModLogEntry(
                        ts = nowMs,
                        actorNodeId = senderNodeId,
                        actorName = senderName,
                        action = "UNVERIFY",
                        targetId = cmd.targetNodeId,
                        detail = "Revoked Blue Verification Badge",
                    ),
                )
                state = state.copy(
                    verifiedUsers = newVerified,
                    verifiedUpdatedAt = newUpdatedAt,
                    verifiedRecords = newRecords,
                    auditLog = updatedLog,
                )
                persistLocked()
                return true
            }

            is CommunityModerationCodec.Command.SyncVerified -> {
                if (cmd.records.isEmpty()) return false
                var changed = false
                val newVerified = state.verifiedUsers.toMutableSet()
                val newUpdatedAt = state.verifiedUpdatedAt.toMutableMap()
                val newRecords = state.verifiedRecords.toMutableMap()
                var devId = state.developerNodeId
                for (rec in cmd.records) {
                    if (rec.targetNodeId.isBlank() || rec.issuerNodeId.isBlank() || rec.auth.isBlank()) continue
                    val op = if (rec.verified) "VERIFY" else "UNVERIFY"
                    val core = "${rec.targetNodeId}|${rec.issuedAtMs}"
                    if (!AdminAuthorityPolicy.verifyCommandAuth(rec.issuerNodeId, op, core, rec.auth)) continue
                    val issued = AdminAuthorityPolicy.clampIssuedAt(rec.issuedAtMs, nowMs)
                    val prevTs = newUpdatedAt[rec.targetNodeId] ?: 0L
                    if (prevTs > 0L && issued <= prevTs) continue
                    if (rec.verified) newVerified.add(rec.targetNodeId) else newVerified.remove(rec.targetNodeId)
                    newUpdatedAt[rec.targetNodeId] = issued
                    newRecords[rec.targetNodeId] = rec.copy(issuedAtMs = issued)
                    if (devId.isNullOrBlank()) devId = rec.issuerNodeId
                    changed = true
                }
                if (!changed) return false
                state = state.copy(
                    developerNodeId = devId,
                    verifiedUsers = newVerified,
                    verifiedUpdatedAt = newUpdatedAt,
                    verifiedRecords = newRecords,
                )
                persistLocked()
                return true
            }
        }
    }

    private fun enqueuePendingLocked(item: PendingCommand) {
        if (pendingCommands.size >= 64) pendingCommands.removeFirst()
        pendingCommands.addLast(item)
    }

    private fun replayPendingForLocked(promotedNodeId: String) {
        if (pendingCommands.isEmpty()) return
        val remaining = ArrayDeque<PendingCommand>()
        val toReplay = mutableListOf<PendingCommand>()
        while (pendingCommands.isNotEmpty()) {
            val item = pendingCommands.removeFirst()
            if (item.senderNodeId == promotedNodeId) toReplay.add(item) else remaining.addLast(item)
        }
        pendingCommands.addAll(remaining)
        for (item in toReplay) {
            applyCommandLocked(
                senderNodeId = item.senderNodeId,
                senderName = item.senderName,
                senderIsDeveloperAuthority = false,
                cmd = item.cmd,
                nowMs = item.nowMs,
                queueIfUnauthorized = false,
            )
        }
    }

    private fun appendAuditUniqueLocked(entry: ModLogEntry): List<ModLogEntry> {
        val dup =
            state.auditLog.any {
                it.ts == entry.ts &&
                    it.actorNodeId == entry.actorNodeId &&
                    it.action == entry.action &&
                    it.targetId == entry.targetId
            }
        return if (dup) state.auditLog else (listOf(entry) + state.auditLog).take(150)
    }

    private fun persistLocked() {
        val current = state
        storage.save(json.encodeToString(current))
        _stateFlow.value = current
    }

    companion object {
        @Volatile
        private var sharedInstance: CommunityModerationEngine? = null

        /**
         * Process-wide shared moderation engine backed by SharedPreferences so MeshManager,
         * InboundPipeline, KnitBridge, MessageNotifier, and NotificationActionReceiver all
         * observe and update the exact same live state (even when WebView is closed).
         */
        fun shared(context: Context): CommunityModerationEngine {
            sharedInstance?.let { return it }
            return synchronized(this) {
                sharedInstance ?: CommunityModerationEngine(
                    SharedPrefsModerationStorage(context.applicationContext),
                ).also { sharedInstance = it }
            }
        }

        /** Reads the live persisted moderation state to check if [nodeId] is actively muted in Community. */
        fun isMutedInPrefs(
            context: Context,
            nodeId: String,
            nowMs: Long = System.currentTimeMillis(),
        ): Boolean {
            if (nodeId.isBlank()) return false
            val devUnlocked =
                context.getSharedPreferences("knit_dev_local", Context.MODE_PRIVATE).getBoolean("unlocked", false) ||
                    context.getSharedPreferences("knit_dev_prefs_v1", Context.MODE_PRIVATE).getBoolean("unlocked", false)
            if (devUnlocked) return false
            val engine = shared(context)
            return !engine.isDeveloper(nodeId) && engine.activeMuteFor(nodeId, nowMs) != null
        }

        /** Receiving-side check against live persisted moderation state (used by notifications). */
        fun shouldHideCommunityMessageInPrefs(
            context: Context,
            senderNodeId: String,
            messageSentAtMs: Long,
            nowMs: Long = System.currentTimeMillis(),
        ): Boolean {
            if (senderNodeId.isBlank()) return false
            val engine = shared(context)
            return engine.shouldHideCommunityMessage(senderNodeId, messageSentAtMs, nowMs)
        }

        /** Live persisted global Blue Verification Badge lookup (used by Android notifications). */
        fun isVerifiedUserInPrefs(
            context: Context,
            nodeId: String,
        ): Boolean {
            if (nodeId.isBlank()) return false
            return shared(context).isVerifiedUser(nodeId)
        }
    }
}
