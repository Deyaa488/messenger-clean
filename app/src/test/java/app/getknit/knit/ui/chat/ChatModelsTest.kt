package app.getknit.knit.ui.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatModelsTest {
    private fun msg(
        id: String,
        senderId: String = "peer1",
        isMine: Boolean = false,
        sentAtMs: Long = 1_700_000_000_000L,
        text: String = "hello",
        deleted: Boolean = false,
    ) = ChatMessageItem(
        id = id,
        senderId = senderId,
        senderName = if (isMine) "Me" else "Ahmed",
        isMine = isMine,
        timestampMs = sentAtMs,
        sentAtMs = sentAtMs,
        text = text,
        deleted = deleted,
    )

    @Test
    fun sortMessagesCausally_ordersBySentAtThenId() {
        val m1 = msg(id = "b", sentAtMs = 2000L)
        val m2 = msg(id = "a", sentAtMs = 1000L)
        val m3 = msg(id = "a2", sentAtMs = 2000L)
        val sorted = ChatMessageLogic.sortMessagesCausally(listOf(m1, m2, m3))
        assertEquals(listOf("a", "a2", "b"), sorted.map { it.id })
    }

    @Test
    fun aggregateReactions_mergesCountsAndTracksMine() {
        val res =
            ChatMessageLogic.aggregateReactions(
                listOf(
                    Triple("🔥", "u1", false),
                    Triple("❤️", "u2", false),
                    Triple("🔥", "me", true),
                ),
            )
        assertEquals(2, res.size)
        assertEquals(ChatReactionGroup("🔥", 2, true), res[0])
        assertEquals(ChatReactionGroup("❤️", 1, false), res[1])
    }

    @Test
    fun buildTimelineRows_insertsDateDividerUnreadDividerAndGroupsAdjacentMessages() {
        val base = 1_700_000_000_000L
        val list =
            listOf(
                msg(id = "1", senderId = "p1", sentAtMs = base),
                msg(id = "2", senderId = "p1", sentAtMs = base + 30_000L),
                msg(id = "3", senderId = "p1", sentAtMs = base + 60_000L),
            )
        val rows =
            ChatMessageLogic.buildTimelineRows(
                messages = list,
                isGroupOrCommunity = true,
                unreadCountOnOpen = 1,
                firstUnreadMessageId = "3",
                isTyping = true,
                isEnglish = true,
                nowMs = base + 120_000L,
            )
        assertTrue(rows[0] is ChatTimelineRow.DateDivider)
        val r1 = rows[1] as ChatTimelineRow.MessageRow
        val r2 = rows[2] as ChatTimelineRow.MessageRow
        assertTrue(rows[3] is ChatTimelineRow.UnreadDivider)
        val r3 = rows[4] as ChatTimelineRow.MessageRow
        assertTrue(rows[5] is ChatTimelineRow.TypingIndicatorRow)

        assertTrue(r1.isFirstInGroup)
        assertFalse(r1.isLastInGroup)
        assertTrue(r1.showSenderHeader)

        assertFalse(r2.isFirstInGroup)
        assertTrue(r2.isLastInGroup) // unread divider breaks group
        assertFalse(r2.showSenderHeader)

        assertTrue(r3.isFirstInGroup)
        assertTrue(r3.isLastInGroup)
        assertTrue(r3.showSenderHeader)
    }

    @Test
    fun tinyScaleAndFormattingHelpers_matchExpectedRanges() {
        assertEquals(25, ChatMessageLogic.clampTinyScale(5))
        assertEquals(100, ChatMessageLogic.clampTinyScale(200))
        assertEquals(6.5f, ChatMessageLogic.tinyScaleToSp(25), 0.01f)
        assertEquals(11.5f, ChatMessageLogic.tinyScaleToSp(100), 0.01f)
        assertEquals("0:05", ChatMessageLogic.formatVoiceDuration(5))
        assertEquals("2:05", ChatMessageLogic.formatVoiceDuration(125))
        assertEquals("1.5 KB", ChatMessageLogic.formatFileSize(1536))
    }

    @Test
    fun isJumboEmojiOnly_distinguishesEmojiOnlyFromMixedText() {
        assertTrue(ChatMessageLogic.isJumboEmojiOnly("🔥"))
        assertTrue(ChatMessageLogic.isJumboEmojiOnly("🔥 ❤️"))
        assertFalse(ChatMessageLogic.isJumboEmojiOnly("🔥 hello"))
        assertFalse(ChatMessageLogic.isJumboEmojiOnly("مرحبا"))
        assertFalse(ChatMessageLogic.isJumboEmojiOnly("🔥🔥🔥🔥"))
    }
}
