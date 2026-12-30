package app.getknit.knit.mesh

/**
 * Pure, JVM-testable policy governing Wavon's background delivery reliability and fast nearby
 * media delivery:
 *
 * 1. **Scoped transfer WakeLock**: keeps the CPU awake only while attachments/messages are
 *    actively streaming, wanted, or inside a short post-send delivery burst, and releases
 *    immediately once settled so idle battery usage stays untouched.
 * 2. **Adaptive active-delivery re-offer cadence**: speeds up [MeshManager.reofferToNeighbors]
 *    from 60 s down to [ACTIVE_REOFFER_INTERVAL_MS] while transfers or blob wants are pending,
 *    then automatically returns to the normal interval once idle.
 * 3. **Proactive 1:1 DM attachment push**: when sending a photo/voice note under
 *    [PROACTIVE_PUSH_MAX_BYTES] (1 MB, matching [BluetoothFetchGate.DECLARE_SIZE_FLOOR]) to a
 *    directly linked DM peer, push the blob immediately alongside the chat frame instead of
 *    waiting for `BLOB_HAVE` → `BLOB_HAS` → `BLOB_REQUEST` round-trips.
 * 4. **Unconditional foreground scan wake & heal backoff cap**: waking the BLE scan whenever
 *    the app comes on screen and capping long connect backoffs on explicit heal so nearby peers
 *    reconnect within seconds.
 */
object NetworkReliabilityPolicy {
    /** Safety timeout per `PARTIAL_WAKE_LOCK` acquire; renewed only while transfers stay active. */
    const val ACTIVE_TRANSFER_WAKE_LOCK_TIMEOUT_MS = 120_000L

    /** Poll cadence in [MeshService] for acquiring/releasing the scoped transfer WakeLock. */
    const val ACTIVE_TRANSFER_POLL_MS = 2_000L

    /** Faster anti-entropy / blob re-ask cadence while transfers or wants are actively pending. */
    const val ACTIVE_REOFFER_INTERVAL_MS = 12_000L

    /**
     * Post-send burst window after originating an outbound chat/attachment frame so the sender
     * keeps the CPU awake and retries promptly even if the user immediately leaves the app or
     * locks the screen right after tapping Send.
     */
    const val OUTBOUND_DELIVERY_BURST_MS = 90_000L

    /**
     * Maximum wire-blob size eligible for proactive 1:1 DM push. Kept strictly below
     * [BluetoothFetchGate.DECLARE_SIZE_FLOOR] (1 MB) so we never bypass the recipient's
     * "Ask before large Bluetooth downloads" preference.
     */
    const val PROACTIVE_PUSH_MAX_BYTES = BluetoothFetchGate.DECLARE_SIZE_FLOOR

    /**
     * On an explicit transport `heal()` (app resume, outbound send to unlinked peer, heartbeat),
     * cap any long per-peer connect backoff deadline to this ceiling so a previously out-of-range
     * friend can reconnect promptly once back nearby without resetting the failure streak.
     */
    const val HEAL_BACKOFF_CAP_MS = 5_000L

    /** Whether [MeshService] should currently hold the scoped `PARTIAL_WAKE_LOCK`. */
    fun shouldHoldTransferWakeLock(
        meshRunning: Boolean,
        isPaused: Boolean,
        hasActiveTransfers: Boolean,
    ): Boolean = meshRunning && !isPaused && hasActiveTransfers

    /**
     * Next delay before running [MeshManager.reofferToNeighbors]: shortens to
     * [ACTIVE_REOFFER_INTERVAL_MS] while transfers/wants are active, never exceeding
     * [normalIntervalMs] (preserving shorter intervals injected by tests).
     */
    fun nextReofferDelayMs(
        normalIntervalMs: Long,
        hasActiveTransfers: Boolean,
    ): Long {
        val safeNormal = normalIntervalMs.coerceAtLeast(1L)
        return if (hasActiveTransfers) {
            minOf(safeNormal, ACTIVE_REOFFER_INTERVAL_MS)
        } else {
            safeNormal
        }
    }

    /** Whether a post-send outbound delivery burst is still active at [nowMs]. */
    fun isWithinOutboundBurst(
        lastOutboundAtMs: Long,
        nowMs: Long,
    ): Boolean = lastOutboundAtMs > 0L && nowMs >= lastOutboundAtMs && (nowMs - lastOutboundAtMs) < OUTBOUND_DELIVERY_BURST_MS

    /**
     * Whether [MeshManager.sendChat] should proactively push a sealed 1:1 DM attachment blob to
     * a directly connected recipient right away.
     */
    fun shouldProactivelyPushDmAttachment(
        isDirectDm: Boolean,
        recipientLinked: Boolean,
        blobSizeBytes: Long,
    ): Boolean = isDirectDm && recipientLinked && blobSizeBytes in 1L until PROACTIVE_PUSH_MAX_BYTES

    /**
     * Whether the BLE scan loop should wake immediately on an [appVisible] edge.
     * Unconditional on foreground entry (no longer gated on Coded PHY being enabled).
     */
    fun shouldWakeScanOnAppVisible(appVisible: Boolean): Boolean = appVisible

    /**
     * Clamps a peer's connect backoff deadline during an explicit `heal()` so a long backoff
     * (up to 180 s) does not block immediate reconnection when a user opens the app or sends a
     * message, while leaving already-short or expired deadlines untouched.
     */
    fun capBackoffDeadlineOnHeal(
        existingNextAtMs: Long,
        nowMs: Long,
    ): Long {
        val capAt = nowMs + HEAL_BACKOFF_CAP_MS
        return if (existingNextAtMs > capAt) capAt else existingNextAtMs
    }
}
