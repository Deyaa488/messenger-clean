package app.getknit.knit.call

import app.getknit.knit.mesh.protocol.CallPayload
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CallFlowAuditTest {
    private val noTurn =
        object : TurnSource {
            override suspend fun turnServers(peerId: String): List<TurnServer> = emptyList()
        }

    private val offlineWalkie =
        object : CallWalkie {
            override val enabled: Boolean = true

            override suspend fun capable(peerId: String): Boolean = true

            override suspend fun liveLikely(peerId: String): Boolean = false
        }

    @Test
    fun twoSidedAutoCallConnectsMutesAndHangsUpCleanly() =
        runTest {
            var clockMs = 1_000_000L
            lateinit var alice: CallManager
            lateinit var bob: CallManager

            alice =
                CallManager(
                    signals = { peerId, payload ->
                        if (peerId == "bob") {
                            launch { bob.onSignal("alice", payload, clockMs) }
                            true
                        } else {
                            false
                        }
                    },
                    turn = noTurn,
                    media = CallMedia.None,
                    scope = backgroundScope,
                    selfId = { "alice" },
                    clock = { clockMs },
                    walkie = offlineWalkie,
                )

            bob =
                CallManager(
                    signals = { peerId, payload ->
                        if (peerId == "alice") {
                            launch { alice.onSignal("bob", payload, clockMs) }
                            true
                        } else {
                            false
                        }
                    },
                    turn = noTurn,
                    media = CallMedia.None,
                    scope = backgroundScope,
                    selfId = { "bob" },
                    clock = { clockMs },
                    walkie = offlineWalkie,
                )

            // 1. Alice places AUTO call (falls back cleanly to walkie over mesh when offline)
            val refusal = alice.start("bob", CallKind.AUTO)
            assertNull("AUTO call over mesh should not be refused", refusal)
            advanceUntilIdle()

            assertEquals(CallPhase.Ringing, alice.state.value?.phase)
            assertEquals("bob", alice.state.value?.peerId)
            assertEquals(CallPhase.Alerting, bob.state.value?.phase)
            assertEquals("alice", bob.state.value?.peerId)

            // 2. Bob answers -> both sides reach Connected
            val bobCallId = bob.state.value?.id
            assertNotNull(bobCallId)
            assertTrue(bob.answer(bobCallId!!))
            advanceUntilIdle()

            assertEquals(CallPhase.Connected, alice.state.value?.phase)
            assertEquals(CallPhase.Connected, bob.state.value?.phase)

            // 3. Mute state synchronizes through CallManager
            alice.setMuted(true)
            assertEquals(true, alice.state.value?.muted)
            alice.setMuted(false)
            assertEquals(false, alice.state.value?.muted)

            // 4. Busy refusal while in an active call
            assertEquals(CallRefusal.BUSY, alice.start("charlie", CallKind.AUTO))

            // 5. Bob hangs up -> both sides end cleanly with REASON_USER
            bob.hangUp()
            advanceUntilIdle()

            assertEquals(CallPhase.Ended, alice.state.value?.phase)
            assertEquals(CallPayload.REASON_USER, alice.state.value?.reason)
            assertEquals(CallPhase.Ended, bob.state.value?.phase)
            assertEquals(CallPayload.REASON_USER, bob.state.value?.reason)
        }

    @Test
    fun declineWithReasonUserEndsCallOnBothSides() =
        runTest {
            val clockMs = 2_000_000L
            lateinit var alice: CallManager
            lateinit var bob: CallManager

            alice =
                CallManager(
                    signals = { peerId, payload ->
                        if (peerId == "bob") {
                            launch { bob.onSignal("alice", payload, clockMs) }
                            true
                        } else {
                            false
                        }
                    },
                    turn = noTurn,
                    media = CallMedia.None,
                    scope = backgroundScope,
                    selfId = { "alice" },
                    clock = { clockMs },
                    walkie = offlineWalkie,
                )

            bob =
                CallManager(
                    signals = { peerId, payload ->
                        if (peerId == "alice") {
                            launch { alice.onSignal("bob", payload, clockMs) }
                            true
                        } else {
                            false
                        }
                    },
                    turn = noTurn,
                    media = CallMedia.None,
                    scope = backgroundScope,
                    selfId = { "bob" },
                    clock = { clockMs },
                    walkie = offlineWalkie,
                )

            assertNull(alice.start("bob", CallKind.AUTO))
            advanceUntilIdle()

            val bobCallId = bob.state.value?.id
            assertNotNull(bobCallId)
            bob.decline(bobCallId!!, CallPayload.REASON_USER)
            advanceUntilIdle()

            assertEquals(CallPhase.Ended, alice.state.value?.phase)
            assertEquals(CallPayload.REASON_USER, alice.state.value?.reason)
            assertEquals(CallPhase.Ended, bob.state.value?.phase)
            assertFalse(bob.state.value?.missed ?: true)
        }

    @Test
    fun callingSelfIsRefused() =
        runTest {
            val manager =
                CallManager(
                    signals = { _, _ -> true },
                    turn = noTurn,
                    media = CallMedia.None,
                    scope = backgroundScope,
                    selfId = { "alice" },
                    walkie = offlineWalkie,
                )
            assertEquals(CallRefusal.SELF, manager.start("alice", CallKind.AUTO))
        }
}
