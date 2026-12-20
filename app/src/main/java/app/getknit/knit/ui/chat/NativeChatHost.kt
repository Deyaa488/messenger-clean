package app.getknit.knit.ui.chat

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.AnnotatedString
import app.getknit.knit.ui.theme.EmojiVisualTransformation
import app.getknit.knit.ui.theme.rememberAppEmojiFontFamily

private val TINY_SCALE_STEPS = listOf(35, 50, 65, 80)

/**
 * Full Phase 1–4 integrated Native Jetpack Compose Chat Host.
 * Connects [ChatScreen], [RichMessageRowItem], [ChatMessageContextMenu], [ChatMessageInfoDialog],
 * [ChatComposerContainer], [ChatEmojiPickerPanel], [ChatImageViewerOverlay], [ChatForwardModal],
 * [ChatDevBubbleColorSheet], and [ChatPrivacyShieldOverlay] with unified Back handling.
 */
@Composable
fun NativeChatHost(
    state: NativeChatUiState,
    forwardTargets: List<ChatForwardTarget>,
    activeVoicePlayback: ChatActiveVoicePlayback?,
    voiceRecorderState: ChatVoiceRecorderState,
    pendingAttachment: ChatPendingAttachment?,
    viewOnceViewer: ChatImageViewerState?,
    devUnlocked: Boolean,
    privacyShieldActive: Boolean,
    onRevealPrivacyShield: () -> Unit,
    onBack: () -> Unit,
    onOpenPeerProfile: () -> Unit,
    onStartCall: () -> Unit,
    onOpenChatMoreMenu: () -> Unit,
    onLoadOlderMessages: () -> Unit,
    onSendText: (
        text: String,
        replyToId: String,
        isTiny: Boolean,
        tinyScale: Int,
        devBubbleColor: String?,
    ) -> Unit,
    onSendTypingIndicator: () -> Unit,
    onSendPendingAttachment: (caption: String, replyToId: String) -> Unit,
    onTogglePendingViewOnce: () -> Unit,
    onCancelPendingAttachment: () -> Unit,
    onPickCamera: () -> Unit,
    onPickPhoto: () -> Unit,
    onPickFile: () -> Unit,
    onStartVoiceRecord: () -> Unit,
    onPauseResumeVoiceRecord: () -> Unit,
    onStopVoiceRecordToPreview: () -> Unit,
    onCancelVoiceRecord: () -> Unit,
    onSendVoiceRecord: () -> Unit,
    onToggleVoicePreviewPlay: () -> Unit,
    onSeekVoicePreview: (Float) -> Unit,
    onDeleteVoicePreview: () -> Unit,
    onSendVoicePreview: () -> Unit,
    onPlayPauseVoiceMessage: (ChatMessageItem) -> Unit,
    onSeekVoiceMessage: (messageId: String, positionMs: Int) -> Unit,
    onToggleReaction: (messageId: String, emoji: String) -> Unit,
    onTogglePinMessage: (messageId: String, pin: Boolean) -> Unit,
    onForwardMessage: (messageId: String, targetConversationId: String) -> Unit,
    onDeleteMessage: (messageId: String, forEveryone: Boolean) -> Unit,
    onRetryMessage: (messageId: String) -> Unit,
    onSaveOrOpenAttachment: (messageId: String) -> Unit,
    onOpenViewOnceImage: (messageId: String) -> Unit,
    onCloseViewOnceImage: (messageId: String) -> Unit,
    onSenderHeaderClick: (senderId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val emojiFont = rememberAppEmojiFontFamily(context)
    val emojiVisualTransform = remember(emojiFont) { EmojiVisualTransformation(emojiFont) }
    val palette =
        rememberChatPalette(
            isDark = state.isDark,
            isAmoled = state.isAmoled,
            isLiquidGlass = state.isLiquidGlass,
        )
    val listState = rememberLazyListState()

    val convId = state.header.conversationId
    var composer by remember(convId) {
        mutableStateOf(
            ChatComposerState(
                isCommunityMuted = state.isCommunityMuted,
                communityMuteNotice = state.communityMuteNotice,
                devBubbleToolsEnabled = devUnlocked,
            ),
        )
    }

    // Keep dynamic mute/dev/voice state synced into composer without wiping typed text
    LaunchedEffect(state.isCommunityMuted, state.communityMuteNotice, devUnlocked, voiceRecorderState, pendingAttachment) {
        composer =
            composer.copy(
                isCommunityMuted = state.isCommunityMuted,
                communityMuteNotice = state.communityMuteNotice,
                devBubbleToolsEnabled = devUnlocked,
                voiceState = voiceRecorderState,
                pendingAttachment = pendingAttachment,
            )
    }

    var contextMenuMsg by remember(convId) { mutableStateOf<ChatMessageItem?>(null) }
    var infoDialogMsg by remember(convId) { mutableStateOf<ChatMessageItem?>(null) }
    var forwardMsg by remember(convId) { mutableStateOf<ChatMessageItem?>(null) }
    var imageViewer by remember(convId) { mutableStateOf<ChatImageViewerState?>(null) }
    var devBubbleSheetOpen by remember(convId) { mutableStateOf(false) }
    var lastTypingSentMs by remember(convId) { mutableLongStateOf(0L) }

    val pinnedIds = remember(state.pinnedMessages) { state.pinnedMessages.map { it.messageId }.toSet() }

    fun startReply(msg: ChatMessageItem) {
        val preview =
            when {
                msg.text.isNotBlank() -> msg.text
                msg.type == ChatMessageType.IMAGE -> if (state.isEnglish) "Photo" else "صورة"
                msg.type == ChatMessageType.VOICE -> if (state.isEnglish) "Voice message" else "رسالة صوتية"
                msg.type == ChatMessageType.FILE -> msg.fileName.orEmpty().ifBlank { if (state.isEnglish) "File" else "ملف" }
                else -> ""
            }
        composer =
            composer.copy(
                replyTo =
                    ChatReplyQuote(
                        messageId = msg.id,
                        senderName = msg.senderName,
                        previewText = preview,
                        thumbnailData = if (msg.type == ChatMessageType.IMAGE && !msg.viewOnce) msg.mediaData else null,
                        isImage = msg.type == ChatMessageType.IMAGE,
                        isVoice = msg.type == ChatMessageType.VOICE,
                        isTiny = msg.isTiny,
                    ),
                toolsSheetOpen = false,
            )
    }

    fun closeImageViewer() {
        val activeVo = viewOnceViewer
        val activeLocal = imageViewer
        imageViewer = null
        if (activeVo != null) {
            onCloseViewOnceImage(activeVo.messageId)
        } else if (activeLocal != null && activeLocal.isViewOnce) {
            onCloseViewOnceImage(activeLocal.messageId)
        }
    }

    // Priority Back Stack: topmost overlay closes first, then emoji/tools, then exits chat to Home
    BackHandler(enabled = true) {
        when {
            privacyShieldActive -> onRevealPrivacyShield()
            devBubbleSheetOpen -> devBubbleSheetOpen = false
            forwardMsg != null -> forwardMsg = null
            (viewOnceViewer != null || imageViewer != null) -> closeImageViewer()
            infoDialogMsg != null -> infoDialogMsg = null
            contextMenuMsg != null -> contextMenuMsg = null
            composer.emojiPickerOpen -> composer = composer.copy(emojiPickerOpen = false)
            composer.toolsSheetOpen -> composer = composer.copy(toolsSheetOpen = false)
            else -> onBack()
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        ChatScreen(
            state = state,
            onBack = onBack,
            onOpenPeerProfile = onOpenPeerProfile,
            onStartCall = onStartCall,
            onOpenChatMoreMenu = onOpenChatMoreMenu,
            onLoadOlderMessages = onLoadOlderMessages,
            onUnpinMessage = { msgId -> onTogglePinMessage(msgId, false) },
            onToggleReaction = onToggleReaction,
            onRetryMessage = onRetryMessage,
            onSenderHeaderClick = onSenderHeaderClick,
            listState = listState,
            messageBubbleSlot = { row, isHighlighted, searchQuery, onJumpToReply ->
                RichMessageRowItem(
                    row = row,
                    isHighlighted = isHighlighted,
                    searchQuery = searchQuery,
                    activeVoicePlayback = activeVoicePlayback,
                    palette = palette,
                    emojiFont = emojiFont,
                    isEnglish = state.isEnglish,
                    onSwipeReply = { startReply(it) },
                    onLongPress = { contextMenuMsg = it },
                    onReplyQuoteClick = onJumpToReply,
                    onReactionClick = { emoji -> onToggleReaction(row.message.id, emoji) },
                    onImageClick = { msg ->
                        val src = msg.mediaData.orEmpty()
                        if (src.isNotBlank()) {
                            imageViewer =
                                ChatImageViewerState(
                                    messageId = msg.id,
                                    imageSource = src,
                                    isViewOnce = false,
                                    devUnlocked = devUnlocked,
                                )
                        } else {
                            onSaveOrOpenAttachment(msg.id)
                        }
                    },
                    onViewOnceClick = { msg ->
                        if (!msg.viewed || devUnlocked) {
                            onOpenViewOnceImage(msg.id)
                            val src = msg.mediaData.orEmpty()
                            if (src.isNotBlank()) {
                                imageViewer =
                                    ChatImageViewerState(
                                        messageId = msg.id,
                                        imageSource = src,
                                        isViewOnce = true,
                                        devUnlocked = devUnlocked,
                                    )
                            }
                        }
                    },
                    onFileClick = { msg -> onSaveOrOpenAttachment(msg.id) },
                    onPlayPauseVoice = onPlayPauseVoiceMessage,
                    onSeekVoice = onSeekVoiceMessage,
                    onRetryClick = { onRetryMessage(row.message.id) },
                    onSenderClick = { onSenderHeaderClick(row.message.senderId) },
                )
            },
            bottomComposerSlot = {
                ChatComposerContainer(
                    composer = composer,
                    palette = palette,
                    emojiFont = emojiFont,
                    emojiVisualTransform = emojiVisualTransform,
                    isEnglish = state.isEnglish,
                    onTextChange = { next ->
                        composer = composer.copy(text = next)
                        val now = System.currentTimeMillis()
                        if (next.isNotBlank() && now - lastTypingSentMs > 2500L) {
                            lastTypingSentMs = now
                            onSendTypingIndicator()
                        }
                    },
                    onSend = {
                        val trimmed = composer.text.trim()
                        val replyId = composer.replyTo?.messageId.orEmpty()
                        if (composer.pendingAttachment != null) {
                            onSendPendingAttachment(trimmed, replyId)
                            composer =
                                composer.copy(
                                    text = "",
                                    replyTo = null,
                                    toolsSheetOpen = false,
                                )
                        } else if (trimmed.isNotEmpty()) {
                            onSendText(
                                trimmed,
                                replyId,
                                composer.isTinyMode,
                                composer.tinyScale,
                                composer.activeDevBubbleColor,
                            )
                            composer =
                                composer.copy(
                                    text = "",
                                    replyTo = null,
                                    toolsSheetOpen = false,
                                )
                        }
                    },
                    onToggleEmojiPicker = {
                        val opening = !composer.emojiPickerOpen
                        if (opening) {
                            keyboardController?.hide()
                        } else {
                            keyboardController?.show()
                        }
                        composer =
                            composer.copy(
                                emojiPickerOpen = opening,
                                toolsSheetOpen = false,
                            )
                    },
                    onToggleToolsSheet = {
                        val opening = !composer.toolsSheetOpen
                        if (opening) {
                            keyboardController?.hide()
                        }
                        composer =
                            composer.copy(
                                toolsSheetOpen = opening,
                                emojiPickerOpen = false,
                            )
                    },
                    onCancelReply = { composer = composer.copy(replyTo = null) },
                    onToggleViewOnce = onTogglePendingViewOnce,
                    onCancelAttachment = onCancelPendingAttachment,
                    onCycleTinyScale = {
                        val idx = TINY_SCALE_STEPS.indexOf(composer.tinyScale)
                        val next = TINY_SCALE_STEPS[(idx + 1) % TINY_SCALE_STEPS.size]
                        composer = composer.copy(tinyScale = next)
                    },
                    onDisableTinyMode = { composer = composer.copy(isTinyMode = false) },
                    onClearDevBubbleColor = { composer = composer.copy(activeDevBubbleColor = null) },
                    onPickCamera = {
                        composer = composer.copy(toolsSheetOpen = false)
                        onPickCamera()
                    },
                    onPickPhoto = {
                        composer = composer.copy(toolsSheetOpen = false)
                        onPickPhoto()
                    },
                    onPickFile = {
                        composer = composer.copy(toolsSheetOpen = false)
                        onPickFile()
                    },
                    onToggleTinyMode = {
                        composer =
                            composer.copy(
                                isTinyMode = !composer.isTinyMode,
                                toolsSheetOpen = false,
                            )
                    },
                    onOpenDevBubbleColorSheet = {
                        composer = composer.copy(toolsSheetOpen = false)
                        devBubbleSheetOpen = true
                    },
                    onStartVoiceRecord = onStartVoiceRecord,
                    onPauseResumeVoiceRecord = onPauseResumeVoiceRecord,
                    onStopVoiceRecordToPreview = onStopVoiceRecordToPreview,
                    onCancelVoiceRecord = onCancelVoiceRecord,
                    onSendVoiceRecord = onSendVoiceRecord,
                    onToggleVoicePreviewPlay = onToggleVoicePreviewPlay,
                    onSeekVoicePreview = onSeekVoicePreview,
                    onDeleteVoicePreview = onDeleteVoicePreview,
                    onSendVoicePreview = onSendVoicePreview,
                    onSelectEmoji = { emoji ->
                        composer = composer.copy(text = composer.text + emoji)
                    },
                    onEmojiBackspace = {
                        composer = composer.copy(text = deleteLastGrapheme(composer.text))
                    },
                    onInputFocused = {
                        if (composer.emojiPickerOpen || composer.toolsSheetOpen) {
                            composer = composer.copy(emojiPickerOpen = false, toolsSheetOpen = false)
                        }
                    },
                )
            },
            overlaySlot = {
                ChatMessageContextMenu(
                    message = contextMenuMsg,
                    canPin = state.canUnpinMessages,
                    isPinned = contextMenuMsg?.id in pinnedIds,
                    palette = palette,
                    emojiFont = emojiFont,
                    isEnglish = state.isEnglish,
                    onDismiss = { contextMenuMsg = null },
                    onToggleReaction = { id, emoji ->
                        contextMenuMsg = null
                        onToggleReaction(id, emoji)
                    },
                    onReply = { msg ->
                        contextMenuMsg = null
                        startReply(msg)
                    },
                    onForward = { msg ->
                        contextMenuMsg = null
                        forwardMsg = msg
                    },
                    onTogglePin = { msg ->
                        contextMenuMsg = null
                        onTogglePinMessage(msg.id, msg.id !in pinnedIds)
                    },
                    onCopy = { msg ->
                        contextMenuMsg = null
                        if (msg.text.isNotBlank()) {
                            clipboard.setText(AnnotatedString(msg.text))
                        }
                    },
                    onSaveAttachment = { msg ->
                        contextMenuMsg = null
                        onSaveOrOpenAttachment(msg.id)
                    },
                    onInfo = { msg ->
                        contextMenuMsg = null
                        infoDialogMsg = msg
                    },
                    onDeleteForEveryone = { msg ->
                        contextMenuMsg = null
                        onDeleteMessage(msg.id, true)
                    },
                    onDeleteForMe = { msg ->
                        contextMenuMsg = null
                        onDeleteMessage(msg.id, false)
                    },
                )

                ChatMessageInfoDialog(
                    message = infoDialogMsg,
                    palette = palette,
                    isEnglish = state.isEnglish,
                    onDismiss = { infoDialogMsg = null },
                )

                ChatForwardModal(
                    message = forwardMsg,
                    targets = forwardTargets,
                    palette = palette,
                    emojiFont = emojiFont,
                    isEnglish = state.isEnglish,
                    onDismiss = { forwardMsg = null },
                    onSelectTarget = onForwardMessage,
                )

                ChatDevBubbleColorSheet(
                    visible = devBubbleSheetOpen,
                    selectedToken = composer.activeDevBubbleColor,
                    palette = palette,
                    isEnglish = state.isEnglish,
                    onDismiss = { devBubbleSheetOpen = false },
                    onSelectToken = { token ->
                        composer = composer.copy(activeDevBubbleColor = token)
                    },
                )

                ChatImageViewerOverlay(
                    viewer = viewOnceViewer ?: imageViewer,
                    palette = palette,
                    isEnglish = state.isEnglish,
                    onClose = { closeImageViewer() },
                    onSave = onSaveOrOpenAttachment,
                    onReply = { msgId ->
                        state.messages.firstOrNull { it.id == msgId }?.let { startReply(it) }
                    },
                )

                ChatPrivacyShieldOverlay(
                    visible = privacyShieldActive,
                    palette = palette,
                    isEnglish = state.isEnglish,
                    onReveal = onRevealPrivacyShield,
                )
            },
        )
    }
}
