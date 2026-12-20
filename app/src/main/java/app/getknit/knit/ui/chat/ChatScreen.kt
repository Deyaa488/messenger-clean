package app.getknit.knit.ui.chat

import android.graphics.BitmapFactory
import android.util.Base64
import android.util.LruCache
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.getknit.knit.ui.theme.AppEmojiFont
import app.getknit.knit.ui.theme.EmojiVisualTransformation
import app.getknit.knit.ui.theme.rememberAppEmojiFontFamily
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Native Jetpack Compose Chat Screen (Phase 1 Core: Header, Search, Pinned Banner,
 * High-Performance Message Timeline, Bubbles, Reply Quotes, Reactions, Status Ticks,
 * Typing Indicator, Scroll-to-Bottom FAB, Apple Color Emoji, and 4-Theme / Liquid Glass parity).
 *
 * Phase 2 (Rich Media/TinyText/Swipe-to-Reply/ContextMenu) and Phase 3 (Composer/Tools/Voice/EmojiPicker)
 * plug directly into [messageBubbleSlot], [bottomComposerSlot], and [overlaySlot].
 */
@Composable
fun ChatScreen(
    state: ChatUiState,
    onBack: () -> Unit,
    onOpenPeerProfile: () -> Unit,
    onStartCall: () -> Unit,
    onOpenChatMoreMenu: () -> Unit,
    onLoadOlderMessages: () -> Unit,
    onUnpinMessage: (String) -> Unit,
    onToggleReaction: (messageId: String, emoji: String) -> Unit,
    onRetryMessage: (messageId: String) -> Unit,
    onSenderHeaderClick: (senderId: String) -> Unit,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    messageBubbleSlot: (@Composable (ChatTimelineRow.MessageRow, Boolean, String, () -> Unit) -> Unit)? = null,
    bottomComposerSlot: @Composable () -> Unit = {},
    overlaySlot: @Composable () -> Unit = {},
) {
    val context = LocalContext.current
    val emojiFont = rememberAppEmojiFontFamily(context)
    val emojiVisualTransform = remember(emojiFont) { EmojiVisualTransformation(emojiFont) }
    val palette =
        rememberChatPalette(
            isDark = state.isDark,
            isAmoled = state.isAmoled,
            isLiquidGlass = state.isLiquidGlass,
        )
    val scope = rememberCoroutineScope()

    var searchOpen by remember(state.header.conversationId) { mutableStateOf(false) }
    var searchQuery by remember(state.header.conversationId) { mutableStateOf("") }
    var activePinnedIndex by remember(state.header.conversationId) { mutableIntStateOf(0) }
    var highlightedMessageId by remember(state.header.conversationId) { mutableStateOf<String?>(null) }

    val filteredMessages =
        remember(state.messages, searchQuery) {
            if (searchQuery.isBlank()) {
                state.messages
            } else {
                state.messages.filter { ChatMessageLogic.matchesSearch(it, searchQuery) }
            }
        }

    val timelineRows =
        remember(
            filteredMessages,
            state.header.isGroup,
            state.header.isCommunity,
            state.unreadCountOnOpen,
            state.firstUnreadMessageId,
            state.header.isTyping,
            state.isEnglish,
        ) {
            ChatMessageLogic.buildTimelineRows(
                messages = filteredMessages,
                isGroupOrCommunity = state.header.isGroup || state.header.isCommunity,
                unreadCountOnOpen = if (searchQuery.isBlank()) state.unreadCountOnOpen else 0,
                firstUnreadMessageId = if (searchQuery.isBlank()) state.firstUnreadMessageId else null,
                isTyping = state.header.isTyping && searchQuery.isBlank(),
                isEnglish = state.isEnglish,
            )
        }

    // Track whether the user is scrolled away from the bottom (hysteresis matching index.html)
    val showScrollToBottom by remember(timelineRows.size) {
        derivedStateOf {
            val total = listState.layoutInfo.totalItemsCount
            if (total == 0) return@derivedStateOf false
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: return@derivedStateOf false
            (total - 1 - lastVisible) >= 2
        }
    }

    var newArrivedWhileScrolledUp by remember(state.header.conversationId) { mutableIntStateOf(0) }
    LaunchedEffect(showScrollToBottom) {
        if (!showScrollToBottom) {
            newArrivedWhileScrolledUp = 0
        }
    }

    // Keep latest message pinned right above the rising composer when keyboard opens
    val density = LocalDensity.current
    val imeBottomPx = WindowInsets.ime.getBottom(density)
    var prevImeBottomPx by remember { mutableIntStateOf(0) }
    LaunchedEffect(imeBottomPx) {
        if (imeBottomPx > prevImeBottomPx && !showScrollToBottom && timelineRows.isNotEmpty()) {
            listState.scrollToItem(timelineRows.lastIndex)
        }
        prevImeBottomPx = imeBottomPx
    }

    // Preserve exact reading position when older messages are prepended, and auto-scroll on new messages
    var prevHeadKey by remember(state.header.conversationId) { mutableStateOf<String?>(null) }
    var prevTailKey by remember(state.header.conversationId) { mutableStateOf<String?>(null) }
    var prevRowsSnapshot by remember(state.header.conversationId) { mutableStateOf<List<ChatTimelineRow>>(emptyList()) }

    LaunchedEffect(timelineRows) {
        val newHead = timelineRows.firstOrNull()?.key
        val newTail = timelineRows.lastOrNull()?.key
        val oldHead = prevHeadKey
        val oldTail = prevTailKey
        val oldRows = prevRowsSnapshot

        if (oldHead == null && timelineRows.isNotEmpty()) {
            // Initial open of this conversation -> jump straight to the latest message
            listState.scrollToItem(timelineRows.lastIndex)
        } else if (oldHead != null && newHead != null && newHead != oldHead && timelineRows.size > oldRows.size) {
            // Older history prepended at the top -> restore exact visual anchor so scroll never jumps
            val headerOffset = if (state.isLoadingOlder || state.hasMoreHistory) 1 else 0
            val visIdx = (listState.firstVisibleItemIndex - headerOffset).coerceIn(0, (oldRows.size - 1).coerceAtLeast(0))
            val anchorKey = oldRows.getOrNull(visIdx)?.key ?: oldHead
            val savedOffset = listState.firstVisibleItemScrollOffset
            val newAnchorIdx = timelineRows.indexOfFirst { it.key == anchorKey }
            if (newAnchorIdx >= 0) {
                listState.scrollToItem(newAnchorIdx + headerOffset, savedOffset)
            }
        } else if (oldTail != null && newTail != null && newTail != oldTail && timelineRows.isNotEmpty()) {
            // New message arrived or sent at the bottom
            val lastRow = timelineRows.lastOrNull()
            val isMineNew = (lastRow as? ChatTimelineRow.MessageRow)?.message?.isMine == true
            if (isMineNew || !showScrollToBottom) {
                listState.animateScrollToItem(timelineRows.lastIndex)
                newArrivedWhileScrolledUp = 0
            } else if (lastRow is ChatTimelineRow.MessageRow) {
                newArrivedWhileScrolledUp += 1
            }
        }

        prevHeadKey = newHead
        prevTailKey = newTail
        prevRowsSnapshot = timelineRows
    }

    // Trigger loading older messages smoothly when approaching the very top (never during search)
    val shouldTriggerLoadOlder by remember(state.hasMoreHistory, state.isLoadingOlder, searchQuery) {
        derivedStateOf {
            searchQuery.isBlank() &&
                state.hasMoreHistory &&
                !state.isLoadingOlder &&
                timelineRows.isNotEmpty() &&
                listState.firstVisibleItemIndex <= 1 &&
                listState.firstVisibleItemScrollOffset < 120
        }
    }
    LaunchedEffect(shouldTriggerLoadOlder) {
        if (shouldTriggerLoadOlder) {
            onLoadOlderMessages()
        }
    }

    // Clear highlight pulse after 1.5s
    LaunchedEffect(highlightedMessageId) {
        if (highlightedMessageId != null) {
            delay(1500L)
            highlightedMessageId = null
        }
    }

    val scrollToMessage: (String) -> Unit = { targetId ->
        val idx = timelineRows.indexOfFirst { it is ChatTimelineRow.MessageRow && it.message.id == targetId }
        if (idx >= 0) {
            highlightedMessageId = targetId
            scope.launch { listState.animateScrollToItem(idx) }
        }
    }

    Box(
        modifier =
            modifier
                .fillMaxSize()
                .background(palette.chatBackground)
                .then(
                    if (palette.isLiquidGlass) {
                        Modifier.drawBehind {
                            drawRect(
                                brush =
                                    Brush.radialGradient(
                                        colors =
                                            listOf(
                                                Color(0xFF0A84FF).copy(alpha = if (palette.isDark) 0.14f else 0.08f),
                                                Color.Transparent,
                                            ),
                                        center = androidx.compose.ui.geometry.Offset(size.width * 0.18f, size.height * 0.10f),
                                        radius = size.maxDimension * 0.65f,
                                    ),
                            )
                        }
                    } else {
                        Modifier
                    },
                )
                .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars)),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 1. Header (+ sliding in-chat search overlay)
            ChatHeaderBar(
                header = state.header,
                palette = palette,
                emojiFont = emojiFont,
                emojiVisualTransform = emojiVisualTransform,
                isEnglish = state.isEnglish,
                searchOpen = searchOpen,
                searchQuery = searchQuery,
                matchCount = if (searchQuery.isNotBlank()) filteredMessages.size else null,
                onSearchQueryChange = { searchQuery = it },
                onOpenSearch = { searchOpen = true },
                onCloseSearch = {
                    searchOpen = false
                    searchQuery = ""
                },
                onBack = onBack,
                onOpenPeerProfile = onOpenPeerProfile,
                onStartCall = onStartCall,
                onOpenMore = onOpenChatMoreMenu,
            )

            // 2. Pinned Message Banner
            val pinnedList = state.pinnedMessages
            AnimatedVisibility(
                visible = pinnedList.isNotEmpty(),
                enter = fadeIn(tween(180)) + expandVertically(tween(200)),
                exit = fadeOut(tween(140)) + shrinkVertically(tween(160)),
            ) {
                val safeIdx = if (pinnedList.isNotEmpty()) activePinnedIndex % pinnedList.size else 0
                val currentPin = pinnedList.getOrNull(safeIdx)
                if (currentPin != null) {
                    PinnedMessageBanner(
                        pinned = currentPin,
                        index = safeIdx,
                        total = pinnedList.size,
                        palette = palette,
                        emojiFont = emojiFont,
                        isEnglish = state.isEnglish,
                        canUnpin = state.canUnpinMessages,
                        onClick = { scrollToMessage(currentPin.messageId) },
                        onNext = {
                            val nextIdx = (safeIdx + 1) % pinnedList.size
                            activePinnedIndex = nextIdx
                            scrollToMessage(pinnedList[nextIdx].messageId)
                        },
                        onUnpin = { onUnpinMessage(currentPin.messageId) },
                    )
                }
            }

            // 3. Messages Timeline + Floating Scroll-to-Bottom Button
            Box(
                modifier =
                    Modifier
                        .weight(1f)
                        .fillMaxWidth(),
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    if (state.isLoadingOlder) {
                        item(key = "loading_older", contentType = "loader") {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator(
                                    color = palette.accent,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    } else if (state.hasMoreHistory && searchQuery.isBlank()) {
                        item(key = "load_older_btn", contentType = "loader") {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(
                                    modifier =
                                        Modifier
                                            .clip(CircleShape)
                                            .background(palette.surface2)
                                            .border(1.dp, palette.divider, CircleShape)
                                            .clickable(onClick = onLoadOlderMessages)
                                            .padding(horizontal = 14.dp, vertical = 6.dp),
                                ) {
                                    Text(
                                        text = if (state.isEnglish) "Load older messages" else "تحميل رسائل أقدم",
                                        color = palette.accent,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                    }

                    items(
                        items = timelineRows,
                        key = { it.key },
                        contentType = { it.contentType },
                    ) { row ->
                        when (row) {
                            is ChatTimelineRow.DateDivider ->
                                DateDividerPill(label = row.label, palette = palette)

                            is ChatTimelineRow.UnreadDivider ->
                                UnreadMessagesDivider(
                                    count = row.unreadCount,
                                    isEnglish = state.isEnglish,
                                    palette = palette,
                                )

                            is ChatTimelineRow.TypingIndicatorRow ->
                                TypingIndicatorBubble(palette = palette)

                            is ChatTimelineRow.MessageRow -> {
                                val isHighlighted = highlightedMessageId == row.message.id
                                if (messageBubbleSlot != null) {
                                    messageBubbleSlot(
                                        row,
                                        isHighlighted,
                                        searchQuery,
                                        { row.message.replyQuote?.messageId?.let(scrollToMessage) },
                                    )
                                } else {
                                    DefaultMessageRowItem(
                                        row = row,
                                        isHighlighted = isHighlighted,
                                        searchQuery = searchQuery,
                                        palette = palette,
                                        emojiFont = emojiFont,
                                        isEnglish = state.isEnglish,
                                        onReplyQuoteClick = {
                                            row.message.replyQuote?.messageId?.let(scrollToMessage)
                                        },
                                        onReactionClick = { emoji ->
                                            onToggleReaction(row.message.id, emoji)
                                        },
                                        onRetryClick = { onRetryMessage(row.message.id) },
                                        onSenderClick = { onSenderHeaderClick(row.message.senderId) },
                                    )
                                }
                            }
                        }
                    }
                }

                // Floating Scroll-to-Bottom Button
                AnimatedVisibility(
                    visible = showScrollToBottom,
                    enter = fadeIn(tween(160)) + scaleIn(tween(180), initialScale = 0.8f),
                    exit = fadeOut(tween(140)) + scaleOut(tween(140), targetScale = 0.8f),
                    modifier =
                        Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 14.dp, bottom = 14.dp),
                ) {
                    ScrollToBottomButton(
                        unreadCount = newArrivedWhileScrolledUp,
                        palette = palette,
                        onClick = {
                            newArrivedWhileScrolledUp = 0
                            if (timelineRows.isNotEmpty()) {
                                scope.launch { listState.animateScrollToItem(timelineRows.lastIndex) }
                            }
                        },
                    )
                }
            }

            // 4. Bottom Composer Slot (Phase 3 plugs directly here)
            bottomComposerSlot()
        }

        // 5. Fullscreen Overlays Slot (Context Menu, Image Viewer, Forward Modal, Privacy Overlay)
        overlaySlot()
    }
}

@Composable
private fun ChatHeaderBar(
    header: ChatHeaderInfo,
    palette: ChatPalette,
    emojiFont: FontFamily?,
    emojiVisualTransform: EmojiVisualTransformation,
    isEnglish: Boolean,
    searchOpen: Boolean,
    searchQuery: String,
    matchCount: Int?,
    onSearchQueryChange: (String) -> Unit,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onBack: () -> Unit,
    onOpenPeerProfile: () -> Unit,
    onStartCall: () -> Unit,
    onOpenMore: () -> Unit,
) {
    val styledName =
        remember(header.title, emojiFont) {
            AppEmojiFont.styleEmojis(header.title, emojiFont)
        }
    val statusText =
        when {
            header.isTyping -> if (isEnglish) "typing..." else "يكتب الآن..."
            header.subtitle.isNotBlank() -> header.subtitle
            header.online -> if (isEnglish) "Online" else "متصل الآن"
            else -> if (isEnglish) "Offline" else "غير متصل"
        }
    val statusColor =
        when {
            header.isTyping -> palette.accent
            header.online -> palette.green
            else -> palette.textSecondary
        }

    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(if (palette.isLiquidGlass) Color.Transparent else palette.headerBackground)
                .windowInsetsPadding(WindowInsets.statusBars)
                .then(
                    if (!palette.isLiquidGlass) {
                        Modifier.drawBehind {
                            drawLine(
                                color = palette.headerBorder,
                                start = androidx.compose.ui.geometry.Offset(0f, size.height),
                                end = androidx.compose.ui.geometry.Offset(size.width, size.height),
                                strokeWidth = 1.dp.toPx(),
                            )
                        }
                    } else {
                        Modifier
                    },
                ),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (palette.isLiquidGlass) 10.dp else 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            HeaderCircleButton(
                icon = Icons.AutoMirrored.Outlined.ArrowBack,
                contentDescription = if (isEnglish) "Back" else "رجوع",
                palette = palette,
                onClick = onBack,
            )

            // Profile pill (avatar + name + badges + status)
            Row(
                modifier =
                    Modifier
                        .weight(1f)
                        .then(
                            if (palette.isLiquidGlass) {
                                Modifier
                                    .clip(RoundedCornerShape(24.dp))
                                    .background(palette.glassCapsuleBrush())
                                    .border(BorderStroke(1.dp, palette.glassBorderBrush()), RoundedCornerShape(24.dp))
                                    .clickable(onClick = onOpenPeerProfile)
                                    .padding(horizontal = 8.dp, vertical = 5.dp)
                            } else {
                                Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable(onClick = onOpenPeerProfile)
                                    .padding(horizontal = 4.dp, vertical = 2.dp)
                            },
                        ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ChatPeerAvatar(
                    name = header.title,
                    avatarSource = header.avatar,
                    online = header.online,
                    isCommunity = header.isCommunity,
                    cosmeticFrame = header.cosmeticFrame,
                    size = 40.dp,
                    palette = palette,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Text(
                            text = styledName,
                            color = palette.textPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (header.devBadge && !header.isCommunity && !header.isGroup) {
                            Icon(
                                imageVector = Icons.Outlined.AutoAwesome,
                                contentDescription = null,
                                tint = palette.gold,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                        if (header.verified && !header.isCommunity && !header.isGroup) {
                            ChatVerifiedBadgeIcon(size = 18.dp)
                        }
                    }
                    Text(
                        text = statusText,
                        color = statusColor,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (header.canCall && !header.isCommunity && !header.isGroup) {
                HeaderCircleButton(
                    icon = Icons.Outlined.Call,
                    contentDescription = if (isEnglish) "Voice call" else "مكالمة صوتية",
                    palette = palette,
                    onClick = onStartCall,
                )
            }
            HeaderCircleButton(
                icon = Icons.Outlined.Search,
                contentDescription = if (isEnglish) "Search in chat" else "بحث في المحادثة",
                palette = palette,
                onClick = onOpenSearch,
            )
            HeaderCircleButton(
                icon = Icons.Outlined.MoreVert,
                contentDescription = if (isEnglish) "More options" else "خيارات إضافية",
                palette = palette,
                onClick = onOpenMore,
            )
        }

        // Sliding Search Overlay covering header
        AnimatedVisibility(
            visible = searchOpen,
            enter = fadeIn(tween(160)),
            exit = fadeOut(tween(140)),
            modifier = Modifier.matchParentSize(),
        ) {
            Row(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .background(palette.headerBackground)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier =
                        Modifier
                            .weight(1f)
                            .height(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.surface2)
                            .border(1.dp, palette.divider, RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = null,
                        tint = palette.textSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        singleLine = true,
                        visualTransformation = emojiVisualTransform,
                        textStyle = TextStyle(color = palette.textPrimary, fontSize = 14.sp),
                        cursorBrush = SolidColor(palette.accent),
                        modifier = Modifier.weight(1f),
                        decorationBox = { inner ->
                            if (searchQuery.isEmpty()) {
                                Text(
                                    text = if (isEnglish) "Search messages..." else "ابحث في الرسائل...",
                                    color = palette.textSecondary,
                                    fontSize = 14.sp,
                                )
                            }
                            inner()
                        },
                    )
                    if (matchCount != null) {
                        Text(
                            text = matchCount.toString(),
                            color = palette.accent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                HeaderCircleButton(
                    icon = Icons.Outlined.Close,
                    contentDescription = if (isEnglish) "Close search" else "إغلاق البحث",
                    palette = palette,
                    onClick = onCloseSearch,
                )
            }
        }
    }
}

@Composable
private fun HeaderCircleButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    palette: ChatPalette,
    onClick: () -> Unit,
) {
    val shape = CircleShape
    Box(
        modifier =
            Modifier
                .size(38.dp)
                .clip(shape)
                .then(
                    if (palette.isLiquidGlass) {
                        Modifier
                            .background(palette.glassCapsuleBrush())
                            .border(BorderStroke(1.dp, palette.glassBorderBrush()), shape)
                    } else {
                        Modifier.background(Color.Transparent)
                    },
                )
                .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = palette.textPrimary,
            modifier = Modifier.size(21.dp),
        )
    }
}

@Composable
private fun PinnedMessageBanner(
    pinned: ChatPinnedMessage,
    index: Int,
    total: Int,
    palette: ChatPalette,
    emojiFont: FontFamily?,
    isEnglish: Boolean,
    canUnpin: Boolean,
    onClick: () -> Unit,
    onNext: () -> Unit,
    onUnpin: () -> Unit,
) {
    val styledSnippet = remember(pinned.snippet, emojiFont) { AppEmojiFont.styleEmojis(pinned.snippet, emojiFont) }
    val title =
        if (total > 1) {
            if (isEnglish) "Pinned Message (${index + 1}/$total)" else "رسالة مثبتة (${index + 1}/$total)"
        } else {
            if (isEnglish) "Pinned Message" else "رسالة مثبتة"
        }

    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(palette.surface)
                .clickable(onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier =
                Modifier
                    .width(3.dp)
                    .height(30.dp)
                    .clip(CircleShape)
                    .background(palette.accent),
        )
        Icon(
            imageVector = Icons.Outlined.PushPin,
            contentDescription = null,
            tint = palette.accent,
            modifier = Modifier.size(16.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = palette.accent,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
            Text(
                text = styledSnippet,
                color = palette.textSecondary,
                fontSize = 12.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (total > 1) {
            Box(
                modifier =
                    Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onNext),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.KeyboardArrowDown,
                    contentDescription = if (isEnglish) "Next pinned" else "الرسالة المثبتة التالية",
                    tint = palette.textSecondary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        if (canUnpin) {
            Box(
                modifier =
                    Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onUnpin),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = if (isEnglish) "Unpin" else "إلغاء التثبيت",
                    tint = palette.textSecondary,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun DateDividerPill(
    label: String,
    palette: ChatPalette,
) {
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            color = palette.dateDividerBg,
            shape = CircleShape,
            border = BorderStroke(0.5.dp, palette.divider),
        ) {
            Text(
                text = label,
                color = palette.dateDividerText,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun UnreadMessagesDivider(
    count: Int,
    isEnglish: Boolean,
    palette: ChatPalette,
) {
    val label =
        if (isEnglish) {
            if (count == 1) "1 unread message" else "$count unread messages"
        } else {
            if (count == 1) "رسالة واحدة غير مقروءة" else "$count رسائل غير مقروءة"
        }
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(modifier = Modifier.weight(1f).height(1.dp).background(palette.unreadDividerLine))
        Text(
            text = label,
            color = palette.accent,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
        )
        Box(modifier = Modifier.weight(1f).height(1.dp).background(palette.unreadDividerLine))
    }
}

@Composable
private fun TypingIndicatorBubble(palette: ChatPalette) {
    val infinite = rememberInfiniteTransition(label = "typingDots")
    Row(
        modifier =
            Modifier
                .padding(top = 4.dp, bottom = 2.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(palette.receivedBubble)
                .border(1.dp, palette.receivedBubbleBorder, RoundedCornerShape(18.dp))
                .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (i in 0..2) {
            val phase by infinite.animateFloat(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec =
                    infiniteRepeatable(
                        animation = tween(durationMillis = 700, delayMillis = i * 180, easing = FastOutSlowInEasing),
                        repeatMode = RepeatMode.Reverse,
                    ),
                label = "dot_$i",
            )
            Box(
                modifier =
                    Modifier
                        .size(7.dp)
                        .graphicsLayer {
                            translationY = -phase * 5.dp.toPx()
                            alpha = 0.4f + (phase * 0.6f)
                        }
                        .clip(CircleShape)
                        .background(palette.textSecondary),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DefaultMessageRowItem(
    row: ChatTimelineRow.MessageRow,
    isHighlighted: Boolean,
    searchQuery: String,
    palette: ChatPalette,
    emojiFont: FontFamily?,
    isEnglish: Boolean,
    onReplyQuoteClick: () -> Unit,
    onReactionClick: (String) -> Unit,
    onRetryClick: () -> Unit,
    onSenderClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val msg = row.message
    val isMine = msg.isMine
    val highlightColor by animateColorAsState(
        targetValue = if (isHighlighted) palette.accent else Color.Transparent,
        animationSpec = tween(durationMillis = 280),
        label = "msgHighlight",
    )

    val bubbleShape =
        RoundedCornerShape(
            topStart = 18.dp,
            topEnd = 18.dp,
            bottomStart = if (isMine || !row.isLastInGroup) 18.dp else 6.dp,
            bottomEnd = if (!isMine || !row.isLastInGroup) 18.dp else 6.dp,
        )

    val customBrush = remember(msg.bubbleColorToken) { resolveDevBubbleBrush(msg.bubbleColorToken) }
    val styledBody =
        remember(msg.text, searchQuery, emojiFont, palette.searchHighlightBg) {
            buildHighlightedEmojiText(
                rawText = msg.text,
                query = searchQuery,
                emojiFont = emojiFont,
                highlightBg = palette.searchHighlightBg,
            )
        }
    val formattedTime =
        remember(msg.sentAtMs, isEnglish) {
            ChatMessageLogic.formatMessageTime(msg.sentAtMs, isEnglish)
        }

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(top = if (row.isFirstInGroup) 6.dp else 1.dp),
        horizontalAlignment = if (isMine) Alignment.End else Alignment.Start,
    ) {
        // Sender header in groups / Community
        if (row.showSenderHeader && msg.senderName.isNotBlank()) {
            val styledSender = remember(msg.senderName, emojiFont) { AppEmojiFont.styleEmojis(msg.senderName, emojiFont) }
            Row(
                modifier =
                    Modifier
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                        .clickable(onClick = onSenderClick),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = styledSender,
                    color = palette.accent,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (msg.senderDevBadge) {
                    Icon(
                        imageVector = Icons.Outlined.AutoAwesome,
                        contentDescription = null,
                        tint = palette.gold,
                        modifier = Modifier.size(13.dp),
                    )
                }
                if (msg.senderVerified) {
                    ChatVerifiedBadgeIcon(size = 16.dp)
                }
            }
        }

        // Bubble container
        val textColor =
            when {
                msg.deleted -> palette.textSecondary
                customBrush != null -> Color.White
                isMine -> palette.sentBubbleText
                else -> palette.receivedBubbleText
            }

        Box(
            modifier =
                Modifier
                    .widthIn(max = 268.dp)
                    .then(
                        if (isHighlighted) {
                            Modifier.border(2.5.dp, highlightColor, bubbleShape)
                        } else {
                            Modifier
                        },
                    )
                    .clip(bubbleShape)
                    .then(
                        when {
                            msg.deleted ->
                                Modifier
                                    .background(palette.surface2)
                                    .border(1.dp, palette.divider, bubbleShape)
                            customBrush != null ->
                                Modifier
                                    .background(customBrush)
                                    .border(1.dp, Color.White.copy(alpha = 0.14f), bubbleShape)
                            isMine ->
                                Modifier.background(palette.sentBubbleBrush())
                            else ->
                                Modifier
                                    .background(palette.receivedBubble)
                                    .border(1.dp, palette.receivedBubbleBorder, bubbleShape)
                        },
                    )
                    .padding(horizontal = 13.dp, vertical = 9.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (msg.deleted) {
                    Text(
                        text = if (isEnglish) "This message was deleted" else "تم حذف هذه الرسالة",
                        color = palette.textSecondary,
                        fontSize = 13.5.sp,
                        fontStyle = FontStyle.Italic,
                    )
                } else {
                    // Compact inline reply quote
                    if (msg.replyQuote != null) {
                        InlineReplyQuoteCard(
                            quote = msg.replyQuote,
                            isMine = isMine,
                            palette = palette,
                            emojiFont = emojiFont,
                            onClick = onReplyQuoteClick,
                        )
                    }

                    if (msg.text.isNotEmpty()) {
                        val isJumbo =
                            remember(msg.text, msg.isTiny, msg.replyQuote) {
                                !msg.isTiny && msg.replyQuote == null && ChatMessageLogic.isJumboEmojiOnly(msg.text)
                            }
                        Text(
                            text = styledBody,
                            color = textColor,
                            fontSize = if (isJumbo) 32.sp else 14.5.sp,
                            lineHeight = if (isJumbo) 38.sp else 21.sp,
                        )
                    }
                }
            }
        }

        // Reactions row
        if (msg.reactions.isNotEmpty() && !msg.deleted) {
            FlowRow(
                modifier = Modifier.padding(top = 2.dp, start = 4.dp, end = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                msg.reactions.forEach { reaction ->
                    val styledEmoji =
                        remember(reaction.emoji, emojiFont) {
                            AppEmojiFont.styleEmojis(reaction.emoji, emojiFont)
                        }
                    Row(
                        modifier =
                            Modifier
                                .clip(CircleShape)
                                .background(if (reaction.isMine) palette.reactionMineBg else palette.reactionBg)
                                .border(
                                    1.dp,
                                    if (reaction.isMine) palette.reactionMineBorder else palette.reactionBorder,
                                    CircleShape,
                                )
                                .clickable { onReactionClick(reaction.emoji) }
                                .padding(horizontal = 7.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(text = styledEmoji, fontSize = 13.5.sp)
                        if (reaction.count > 1) {
                            Text(
                                text = reaction.count.toString(),
                                color = if (reaction.isMine) palette.accent else palette.textSecondary,
                                fontSize = 11.sp,
                                fontWeight = if (reaction.isMine) FontWeight.SemiBold else FontWeight.Normal,
                            )
                        }
                    }
                }
            }
        }

        // Timestamp + Delivery/Read checks + Delayed dot (shown on last message of group or if failed/delayed)
        if (row.isLastInGroup || msg.status == ChatMessageStatus.FAILED || msg.isDelayedDelivery) {
            Row(
                modifier = Modifier.padding(top = 3.dp, start = 6.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (msg.isDelayedDelivery) {
                    Box(
                        modifier =
                            Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(palette.red),
                    )
                }
                Text(
                    text = formattedTime,
                    color = palette.textSecondary,
                    fontSize = 11.sp,
                )
                if (isMine && !msg.deleted) {
                    MessageStatusTicks(
                        status = msg.status,
                        palette = palette,
                        onRetryClick = onRetryClick,
                    )
                }
            }
        }
    }
}

@Composable
fun InlineReplyQuoteCard(
    quote: ChatReplyQuote,
    isMine: Boolean,
    palette: ChatPalette,
    emojiFont: FontFamily?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val styledName = remember(quote.senderName, emojiFont) { AppEmojiFont.styleEmojis(quote.senderName, emojiFont) }
    val styledPreview = remember(quote.previewText, emojiFont) { AppEmojiFont.styleEmojis(quote.previewText, emojiFont) }
    val bgColor = if (isMine) palette.replySentBg else palette.replyReceivedBg
    val borderColor = if (isMine) palette.replySentBorder else palette.replyReceivedBorder
    val nameColor = if (isMine) Color.White.copy(alpha = 0.95f) else palette.accent
    val bodyColor = if (isMine) Color.White.copy(alpha = 0.85f) else palette.textSecondary

    Row(
        modifier =
            modifier
                .widthIn(min = 72.dp, max = 170.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(bgColor)
                .clickable(onClick = onClick)
                .padding(horizontal = 7.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier =
                Modifier
                    .width(2.dp)
                    .height(24.dp)
                    .clip(CircleShape)
                    .background(borderColor),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = styledName,
                color = nameColor,
                fontSize = 10.sp,
                lineHeight = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = styledPreview,
                color = bodyColor,
                fontSize = 10.sp,
                lineHeight = 12.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun MessageStatusTicks(
    status: ChatMessageStatus,
    palette: ChatPalette,
    onRetryClick: () -> Unit,
) {
    when (status) {
        ChatMessageStatus.PENDING ->
            Icon(
                imageVector = Icons.Outlined.Schedule,
                contentDescription = null,
                tint = palette.textSecondary,
                modifier = Modifier.size(13.dp),
            )

        ChatMessageStatus.SENT ->
            Icon(
                imageVector = Icons.Outlined.Check,
                contentDescription = null,
                tint = palette.textSecondary,
                modifier = Modifier.size(14.dp),
            )

        ChatMessageStatus.DELIVERED ->
            Icon(
                imageVector = Icons.Outlined.DoneAll,
                contentDescription = null,
                tint = palette.textSecondary,
                modifier = Modifier.size(14.dp),
            )

        ChatMessageStatus.READ ->
            Icon(
                imageVector = Icons.Outlined.DoneAll,
                contentDescription = null,
                tint = palette.accent,
                modifier = Modifier.size(14.dp),
            )

        ChatMessageStatus.FAILED ->
            Icon(
                imageVector = Icons.Outlined.ErrorOutline,
                contentDescription = null,
                tint = palette.red,
                modifier = Modifier.size(15.dp).clickable(onClick = onRetryClick),
            )
    }
}

@Composable
private fun ScrollToBottomButton(
    unreadCount: Int,
    palette: ChatPalette,
    onClick: () -> Unit,
) {
    Box(contentAlignment = Alignment.TopEnd) {
        Box(
            modifier =
                Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .then(
                        if (palette.isLiquidGlass) {
                            Modifier
                                .background(palette.glassCapsuleBrush())
                                .border(BorderStroke(1.dp, palette.glassBorderBrush()), CircleShape)
                        } else {
                            Modifier
                                .background(palette.surface)
                                .border(1.dp, palette.divider, CircleShape)
                        },
                    )
                    .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.KeyboardArrowDown,
                contentDescription = null,
                tint = palette.textPrimary,
                modifier = Modifier.size(22.dp),
            )
        }
        if (unreadCount > 0) {
            Box(
                modifier =
                    Modifier
                        .clip(CircleShape)
                        .background(palette.accent)
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (unreadCount > 99) "99+" else unreadCount.toString(),
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

/**
 * Slightly enlarged glowing blue verification badge matching HomeScreen & WebView specs.
 */
@Composable
fun ChatVerifiedBadgeIcon(
    size: Dp,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier =
            modifier
                .size(size)
                .drawBehind {
                    val glowRadius = this.size.maxDimension * 0.80f
                    drawCircle(
                        brush =
                            Brush.radialGradient(
                                colorStops =
                                    arrayOf(
                                        0.0f to Color(0xFF38BDF8).copy(alpha = 0.36f),
                                        0.52f to Color(0xFF1D9BF0).copy(alpha = 0.16f),
                                        1.0f to Color.Transparent,
                                    ),
                                center = center,
                                radius = glowRadius,
                            ),
                        radius = glowRadius,
                        center = center,
                    )
                    drawCircle(
                        color = Color.White,
                        radius = this.size.minDimension * 0.28f,
                        center = center,
                    )
                },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Filled.Verified,
            contentDescription = null,
            tint = Color(0xFF1D9BF0),
            modifier = Modifier.size(size),
        )
    }
}

private object ChatAvatarCache {
    private val cache = LruCache<String, ImageBitmap>(32)

    fun get(key: String): ImageBitmap? = cache.get(key)

    fun put(key: String, bmp: ImageBitmap) {
        cache.put(key, bmp)
    }
}

@Composable
private fun ChatPeerAvatar(
    name: String,
    avatarSource: String?,
    online: Boolean,
    isCommunity: Boolean,
    cosmeticFrame: String?,
    size: Dp,
    palette: ChatPalette,
) {
    val bmp by produceState<ImageBitmap?>(initialValue = avatarSource?.let { ChatAvatarCache.get(it) }, key1 = avatarSource) {
        val src = avatarSource?.trim()
        if (src.isNullOrEmpty() || isCommunity) {
            value = null
            return@produceState
        }
        ChatAvatarCache.get(src)?.let {
            value = it
            return@produceState
        }
        val decoded =
            withContext(Dispatchers.Default) {
                runCatching {
                    val bytes =
                        when {
                            src.startsWith("data:image", ignoreCase = true) -> {
                                val comma = src.indexOf(',')
                                if (comma > 0) Base64.decode(src.substring(comma + 1), Base64.DEFAULT) else null
                            }
                            src.startsWith("/") || src.startsWith("file://") -> {
                                val file = File(src.removePrefix("file://"))
                                if (file.exists()) file.readBytes() else null
                            }
                            else -> null
                        } ?: return@runCatching null
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                }.getOrNull()
            }
        if (decoded != null) ChatAvatarCache.put(src, decoded)
        value = decoded
    }

    val frameBrush =
        when (cosmeticFrame?.trim()?.lowercase()) {
            "neon_blue" -> Brush.linearGradient(listOf(Color(0xFF00D4FF), Color(0xFF0A84FF), Color(0xFF38BDF8)))
            "royal_gold" -> Brush.linearGradient(listOf(Color(0xFFFDE047), Color(0xFFF59E0B), Color(0xFFB45309)))
            "aurora" -> Brush.linearGradient(listOf(Color(0xFF34D399), Color(0xFF38BDF8), Color(0xFFA78BFA)))
            "crimson_pulse" -> Brush.linearGradient(listOf(Color(0xFFFB7185), Color(0xFFEF4444), Color(0xFFBE123C)))
            "cyber_rgb" -> Brush.linearGradient(listOf(Color(0xFF22D3EE), Color(0xFFA855F7), Color(0xFFF43F5E)))
            "emerald_ring" -> Brush.linearGradient(listOf(Color(0xFF6EE7B7), Color(0xFF10B981), Color(0xFF047857)))
            "plasma_violet" -> Brush.linearGradient(listOf(Color(0xFFC084FC), Color(0xFF8B5CF6), Color(0xFFEC4899)))
            else -> null
        }

    Box(modifier = Modifier.size(size), contentAlignment = Alignment.Center) {
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .then(
                        if (frameBrush != null && !isCommunity) {
                            Modifier.border(2.dp, frameBrush, CircleShape).padding(2.dp)
                        } else {
                            Modifier
                        },
                    )
                    .clip(CircleShape)
                    .background(
                        if (isCommunity) {
                            Brush.linearGradient(listOf(Color(0xFF0EA5E9), Color(0xFF6366F1)))
                        } else {
                            Brush.linearGradient(listOf(Color(0xFF0A84FF), Color(0xFF0066CC)))
                        },
                    ),
            contentAlignment = Alignment.Center,
        ) {
            when {
                isCommunity ->
                    Icon(
                        imageVector = Icons.Outlined.Groups,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(size * 0.55f),
                    )
                bmp != null ->
                    Image(
                        bitmap = bmp!!,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                else -> {
                    val initials = name.trim().take(2).uppercase().ifEmpty { "?" }
                    Text(
                        text = initials,
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
        if (online && !isCommunity) {
            Box(
                modifier =
                    Modifier
                        .align(Alignment.BottomEnd)
                        .size(11.dp)
                        .clip(CircleShape)
                        .background(palette.headerBackground)
                        .padding(1.5.dp)
                        .clip(CircleShape)
                        .background(palette.green),
            )
        }
    }
}

private fun buildHighlightedEmojiText(
    rawText: String,
    query: String,
    emojiFont: FontFamily?,
    highlightBg: Color,
): AnnotatedString {
    val base = AppEmojiFont.styleEmojis(rawText, emojiFont)
    val q = query.trim()
    if (q.isEmpty()) return base
    return buildAnnotatedString {
        append(base)
        var startIdx = 0
        while (startIdx < rawText.length) {
            val found = rawText.indexOf(q, startIndex = startIdx, ignoreCase = true)
            if (found < 0) break
            addStyle(
                style = SpanStyle(background = highlightBg),
                start = found,
                end = found + q.length,
            )
            startIdx = found + q.length
        }
    }
}
