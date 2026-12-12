package app.getknit.knit.call

import app.getknit.knit.mesh.protocol.CallPayload
import app.getknit.knit.mesh.protocol.DirectInvite
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

@OptIn(ExperimentalCoroutinesApi::class)
class CallFailureDiagnosisTest {
    private val validSdp =
        listOf(
            "v=0",
            "o=- 1 1 IN IP4 127.0.0.1",
            "s=-",
            "t=0 0",
            "m=audio 9 UDP/TLS/RTP/SAVPF 111",
            "a=fingerprint:sha-256 00:11:22:33:44:55:66:77:88:99:AA:BB:CC:DD:EE:FF:00:11:22:33:44:55:66:77:88:99:AA:BB:CC:DD:EE:FF",
            "a=rtpmap:111 opus/48000/2",
        ).joinToString("\r\n")

    private fun fakeMedia(emitFailedOnAccept: Boolean = false): CallMedia =
        CallMedia { _, _, _, events ->
            object : CallSession {
                override suspend fun offer(): String = validSdp

                override suspend fun answer(remoteOffer: String): String = validSdp

                override suspend fun accept(remoteAnswer: String): Boolean {
                    if (emitFailedOnAccept) events(MediaEvent.Failed)
                    return true
                }

                override suspend fun restart(servers: List<TurnServer>): String = validSdp

                override suspend fun reanswer(
                    remoteOffer: String,
                    servers: List<TurnServer>,
                ): String = validSdp

                override fun addCandidates(lines: List<String>) {}

                override fun setMuted(muted: Boolean) {}

                override suspend fun route(): String? = null

                override fun close() {}
            }
        }

    private fun failingWifiDirect(): CallDirect =
        object : CallDirect {
            override val inbound: Flow<LaneEvent> = emptyFlow()

            override suspend fun invite(
                callId: String,
                peerId: String,
            ): DirectInvite =
                DirectInvite(
                    s = "DIRECT-ab-knit",
                    p = "passphrase1234",
                    o = 42000,
                    k = Base64.getEncoder().encodeToString(ByteArray(DIRECT_SECRET_BYTES) { 1 }),
                )

            override fun canJoin(
                peerId: String,
                prewarm: Boolean,
            ): Boolean = false

            override fun join(
                callId: String,
                peerId: String,
                invite: DirectInvite,
            ) {}

            override fun host(
                callId: String,
                peerId: String,
                invite: DirectInvite,
            ) {}

            override fun mirror(
                callId: String,
                payload: CallPayload,
            ) {}

            override fun candidates(
                callId: String,
                lines: List<String>,
            ) {}

            override fun pending(callId: String): Boolean = false

            override fun end(
                callId: String,
                terminal: CallPayload?,
            ) {}

            override val link: StateFlow<DirectLink?> = MutableStateFlow(null)
        }

    @Test
    fun clockSkewBetweenPhonesDoesNotDropOfferAsMissedCall() =
        runTest {
            // Simulate 90-second clock skew between caller (Alice) and callee (Bob).
            val aliceClockMs = 1_090_000L
            val bobClockMs = 1_000_000L
            val bobLogs = mutableListOf<String>()

            lateinit var alice: CallManager
            lateinit var bob: CallManager

            alice =
                CallManager(
                    signals = { peerId, payload ->
                        if (peerId == "bob") {
                            launch { bob.onSignal("alice", payload, aliceClockMs) }
                            true
                        } else {
                            false
                        }
                    },
                    turn = TurnSource.None,
                    media = fakeMedia(),
                    scope = backgroundScope,
                    selfId = { "alice" },
                    clock = { aliceClockMs },
                )

            bob =
                CallManager(
                    signals = { peerId, payload ->
                        if (peerId == "alice") {
                            launch { alice.onSignal("bob", payload, bobClockMs) }
                            true
                        } else {
                            false
                        }
                    },
                    turn = TurnSource.None,
                    media = fakeMedia(),
                    scope = backgroundScope,
                    selfId = { "bob" },
                    clock = { bobClockMs },
                    log = { bobLogs += it },
                )

            val refusal = alice.start("bob", CallKind.LIVE)
            assertNull("Live call should not be refused", refusal)
            runCurrent()

            // A 90s clock skew between two phones in foreground must still alert Bob instead of silently failing as missed.
            assertEquals("Bob should alert despite 90s clock skew (logs=$bobLogs)", CallPhase.Alerting, bob.state.value?.phase)
            assertEquals("Alice should hear RINGING back", CallPhase.Ringing, alice.state.value?.phase)
        }

    @Test
    fun wifiDirectFailureWithoutTurnSurfacesRouteErrorInsteadOfSilentMissedCall() =
        runTest {
            val clockMs = 2_000_000L
            val aliceLogs = mutableListOf<String>()
            val bobLogs = mutableListOf<String>()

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
                    turn = TurnSource.None,
                    media = fakeMedia(emitFailedOnAccept = true),
                    scope = backgroundScope,
                    selfId = { "alice" },
                    clock = { clockMs },
                    direct = failingWifiDirect(),
                    log = { aliceLogs += it },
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
                    turn = TurnSource.None,
                    media = fakeMedia(),
                    scope = backgroundScope,
                    selfId = { "bob" },
                    clock = { clockMs },
                    direct = failingWifiDirect(),
                    log = { bobLogs += it },
                )

            assertNull(alice.start("bob", CallKind.LIVE))
            runCurrent()

            val bobCallId = bob.state.value?.id
            assertNotNull("Bob should have received the offer", bobCallId)
            assertTrue(bob.answer(bobCallId!!))
            runCurrent()

            // Wi-Fi Direct join failed + no TURN + ICE failed -> must surface explicit network/route failure, NOT silent missed call.
            assertEquals(CallPhase.Ended, alice.state.value?.phase)
            assertEquals(CallPayload.REASON_NO_ROUTE, alice.state.value?.reason)
            assertFalse("Caller should not mark route failure as missed", alice.state.value?.missed ?: true)
            assertTrue(
                "Caller state should flag unreachable/route failure for clear UI error (logs=$aliceLogs)",
                alice.state.value?.unreachable == true,
            )
            assertTrue(
                "Callee logs should record Wi-Fi Direct join skip (logs=$bobLogs)",
                bobLogs.any { it.contains("wifi_direct_join_skipped") },
            )
            assertTrue(
                "Caller logs should record ICE no_route failure (logs=$aliceLogs)",
                aliceLogs.any { it.contains("ice_failed_no_route") },
            )
        }
}
