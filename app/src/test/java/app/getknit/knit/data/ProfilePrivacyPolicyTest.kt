package app.getknit.knit.data

import app.getknit.knit.data.message.Conversations
import app.getknit.knit.data.settings.SettingsStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfilePrivacyPolicyTest {
    @Test
    fun `avatar visibility defaults to contacts only for unknown or blank inputs`() {
        assertEquals(SettingsStore.AVATAR_VISIBILITY_CONTACTS, SettingsStore.normalizeAvatarVisibility(null))
        assertEquals(SettingsStore.AVATAR_VISIBILITY_CONTACTS, SettingsStore.normalizeAvatarVisibility(""))
        assertEquals(SettingsStore.AVATAR_VISIBILITY_CONTACTS, SettingsStore.normalizeAvatarVisibility("contacts"))
        assertEquals(SettingsStore.AVATAR_VISIBILITY_CONTACTS, SettingsStore.normalizeAvatarVisibility("invalid"))
        assertEquals(SettingsStore.AVATAR_VISIBILITY_EVERYONE, SettingsStore.normalizeAvatarVisibility("everyone"))
        assertEquals(SettingsStore.AVATAR_VISIBILITY_EVERYONE, SettingsStore.normalizeAvatarVisibility(" EVERYONE "))
    }

    @Test
    fun `stranger DM goes to message requests when openToChat is off`() {
        val strangerId = "stranger_node_123"
        assertFalse(
            Conversations.isAccepted(
                conversationId = strangerId,
                accepted = emptySet(),
                verifiedNodeIds = emptySet(),
                authoredConversationIds = emptySet(),
                allowDirectFromAnyone = false,
            ),
        )
    }

    @Test
    fun `stranger DM is accepted directly when openToChat is on`() {
        val strangerId = "stranger_node_123"
        assertTrue(
            Conversations.isAccepted(
                conversationId = strangerId,
                accepted = emptySet(),
                verifiedNodeIds = emptySet(),
                authoredConversationIds = emptySet(),
                allowDirectFromAnyone = true,
            ),
        )
    }

    @Test
    fun `accepted, verified, or previously authored contacts are always accepted even when openToChat is off`() {
        val peerId = "friend_node_456"
        assertTrue(
            Conversations.isAccepted(
                conversationId = peerId,
                accepted = setOf(peerId),
                verifiedNodeIds = emptySet(),
                authoredConversationIds = emptySet(),
                allowDirectFromAnyone = false,
            ),
        )
        assertTrue(
            Conversations.isAccepted(
                conversationId = peerId,
                accepted = emptySet(),
                verifiedNodeIds = setOf(peerId),
                authoredConversationIds = emptySet(),
                allowDirectFromAnyone = false,
            ),
        )
        assertTrue(
            Conversations.isAccepted(
                conversationId = peerId,
                accepted = emptySet(),
                verifiedNodeIds = emptySet(),
                authoredConversationIds = setOf(peerId),
                allowDirectFromAnyone = false,
            ),
        )
    }

    @Test
    fun `nearby community room is always accepted while stranger group stays in requests`() {
        assertTrue(
            Conversations.isAccepted(
                conversationId = Conversations.NEARBY,
                accepted = emptySet(),
                verifiedNodeIds = emptySet(),
                authoredConversationIds = emptySet(),
                allowDirectFromAnyone = false,
            ),
        )
        val groupId = Conversations.groupIdFor(listOf("me_node", "stranger_a", "stranger_b"))
        assertFalse(
            Conversations.isAccepted(
                conversationId = groupId,
                accepted = emptySet(),
                verifiedNodeIds = emptySet(),
                authoredConversationIds = emptySet(),
                groupSenders = setOf("stranger_a"),
                allowDirectFromAnyone = true,
            ),
        )
        assertTrue(
            Conversations.isAccepted(
                conversationId = groupId,
                accepted = setOf("stranger_a"),
                verifiedNodeIds = emptySet(),
                authoredConversationIds = emptySet(),
                groupSenders = setOf("stranger_a"),
                allowDirectFromAnyone = false,
            ),
        )
    }
}
