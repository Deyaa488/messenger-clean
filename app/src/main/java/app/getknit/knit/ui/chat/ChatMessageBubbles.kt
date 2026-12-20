package app.getknit.knit.ui.chat

import android.graphics.BitmapFactory
import android.util.Base64
import android.util.LruCache
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Forward
import androidx.compose.material.icons.automirrored.outlined.Reply
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.getknit.knit.ui.theme.AppEmojiFont
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

val CHAT_QUICK_REACTION_EMOJIS = listOf("❤️", "😂", "😮", "😢", "😡", "👍", "🔥")

private object ChatMediaCache {
    private val cache = LruCache<String, ImageBitmap>(24)

    fun get(key: String): ImageBitmap? = cache.get(key)

    fun put(key: String, bmp: ImageBitmap) {
        cache.put(key, bmp)
    }
}

/**
 * Full-parity Phase 2 Message Row supporting:
 * - Text, Jumbo Emoji, Image (+ caption), View-Once, Voice Note (+ interactive waveform scrubber),
 *   File attachment, and Tiny Text (+ hold-to-magnify).
 * - RTL/LTR Swipe-to-Reply with spring physics, circular reply hint badge, and threshold haptics.
 * - Long-press to open [ChatMessageContextMenu] with quick reactions.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun RichMessageRowItem(
    row: ChatTimelineRow.MessageRow,
    isHighlighted: Boolean,
    searchQuery: String,
    activeVoicePlayback: ChatActiveVoicePlayback?,
    palette: ChatPalette,
    emojiFont: FontFamily?,
    isEnglish: Boolean,
    onSwipeReply: (ChatMessageItem) -> Unit,
    onLongPress: (ChatMessageItem) -> Unit,
    onReplyQuoteClick: () -> Unit,
    onReactionClick: (String) -> Unit,
    onImageClick: (ChatMessageItem) -> Unit,
    onViewOnceClick: (ChatMessageItem) -> Unit,
    onFileClick: (ChatMessageItem) -> Unit,
    onPlayPauseVoice: (ChatMessageItem) -> Unit,
    onSeekVoice: (messageId: String, positionMs: Int) -> Unit,
    onRetryClick: () -> Unit,
    onSenderClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val msg = row.message
    val isMine = msg.isMine
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    val maxDragPx = with(density) { 90.dp.toPx() }
    val activateAtPx = with(density) { 55.dp.toPx() }
    val dragOffsetPx = remember(msg.id) { Animatable(0f) }
    var crossedReplyThreshold by remember(msg.id) { mutableStateOf(false) }
    var isMagnifyingTiny by remember(msg.id) { mutableStateOf(false) }

    val highlightColor by animateColorAsState(
        targetValue = if (isHighlighted) palette.accent else Color.Transparent,
        animationSpec = tween(durationMillis = 280),
        label = "richMsgHighlight",
    )

    val bubbleShape =
        RoundedCornerShape(
            topStart = 18.dp,
            topEnd = 18.dp,
            bottomStart = if (isMine || !row.isLastInGroup) 18.dp else 6.dp,
            bottomEnd = if (!isMine || !row.isLastInGroup) 18.dp else 6.dp,
        )

    val customBrush = remember(msg.bubbleColorToken) { resolveDevBubbleBrush(msg.bubbleColorToken) }
    val formattedTime =
        remember(msg.sentAtMs, isEnglish) {
            ChatMessageLogic.formatMessageTime(msg.sentAtMs, isEnglish)
        }

    val isImageOnlyContainer =
        !msg.deleted && !msg.viewOnce && msg.type == ChatMessageType.IMAGE
    val isTinyMode =
        !msg.deleted && msg.isTiny && msg.type == ChatMessageType.TEXT

    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(top = if (row.isFirstInGroup) 6.dp else 1.dp)
                .then(
                    if (!msg.deleted) {
                        Modifier.pointerInput(msg.id, isMine, isRtl) {
                            detectHorizontalDragGestures(
                                onDragStart = { crossedReplyThreshold = false },
                                onHorizontalDrag = { _, dragAmount ->
                                    val nextRaw = dragOffsetPx.value + dragAmount
                                    val res =
                                        ChatMessageLogic.computeSwipeReply(
                                            isSent = isMine,
                                            isRtl = isRtl,
                                            dx = nextRaw,
                                            maxDrag = maxDragPx,
                                            activateAt = activateAtPx,
                                        )
                                    if (res.willReply && !crossedReplyThreshold) {
                                        crossedReplyThreshold = true
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    } else if (!res.willReply && crossedReplyThreshold) {
                                        crossedReplyThreshold = false
                                    }
                                    scope.launch { dragOffsetPx.snapTo(res.visualDx) }
                                },
                                onDragEnd = {
                                    val trigger = crossedReplyThreshold
                                    crossedReplyThreshold = false
                                    scope.launch {
                                        dragOffsetPx.animateTo(
                                            targetValue = 0f,
                                            animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
                                        )
                                    }
                                    if (trigger) onSwipeReply(msg)
                                },
                                onDragCancel = {
                                    crossedReplyThreshold = false
                                    scope.launch {
                                        dragOffsetPx.animateTo(
                                            targetValue = 0f,
                                            animationSpec = spring(stiffness = Spring.StiffnessMedium),
                                        )
                                    }
                                },
                            )
                        }
                    } else {
                        Modifier
                    },
                ),
    ) {
        // Circular swipe-to-reply hint icon (appears behind the dragged bubble)
        val swipeProgress = (kotlin.math.abs(dragOffsetPx.value) / activateAtPx).coerceIn(0f, 1f)
        if (swipeProgress > 0.05f) {
            Box(
                modifier =
                    Modifier
                        .align(if (isMine) Alignment.CenterEnd else Alignment.CenterStart)
                        .padding(horizontal = 8.dp)
                        .size(30.dp)
                        .graphicsLayer {
                            val s = 0.45f + (swipeProgress * 0.55f)
                            scaleX = s
                            scaleY = s
                            alpha = swipeProgress
                        }
                        .clip(CircleShape)
                        .background(palette.accent),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.Reply,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(16.dp),
                )
            }
        }

        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .graphicsLayer { translationX = dragOffsetPx.value },
            horizontalAlignment = if (isMine) Alignment.End else Alignment.Start,
        ) {
            // Sender header in Groups / Community
            if (row.showSenderHeader && msg.senderName.isNotBlank()) {
                val styledSender =
                    remember(msg.senderName, emojiFont) {
                        AppEmojiFont.styleEmojis(msg.senderName, emojiFont)
                    }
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

            // Bubble Container
            val tinyPaddingH by animateDpAsState(
                targetValue = if (isMagnifyingTiny) 12.dp else 9.dp,
                animationSpec = tween(180),
                label = "tinyPadH",
            )
            val tinyPaddingV by animateDpAsState(
                targetValue = if (isMagnifyingTiny) 8.dp else 5.dp,
                animationSpec = tween(180),
                label = "tinyPadV",
            )
            val effectiveShape = if (isImageOnlyContainer) RoundedCornerShape(16.dp) else bubbleShape

            val bubbleBackgroundModifier =
                when {
                    msg.deleted ->
                        Modifier
                            .background(palette.surface2)
                            .border(1.dp, palette.divider, effectiveShape)
                    isTinyMode && !isMagnifyingTiny ->
                        Modifier
                            .background(if (isMine) palette.tinySentBg else palette.tinyReceivedBg)
                            .border(
                                1.dp,
                                if (isMine) palette.tinySentBorder else palette.tinyReceivedBorder,
                                effectiveShape,
                            )
                    isTinyMode && isMagnifyingTiny ->
                        Modifier
                            .then(
                                if (isMine) {
                                    Modifier.background(palette.sentBubbleBrush())
                                } else {
                                    Modifier.background(palette.receivedBubble)
                                },
                            )
                            .border(2.dp, palette.accent, effectiveShape)
                    customBrush != null ->
                        Modifier
                            .background(customBrush)
                            .border(1.dp, Color.White.copy(alpha = 0.14f), effectiveShape)
                    isMine ->
                        Modifier.background(palette.sentBubbleBrush())
                    else ->
                        Modifier
                            .background(palette.receivedBubble)
                            .border(1.dp, palette.receivedBubbleBorder, effectiveShape)
                }

            val textColor =
                when {
                    msg.deleted -> palette.textSecondary
                    isTinyMode && !isMagnifyingTiny -> if (isMine) palette.tinySentText else palette.tinyReceivedText
                    isTinyMode && isMagnifyingTiny -> if (isMine) Color.White else palette.receivedBubbleText
                    customBrush != null -> Color.White
                    isMine -> palette.sentBubbleText
                    else -> palette.receivedBubbleText
                }

            Box(
                modifier =
                    Modifier
                        .widthIn(max = if (isImageOnlyContainer) 280.dp else 268.dp)
                        .then(
                            if (isHighlighted) {
                                Modifier.border(2.5.dp, highlightColor, effectiveShape)
                            } else {
                                Modifier
                            },
                        )
                        .clip(effectiveShape)
                        .then(bubbleBackgroundModifier)
                        .then(
                            if (isTinyMode) {
                                Modifier.pointerInput(msg.id) {
                                    detectTapGestures(
                                        onPress = {
                                            isMagnifyingTiny = true
                                            tryAwaitRelease()
                                            isMagnifyingTiny = false
                                        },
                                        onLongPress = {
                                            isMagnifyingTiny = false
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            onLongPress(msg)
                                        },
                                    )
                                }
                            } else {
                                Modifier.combinedClickable(
                                    onClick = {
                                        when {
                                            msg.deleted -> Unit
                                            msg.viewOnce -> onViewOnceClick(msg)
                                            msg.type == ChatMessageType.IMAGE -> onImageClick(msg)
                                            msg.type == ChatMessageType.FILE -> onFileClick(msg)
                                            else -> Unit
                                        }
                                    },
                                    onLongClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        onLongPress(msg)
                                    },
                                )
                            },
                        )
                        .padding(
                            horizontal =
                                when {
                                    isImageOnlyContainer -> 3.dp
                                    isTinyMode -> tinyPaddingH
                                    else -> 13.dp
                                },
                            vertical =
                                when {
                                    isImageOnlyContainer -> 3.dp
                                    isTinyMode -> tinyPaddingV
                                    else -> 9.dp
                                },
                        ),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    when {
                        msg.deleted -> {
                            Text(
                                text = if (isEnglish) "This message was deleted" else "تم حذف هذه الرسالة",
                                color = palette.textSecondary,
                                fontSize = 13.5.sp,
                                fontStyle = FontStyle.Italic,
                            )
                        }

                        msg.viewOnce -> {
                            if (msg.replyQuote != null) {
                                InlineReplyQuoteCard(
                                    quote = msg.replyQuote,
                                    isMine = isMine,
                                    palette = palette,
                                    emojiFont = emojiFont,
                                    onClick = onReplyQuoteClick,
                                )
                            }
                            ViewOnceBubbleContent(
                                viewed = msg.viewed,
                                isMine = isMine,
                                isEnglish = isEnglish,
                                textColor = textColor,
                            )
                        }

                        msg.type == ChatMessageType.IMAGE -> {
                            if (msg.replyQuote != null) {
                                Box(modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)) {
                                    InlineReplyQuoteCard(
                                        quote = msg.replyQuote,
                                        isMine = isMine,
                                        palette = palette,
                                        emojiFont = emojiFont,
                                        onClick = onReplyQuoteClick,
                                    )
                                }
                            }
                            ImageBubbleContent(
                                message = msg,
                                searchQuery = searchQuery,
                                palette = palette,
                                emojiFont = emojiFont,
                                textColor = textColor,
                            )
                        }

                        msg.type == ChatMessageType.VOICE -> {
                            if (msg.replyQuote != null) {
                                InlineReplyQuoteCard(
                                    quote = msg.replyQuote,
                                    isMine = isMine,
                                    palette = palette,
                                    emojiFont = emojiFont,
                                    onClick = onReplyQuoteClick,
                                )
                            }
                            VoiceNoteBubbleContent(
                                message = msg,
                                isMine = isMine,
                                playback = activeVoicePlayback?.takeIf { it.messageId == msg.id },
                                palette = palette,
                                textColor = textColor,
                                onPlayPause = { onPlayPauseVoice(msg) },
                                onSeek = { targetMs -> onSeekVoice(msg.id, targetMs) },
                            )
                        }

                        msg.type == ChatMessageType.FILE -> {
                            if (msg.replyQuote != null) {
                                InlineReplyQuoteCard(
                                    quote = msg.replyQuote,
                                    isMine = isMine,
                                    palette = palette,
                                    emojiFont = emojiFont,
                                    onClick = onReplyQuoteClick,
                                )
                            }
                            FileBubbleContent(
                                message = msg,
                                isMine = isMine,
                                palette = palette,
                                textColor = textColor,
                            )
                        }

                        else -> {
                            if (msg.replyQuote != null) {
                                InlineReplyQuoteCard(
                                    quote = msg.replyQuote,
                                    isMine = isMine,
                                    palette = palette,
                                    emojiFont = emojiFont,
                                    onClick = onReplyQuoteClick,
                                )
                            }
                            val styledBody =
                                remember(msg.text, searchQuery, emojiFont, palette.searchHighlightBg) {
                                    buildSearchHighlightedEmoji(
                                        rawText = msg.text,
                                        query = searchQuery,
                                        emojiFont = emojiFont,
                                        highlightBg = palette.searchHighlightBg,
                                    )
                                }
                            if (isTinyMode) {
                                val targetSp by animateFloatAsState(
                                    targetValue =
                                        if (isMagnifyingTiny) {
                                            14f
                                        } else {
                                            ChatMessageLogic.tinyScaleToSp(msg.tinyScale)
                                        },
                                    animationSpec = tween(180),
                                    label = "tinyFontSize",
                                )
                                Text(
                                    text = styledBody,
                                    color = textColor,
                                    fontSize = targetSp.sp,
                                    lineHeight = (targetSp * 1.35f).sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            } else {
                                val isJumbo =
                                    remember(msg.text, msg.replyQuote) {
                                        msg.replyQuote == null && ChatMessageLogic.isJumboEmojiOnly(msg.text)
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

            // Timestamp + Status Ticks + Delayed dot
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
}

@Composable
private fun ImageBubbleContent(
    message: ChatMessageItem,
    searchQuery: String,
    palette: ChatPalette,
    emojiFont: FontFamily?,
    textColor: Color,
) {
    val src = message.mediaData
    val bmp by produceState<ImageBitmap?>(initialValue = src?.let { ChatMediaCache.get(it) }, key1 = src) {
        if (src.isNullOrBlank()) {
            value = null
            return@produceState
        }
        ChatMediaCache.get(src)?.let {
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
                                val f = File(src.removePrefix("file://"))
                                if (f.exists()) f.readBytes() else null
                            }
                            else -> null
                        } ?: return@runCatching null
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                }.getOrNull()
            }
        if (decoded != null) ChatMediaCache.put(src, decoded)
        value = decoded
    }

    Column {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 140.dp, max = 320.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(palette.surface2),
            contentAlignment = Alignment.Center,
        ) {
            if (bmp != null) {
                Image(
                    bitmap = bmp!!,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp),
                )
            } else {
                Icon(
                    imageVector = Icons.Outlined.Image,
                    contentDescription = null,
                    tint = palette.textSecondary,
                    modifier = Modifier.size(36.dp),
                )
            }
        }
        if (message.text.isNotBlank()) {
            val styledCaption =
                remember(message.text, searchQuery, emojiFont, palette.searchHighlightBg) {
                    buildSearchHighlightedEmoji(
                        rawText = message.text,
                        query = searchQuery,
                        emojiFont = emojiFont,
                        highlightBg = palette.searchHighlightBg,
                    )
                }
            Text(
                text = styledCaption,
                color = textColor,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            )
        }
    }
}

@Composable
private fun ViewOnceBubbleContent(
    viewed: Boolean,
    isMine: Boolean,
    isEnglish: Boolean,
    textColor: Color,
) {
    val label =
        if (viewed) {
            if (isEnglish) "Opened" else "تمت المشاهدة"
        } else {
            if (isEnglish) "Photo • View once" else "صورة للعرض مرة واحدة"
        }
    Row(
        modifier =
            Modifier
                .widthIn(min = 170.dp)
                .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier =
                Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(
                        if (isMine) Color.White.copy(alpha = if (viewed) 0.14f else 0.24f)
                        else Color(0xFF0A84FF).copy(alpha = if (viewed) 0.10f else 0.18f),
                    ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (viewed) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                contentDescription = null,
                tint = textColor.copy(alpha = if (viewed) 0.55f else 1f),
                modifier = Modifier.size(18.dp),
            )
        }
        Text(
            text = label,
            color = textColor.copy(alpha = if (viewed) 0.60f else 1f),
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Medium,
            fontStyle = if (viewed) FontStyle.Italic else FontStyle.Normal,
        )
    }
}

@Composable
private fun VoiceNoteBubbleContent(
    message: ChatMessageItem,
    isMine: Boolean,
    playback: ChatActiveVoicePlayback?,
    palette: ChatPalette,
    textColor: Color,
    onPlayPause: () -> Unit,
    onSeek: (Int) -> Unit,
) {
    val totalMs =
        when {
            playback != null && playback.durationMs > 0 -> playback.durationMs
            message.voiceDurationMs > 0 -> message.voiceDurationMs
            else -> (message.voiceDurationSec.coerceAtLeast(1)) * 1000
        }
    val isPlaying = playback?.isPlaying == true
    val liveProgress =
        if (playback != null && totalMs > 0) {
            (playback.positionMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
    var scrubbingFraction by remember(message.id) { mutableStateOf<Float?>(null) }
    val displayFraction = scrubbingFraction ?: liveProgress

    val peaks =
        remember(message.id, message.voicePeaks) {
            if (message.voicePeaks.isNotEmpty()) {
                message.voicePeaks.take(28)
            } else {
                ChatMessageLogic.generateFallbackVoicePeaks(message.id, count = 28)
            }
        }

    val pulse =
        if (isPlaying) {
            val inf = rememberInfiniteTransition(label = "voiceBar")
            inf.animateFloat(
                initialValue = 0.88f,
                targetValue = 1.16f,
                animationSpec = infiniteRepeatable(tween(650, easing = FastOutSlowInEasing), RepeatMode.Reverse),
                label = "headScale",
            ).value
        } else {
            1f
        }

    val displaySec =
        if (playback != null && (isPlaying || playback.positionMs > 0)) {
            (playback.positionMs / 1000)
        } else {
            (totalMs / 1000)
        }

    Row(
        modifier =
            Modifier
                .widthIn(min = 216.dp, max = 256.dp)
                .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // 38.dp Play/Pause circular button
        Box(
            modifier =
                Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(if (isMine) Color.White.copy(alpha = 0.22f) else palette.accent)
                    .clickable(onClick = onPlayPause),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(20.dp),
            )
        }

        // Interactive waveform scrubber
        var waveWidthPx by remember { mutableFloatStateOf(1f) }
        Row(
            modifier =
                Modifier
                    .weight(1f)
                    .height(28.dp)
                    .pointerInput(message.id, totalMs) {
                        detectTapGestures { offset ->
                            val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                            onSeek((frac * totalMs).toInt())
                        }
                    }
                    .pointerInput(message.id, totalMs) {
                        detectHorizontalDragGestures(
                            onDragStart = { offset ->
                                waveWidthPx = size.width.coerceAtLeast(1).toFloat()
                                scrubbingFraction = (offset.x / waveWidthPx).coerceIn(0f, 1f)
                            },
                            onHorizontalDrag = { change, _ ->
                                scrubbingFraction = (change.position.x / waveWidthPx).coerceIn(0f, 1f)
                            },
                            onDragEnd = {
                                val target = scrubbingFraction
                                scrubbingFraction = null
                                if (target != null) onSeek((target * totalMs).toInt())
                            },
                            onDragCancel = { scrubbingFraction = null },
                        )
                    },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            val headIdx = (displayFraction * peaks.size).toInt().coerceIn(0, (peaks.size - 1).coerceAtLeast(0))
            peaks.forEachIndexed { idx, amp ->
                val isPlayed = idx <= headIdx && displayFraction > 0f
                val isHead = isPlaying && idx == headIdx
                val barHeightFraction = amp.coerceIn(0.18f, 1f)
                Box(
                    modifier =
                        Modifier
                            .weight(1f)
                            .fillMaxHeight(barHeightFraction)
                            .graphicsLayer {
                                scaleY = if (isHead) pulse else 1f
                            }
                            .clip(CircleShape)
                            .background(textColor.copy(alpha = if (isPlayed) 0.96f else 0.34f)),
                )
            }
        }

        Text(
            text = ChatMessageLogic.formatVoiceDuration(displaySec),
            color = textColor.copy(alpha = 0.85f),
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun FileBubbleContent(
    message: ChatMessageItem,
    isMine: Boolean,
    palette: ChatPalette,
    textColor: Color,
) {
    Row(
        modifier =
            Modifier
                .widthIn(min = 180.dp)
                .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier =
                Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (isMine) Color.White.copy(alpha = 0.20f) else palette.surface2),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.Description,
                contentDescription = null,
                tint = if (isMine) Color.White else palette.accent,
                modifier = Modifier.size(22.dp),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = message.fileName?.takeIf { it.isNotBlank() } ?: "Document",
                color = textColor,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = ChatMessageLogic.formatFileSize(message.fileSizeBytes),
                color = textColor.copy(alpha = 0.72f),
                fontSize = 11.sp,
            )
        }
        Icon(
            imageVector = Icons.Outlined.Download,
            contentDescription = null,
            tint = textColor.copy(alpha = 0.8f),
            modifier = Modifier.size(18.dp),
        )
    }
}

/**
 * Floating message context menu with quick Apple Color Emoji reactions bar
 * and full parity actions mirroring `showMsgContextMenu` in `index.html`.
 */
@Composable
fun ChatMessageContextMenu(
    message: ChatMessageItem?,
    canPin: Boolean,
    isPinned: Boolean,
    palette: ChatPalette,
    emojiFont: FontFamily?,
    isEnglish: Boolean,
    onDismiss: () -> Unit,
    onToggleReaction: (messageId: String, emoji: String) -> Unit,
    onReply: (ChatMessageItem) -> Unit,
    onForward: (ChatMessageItem) -> Unit,
    onTogglePin: (ChatMessageItem) -> Unit,
    onCopy: (ChatMessageItem) -> Unit,
    onSaveAttachment: (ChatMessageItem) -> Unit,
    onInfo: (ChatMessageItem) -> Unit,
    onDeleteForEveryone: (ChatMessageItem) -> Unit,
    onDeleteForMe: (ChatMessageItem) -> Unit,
) {
    AnimatedVisibility(
        visible = message != null,
        enter = fadeIn(tween(150)) + scaleIn(tween(180), initialScale = 0.92f),
        exit = fadeOut(tween(120)) + scaleOut(tween(120), targetScale = 0.94f),
    ) {
        val msg = message ?: return@AnimatedVisibility
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = if (palette.isDark) 0.56f else 0.32f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss,
                    ),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier =
                    Modifier
                        .widthIn(min = 240.dp, max = 300.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        ),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // Quick Reactions Pill (hidden for deleted messages)
                if (!msg.deleted) {
                    val myEmojis = remember(msg.reactions) { msg.reactions.filter { it.isMine }.map { it.emoji }.toSet() }
                    Row(
                        modifier =
                            Modifier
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
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CHAT_QUICK_REACTION_EMOJIS.forEach { emoji ->
                            val isActive = emoji in myEmojis
                            val styled = remember(emoji, emojiFont) { AppEmojiFont.styleEmojis(emoji, emojiFont) }
                            Box(
                                modifier =
                                    Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(if (isActive) palette.reactionMineBg else Color.Transparent)
                                        .clickable {
                                            onToggleReaction(msg.id, emoji)
                                            onDismiss()
                                        },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(text = styled, fontSize = 21.sp)
                            }
                        }
                    }
                }

                // Action Sheet Card
                Column(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .then(
                                if (palette.isLiquidGlass) {
                                    Modifier
                                        .background(palette.glassCapsuleBrush())
                                        .border(BorderStroke(1.dp, palette.glassBorderBrush()), RoundedCornerShape(18.dp))
                                } else {
                                    Modifier
                                        .background(palette.surface)
                                        .border(1.dp, palette.divider, RoundedCornerShape(18.dp))
                                },
                            )
                            .padding(vertical = 6.dp),
                ) {
                    if (!msg.deleted) {
                        ContextMenuActionRow(
                            label = if (isEnglish) "Reply" else "رد",
                            icon = Icons.AutoMirrored.Outlined.Reply,
                            color = palette.textPrimary,
                            onClick = { onReply(msg); onDismiss() },
                        )
                        if (!msg.viewOnce) {
                            ContextMenuActionRow(
                                label = if (isEnglish) "Forward" else "إرسال إلى",
                                icon = Icons.AutoMirrored.Outlined.Forward,
                                color = palette.textPrimary,
                                onClick = { onForward(msg); onDismiss() },
                            )
                        }
                        if (canPin) {
                            ContextMenuActionRow(
                                label =
                                    if (isPinned) {
                                        if (isEnglish) "Unpin Message" else "إلغاء التثبيت"
                                    } else {
                                        if (isEnglish) "Pin Message" else "تثبيت الرسالة"
                                    },
                                icon = Icons.Outlined.PushPin,
                                color = palette.textPrimary,
                                onClick = { onTogglePin(msg); onDismiss() },
                            )
                        }
                        if ((msg.type == ChatMessageType.IMAGE || msg.type == ChatMessageType.FILE) && !msg.viewOnce) {
                            ContextMenuActionRow(
                                label = if (isEnglish) "Save Attachment" else "حفظ المرفق في الهاتف",
                                icon = Icons.Outlined.Download,
                                color = palette.textPrimary,
                                onClick = { onSaveAttachment(msg); onDismiss() },
                            )
                        } else if (msg.text.isNotBlank()) {
                            ContextMenuActionRow(
                                label = if (isEnglish) "Copy" else "نسخ",
                                icon = Icons.Outlined.ContentCopy,
                                color = palette.textPrimary,
                                onClick = { onCopy(msg); onDismiss() },
                            )
                        }
                    }

                    ContextMenuActionRow(
                        label = if (isEnglish) "Info" else "معلومات",
                        icon = Icons.Outlined.Info,
                        color = palette.textPrimary,
                        onClick = { onInfo(msg); onDismiss() },
                    )

                    HorizontalDivider(
                        color = palette.divider,
                        modifier = Modifier.padding(vertical = 4.dp),
                    )

                    if (!msg.deleted && msg.isMine) {
                        ContextMenuActionRow(
                            label = if (isEnglish) "Delete for Everyone" else "حذف لدى الجميع",
                            icon = Icons.Outlined.DeleteOutline,
                            color = palette.red,
                            onClick = { onDeleteForEveryone(msg); onDismiss() },
                        )
                    }
                    ContextMenuActionRow(
                        label = if (isEnglish) "Delete for Me" else "حذف من جهازي",
                        icon = Icons.Outlined.DeleteOutline,
                        color = palette.red,
                        onClick = { onDeleteForMe(msg); onDismiss() },
                    )
                }
            }
        }
    }
}

@Composable
private fun ContextMenuActionRow(
    label: String,
    icon: ImageVector,
    color: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(19.dp),
        )
        Text(
            text = label,
            color = color,
            fontSize = 14.5.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
fun ChatMessageInfoDialog(
    message: ChatMessageItem?,
    palette: ChatPalette,
    isEnglish: Boolean,
    onDismiss: () -> Unit,
) {
    if (message == null) return
    val statusLabel =
        when (message.status) {
            ChatMessageStatus.PENDING -> if (isEnglish) "Pending" else "قيد الإرسال"
            ChatMessageStatus.SENT -> if (isEnglish) "Sent" else "تم الإرسال"
            ChatMessageStatus.DELIVERED -> if (isEnglish) "Delivered" else "تم الاستلام"
            ChatMessageStatus.READ -> if (isEnglish) "Read" else "تمت القراءة"
            ChatMessageStatus.FAILED -> if (isEnglish) "Failed" else "فشل الإرسال"
        }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surface,
        titleContentColor = palette.textPrimary,
        textContentColor = palette.textSecondary,
        title = {
            Text(
                text = if (isEnglish) "Message Info" else "معلومات الرسالة",
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text =
                        (if (isEnglish) "Sender: " else "المرسل: ") +
                            (message.senderName.ifBlank { if (message.isMine) (if (isEnglish) "You" else "أنت") else message.senderId }),
                    fontSize = 13.5.sp,
                )
                Text(
                    text =
                        (if (isEnglish) "Sent at: " else "وقت الإرسال: ") +
                            ChatMessageLogic.formatMessageTime(message.sentAtMs, isEnglish),
                    fontSize = 13.5.sp,
                )
                if (message.arrivedAtMs != null && message.arrivedAtMs > 0L) {
                    Text(
                        text =
                            (if (isEnglish) "Arrived at: " else "وقت الوصول: ") +
                                ChatMessageLogic.formatMessageTime(message.arrivedAtMs, isEnglish),
                        fontSize = 13.5.sp,
                    )
                }
                Text(
                    text = (if (isEnglish) "Status: " else "الحالة: ") + statusLabel,
                    fontSize = 13.5.sp,
                )
                if (message.fileSizeBytes > 0L) {
                    Text(
                        text =
                            (if (isEnglish) "Size: " else "الحجم: ") +
                                ChatMessageLogic.formatFileSize(message.fileSizeBytes),
                        fontSize = 13.5.sp,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = if (isEnglish) "Close" else "إغلاق",
                    color = palette.accent,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        },
    )
}

private fun buildSearchHighlightedEmoji(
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
