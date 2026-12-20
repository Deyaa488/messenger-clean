package app.getknit.knit.ui.devconsole

import app.getknit.knit.data.AdminAuthorityPolicy
import app.getknit.knit.data.CommunityModerationCodec
import app.getknit.knit.data.CommunityModerationEngine
import app.getknit.knit.data.DevCosmetics
import app.getknit.knit.data.ModerationStorage
import app.getknit.knit.ui.custom.ChatSwipeBackState
import app.getknit.knit.ui.home.HomeConversationLogic
import app.getknit.knit.ui.home.HomeConversationRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private class InMemoryModerationStorage : ModerationStorage {
    private var stored: String? = null
    override fun load(): String? = stored
    override fun save(json: String) { stored = json }
}

class WavonFixesComprehensiveTest {

    // --- 1..16: DevConsoleLogic & Catalog Tests ---

    @Test
    fun `01 filterUsers returns all sorted by verified then self then online then name`() {
        val users = listOf(
            DevConsoleUserRow("n4", "Zara", verified = false, online = false),
            DevConsoleUserRow("n3", "Ali", verified = false, online = true),
            DevConsoleUserRow("n2", "Me", verified = false, isSelf = true, online = true),
            DevConsoleUserRow("n1", "Omar", verified = true, online = false),
        )
        val sorted = DevConsoleLogic.filterUsers(users, "")
        assertEquals(listOf("n1", "n2", "n3", "n4"), sorted.map { it.nodeId })
    }

    @Test
    fun `02 filterUsers matches partial name case insensitively`() {
        val users = listOf(
            DevConsoleUserRow("a1", "Deyaa"),
            DevConsoleUserRow("a2", "Karim"),
        )
        val res = DevConsoleLogic.filterUsers(users, "DEY")
        assertEquals(listOf("a1"), res.map { it.nodeId })
    }

    @Test
    fun `03 filterUsers matches partial nodeId case insensitively`() {
        val users = listOf(
            DevConsoleUserRow("abcd1234ef56", "Alice"),
            DevConsoleUserRow("999988887777", "Bob"),
        )
        val res = DevConsoleLogic.filterUsers(users, "1234EF")
        assertEquals(listOf("abcd1234ef56"), res.map { it.nodeId })
    }

    @Test
    fun `04 filterUsers returns empty list when query has no match`() {
        val users = listOf(DevConsoleUserRow("id1", "Youssef"))
        assertTrue(DevConsoleLogic.filterUsers(users, "nonexistent").isEmpty())
    }

    @Test
    fun `05 countVerified counts only verified rows`() {
        val users = listOf(
            DevConsoleUserRow("1", "A", verified = true),
            DevConsoleUserRow("2", "B", verified = false),
            DevConsoleUserRow("3", "C", verified = true),
        )
        assertEquals(2, DevConsoleLogic.countVerified(users))
    }

    @Test
    fun `06 normalizeHexColor uppercases valid 6-digit hex`() {
        assertEquals("#1D9BF0", DevConsoleLogic.normalizeHexColor(" #1d9bf0 ", "#000000"))
    }

    @Test
    fun `07 normalizeHexColor falls back on invalid hex length or chars`() {
        assertEquals("#F59E0B", DevConsoleLogic.normalizeHexColor("#123", "#F59E0B"))
        assertEquals("#F59E0B", DevConsoleLogic.normalizeHexColor("#GGGGGG", "#F59E0B"))
        assertEquals("#F59E0B", DevConsoleLogic.normalizeHexColor("1D9BF0", "#F59E0B"))
    }

    @Test
    fun `08 parseHexColorArgb parses valid hex and falls back on malformed`() {
        assertEquals(0xFF1D9BF0L, DevConsoleLogic.parseHexColorArgb("#1D9BF0"))
        assertEquals(0xFF112233L, DevConsoleLogic.parseHexColorArgb("bad", 0xFF112233L))
    }

    @Test
    fun `09 sanitizeProfileTitle trims caps at 28 chars and defaults to Developer`() {
        assertEquals("Developer", DevConsoleLogic.sanitizeProfileTitle("   "))
        assertEquals("Lead Dev", DevConsoleLogic.sanitizeProfileTitle("  Lead Dev  "))
        assertEquals(28, DevConsoleLogic.sanitizeProfileTitle("A".repeat(45)).length)
    }

    @Test
    fun `10 clampGlowSpeed bounds values between 1 and 3`() {
        assertEquals(1, DevConsoleLogic.clampGlowSpeed(0))
        assertEquals(1, DevConsoleLogic.clampGlowSpeed(-5))
        assertEquals(2, DevConsoleLogic.clampGlowSpeed(2))
        assertEquals(3, DevConsoleLogic.clampGlowSpeed(99))
    }

    @Test
    fun `11 formatRemainingMute formats expired minutes hours and days in English`() {
        val now = 1_000_000L
        assertEquals("Expired", DevConsoleLogic.formatRemainingMute(now - 1000, now, true))
        assertEquals("15m left", DevConsoleLogic.formatRemainingMute(now + 15 * 60_000L, now, true))
        assertEquals("2h 30m left", DevConsoleLogic.formatRemainingMute(now + 150 * 60_000L, now, true))
        assertEquals("2d 4h left", DevConsoleLogic.formatRemainingMute(now + 52 * 3600_000L, now, true))
    }

    @Test
    fun `12 formatRemainingMute formats expired minutes hours and days in Arabic`() {
        val now = 1_000_000L
        assertEquals("منتهي", DevConsoleLogic.formatRemainingMute(now, now, false))
        assertEquals("متبقي 10 دقيقة", DevConsoleLogic.formatRemainingMute(now + 10 * 60_000L, now, false))
        assertEquals("متبقي 3 ساعة", DevConsoleLogic.formatRemainingMute(now + 180 * 60_000L, now, false))
        assertEquals("متبقي 2 يوم", DevConsoleLogic.formatRemainingMute(now + 48 * 3600_000L, now, false))
    }

    @Test
    fun `13 formatAuditAction localizes all known moderation actions in Arabic and English`() {
        val actions = listOf("VERIFY", "UNVERIFY", "PROMOTE", "DEMOTE", "MUTE", "UNMUTE", "PIN", "UNPIN")
        for (a in actions) {
            val ar = DevConsoleLogic.formatAuditAction(a, false)
            val en = DevConsoleLogic.formatAuditAction(a, true)
            assertTrue(ar.isNotBlank() && ar != a)
            assertTrue(en.isNotBlank() && en != a)
        }
        assertEquals("CUSTOM_OP", DevConsoleLogic.formatAuditAction("CUSTOM_OP", true))
    }

    @Test
    fun `14 shortNodeId abbreviates long IDs and preserves short IDs`() {
        assertEquals("abc123", DevConsoleLogic.shortNodeId("abc123"))
        assertEquals("123456…cdef", DevConsoleLogic.shortNodeId("1234567890abcdef"))
    }

    @Test
    fun `15 catalog preserves all 8 wire-compatible avatar frames with bilingual labels`() {
        val expected = listOf("none", "neon_blue", "royal_gold", "aurora", "crimson_pulse", "cyber_rgb", "emerald_ring", "plasma_violet")
        assertEquals(expected, DevConsoleCatalog.frameOptions.map { it.id })
        assertTrue(DevConsoleCatalog.frameOptions.all { it.labelAr.isNotBlank() && it.labelEn.isNotBlank() })
    }

    @Test
    fun `16 catalog preserves all 6 profile effects and 5 hold gradients`() {
        assertEquals(
            listOf("none", "gold_burst", "aurora_wave", "star_orbit", "neon_rings", "prism_shimmer"),
            DevConsoleCatalog.profileFxOptions.map { it.id },
        )
        assertEquals(
            listOf("gold_blue", "aurora_mix", "fire_sunset", "cyber_rgb", "emerald_cyan"),
            DevConsoleCatalog.holdGradOptions.map { it.id },
        )
    }

    @Test
    fun `17 DevCosmetics defaults match wire compatibility`() {
        val c = DevCosmetics()
        assertFalse(c.badge)
        assertEquals("#1D9BF0", c.glowPrimary)
        assertEquals("#F59E0B", c.glowSecondary)
        assertEquals(2, c.glowSpeed)
        assertEquals("Developer", c.title)
        assertTrue(c.particles)
        assertEquals("none", c.frame)
        assertEquals("none", c.profileEffect)
        assertEquals("gold_blue", c.holdGradient)
    }

    // --- 18..26: Global Verification Badge Grant/Revoke Engine Tests ---

    @Test
    fun `18 granting global verification badge marks user verified in moderation engine`() {
        val engine = CommunityModerationEngine(InMemoryModerationStorage())
        val devId = "dev_node_1"
        val target = "peer_node_a"
        val ts = 10_000L
        val auth = AdminAuthorityPolicy.signCommand(devId, "VERIFY", "$target|$ts")
        val ok = engine.applyCommand(devId, "Dev", true, CommunityModerationCodec.Command.VerifyUser(target, ts, auth), nowMs = ts)
        assertTrue(ok)
        assertTrue(engine.isVerifiedUser(target))
    }

    @Test
    fun `19 revoking global verification badge immediately clears isVerifiedUser`() {
        val engine = CommunityModerationEngine(InMemoryModerationStorage())
        val devId = "dev_node_1"
        val target = "peer_node_b"
        val ts1 = 10_000L
        val auth1 = AdminAuthorityPolicy.signCommand(devId, "VERIFY", "$target|$ts1")
        assertTrue(engine.applyCommand(devId, "Dev", true, CommunityModerationCodec.Command.VerifyUser(target, ts1, auth1), nowMs = ts1))
        assertTrue(engine.isVerifiedUser(target))

        val ts2 = 10_001L
        val auth2 = AdminAuthorityPolicy.signCommand(devId, "UNVERIFY", "$target|$ts2")
        assertTrue(engine.applyCommand(devId, "Dev", true, CommunityModerationCodec.Command.RevokeVerify(target, ts2, auth2), nowMs = ts2))
        assertFalse(engine.isVerifiedUser(target))
        assertFalse(target in engine.snapshot(includeAuditLog = false).verifiedUsers)
    }

    @Test
    fun `20 re-granting verification badge after revoke succeeds with newer timestamp`() {
        val engine = CommunityModerationEngine(InMemoryModerationStorage())
        val devId = "dev_node_1"
        val target = "peer_node_c"
        val auth1 = AdminAuthorityPolicy.signCommand(devId, "VERIFY", "$target|100")
        assertTrue(engine.applyCommand(devId, "Dev", true, CommunityModerationCodec.Command.VerifyUser(target, 100, auth1), nowMs = 100))
        val auth2 = AdminAuthorityPolicy.signCommand(devId, "UNVERIFY", "$target|200")
        assertTrue(engine.applyCommand(devId, "Dev", true, CommunityModerationCodec.Command.RevokeVerify(target, 200, auth2), nowMs = 200))
        assertFalse(engine.isVerifiedUser(target))
        val auth3 = AdminAuthorityPolicy.signCommand(devId, "VERIFY", "$target|300")
        assertTrue(engine.applyCommand(devId, "Dev", true, CommunityModerationCodec.Command.VerifyUser(target, 300, auth3), nowMs = 300))
        assertTrue(engine.isVerifiedUser(target))
    }

    @Test
    fun `21 stale verify packet cannot override newer revoke packet`() {
        val engine = CommunityModerationEngine(InMemoryModerationStorage())
        val devId = "dev_node_1"
        val target = "peer_node_d"
        val authRevoke = AdminAuthorityPolicy.signCommand(devId, "UNVERIFY", "$target|500")
        engine.applyCommand(devId, "Dev", true, CommunityModerationCodec.Command.RevokeVerify(target, 500, authRevoke), nowMs = 500)
        val authStale = AdminAuthorityPolicy.signCommand(devId, "VERIFY", "$target|400")
        val applied = engine.applyCommand(devId, "Dev", true, CommunityModerationCodec.Command.VerifyUser(target, 400, authStale), nowMs = 400)
        assertFalse(applied)
        assertFalse(engine.isVerifiedUser(target))
    }

    @Test
    fun `22 non-developer peer cannot grant or revoke verification badge`() {
        val engine = CommunityModerationEngine(InMemoryModerationStorage())
        val attacker = "random_peer"
        val target = "peer_node_e"
        val applied = engine.applyCommand(attacker, "Attacker", false, CommunityModerationCodec.Command.VerifyUser(target, 1000, "fake"), nowMs = 1000)
        assertFalse(applied)
        assertFalse(engine.isVerifiedUser(target))
    }

    @Test
    fun `23 verify and revoke commands encode and decode losslessly for mesh broadcast`() {
        val devId = "dev_node_1"
        val target = "peer_node_f"
        val authV = AdminAuthorityPolicy.signCommand(devId, "VERIFY", "$target|12345")
        val wireV = CommunityModerationCodec.encode(CommunityModerationCodec.Command.VerifyUser(target, 12345, authV))
        val decodedV = CommunityModerationCodec.decode(wireV)
        assertTrue(decodedV is CommunityModerationCodec.Command.VerifyUser)
        assertEquals(target, (decodedV as CommunityModerationCodec.Command.VerifyUser).targetNodeId)

        val authR = AdminAuthorityPolicy.signCommand(devId, "UNVERIFY", "$target|12346")
        val wireR = CommunityModerationCodec.encode(CommunityModerationCodec.Command.RevokeVerify(target, 12346, authR))
        val decodedR = CommunityModerationCodec.decode(wireR)
        assertTrue(decodedR is CommunityModerationCodec.Command.RevokeVerify)
        assertEquals(target, (decodedR as CommunityModerationCodec.Command.RevokeVerify).targetNodeId)
    }

    @Test
    fun `24 audit log records both VERIFY and UNVERIFY actions for developer`() {
        val engine = CommunityModerationEngine(InMemoryModerationStorage())
        val devId = "dev_node_1"
        val target = "peer_node_g"
        val a1 = AdminAuthorityPolicy.signCommand(devId, "VERIFY", "$target|10")
        val a2 = AdminAuthorityPolicy.signCommand(devId, "UNVERIFY", "$target|20")
        engine.applyCommand(devId, "Dev", true, CommunityModerationCodec.Command.VerifyUser(target, 10, a1), nowMs = 10)
        engine.applyCommand(devId, "Dev", true, CommunityModerationCodec.Command.RevokeVerify(target, 20, a2), nowMs = 20)
        val log = engine.snapshot(includeAuditLog = true).auditLog
        assertTrue(log.any { it.action == "VERIFY" && it.targetId == target })
        assertTrue(log.any { it.action == "UNVERIFY" && it.targetId == target })
    }

    @Test
    fun `25 promote and demote moderator updates snapshot cleanly`() {
        val engine = CommunityModerationEngine(InMemoryModerationStorage())
        val devId = "dev_node_1"
        val modId = "mod_node_1"
        assertTrue(engine.applyCommand(devId, "Dev", true, CommunityModerationCodec.Command.Promote(modId), nowMs = 100))
        assertTrue(modId in engine.snapshot(false).moderators)
        assertTrue(engine.applyCommand(devId, "Dev", true, CommunityModerationCodec.Command.Demote(modId), nowMs = 200))
        assertFalse(modId in engine.snapshot(false).moderators)
    }

    @Test
    fun `26 mute and unmute community member updates active mutes cleanly`() {
        val engine = CommunityModerationEngine(InMemoryModerationStorage())
        val devId = "dev_node_1"
        val target = "noisy_user"
        val now = 1_000_000L
        val exp = now + 4 * 3600_000L
        assertTrue(engine.applyCommand(devId, "Dev", true, CommunityModerationCodec.Command.Mute(target, 4, exp, now), nowMs = now))
        assertTrue(engine.snapshot(false, nowMs = now + 500).mutes.values.any { it.targetNodeId == target })
        assertTrue(engine.applyCommand(devId, "Dev", true, CommunityModerationCodec.Command.Unmute(target), nowMs = now + 1000))
        assertFalse(engine.snapshot(false, nowMs = now + 1500).mutes.values.any { it.targetNodeId == target })
    }

    // --- 27..33: Pinning, Swipe-Back State & Home Conversation Logic Tests ---

    @Test
    fun `27 ChatSwipeBackState defaults to inactive zero offset`() {
        val s = ChatSwipeBackState()
        assertFalse(s.active)
        assertEquals(0f, s.offsetFraction, 0.0001f)
        assertEquals(0f, s.progress, 0.0001f)
        assertFalse(s.animating)
    }

    @Test
    fun `28 ChatSwipeBackState supports both LTR positive and RTL negative offset fractions`() {
        val ltr = ChatSwipeBackState(active = true, offsetFraction = 0.45f, progress = 0.45f, animating = false)
        val rtl = ChatSwipeBackState(active = true, offsetFraction = -0.60f, progress = 0.60f, animating = true)
        assertTrue(ltr.offsetFraction > 0f)
        assertTrue(rtl.offsetFraction < 0f)
        assertTrue(rtl.animating)
    }

    @Test
    fun `29 pinned conversation sorts above newer unpinned conversation`() {
        val oldPinned = HomeConversationRow(id = "c1", contactId = "p1", title = "Pinned", pinned = true, lastMessageTs = 100L)
        val newUnpinned = HomeConversationRow(id = "c2", contactId = "p2", title = "Recent", pinned = false, lastMessageTs = 999L)
        val sorted = HomeConversationLogic.filterAndSort(
            conversations = listOf(newUnpinned, oldPinned),
            filter = app.getknit.knit.ui.home.HomeFilter.ALL,
            query = "",
        )
        assertEquals(listOf("c1", "c2"), sorted.map { it.id })
    }

    @Test
    fun `30 unpinning conversation drops it back below newer conversation`() {
        val unpinned = HomeConversationRow(id = "c1", contactId = "p1", title = "WasPinned", pinned = false, lastMessageTs = 100L)
        val newer = HomeConversationRow(id = "c2", contactId = "p2", title = "Recent", pinned = false, lastMessageTs = 999L)
        val sorted = HomeConversationLogic.filterAndSort(
            conversations = listOf(unpinned, newer),
            filter = app.getknit.knit.ui.home.HomeFilter.ALL,
            query = "",
        )
        assertEquals(listOf("c2", "c1"), sorted.map { it.id })
    }

    @Test
    fun `31 unread badge hides when muted or when last message is from me`() {
        assertTrue(HomeConversationLogic.shouldShowUnreadBadge(unread = 3, muted = false, lastMessageFromMe = false))
        assertFalse(HomeConversationLogic.shouldShowUnreadBadge(unread = 3, muted = true, lastMessageFromMe = false))
        assertFalse(HomeConversationLogic.shouldShowUnreadBadge(unread = 3, muted = false, lastMessageFromMe = true))
        assertFalse(HomeConversationLogic.shouldShowUnreadBadge(unread = 0, muted = false, lastMessageFromMe = false))
    }

    @Test
    fun `32 community display title localizes properly in Arabic and English`() {
        val comm = HomeConversationRow(id = "nearby", contactId = "nearby", title = "Old", isCommunity = true)
        assertEquals("المجتمع", HomeConversationLogic.displayTitleFor(comm, isEnglish = false))
        assertEquals("Community", HomeConversationLogic.displayTitleFor(comm, isEnglish = true))
    }

    @Test
    fun `33 DevConsoleUiState preserves local developer tool toggles independently`() {
        val st = DevConsoleUiState(
            isUnlocked = true,
            bubbleCmdEnabled = true,
            voReopenEnabled = false,
            voDownloadEnabled = true,
            ghostReadEnabled = false,
            meshEnabled = true,
            connectedPeerCount = 4,
        )
        assertTrue(st.isUnlocked)
        assertTrue(st.bubbleCmdEnabled)
        assertFalse(st.voReopenEnabled)
        assertTrue(st.voDownloadEnabled)
        assertFalse(st.ghostReadEnabled)
        assertEquals(4, st.connectedPeerCount)
    }

    // --- 34..38: Static Source Regression Guards ---

    @Test
    fun `34 HomeScreen removes ambient blue glow while preserving UserVerifiedBadgeIcon`() {
        val src = java.io.File("src/main/java/app/getknit/knit/ui/home/HomeScreen.kt").readText()
        assertFalse("Ambient mesh glow must be removed", src.contains("Subtle ambient mesh glow"))
        assertTrue("UserVerifiedBadgeIcon must remain intact", src.contains("fun UserVerifiedBadgeIcon("))
    }

    @Test
    fun `35 HomeScreen ConversationRowItem uses rememberUpdatedState to avoid stale pin closure`() {
        val src = java.io.File("src/main/java/app/getknit/knit/ui/home/HomeScreen.kt").readText()
        assertTrue(src.contains("val currentOnLongPressStart by rememberUpdatedState(onLongPressStart)"))
        assertTrue(src.contains("val currentOnLongPressEnd by rememberUpdatedState(onLongPressEnd)"))
        assertTrue(src.contains("currentOnLongPressStart(origin + currentPos)"))
    }

    @Test
    fun `36 KnitBridge uses global moderationEngine verification instead of QR peer verified`() {
        val src = java.io.File("src/main/java/app/getknit/knit/ui/custom/KnitBridge.kt").readText()
        assertFalse("buildHomeUiState must not read QR peer?.verified", src.contains("verified = peer?.verified == true"))
        assertTrue(src.contains("isGloballyVerifiedNode(conv.contactId)"))
        assertTrue(src.contains("syncHomeVerifiedBadges(snap.verifiedUsers)"))
    }

    @Test
    fun `37 CustomMessengerScreen wires native DevConsoleScreen and live HomeScreen swipe-back layer`() {
        val src = java.io.File("src/main/java/app/getknit/knit/ui/custom/CustomMessengerScreen.kt").readText()
        assertTrue(src.contains("DevConsoleScreen("))
        assertTrue(src.contains("bridge.openDevConsoleNative()"))
        assertTrue(src.contains("isPeekingHomeBehindChat"))
        assertFalse(src.contains("openModal('devMenuModal')"))
    }

    @Test
    fun `38 web index html has zero chatEmpty and zero devMenuModal DOM markup`() {
        val html = java.io.File("src/main/assets/web/index.html").readText()
        assertFalse("chatEmpty must be removed", html.contains("id=\"chatEmpty\""))
        assertFalse("chat-empty CSS must be removed", html.contains(".chat-empty"))
        assertFalse("devMenuModal HTML must be removed", html.contains("id=\"devMenuModal\""))
        assertTrue("openModal devMenuModal must redirect to native", html.contains("openNativeDevConsole"))
        assertTrue("frameless photo reaction fix must check direct child msg-meta", html.contains("directMeta && directMeta.parentNode === row"))
    }
}
