package app.getknit.knit.ui.chat

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FormatSize
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.SentimentSatisfied
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.VolumeOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.getknit.knit.ui.theme.AppEmojiFont
import app.getknit.knit.ui.theme.EmojiVisualTransformation

data class ChatPendingAttachment(
    val name: String,
    val sizeBytes: Long,
    val isImage: Boolean,
    val viewOnce: Boolean = false,
)

enum class ChatVoiceRecorderMode {
    IDLE,
    RECORDING,
    PAUSED,
    PREVIEW,
}

data class ChatVoiceRecorderState(
    val mode: ChatVoiceRecorderMode = ChatVoiceRecorderMode.IDLE,
    val elapsedSec: Int = 0,
    val isLocked: Boolean = false,
    val previewPlaying: Boolean = false,
    val previewProgress: Float = 0f,
    val previewDurationSec: Int = 0,
)

data class ChatComposerState(
    val text: String = "",
    val replyTo: ChatReplyQuote? = null,
    val pendingAttachment: ChatPendingAttachment? = null,
    val isTinyMode: Boolean = false,
    val tinyScale: Int = 60,
    val activeDevBubbleColor: String? = null,
    val toolsSheetOpen: Boolean = false,
    val emojiPickerOpen: Boolean = false,
    val voiceState: ChatVoiceRecorderState = ChatVoiceRecorderState(),
    val isCommunityMuted: Boolean = false,
    val communityMuteNotice: String = "",
    val devBubbleToolsEnabled: Boolean = false,
) {
    val canSend: Boolean
        get() = text.isNotBlank() || pendingAttachment != null
}

/**
 * Full-parity Phase 3 Native Jetpack Compose Chat Composer mirroring `#composer` in `index.html`:
 * - Animated Reply, Attachment (+ View Once chip), Tiny Mode (+ size tag), Dev Bubble Color, and Community Mute bars.
 * - Animated 5-tile rising/dropping Tools Drawer (`#composerToolsSheet`) with rotating `+` icon.
 * - Liquid Glass floating pill + Apple Color Emoji `EmojiVisualTransformation` in input.
 * - Full Voice Recording (`#voiceRecordBar` + `#voiceLockPill`) and Preview (`#voicePreviewBar`) bars.
 * - Integrated rising [ChatEmojiPickerPanel].
 */
@Composable
fun ChatComposerContainer(
    composer: ChatComposerState,
    palette: ChatPalette,
    emojiFont: FontFamily?,
    emojiVisualTransform: EmojiVisualTransformation,
    isEnglish: Boolean,
    onTextChange: (String) -> Unit,
    onSend: () -> Unit,
    onToggleEmojiPicker: () -> Unit,
    onToggleToolsSheet: () -> Unit,
    onCancelReply: () -> Unit,
    onToggleViewOnce: () -> Unit,
    onCancelAttachment: () -> Unit,
    onCycleTinyScale: () -> Unit,
    onDisableTinyMode: () -> Unit,
    onClearDevBubbleColor: () -> Unit,
    onPickCamera: () -> Unit,
    onPickPhoto: () -> Unit,
    onPickFile: () -> Unit,
    onToggleTinyMode: () -> Unit,
    onOpenDevBubbleColorSheet: () -> Unit,
    onStartVoiceRecord: () -> Unit,
    onPauseResumeVoiceRecord: () -> Unit,
    onStopVoiceRecordToPreview: () -> Unit,
    onCancelVoiceRecord: () -> Unit,
    onSendVoiceRecord: () -> Unit,
    onToggleVoicePreviewPlay: () -> Unit,
    onSeekVoicePreview: (Float) -> Unit,
    onDeleteVoicePreview: () -> Unit,
    onSendVoicePreview: () -> Unit,
    onSelectEmoji: (String) -> Unit,
    onEmojiBackspace: () -> Unit,
    onInputFocused: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .background(if (palette.isLiquidGlass) Color.Transparent else palette.headerBackground)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // 1. Community Mute Banner
            AnimatedVisibility(
                visible = composer.isCommunityMuted,
                enter = fadeIn(tween(180)) + expandVertically(tween(200)),
                exit = fadeOut(tween(140)) + shrinkVertically(tween(160)),
            ) {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.red.copy(alpha = 0.14f))
                            .border(1.dp, palette.red.copy(alpha = 0.32f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.VolumeOff,
                        contentDescription = null,
                        tint = palette.red,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text =
                            composer.communityMuteNotice.ifBlank {
                                if (isEnglish) "You are muted in Community" else "تم كتمك مؤقتاً في المجتمع"
                            },
                        color = palette.red,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            // 2. Reply Preview Bar
            AnimatedVisibility(
                visible = composer.replyTo != null,
                enter = fadeIn(tween(180)) + expandVertically(tween(220)),
                exit = fadeOut(tween(140)) + shrinkVertically(tween(160)),
            ) {
                val reply = composer.replyTo
                if (reply != null) {
                    val styledSender = remember(reply.senderName, emojiFont) { AppEmojiFont.styleEmojis(reply.senderName, emojiFont) }
                    val styledText = remember(reply.previewText, emojiFont) { AppEmojiFont.styleEmojis(reply.previewText, emojiFont) }
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .then(composerFloatingBarModifier(palette, RoundedCornerShape(12.dp)))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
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
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = styledSender,
                                color = palette.accent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = styledText,
                                color = palette.textSecondary,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Box(
                            modifier =
                                Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .clickable(onClick = onCancelReply),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = null,
                                tint = palette.textSecondary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }

            // 3. Attachment Preview Bar (+ View Once chip)
            AnimatedVisibility(
                visible = composer.pendingAttachment != null,
                enter = fadeIn(tween(180)) + expandVertically(tween(220)),
                exit = fadeOut(tween(140)) + shrinkVertically(tween(160)),
            ) {
                val att = composer.pendingAttachment
                if (att != null) {
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .then(composerFloatingBarModifier(palette, RoundedCornerShape(12.dp)))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier =
                                Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(palette.accent.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (att.isImage) Icons.Outlined.Image else Icons.Outlined.Description,
                                contentDescription = null,
                                tint = palette.accent,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = att.name,
                                color = palette.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = ChatMessageLogic.formatFileSize(att.sizeBytes),
                                color = palette.textSecondary,
                                fontSize = 11.sp,
                            )
                        }
                        if (att.isImage) {
                            Row(
                                modifier =
                                    Modifier
                                        .clip(CircleShape)
                                        .background(if (att.viewOnce) palette.accent else palette.surface)
                                        .border(
                                            1.dp,
                                            if (att.viewOnce) palette.accent else palette.divider,
                                            CircleShape,
                                        )
                                        .clickable(onClick = onToggleViewOnce)
                                        .padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = if (att.viewOnce) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                    contentDescription = null,
                                    tint = if (att.viewOnce) Color.White else palette.textSecondary,
                                    modifier = Modifier.size(13.dp),
                                )
                                Text(
                                    text = if (isEnglish) "1x" else "مرة واحدة",
                                    color = if (att.viewOnce) Color.White else palette.textSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                        Box(
                            modifier =
                                Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .clickable(onClick = onCancelAttachment),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = null,
                                tint = palette.textSecondary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }

            // 4. Tiny Text Mode Bar
            AnimatedVisibility(
                visible = composer.isTinyMode,
                enter = fadeIn(tween(180)) + expandVertically(tween(200)),
                exit = fadeOut(tween(140)) + shrinkVertically(tween(160)),
            ) {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.accent.copy(alpha = 0.12f))
                            .border(1.dp, palette.accent.copy(alpha = 0.30f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.FormatSize,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = if (isEnglish) "Tiny text mode" else "وضع النص المصغّر",
                        color = palette.accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    Box(
                        modifier =
                            Modifier
                                .clip(CircleShape)
                                .background(palette.accent)
                                .clickable(onClick = onCycleTinyScale)
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = "${composer.tinyScale}%",
                            color = Color.White,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Box(
                        modifier =
                            Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .clickable(onClick = onDisableTinyMode),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }

            // 5. Developer Active Bubble Color Bar
            AnimatedVisibility(
                visible = !composer.activeDevBubbleColor.isNullOrBlank(),
                enter = fadeIn(tween(180)) + expandVertically(tween(200)),
                exit = fadeOut(tween(140)) + shrinkVertically(tween(160)),
            ) {
                val colorBrush = remember(composer.activeDevBubbleColor) { resolveDevBubbleBrush(composer.activeDevBubbleColor) }
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.surface2)
                            .border(1.dp, palette.divider, RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier =
                            Modifier
                                .size(16.dp)
                                .clip(CircleShape)
                                .background(colorBrush ?: SolidColor(palette.accent))
                                .border(1.5.dp, Color.White.copy(alpha = 0.4f), CircleShape),
                    )
                    Text(
                        text =
                            (if (isEnglish) "Bubble style: " else "لون الفقاعة: ") +
                                composer.activeDevBubbleColor.orEmpty(),
                        color = palette.textPrimary,
                        fontSize = 12.sp,
                        modifier = Modifier.weight(1f),
                    )
                    Box(
                        modifier =
                            Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .clickable(onClick = onClearDevBubbleColor),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = null,
                            tint = palette.textSecondary,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
            }

            // 6. Rising/Dropping Tools Drawer (#composerToolsSheet)
            AnimatedVisibility(
                visible = composer.toolsSheetOpen && composer.voiceState.mode == ChatVoiceRecorderMode.IDLE,
                enter = fadeIn(tween(180)) + expandVertically(tween(200), expandFrom = Alignment.Bottom),
                exit = fadeOut(tween(140)) + shrinkVertically(tween(160), shrinkTowards = Alignment.Bottom),
            ) {
                ComposerToolsSheet(
                    isTinyActive = composer.isTinyMode,
                    showDevBubbleTool = composer.devBubbleToolsEnabled,
                    palette = palette,
                    isEnglish = isEnglish,
                    onCamera = onPickCamera,
                    onPhoto = onPickPhoto,
                    onFile = onPickFile,
                    onTiny = onToggleTinyMode,
                    onDevBubble = onOpenDevBubbleColorSheet,
                )
            }

            // 7. Main Bottom Row: Voice Recording Bar / Voice Preview Bar / Standard Composer Row
            when (composer.voiceState.mode) {
                ChatVoiceRecorderMode.RECORDING,
                ChatVoiceRecorderMode.PAUSED,
                -> {
                    VoiceRecordingBar(
                        voiceState = composer.voiceState,
                        palette = palette,
                        isEnglish = isEnglish,
                        onCancel = onCancelVoiceRecord,
                        onPauseResume = onPauseResumeVoiceRecord,
                        onStopToPreview = onStopVoiceRecordToPreview,
                        onSend = onSendVoiceRecord,
                    )
                }

                ChatVoiceRecorderMode.PREVIEW -> {
                    VoicePreviewBar(
                        voiceState = composer.voiceState,
                        palette = palette,
                        onDelete = onDeleteVoicePreview,
                        onTogglePlay = onToggleVoicePreviewPlay,
                        onSeek = onSeekVoicePreview,
                        onSend = onSendVoicePreview,
                    )
                }

                ChatVoiceRecorderMode.IDLE -> {
                    val moreRotation by animateFloatAsState(
                        targetValue = if (composer.toolsSheetOpen) 45f else 0f,
                        animationSpec = tween(200, easing = FastOutSlowInEasing),
                        label = "moreBtnRotate",
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        // Input Pill (Emoji button + TextField + Rotating '+' button)
                        val pillShape = RoundedCornerShape(22.dp)
                        Row(
                            modifier =
                                Modifier
                                    .weight(1f)
                                    .heightIn(min = 44.dp)
                                    .clip(pillShape)
                                    .then(
                                        when {
                                            composer.isTinyMode ->
                                                Modifier
                                                    .background(palette.accent.copy(alpha = 0.09f))
                                                    .border(1.5.dp, palette.accent.copy(alpha = 0.42f), pillShape)
                                            palette.isLiquidGlass ->
                                                Modifier
                                                    .background(palette.glassCapsuleBrush())
                                                    .border(BorderStroke(1.dp, palette.glassBorderBrush()), pillShape)
                                            else ->
                                                Modifier
                                                    .background(palette.surface2)
                                                    .border(1.dp, palette.divider, pillShape)
                                        },
                                    )
                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            // Emoji / Keyboard toggle
                            Box(
                                modifier =
                                    Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .clickable(enabled = !composer.isCommunityMuted, onClick = onToggleEmojiPicker),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector =
                                        if (composer.emojiPickerOpen) Icons.Outlined.Keyboard
                                        else Icons.Outlined.SentimentSatisfied,
                                    contentDescription = if (isEnglish) "Emoji" else "إيموجي",
                                    tint = if (composer.emojiPickerOpen) palette.accent else palette.textSecondary,
                                    modifier = Modifier.size(22.dp),
                                )
                            }

                            // Text input with Apple Color Emoji VisualTransformation
                            Box(
                                modifier =
                                    Modifier
                                        .weight(1f)
                                        .heightIn(min = 36.dp, max = 140.dp)
                                        .padding(vertical = 7.dp),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                val fontSizeSp =
                                    if (composer.isTinyMode) {
                                        ChatMessageLogic.tinyScaleToSp(composer.tinyScale).sp
                                    } else {
                                        14.5.sp
                                    }
                                BasicTextField(
                                    value = composer.text,
                                    onValueChange = { if (!composer.isCommunityMuted) onTextChange(it) },
                                    enabled = !composer.isCommunityMuted,
                                    visualTransformation = emojiVisualTransform,
                                    textStyle =
                                        TextStyle(
                                            color = palette.textPrimary,
                                            fontSize = fontSizeSp,
                                            lineHeight = (fontSizeSp.value * 1.38f).sp,
                                        ),
                                    cursorBrush = SolidColor(palette.accent),
                                    maxLines = 5,
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .onFocusChanged { focus ->
                                                if (focus.isFocused) onInputFocused()
                                            },
                                    decorationBox = { inner ->
                                        if (composer.text.isEmpty()) {
                                            Text(
                                                text =
                                                    when {
                                                        composer.isCommunityMuted ->
                                                            if (isEnglish) "Muted in Community" else "مكتوم في المجتمع"
                                                        composer.isTinyMode ->
                                                            if (isEnglish) "Type tiny message..." else "اكتب رسالة مصغّرة..."
                                                        else ->
                                                            if (isEnglish) "Type a message..." else "اكتب رسالة..."
                                                    },
                                                color = palette.textSecondary,
                                                fontSize = 14.5.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        inner()
                                    },
                                )
                            }

                            // Tools drawer '+' toggle button
                            Box(
                                modifier =
                                    Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .clickable(enabled = !composer.isCommunityMuted, onClick = onToggleToolsSheet),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Add,
                                    contentDescription = if (isEnglish) "Tools" else "الأدوات",
                                    tint = if (composer.toolsSheetOpen) palette.accent else palette.textSecondary,
                                    modifier =
                                        Modifier
                                            .size(23.dp)
                                            .graphicsLayer { rotationZ = moreRotation },
                                )
                            }
                        }

                        // Action Circle Button: Morphs smoothly between Send & Mic
                        AnimatedContent(
                            targetState = composer.canSend,
                            transitionSpec = {
                                (scaleIn(tween(150), initialScale = 0.78f) + fadeIn(tween(140))) togetherWith
                                    (scaleOut(tween(120), targetScale = 0.78f) + fadeOut(tween(100)))
                            },
                            label = "sendMicMorph",
                        ) { showSend ->
                            if (showSend) {
                                Box(
                                    modifier =
                                        Modifier
                                            .size(44.dp)
                                            .clip(CircleShape)
                                            .background(palette.sentBubbleBrush())
                                            .clickable(enabled = !composer.isCommunityMuted, onClick = onSend),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.Send,
                                        contentDescription = if (isEnglish) "Send" else "إرسال",
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            } else {
                                Box(
                                    modifier =
                                        Modifier
                                            .size(44.dp)
                                            .clip(CircleShape)
                                            .then(
                                                if (palette.isLiquidGlass) {
                                                    Modifier
                                                        .background(palette.glassCapsuleBrush())
                                                        .border(BorderStroke(1.dp, palette.glassBorderBrush()), CircleShape)
                                                } else {
                                                    Modifier
                                                        .background(palette.surface2)
                                                        .border(1.dp, palette.divider, CircleShape)
                                                },
                                            )
                                            .pointerInput(composer.isCommunityMuted) {
                                                if (!composer.isCommunityMuted) {
                                                    detectTapGestures(
                                                        onTap = { onStartVoiceRecord() },
                                                        onLongPress = { onStartVoiceRecord() },
                                                    )
                                                }
                                            },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Mic,
                                        contentDescription = if (isEnglish) "Voice message" else "رسالة صوتية",
                                        tint = palette.textPrimary,
                                        modifier = Modifier.size(21.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 8. Rising Apple Color Emoji Picker Panel
        ChatEmojiPickerPanel(
            visible = composer.emojiPickerOpen && composer.voiceState.mode == ChatVoiceRecorderMode.IDLE,
            palette = palette,
            emojiFont = emojiFont,
            isEnglish = isEnglish,
            onSelectEmoji = onSelectEmoji,
            onBackspace = onEmojiBackspace,
        )
    }
}

@Composable
private fun ComposerToolsSheet(
    isTinyActive: Boolean,
    showDevBubbleTool: Boolean,
    palette: ChatPalette,
    isEnglish: Boolean,
    onCamera: () -> Unit,
    onPhoto: () -> Unit,
    onFile: () -> Unit,
    onTiny: () -> Unit,
    onDevBubble: () -> Unit,
) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .then(composerFloatingBarModifier(palette, shape))
                .padding(horizontal = 6.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        ComposerToolTile(
            label = if (isEnglish) "Camera" else "كاميرا",
            icon = Icons.Outlined.CameraAlt,
            tint = Color(0xFFEC4899),
            bgTint = Color(0x24EC4899),
            active = false,
            palette = palette,
            onClick = onCamera,
            modifier = Modifier.weight(1f),
        )
        ComposerToolTile(
            label = if (isEnglish) "Photo" else "صورة",
            icon = Icons.Outlined.Image,
            tint = palette.accent,
            bgTint = palette.accent.copy(alpha = 0.14f),
            active = false,
            palette = palette,
            onClick = onPhoto,
            modifier = Modifier.weight(1f),
        )
        ComposerToolTile(
            label = if (isEnglish) "File" else "ملف",
            icon = Icons.Outlined.Description,
            tint = Color(0xFF8B5CF6),
            bgTint = Color(0x248B5CF6),
            active = false,
            palette = palette,
            onClick = onFile,
            modifier = Modifier.weight(1f),
        )
        ComposerToolTile(
            label = if (isEnglish) "Tiny" else "مصغّر",
            icon = Icons.Outlined.FormatSize,
            tint = Color(0xFFD97706),
            bgTint = Color(0x26F59E0B),
            active = isTinyActive,
            palette = palette,
            onClick = onTiny,
            modifier = Modifier.weight(1f),
        )
        if (showDevBubbleTool) {
            ComposerToolTile(
                label = if (isEnglish) "Style" else "تنسيق",
                icon = Icons.Outlined.Palette,
                tint = Color(0xFF10B981),
                bgTint = Color(0x2410B981),
                active = false,
                palette = palette,
                onClick = onDevBubble,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun ComposerToolTile(
    label: String,
    icon: ImageVector,
    tint: Color,
    bgTint: Color,
    active: Boolean,
    palette: ChatPalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tileShape = RoundedCornerShape(14.dp)
    val tileBg =
        when {
            active -> palette.accent.copy(alpha = 0.14f)
            palette.isLiquidGlass && palette.isDark -> Color.White.copy(alpha = 0.06f)
            palette.isLiquidGlass -> Color.White.copy(alpha = 0.34f)
            else -> palette.surface
        }
    Column(
        modifier =
            modifier
                .clip(tileShape)
                .background(tileBg)
                .border(
                    1.dp,
                    if (active) palette.accent.copy(alpha = 0.5f) else Color.Transparent,
                    tileShape,
                )
                .clickable(onClick = onClick)
                .padding(horizontal = 4.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier =
                Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(bgTint),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(20.dp),
            )
        }
        Text(
            text = label,
            color = palette.textPrimary,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun VoiceRecordingBar(
    voiceState: ChatVoiceRecorderState,
    palette: ChatPalette,
    isEnglish: Boolean,
    onCancel: () -> Unit,
    onPauseResume: () -> Unit,
    onStopToPreview: () -> Unit,
    onSend: () -> Unit,
) {
    val isPaused = voiceState.mode == ChatVoiceRecorderMode.PAUSED
    val inf = rememberInfiniteTransition(label = "recPulse")
    val dotAlpha by inf.animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(tween(650), RepeatMode.Reverse),
        label = "recDotAlpha",
    )

    val shape = RoundedCornerShape(22.dp)
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(shape)
                .then(composerFloatingBarModifier(palette, shape))
                .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier =
                Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onCancel),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.DeleteOutline,
                contentDescription = if (isEnglish) "Cancel" else "إلغاء",
                tint = palette.red,
                modifier = Modifier.size(20.dp),
            )
        }

        Box(
            modifier =
                Modifier
                    .size(9.dp)
                    .graphicsLayer { alpha = if (isPaused) 0.4f else dotAlpha }
                    .clip(CircleShape)
                    .background(palette.red),
        )

        Text(
            text = ChatMessageLogic.formatVoiceDuration(voiceState.elapsedSec),
            color = palette.textPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
        )

        Text(
            text =
                if (isPaused) {
                    if (isEnglish) "Paused" else "متوقف مؤقتاً"
                } else {
                    if (isEnglish) "Recording..." else "جاري التسجيل..."
                },
            color = palette.textSecondary,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )

        if (voiceState.isLocked) {
            Icon(
                imageVector = Icons.Outlined.Lock,
                contentDescription = null,
                tint = palette.accent,
                modifier = Modifier.size(15.dp),
            )
        }

        Box(
            modifier =
                Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(palette.surface3.copy(alpha = 0.6f))
                    .clickable(onClick = onPauseResume),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (isPaused) Icons.Outlined.Mic else Icons.Outlined.Pause,
                contentDescription = null,
                tint = palette.textPrimary,
                modifier = Modifier.size(18.dp),
            )
        }

        Box(
            modifier =
                Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(palette.surface3.copy(alpha = 0.6f))
                    .clickable(onClick = onStopToPreview),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.Stop,
                contentDescription = null,
                tint = palette.textPrimary,
                modifier = Modifier.size(18.dp),
            )
        }

        Box(
            modifier =
                Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(palette.sentBubbleBrush())
                    .clickable(onClick = onSend),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.Send,
                contentDescription = if (isEnglish) "Send" else "إرسال",
                tint = Color.White,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun VoicePreviewBar(
    voiceState: ChatVoiceRecorderState,
    palette: ChatPalette,
    onDelete: () -> Unit,
    onTogglePlay: () -> Unit,
    onSeek: (Float) -> Unit,
    onSend: () -> Unit,
) {
    val shape = RoundedCornerShape(22.dp)
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(shape)
                .then(composerFloatingBarModifier(palette, shape))
                .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier =
                Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onDelete),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.DeleteOutline,
                contentDescription = null,
                tint = palette.red,
                modifier = Modifier.size(20.dp),
            )
        }
        Box(
            modifier =
                Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(palette.accent)
                    .clickable(onClick = onTogglePlay),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (voiceState.previewPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(18.dp),
            )
        }
        Slider(
            value = voiceState.previewProgress.coerceIn(0f, 1f),
            onValueChange = onSeek,
            colors =
                SliderDefaults.colors(
                    thumbColor = palette.accent,
                    activeTrackColor = palette.accent,
                    inactiveTrackColor = palette.textTertiary.copy(alpha = 0.4f),
                ),
            modifier = Modifier.weight(1f),
        )
        Text(
            text = ChatMessageLogic.formatVoiceDuration(voiceState.previewDurationSec),
            color = palette.textSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Box(
            modifier =
                Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(palette.sentBubbleBrush())
                    .clickable(onClick = onSend),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.Send,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

private fun composerFloatingBarModifier(
    palette: ChatPalette,
    shape: RoundedCornerShape,
): Modifier =
    if (palette.isLiquidGlass) {
        Modifier
            .background(palette.glassCapsuleBrush())
            .border(BorderStroke(1.dp, palette.glassBorderBrush()), shape)
    } else {
        Modifier
            .background(palette.surface2)
            .border(1.dp, palette.divider, shape)
    }
