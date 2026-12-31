package app.getknit.knit.call

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

class CallHotspotCoordinatorTest {
    private class FakeHotspotPlatform(
        private val initialLan: Boolean = false,
        private val startResult: Result<HotspotCredentials> =
            Result.success(HotspotCredentials("WavonCall_A1B2", "pass-998877")),
        private val joinDelayMs: Long = 30L,
        private val joinSucceeds: Boolean = true,
    ) : CallHotspotPlatform {
        val startCount = AtomicInteger(0)
        val joinCount = AtomicInteger(0)
        val stopCount = AtomicInteger(0)
        val leaveCount = AtomicInteger(0)
        val joinedCredentials = CopyOnWriteArrayList<HotspotCredentials>()
        @Volatile var lanActive = initialLan

        override suspend fun startLocalOnlyHotspot(): Result<HotspotCredentials> {
            startCount.incrementAndGet()
            if (startResult.isSuccess) lanActive = true
            return startResult
        }

        override suspend fun joinHotspot(credentials: HotspotCredentials): Boolean {
            joinCount.incrementAndGet()
            joinedCredentials.add(credentials)
            delay(joinDelayMs)
            if (joinSucceeds) lanActive = true
            return joinSucceeds
        }

        override fun stopHotspot() {
            stopCount.incrementAndGet()
            lanActive = initialLan
        }

        override fun leaveHotspot() {
            leaveCount.incrementAndGet()
            lanActive = initialLan
        }

        override fun hasActiveLocalLan(): Boolean = lanActive
    }

    @Test
    fun scenario1_preAnswerHotspotDeliveredAndJoinedBeforeCalleeAnswers() =
        runBlocking {
            val callerPlatform = FakeHotspotPlatform()
            val calleePlatform = FakeHotspotPlatform()
            lateinit var caller: CallHotspotCoordinator
            lateinit var callee: CallHotspotCoordinator

            caller =
                CallHotspotCoordinator(
                    signals = { _, raw ->
                        callee.onSignal("peer-caller", raw)
                        true
                    },
                    platform = callerPlatform,
                    scope = this,
                    io = Dispatchers.IO,
                    retryIntervalMs = 50L,
                )
            callee =
                CallHotspotCoordinator(
                    signals = { _, raw ->
                        caller.onSignal("peer-callee", raw)
                        true
                    },
                    platform = calleePlatform,
                    scope = this,
                    io = Dispatchers.IO,
                    retryIntervalMs = 50L,
                )

            // Caller starts hotspot while ringing (before callee answers)
            caller.startHosting(callId = "call-pre-1", peerId = "peer-callee")

            val deadline = System.currentTimeMillis() + 3_000L
            while (System.currentTimeMillis() < deadline &&
                (caller.state.value.phase != CallHotspotPhase.HostingPeerReady ||
                    callee.state.value.phase != CallHotspotPhase.JoinedPeerHotspot)
            ) {
                delay(20)
            }

            assertEquals(CallHotspotPhase.HostingPeerReady, caller.state.value.phase)
            assertEquals(CallHotspotPhase.JoinedPeerHotspot, callee.state.value.phase)
            assertEquals(1, calleePlatform.joinCount.get())
            assertEquals("WavonCall_A1B2", calleePlatform.joinedCredentials.first().ssid)
            assertEquals("pass-998877", calleePlatform.joinedCredentials.first().passphrase)
            caller.stopForCall("call-pre-1")
            callee.stopForCall("call-pre-1")
        }

    @Test
    fun scenario2_droppedFirstTwoBluetoothPacketsRecoveredByRetryLoopWithZeroDuplicateJoins() =
        runBlocking {
            val callerPlatform = FakeHotspotPlatform()
            val calleePlatform = FakeHotspotPlatform()
            val sentOffers = AtomicInteger(0)
            lateinit var caller: CallHotspotCoordinator
            lateinit var callee: CallHotspotCoordinator

            caller =
                CallHotspotCoordinator(
                    signals = { _, raw ->
                        val msg = CallHotspotWireMessage.decode(raw)
                        if (msg?.type == CallHotspotWireMessage.TYPE_OFFER) {
                            val n = sentOffers.incrementAndGet()
                            // Drop first 2 offers to simulate Bluetooth packet loss / timing gap!
                            if (n <= 2) return@CallHotspotCoordinator true
                        }
                        callee.onSignal("peer-caller", raw)
                        true
                    },
                    platform = callerPlatform,
                    scope = this,
                    io = Dispatchers.IO,
                    retryIntervalMs = 40L,
                )
            callee =
                CallHotspotCoordinator(
                    signals = { _, raw ->
                        caller.onSignal("peer-callee", raw)
                        true
                    },
                    platform = calleePlatform,
                    scope = this,
                    io = Dispatchers.IO,
                    retryIntervalMs = 40L,
                )

            caller.startHosting(callId = "call-retry-2", peerId = "peer-callee")

            val deadline = System.currentTimeMillis() + 3_000L
            while (System.currentTimeMillis() < deadline &&
                (caller.state.value.phase != CallHotspotPhase.HostingPeerReady ||
                    callee.state.value.phase != CallHotspotPhase.JoinedPeerHotspot)
            ) {
                delay(20)
            }

            assertTrue("Expected at least 3 offer attempts due to 2 drops", sentOffers.get() >= 3)
            assertEquals(CallHotspotPhase.HostingPeerReady, caller.state.value.phase)
            assertEquals(CallHotspotPhase.JoinedPeerHotspot, callee.state.value.phase)
            assertEquals("Duplicate joins must never happen", 1, calleePlatform.joinCount.get())
            caller.stopForCall("call-retry-2")
            callee.stopForCall("call-retry-2")
        }

    @Test
    fun scenario3_reverseDirectionCalleeHostsAfterAnsweringAndCallerJoinsAutomatically() =
        runBlocking {
            val callerPlatform = FakeHotspotPlatform()
            val calleePlatform = FakeHotspotPlatform(
                startResult = Result.success(HotspotCredentials("WavonCallee_AP", "secret-callee")),
            )
            lateinit var caller: CallHotspotCoordinator
            lateinit var callee: CallHotspotCoordinator

            caller =
                CallHotspotCoordinator(
                    signals = { _, raw ->
                        callee.onSignal("peer-caller", raw)
                        true
                    },
                    platform = callerPlatform,
                    scope = this,
                    io = Dispatchers.IO,
                    retryIntervalMs = 40L,
                )
            callee =
                CallHotspotCoordinator(
                    signals = { _, raw ->
                        caller.onSignal("peer-callee", raw)
                        true
                    },
                    platform = calleePlatform,
                    scope = this,
                    io = Dispatchers.IO,
                    retryIntervalMs = 40L,
                )

            // Callee starts hotspot mid-call (after answering)
            callee.startHosting(callId = "call-mid-3", peerId = "peer-caller")

            val deadline = System.currentTimeMillis() + 3_000L
            while (System.currentTimeMillis() < deadline &&
                (callee.state.value.phase != CallHotspotPhase.HostingPeerReady ||
                    caller.state.value.phase != CallHotspotPhase.JoinedPeerHotspot)
            ) {
                delay(20)
            }

            assertEquals(CallHotspotPhase.HostingPeerReady, callee.state.value.phase)
            assertEquals(CallHotspotPhase.JoinedPeerHotspot, caller.state.value.phase)
            assertEquals("WavonCallee_AP", callerPlatform.joinedCredentials.first().ssid)

            // Ending call tears down BOTH host reservation and peer network callback cleanly!
            callee.stopForCall("call-mid-3")
            delay(100)
            assertEquals(CallHotspotPhase.Idle, callee.state.value.phase)
            assertEquals(CallHotspotPhase.Idle, caller.state.value.phase)
            assertTrue(calleePlatform.stopCount.get() >= 1)
            assertTrue(callerPlatform.leaveCount.get() >= 1)
        }

    @Test
    fun scenario4_joinedSignalNotifiesHostAndJoinerForImmediateIceRestart() =
        runBlocking {
            val callerPlatform = FakeHotspotPlatform()
            val calleePlatform = FakeHotspotPlatform()
            val callerNegotiating = CopyOnWriteArrayList<String>()
            val calleeNegotiating = CopyOnWriteArrayList<String>()
            val callerReady = CopyOnWriteArrayList<String>()
            val calleeReady = CopyOnWriteArrayList<String>()
            lateinit var caller: CallHotspotCoordinator
            lateinit var callee: CallHotspotCoordinator

            caller =
                CallHotspotCoordinator(
                    signals = { _, raw ->
                        callee.onSignal("peer-caller", raw)
                        true
                    },
                    platform = callerPlatform,
                    scope = this,
                    io = Dispatchers.IO,
                    retryIntervalMs = 40L,
                    onHotspotNegotiating = { callerNegotiating.add(it) },
                    onLocalNetworkReady = { callerReady.add(it) },
                )
            callee =
                CallHotspotCoordinator(
                    signals = { _, raw ->
                        caller.onSignal("peer-callee", raw)
                        true
                    },
                    platform = calleePlatform,
                    scope = this,
                    io = Dispatchers.IO,
                    retryIntervalMs = 40L,
                    onHotspotNegotiating = { calleeNegotiating.add(it) },
                    onLocalNetworkReady = { calleeReady.add(it) },
                )

            caller.startHosting(callId = "call-ice-4", peerId = "peer-callee")

            val deadline = System.currentTimeMillis() + 3_000L
            while (System.currentTimeMillis() < deadline &&
                (callerReady.isEmpty() || calleeReady.isEmpty())
            ) {
                delay(20)
            }

            assertEquals(listOf("call-ice-4"), callerNegotiating.toList())
            assertEquals(listOf("call-ice-4"), calleeNegotiating.toList())
            assertEquals(listOf("call-ice-4"), callerReady.toList())
            assertEquals(listOf("call-ice-4"), calleeReady.toList())
            assertEquals(CallHotspotPhase.HostingPeerReady, caller.state.value.phase)
            assertEquals(CallHotspotPhase.JoinedPeerHotspot, callee.state.value.phase)
            caller.stopForCall("call-ice-4")
            delay(80)
        }

    @Test
    fun scenario5_backgroundJoinFailureRetriesOnceInForeground() =
        runBlocking {
            val callerPlatform = FakeHotspotPlatform()
            val joinAttempts = AtomicInteger(0)
            val calleePlatform =
                object : CallHotspotPlatform {
                    override suspend fun startLocalOnlyHotspot(): Result<HotspotCredentials> =
                        Result.failure(IllegalStateException("unused"))

                    override suspend fun joinHotspot(credentials: HotspotCredentials): Boolean {
                        delay(20)
                        return joinAttempts.incrementAndGet() >= 2
                    }

                    override fun stopHotspot() = Unit

                    override fun leaveHotspot() = Unit

                    override fun hasActiveLocalLan(): Boolean = joinAttempts.get() >= 2
                }
            lateinit var caller: CallHotspotCoordinator
            lateinit var callee: CallHotspotCoordinator

            caller =
                CallHotspotCoordinator(
                    signals = { _, raw ->
                        callee.onSignal("peer-caller", raw)
                        true
                    },
                    platform = callerPlatform,
                    scope = this,
                    io = Dispatchers.IO,
                    retryIntervalMs = 40L,
                )
            callee =
                CallHotspotCoordinator(
                    signals = { _, raw ->
                        caller.onSignal("peer-callee", raw)
                        true
                    },
                    platform = calleePlatform,
                    scope = this,
                    io = Dispatchers.IO,
                    retryIntervalMs = 40L,
                )

            caller.startHosting(callId = "call-bg-5", peerId = "peer-callee")

            val failDeadline = System.currentTimeMillis() + 3_000L
            while (System.currentTimeMillis() < failDeadline && callee.state.value.phase != CallHotspotPhase.Failed) {
                delay(20)
            }
            assertEquals(CallHotspotPhase.Failed, callee.state.value.phase)
            assertEquals("join_failed", callee.state.value.errorCode)

            callee.retryPendingJoinIfForeground("call-bg-5")

            val okDeadline = System.currentTimeMillis() + 3_000L
            while (System.currentTimeMillis() < okDeadline && callee.state.value.phase != CallHotspotPhase.JoinedPeerHotspot) {
                delay(20)
            }
            assertEquals(2, joinAttempts.get())
            assertEquals(CallHotspotPhase.JoinedPeerHotspot, callee.state.value.phase)
            caller.stopForCall("call-bg-5")
            delay(80)
        }
}
