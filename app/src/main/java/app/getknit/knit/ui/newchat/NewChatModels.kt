package app.getknit.knit.ui.newchat

import androidx.compose.runtime.Immutable

/**
 * Pure models and deterministic logic for the native Compose New Chat & Create Encrypted Group flow
 * (replaces the legacy HTML `#newChatModal` and `#createGroupModal` overlays).
 */
enum class NewChatMode {
    NEW_CHAT,
    CREATE_GROUP,
}

@Immutable
data class NewChatContactRow(
    val nodeId: String,
    val name: String,
    val status: String = "",
    val avatar: String? = null,
    val online: Boolean = false,
    val verified: Boolean = false,
    val isNearby: Boolean = false,
)

@Immutable
data class NewChatUiState(
    val contacts: List<NewChatContactRow> = emptyList(),
    val onlineCount: Int = 0,
    val isCreatingGroup: Boolean = false,
    val isDark: Boolean = false,
    val isAmoled: Boolean = false,
    val isLiquidGlass: Boolean = false,
    val isEnglish: Boolean = false,
)

internal const val MAX_GROUP_SELECTED_MEMBERS = 7
internal const val MAX_GROUP_NAME_LENGTH = 50

internal fun filterNewChatContacts(
    contacts: List<NewChatContactRow>,
    query: String,
    excludeNearby: Boolean = false,
): List<NewChatContactRow> {
    val q = query.trim().lowercase()
    return contacts
        .asSequence()
        .filter { !excludeNearby || !it.isNearby }
        .filter { row ->
            if (q.isEmpty()) {
                true
            } else {
                row.name.lowercase().contains(q) ||
                    row.status.lowercase().contains(q) ||
                    row.nodeId.lowercase().contains(q)
            }
        }
        .sortedWith(
            compareByDescending<NewChatContactRow> { it.online }
                .thenBy { it.name.lowercase() },
        )
        .toList()
}

internal fun toggleGroupMemberSelection(
    selectedIds: List<String>,
    nodeId: String,
    maxMembers: Int = MAX_GROUP_SELECTED_MEMBERS,
): List<String> {
    val trimmed = nodeId.trim()
    if (trimmed.isEmpty() || trimmed == "nearby" || trimmed.startsWith("g-")) return selectedIds
    return if (trimmed in selectedIds) {
        selectedIds.filterNot { it == trimmed }
    } else if (selectedIds.size >= maxMembers) {
        selectedIds
    } else {
        selectedIds + trimmed
    }
}

internal fun canCreateEncryptedGroup(selectedIds: List<String>): Boolean =
    selectedIds.any { it.isNotBlank() && it != "nearby" && !it.startsWith("g-") }

internal fun normalizeGroupName(
    raw: String,
    maxLen: Int = MAX_GROUP_NAME_LENGTH,
): String = raw.trim().take(maxLen)
