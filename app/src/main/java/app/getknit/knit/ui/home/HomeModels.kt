package app.getknit.knit.ui.home

import androidx.compose.runtime.Immutable
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class HomeFilter {
    ALL,
    UNREAD,
    ARCHIVED,
}

@Immutable
data class HomeUserHeader(
    val id: String = "",
    val name: String = "Wavon",
    val status: String = "",
    val avatar: String? = null,
    val verified: Boolean = false,
    val devBadge: Boolean = false,
    val cosmeticFrame: String = "none",
)

@Immutable
data class HomeConnectedPeer(
    val id: String,
    val name: String,
    val avatar: String? = null,
    val online: Boolean = true,
)

enum class HomeMessageTick {
    NONE,
    PENDING,
    SENT,
    DELIVERED,
    READ,
    FAILED,
}

@Immutable
data class HomeConversationRow(
    val id: String,
    val contactId: String,
    val title: String,
    val avatar: String? = null,
    val isGroup: Boolean = false,
    val isRoom: Boolean = false,
    val isCommunity: Boolean = false,
    val online: Boolean = false,
    val verified: Boolean = false,
    val devBadge: Boolean = false,
    val cosmeticFrame: String = "none",
    val pinned: Boolean = false,
    val archived: Boolean = false,
    val muted: Boolean = false,
    val unread: Int = 0,
    val lastMessagePreview: String = "",
    val lastMessageTs: Long = 0L,
    val lastMessageFromMe: Boolean = false,
    val lastMessageIsTiny: Boolean = false,
    val lastMessageTick: HomeMessageTick = HomeMessageTick.NONE,
    val searchableText: String = "",
)

@Immutable
data class HomeUiState(
    val currentUser: HomeUserHeader = HomeUserHeader(),
    val conversations: List<HomeConversationRow> = emptyList(),
    val connectedPeers: List<HomeConnectedPeer> = emptyList(),
    val requestCount: Int = 0,
    val systemNotificationCount: Int = 0,
    val meshEnabled: Boolean = true,
    val activeConversationId: String? = null,
    val activeFilter: HomeFilter = HomeFilter.ALL,
    val searchQuery: String = "",
    val isLoaded: Boolean = false,
)

object HomeConversationLogic {
    fun filterAndSort(
        conversations: List<HomeConversationRow>,
        filter: HomeFilter,
        query: String,
    ): List<HomeConversationRow> {
        val trimmedQuery = query.trim().lowercase(Locale.ROOT)
        return conversations
            .asSequence()
            .filter { conv ->
                when (filter) {
                    HomeFilter.ARCHIVED -> conv.archived
                    HomeFilter.UNREAD -> !conv.archived && conv.unread > 0
                    HomeFilter.ALL -> !conv.archived
                }
            }
            .filter { conv ->
                if (trimmedQuery.isEmpty()) {
                    true
                } else {
                    conv.title.lowercase(Locale.ROOT).contains(trimmedQuery) ||
                        conv.lastMessagePreview.lowercase(Locale.ROOT).contains(trimmedQuery) ||
                        conv.searchableText.lowercase(Locale.ROOT).contains(trimmedQuery)
                }
            }
            .sortedWith(
                compareByDescending<HomeConversationRow> { it.pinned }
                    .thenByDescending { it.isRoom || it.isCommunity }
                    .thenByDescending { it.lastMessageTs },
            )
            .toList()
    }

    fun shouldShowUnreadBadge(
        unread: Int,
        muted: Boolean,
        lastMessageFromMe: Boolean,
    ): Boolean = unread > 0 && !muted && !lastMessageFromMe

    fun displayTitleFor(
        conv: HomeConversationRow,
        isEnglish: Boolean,
    ): String =
        if (conv.isCommunity || conv.isRoom || conv.id == "nearby") {
            if (isEnglish) "Community" else "المجتمع"
        } else {
            conv.title
        }

    private val timeFormat = ThreadLocal.withInitial { SimpleDateFormat("HH:mm", Locale.US) }
    private val dateFormat = ThreadLocal.withInitial { SimpleDateFormat("dd/MM", Locale.US) }

    fun formatTimestamp(
        tsMs: Long,
        nowMs: Long = System.currentTimeMillis(),
        isEnglish: Boolean = false,
    ): String {
        if (tsMs <= 0L) return ""
        val calNow = Calendar.getInstance().apply { timeInMillis = nowMs }
        val calMsg = Calendar.getInstance().apply { timeInMillis = tsMs }
        val sameDay =
            calNow.get(Calendar.YEAR) == calMsg.get(Calendar.YEAR) &&
                calNow.get(Calendar.DAY_OF_YEAR) == calMsg.get(Calendar.DAY_OF_YEAR)
        if (sameDay) {
            return timeFormat.get()?.format(Date(tsMs)) ?: ""
        }
        val yesterday =
            Calendar.getInstance().apply {
                timeInMillis = nowMs
                add(Calendar.DAY_OF_YEAR, -1)
            }
        val isYesterday =
            yesterday.get(Calendar.YEAR) == calMsg.get(Calendar.YEAR) &&
                yesterday.get(Calendar.DAY_OF_YEAR) == calMsg.get(Calendar.DAY_OF_YEAR)
        if (isYesterday) {
            return if (isEnglish) "Yesterday" else "أمس"
        }
        return dateFormat.get()?.format(Date(tsMs)) ?: ""
    }

    fun initialsOf(name: String): String {
        val parts = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        return when {
            parts.isEmpty() -> "?"
            parts.size == 1 -> parts[0].take(1).uppercase(Locale.ROOT)
            else -> (parts[0].take(1) + parts[1].take(1)).uppercase(Locale.ROOT)
        }
    }
}
