package app.getknit.knit.mesh

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests for [NetworkReliabilityPolicy] covering scoped transfer WakeLock gating,
 * adaptive re-offer cadence, post-send outbound delivery bursts, proactive 1:1 DM attachment
 * push size/routing guards, foreground scan wake, and heal backoff capping.
 */
class NetworkReliabilityPolicyTest {

    @Test
    fun transferWakeLock_heldOnlyWhenRunningUnpausedAndActive() {
        assertTrue(
            NetworkReliabilityPolicy.shouldHoldTransferWakeLock(
                meshRunning = true,
                isPaused = false,
                hasActiveTransfers = true,
            ),
        )
        assertFalse(
            NetworkReliabilityPolicy.shouldHoldTransferWakeLock(
                meshRunning = true,
                isPaused = false,
                hasActiveTransfers = false,
            ),
        )
        assertFalse(
            NetworkReliabilityPolicy.shouldHoldTransferWakeLock(
                meshRunning = false,
                isPaused = false,
                hasActiveTransfers = true,
            ),
        )
        assertFalse(
            NetworkReliabilityPolicy.shouldHoldTransferWakeLock(
                meshRunning = true,
                isPaused = true,
                hasActiveTransfers = true,
            ),
        )
    }

    @Test
    fun nextReofferDelay_speedsUpDuringActiveTransfersAndPreservesShorterTestIntervals() {
        assertEquals(
            NetworkReliabilityPolicy.ACTIVE_REOFFER_INTERVAL_MS,
            NetworkReliabilityPolicy.nextReofferDelayMs(
                normalIntervalMs = 60_000L,
                hasActiveTransfers = true,
            ),
        )
        assertEquals(
            60_000L,
            NetworkReliabilityPolicy.nextReofferDelayMs(
                normalIntervalMs = 60_000L,
                hasActiveTransfers = false,
            ),
        )
        assertEquals(
            500L,
            NetworkReliabilityPolicy.nextReofferDelayMs(
                normalIntervalMs = 500L,
                hasActiveTransfers = true,
            ),
        )
    }

    @Test
    fun outboundBurst_tracksWindowAndRejectsExpiredOrZeroTimestamps() {
        val sentAt = 100_000L
        assertFalse(NetworkReliabilityPolicy.isWithinOutboundBurst(0L, sentAt))
        assertTrue(NetworkReliabilityPolicy.isWithinOutboundBurst(sentAt, sentAt))
        assertTrue(
            NetworkReliabilityPolicy.isWithinOutboundBurst(
                sentAt,
                sentAt + NetworkReliabilityPolicy.OUTBOUND_DELIVERY_BURST_MS - 1L,
            ),
        )
        assertFalse(
            NetworkReliabilityPolicy.isWithinOutboundBurst(
                sentAt,
                sentAt + NetworkReliabilityPolicy.OUTBOUND_DELIVERY_BURST_MS,
            ),
        )
        assertFalse(NetworkReliabilityPolicy.isWithinOutboundBurst(sentAt, sentAt - 1L))
    }

    @Test
    fun proactiveDmPush_allowedOnlyForLinkedDirectDmUnderBluetoothFetchFloor() {
        assertTrue(
            NetworkReliabilityPolicy.shouldProactivelyPushDmAttachment(
                isDirectDm = true,
                recipientLinked = true,
                blobSizeBytes = 250_000L,
            ),
        )
        assertFalse(
            NetworkReliabilityPolicy.shouldProactivelyPushDmAttachment(
                isDirectDm = true,
                recipientLinked = true,
                blobSizeBytes = BluetoothFetchGate.DECLARE_SIZE_FLOOR,
            ),
        )
        assertFalse(
            NetworkReliabilityPolicy.shouldProactivelyPushDmAttachment(
                isDirectDm = true,
                recipientLinked = true,
                blobSizeBytes = 0L,
            ),
        )
        assertFalse(
            NetworkReliabilityPolicy.shouldProactivelyPushDmAttachment(
                isDirectDm = false,
                recipientLinked = true,
                blobSizeBytes = 250_000L,
            ),
        )
        assertFalse(
            NetworkReliabilityPolicy.shouldProactivelyPushDmAttachment(
                isDirectDm = true,
                recipientLinked = false,
                blobSizeBytes = 250_000L,
            ),
        )
    }

    @Test
    fun wakeScanOnAppVisible_alwaysWakesWhenVisible() {
        assertTrue(NetworkReliabilityPolicy.shouldWakeScanOnAppVisible(true))
        assertFalse(NetworkReliabilityPolicy.shouldWakeScanOnAppVisible(false))
    }

    @Test
    fun capBackoffDeadlineOnHeal_clampsLongBackoffsWithoutExtendingShortOrExpiredOnes() {
        val now = 50_000L
        assertEquals(
            now + NetworkReliabilityPolicy.HEAL_BACKOFF_CAP_MS,
            NetworkReliabilityPolicy.capBackoffDeadlineOnHeal(now + 180_000L, now),
        )
        assertEquals(
            now + 2_000L,
            NetworkReliabilityPolicy.capBackoffDeadlineOnHeal(now + 2_000L, now),
        )
        assertEquals(
            now - 1_000L,
            NetworkReliabilityPolicy.capBackoffDeadlineOnHeal(now - 1_000L, now),
        )
    }
}
