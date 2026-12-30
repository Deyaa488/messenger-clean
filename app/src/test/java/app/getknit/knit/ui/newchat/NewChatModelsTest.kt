package app.getknit.knit.ui.newchat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NewChatModelsTest {
    @Test
    fun `filterNewChatContacts sorts online first then alphabetically and excludes nearby for groups`() {
        val contacts =
            listOf(
                NewChatContactRow(nodeId = "nearby", name = "Nearby", online = true, isNearby = true),
                NewChatContactRow(nodeId = "n2", name = "Zaid", online = true),
                NewChatContactRow(nodeId = "n1", name = "Ali", online = false, status = "busy"),
                NewChatContactRow(nodeId = "n3", name = "Badr", online = true),
            )

        val dmList = filterNewChatContacts(contacts, query = "", excludeNearby = false)
        assertEquals(listOf("n3", "nearby", "n2", "n1"), dmList.map { it.nodeId })

        val groupList = filterNewChatContacts(contacts, query = "", excludeNearby = true)
        assertEquals(listOf("n3", "n2", "n1"), groupList.map { it.nodeId })

        val searched = filterNewChatContacts(contacts, query = "busy", excludeNearby = true)
        assertEquals(listOf("n1"), searched.map { it.nodeId })
    }

    @Test
    fun `toggleGroupMemberSelection enforces cap of 7 and rejects nearby or group ids`() {
        var selected = emptyList<String>()
        selected = toggleGroupMemberSelection(selected, "nearby")
        selected = toggleGroupMemberSelection(selected, "g-abc")
        assertTrue(selected.isEmpty())

        for (i in 1..9) {
            selected = toggleGroupMemberSelection(selected, "peer-$i")
        }
        assertEquals(MAX_GROUP_SELECTED_MEMBERS, selected.size)
        assertTrue(canCreateEncryptedGroup(selected))

        selected = toggleGroupMemberSelection(selected, "peer-1")
        assertEquals(MAX_GROUP_SELECTED_MEMBERS - 1, selected.size)
        assertFalse("peer-1" in selected)
    }

    @Test
    fun `normalizeGroupName trims and caps at 50 chars`() {
        assertEquals("Team", normalizeGroupName("   Team  "))
        assertEquals(MAX_GROUP_NAME_LENGTH, normalizeGroupName("a".repeat(80)).length)
    }
}
