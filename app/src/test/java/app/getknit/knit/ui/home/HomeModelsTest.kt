package app.getknit.knit.ui.home

import app.getknit.knit.ui.theme.AppEmojiFont
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeModelsTest {
    private val sample =
        listOf(
            HomeConversationRow(id = "room", contactId = "room", title = "Nearby", isRoom = true, lastMessageTs = 100L),
            HomeConversationRow(id = "c1", contactId = "p1", title = "Sara", pinned = true, unread = 2, lastMessagePreview = "Hello!", lastMessageTs = 50L),
            HomeConversationRow(id = "c2", contactId = "p2", title = "Ali", archived = true, unread = 1, lastMessagePreview = "Archived note", lastMessageTs = 200L),
            HomeConversationRow(id = "c3", contactId = "p3", title = "Omar", lastMessagePreview = "See you tomorrow", lastMessageTs = 150L),
        )

    @Test
    fun `all filter excludes archived and orders pinned then room then newest`() {
        val result = HomeConversationLogic.filterAndSort(sample, HomeFilter.ALL, "")
        assertEquals(listOf("c1", "room", "c3"), result.map { it.id })
    }

    @Test
    fun `unread filter returns only non-archived unread chats`() {
        val result = HomeConversationLogic.filterAndSort(sample, HomeFilter.UNREAD, "")
        assertEquals(listOf("c1"), result.map { it.id })
    }

    @Test
    fun `archived filter returns only archived chats`() {
        val result = HomeConversationLogic.filterAndSort(sample, HomeFilter.ARCHIVED, "")
        assertEquals(listOf("c2"), result.map { it.id })
    }

    @Test
    fun `search matches title and message preview case-insensitively`() {
        val byTitle = HomeConversationLogic.filterAndSort(sample, HomeFilter.ALL, "om")
        assertEquals(listOf("c3"), byTitle.map { it.id })

        val byPreview = HomeConversationLogic.filterAndSort(sample, HomeFilter.ALL, "hello")
        assertEquals(listOf("c1"), byPreview.map { it.id })
    }

    @Test
    fun `initials handle single multi-word and empty names`() {
        assertEquals("?", HomeConversationLogic.initialsOf(""))
        assertEquals("W", HomeConversationLogic.initialsOf("Wavon"))
        assertEquals("DA", HomeConversationLogic.initialsOf("Deyaa Ahmed"))
    }

    @Test
    fun `unread badge respects muted and lastMessageFromMe flags`() {
        assertTrue(HomeConversationLogic.shouldShowUnreadBadge(unread = 3, muted = false, lastMessageFromMe = false))
        assertFalse(HomeConversationLogic.shouldShowUnreadBadge(unread = 3, muted = true, lastMessageFromMe = false))
        assertFalse(HomeConversationLogic.shouldShowUnreadBadge(unread = 3, muted = false, lastMessageFromMe = true))
        assertFalse(HomeConversationLogic.shouldShowUnreadBadge(unread = 0, muted = false, lastMessageFromMe = false))
    }

    @Test
    fun `community title localizes cleanly and emoji detector catches standard and keycap emojis`() {
        val comm = HomeConversationRow(id = "nearby", contactId = "nearby", title = "Nearby", isCommunity = true)
        assertEquals("المجتمع", HomeConversationLogic.displayTitleFor(comm, isEnglish = false))
        assertEquals("Community", HomeConversationLogic.displayTitleFor(comm, isEnglish = true))
        assertTrue(AppEmojiFont.hasPotentialEmoji("مرحبا 😂"))
        assertTrue(AppEmojiFont.hasPotentialEmoji("1️⃣ test"))
        assertFalse(AppEmojiFont.hasPotentialEmoji("Wavon مرحبا 123"))
    }
}
