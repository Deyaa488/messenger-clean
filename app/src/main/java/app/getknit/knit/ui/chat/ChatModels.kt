package app.getknit.knit.ui.chat

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class ChatMessageType {
    TEXT,
    IMAGE,
    VOICE,
    FILE,
    ;

    companion object {
        fun fromRaw(raw: String?): ChatMessageType =
            when (raw?.trim()?.lowercase(Locale.ROOT)) {
                "image" -> IMAGE
                "voice", "audio" -> VOICE
                "file" -> FILE
                else -> TEXT
            }
    }
}

enum class ChatMessageStatus {
    PENDING,
    SENT,
    DELIVERED,
    READ,
    FAILED,
}

data class ChatReactionGroup(
    val emoji: String,
    val count: Int,
    val isMine: Boolean,
)

data class ChatReplyQuote(
    val messageId: String,
    val senderName: String,
    val previewText: String,
    val thumbnailData: String? = null,
    val isImage: Boolean = false,
    val isVoice: Boolean = false,
    val isTiny: Boolean = false,
)

data class ChatMessageItem(
    val id: String,
    val senderId: String,
    val senderName: String,
    val isMine: Boolean,
    val timestampMs: Long,
    val sentAtMs: Long = timestampMs,
    val arrivedAtMs: Long? = null,
    val text: String = "",
    val type: ChatMessageType = ChatMessageType.TEXT,
    val mediaData: String? = null,
    val attachmentHash: String? = null,
    val blobAvailable: Boolean = false,
    val fileName: String? = null,
    val fileSizeBytes: Long = 0L,
    val voiceDurationSec: Int = 0,
    val voiceDurationMs: Int = 0,
    val voicePeaks: List<Float> = emptyList(),
    val viewOnce: Boolean = false,
    val viewed: Boolean = false,
    val isTiny: Boolean = false,
    val tinyScale: Int = 80,
    val bubbleColorToken: String? = null,
    val senderVerified: Boolean = false,
    val senderDevBadge: Boolean = false,
    val senderCosmeticFrame: String? = null,
    val replyToId: String? = null,
    val replyQuote: ChatReplyQuote? = null,
    val status: ChatMessageStatus = ChatMessageStatus.SENT,
    val reactions: List<ChatReactionGroup> = emptyList(),
    val deleted: Boolean = false,
) {
    val isDelayedDelivery: Boolean
        get() = arrivedAtMs != null && arrivedAtMs > 0L && (arrivedAtMs - sentAtMs) >= 120_000L
}

sealed interface ChatTimelineRow {
    val key: String
    val contentType: String

    data class DateDivider(
        val dayKey: String,
        val label: String,
    ) : ChatTimelineRow {
        override val key: String = "date:$dayKey"
        override val contentType: String = "date_divider"
    }

    data class UnreadDivider(
        val unreadCount: Int,
    ) : ChatTimelineRow {
        override val key: String = "unread_divider"
        override val contentType: String = "unread_divider"
    }

    data class MessageRow(
        val message: ChatMessageItem,
        val isFirstInGroup: Boolean,
        val isLastInGroup: Boolean,
        val showSenderHeader: Boolean,
    ) : ChatTimelineRow {
        override val key: String = "msg:${message.id}"
        override val contentType: String =
            when {
                message.deleted -> "msg_deleted"
                message.viewOnce -> "msg_view_once"
                message.isTiny -> "msg_tiny"
                message.type == ChatMessageType.IMAGE -> "msg_image"
                message.type == ChatMessageType.VOICE -> "msg_voice"
                message.type == ChatMessageType.FILE -> "msg_file"
                else -> "msg_text"
            }
    }

    data object TypingIndicatorRow : ChatTimelineRow {
        override val key: String = "typing_indicator"
        override val contentType: String = "typing"
    }
}

data class ChatPinnedMessage(
    val messageId: String,
    val senderName: String,
    val snippet: String,
)

data class ChatHeaderInfo(
    val conversationId: String = "",
    val peerId: String = "",
    val title: String = "",
    val subtitle: String = "",
    val avatar: String? = null,
    val online: Boolean = false,
    val isTyping: Boolean = false,
    val isGroup: Boolean = false,
    val isCommunity: Boolean = false,
    val verified: Boolean = false,
    val devBadge: Boolean = false,
    val cosmeticFrame: String? = null,
    val canCall: Boolean = true,
)

data class ChatActiveVoicePlayback(
    val messageId: String,
    val isPlaying: Boolean,
    val positionMs: Int,
    val durationMs: Int,
)

data class NativeChatUiState(
    val header: ChatHeaderInfo = ChatHeaderInfo(),
    val messages: List<ChatMessageItem> = emptyList(),
    val pinnedMessages: List<ChatPinnedMessage> = emptyList(),
    val unreadCountOnOpen: Int = 0,
    val firstUnreadMessageId: String? = null,
    val hasMoreHistory: Boolean = false,
    val isLoadingOlder: Boolean = false,
    val isCommunityMuted: Boolean = false,
    val communityMuteNotice: String = "",
    val canUnpinMessages: Boolean = false,
    val devBubbleToolsEnabled: Boolean = false,
    val activeVoicePlayback: ChatActiveVoicePlayback? = null,
    val isEnglish: Boolean = false,
    val isDark: Boolean = true,
    val isAmoled: Boolean = false,
    val isLiquidGlass: Boolean = false,
)

/**
 * Pure Kotlin message logic mirroring `index.html` chat behavior:
 * causal sorting, reaction aggregation, timeline dividers, message grouping,
 * tiny-text scaling, emoji-only detection, search matching, and formatting.
 */
object ChatMessageLogic {
    private val timeFormatAr = ThreadLocal.withInitial { SimpleDateFormat("HH:mm", Locale.US) }
    private val timeFormatEn = ThreadLocal.withInitial { SimpleDateFormat("HH:mm", Locale.US) }
    private val dayKeyFormat = ThreadLocal.withInitial { SimpleDateFormat("yyyy-MM-dd", Locale.US) }
    private val dateFormatAr = ThreadLocal.withInitial { SimpleDateFormat("d MMMM", Locale("ar")) }
    private val dateFormatEn = ThreadLocal.withInitial { SimpleDateFormat("MMM d", Locale.US) }
    private val dateWithYearAr = ThreadLocal.withInitial { SimpleDateFormat("d MMMM yyyy", Locale("ar")) }
    private val dateWithYearEn = ThreadLocal.withInitial { SimpleDateFormat("MMM d, yyyy", Locale.US) }

    private const val GROUP_WINDOW_MS = 180_000L // 3 minutes

    fun sortMessagesCausally(messages: List<ChatMessageItem>): List<ChatMessageItem> {
        if (messages.size <= 1) return messages
        return messages.sortedWith(
            compareBy<ChatMessageItem> { it.sentAtMs }
                .thenBy { it.timestampMs }
                .thenBy { it.id },
        )
    }

    fun aggregateReactions(
        entries: List<Triple<String, String, Boolean>>,
    ): List<ChatReactionGroup> {
        if (entries.isEmpty()) return emptyList()
        val counts = LinkedHashMap<String, Int>()
        val mineSet = HashSet<String>()
        for ((emoji, _, isMine) in entries) {
            if (emoji.isBlank()) continue
            counts[emoji] = (counts[emoji] ?: 0) + 1
            if (isMine) mineSet.add(emoji)
        }
        return counts.map { (emoji, count) ->
            ChatReactionGroup(emoji = emoji, count = count, isMine = emoji in mineSet)
        }
    }

    fun buildTimelineRows(
        messages: List<ChatMessageItem>,
        isGroupOrCommunity: Boolean,
        unreadCountOnOpen: Int = 0,
        firstUnreadMessageId: String? = null,
        isTyping: Boolean = false,
        isEnglish: Boolean = false,
        nowMs: Long = System.currentTimeMillis(),
    ): List<ChatTimelineRow> {
        val sorted = sortMessagesCausally(messages)
        if (sorted.isEmpty() && !isTyping) return emptyList()

        val rows = ArrayList<ChatTimelineRow>(sorted.size + 6)
        var lastDayKey: String? = null
        var insertedUnread = false

        for (i in sorted.indices) {
            val cur = sorted[i]
            val prev = sorted.getOrNull(i - 1)
            val next = sorted.getOrNull(i + 1)

            val dayKey = dayKeyFormat.get()!!.format(Date(cur.sentAtMs))
            if (dayKey != lastDayKey) {
                rows.add(
                    ChatTimelineRow.DateDivider(
                        dayKey = dayKey,
                        label = formatDateHeader(cur.sentAtMs, nowMs = nowMs, isEnglish = isEnglish),
                    ),
                )
                lastDayKey = dayKey
            }

            if (!insertedUnread && unreadCountOnOpen > 0 && firstUnreadMessageId != null && cur.id == firstUnreadMessageId) {
                rows.add(ChatTimelineRow.UnreadDivider(unreadCountOnOpen))
                insertedUnread = true
            }

            val sameAsPrev =
                prev != null &&
                    prev.senderId == cur.senderId &&
                    dayKeyFormat.get()!!.format(Date(prev.sentAtMs)) == dayKey &&
                    (cur.sentAtMs - prev.sentAtMs) <= GROUP_WINDOW_MS &&
                    !(unreadCountOnOpen > 0 && cur.id == firstUnreadMessageId)

            val sameAsNext =
                next != null &&
                    next.senderId == cur.senderId &&
                    dayKeyFormat.get()!!.format(Date(next.sentAtMs)) == dayKey &&
                    (next.sentAtMs - cur.sentAtMs) <= GROUP_WINDOW_MS &&
                    !(unreadCountOnOpen > 0 && next.id == firstUnreadMessageId)

            val isFirstInGroup = !sameAsPrev
            val isLastInGroup = !sameAsNext
            val showSenderHeader = isGroupOrCommunity && !cur.isMine && isFirstInGroup

            rows.add(
                ChatTimelineRow.MessageRow(
                    message = cur,
                    isFirstInGroup = isFirstInGroup,
                    isLastInGroup = isLastInGroup,
                    showSenderHeader = showSenderHeader,
                ),
            )
        }

        if (isTyping) {
            rows.add(ChatTimelineRow.TypingIndicatorRow)
        }
        return rows
    }

    fun formatMessageTime(timestampMs: Long, isEnglish: Boolean): String {
        if (timestampMs <= 0L) return ""
        val fmt = if (isEnglish) timeFormatEn.get()!! else timeFormatAr.get()!!
        return fmt.format(Date(timestampMs))
    }

    fun formatDateHeader(
        timestampMs: Long,
        nowMs: Long = System.currentTimeMillis(),
        isEnglish: Boolean = false,
    ): String {
        val calNow = Calendar.getInstance().apply { timeInMillis = nowMs }
        val calMsg = Calendar.getInstance().apply { timeInMillis = timestampMs }
        val sameYear = calNow.get(Calendar.YEAR) == calMsg.get(Calendar.YEAR)
        val dayDiff = calNow.get(Calendar.DAY_OF_YEAR) - calMsg.get(Calendar.DAY_OF_YEAR)
        return when {
            sameYear && dayDiff == 0 -> if (isEnglish) "Today" else "اليوم"
            sameYear && dayDiff == 1 -> if (isEnglish) "Yesterday" else "أمس"
            sameYear -> (if (isEnglish) dateFormatEn.get()!! else dateFormatAr.get()!!).format(Date(timestampMs))
            else -> (if (isEnglish) dateWithYearEn.get()!! else dateWithYearAr.get()!!).format(Date(timestampMs))
        }
    }

    fun matchesSearch(message: ChatMessageItem, rawQuery: String): Boolean {
        val q = rawQuery.trim()
        if (q.isEmpty()) return true
        if (message.deleted) return false
        return message.text.contains(q, ignoreCase = true) ||
            (message.fileName?.contains(q, ignoreCase = true) == true)
    }

    fun clampTinyScale(scale: Int): Int = scale.coerceIn(25, 100)

    /**
     * Maps tinyScale (25..100) to rendered font size in sp (6.5sp..11.5sp),
     * matching `index.html` tinyScaleToPx / `--tiny-size`.
     */
    fun tinyScaleToSp(scale: Int): Float {
        val clamped = clampTinyScale(scale)
        return 6.5f + ((clamped - 25f) / 75f) * 5.0f
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        return when {
            bytes < 1024L -> "$bytes B"
            bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
            else -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
        }
    }

    fun formatVoiceDuration(totalSeconds: Int): String {
        val safe = totalSeconds.coerceAtLeast(0)
        val mins = safe / 60
        val secs = safe % 60
        return String.format(Locale.US, "%d:%02d", mins, secs)
    }

    /**
     * Returns true if text contains 1..3 emoji graphemes and no non-whitespace regular characters
     * (used to render jumbo emoji bubbles without heavy background chrome when desired).
     */
    fun isJumboEmojiOnly(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || trimmed.length > 24) return false
        var emojiCount = 0
        var i = 0
        val n = trimmed.length
        while (i < n) {
            val cp = Character.codePointAt(trimmed, i)
            val step = Character.charCount(cp)
            if (Character.isWhitespace(cp)) {
                i += step
                continue
            }
            val isEmojiPart =
                (cp in 0x1F300..0x1FAFF) ||
                    (cp in 0x2600..0x27BF) ||
                    (cp in 0x2300..0x23FF) ||
                    cp == 0x200D ||
                    cp == 0xFE0F ||
                    cp == 0x20E3 ||
                    (cp in 0x1F3FB..0x1F3FF)
            if (!isEmojiPart) return false
            if (cp != 0x200D && cp != 0xFE0F && cp != 0x20E3 && cp !in 0x1F3FB..0x1F3FF) {
                emojiCount++
            }
            i += step
        }
        return emojiCount in 1..3
    }

    data class SwipeReplyResult(
        val dirSign: Int,
        val directed: Float,
        val limited: Float,
        val visualDx: Float,
        val willReply: Boolean,
    )

    /**
     * Exact Kotlin port of `computeSwipeReply` from `index.html`:
     * drags inward toward screen center in both RTL and LTR for sent & received bubbles.
     */
    fun computeSwipeReply(
        isSent: Boolean,
        isRtl: Boolean,
        dx: Float,
        maxDrag: Float = 90f,
        activateAt: Float = 55f,
    ): SwipeReplyResult {
        val dirSign = if (isSent == isRtl) 1 else -1
        val directed = dx * dirSign
        val limited = directed.coerceIn(0f, maxDrag)
        val visualDx = limited * dirSign
        return SwipeReplyResult(
            dirSign = dirSign,
            directed = directed,
            limited = limited,
            visualDx = visualDx,
            willReply = limited > activateAt,
        )
    }

    /**
     * Deterministic fallback waveform peaks (0.22..0.95) when a voice note has no precomputed peaks.
     */
    fun generateFallbackVoicePeaks(seed: String, count: Int = 28): List<Float> {
        val safeCount = count.coerceIn(8, 64)
        var h = seed.hashCode().toLong() and 0xFFFFFFFFL
        if (h == 0L) h = 0x5A17C3L
        return List(safeCount) { idx ->
            h = (h * 1664525L + 1013904223L) and 0xFFFFFFFFL
            val raw = ((h ushr 16) and 0xFF).toFloat() / 255f
            val envelope = kotlin.math.sin((idx.toFloat() / safeCount) * kotlin.math.PI).toFloat().coerceAtLeast(0.25f)
            (0.22f + raw * 0.72f * envelope).coerceIn(0.20f, 0.96f)
        }
    }
}
