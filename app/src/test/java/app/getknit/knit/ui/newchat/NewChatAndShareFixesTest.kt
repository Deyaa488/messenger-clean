package app.getknit.knit.ui.newchat

import app.getknit.knit.ui.share.OwnFile
import app.getknit.knit.ui.share.ShareInbox
import app.getknit.knit.ui.share.SharedContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NewChatAndShareFixesTest {

    @Test
    fun filterNewChatContactsSortsOnlineFirstThenAlphabetical() {
        val contacts =
            listOf(
                NewChatContactRow(nodeId = "n3", name = "Zayd", online = false),
                NewChatContactRow(nodeId = "n1", name = "Bilal", online = true),
                NewChatContactRow(nodeId = "n2", name = "Amine", online = true),
                NewChatContactRow(nodeId = "n4", name = "Adam", online = false),
            )
        val result = filterNewChatContacts(contacts, query = "")
        assertEquals(listOf("n2", "n1", "n4", "n3"), result.map { it.nodeId })
    }

    @Test
    fun filterNewChatContactsMatchesNameStatusAndNodeIdCaseInsensitively() {
        val contacts =
            listOf(
                NewChatContactRow(nodeId = "abc123", name = "Deyaa", status = "ISTA Maamora"),
                NewChatContactRow(nodeId = "xyz789", name = "Youssef", status = "Online"),
            )
        assertEquals(listOf("abc123"), filterNewChatContacts(contacts, "maamora").map { it.nodeId })
        assertEquals(listOf("xyz789"), filterNewChatContacts(contacts, "XYZ").map { it.nodeId })
        assertEquals(listOf("abc123"), filterNewChatContacts(contacts, "deyaa").map { it.nodeId })
    }

    @Test
    fun filterNewChatContactsExcludesNearbyForGroupMode() {
        val contacts =
            listOf(
                NewChatContactRow(nodeId = "nearby", name = "Nearby", isNearby = true, online = true),
                NewChatContactRow(nodeId = "p1", name = "Omar", online = true),
            )
        assertEquals(2, filterNewChatContacts(contacts, "", excludeNearby = false).size)
        assertEquals(listOf("p1"), filterNewChatContacts(contacts, "", excludeNearby = true).map { it.nodeId })
    }

    @Test
    fun toggleGroupMemberSelectionAddsRemovesAndEnforcesCap() {
        var selected = emptyList<String>()
        for (i in 1..9) {
            selected = toggleGroupMemberSelection(selected, "peer_$i", maxMembers = 7)
        }
        assertEquals(7, selected.size)
        assertFalse("peer_8" in selected)

        selected = toggleGroupMemberSelection(selected, "peer_3", maxMembers = 7)
        assertEquals(6, selected.size)
        assertFalse("peer_3" in selected)

        selected = toggleGroupMemberSelection(selected, "peer_8", maxMembers = 7)
        assertEquals(7, selected.size)
        assertTrue("peer_8" in selected)
    }

    @Test
    fun toggleGroupMemberSelectionRejectsNearbyBlankAndGroupIds() {
        val start = listOf("p1")
        assertEquals(start, toggleGroupMemberSelection(start, ""))
        assertEquals(start, toggleGroupMemberSelection(start, "nearby"))
        assertEquals(start, toggleGroupMemberSelection(start, "g-12345"))
    }

    @Test
    fun canCreateEncryptedGroupRequiresAtLeastOneValidPeer() {
        assertFalse(canCreateEncryptedGroup(emptyList()))
        assertFalse(canCreateEncryptedGroup(listOf("nearby", "g-1", "  ")))
        assertTrue(canCreateEncryptedGroup(listOf("p1")))
    }

    @Test
    fun normalizeGroupNameTrimsAndClampsToMaxLength() {
        assertEquals("Team Wavon", normalizeGroupName("  Team Wavon  "))
        val longName = "A".repeat(80)
        assertEquals(50, normalizeGroupName(longName).length)
    }

    @Test
    fun sharedContentAllImageUrisSupportsSingleAndMultipleImages() {
        val single = SharedContent(text = null, imageUri = "content://media/1", imageType = "image/jpeg")
        assertEquals(listOf("content://media/1"), single.allImageUris())
        assertFalse(single.isEmpty)
        assertFalse(single.fileOnly)

        val multi =
            SharedContent(
                text = "Check these",
                imageUri = "content://media/1",
                imageType = "image/*",
                imageUris = listOf("content://media/1", "content://media/2", "content://media/3"),
            )
        assertEquals(3, multi.allImageUris().size)
        assertFalse(multi.isEmpty)
        assertFalse(multi.fileOnly)
    }

    @Test
    fun sharedContentEmptyAndFileOnlyInvariantsHoldWithImageUris() {
        val empty = SharedContent(text = "   ", imageUri = null)
        assertTrue(empty.isEmpty)

        val own = OwnFile("log.txt", "text/plain", byteArrayOf(1, 2, 3))
        val fileOnly = SharedContent(text = null, imageUri = null, ownFile = own)
        assertFalse(fileOnly.isEmpty)
        assertTrue(fileOnly.fileOnly)

        val multiOnly = SharedContent(text = null, imageUri = null, imageUris = listOf("content://img/9"))
        assertFalse(multiOnly.isEmpty)
        assertFalse(multiOnly.fileOnly)
    }

    @Test
    fun shareInboxOfferAndConsumeMultiImagePayload() {
        val inbox = ShareInbox()
        val payload =
            SharedContent(
                text = "caption",
                imageUri = "content://img/1",
                imageType = "image/png",
                imageUris = listOf("content://img/1", "content://img/2"),
            )
        inbox.offer(payload)
        val consumed = inbox.consume()
        assertEquals(payload, consumed)
        assertNull(inbox.consume())
    }
}
