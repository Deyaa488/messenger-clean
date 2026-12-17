package app.getknit.knit.data

import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

/**
 * Multi-hop anti-entropy gossip coordinator for globally signed verification records.
 *
 * Guarantees three invariants across arbitrary mesh topologies (e.g. Device 1 <-> Device 2 <-> Device 3
 * where Device 1 and Device 3 never connect directly):
 * 1. **Reactive Multi-Hop Re-Gossip (Layer 2)**: When a node adopts any new or newer signed
 *    [SignedVerifyRecord] (from a direct peer, relay hop, or Internet spool), it immediately plans
 *    `SyncVerified` fan-out to all currently connected neighbors whose synced digest is behind.
 * 2. **Permanent Anti-Entropy for Late Joiners (Layer 3)**: Every newly connected or reconnected
 *    neighbor receives the node's signed verification set, outliving temporary `ForwardStore` custody.
 * 3. **Voice-Call Priority Protection**: While a voice call is active, non-urgent verification gossip
 *    is never sent over radio links; it is queued (`pendingFlush`) and flushed immediately once the
 *    call ends so verification state is never silently dropped.
 * 4. **Loop-Free Digest Deduplication**: Tracks the last-synced canonical digest per peer, preventing
 *    infinite re-gossip storms in cyclic mesh graphs.
 */
class VerificationGossipCoordinator(
    private val maxRecordsPerChunk: Int = 12,
    private val minPeerResendIntervalMs: Long = 180_000L,
) {
    private val lock = Any()
    private val lastDigestByPeer = ConcurrentHashMap<String, String>()
    private val lastSentAtByPeer = ConcurrentHashMap<String, Long>()
    private var currentDigest: String = ""
    private var callActive: Boolean = false
    private var pendingFlush: Boolean = false

    fun isPendingFlush(): Boolean = synchronized(lock) { pendingFlush }

    /** Plans gossip sends for newly connected neighbors. Defers cleanly if a voice call is active. */
    fun onNeighborsJoined(
        joinedPeerIds: Set<String>,
        records: Map<String, SignedVerifyRecord>,
        nowMs: Long = System.currentTimeMillis(),
    ): List<Pair<String, List<String>>> =
        synchronized(lock) {
            if (records.isEmpty() || joinedPeerIds.isEmpty()) return emptyList()
            val digest = computeDigest(records)
            currentDigest = digest
            if (callActive) {
                pendingFlush = true
                return emptyList()
            }
            val chunks = encodeChunks(records)
            if (chunks.isEmpty()) return emptyList()
            val plan = mutableListOf<Pair<String, List<String>>>()
            for (peerId in joinedPeerIds) {
                if (peerId.isBlank()) continue
                val prevDigest = lastDigestByPeer[peerId]
                val prevAt = lastSentAtByPeer[peerId] ?: 0L
                if (prevDigest != digest || (nowMs - prevAt) >= minPeerResendIntervalMs) {
                    lastDigestByPeer[peerId] = digest
                    lastSentAtByPeer[peerId] = nowMs
                    plan.add(peerId to chunks)
                }
            }
            plan
        }

    /**
     * Reactive Multi-Hop Re-Gossip (Layer 2): called whenever [CommunityModerationEngine.stateFlow]
     * updates. If the canonical digest of [records] changed, fans out to all currently connected
     * neighbors that have not yet received this digest (or defers if a voice call is active).
     */
    fun onVerifiedRecordsUpdated(
        connectedPeerIds: Set<String>,
        records: Map<String, SignedVerifyRecord>,
        nowMs: Long = System.currentTimeMillis(),
    ): List<Pair<String, List<String>>> =
        synchronized(lock) {
            if (records.isEmpty()) return emptyList()
            val digest = computeDigest(records)
            if (digest == currentDigest && !pendingFlush) return emptyList()
            currentDigest = digest
            if (connectedPeerIds.isEmpty()) return emptyList()
            if (callActive) {
                pendingFlush = true
                return emptyList()
            }
            val chunks = encodeChunks(records)
            if (chunks.isEmpty()) return emptyList()
            val plan = mutableListOf<Pair<String, List<String>>>()
            for (peerId in connectedPeerIds) {
                if (peerId.isBlank()) continue
                if (lastDigestByPeer[peerId] != digest) {
                    lastDigestByPeer[peerId] = digest
                    lastSentAtByPeer[peerId] = nowMs
                    plan.add(peerId to chunks)
                }
            }
            pendingFlush = false
            plan
        }

    /**
     * Voice-call priority transition hook (Layer 3). When a call starts, non-urgent gossip pauses;
     * when the call ends, any deferred or behind peers are flushed immediately.
     */
    fun onCallActiveChanged(
        active: Boolean,
        connectedPeerIds: Set<String>,
        records: Map<String, SignedVerifyRecord>,
        nowMs: Long = System.currentTimeMillis(),
    ): List<Pair<String, List<String>>> =
        synchronized(lock) {
            val wasActive = callActive
            callActive = active
            if (active || !wasActive) return emptyList()
            if (records.isEmpty() || connectedPeerIds.isEmpty()) {
                pendingFlush = false
                return emptyList()
            }
            val digest = computeDigest(records)
            currentDigest = digest
            val chunks = encodeChunks(records)
            if (chunks.isEmpty()) {
                pendingFlush = false
                return emptyList()
            }
            val plan = mutableListOf<Pair<String, List<String>>>()
            for (peerId in connectedPeerIds) {
                if (peerId.isBlank()) continue
                if (lastDigestByPeer[peerId] != digest || pendingFlush) {
                    lastDigestByPeer[peerId] = digest
                    lastSentAtByPeer[peerId] = nowMs
                    plan.add(peerId to chunks)
                }
            }
            pendingFlush = false
            plan
        }

    fun onPeerDisconnected(peerId: String) {
        // Keep lastDigestByPeer so quick flickers don't spam; clear timestamp only if needed.
        // If a peer reconnects after a new state update, digest mismatch will trigger immediate sync.
        lastSentAtByPeer.remove(peerId)
    }

    private fun encodeChunks(records: Map<String, SignedVerifyRecord>): List<String> {
        val sorted = records.values.sortedBy { it.targetNodeId }
        if (sorted.isEmpty()) return emptyList()
        return sorted
            .chunked(maxRecordsPerChunk.coerceAtLeast(1))
            .map { chunk -> CommunityModerationCodec.encode(CommunityModerationCodec.Command.SyncVerified(chunk)) }
    }

    companion object {
        fun computeDigest(records: Map<String, SignedVerifyRecord>): String {
            if (records.isEmpty()) return ""
            val md = MessageDigest.getInstance("SHA-256")
            records.values
                .sortedBy { it.targetNodeId }
                .forEach { r ->
                    val line = "${r.targetNodeId}|${if (r.verified) 1 else 0}|${r.issuedAtMs}|${r.issuerNodeId}|${r.auth}\n"
                    md.update(line.toByteArray(Charsets.UTF_8))
                }
            return md.digest().joinToString("") { "%02x".format(it) }
        }
    }
}
