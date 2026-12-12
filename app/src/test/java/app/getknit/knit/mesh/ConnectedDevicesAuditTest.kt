package app.getknit.knit.mesh

import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ConnectedDevicesAuditTest {
    private fun fakeTransport(
        kind: TransportKind,
        viaInternet: Boolean = false,
        shortRange: Boolean = (kind == TransportKind.Bluetooth || kind == TransportKind.WifiAware),
        neighbors: MutableStateFlow<Set<Peer>>,
        reachable: MutableStateFlow<Set<Peer>> = neighbors,
    ): MeshTransport =
        mockk<MeshTransport>(relaxed = true).also { t ->
            every { t.kind } returns kind
            every { t.viaInternet } returns viaInternet
            every { t.shortRange } returns shortRange
            every { t.neighbors } returns neighbors
            every { t.reachable } returns reachable
            every { t.near } returns reachable
            every { t.health } returns MutableStateFlow(TransportHealth.Healthy)
            every { t.inbound } returns emptyFlow()
            every { t.incomingFiles } returns emptyFlow()
            every { t.incomingDigests } returns emptyFlow()
            every { t.radioContended } returns MutableStateFlow(false)
            every { t.initiatorHeld } returns MutableStateFlow(false)
            every { t.switchedOff } returns MutableStateFlow(false)
            every { t.dormant } returns MutableStateFlow(false)
            every { t.awareCandidatesNear } returns MutableStateFlow(emptySet())
            every { t.awareCandidatesHeard } returns MutableStateFlow(emptySet())
            every { t.freeLinked } returns MutableStateFlow(emptySet())
            every { t.seesNewcomers } returns MutableStateFlow(false)
        }

    @Test
    fun shortRangeReachableDeduplicatesAcrossTransportsAndDropsDisconnectedPeers() =
        runTest {
            val btPeers = MutableStateFlow(setOf(Peer("peer-A", protoVersion = 2), Peer("peer-B")))
            val awarePeers = MutableStateFlow(setOf(Peer("peer-A", protoVersion = 3)))
            val internetPeers = MutableStateFlow(setOf(Peer("remote-peer-C")))

            val composite =
                CompositeMeshTransport(
                    children =
                        listOf(
                            fakeTransport(TransportKind.Bluetooth, neighbors = btPeers),
                            fakeTransport(TransportKind.WifiAware, neighbors = awarePeers),
                            fakeTransport(TransportKind.DirectLink, viaInternet = true, neighbors = internetPeers),
                        ),
                    scope = backgroundScope,
                )

            advanceUntilIdle()

            // peer-A is on both BT and Wi-Fi Aware -> deduplicated to 1 entry; remote-peer-C is internet-only -> excluded from shortRangeReachable
            val initialIds = composite.shortRangeReachable.value.map { it.nodeId }.toSet()
            assertEquals(setOf("peer-A", "peer-B"), initialIds)
            assertEquals(2, composite.shortRangeReachable.value.size)

            // peer-A disconnects from Bluetooth but remains connected on Wi-Fi Aware -> still connected
            btPeers.value = setOf(Peer("peer-B"))
            advanceUntilIdle()
            assertEquals(setOf("peer-A", "peer-B"), composite.shortRangeReachable.value.map { it.nodeId }.toSet())

            // peer-A disconnects from Wi-Fi Aware and peer-B disconnects from Bluetooth -> 0 connected nearby devices
            awarePeers.value = emptySet()
            btPeers.value = emptySet()
            advanceUntilIdle()
            assertTrue("Disconnected peers must be removed from shortRangeReachable", composite.shortRangeReachable.value.isEmpty())
        }

    @Test
    fun longRangeLoraSightingsAreExcludedFromShortRangeConnectedDevices() =
        runTest {
            val btPeers = MutableStateFlow<Set<Peer>>(emptySet())
            val loraPeers = MutableStateFlow(setOf(Peer("lora-distant-peer")))

            val composite =
                CompositeMeshTransport(
                    children =
                        listOf(
                            fakeTransport(TransportKind.Bluetooth, neighbors = btPeers),
                            fakeTransport(TransportKind.LoRa, neighbors = loraPeers),
                        ),
                    scope = backgroundScope,
                )

            advanceUntilIdle()

            // LoRa is in composite.reachable, NOT in composite.shortRangeReachable
            assertTrue(composite.shortRangeReachable.value.isEmpty())
            assertEquals(setOf("lora-distant-peer"), composite.reachable.value.map { it.nodeId }.toSet())
        }
}
