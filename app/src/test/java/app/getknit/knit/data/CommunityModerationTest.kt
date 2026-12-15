package app.getknit.knit.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CommunityModerationTest {
    private class InMemoryStorage : ModerationStorage {
        private var data: String? = null

        override fun load(): String? = data

        override fun save(json: String) {
            data = json
        }
    }

    @Test
    fun strictTwoTierHierarchy_onlyDeveloperCanPromoteOrDemote_moderatorsCannotEscalate() {
        val engine = CommunityModerationEngine(InMemoryStorage())
        val dev = "node_dev"
        val alice = "node_alice"
        val bob = "node_bob"

        // Normal user cannot promote
        assertFalse(
            engine.applyCommand(
                senderNodeId = alice,
                senderName = "Alice",
                senderIsDeveloperAuthority = false,
                cmd = CommunityModerationCodec.Command.Promote(bob),
            ),
        )
        assertFalse(engine.isModerator(bob))

        // Developer promotes Alice -> succeeds
        assertTrue(
            engine.applyCommand(
                senderNodeId = dev,
                senderName = "Deyaa",
                senderIsDeveloperAuthority = true,
                cmd = CommunityModerationCodec.Command.Promote(alice),
            ),
        )
        assertTrue(engine.isModerator(alice))

        // Alice (now a Moderator) attempts to promote Bob -> STRICTLY REJECTED
        assertFalse(
            engine.applyCommand(
                senderNodeId = alice,
                senderName = "Alice",
                senderIsDeveloperAuthority = false,
                cmd = CommunityModerationCodec.Command.Promote(bob),
            ),
        )
        assertFalse(engine.isModerator(bob))

        // Alice attempts to demote anyone -> STRICTLY REJECTED
        assertFalse(
            engine.applyCommand(
                senderNodeId = alice,
                senderName = "Alice",
                senderIsDeveloperAuthority = false,
                cmd = CommunityModerationCodec.Command.Demote(alice),
            ),
        )
        assertTrue(engine.isModerator(alice))

        // Developer revokes Alice -> succeeds immediately, permissions vanish
        assertTrue(
            engine.applyCommand(
                senderNodeId = dev,
                senderName = "Deyaa",
                senderIsDeveloperAuthority = true,
                cmd = CommunityModerationCodec.Command.Demote(alice),
            ),
        )
        assertFalse(engine.isModerator(alice))
        assertFalse(
            engine.applyCommand(
                senderNodeId = alice,
                senderName = "Alice",
                senderIsDeveloperAuthority = false,
                cmd = CommunityModerationCodec.Command.Pin("nearby", "msg_1"),
            ),
        )
    }

    @Test
    fun moderatorMuteAutoExpires_andCannotMuteDeveloper_andAuditLogIsDeveloperOnly() {
        val engine = CommunityModerationEngine(InMemoryStorage())
        val dev = "node_dev"
        val mod = "node_mod"
        val member = "node_member"
        val t0 = 1_700_000_000_000L

        assertTrue(engine.applyCommand(dev, "Deyaa", true, CommunityModerationCodec.Command.Promote(mod), nowMs = t0))

        // Moderator cannot mute developer
        val fourHoursMs = 4L * 3600_000L
        assertFalse(
            engine.applyCommand(
                mod,
                "Mod",
                false,
                CommunityModerationCodec.Command.Mute(dev, 4, t0 + fourHoursMs, issuedAtMs = t0),
                nowMs = t0,
            ),
        )
        assertNull(engine.activeMuteFor(dev, nowMs = t0 + 1000L))

        // Moderator mutes regular member for 4 hours
        assertTrue(
            engine.applyCommand(
                mod,
                "Mod",
                false,
                CommunityModerationCodec.Command.Mute(member, 4, t0 + fourHoursMs, issuedAtMs = t0),
                nowMs = t0,
            ),
        )
        assertNotNull(engine.activeMuteFor(member, nowMs = t0 + 60_000L))

        // Auto-expires once 4 hours elapse without manual intervention
        assertNull(engine.activeMuteFor(member, nowMs = t0 + fourHoursMs + 1L))

        // Moderator pins message in Community
        assertTrue(engine.applyCommand(mod, "Mod", false, CommunityModerationCodec.Command.Pin("nearby", "m_42"), nowMs = t0))
        assertEquals(listOf("m_42"), engine.pinnedMessages("nearby"))

        // Audit log visible to developer ONLY, hidden from non-developers
        assertTrue(engine.snapshot(includeAuditLog = true, nowMs = t0).auditLog.size >= 3)
        assertTrue(engine.snapshot(includeAuditLog = false, nowMs = t0).auditLog.isEmpty())
    }

    @Test
    fun receivingSideEnforcesMuteWindow_hidesDuringMute_keepsPreMute_andAutoUnblocksOnExpiry() {
        val engine = CommunityModerationEngine(InMemoryStorage())
        val dev = "node_dev"
        val mod = "node_mod"
        val spammer = "node_spammer"
        val t0 = 1_700_000_000_000L
        val fourHoursMs = 4L * 3600_000L

        assertTrue(engine.applyCommand(dev, "Deyaa", true, CommunityModerationCodec.Command.Promote(mod), nowMs = t0))
        assertTrue(
            engine.applyCommand(
                mod,
                "Mod",
                false,
                CommunityModerationCodec.Command.Mute(spammer, 4, t0 + fourHoursMs, issuedAtMs = t0),
                nowMs = t0,
            ),
        )

        // Messages sent BEFORE mute remain visible
        assertFalse(engine.shouldHideCommunityMessage(spammer, messageSentAtMs = t0 - 5_000L, nowMs = t0 + 10_000L))

        // Messages sent DURING mute are strictly hidden on receiving devices
        assertTrue(engine.shouldHideCommunityMessage(spammer, messageSentAtMs = t0 + 1_000L, nowMs = t0 + 10_000L))
        assertTrue(engine.shouldHideCommunityMessage(spammer, messageSentAtMs = t0 + fourHoursMs - 1L, nowMs = t0 + fourHoursMs - 1L))

        // Developer is never hidden
        assertFalse(engine.shouldHideCommunityMessage(dev, messageSentAtMs = t0 + 1_000L, nowMs = t0 + 10_000L))

        // Once mute expires, member is automatically unblocked
        assertFalse(engine.shouldHideCommunityMessage(spammer, messageSentAtMs = t0 + fourHoursMs + 5_000L, nowMs = t0 + fourHoursMs + 6_000L))
    }

    @Test
    fun outOfOrderMeshDelivery_muteArrivingBeforePromote_replaysOncePromoteArrives() {
        val peerEngine = CommunityModerationEngine(InMemoryStorage())
        val dev = "node_dev"
        val mod = "node_mod"
        val target = "node_target"
        val t0 = 1_700_000_000_000L
        val eightHoursMs = 8L * 3600_000L

        // MUTE arrives FIRST before PROMOTE over Mesh -> initially queued, not yet active
        assertFalse(
            peerEngine.applyCommand(
                mod,
                "Mod",
                false,
                CommunityModerationCodec.Command.Mute(target, 8, t0 + eightHoursMs, issuedAtMs = t0),
                nowMs = t0 + 1_000L,
            ),
        )
        assertNull(peerEngine.activeMuteFor(target, nowMs = t0 + 2_000L))

        // PROMOTE arrives next -> queued MUTE automatically replays and enforces!
        assertTrue(
            peerEngine.applyCommand(
                dev,
                "Deyaa",
                true,
                CommunityModerationCodec.Command.Promote(mod),
                nowMs = t0 + 3_000L,
            ),
        )
        assertNotNull(peerEngine.activeMuteFor(target, nowMs = t0 + 4_000L))
        assertTrue(peerEngine.shouldHideCommunityMessage(target, messageSentAtMs = t0 + 5_000L, nowMs = t0 + 6_000L))
    }

    @Test
    fun wireCodec_roundTripsAllModerationCommands_andBackwardCompatible3PartMute() {
        val t0 = 1_800_000_000_000L
        val exp = t0 + 24L * 3600_000L
        val cmds =
            listOf(
                CommunityModerationCodec.Command.Promote("peer_1"),
                CommunityModerationCodec.Command.Demote("peer_1"),
                CommunityModerationCodec.Command.SyncModerators(setOf("peer_1", "peer_3")),
                CommunityModerationCodec.Command.Mute("peer_2", 24, exp, issuedAtMs = t0),
                CommunityModerationCodec.Command.Pin("nearby", "msg_99"),
                CommunityModerationCodec.Command.Unpin("nearby", "msg_99"),
            )
        for (cmd in cmds) {
            val encoded = CommunityModerationCodec.encode(cmd)
            assertTrue(CommunityModerationCodec.isModControl(encoded))
            assertEquals(cmd, CommunityModerationCodec.decode(encoded))
        }

        // Legacy 3-part MUTE frame without issuedAtMs still decodes cleanly
        val legacyDecoded = CommunityModerationCodec.decode("\u2063MOD:MUTE:peer_2|24|$exp\u2063")
        assertEquals(CommunityModerationCodec.Command.Mute("peer_2", 24, exp, issuedAtMs = t0), legacyDecoded)
    }

    @Test
    fun unmuteCancelsActiveMuteAndBlocksStaleReplay() {
        val storage = InMemoryStorage()
        val engine = CommunityModerationEngine(storage)
        val dev = "dev_node"
        val mod = "mod_node"
        val member = "member_node"
        val outsider = "outsider_node"
        val t0 = 2_000_000_000L
        val fourHoursMs = 4 * 3600_000L

        assertTrue(engine.applyCommand(dev, "Deyaa", true, CommunityModerationCodec.Command.Promote(mod), nowMs = t0))
        val muteCmd = CommunityModerationCodec.Command.Mute(member, 4, t0 + fourHoursMs, issuedAtMs = t0)
        assertTrue(engine.applyCommand(mod, "Mod", false, muteCmd, nowMs = t0))
        assertNotNull(engine.activeMuteFor(member, nowMs = t0 + 60_000L))

        // Unauthorized outsider cannot unmute
        val unmuteCmd = CommunityModerationCodec.Command.Unmute(member, issuedAtMs = t0 + 120_000L)
        assertFalse(engine.applyCommand(outsider, "Outsider", false, unmuteCmd, nowMs = t0 + 120_000L))
        assertNotNull(engine.activeMuteFor(member, nowMs = t0 + 120_000L))

        // Wire round-trip for UNMUTE
        val encoded = CommunityModerationCodec.encode(unmuteCmd)
        assertTrue(CommunityModerationCodec.isModControl(encoded))
        assertEquals(unmuteCmd, CommunityModerationCodec.decode(encoded))

        // Authorized moderator cancels mute early
        assertTrue(engine.applyCommand(mod, "Mod", false, unmuteCmd, nowMs = t0 + 120_000L))
        assertNull(engine.activeMuteFor(member, nowMs = t0 + 120_001L))
        assertFalse(engine.shouldHideCommunityMessage(member, t0 + 130_000L, nowMs = t0 + 130_000L))

        // Replaying the older MUTE frame after app restart must NOT re-mute the member
        val restarted = CommunityModerationEngine(storage)
        assertFalse(restarted.applyCommand(mod, "Mod", false, muteCmd, nowMs = t0 + 180_000L))
        assertNull(restarted.activeMuteFor(member, nowMs = t0 + 180_000L))
    }

    @Test
    fun centralizedOutgoingSendGate_blocksMutedMember_allowsControlFrames_andUnblocksAfterUnmute() {
        val engine = CommunityModerationEngine(InMemoryStorage())
        val dev = "node_dev"
        val mod = "node_mod"
        val user = "node_user"
        val t0 = 1_700_000_000_000L
        val fourHoursMs = 4L * 3600_000L

        assertTrue(engine.applyCommand(dev, "Deyaa", true, CommunityModerationCodec.Command.Promote(mod), nowMs = t0))
        assertFalse(engine.shouldBlockOutgoingCommunitySend(user, "Hello Community", nowMs = t0))

        // Mute user
        assertTrue(
            engine.applyCommand(
                mod,
                "Mod",
                false,
                CommunityModerationCodec.Command.Mute(user, 4, t0 + fourHoursMs, issuedAtMs = t0),
                nowMs = t0,
            ),
        )
        // Normal text, retried text, forwarded text, and empty media body are all blocked
        assertTrue(engine.shouldBlockOutgoingCommunitySend(user, "Hello again", nowMs = t0 + 1_000L))
        assertTrue(engine.shouldBlockOutgoingCommunitySend(user, "", nowMs = t0 + 1_000L))
        // Developer is never blocked
        assertFalse(engine.shouldBlockOutgoingCommunitySend(dev, "Admin announcement", nowMs = t0 + 1_000L))
        // Moderation control frames are never blocked by sender gate
        val unmuteWire = CommunityModerationCodec.encode(CommunityModerationCodec.Command.Unmute(user, issuedAtMs = t0 + 2_000L))
        assertFalse(engine.shouldBlockOutgoingCommunitySend(user, unmuteWire, nowMs = t0 + 2_000L))

        // After UNMUTE, user can send again immediately
        assertTrue(
            engine.applyCommand(
                mod,
                "Mod",
                false,
                CommunityModerationCodec.Command.Unmute(user, issuedAtMs = t0 + 2_000L),
                nowMs = t0 + 2_000L,
            ),
        )
        assertFalse(engine.shouldBlockOutgoingCommunitySend(user, "Back in Community", nowMs = t0 + 3_000L))
    }
}
