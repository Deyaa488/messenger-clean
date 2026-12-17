package app.getknit.knit.data

import app.getknit.knit.ui.camera.CameraZoomPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Phase 12 Comprehensive Audit Unit Tests:
 * 1. Global Cryptographic Verification Badge propagation, 3-hop/4-hop relay, voice-call deferral, revocation, and forgery defense.
 * 2. CameraX Hardware Zoom Policy (clamping, pinch, presets, labels).
 * 3. Keyset-Cursor Pagination invariants over 1,250+ messages (no offset shift, no duplicates, concurrent inserts).
 */
class GlobalVerificationAndHistoryTest {

    // -------------------------------------------------------------------------
    // 1. Global Verification Badge & Developer Authority
    // -------------------------------------------------------------------------

    @Test
    fun developerSecretVerification_acceptsValidAndRejectsInvalid() {
        assertTrue(AdminAuthorityPolicy.verifyDeveloperSecret("925260974141062876057060151173"))
        assertTrue(AdminAuthorityPolicy.verifyDeveloperSecret("9252 6097 4141 0628 7605 7060 1511 73"))
        assertFalse(AdminAuthorityPolicy.verifyDeveloperSecret(""))
        assertFalse(AdminAuthorityPolicy.verifyDeveloperSecret("925260974141062876057060151174"))
        assertFalse(AdminAuthorityPolicy.verifyDeveloperSecret("admin"))
    }

    @Test
    fun signedVerifyAndRevoke_propagateGlobally_andRejectForgeries() {
        val devNode = "dev-node-aaa111"
        val peerB = "peer-node-bbb222"
        val userC = "user-node-ccc333"
        val attacker = "attacker-node-xxx999"

        val t1 = 1_770_000_001_000L
        val verifyAuth = AdminAuthorityPolicy.signCommand(devNode, "VERIFY", "$userC|$t1")
        val verifyCmd = CommunityModerationCodec.Command.VerifyUser(
            targetNodeId = userC,
            issuedAtMs = t1,
            auth = verifyAuth,
        )

        val encoded = CommunityModerationCodec.encode(verifyCmd)
        val decoded = CommunityModerationCodec.decode(encoded) as? CommunityModerationCodec.Command.VerifyUser
        assertNotNull("VerifyUser must round-trip through wire codec", decoded)
        assertEquals(userC, decoded!!.targetNodeId)
        assertEquals(verifyAuth, decoded.auth)

        assertTrue(
            "Peer B must trust cryptographically signed VERIFY from Dev A",
            AdminAuthorityPolicy.isAuthorizedAdmin(
                senderNodeId = devNode,
                localNodeId = peerB,
                localDevUnlocked = false,
                cmd = decoded,
            ),
        )

        val forgedCmd = CommunityModerationCodec.Command.VerifyUser(
            targetNodeId = attacker,
            issuedAtMs = t1 + 1000L,
            auth = "00000000000000000000000000000000",
        )
        assertFalse(
            "Unsigned/forged VERIFY must be rejected",
            AdminAuthorityPolicy.isAuthorizedAdmin(
                senderNodeId = attacker,
                localNodeId = peerB,
                localDevUnlocked = false,
                cmd = forgedCmd,
            ),
        )

        val tamperedCmd = decoded.copy(targetNodeId = attacker)
        assertFalse(
            "Tampered targetNodeId must fail HMAC verification",
            AdminAuthorityPolicy.verifyCommandAuth(devNode, "VERIFY", "${tamperedCmd.targetNodeId}|${tamperedCmd.issuedAtMs}", tamperedCmd.auth),
        )

        val t2 = t1 + 5_000L
        val revokeAuth = AdminAuthorityPolicy.signCommand(devNode, "UNVERIFY", "$userC|$t2")
        val revokeCmd = CommunityModerationCodec.Command.RevokeVerify(
            targetNodeId = userC,
            issuedAtMs = t2,
            auth = revokeAuth,
        )
        val decodedRevoke = CommunityModerationCodec.decode(CommunityModerationCodec.encode(revokeCmd))
        assertTrue(
            "Signed UNVERIFY must be authorized on remote peers",
            AdminAuthorityPolicy.isAuthorizedAdmin(
                senderNodeId = devNode,
                localNodeId = peerB,
                localDevUnlocked = false,
                cmd = decodedRevoke,
            ),
        )
    }

    @Test
    fun multiHopRelay_D1_to_D2_to_D3_to_D4_reactiveAndStoreAndForward_loopFree() {
        val dev1 = "device-1-dev"
        val dev2 = "device-2-relay"
        val dev3 = "device-3-remote"
        val dev4 = "device-4-late-joiner"
        val userX = "user-x-target"
        val t1 = 1_770_000_020_000L

        val signedRec = SignedVerifyRecord(
            targetNodeId = userX,
            verified = true,
            issuedAtMs = t1,
            issuerNodeId = dev1,
            auth = AdminAuthorityPolicy.signCommand(dev1, "VERIFY", "$userX|$t1"),
        )

        val coord2 = VerificationGossipCoordinator()
        val coord3 = VerificationGossipCoordinator()

        // Topology: D2 is ALREADY connected to D3 (D1 and D3 are NEVER directly connected).
        // Step 1: D2 learns User X's signed record from D1 -> Layer 2 reactive re-gossip immediately forwards to D3!
        val d2Records = mapOf(userX to signedRec)
        val d2Plan = coord2.onVerifiedRecordsUpdated(connectedPeerIds = setOf(dev1, dev3), records = d2Records, nowMs = t1)
        val wireToD3 = d2Plan.firstOrNull { it.first == dev3 }?.second
        assertNotNull("D2 must reactively forward newly learned verification state to already-connected D3", wireToD3)
        assertTrue(wireToD3!!.isNotEmpty())

        // Step 2: D3 decodes and cryptographically verifies the original developer signature (without trusting D2 as admin!)
        val decodedOnD3 = CommunityModerationCodec.decode(wireToD3.first()) as? CommunityModerationCodec.Command.SyncVerified
        assertNotNull(decodedOnD3)
        val relayedRec = decodedOnD3!!.records.first()
        assertTrue(
            AdminAuthorityPolicy.verifyCommandAuth(
                issuerNodeId = relayedRec.issuerNodeId,
                op = if (relayedRec.verified) "VERIFY" else "UNVERIFY",
                corePayload = "${relayedRec.targetNodeId}|${relayedRec.issuedAtMs}",
                authTag = relayedRec.auth,
            ),
        )
        assertEquals(userX, decodedOnD3!!.records.first().targetNodeId)
        assertTrue(decodedOnD3.records.first().verified)

        // Step 3: Loop-freedom check — repeating the same state on D2 produces ZERO duplicate sends
        val repeatPlan = coord2.onVerifiedRecordsUpdated(connectedPeerIds = setOf(dev1, dev3), records = d2Records, nowMs = t1 + 1000L)
        assertTrue("Identical digest must not cause gossip loops", repeatPlan.isEmpty())

        // Step 4: Store-and-forward / late joiner — hours later, D1 & D2 are gone; D4 connects to D3!
        val d3Records = mapOf(userX to decodedOnD3.records.first())
        val d3ToD4Plan = coord3.onNeighborsJoined(joinedPeerIds = setOf(dev4), records = d3Records, nowMs = t1 + 3_600_000L)
        assertEquals("D3 must carry signed verification state forward to late-joining D4", 1, d3ToD4Plan.size)
        assertEquals(dev4, d3ToD4Plan.first().first)
    }

    @Test
    fun voiceCallPriority_defersVerificationGossipDuringCall_andFlushesWhenCallEnds() {
        val dev1 = "device-1-dev"
        val dev3 = "device-3-remote"
        val userX = "user-x-target"
        val t1 = 1_770_000_030_000L

        val signedRec = SignedVerifyRecord(
            targetNodeId = userX,
            verified = true,
            issuedAtMs = t1,
            issuerNodeId = dev1,
            auth = AdminAuthorityPolicy.signCommand(dev1, "VERIFY", "$userX|$t1"),
        )
        val coord2 = VerificationGossipCoordinator()

        // Offline voice call starts on Device 2
        assertTrue(coord2.onCallActiveChanged(active = true, connectedPeerIds = setOf(dev3), records = emptyMap(), nowMs = t1).isEmpty())

        // Verification arrives mid-call -> MUST NOT transmit over radio while call is active
        val duringCall = coord2.onVerifiedRecordsUpdated(
            connectedPeerIds = setOf(dev3),
            records = mapOf(userX to signedRec),
            nowMs = t1 + 500L,
        )
        assertTrue("Verification gossip must yield to active voice call", duringCall.isEmpty())
        assertTrue("Deferred gossip must be queued, never silently dropped", coord2.isPendingFlush())

        // Voice call ends -> deferred verification MUST immediately flush to Device 3
        val afterCall = coord2.onCallActiveChanged(
            active = false,
            connectedPeerIds = setOf(dev3),
            records = mapOf(userX to signedRec),
            nowMs = t1 + 60_000L,
        )
        assertEquals("Deferred verification must flush to Device 3 once voice call ends", 1, afterCall.size)
        assertEquals(dev3, afterCall.first().first)
        assertFalse(coord2.isPendingFlush())
    }

    // -------------------------------------------------------------------------
    // 2. CameraX Hardware Zoom Policy
    // -------------------------------------------------------------------------

    @Test
    fun cameraZoomPolicy_clampsPinchAndBuildsHardwareBoundedPresets() {
        assertEquals(listOf(0.5f, 1f, 2f, 5f), CameraZoomPolicy.presetStops(0.5f, 10f))
        assertEquals(listOf(1f, 2f, 5f), CameraZoomPolicy.presetStops(1f, 8f))
        assertTrue(CameraZoomPolicy.presetStops(1f, 1f).isEmpty())

        assertEquals(10f, CameraZoomPolicy.applyPinch(6f, 2.5f, 0.5f, 10f), 0.001f)
        assertEquals(0.5f, CameraZoomPolicy.applyPinch(0.8f, 0.3f, 0.5f, 10f), 0.001f)
        assertEquals(2.4f, CameraZoomPolicy.applyPinch(1.2f, 2.0f, 0.5f, 10f), 0.001f)

        assertEquals("0.5x", CameraZoomPolicy.formatLabel(0.5f))
        assertEquals("1x", CameraZoomPolicy.formatLabel(1.0f))
        assertEquals("2.3x", CameraZoomPolicy.formatLabel(2.34f))
        assertEquals("5x", CameraZoomPolicy.formatLabel(5.02f))
    }

    // -------------------------------------------------------------------------
    // 3. Keyset-Cursor Pagination Invariants (1,250+ messages)
    // -------------------------------------------------------------------------

    private data class SimMsg(val id: String, val sentAt: Long, val attachmentHash: String? = null)

    private fun queryOlderPage(
        all: List<SimMsg>,
        beforeSentAt: Long,
        beforeId: String,
        limit: Int,
    ): List<SimMsg> {
        return all
            .filter { it.sentAt < beforeSentAt || (it.sentAt == beforeSentAt && it.id < beforeId) }
            .sortedWith(compareByDescending<SimMsg> { it.sentAt }.thenByDescending { it.id })
            .take(limit)
            .reversed()
    }

    @Test
    fun keysetPagination_traverses1250MessagesToFirstMessageWithConcurrentInserts() {
        val db = mutableListOf<SimMsg>()
        val baseTs = 1_700_000_000_000L
        for (i in 1..1250) {
            val ts = baseTs + (i / 3) * 1000L
            val id = "msg-%04d".format(i)
            val att = if (i % 50 == 0) "sha256-att-$i" else null
            db.add(SimMsg(id = id, sentAt = ts, attachmentHash = att))
        }

        val loaded = db
            .sortedWith(compareByDescending<SimMsg> { it.sentAt }.thenByDescending { it.id })
            .take(80)
            .reversed()
            .toMutableList()

        var nextIncomingIdx = 1251
        var pagesFetched = 0
        while (true) {
            for (k in 0 until 2) {
                val idx = nextIncomingIdx++
                db.add(SimMsg("msg-%04d".format(idx), baseTs + (idx / 3) * 1000L + 999_000L))
            }
            val oldest = loaded.first()
            val older = queryOlderPage(db, oldest.sentAt, oldest.id, limit = 80)
            if (older.isEmpty()) break
            loaded.addAll(0, older)
            pagesFetched++
            assertTrue("Pagination loop must terminate cleanly", pagesFetched < 30)
        }

        val loadedIds = loaded.map { it.id }
        assertEquals("No duplicate IDs allowed across pages", loadedIds.size, loadedIds.toSet().size)
        assertEquals(1250, loaded.size)
        assertEquals("msg-0001", loaded.first().id)
        assertEquals("msg-1250", loaded.last().id)
        assertEquals("sha256-att-50", loaded.first { it.id == "msg-0050" }.attachmentHash)
    }
}
