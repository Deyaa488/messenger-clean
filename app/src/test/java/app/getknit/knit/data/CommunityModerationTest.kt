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
                CommunityModerationCodec.Command.Mute(dev, 4, t0 + fourHoursMs),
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
                CommunityModerationCodec.Command.Mute(member, 4, t0 + fourHoursMs),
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
    fun wireCodec_roundTripsAllModerationCommands() {
        val cmds =
            listOf(
                CommunityModerationCodec.Command.Promote("peer_1"),
                CommunityModerationCodec.Command.Demote("peer_1"),
                CommunityModerationCodec.Command.Mute("peer_2", 24, 1_800_000_000_000L),
                CommunityModerationCodec.Command.Pin("nearby", "msg_99"),
                CommunityModerationCodec.Command.Unpin("nearby", "msg_99"),
            )
        for (cmd in cmds) {
            val encoded = CommunityModerationCodec.encode(cmd)
            assertTrue(CommunityModerationCodec.isModControl(encoded))
            assertEquals(cmd, CommunityModerationCodec.decode(encoded))
        }
    }
}
