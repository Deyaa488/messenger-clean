@file:Suppress(
    "LargeClass",
    "LongMethod",
    "LongParameterList",
    "CyclomaticComplexMethod",
    "TooManyFunctions",
    "ReturnCount",
    "MagicNumber",
    "TooGenericExceptionCaught",
)

package app.getknit.knit.ui.custom

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Base64
import android.util.Log
import android.webkit.JavascriptInterface
import android.app.Activity
import android.view.WindowManager
import android.webkit.WebView
import app.getknit.knit.data.SecureWindowController
import app.getknit.knit.data.VIEW_ONCE_MARKER
import app.getknit.knit.data.ViewOnceBlobStore
import app.getknit.knit.data.ViewOnceConsumedStore
import app.getknit.knit.data.ViewOnceProtectionManager
import app.getknit.knit.data.DevBubbleColorCodec
import app.getknit.knit.data.ConversationPinStore
import app.getknit.knit.data.DevCosmetics
import app.getknit.knit.data.AdminAuthorityPolicy
import app.getknit.knit.data.CommunityModerationCodec
import app.getknit.knit.data.CommunityModerationEngine
import app.getknit.knit.data.DeleteForEveryoneCodec
import app.getknit.knit.data.DeletedMessagesStore
import app.getknit.knit.data.DevCosmeticsCodec
import app.getknit.knit.data.ModerationSnapshot
import app.getknit.knit.data.SharedPrefsModerationStorage
import app.getknit.knit.ui.theme.AppLocaleManager
import app.getknit.knit.ui.chat.ChatActiveVoicePlayback
import app.getknit.knit.ui.chat.ChatForwardTarget
import android.media.MediaPlayer
import app.getknit.knit.ui.chat.ChatHeaderInfo
import app.getknit.knit.ui.chat.ChatImageViewerState
import app.getknit.knit.ui.chat.ChatPendingAttachment
import app.getknit.knit.ui.chat.ChatMessageItem
import app.getknit.knit.ui.chat.ChatMessageLogic
import app.getknit.knit.ui.chat.ChatMessageStatus
import app.getknit.knit.ui.chat.ChatMessageType
import app.getknit.knit.ui.chat.ChatPinnedMessage
import app.getknit.knit.ui.chat.ChatReplyQuote
import app.getknit.knit.ui.chat.NativeChatUiState
import app.getknit.knit.ui.chat.ChatVoiceRecorderMode
import app.getknit.knit.ui.chat.ChatVoiceRecorderState
import app.getknit.knit.ui.theme.StartupThemeSync
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import app.getknit.knit.BuildConfig
import app.getknit.knit.R
import app.getknit.knit.call.CallKind
import app.getknit.knit.call.CallManager
import app.getknit.knit.call.CallPhase
import app.getknit.knit.call.CallRefusal
import app.getknit.knit.mesh.protocol.CallPayload
import app.getknit.knit.data.AttachmentStore
import app.getknit.knit.data.ImageCompressionPolicy
import app.getknit.knit.data.AvatarStore
import app.getknit.knit.data.BlobRepository
import app.getknit.knit.data.GallerySaver
import app.getknit.knit.data.GroupRepository
import app.getknit.knit.data.LocalMessageDelete
import app.getknit.knit.data.MessageRepository
import app.getknit.knit.data.PeerDirectory
import app.getknit.knit.data.PeerRepository
import app.getknit.knit.data.ReactionRepository
import app.getknit.knit.data.VoiceAudio
import app.getknit.knit.data.decodeOrientedBounded
import app.getknit.knit.data.group.GroupEntity
import app.getknit.knit.data.group.GroupMembersStore
import app.getknit.knit.data.message.groupTitle
import app.getknit.knit.data.group.toGroupInfo
import app.getknit.knit.data.message.ConversationKind
import app.getknit.knit.data.message.Conversations
import app.getknit.knit.data.message.MessageEntity
import app.getknit.knit.data.message.PeerRename
import app.getknit.knit.data.message.StatusNotices
import app.getknit.knit.data.settings.AppUiPrefsStore
import app.getknit.knit.ui.mediaeditor.MediaEditorInput
import app.getknit.knit.ui.mediaeditor.MediaEditorSendItem
import app.getknit.knit.ui.home.HomeConnectedPeer
import app.getknit.knit.ui.home.HomeConversationRow
import app.getknit.knit.ui.home.HomeMessageTick
import app.getknit.knit.ui.home.HomeUiState
import app.getknit.knit.ui.home.HomeUserHeader
import app.getknit.knit.data.settings.SettingsStore
import app.getknit.knit.ui.invite.ShareStorageException
import app.getknit.knit.ui.invite.launchApkShareChooser
import app.getknit.knit.ui.invite.prepareKnitApk
import app.getknit.knit.ui.theme.ThemeMode
import app.getknit.knit.update.P2pUpdateEngine
import app.getknit.knit.update.P2pUpdateInstaller
import app.getknit.knit.update.P2pUpdatePhase
import app.getknit.knit.update.P2pUpdateState
import app.getknit.knit.identity.Alias
import app.getknit.knit.identity.Identity
import app.getknit.knit.identity.displayNameFor
import app.getknit.knit.mesh.MeshController
import app.getknit.knit.mesh.MeshService
import app.getknit.knit.mesh.crypto.AttachmentCrypto
import app.getknit.knit.mesh.protocol.ReplyRef
import app.getknit.knit.notifications.Notifier
import app.getknit.knit.update.SystemNotificationPayload
import app.getknit.knit.update.UpdateAnnouncement
import app.getknit.knit.update.UpdateAnnouncementValidator
import app.getknit.knit.update.UpdateValidationResult
import app.getknit.knit.ui.share.ShareInbox
import app.getknit.knit.ui.signout.SignOut
import app.getknit.knit.ui.voice.VoicePlayer
import app.getknit.knit.ui.voice.VoiceRecorder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

@Serializable
data class UiUserProfile(
    val nodeId: String,
    val alias: String,
    val name: String,
    val bio: String,
    val avatar: String? = null,
    val openToChat: Boolean = false,
    val avatarVisibility: String = SettingsStore.AVATAR_VISIBILITY_CONTACTS,
    val cosmetics: DevCosmetics? = null,
    val accountCreatedAt: Long? = null,
)

@Serializable
data class UiPeer(
    val id: String,
    val name: String,
    val status: String,
    val online: Boolean,
    val avatar: String? = null,
    val verified: Boolean = false,
    val isRoom: Boolean = false,
    val isGroup: Boolean = false,
    val cosmetics: DevCosmetics? = null,
)

@Serializable
data class UiReaction(
    val emoji: String,
    val userId: String,
    val isMine: Boolean = false,
)

@Serializable
data class UiMessage(
    val id: String,
    val senderId: String,
    val senderName: String = "",
    val ts: Long,
    val sentAt: Long = ts,
    val arrivedAt: Long? = null,
    val text: String,
    val type: String = "text",
    val data: String? = null,
    val attachmentHash: String? = null,
    val blobAvailable: Boolean = false,
    val fileName: String? = null,
    val fileSize: Long = 0,
    val duration: Int = 0,
    val durationMs: Int = 0,
    val voicePeaks: List<Float>? = null,
    val viewOnce: Boolean = false,
    val viewed: Boolean = false,
    val isTiny: Boolean = false,
    val tinyScale: Int = 80,
    val bubbleColor: String? = null,
    val senderCosmetics: DevCosmetics? = null,
    val replyTo: String? = null,
    val pending: Boolean = false,
    val delivered: Boolean = false,
    val read: Boolean = false,
    val failed: Boolean = false,
    val reactions: List<String> = emptyList(),
    val reactionEntries: List<UiReaction> = emptyList(),
    val deleted: Boolean = false,
)

@Serializable
data class UiConversation(
    val id: String,
    val contactId: String,
    val title: String = "",
    val isGroup: Boolean = false,
    val isRoom: Boolean = false,
    val messages: List<UiMessage>,
    val totalMessages: Int = 0,
    val hasMoreHistory: Boolean = false,
    val oldestCursorSentAt: Long = 0L,
    val oldestCursorId: String = "",
    val pinned: Boolean = false,
    val archived: Boolean = false,
    val muted: Boolean = false,
    val unread: Int = 0,
)

@Serializable
data class UiInitialData(
    val currentUser: UiUserProfile,
    val contacts: List<UiPeer>,
    val conversations: List<UiConversation>,
    val settings: Map<String, String> = emptyMap(),
    val activeConversationId: String? = null,
    val forceOpenConversationId: String? = null,
    val requestCount: Int = 0,
    val meshEnabled: Boolean = true,
    val moderation: ModerationSnapshot? = null,
)

/**
 * Full bidirectional bridge between the Custom HTML/JS UI and Knit's authentic P2P Mesh Engine.
 * Preserves 100% of Knit's database, mesh, relay, LoRa, attachment, group, reaction, voice, and call capabilities.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class KnitBridge(
    private val context: Context,
    private val webView: WebView,
    private val identity: Identity,
    private val settingsStore: SettingsStore,
    private val messageRepository: MessageRepository,
    private val peerRepository: PeerRepository,
    private val groupRepository: GroupRepository,
    private val reactionRepository: ReactionRepository,
    private val meshController: MeshController,
    private val attachmentStore: AttachmentStore,
    private val avatarStore: AvatarStore,
    private val blobs: BlobRepository,
    private val localDelete: LocalMessageDelete,
    private val gallerySaver: GallerySaver? = null,
    private val shareInbox: ShareInbox? = null,
    private val callManager: CallManager? = null,
    private val notifier: Notifier? = null,
    private val p2pUpdateEngine: P2pUpdateEngine? = null,
    private val initialConversationId: String? = null,
) {
    private val ackedReadMessageIds = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private val bridgeExceptionHandler =
        CoroutineExceptionHandler { _, throwable ->
            Log.e(KNIT_UI_TAG, "Unhandled KnitBridge coroutine error", throwable)
        }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main + bridgeExceptionHandler)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val json =
        Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

    private val voiceRecorder = VoiceRecorder(context, scope)
    private val voicePlayer = VoicePlayer(context, blobs)
    private val viewOncePrefs = context.getSharedPreferences("knit_view_once_consumed", Context.MODE_PRIVATE)
    private val pinStore = ConversationPinStore(context.getSharedPreferences("knit_conv_prefs", Context.MODE_PRIVATE))
    private val devLocalPrefs = context.getSharedPreferences("knit_dev_local", Context.MODE_PRIVATE)
    private val appUiPrefsStore: AppUiPrefsStore = AppUiPrefsStore.getInstance(context)
    private val _amoledMode = MutableStateFlow(devLocalPrefs.getBoolean("amoled_true_black", false))
    val amoledMode: StateFlow<Boolean> = _amoledMode.asStateFlow()
    private val moderationEngine by lazy { CommunityModerationEngine.shared(context) }
    private val updateAnnouncementValidator by lazy {
        UpdateAnnouncementValidator(currentVersionCode = BuildConfig.VERSION_CODE)
    }
    private var moderationWatchJob: Job? = null
    private var lastObservedMyMuteExpiryMs: Long? = null
    private val reactionMutexes = ConcurrentHashMap<String, Mutex>()
    private val deletedMessagesStore by lazy { DeletedMessagesStore(context) }
    private val avatarB64Cache = java.util.concurrent.ConcurrentHashMap<String, String>()

    private suspend fun cachedAvatarB64(hash: String?): String? {
        if (avatarB64Cache.size > 200) avatarB64Cache.clear()
        if (hash.isNullOrBlank()) return null
        avatarB64Cache[hash]?.let { return it }
        val bytes = withContext(Dispatchers.IO) { blobs.bytes(hash) } ?: return null
        val encoded = "data:image/jpeg;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
        if (avatarB64Cache.size > 120) avatarB64Cache.clear()
        avatarB64Cache[hash] = encoded
        return encoded
    }

    private fun isDevVoReopenEnabled(): Boolean = devLocalPrefs.getBoolean("vo_reopen", false)

    private fun isDevVoDownloadEnabled(): Boolean = devLocalPrefs.getBoolean("vo_download", false)

    private fun isDevGhostReadEnabled(): Boolean = devLocalPrefs.getBoolean("ghost_read", false)

    private val viewOnceManager =
        ViewOnceProtectionManager(
            windowController =
                object : SecureWindowController {
                    override fun setSecure(enabled: Boolean) {
                        mainHandler.post {
                            val win = AppLocaleManager.findActivity(context)?.window ?: return@post
                            if (enabled) {
                                win.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                            } else {
                                win.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                            }
                        }
                    }
                },
            blobStore =
                object : ViewOnceBlobStore {
                    override suspend fun readBytes(hash: String): ByteArray? = blobs.bytes(hash)

                    override suspend fun purge(hash: String) {
                        blobs.purgeBlob(hash)
                    }

                    override suspend fun exists(hash: String): Boolean = blobs.exists(hash)
                },
            consumedStore =
                object : ViewOnceConsumedStore {
                    override fun isConsumed(messageId: String): Boolean =
                        viewOncePrefs.getBoolean(messageId, false)

                    override fun markConsumed(messageId: String) {
                        viewOncePrefs.edit().putBoolean(messageId, true).apply()
                    }
                },
            onClearUiCache = {
                mainHandler.post {
                    runCatching { webView.clearCache(true) }
                }
            },
        )
    @Volatile
    private var isDestroyed = false

    @Volatile
    private var pageLoaded = false

    @Volatile
    private var jsReady = false

    @Volatile
    private var activeConversationIdState: String = initialConversationId ?: Conversations.NEARBY
    @Volatile
    private var activeReplyToState: String = ""

    @Volatile
    private var shouldOpenMobileChat: Boolean = !initialConversationId.isNullOrBlank()

    private val _homeState = MutableStateFlow(HomeUiState())
    val homeState: StateFlow<HomeUiState> = _homeState.asStateFlow()

    private val _isHomeOverlayVisible = MutableStateFlow(!shouldOpenMobileChat)
    val isHomeOverlayVisible: StateFlow<Boolean> = _isHomeOverlayVisible.asStateFlow()

    private val _nativeChatState = MutableStateFlow<NativeChatUiState?>(null)
    val nativeChatState: StateFlow<NativeChatUiState?> = _nativeChatState.asStateFlow()

    private val _isNativeChatVisible = MutableStateFlow(shouldOpenMobileChat)
    val isNativeChatVisible: StateFlow<Boolean> = _isNativeChatVisible.asStateFlow()

    private val _nativeForwardTargets = MutableStateFlow<List<ChatForwardTarget>>(emptyList())
    val nativeForwardTargets: StateFlow<List<ChatForwardTarget>> = _nativeForwardTargets.asStateFlow()

    private val _nativeVoicePlayback = MutableStateFlow<ChatActiveVoicePlayback?>(null)
    val nativeVoicePlayback: StateFlow<ChatActiveVoicePlayback?> = _nativeVoicePlayback.asStateFlow()

    private val _nativeVoiceRecorder = MutableStateFlow(ChatVoiceRecorderState())
    val nativeVoiceRecorder: StateFlow<ChatVoiceRecorderState> = _nativeVoiceRecorder.asStateFlow()

    @Volatile
    private var latestInitialData: UiInitialData? = null
    private var nativeVoiceTimerJob: Job? = null
    private var nativeRecordedVoiceBytes: ByteArray? = null
    private var nativeRecordedVoiceDurationSec: Int = 0
    private val _nativePendingAttachment = MutableStateFlow<ChatPendingAttachment?>(null)
    val nativePendingAttachment: StateFlow<ChatPendingAttachment?> = _nativePendingAttachment.asStateFlow()
    @Volatile
    private var nativePendingAttachmentToken: String? = null

    private val _nativeViewOnceViewer = MutableStateFlow<ChatImageViewerState?>(null)
    val nativeViewOnceViewer: StateFlow<ChatImageViewerState?> = _nativeViewOnceViewer.asStateFlow()

    private val _isCallOverlayActive = MutableStateFlow(false)
    val isCallOverlayActive: StateFlow<Boolean> = _isCallOverlayActive.asStateFlow()

    @Volatile
    private var activeTypingConvs: Set<String> = emptySet()
    private var nativePreviewPlayer: MediaPlayer? = null
    private var nativePreviewPlayerJob: Job? = null
    private var nativePreviewTempFile: java.io.File? = null

    private var initialDataJob: Job? = null
    private var openConversationJob: Job? = null
    private var meshStatusJob: Job? = null
    private var peerDirectoryJob: Job? = null
    private var conversationsWatchJob: Job? = null
    private var typingWatchJob: Job? = null
    private var arrivalsWatchJob: Job? = null
    private val conversationMessageJobs = ConcurrentHashMap<String, Job>()
    private val INITIAL_HISTORY_PAGE_SIZE = 80
    private val knownMessageStates = ConcurrentHashMap<String, MessageDeliverySnapshot>()
    private val peerCosmeticsFromMessages = ConcurrentHashMap<String, DevCosmetics>()

    private fun canonicalReactionsKey(entries: List<UiReaction>): String =
        entries
            .sortedWith(compareBy<UiReaction>({ it.userId }, { it.emoji }))
            .joinToString(",") { "${it.userId}:${it.emoji}" }

    data class StagedAttachment(
        val uri: Uri? = null,
        val name: String,
        val size: Long,
        val mime: String,
        val inMemoryBytes: ByteArray? = null,
    )

    private val stagedAttachments = ConcurrentHashMap<String, StagedAttachment>()

    // Callbacks wired by CustomMessengerScreen to KnitApp's NavHost
    var onOpenPicker: ((String) -> Unit)? = null
    var onOpenCamera: (() -> Unit)? = null
    var onOpenNativeMediaEditor: ((List<MediaEditorInput>) -> Unit)? = null
    var onNavigateRoute: ((String, String?) -> Unit)? = null
    var onRequestAudioPermission: (() -> Unit)? = null
    @Volatile private var liquidGlassEnabled: Boolean = false
    @Volatile private var autoDownloadUpdatesEnabled: Boolean = true
    @Volatile private var preparingShareApp: Boolean = false

    private data class MessageDeliverySnapshot(
        val pending: Boolean,
        val delivered: Boolean,
        val read: Boolean = false,
        val failed: Boolean,
        val blobAvailable: Boolean = false,
        val hasBlobData: Boolean = false,
        val reactionsKey: String = "",
    )

    init {
        scope.launch {
            appUiPrefsStore.state.drop(1).collect { uiPrefs ->
                liquidGlassEnabled = uiPrefs.liquidGlass
                _amoledMode.value = uiPrefs.amoledMode
                applyWindowThemeSurface(uiPrefs.isDark)
                pushAppUiSettingsToJs()
            }
        }
        scope.launch {
            settingsStore.autoDownloadUpdates.collect { enabled ->
                autoDownloadUpdatesEnabled = enabled
                pushAutoDownloadUpdatesState(enabled)
            }
        }
        p2pUpdateEngine?.let { engine ->
            scope.launch {
                engine.state.collect { st ->
                    pushP2pUpdateState(st)
                }
            }
        }
        scope.launch {
            moderationEngine.stateFlow.collect {
                if (jsReady && !isDestroyed) {
                    pushModerationUpdateToJs()
                }
            }
        }
        debugLog("KnitBridge init (initialConversationId=$initialConversationId)")
        startObservingMeshEvents()
    }

    private fun debugLog(msg: String) {
        if (BuildConfig.DEBUG) {
            Log.d(KNIT_UI_TAG, msg)
        }
    }

    val isContentLoaded: Boolean
        get() = pageLoaded && jsReady

    fun onPageReady() {
        pageLoaded = true
        val target = if (shouldOpenMobileChat) activeConversationIdState else null
        debugLog("onPageReady -> shouldOpenMobileChat=$shouldOpenMobileChat target=$target")
        getInitialDataInternal(forceOpenId = target)
        pushLiquidGlassState(liquidGlassEnabled)
        pushAutoDownloadUpdatesState(autoDownloadUpdatesEnabled)
        pushAppUiSettingsToJs()
        p2pUpdateEngine?.state?.value?.let { pushP2pUpdateState(it) }
    }

    fun onResumeFromKotlin() {
        viewOnceManager.clearSecureFlagIfIdle()
        if (!jsReady) {
            debugLog("onResumeFromKotlin skipped because jsReady=false")
            return
        }
        pushLiquidGlassState(liquidGlassEnabled)
        pushAutoDownloadUpdatesState(autoDownloadUpdatesEnabled)
        pushAppUiSettingsToJs()
        p2pUpdateEngine?.state?.value?.let { pushP2pUpdateState(it) }
        val target = if (shouldOpenMobileChat) activeConversationIdState else null
        notifier?.setVisibleConversation(target)
        debugLog("onResumeFromKotlin -> shouldOpenMobileChat=$shouldOpenMobileChat target=$target")
        getInitialDataInternal(forceOpenId = target)
    }

    fun openConversationFromNative(conversationId: String) {
        if (conversationId.isBlank()) return
        debugLog("[NATIVE->KT] openConversationFromNative(conversationId=$conversationId)")
        activeConversationIdState = conversationId
        shouldOpenMobileChat = true
        _isHomeOverlayVisible.value = false
        _isNativeChatVisible.value = true
        latestInitialData?.let { snap -> _nativeChatState.value = buildNativeChatUiState(snap, conversationId) }
        notifier?.setVisibleConversation(conversationId)
        scope.launch {
            withContext(Dispatchers.IO) {
                runCatching { settingsStore.accept(conversationId) }
                if (!isDevGhostReadEnabled() && Conversations.kindFor(conversationId) == ConversationKind.DM) {
                    runCatching { meshController.importContact(conversationId) }
                }
            }
            debugLog("[KT->ENGINE] accept & importContact completed for $conversationId")
            if (!conversationMessageJobs.containsKey(conversationId)) {
                attachConversationCollector(conversationId)
            }
            markConversationRead(conversationId)

            val shared = shareInbox?.consume()
            if (shared != null) {
                val uriStr = shared.imageUri ?: shared.fileUri
                if (!uriStr.isNullOrBlank()) {
                    runCatching { handleSelectedUri(uriStr.toUri()) }
                }
            }

            if (pageLoaded || jsReady) {
                getInitialDataInternal(forceOpenId = conversationId)
                debugLog("[KT->JS] firing onOpenConversation($conversationId)")
                evaluateJs(
                    "if (window.KnitBridge && window.KnitBridge.onOpenConversation) " +
                        "window.KnitBridge.onOpenConversation('${escapeJs(conversationId)}');",
                )
            }
        }
    }

    @JavascriptInterface
    fun getInitialData() {
        jsReady = true
        val target = if (shouldOpenMobileChat) activeConversationIdState else null
        debugLog("[JS->KT] getInitialData() shouldOpenMobileChat=$shouldOpenMobileChat target=$target")
        getInitialDataInternal(forceOpenId = target)
        pushAppUiSettingsToJs()
    }

    @JavascriptInterface
    fun onMobileChatClosed() {
        debugLog("[JS->KT] onMobileChatClosed()")
        shouldOpenMobileChat = false
        notifier?.setVisibleConversation(null)
        _isHomeOverlayVisible.value = true
        evaluateJs("if (typeof window.setNativeHomeActive === 'function') window.setNativeHomeActive(true);")
    }

    @JavascriptInterface
    fun setActiveReplyTo(msgId: String) {
        activeReplyToState = msgId.trim()
    }

    @JavascriptInterface
    fun notifyHomeOverlayVisible(visible: Boolean) {
        _isHomeOverlayVisible.value = visible
        evaluateJs("if (typeof window.setNativeHomeActive === 'function') window.setNativeHomeActive($visible);")
    }

    @JavascriptInterface
    fun setSystemNotificationCount(count: Int) {
        val safeCount = count.coerceAtLeast(0)
        if (_homeState.value.systemNotificationCount != safeCount) {
            _homeState.value = _homeState.value.copy(systemNotificationCount = safeCount)
        }
    }

    fun showHomeOverlay() {
        _isNativeChatVisible.value = false
        _isHomeOverlayVisible.value = true
        evaluateJs("if (typeof window.setNativeHomeActive === 'function') window.setNativeHomeActive(true);")
    }

    fun openConversationFromHome(conversationId: String) {
        if (conversationId.isBlank()) return
        activeConversationIdState = conversationId
        shouldOpenMobileChat = true
        notifier?.setVisibleConversation(conversationId)
        if (!conversationMessageJobs.containsKey(conversationId)) {
            attachConversationCollector(conversationId)
        }
        markConversationRead(conversationId)
        val built = latestInitialData?.let { snap -> buildNativeChatUiState(snap, conversationId) }
        if (built != null) {
            _nativeChatState.value = built
        } else {
            getInitialDataInternal(forceOpenId = conversationId)
        }
        _isHomeOverlayVisible.value = false
        _isNativeChatVisible.value = true
    }

    fun openHomeWebAction(jsCall: String) {
        _isNativeChatVisible.value = false
        evaluateJs(jsCall)
        _isHomeOverlayVisible.value = false
    }

    fun isDevUnlocked(): Boolean = devLocalPrefs.getBoolean("unlocked", false)

    fun sendNativeChatText(
        conversationId: String,
        text: String,
        replyToId: String,
        isTiny: Boolean,
        tinyScale: Int,
        devBubbleColor: String?,
    ) {
        val clean = text.trim()
        if (clean.isEmpty() || conversationId.isBlank()) return
        val wireText =
            if (!isTiny && !devBubbleColor.isNullOrBlank()) {
                "\u2063BG:${devBubbleColor.trim()}\u2063$clean"
            } else {
                clean
            }
        sendTextMessage(conversationId, wireText, replyToId, isTiny, tinyScale)
    }

    fun startNativeVoiceRecord() {
        val hasAudioPerm =
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (!hasAudioPerm) {
            mainHandler.post { onRequestAudioPermission?.invoke() }
            return
        }
        mainHandler.post {
            val started = voiceRecorder.start()
            if (started) {
                nativeRecordedVoiceBytes = null
                nativeRecordedVoiceDurationSec = 0
                _nativeVoiceRecorder.value = ChatVoiceRecorderState(mode = ChatVoiceRecorderMode.RECORDING, elapsedSec = 0)
                nativeVoiceTimerJob?.cancel()
                nativeVoiceTimerJob =
                    scope.launch {
                        while (true) {
                            kotlinx.coroutines.delay(250L)
                            val cur = _nativeVoiceRecorder.value
                            if (cur.mode == ChatVoiceRecorderMode.RECORDING) {
                                _nativeVoiceRecorder.value = cur.copy(elapsedSec = (voiceRecorder.elapsedMs() / 1000L).toInt())
                            } else if (cur.mode != ChatVoiceRecorderMode.PAUSED) {
                                break
                            }
                        }
                    }
            }
        }
    }

    fun pauseResumeNativeVoiceRecord() {
        val cur = _nativeVoiceRecorder.value
        mainHandler.post {
            if (cur.mode == ChatVoiceRecorderMode.RECORDING) {
                if (voiceRecorder.pause()) {
                    _nativeVoiceRecorder.value =
                        cur.copy(
                            mode = ChatVoiceRecorderMode.PAUSED,
                            elapsedSec = (voiceRecorder.elapsedMs() / 1000L).toInt(),
                        )
                }
            } else if (cur.mode == ChatVoiceRecorderMode.PAUSED) {
                if (voiceRecorder.resume()) {
                    _nativeVoiceRecorder.value = cur.copy(mode = ChatVoiceRecorderMode.RECORDING)
                }
            }
        }
    }

    fun stopNativeVoiceToPreview() {
        nativeVoiceTimerJob?.cancel()
        val elapsedMs = voiceRecorder.elapsedMs()
        if (elapsedMs < MIN_VOICE_RECORD_MS) {
            voiceRecorder.cancel()
            _nativeVoiceRecorder.value = ChatVoiceRecorderState()
            return
        }
        scope.launch {
            val bytes = voiceRecorder.stop()
            val durationMs = bytes?.let { VoiceAudio.durationMs(it) }
            if (bytes == null || durationMs == null || durationMs < MIN_VOICE_RECORD_MS) {
                _nativeVoiceRecorder.value = ChatVoiceRecorderState()
                return@launch
            }
            val sec = (durationMs / 1000).coerceAtLeast(1)
            nativeRecordedVoiceBytes = bytes
            nativeRecordedVoiceDurationSec = sec
            _nativeVoiceRecorder.value =
                ChatVoiceRecorderState(
                    mode = ChatVoiceRecorderMode.PREVIEW,
                    elapsedSec = sec,
                    previewDurationSec = sec,
                )
        }
    }

    private fun releaseNativePreviewPlayer() {
        nativePreviewPlayerJob?.cancel()
        nativePreviewPlayerJob = null
        runCatching { nativePreviewPlayer?.stop() }
        runCatching { nativePreviewPlayer?.release() }
        nativePreviewPlayer = null
        runCatching { nativePreviewTempFile?.delete() }
        nativePreviewTempFile = null
    }

    fun cancelNativeVoiceRecord() {
        nativeVoiceTimerJob?.cancel()
        releaseNativePreviewPlayer()
        nativeRecordedVoiceBytes = null
        nativeRecordedVoiceDurationSec = 0
        mainHandler.post { voiceRecorder.cancel() }
        _nativeVoiceRecorder.value = ChatVoiceRecorderState()
    }

    fun toggleNativeVoicePreviewPlay() {
        val cur = _nativeVoiceRecorder.value
        if (cur.mode != ChatVoiceRecorderMode.PREVIEW) return
        val existing = nativePreviewPlayer
        if (existing != null) {
            runCatching {
                if (existing.isPlaying) {
                    existing.pause()
                    _nativeVoiceRecorder.value = cur.copy(previewPlaying = false)
                } else {
                    existing.start()
                    _nativeVoiceRecorder.value = cur.copy(previewPlaying = true)
                }
            }
            return
        }
        val bytes = nativeRecordedVoiceBytes ?: return
        runCatching {
            val tmp = java.io.File(context.cacheDir, "wavon_voice_preview.m4a")
            tmp.writeBytes(bytes)
            nativePreviewTempFile = tmp
            val mp =
                MediaPlayer().apply {
                    setDataSource(tmp.absolutePath)
                    prepare()
                    setOnCompletionListener {
                        _nativeVoiceRecorder.value =
                            _nativeVoiceRecorder.value.copy(previewPlaying = false, previewProgress = 0f)
                    }
                    start()
                }
            nativePreviewPlayer = mp
            _nativeVoiceRecorder.value = cur.copy(previewPlaying = true)
            nativePreviewPlayerJob?.cancel()
            nativePreviewPlayerJob =
                scope.launch {
                    while (true) {
                        kotlinx.coroutines.delay(100L)
                        val player = nativePreviewPlayer ?: break
                        val dur = runCatching { player.duration }.getOrDefault(0)
                        val pos = runCatching { player.currentPosition }.getOrDefault(0)
                        val playing = runCatching { player.isPlaying }.getOrDefault(false)
                        val frac = if (dur > 0) (pos.toFloat() / dur.toFloat()).coerceIn(0f, 1f) else 0f
                        _nativeVoiceRecorder.value =
                            _nativeVoiceRecorder.value.copy(previewPlaying = playing, previewProgress = frac)
                    }
                }
        }
    }

    fun seekNativeVoicePreview(fraction: Float) {
        val clamped = fraction.coerceIn(0f, 1f)
        val player = nativePreviewPlayer
        if (player != null) {
            runCatching {
                val dur = player.duration
                if (dur > 0) {
                    player.seekTo((dur * clamped).toInt())
                }
            }
        }
        _nativeVoiceRecorder.value = _nativeVoiceRecorder.value.copy(previewProgress = clamped)
    }

    fun toggleNativePendingAttachmentViewOnce() {
        val cur = _nativePendingAttachment.value ?: return
        if (!cur.isImage) return
        _nativePendingAttachment.value = cur.copy(viewOnce = !cur.viewOnce)
    }

    fun clearNativePendingAttachment() {
        val tok = nativePendingAttachmentToken
        nativePendingAttachmentToken = null
        if (!tok.isNullOrBlank()) {
            stagedAttachments.remove(tok)
        }
        _nativePendingAttachment.value = null
    }

    fun sendNativePendingAttachment(
        conversationId: String,
        caption: String,
        replyToId: String,
    ) {
        val att = _nativePendingAttachment.value ?: return
        val tok = nativePendingAttachmentToken ?: return
        nativePendingAttachmentToken = null
        _nativePendingAttachment.value = null
        sendStagedAttachment(conversationId, tok, replyToId, att.viewOnce)
        if (caption.isNotBlank()) {
            sendTextMessage(conversationId, caption.trim(), replyToId, false, 80)
        }
    }

    fun sendNativeVoiceRecord() {
        val convId = activeConversationIdState.ifBlank { Conversations.NEARBY }
        nativeVoiceTimerJob?.cancel()
        val elapsedMs = voiceRecorder.elapsedMs()
        if (elapsedMs < MIN_VOICE_RECORD_MS) {
            voiceRecorder.cancel()
            _nativeVoiceRecorder.value = ChatVoiceRecorderState()
            return
        }
        scope.launch {
            val bytes = voiceRecorder.stop()
            val durationMs = bytes?.let { VoiceAudio.durationMs(it) }
            _nativeVoiceRecorder.value = ChatVoiceRecorderState()
            if (bytes == null || durationMs == null || durationMs < MIN_VOICE_RECORD_MS) return@launch
            val sec = (durationMs / 1000).coerceAtLeast(1)
            val b64 = "data:${VoiceAudio.MIME};base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
            sendAttachment(convId, "voice", b64, "voice.m4a", bytes.size.toLong(), sec, false, "")
        }
    }

    fun sendNativeVoicePreview() {
        releaseNativePreviewPlayer()
        val convId = activeConversationIdState.ifBlank { Conversations.NEARBY }
        val bytes = nativeRecordedVoiceBytes
        val sec = nativeRecordedVoiceDurationSec.coerceAtLeast(1)
        nativeRecordedVoiceBytes = null
        nativeRecordedVoiceDurationSec = 0
        _nativeVoiceRecorder.value = ChatVoiceRecorderState()
        if (bytes == null || bytes.isEmpty()) return
        val b64 = "data:${VoiceAudio.MIME};base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
        sendAttachment(convId, "voice", b64, "voice.m4a", bytes.size.toLong(), sec, false, "")
    }

    private fun buildForwardTargets(data: UiInitialData): List<ChatForwardTarget> {
        val contactsById = data.contacts.associateBy { it.id }
        val verifiedIds = data.moderation?.verifiedUsers.orEmpty()
        return data.conversations.map { conv ->
            val peer = contactsById[conv.contactId]
            val isCommunity = conv.id == Conversations.NEARBY || conv.isRoom
            val title =
                when {
                    conv.title.isNotBlank() -> conv.title
                    peer != null -> peer.name
                    else -> conv.id.take(10)
                }
            val subtitle =
                when {
                    isCommunity -> tr("المجتمع المحلي", "Nearby Community")
                    conv.isGroup -> tr("مجموعة", "Group")
                    peer?.online == true -> tr("متصل الآن", "Online")
                    else -> peer?.status.orEmpty()
                }
            ChatForwardTarget(
                conversationId = conv.id,
                title = title,
                subtitle = subtitle,
                avatarData = peer?.avatar,
                isVerified = (peer?.verified == true) || (conv.contactId in verifiedIds),
                isGroup = conv.isGroup,
                isCommunity = isCommunity,
            )
        }
    }

    private fun buildNativeChatUiState(
        data: UiInitialData,
        conversationId: String,
    ): NativeChatUiState? {
        val conv = data.conversations.firstOrNull { it.id == conversationId } ?: return null
        val contactsById = data.contacts.associateBy { it.id }
        val peer = contactsById[conv.contactId]
        val mod = data.moderation
        val verifiedIds = mod?.verifiedUsers.orEmpty()
        val devNodeId = mod?.developerNodeId
        val isCommunity = conv.id == Conversations.NEARBY || conv.isRoom
        val isEnglish = data.settings["lang"] == "en" || AppLocaleManager.getLanguage(context) == AppLocaleManager.LANG_EN
        val title =
            when {
                conv.title.isNotBlank() -> conv.title
                peer != null -> peer.name
                else -> conv.id.take(10)
            }
        val subtitle =
            when {
                isCommunity -> tr("البث العام لجميع الأجهزة المجاورة", "Public broadcast to nearby devices")
                conv.isGroup -> peer?.status.orEmpty().ifBlank { tr("مجموعة", "Group") }
                peer?.online == true -> tr("متصل الآن", "Online")
                else -> peer?.status.orEmpty().ifBlank { tr("غير متصل", "Offline") }
            }

        val rawById = conv.messages.associateBy { it.id }
        val bgRegex = Regex("^\u2063BG:(#[0-9A-Fa-f]{6}|FX:[a-z0-9_]{2,24})\u2063([\\s\\S]*)$")

        val mappedMessages =
            conv.messages.map { m ->
                val isMine = m.senderId == "me" || m.senderId == data.currentUser.nodeId
                var displayText = m.text
                var bubbleToken = m.bubbleColor
                if (bubbleToken.isNullOrBlank()) {
                    val match = bgRegex.find(displayText)
                    if (match != null) {
                        bubbleToken = match.groupValues[1]
                        displayText = match.groupValues[2]
                    }
                }
                val replyTarget = m.replyTo?.takeIf { it.isNotBlank() }?.let { rawById[it] }
                val replyQuote =
                    replyTarget?.let { rt ->
                        val rtType = ChatMessageType.fromRaw(rt.type)
                        val rtPreview =
                            when {
                                rt.text.isNotBlank() -> rt.text
                                rtType == ChatMessageType.IMAGE -> tr("صورة", "Photo")
                                rtType == ChatMessageType.VOICE -> tr("رسالة صوتية", "Voice message")
                                rtType == ChatMessageType.FILE -> rt.fileName ?: tr("ملف", "File")
                                else -> ""
                            }
                        ChatReplyQuote(
                            messageId = rt.id,
                            senderName = rt.senderName.ifBlank { if (rt.senderId == "me") data.currentUser.name else title },
                            previewText = rtPreview,
                            thumbnailData = if (rtType == ChatMessageType.IMAGE && !rt.viewOnce) rt.data else null,
                            isImage = rtType == ChatMessageType.IMAGE,
                            isVoice = rtType == ChatMessageType.VOICE,
                            isTiny = rt.isTiny,
                        )
                    }
                val status =
                    when {
                        m.failed -> ChatMessageStatus.FAILED
                        m.read -> ChatMessageStatus.READ
                        m.delivered -> ChatMessageStatus.DELIVERED
                        m.pending -> ChatMessageStatus.PENDING
                        else -> ChatMessageStatus.SENT
                    }
                val groupedReactions =
                    ChatMessageLogic.aggregateReactions(
                        m.reactionEntries.map { Triple(it.emoji, it.userId, it.isMine) },
                    )
                val senderPeer = contactsById[m.senderId]
                ChatMessageItem(
                    id = m.id,
                    senderId = m.senderId,
                    senderName = m.senderName.ifBlank { if (isMine) data.currentUser.name else (senderPeer?.name ?: title) },
                    isMine = isMine,
                    timestampMs = m.ts,
                    sentAtMs = m.sentAt,
                    arrivedAtMs = m.arrivedAt,
                    text = displayText,
                    type = ChatMessageType.fromRaw(m.type),
                    mediaData = m.data,
                    attachmentHash = m.attachmentHash,
                    blobAvailable = m.blobAvailable,
                    fileName = m.fileName,
                    fileSizeBytes = m.fileSize,
                    voiceDurationSec = m.duration,
                    voiceDurationMs = m.durationMs,
                    voicePeaks = m.voicePeaks.orEmpty(),
                    viewOnce = m.viewOnce,
                    viewed = m.viewed,
                    isTiny = m.isTiny,
                    tinyScale = m.tinyScale,
                    bubbleColorToken = bubbleToken,
                    senderVerified = (!isMine && ((senderPeer?.verified == true) || (m.senderId in verifiedIds))) || (isMine && data.currentUser.nodeId in verifiedIds),
                    senderDevBadge = m.senderId == devNodeId || (isMine && isDevUnlocked()),
                    replyToId = m.replyTo,
                    replyQuote = replyQuote,
                    status = status,
                    reactions = groupedReactions,
                    deleted = m.deleted,
                )
            }

        val pinnedIds = mod?.pinnedByConv?.get(conv.id).orEmpty()
        val pinnedList =
            pinnedIds.mapNotNull { pid ->
                val target = mappedMessages.firstOrNull { it.id == pid && !it.deleted } ?: return@mapNotNull null
                ChatPinnedMessage(
                    messageId = target.id,
                    senderName = target.senderName,
                    snippet = target.text.ifBlank { target.fileName ?: tr("مرفق", "Attachment") },
                )
            }

        val myId = data.currentUser.nodeId
        val isDev = isDevUnlocked()
        val canModPin = isCommunity && (isDev || mod?.moderators?.contains(myId) == true)
        val activeMute = if (isCommunity && !isDev) moderationEngine.activeMuteFor(myId) else null
        val muteNotice =
            if (activeMute != null) {
                val mins = ((activeMute.expiresAtMs - System.currentTimeMillis()) / 60_000L).coerceAtLeast(1L)
                tr("تم كتمك مؤقتاً في المجتمع (المتبقي ~$mins دقيقة)", "You are muted in Community (~$mins min left)")
            } else {
                ""
            }

        return NativeChatUiState(
            header =
                ChatHeaderInfo(
                    conversationId = conv.id,
                    peerId = conv.contactId,
                    title = title,
                    subtitle = subtitle,
                    avatar = peer?.avatar,
                    online = peer?.online == true,
                    isTyping = conv.id in activeTypingConvs,
                    isGroup = conv.isGroup,
                    isCommunity = isCommunity,
                    verified = (peer?.verified == true) || (conv.contactId in verifiedIds),
                    devBadge = conv.contactId == devNodeId,
                    canCall = !isCommunity && !conv.isGroup,
                ),
            messages = mappedMessages,
            pinnedMessages = pinnedList,
            unreadCountOnOpen = conv.unread,
            hasMoreHistory = conv.hasMoreHistory,
            isCommunityMuted = activeMute != null,
            communityMuteNotice = muteNotice,
            canUnpinMessages = canModPin,
            devBubbleToolsEnabled = isDev,
            activeVoicePlayback = _nativeVoicePlayback.value,
            isEnglish = isEnglish,
        )
    }

    private fun mapSingleUiMessageToChatItem(
        m: UiMessage,
        existingById: Map<String, ChatMessageItem>,
        fallbackTitle: String,
    ): ChatMessageItem {
        val snap = latestInitialData
        val myId = snap?.currentUser?.nodeId.orEmpty()
        val myName = snap?.currentUser?.name.orEmpty().ifBlank { tr("أنا", "Me") }
        val contactsById = snap?.contacts?.associateBy { it.id }.orEmpty()
        val mod = snap?.moderation
        val verifiedIds = mod?.verifiedUsers.orEmpty()
        val devNodeId = mod?.developerNodeId
        val isMine = m.senderId == "me" || (myId.isNotBlank() && m.senderId == myId)
        val bgRegex = Regex("^\u2063BG:(#[0-9A-Fa-f]{6}|FX:[a-z0-9_]{2,24})\u2063([\\s\\S]*)$")
        var displayText = m.text
        var bubbleToken = m.bubbleColor
        if (bubbleToken.isNullOrBlank()) {
            val match = bgRegex.find(displayText)
            if (match != null) {
                bubbleToken = match.groupValues[1]
                displayText = match.groupValues[2]
            }
        }
        val replyQuote =
            m.replyTo?.takeIf { it.isNotBlank() }?.let { rid -> existingById[rid] }?.let { rt ->
                val rtPreview =
                    when {
                        rt.text.isNotBlank() -> rt.text
                        rt.type == ChatMessageType.IMAGE -> tr("صورة", "Photo")
                        rt.type == ChatMessageType.VOICE -> tr("رسالة صوتية", "Voice message")
                        rt.type == ChatMessageType.FILE -> rt.fileName ?: tr("ملف", "File")
                        else -> ""
                    }
                ChatReplyQuote(
                    messageId = rt.id,
                    senderName = rt.senderName,
                    previewText = rtPreview,
                    thumbnailData = if (rt.type == ChatMessageType.IMAGE && !rt.viewOnce) rt.mediaData else null,
                    isImage = rt.type == ChatMessageType.IMAGE,
                    isVoice = rt.type == ChatMessageType.VOICE,
                    isTiny = rt.isTiny,
                )
            }
        val status =
            when {
                m.failed -> ChatMessageStatus.FAILED
                m.read -> ChatMessageStatus.READ
                m.delivered -> ChatMessageStatus.DELIVERED
                m.pending -> ChatMessageStatus.PENDING
                else -> ChatMessageStatus.SENT
            }
        val groupedReactions =
            ChatMessageLogic.aggregateReactions(
                m.reactionEntries.map { Triple(it.emoji, it.userId, it.isMine) },
            )
        val senderPeer = contactsById[m.senderId]
        return ChatMessageItem(
            id = m.id,
            senderId = m.senderId,
            senderName = m.senderName.ifBlank { if (isMine) myName else (senderPeer?.name ?: fallbackTitle) },
            isMine = isMine,
            timestampMs = m.ts,
            sentAtMs = m.sentAt,
            arrivedAtMs = m.arrivedAt,
            text = displayText,
            type = ChatMessageType.fromRaw(m.type),
            mediaData = m.data,
            attachmentHash = m.attachmentHash,
            blobAvailable = m.blobAvailable,
            fileName = m.fileName,
            fileSizeBytes = m.fileSize,
            voiceDurationSec = m.duration,
            voiceDurationMs = m.durationMs,
            voicePeaks = m.voicePeaks.orEmpty(),
            viewOnce = m.viewOnce,
            viewed = m.viewed,
            isTiny = m.isTiny,
            tinyScale = m.tinyScale,
            bubbleColorToken = bubbleToken,
            senderVerified = (!isMine && ((senderPeer?.verified == true) || (m.senderId in verifiedIds))) || (isMine && myId in verifiedIds),
            senderDevBadge = m.senderId == devNodeId || (isMine && isDevUnlocked()),
            replyToId = m.replyTo,
            replyQuote = replyQuote,
            status = status,
            reactions = groupedReactions,
            deleted = m.deleted,
        )
    }

    private fun upsertNativeChatMessage(
        convId: String,
        uiMsg: UiMessage,
    ) {
        val cur = _nativeChatState.value ?: return
        if (cur.header.conversationId != convId) return
        val existingById = cur.messages.associateBy { it.id }
        val mapped = mapSingleUiMessageToChatItem(uiMsg, existingById, cur.header.title)
        val nextList =
            if (existingById.containsKey(mapped.id)) {
                cur.messages.map { if (it.id == mapped.id) mapped else it }
            } else {
                ChatMessageLogic.sortMessagesCausally(cur.messages + mapped)
            }
        _nativeChatState.value = cur.copy(messages = nextList)
    }

    private fun updateNativeChatReactions(
        convId: String,
        msgId: String,
        entries: List<UiReaction>,
    ) {
        val cur = _nativeChatState.value ?: return
        if (cur.header.conversationId != convId) return
        val grouped = ChatMessageLogic.aggregateReactions(entries.map { Triple(it.emoji, it.userId, it.isMine) })
        _nativeChatState.value =
            cur.copy(
                messages = cur.messages.map { if (it.id == msgId) it.copy(reactions = grouped) else it },
            )
    }

    private fun prependNativeOlderMessages(
        convId: String,
        olderUiMsgs: List<UiMessage>,
        hasMore: Boolean,
    ) {
        val cur = _nativeChatState.value ?: return
        if (cur.header.conversationId != convId) return
        val existingIds = cur.messages.mapTo(HashSet()) { it.id }
        val existingById = cur.messages.associateBy { it.id }
        val mappedOlder =
            olderUiMsgs
                .filter { it.id !in existingIds }
                .map { mapSingleUiMessageToChatItem(it, existingById, cur.header.title) }
        val merged = ChatMessageLogic.sortMessagesCausally(mappedOlder + cur.messages)
        _nativeChatState.value =
            cur.copy(
                messages = merged,
                hasMoreHistory = hasMore,
                isLoadingOlder = false,
            )
    }

    fun togglePinFromHome(
        conversationId: String,
        pinned: Boolean,
    ) {
        pinStore.setPinned(conversationId, pinned)
        _homeState.value =
            _homeState.value.copy(
                conversations =
                    _homeState.value.conversations.map {
                        if (it.id == conversationId) it.copy(pinned = pinned) else it
                    },
            )
    }

    fun toggleMuteFromHome(
        conversationId: String,
        muted: Boolean,
    ) {
        evaluateJs("(function(){ var c = state && state.conversations ? state.conversations.find(function(x){ return x.id === '${escapeJs(conversationId)}'; }) : null; if (c) { c.muted = $muted; if (typeof save === 'function') save(); if (typeof renderAll === 'function') renderAll(); } })();")
        _homeState.value =
            _homeState.value.copy(
                conversations =
                    _homeState.value.conversations.map {
                        if (it.id == conversationId) it.copy(muted = muted) else it
                    },
            )
    }

    fun toggleArchiveFromHome(
        conversationId: String,
        archived: Boolean,
    ) {
        evaluateJs("(function(){ var c = state && state.conversations ? state.conversations.find(function(x){ return x.id === '${escapeJs(conversationId)}'; }) : null; if (c) { c.archived = $archived; if ($archived && state.activeConversationId === c.id) state.activeConversationId = null; if (typeof save === 'function') save(); if (typeof renderAll === 'function') renderAll(); } })();")
        _homeState.value =
            _homeState.value.copy(
                conversations =
                    _homeState.value.conversations.map {
                        if (it.id == conversationId) it.copy(archived = archived) else it
                    },
            )
    }

    fun markReadFromHome(conversationId: String) {
        markConversationRead(conversationId)
        _homeState.value =
            _homeState.value.copy(
                conversations =
                    _homeState.value.conversations.map {
                        if (it.id == conversationId) it.copy(unread = 0) else it
                    },
            )
    }

    fun clearMessagesFromHome(conversationId: String) {
        clearConversationMessages(conversationId)
        _homeState.value =
            _homeState.value.copy(
                conversations =
                    _homeState.value.conversations.map {
                        if (it.id == conversationId) {
                            it.copy(
                                lastMessagePreview = "",
                                lastMessageTs = 0L,
                                lastMessageFromMe = false,
                                lastMessageIsTiny = false,
                                lastMessageTick = HomeMessageTick.NONE,
                                unread = 0,
                                searchableText = "",
                            )
                        } else {
                            it
                        }
                    },
            )
    }

    fun openConversationDetailsFromHome(
        conversationId: String,
        isGroup: Boolean,
    ) {
        navigateToNativeScreen(if (isGroup) "groupDetails" else "profileDetails", conversationId)
    }

    fun deleteConversationFromHome(conversationId: String) {
        deleteConversationThread(conversationId)
        _homeState.value =
            _homeState.value.copy(
                conversations = _homeState.value.conversations.filterNot { it.id == conversationId },
            )
    }

    fun startMeshFromHome() {
        scope.launch { settingsStore.setMeshEnabled(true) }
        _homeState.value = _homeState.value.copy(meshEnabled = true)
    }

    private fun buildHomeUiState(data: UiInitialData): HomeUiState {
        val contactsById = data.contacts.associateBy { it.id }
        val rows =
            data.conversations.map { conv ->
                val peer = contactsById[conv.contactId]
                val lastMsg = conv.messages.lastOrNull { !it.deleted }
                val preview =
                    when {
                        lastMsg == null -> ""
                        lastMsg.viewOnce -> tr("📷 صورة للعرض مرة واحدة", "📷 View once photo")
                        lastMsg.type == "image" -> tr("📷 صورة", "📷 Photo")
                        lastMsg.type == "video" -> tr("🎥 فيديو", "🎥 Video")
                        lastMsg.type == "voice" -> tr("🎤 رسالة صوتية", "🎤 Voice message")
                        lastMsg.type == "file" -> "📎 ${lastMsg.fileName ?: tr("ملف", "File")}"
                        else -> lastMsg.text.replace("\n", " ").trim()
                    }
                val fromMe = lastMsg?.senderId == "me"
                val tick =
                    when {
                        lastMsg == null || !fromMe -> HomeMessageTick.NONE
                        lastMsg.failed -> HomeMessageTick.FAILED
                        lastMsg.read -> HomeMessageTick.READ
                        lastMsg.delivered -> HomeMessageTick.DELIVERED
                        lastMsg.pending -> HomeMessageTick.PENDING
                        else -> HomeMessageTick.SENT
                    }
                val title =
                    when {
                        conv.title.isNotBlank() -> conv.title
                        peer != null -> peer.name
                        else -> conv.id.take(10)
                    }
                val isCommunity = conv.id == "nearby" || conv.isRoom
                val peerCosmetics = peer?.cosmetics
                val searchable =
                    conv.messages
                        .filter { !it.deleted && it.text.isNotBlank() }
                        .takeLast(80)
                        .joinToString(" ") { it.text }
                        .take(2000)
                val isTinyMsg = lastMsg != null && (lastMsg.isTiny || lastMsg.text.startsWith("\u2063TINY:"))
                HomeConversationRow(
                    id = conv.id,
                    contactId = conv.contactId,
                    title = title,
                    avatar = peer?.avatar,
                    isGroup = conv.isGroup,
                    isRoom = conv.isRoom,
                    isCommunity = isCommunity,
                    online = peer?.online == true,
                    verified = peer?.verified == true,
                    devBadge = peerCosmetics?.badge == true,
                    cosmeticFrame = peerCosmetics?.frame ?: "none",
                    pinned = conv.pinned,
                    archived = conv.archived,
                    muted = conv.muted,
                    unread = conv.unread,
                    lastMessagePreview = preview,
                    lastMessageTs = lastMsg?.ts ?: 0L,
                    lastMessageFromMe = fromMe,
                    lastMessageIsTiny = isTinyMsg,
                    lastMessageTick = tick,
                    searchableText = searchable,
                )
            }
        val connected =
            data.contacts
                .filter { it.online && !it.isRoom && !it.isGroup }
                .take(12)
                .map { HomeConnectedPeer(id = it.id, name = it.name, avatar = it.avatar, online = true) }

        return HomeUiState(
            systemNotificationCount = _homeState.value.systemNotificationCount,
            currentUser =
                HomeUserHeader(
                    id = data.currentUser.nodeId,
                    name = data.currentUser.name.ifBlank { data.currentUser.alias },
                    status = data.currentUser.bio,
                    avatar = data.currentUser.avatar,
                    verified = data.currentUser.cosmetics?.badge == true,
                    devBadge = data.currentUser.cosmetics?.badge == true,
                    cosmeticFrame = data.currentUser.cosmetics?.frame ?: "none",
                ),
            conversations = rows,
            connectedPeers = connected,
            requestCount = data.requestCount,
            meshEnabled = data.meshEnabled,
            activeConversationId = data.activeConversationId ?: activeConversationIdState,
            isLoaded = true,
        )
    }

    @JavascriptInterface
    fun setActiveConversationVisible(conversationId: String) {
        val visibleId = conversationId.trim().takeIf { it.isNotBlank() }
        debugLog("[JS->KT] setActiveConversationVisible(visibleId=$visibleId)")
        if (visibleId != null) {
            activeConversationIdState = visibleId
            shouldOpenMobileChat = true
        }
        notifier?.setVisibleConversation(visibleId)
    }

    @JavascriptInterface
    fun startOrOpenConversation(peerId: String) {
        if (peerId.isBlank()) return
        debugLog("[JS->KT] startOrOpenConversation(peerId=$peerId)")
        activeConversationIdState = peerId
        shouldOpenMobileChat = true
        notifier?.setVisibleConversation(peerId)
        openConversationJob?.cancel()
        openConversationJob =
            scope.launch {
                if (isDestroyed) return@launch
                withContext(Dispatchers.IO) {
                    if (peerId != Conversations.NEARBY) {
                        runCatching { settingsStore.accept(peerId) }
                    }
                    if (Conversations.kindFor(peerId) == ConversationKind.DM) {
                        runCatching { meshController.importContact(peerId) }
                    }
                }
                debugLog("[KT->ENGINE] startOrOpenConversation accept+importContact done for $peerId")
                if (!conversationMessageJobs.containsKey(peerId)) {
                    attachConversationCollector(peerId)
                }
                markConversationRead(peerId)
                loadConversationMessages(peerId)
                _isHomeOverlayVisible.value = false
                _isNativeChatVisible.value = true
                latestInitialData?.let { snap ->
                    val built = buildNativeChatUiState(snap, peerId)
                    if (built != null) {
                        _nativeChatState.value = built
                    } else {
                        getInitialDataInternal(forceOpenId = peerId)
                    }
                } ?: getInitialDataInternal(forceOpenId = peerId)
                debugLog("[KT->JS] firing onOpenConversation($peerId)")
                evaluateJs(
                    "if (window.KnitBridge && window.KnitBridge.onOpenConversation) " +
                        "window.KnitBridge.onOpenConversation('${escapeJs(peerId)}');",
                )
            }
    }

    private suspend fun loadConversationMessages(convId: String) {
        if (isDestroyed || convId.isBlank()) return
        try {
            val myNodeId = identity.nodeId()
            val dir = withContext(Dispatchers.IO) { peerRepository.observeDirectory().first() }
            val messages =
                withContext(Dispatchers.IO) {
                    messageRepository.observeNewestMessages(convId, INITIAL_HISTORY_PAGE_SIZE).first()
                }
            val reactionsInConv =
                withContext(Dispatchers.IO) {
                    reactionRepository.observeReactionsIn(convId).first()
                }.groupBy { it.messageId }

            // CONFIRMED FIX — DO NOT REVERT: Chronological ordering uses local arrival time (arrivedAt) for incoming
            // messages and strictly monotonic effectiveTs so skewed remote device clocks never reorder messages.
            val sortedMessages =
                messages.sortedWith(
                    compareBy<MessageEntity> { if (it.senderId == myNodeId) it.sentAt else (it.arrivedAt ?: it.sentAt) }
                        .thenBy { it.sentAt }
                        .thenBy { it.id },
                )
            val effectiveTsById = HashMap<String, Long>(sortedMessages.size)
            var lastAssignedTs = 0L
            for (sm in sortedMessages) {
                var t = if (sm.senderId == myNodeId) sm.sentAt else (sm.arrivedAt ?: sm.sentAt)
                val replyTs = sm.replyToId?.let { effectiveTsById[it] }
                if (replyTs != null && t <= replyTs) t = replyTs + 1L
                if (t <= lastAssignedTs) t = lastAssignedTs + 1L
                effectiveTsById[sm.id] = t
                lastAssignedTs = t
            }
            val maxReadIdx =
                sortedMessages.indexOfLast { m ->
                    m.senderId == myNodeId &&
                        reactionsInConv[m.id]?.any { r -> r.emoji == "\u2063READ\u2063" && r.reactorNodeId != myNodeId } == true
                }
            val maxReadSentAt =
                messages
                    .filter { m ->
                        m.senderId == myNodeId &&
                            reactionsInConv[m.id]?.any { r -> r.emoji == "\u2063READ\u2063" && r.reactorNodeId != myNodeId } == true
                    }.maxOfOrNull { it.sentAt } ?: -1L

            applyModerationPass(sortedMessages, myNodeId, dir)
            val uiMsgs =
                sortedMessages.mapIndexedNotNull { idx, m ->
                    val rawReacts = reactionsInConv[m.id]?.filter { !it.emoji.isNullOrBlank() && it.emoji != "\u2063READ\u2063" }.orEmpty()
                    val rList = rawReacts.mapNotNull { it.emoji }
                    val rEntries = rawReacts.map { r ->
                        val isMine = r.reactorNodeId == myNodeId
                        UiReaction(emoji = r.emoji!!, userId = if (isMine) "me" else r.reactorNodeId, isMine = isMine)
                    }
                    runCatching {
                        m.toUiMessageOrNull(
                            myNodeId = myNodeId,
                            dir = dir,
                            blobs = blobs,
                            reactionsList = rList,
                            reactionEntries = rEntries,
                            isReadByPeer = (m.senderId == myNodeId && (idx <= maxReadIdx || m.sentAt <= maxReadSentAt)),
                            effectiveTs = effectiveTsById[m.id],
                            includeMedia = true,
                        )
                    }.getOrNull()
                }

            for (m in uiMsgs) {
                knownMessageStates[m.id] =
                    MessageDeliverySnapshot(
                        pending = m.pending,
                        delivered = m.delivered,
                        read = m.read,
                        failed = m.failed,
                        blobAvailable = m.blobAvailable,
                        hasBlobData = m.data != null,
                        reactionsKey = canonicalReactionsKey(m.reactionEntries),
                    )
            }

            val oldestRaw = messages.minWithOrNull(compareBy<MessageEntity>({ it.sentAt }, { it.id }))
            val hasMore =
                if (oldestRaw != null) {
                    withContext(Dispatchers.IO) {
                        messageRepository.loadOlderMessages(convId, oldestRaw.sentAt, oldestRaw.id, 1).isNotEmpty()
                    }
                } else {
                    false
                }
            val oldestCursorSentAt = oldestRaw?.sentAt ?: 0L
            val oldestCursorId = oldestRaw?.id.orEmpty()
            val msgsJson = sanitizeJsonForJs(json.encodeToString(uiMsgs))
            evaluateJs(
                "if (window.KnitBridge && window.KnitBridge.onConversationLoaded) " +
                    "window.KnitBridge.onConversationLoaded('${escapeJs(convId)}', $msgsJson, $hasMore, $oldestCursorSentAt, '${escapeJs(oldestCursorId)}');",
            )
        } catch (e: Exception) {
            if (e !is CancellationException) {
                Log.e(KNIT_UI_TAG, "Error loading conversation messages for $convId", e)
            }
        }
    }


    /**
     * Keyset-cursor pagination for scrolling upward through arbitrarily long conversation histories
     * (1,000+ messages). Loads strictly older rows from Room without offset drift, preserves causal
     * ordering and attachments, and delivers the page to `window.KnitBridge.onOlderMessagesLoaded`.
     */
    @JavascriptInterface
    fun loadOlderMessages(
        convId: String,
        beforeSentAt: Long,
        beforeId: String,
        limit: Int,
    ) {
        if (isDestroyed || convId.isBlank() || beforeSentAt <= 0L || beforeId.isBlank()) return
        val pageSize = limit.coerceIn(20, 200)
        _nativeChatState.value?.let { cur ->
            if (cur.header.conversationId == convId) {
                _nativeChatState.value = cur.copy(isLoadingOlder = true)
            }
        }
        scope.launch(Dispatchers.IO) {
            try {
                val myNodeId = identity.nodeId()
                val rawPage = messageRepository.loadOlderMessages(convId, beforeSentAt, beforeId, pageSize)
                if (rawPage.isEmpty()) {
                    prependNativeOlderMessages(convId, emptyList(), false)
                    evaluateJs(
                        "if (window.KnitBridge && window.KnitBridge.onOlderMessagesLoaded) " +
                            "window.KnitBridge.onOlderMessagesLoaded('${escapeJs(convId)}', [], false, 0, '');",
                    )
                    return@launch
                }
                val dir = peerRepository.observeDirectory().first()
                val reactionsInConv = reactionRepository.observeReactionsIn(convId).first().groupBy { it.messageId }

                // Preserve causal ordering (arrivedAt for incoming, sentAt for own, id tiebreak)
                val sortedPage =
                    rawPage.sortedWith(
                        compareBy<MessageEntity> { if (it.senderId == myNodeId) it.sentAt else (it.arrivedAt ?: it.sentAt) }
                            .thenBy { it.sentAt }
                            .thenBy { it.id },
                    )
                val effectiveTsById = HashMap<String, Long>(sortedPage.size)
                var lastAssignedTs = 0L
                for (sm in sortedPage) {
                    var t = if (sm.senderId == myNodeId) sm.sentAt else (sm.arrivedAt ?: sm.sentAt)
                    val replyTs = sm.replyToId?.let { effectiveTsById[it] }
                    if (replyTs != null && t <= replyTs) t = replyTs + 1L
                    if (t <= lastAssignedTs) t = lastAssignedTs + 1L
                    effectiveTsById[sm.id] = t
                    lastAssignedTs = t
                }
                val maxReadSentAt =
                    rawPage
                        .filter { m ->
                            m.senderId == myNodeId &&
                                reactionsInConv[m.id]?.any { r -> r.emoji == "\u2063READ\u2063" && r.reactorNodeId != myNodeId } == true
                        }.maxOfOrNull { it.sentAt } ?: -1L

                applyModerationPass(sortedPage, myNodeId, dir)
                val uiMsgs =
                    sortedPage.mapNotNull { m ->
                        val rawReacts = reactionsInConv[m.id]?.filter { !it.emoji.isNullOrBlank() && it.emoji != "\u2063READ\u2063" }.orEmpty()
                        val rList = rawReacts.mapNotNull { it.emoji }
                        val rEntries = rawReacts.map { r ->
                            val isMine = r.reactorNodeId == myNodeId
                            UiReaction(emoji = r.emoji!!, userId = if (isMine) "me" else r.reactorNodeId, isMine = isMine)
                        }
                        runCatching {
                            m.toUiMessageOrNull(
                                myNodeId = myNodeId,
                                dir = dir,
                                blobs = blobs,
                                reactionsList = rList,
                                reactionEntries = rEntries,
                                isReadByPeer = (m.senderId == myNodeId && m.sentAt <= maxReadSentAt),
                                effectiveTs = effectiveTsById[m.id],
                                includeMedia = true,
                            )
                        }.getOrNull()
                    }

                val oldestRaw = rawPage.minWithOrNull(compareBy<MessageEntity>({ it.sentAt }, { it.id }))
                val hasMore =
                    if (oldestRaw != null) {
                        messageRepository.loadOlderMessages(convId, oldestRaw.sentAt, oldestRaw.id, 1).isNotEmpty()
                    } else {
                        false
                    }
                val nextCursorSentAt = oldestRaw?.sentAt ?: 0L
                val nextCursorId = oldestRaw?.id.orEmpty()
                prependNativeOlderMessages(convId, uiMsgs, hasMore)
                val msgsJson = sanitizeJsonForJs(json.encodeToString(uiMsgs))
                evaluateJs(
                    "if (window.KnitBridge && window.KnitBridge.onOlderMessagesLoaded) " +
                        "window.KnitBridge.onOlderMessagesLoaded('${escapeJs(convId)}', $msgsJson, $hasMore, $nextCursorSentAt, '${escapeJs(nextCursorId)}');",
                )
            } catch (e: Exception) {
                if (e !is CancellationException) {
                    Log.e(KNIT_UI_TAG, "Error loading older messages for $convId", e)
                }
            }
        }
    }

    private fun getInitialDataInternal(forceOpenId: String? = null) {
        initialDataJob?.cancel()
        initialDataJob =
            scope.launch {
                if (isDestroyed) return@launch
            try {
                val myNodeId = identity.nodeId()
                val myAlias = Alias.aliasFor(myNodeId)
                val storedName = withContext(Dispatchers.IO) { settingsStore.displayName.first() }
                val myName = displayNameFor(storedName, myNodeId)
                val myStatus = withContext(Dispatchers.IO) { settingsStore.status.first() }
                val openToChat = withContext(Dispatchers.IO) { settingsStore.openToChat.first() }
                val avatarVisibility = withContext(Dispatchers.IO) { settingsStore.avatarVisibility.first() }
                val myAvatarHash = withContext(Dispatchers.IO) { settingsStore.ownAvatarHash.first() }
                val myCreatedAt = withContext(Dispatchers.IO) { settingsStore.accountCreatedAt.first() }?.takeIf { it > 0L }
                val myAvatarB64 = cachedAvatarB64(myAvatarHash)

                val decodedMyStatus = DevCosmeticsCodec.decode(myStatus)
                val currentUser =
                    UiUserProfile(
                        nodeId = myNodeId,
                        alias = myAlias,
                        name = myName,
                        bio = decodedMyStatus.cleanText,
                        avatar = myAvatarB64,
                        openToChat = openToChat,
                        avatarVisibility = avatarVisibility,
                        cosmetics = decodedMyStatus.cosmetics,
                        accountCreatedAt = myCreatedAt,
                    )

                val dir = withContext(Dispatchers.IO) { peerRepository.observeDirectory().first() }
                val onlineNeighbors = meshController.neighbors.value.map { it.nodeId }.toSet()

                val blockedIds = withContext(Dispatchers.IO) { settingsStore.blockedNodeIds.first() }
                val acceptedIds = withContext(Dispatchers.IO) { settingsStore.acceptedConversations.first() }
                val lastReadMap = withContext(Dispatchers.IO) { settingsStore.lastReadAll.first() }
                val activeGroups = withContext(Dispatchers.IO) { groupRepository.active() }
                val groupsById = activeGroups.associateBy { it.groupId }
                val authoredConvs =
                    withContext(Dispatchers.IO) {
                        messageRepository.observeConversationsIAuthoredIn(myNodeId).first().toSet()
                    }
                val groupSenders =
                    withContext(Dispatchers.IO) {
                        messageRepository.observeGroupSenders(blockedIds).first()
                    }
                val verifiedIds = dir.peers.filter { it.verified }.map { it.nodeId }.toSet()

                val uiContacts =
                    buildUiContactsList(
                        myNodeId = myNodeId,
                        dir = dir,
                        onlineNeighbors = onlineNeighbors,
                        blockedIds = blockedIds,
                        activeGroups = activeGroups,
                        acceptedIds = acceptedIds,
                        verifiedIds = verifiedIds,
                        authoredConvs = authoredConvs,
                        groupSenders = groupSenders,
                    )

                // Determine visible conversations vs pending message requests.
                // Include acceptedIds, verifiedIds, and onlineNeighbors in candidateConvs so newly started 1:1 DMs
                // and accepted/verified/discovered contacts persist in the conversation list even at 0 messages.
                val allDbConvs =
                    withContext(Dispatchers.IO) {
                        messageRepository.observeConversations(blockedIds).first().toSet()
                    }
                val candidateConvs =
                    (
                        listOf(Conversations.NEARBY) +
                            activeGroups.map { it.groupId } +
                            allDbConvs +
                            acceptedIds +
                            verifiedIds +
                            onlineNeighbors
                    ).distinct()

                var pendingRequestsCount = 0
                val visibleConvIds = mutableListOf<String>()

                for (cid in candidateConvs) {
                    if (cid.isBlank() || cid == myNodeId || cid in blockedIds) continue
                    val kind = Conversations.kindFor(cid)
                    if (kind == ConversationKind.GROUP && cid !in groupsById) continue

                    val accepted =
                        Conversations.isAccepted(
                            conversationId = cid,
                            accepted = acceptedIds,
                            verifiedNodeIds = verifiedIds,
                            authoredConversationIds = authoredConvs,
                            groupSenders = groupSenders[cid].orEmpty(),
                            allowDirectFromAnyone = openToChat,
                        )
                    if (accepted) {
                        visibleConvIds.add(cid)
                    } else if (cid in allDbConvs || cid in groupsById) {
                        pendingRequestsCount++
                    }
                }

                // Ensure activeConversationIdState / forceOpenId is always in visibleConvIds and contacts
                val explicitOpenId = forceOpenId ?: (if (shouldOpenMobileChat) activeConversationIdState else initialConversationId)
                if (!explicitOpenId.isNullOrBlank() && explicitOpenId !in visibleConvIds) {
                    visibleConvIds.add(explicitOpenId)
                    if (uiContacts.none { it.id == explicitOpenId }) {
                        val grp = groupsById[explicitOpenId]
                        if (grp != null) {
                            val memberIds = GroupMembersStore.decode(grp.members)
                            val title = groupTitle(grp.name, memberIds, myNodeId, tr("مجموعة", "Group")) { id -> dir.label(id).text }
                            uiContacts.add(
                                UiPeer(
                                    id = grp.groupId,
                                    name = title,
                                    status = tr("مجموعة (${memberIds.size} أعضاء)", "Group (${memberIds.size} members)"),
                                    online = true,
                                    isGroup = true,
                                ),
                            )
                        } else {
                            val label = dir.label(explicitOpenId).text.ifBlank { Alias.aliasFor(explicitOpenId) }
                            uiContacts.add(
                                UiPeer(
                                    id = explicitOpenId,
                                    name = label,
                                    status = "",
                                    online = explicitOpenId in onlineNeighbors,
                                ),
                            )
                        }
                    }
                }

                val precomputedActiveId = explicitOpenId ?: activeConversationIdState.ifBlank { Conversations.NEARBY }
                val uiConversations = mutableListOf<UiConversation>()
                for (convId in visibleConvIds) {
                    if (!conversationMessageJobs.containsKey(convId)) {
                        attachConversationCollector(convId)
                    }

                    val messages =
                        runCatching {
                            withContext(Dispatchers.IO) {
                                messageRepository.observeNewestMessages(convId, INITIAL_HISTORY_PAGE_SIZE).first()
                            }
                        }.getOrDefault(emptyList())
                    val reactionsInConv =
                        runCatching {
                            withContext(Dispatchers.IO) {
                                reactionRepository.observeReactionsIn(convId).first()
                            }.groupBy { it.messageId }
                        }.getOrDefault(emptyMap())

                    // CONFIRMED FIX — DO NOT REVERT: Local arrival time + monotonic effectiveTs prevents skewed-clock reordering.
                    val sortedMessages = messages.sortedWith(compareBy<MessageEntity> { if (it.senderId == myNodeId) it.sentAt else (it.arrivedAt ?: it.sentAt) }.thenBy { it.sentAt }.thenBy { it.id })
                    val effectiveTsById = HashMap<String, Long>(sortedMessages.size)
                    var lastAssignedTs = 0L
                    for (sm in sortedMessages) {
                        var t = if (sm.senderId == myNodeId) sm.sentAt else (sm.arrivedAt ?: sm.sentAt)
                        val replyTs = sm.replyToId?.let { effectiveTsById[it] }
                        if (replyTs != null && t <= replyTs) t = replyTs + 1L
                        if (t <= lastAssignedTs) t = lastAssignedTs + 1L
                        effectiveTsById[sm.id] = t
                        lastAssignedTs = t
                    }
                    val maxReadIdx = sortedMessages.indexOfLast { m -> m.senderId == myNodeId && reactionsInConv[m.id]?.any { r -> r.emoji == "\u2063READ\u2063" && r.reactorNodeId != myNodeId } == true }
                    val maxReadSentAt = messages.filter { m -> m.senderId == myNodeId && reactionsInConv[m.id]?.any { r -> r.emoji == "\u2063READ\u2063" && r.reactorNodeId != myNodeId } == true }.maxOfOrNull { it.sentAt } ?: -1L
                    applyModerationPass(sortedMessages, myNodeId, dir)
                    val inlineMediaForConv = (convId == precomputedActiveId && shouldOpenMobileChat)
                    val uiMsgs =
                        sortedMessages.mapIndexedNotNull { idx, m ->
                            val rawReacts = reactionsInConv[m.id]?.filter { !it.emoji.isNullOrBlank() && it.emoji != "\u2063READ\u2063" }.orEmpty()
                            val rList = rawReacts.mapNotNull { it.emoji }
                            val rEntries = rawReacts.map { r ->
                                val isMine = r.reactorNodeId == myNodeId
                                UiReaction(emoji = r.emoji!!, userId = if (isMine) "me" else r.reactorNodeId, isMine = isMine)
                            }
                            runCatching {
                                m.toUiMessageOrNull(
                                    myNodeId = myNodeId,
                                    dir = dir,
                                    blobs = blobs,
                                    reactionsList = rList,
                                    reactionEntries = rEntries,
                                    isReadByPeer = (m.senderId == myNodeId && (idx <= maxReadIdx || m.sentAt <= maxReadSentAt)),
                                    effectiveTs = effectiveTsById[m.id],
                                    includeMedia = inlineMediaForConv,
                                )
                            }.getOrNull()
                        }

                    for (m in uiMsgs) {
                        knownMessageStates[m.id] =
                            MessageDeliverySnapshot(
                                pending = m.pending,
                                delivered = m.delivered,
                                read = m.read,
                                failed = m.failed,
                                blobAvailable = m.blobAvailable,
                                hasBlobData = m.data != null,
                                reactionsKey = canonicalReactionsKey(m.reactionEntries),
                            )
                    }

                    val sinceWatermark = lastReadMap[convId] ?: 0L
                    val unreadCount =
                        withContext(Dispatchers.IO) {
                            if (convId == Conversations.NEARBY) {
                                0
                            } else {
                                messageRepository.countUnreadIn(convId, sinceWatermark, myNodeId, blockedIds)
                            }
                        }

                    val kind = Conversations.kindFor(convId)
                    val title =
                        when (kind) {
                            ConversationKind.NEARBY -> tr("المجتمع", "Community")
                            ConversationKind.GROUP -> {
                                val g = groupsById[convId]
                                val memberIds = g?.let { GroupMembersStore.decode(it.members) }.orEmpty()
                                groupTitle(g?.name.orEmpty(), memberIds, myNodeId, tr("مجموعة", "Group")) { id -> dir.label(id).text }
                            }
                            else -> dir.label(convId).text.ifBlank { Alias.aliasFor(convId) }
                        }

                    val oldestRaw = messages.minWithOrNull(compareBy<MessageEntity>({ it.sentAt }, { it.id }))
                    val totalCount = runCatching { withContext(Dispatchers.IO) { messageRepository.countMessagesIn(convId) } }.getOrDefault(messages.size)
                    val hasMore =
                        if (oldestRaw != null && totalCount > messages.size) {
                            true
                        } else if (oldestRaw != null) {
                            runCatching {
                                withContext(Dispatchers.IO) { messageRepository.loadOlderMessages(convId, oldestRaw.sentAt, oldestRaw.id, 1).isNotEmpty() }
                            }.getOrDefault(false)
                        } else {
                            false
                        }
                    uiConversations.add(
                        UiConversation(
                            id = convId,
                            contactId = convId,
                            title = title,
                            isGroup = (kind == ConversationKind.GROUP),
                            isRoom = (kind == ConversationKind.NEARBY || kind == ConversationKind.MESHTASTIC),
                            messages = uiMsgs,
                            totalMessages = totalCount,
                            hasMoreHistory = hasMore,
                            oldestCursorSentAt = oldestRaw?.sentAt ?: 0L,
                            oldestCursorId = oldestRaw?.id.orEmpty(),
                            pinned = pinStore.isPinned(convId, defaultPinned = (convId == Conversations.NEARBY)),
                            unread = unreadCount,
                        ),
                    )
                }

                val themeMode = withContext(Dispatchers.IO) { settingsStore.themeMode.first() }
                val meshEnabled = withContext(Dispatchers.IO) { settingsStore.meshEnabled.first() }
                val typingEnabled = withContext(Dispatchers.IO) { settingsStore.typingIndicatorsEnabled.first() }
                val contentFiltering = withContext(Dispatchers.IO) { settingsStore.contentFilteringEnabled.first() }

                val settingsMap =
                    mapOf(
                        "theme" to (if (themeMode == ThemeMode.Dark) "dark" else "light"),
                        "meshEnabled" to meshEnabled.toString(),
                        "typingIndicators" to typingEnabled.toString(),
                        "contentFiltering" to contentFiltering.toString(),
                        "openToChat" to openToChat.toString(),
                        "avatarVisibility" to avatarVisibility,
                        "devUnlocked" to devLocalPrefs.getBoolean("unlocked", false).toString(),
                    )

                val targetActiveId = explicitOpenId ?: activeConversationIdState.ifBlank { Conversations.NEARBY }
                if (!explicitOpenId.isNullOrBlank()) {
                    markConversationRead(explicitOpenId)
                }

                val initialData =
                    UiInitialData(
                        currentUser = currentUser,
                        contacts = uiContacts,
                        conversations = uiConversations,
                        settings = settingsMap,
                        activeConversationId = targetActiveId,
                        forceOpenConversationId = explicitOpenId,
                        requestCount = pendingRequestsCount,
                        meshEnabled = meshEnabled,
                        moderation = moderationEngine.snapshot(includeAuditLog = devLocalPrefs.getBoolean("unlocked", false)),
                    )

                debugLog(
                    "[KT->JS] onInitialData: contacts=${uiContacts.size} convs=${uiConversations.size} " +
                        "active=$targetActiveId forceOpen=$explicitOpenId requests=$pendingRequestsCount",
                )
                _homeState.value = buildHomeUiState(initialData)
                latestInitialData = initialData
                _nativeForwardTargets.value = buildForwardTargets(initialData)
                if (_isNativeChatVisible.value || !explicitOpenId.isNullOrBlank()) {
                    val chatTargetId = explicitOpenId ?: activeConversationIdState.ifBlank { targetActiveId }
                    val fresh = buildNativeChatUiState(initialData, chatTargetId)
                    val prev = _nativeChatState.value
                    _nativeChatState.value =
                        if (fresh != null && prev != null && prev.header.conversationId == fresh.header.conversationId && prev.messages.size > fresh.messages.size) {
                            val freshIds = fresh.messages.mapTo(HashSet()) { it.id }
                            val preservedOlder = prev.messages.filter { it.id !in freshIds }
                            fresh.copy(
                                messages = ChatMessageLogic.sortMessagesCausally(preservedOlder + fresh.messages),
                                hasMoreHistory = prev.hasMoreHistory,
                                isLoadingOlder = prev.isLoadingOlder,
                            )
                        } else {
                            fresh
                        }
                }
            if (_isHomeOverlayVisible.value) evaluateJs("if (typeof window.setNativeHomeActive === 'function') window.setNativeHomeActive(true);")
                val jsonStr = sanitizeJsonForJs(json.encodeToString(initialData))
                evaluateJs("if (window.KnitBridge) window.KnitBridge.onInitialData($jsonStr);")
            } catch (e: Exception) {
                if (e !is CancellationException) {
                    Log.e(KNIT_UI_TAG, "Error constructing initial data", e)
                }
            }
        }
    }

    private suspend fun buildUiContactsList(
        myNodeId: String,
        dir: PeerDirectory,
        onlineNeighbors: Set<String>,
        blockedIds: Set<String>,
        activeGroups: List<GroupEntity>,
        acceptedIds: Set<String>,
        verifiedIds: Set<String>,
        authoredConvs: Set<String>,
        groupSenders: Map<String, Set<String>>,
    ): MutableList<UiPeer> {
        val uiContacts = mutableListOf<UiPeer>()
        // 1. Public Nearby room
        uiContacts.add(
            UiPeer(
                id = Conversations.NEARBY,
                name = tr("غرفة الأجهزة المجاورة (Nearby)", "Nearby Community"),
                status = tr("البث العام لجميع الأجهزة المجاورة", "Public broadcast to nearby devices"),
                online = true,
                isRoom = true,
            ),
        )

        // 2. Active accepted Groups
        for (g in activeGroups) {
            val isAcceptedGroup =
                Conversations.isAccepted(
                    g.groupId,
                    acceptedIds,
                    verifiedIds,
                    authoredConvs,
                    groupSenders[g.groupId].orEmpty(),
                )
            if (isAcceptedGroup) {
                val memberIds = GroupMembersStore.decode(g.members)
                val title =
                    groupTitle(
                        storedName = g.name,
                        memberIds = memberIds,
                        selfId = myNodeId,
                        fallback = tr("مجموعة (${memberIds.size})", "Group (${memberIds.size})"),
                    ) { id -> dir.label(id).text }
                val groupAvatarB64 =
                    g.photoShownHash?.let { h ->
                        withContext(Dispatchers.IO) { blobs.bytes(h) }?.let { b ->
                            "data:image/jpeg;base64," + Base64.encodeToString(b, Base64.NO_WRAP)
                        }
                    }
                val onlineInGroup = memberIds.count { it != myNodeId && it in onlineNeighbors }
                val statusSuffix = if (onlineInGroup > 0) tr(" • $onlineInGroup متصل", " • $onlineInGroup online") else ""
                uiContacts.add(
                    UiPeer(
                        id = g.groupId,
                        name = title,
                        status = tr("مجموعة (${memberIds.size} أعضاء$statusSuffix)", "Group (${memberIds.size} members$statusSuffix)"),
                        online = onlineInGroup > 0,
                        avatar = groupAvatarB64,
                        isGroup = true,
                    ),
                )
            }
        }

        // 3. Discovered & stored Peers in PeerRepository
        val addedPeerIds = mutableSetOf<String>()
        for (p in dir.peers) {
            if (p.nodeId != myNodeId && p.nodeId !in blockedIds) {
                addedPeerIds.add(p.nodeId)
                val label = dir.label(p.nodeId).text.ifBlank { displayNameFor(p.name, p.nodeId) }
                val avatarB64 = cachedAvatarB64(p.avatarHash)
                val isOnlineNow = p.nodeId in onlineNeighbors
                val decodedPeerStatus = DevCosmeticsCodec.decode(p.status)
                uiContacts.add(
                    UiPeer(
                        id = p.nodeId,
                        name = label,
                        status = decodedPeerStatus.cleanText,
                        online = isOnlineNow,
                        avatar = avatarB64,
                        verified = p.verified,
                        cosmetics = decodedPeerStatus.cosmetics ?: peerCosmeticsFromMessages[p.nodeId],
                    ),
                )
            }
        }

        // 4. Freshly discovered radio neighbors whose profile frame is still in flight (not yet in dir.peers)
        for (neighborId in onlineNeighbors) {
            if (neighborId != myNodeId && neighborId !in blockedIds && neighborId !in addedPeerIds) {
                addedPeerIds.add(neighborId)
                val aliasLabel = Alias.aliasFor(neighborId).ifBlank { displayNameFor("", neighborId) }
                uiContacts.add(
                    UiPeer(
                        id = neighborId,
                        name = aliasLabel,
                        status = "",
                        online = true,
                        verified = false,
                        cosmetics = peerCosmeticsFromMessages[neighborId],
                    ),
                )
            }
        }

        return uiContacts
    }

    @JavascriptInterface
    fun navigateToNativeScreen(
        screen: String,
        param: String?,
    ) {
        debugLog("[JS->KT] navigateToNativeScreen(screen=$screen, param=$param)")
        mainHandler.post {
            onNavigateRoute?.invoke(screen, param?.takeIf { it.isNotBlank() })
        }
    }

  @JavascriptInterface
    fun markConversationRead(conversationId: String) {
        markMessageRead(conversationId, "")
    }

    @JavascriptInterface
    fun markMessageRead(conversationId: String, messageId: String) {
        if (conversationId.isBlank()) return
        notifier?.clearConversation(conversationId)
        scope.launch(Dispatchers.IO) {
            try {
                val newest = messageRepository.newestSentAt(conversationId) ?: System.currentTimeMillis()
                settingsStore.setLastReadAt(conversationId, maxOf(newest, System.currentTimeMillis()))
                if (Conversations.kindFor(conversationId) == ConversationKind.DM) {
                    val myNodeId = identity.nodeId()
                    val msgs = messageRepository.observeNewestMessages(conversationId, INITIAL_HISTORY_PAGE_SIZE).first()
                    val targetMsg = if (messageId.isNotBlank()) {
                        msgs.find { it.id == messageId && it.senderId != myNodeId }
                    } else null
                    val incomingToAck = targetMsg ?: msgs.filter { it.senderId != myNodeId }.maxByOrNull { it.arrivedAt ?: it.sentAt }
                    if (incomingToAck != null && ackedReadMessageIds.add("$conversationId:${incomingToAck.id}")) {
                        val existingReactions = reactionRepository.observeReactionsIn(conversationId).first()
                        // Never overwrite an existing user reaction (or duplicate a READ marker) on reopen/process recreation
                        val hasAnyOwnReaction = existingReactions.any {
                            it.messageId == incomingToAck.id && it.reactorNodeId == myNodeId && !it.emoji.isNullOrBlank()
                        }
                        if (!hasAnyOwnReaction) {
                            meshController.sendReaction(
                                messageId = incomingToAck.id,
                                emoji = "\u2063READ\u2063",
                                recipientId = conversationId,
                                group = null,
                            )
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(KNIT_UI_TAG, "Error marking conversation/message read", e)
            }
        }
    }
    
    @JavascriptInterface
    fun sendTypingIndicator(conversationId: String) {
        if (conversationId.isBlank()) return
        scope.launch(Dispatchers.IO) {
            runCatching { meshController.sendTyping(conversationId) }
        }
    }

    @JavascriptInterface
    fun createGroupChat(
        memberIdsJson: String,
        groupName: String,
    ) {
        debugLog("[JS->KT] createGroupChat(members=$memberIdsJson, name=$groupName)")
        scope.launch(Dispatchers.IO) {
            try {
                val selectedIds =
                    json
                        .decodeFromString<List<String>>(memberIdsJson)
                        .filter { it.isNotBlank() && it != Conversations.NEARBY && !it.startsWith("g-") }
                if (selectedIds.isEmpty()) {
                    evaluateJs("if (window.KnitBridge) window.KnitBridge.onAttachmentError('${escapeJs(tr("اختر عضواً واحداً على الأقل لإنشاء المجموعة", "Select at least one member to create a group"))}');")
                    return@launch
                }
                val me = identity.nodeId()
                val members = (selectedIds + me).distinct().take(8)
                val groupId = Conversations.groupIdFor(members)
                val existing = groupRepository.find(groupId)
                val now = System.currentTimeMillis()
                val cleanName = groupName.trim()

                val entity =
                    if (existing == null || existing.left) {
                        val created =
                            GroupEntity(
                                groupId = groupId,
                                name = cleanName,
                                members = GroupMembersStore.encode(members),
                                createdBy = me,
                                createdAt = now,
                                nameUpdatedAt = if (cleanName.isNotBlank()) now else 0L,
                                left = false,
                            )
                        groupRepository.upsert(created)
                        messageRepository.save(StatusNotices.groupCreated(groupId, me, now))
                        created
                    } else if (cleanName.isNotBlank() && existing.name != cleanName) {
                        val updated = existing.copy(name = cleanName, nameUpdatedAt = now)
                        groupRepository.upsert(updated)
                        messageRepository.save(StatusNotices.groupRenamed(groupId, me, cleanName, now))
                        updated
                    } else {
                        existing
                    }

                activeConversationIdState = groupId
                shouldOpenMobileChat = true
                settingsStore.accept(groupId)
                meshController.mintGroupRoots()
                runCatching { meshController.sendGroupUpdate(entity.toGroupInfo()) }

                debugLog("[KT->ENGINE] Group created/updated groupId=$groupId members=${members.size}")
                withContext(Dispatchers.Main) {
                    if (!conversationMessageJobs.containsKey(groupId)) {
                        attachConversationCollector(groupId)
                    }
                    getInitialDataInternal(forceOpenId = groupId)
                    evaluateJs(
                        "if (window.KnitBridge && window.KnitBridge.onGroupCreated) " +
                            "window.KnitBridge.onGroupCreated('${escapeJs(groupId)}');",
                    )
                }
            } catch (e: Exception) {
                evaluateJs("if (window.KnitBridge) window.KnitBridge.onAttachmentError('${escapeJs(tr("تعذر إنشاء المجموعة", "Could not create group"))}: ${escapeJs(e.message ?: "")}');")
            }
        }
    }

    @JavascriptInterface
    fun clearConversationMessages(conversationId: String) {
        if (conversationId.isBlank()) return
        debugLog("[JS->KT] clearConversationMessages($conversationId)")
        scope.launch(Dispatchers.IO) {
            try {
                messageRepository.deleteByConversation(conversationId)
                getInitialDataInternal()
            } catch (e: Exception) {
                Log.e(KNIT_UI_TAG, "Error clearing conversation messages", e)
            }
        }
    }

    @JavascriptInterface
    fun deleteConversationThread(conversationId: String) {
        if (conversationId.isBlank()) return
        debugLog("[JS->KT] deleteConversationThread($conversationId)")
        if (activeConversationIdState == conversationId) {
            activeConversationIdState = Conversations.NEARBY
            shouldOpenMobileChat = false
        }
        scope.launch(Dispatchers.IO) {
            try {
                when (Conversations.kindFor(conversationId)) {
                    ConversationKind.GROUP -> groupRepository.delete(conversationId)
                    else -> {
                        messageRepository.deleteByConversation(conversationId)
                        runCatching { settingsStore.unaccept(conversationId) }
                    }
                }
                getInitialDataInternal()
            } catch (e: Exception) {
                Log.e(KNIT_UI_TAG, "Error deleting conversation", e)
            }
        }
    }

    @JavascriptInterface
    fun setNativeSetting(
        key: String,
        value: String,
    ) {
        debugLog("[JS->KT] setNativeSetting(key=$key, value=$value)")
        scope.launch(Dispatchers.IO) {
            try {
                when (key) {
                    "theme" -> {
                        val isDark = value == "dark"
                        val mode = if (isDark) ThemeMode.Dark else ThemeMode.Light
                        appUiPrefsStore.setTheme(isDark)
                        settingsStore.setThemeMode(mode)
                        mainHandler.post {
                            val bg = StartupThemeSync.resolveSurfaceColor(context)
                            webView.setBackgroundColor(bg)
                            (context as? android.app.Activity)?.window?.setBackgroundDrawable(
                                android.graphics.drawable.ColorDrawable(bg),
                            )
                            (context as? android.app.Activity)?.window?.let { win ->
                                val barColor = if (isDark) android.graphics.Color.parseColor("#0F172A") else android.graphics.Color.WHITE
                                win.statusBarColor = barColor
                                win.navigationBarColor = barColor
                                androidx.core.view.WindowCompat.getInsetsController(win, win.decorView).apply {
                                    isAppearanceLightStatusBars = !isDark
                                    isAppearanceLightNavigationBars = !isDark
                                }
                            }
                        }
                    }
                    "openToChat" -> {
                        settingsStore.setOpenToChat(value.toBoolean())
                    }
                    "avatarVisibility" -> {
                        settingsStore.setAvatarVisibility(value)
                    }
                    "meshEnabled" -> {
                        val enable = value.toBoolean()
                        settingsStore.setMeshEnabled(enable)
                        if (enable) {
                            MeshService.start(context)
                            meshController.heal()
                        } else {
                            MeshService.stop(context)
                        }
                    }
                    "typingIndicators" -> {
                        settingsStore.setTypingIndicatorsEnabled(value.toBoolean())
                    }
                    "contentFiltering" -> {
                        settingsStore.setContentFilteringEnabled(value.toBoolean())
                    }
                }
            } catch (e: Exception) {
                Log.e(KNIT_UI_TAG, "Error updating setting $key", e)
            }
        }
    }

    @JavascriptInterface
    fun signOutAndWipe() {
        debugLog("[JS->KT] signOutAndWipe()")
        appUiPrefsStore.resetAll()
        mainHandler.post {
            SignOut.here(context)
        }
    }

    private suspend fun resolveReplyRef(replyTo: String): ReplyRef? {
        if (replyTo.isBlank()) return null
        val original = messageRepository.find(replyTo) ?: return null
        val myNodeId = identity.nodeId()
        val authorName =
            if (original.senderId == myNodeId) {
                displayNameFor(settingsStore.displayName.first(), myNodeId)
            } else {
                val dir = peerRepository.observeDirectory().first()
                dir.label(original.senderId).text.ifBlank { Alias.aliasFor(original.senderId) }
            }
        val cleanSnippet =
            original.body
                .replace(Regex("^\u2063TINY(?::\\d+)?\u2063"), "")
                .take(100)
        return ReplyRef(
            messageId = original.id,
            authorId = original.senderId,
            author = authorName,
            snippet = cleanSnippet,
            hasAttachment = original.attachmentHash != null,
        )
    }

    @JavascriptInterface
    fun sendTextMessage(
        conversationId: String,
        text: String,
        replyTo: String,
        isTiny: Boolean,
        tinyScale: Int,
    ) {
        if (text.isBlank() || conversationId.isBlank()) return
        debugLog("[JS->KT] sendTextMessage(conv=$conversationId, len=${text.length}, replyTo=$replyTo, isTiny=$isTiny, scale=$tinyScale)")
        scope.launch(Dispatchers.IO) {
            try {
                val kind = Conversations.kindFor(conversationId)
                val groupInfo =
                    if (kind == ConversationKind.GROUP) {
                        groupRepository.find(conversationId)?.toGroupInfo()
                    } else {
                        null
                    }
                val recipientId = if (kind == ConversationKind.DM) conversationId else null

                if (kind == ConversationKind.DM || kind == ConversationKind.GROUP) {
                    settingsStore.accept(conversationId)
                }
                if (kind == ConversationKind.DM) {
                    runCatching { meshController.importContact(conversationId) }
                }
                if (!conversationMessageJobs.containsKey(conversationId)) {
                    withContext(Dispatchers.Main) { attachConversationCollector(conversationId) }
                }

                val replyRef = resolveReplyRef(replyTo)
                if (kind == ConversationKind.NEARBY) {
                    val myId = identity.nodeId()
                    if (!devLocalPrefs.getBoolean("unlocked", false)) {
                        val mute = moderationEngine.activeMuteFor(myId)
                        if (mute != null) {
                            val minsLeft = ((mute.expiresAtMs - System.currentTimeMillis()) / 60_000L).coerceAtLeast(1L)
                            evaluateJs("if (window.KnitBridge) window.KnitBridge.onMessageSendFailed('nearby', '${escapeJs(tr("تم تقييد كتابتك في المجتمع (المتبقي ~$minsLeft دقيقة)", "You are muted in Community (~$minsLeft min left)"))}');")
                            return@launch
                        }
                    }
                }
                val cleanText = text.trim()
                val safeScale = tinyScale.coerceIn(1, 100)
                val basePayload = if (isTiny) "\u2063TINY:$safeScale\u2063$cleanText" else cleanText
                val savedCosmetics =
                    if (devLocalPrefs.getBoolean("unlocked", false)) {
                        devLocalPrefs
                            .getString("cosmetics_json", "")
                            .orEmpty()
                            .takeIf { it.isNotBlank() }
                            ?.let { runCatching { json.decodeFromString<DevCosmetics>(it) }.getOrNull() }
                    } else {
                        null
                    }
                val isControlPayload =
                    CommunityModerationCodec.isModControl(basePayload) ||
                        DeleteForEveryoneCodec.isDeleteControl(basePayload)
                val payloadText =
                    if (!isControlPayload && savedCosmetics?.hasAnyEffect() == true) {
                        DevCosmeticsCodec.attachToText(basePayload, savedCosmetics)
                    } else {
                        basePayload
                    }
                
                val sent =
                    meshController.sendChat(
                        text = payloadText,
                        recipientId = recipientId,
                        group = groupInfo,
                        replyTo = replyRef,
                    )
                debugLog("[KT->ENGINE] meshController.sendChat(conv=$conversationId) -> sent=$sent")
                if (sent) {
                    runCatching {
                        val newest = messageRepository.newestSentAt(conversationId) ?: System.currentTimeMillis()
                        settingsStore.setLastReadAt(conversationId, maxOf(newest, System.currentTimeMillis()))
                    }
                }
                if (!sent) {
                    evaluateJs(
                        "if (window.KnitBridge) window.KnitBridge.onMessageSendFailed(" +
                            "'${escapeJs(conversationId)}', 'تم رفض الرسالة بواسطة فاحص المحتوى أو تعذر إرسالها');",
                    )
                }
            } catch (e: Exception) {
                Log.e(KNIT_UI_TAG, "sendTextMessage failed", e)
                evaluateJs(
                    "if (window.KnitBridge) window.KnitBridge.onMessageSendFailed(" +
                        "'${escapeJs(conversationId)}', 'فشل الإرسال: ${escapeJs(e.message ?: "")}');",
                )
            }
        }
    }

    @JavascriptInterface
    fun openFilePicker(category: String) {
        debugLog("[JS->KT] openFilePicker(category=$category)")
        mainHandler.post {
            onOpenPicker?.invoke(category)
        }
    }

    fun handleSelectedUri(uri: Uri) {
        scope.launch(Dispatchers.IO) {
            try {
                val contentResolver = context.contentResolver
                val mime = contentResolver.getType(uri) ?: "application/octet-stream"
                var name = "ملف"
                var size = 0L

                contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (nameIdx >= 0) name = cursor.getString(nameIdx) ?: name
                        if (sizeIdx >= 0) size = cursor.getLong(sizeIdx)
                    }
                }

                if (size > MAX_ATTACHMENT_BYTES) {
                    debugLog("[KT->JS] File rejected (>8MB): size=$size name=$name")
                    evaluateJs(
                        "if (window.KnitBridge) window.KnitBridge.onAttachmentError(" +
                            "'${escapeJs(tr("حجم الملف (${size / (1024 * 1024)}MB) يتجاوز الحد الأقصى المسموح به لشبكة الراديو في Wavon (8MB)", "File size (${size / (1024 * 1024)}MB) exceeds Wavon mesh limit (8MB)"))}');",
                    )
                    return@launch
                }

                val token = "staged_" + UUID.randomUUID().toString()
                stagedAttachments[token] = StagedAttachment(uri, name, size, mime)

                var thumbBase64 = ""
                if (mime.startsWith("image/")) {
                    runCatching {
                        val bmp = decodeOrientedBounded(context, uri, THUMB_MAX_DIM)
                        if (bmp != null) {
                            val out = ByteArrayOutputStream()
                            bmp.compress(Bitmap.CompressFormat.JPEG, THUMB_JPEG_QUALITY, out)
                            thumbBase64 = "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                        }
                    }
                }

                nativePendingAttachmentToken = token
                _nativePendingAttachment.value =
                    ChatPendingAttachment(
                        name = name,
                        sizeBytes = size,
                        isImage = mime.startsWith("image/"),
                        viewOnce = false,
                    )
                debugLog("[KT->JS] onAttachmentStaged(token=$token, name=$name, size=$size, mime=$mime)")
                evaluateJs(
                    "if (window.KnitBridge) window.KnitBridge.onAttachmentStaged(" +
                        "'$token', '${escapeJs(name)}', $size, '${escapeJs(mime)}', '$thumbBase64');",
                )
            } catch (e: Exception) {
                evaluateJs("if (window.KnitBridge) window.KnitBridge.onAttachmentError('تعذر فتح الملف المختار: ${escapeJs(e.message ?: "")}');")
            }
        }
    }

    fun handleSelectedWallpaperUri(uri: Uri) {
        scope.launch(Dispatchers.IO) {
            try {
                val bmp = decodeOrientedBounded(context, uri, 1280)
                if (bmp == null) {
                    evaluateJs("if (window.KnitBridge) window.KnitBridge.onAttachmentError('${escapeJs(tr("تعذر قراءة الصورة المختارة للخلفية", "Could not read selected wallpaper image"))}');")
                    return@launch
                }
                val out = ByteArrayOutputStream()
                bmp.compress(Bitmap.CompressFormat.JPEG, 78, out)
                val b64 = "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                evaluateJs(
                    "if (window.KnitBridge && window.KnitBridge.onWallpaperSelected) " +
                        "window.KnitBridge.onWallpaperSelected('$b64');",
                )
            } catch (e: Exception) {
                evaluateJs("if (window.KnitBridge) window.KnitBridge.onAttachmentError('تعذر تعيين الخلفية: ${escapeJs(e.message ?: "")}');")
            }
        }
    }

    fun handleSelectedImageUris(uris: List<Uri>) {
        val capped = uris.take(5)
        if (capped.isEmpty()) {
            handlePickerCancelled()
            return
        }
        scope.launch(Dispatchers.IO) {
            try {
                val contentResolver = context.contentResolver
                val useNativeEditor = onOpenNativeMediaEditor != null
                val nativeInputs = mutableListOf<MediaEditorInput>()
                val items = mutableListOf<Map<String, String>>()
                for ((idx, uri) in capped.withIndex()) {
                    val mime = contentResolver.getType(uri) ?: "image/jpeg"
                    var name = "image_${idx + 1}.jpg"
                    var size = 0L
                    contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                            if (nameIdx >= 0) name = cursor.getString(nameIdx) ?: name
                            if (sizeIdx >= 0) size = cursor.getLong(sizeIdx)
                        }
                    }
                    val token = "staged_" + UUID.randomUUID().toString()
                    stagedAttachments[token] = StagedAttachment(uri, name, size, mime)
                    if (useNativeEditor) {
                        nativeInputs.add(
                            MediaEditorInput(
                                token = token,
                                uri = uri,
                                inMemoryBytes = null,
                                displayName = name,
                                sizeBytes = size,
                                mime = mime,
                            ),
                        )
                    } else {
                        var thumbBase64 = ""
                        runCatching {
                            val bmp = decodeOrientedBounded(context, uri, 240)
                            if (bmp != null) {
                                val out = ByteArrayOutputStream()
                                bmp.compress(Bitmap.CompressFormat.JPEG, 76, out)
                                bmp.recycle()
                                thumbBase64 = "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                            }
                        }
                        items.add(
                            mapOf(
                                "token" to token,
                                "name" to name,
                                "size" to size.toString(),
                                "mime" to mime,
                                "thumb" to thumbBase64,
                            ),
                        )
                    }
                }
                if (useNativeEditor) {
                    debugLog("[KT->UI] Opening native Compose MediaEditor for ${nativeInputs.size} image(s)")
                    mainHandler.post { onOpenNativeMediaEditor?.invoke(nativeInputs) }
                } else {
                    val payloadJson = json.encodeToString(items)
                    evaluateJs(
                        "if (window.KnitBridge && window.KnitBridge.onImagesSelectedForEditor) " +
                            "window.KnitBridge.onImagesSelectedForEditor('${escapeJs(payloadJson)}');",
                    )
                }
            } catch (e: Exception) {
                evaluateJs("if (window.KnitBridge) window.KnitBridge.onAttachmentError('تعذر فتح الصور المختارة: ${escapeJs(e.message ?: "")}');")
            }
        }
    }

    @JavascriptInterface
    fun loadStagedImageForEditor(token: String) {
        scope.launch(Dispatchers.IO) {
            try {
                val staged = stagedAttachments[token] ?: return@launch
                val bmp =
                    staged.inMemoryBytes?.let { decodeOrientedBounded(it, 1600) }
                        ?: staged.uri?.let { decodeOrientedBounded(context, it, 1600) }
                        ?: return@launch
                val out = ByteArrayOutputStream()
                bmp.compress(Bitmap.CompressFormat.JPEG, 88, out)
                bmp.recycle()
                val dataUrl = "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                evaluateJs(
                    "if (window.KnitBridge && window.KnitBridge.onEditorImageLoaded) " +
                        "window.KnitBridge.onEditorImageLoaded('${escapeJs(token)}', '$dataUrl');",
                )
            } catch (e: Exception) {
                Log.w(KNIT_UI_TAG, "loadStagedImageForEditor failed: ${e.message}")
            }
        }
    }

    @JavascriptInterface
    fun openInAppCamera() {
        debugLog("[JS->KT] openInAppCamera()")
        mainHandler.post { onOpenCamera?.invoke() }
    }

    @JavascriptInterface
    fun getLiquidGlassEnabled(): Boolean = liquidGlassEnabled

    @JavascriptInterface
    fun setLiquidGlassEnabled(enabled: Boolean) {
        debugLog("[JS->KT] setLiquidGlassEnabled(enabled=$enabled)")
        liquidGlassEnabled = enabled
        appUiPrefsStore.setLiquidGlass(enabled)
        scope.launch(Dispatchers.IO) {
            runCatching { settingsStore.setLiquidGlass(enabled) }
        }
        pushLiquidGlassState(enabled)
    }

    @JavascriptInterface
    fun shareApp() {
        debugLog("[JS->KT] shareApp()")
        if (preparingShareApp) return
        preparingShareApp = true
        scope.launch(Dispatchers.IO) {
            try {
                if (!context.applicationInfo.splitSourceDirs.isNullOrEmpty()) {
                    mainHandler.post {
                        android.widget.Toast.makeText(context, R.string.share_app_preparing, android.widget.Toast.LENGTH_SHORT).show()
                    }
                }
                val uri = prepareKnitApk(context)
                mainHandler.post {
                    runCatching { launchApkShareChooser(context, uri) }
                }
            } catch (e: Exception) {
                val msgRes = if (e is ShareStorageException) R.string.share_app_error_storage else R.string.share_app_error
                mainHandler.post {
                    android.widget.Toast.makeText(context, msgRes, android.widget.Toast.LENGTH_LONG).show()
                }
            } finally {
                preparingShareApp = false
            }
        }
    }

    @JavascriptInterface
    fun getAutoDownloadUpdates(): Boolean = autoDownloadUpdatesEnabled

    @JavascriptInterface
    fun setAutoDownloadUpdates(enabled: Boolean) {
        debugLog("[JS->KT] setAutoDownloadUpdates(enabled=$enabled)")
        autoDownloadUpdatesEnabled = enabled
        scope.launch(Dispatchers.IO) {
            runCatching { settingsStore.setAutoDownloadUpdates(enabled) }
        }
        pushAutoDownloadUpdatesState(enabled)
    }

    @JavascriptInterface
    fun getP2pUpdateState(): String {
        val st = p2pUpdateEngine?.state?.value ?: P2pUpdateState()
        return json.encodeToString(P2pUpdateState.serializer(), st)
    }

    @JavascriptInterface
    fun getP2pUpdateDetailedStatus(): String {
        val st = p2pUpdateEngine?.state?.value ?: P2pUpdateState()
        val verifiedChunks = st.verifiedChunks.coerceAtLeast(0)
        val totalChunks = st.totalChunks.coerceAtLeast(0)
        val missingChunks = (totalChunks - verifiedChunks).coerceAtLeast(0)
        val installedCode =
            runCatching {
                val pi = context.packageManager.getPackageInfo(context.packageName, 0)
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) pi.longVersionCode else @Suppress("DEPRECATION") pi.versionCode.toLong()
            }.getOrDefault(BuildConfig.VERSION_CODE.toLong())
        val installedName =
            runCatching {
                context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: BuildConfig.VERSION_NAME
            }.getOrDefault(BuildConfig.VERSION_NAME)
        val payload =
            kotlinx.serialization.json.buildJsonObject {
                put("installedVersionName", kotlinx.serialization.json.JsonPrimitive(installedName))
                put("installedVersionCode", kotlinx.serialization.json.JsonPrimitive(installedCode))
                put("phase", kotlinx.serialization.json.JsonPrimitive(st.phase.name))
                put("availableVersionName", kotlinx.serialization.json.JsonPrimitive(st.targetVersionName))
                put("availableVersionCode", kotlinx.serialization.json.JsonPrimitive(st.targetVersionCode))
                put("progressPercent", kotlinx.serialization.json.JsonPrimitive(st.progressPercent))
                put("verifiedChunks", kotlinx.serialization.json.JsonPrimitive(verifiedChunks))
                put("missingChunks", kotlinx.serialization.json.JsonPrimitive(missingChunks))
                put("totalChunks", kotlinx.serialization.json.JsonPrimitive(totalChunks))
                put("activeTransport", kotlinx.serialization.json.JsonPrimitive(st.activeTransport.name))
                put("autoDownloadEnabled", kotlinx.serialization.json.JsonPrimitive(autoDownloadUpdatesEnabled))
                put("readyToInstall", kotlinx.serialization.json.JsonPrimitive(st.phase == P2pUpdatePhase.READY_TO_INSTALL && !st.stagedApkPath.isNullOrBlank()))
                put("lastError", kotlinx.serialization.json.JsonPrimitive(st.errorCode ?: ""))
                put("activeSourceCount", kotlinx.serialization.json.JsonPrimitive(st.sourcePeerCount))
            }
        return payload.toString()
    }

    @JavascriptInterface
    fun installReadyUpdate(): Boolean {
        val st = p2pUpdateEngine?.state?.value ?: return false
        if (st.phase != P2pUpdatePhase.READY_TO_INSTALL) return false
        val path = st.stagedApkPath ?: return false
        val file = java.io.File(path)
        if (!file.exists()) return false
        mainHandler.post {
            P2pUpdateInstaller.launchInstaller(context, file)
        }
        return true
    }

    fun pushAutoDownloadUpdatesState(enabled: Boolean) {
        if (!pageLoaded) return
        val js = "window.KnitBridge && window.KnitBridge.onAutoDownloadUpdatesChanged && window.KnitBridge.onAutoDownloadUpdatesChanged($enabled);"
        evaluateJs(js)
    }

    fun pushP2pUpdateState(state: P2pUpdateState) {
        if (!pageLoaded) return
        val encoded = json.encodeToString(P2pUpdateState.serializer(), state)
        val escaped = org.json.JSONObject.quote(encoded)
        val js = "window.KnitBridge && window.KnitBridge.onP2pUpdateState && window.KnitBridge.onP2pUpdateState($escaped);"
        evaluateJs(js)
    }

    fun pushLiquidGlassState(enabled: Boolean) {
        liquidGlassEnabled = enabled
        if (pageLoaded) {
            evaluateJs(
                "if (window.KnitBridge && window.KnitBridge.onLiquidGlassChanged) " +
                    "window.KnitBridge.onLiquidGlassChanged($enabled);",
            )
        }
    }

    /**
     * Stages raw JPEG bytes from the in-app CameraX capture strictly in memory (never written to
     * plaintext disk or the public gallery, matching PhotoCaptureContent's privacy invariant) and
     * hands them to the existing Media Editor.
     */
    fun handleCapturedPhotoBytes(jpegBytes: ByteArray) {
        if (jpegBytes.isEmpty()) {
            handlePickerCancelled()
            return
        }
        scope.launch(Dispatchers.IO) {
            try {
                val token = "staged_" + UUID.randomUUID().toString()
                val displayName = "photo_${System.currentTimeMillis()}.jpg"
                stagedAttachments[token] =
                    StagedAttachment(
                        uri = null,
                        name = displayName,
                        size = jpegBytes.size.toLong(),
                        mime = "image/jpeg",
                        inMemoryBytes = jpegBytes,
                    )
                val useNativeEditor = onOpenNativeMediaEditor != null
                if (useNativeEditor) {
                    val input =
                        MediaEditorInput(
                            token = token,
                            uri = null,
                            inMemoryBytes = jpegBytes,
                            displayName = displayName,
                            sizeBytes = jpegBytes.size.toLong(),
                            mime = "image/jpeg",
                        )
                    mainHandler.post { onOpenNativeMediaEditor?.invoke(listOf(input)) }
                } else {
                    var thumbBase64 = ""
                    runCatching {
                        val bmp = decodeOrientedBounded(jpegBytes, 240)
                        if (bmp != null) {
                            val out = ByteArrayOutputStream()
                            bmp.compress(Bitmap.CompressFormat.JPEG, 76, out)
                            bmp.recycle()
                            thumbBase64 = "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                        }
                    }
                    val items =
                        listOf(
                            mapOf(
                                "token" to token,
                                "name" to displayName,
                                "size" to jpegBytes.size.toString(),
                                "mime" to "image/jpeg",
                                "thumb" to thumbBase64,
                            ),
                        )
                    val payloadJson = json.encodeToString(items)
                    evaluateJs(
                        "if (window.KnitBridge && window.KnitBridge.onImagesSelectedForEditor) " +
                            "window.KnitBridge.onImagesSelectedForEditor('${escapeJs(payloadJson)}');",
                    )
                }
            } catch (e: Exception) {
                evaluateJs("if (window.KnitBridge) window.KnitBridge.onAttachmentError('تعذر معالجة الصورة الملتقطة: ${escapeJs(e.message ?: "")}');")
            }
        }
    }

    @JavascriptInterface
    fun releaseStagedTokens(tokensJson: String) {
        val tokens = runCatching { json.decodeFromString<List<String>>(tokensJson) }.getOrDefault(emptyList())
        for (t in tokens) {
            stagedAttachments.remove(t)
        }
    }

    fun releaseStagedTokensList(tokens: List<String>) {
        for (t in tokens) {
            stagedAttachments.remove(t)
        }
    }

    /**
     * Sends a batch of edited or unedited photos directly from the native Compose MediaEditorScreen,
     * honoring per-photo [MediaEditorSendItem.qualityPreset] (Standard 72%, Low-Quality 65%, or adaptive HD)
     * and per-photo View Once without any WebView Base64 round-trips.
     */
    fun sendNativeMediaEditorBatch(items: List<MediaEditorSendItem>) {
        if (items.isEmpty()) return
        val conversationId = activeConversationIdState.ifBlank { Conversations.NEARBY }
        scope.launch(Dispatchers.IO) {
            try {
                val kind = Conversations.kindFor(conversationId)
                val groupInfo =
                    if (kind == ConversationKind.GROUP) {
                        groupRepository.find(conversationId)?.toGroupInfo()
                    } else {
                        null
                    }
                val recipientId = if (kind == ConversationKind.DM) conversationId else null

                if (kind == ConversationKind.DM || kind == ConversationKind.GROUP) {
                    settingsStore.accept(conversationId)
                }
                if (kind == ConversationKind.DM) {
                    runCatching { meshController.importContact(conversationId) }
                }
                if (kind == ConversationKind.NEARBY) {
                    val myId = identity.nodeId()
                    if (!devLocalPrefs.getBoolean("unlocked", false)) {
                        val mute = moderationEngine.activeMuteFor(myId)
                        if (mute != null) {
                            val minsLeft = ((mute.expiresAtMs - System.currentTimeMillis()) / 60_000L).coerceAtLeast(1L)
                            items.forEach { stagedAttachments.remove(it.token) }
                            evaluateJs("if (window.KnitBridge) window.KnitBridge.onAttachmentError('تم تقييد الإرسال في المجتمع (المتبقي ~$minsLeft دقيقة)');")
                            return@launch
                        }
                    }
                }

                val pendingReplyId = activeReplyToState
                activeReplyToState = ""
                if (pendingReplyId.isNotEmpty()) {
                    evaluateJs("if (window.clearActiveReplyFromNative) window.clearActiveReplyFromNative();")
                }
                val firstReplyRef = if (pendingReplyId.isNotEmpty()) resolveReplyRef(pendingReplyId) else null

                for ((itemIdx, item) in items.withIndex()) {
                    val staged = stagedAttachments.remove(item.token)
                    val ingestResult =
                        when {
                            item.editedBytes != null ->
                                attachmentStore.ingest(
                                    bytes = item.editedBytes,
                                    sourceMime = item.mime,
                                    screen = false,
                                    qualityPreset = item.qualityPreset,
                                )
                            staged?.inMemoryBytes != null ->
                                attachmentStore.ingest(
                                    bytes = staged.inMemoryBytes,
                                    sourceMime = staged.mime,
                                    screen = false,
                                    qualityPreset = item.qualityPreset,
                                )
                            staged?.uri != null ->
                                attachmentStore.ingest(
                                    uri = staged.uri,
                                    screen = false,
                                    qualityPreset = item.qualityPreset,
                                )
                            else ->
                                AttachmentStore.IngestResult.Failed(AttachmentStore.IngestResult.Reason.Unreadable)
                        }

                    if (ingestResult is AttachmentStore.IngestResult.Success) {
                        val viewOnceBody = if (item.viewOnce) VIEW_ONCE_MARKER else ""
                        val sent =
                            meshController.sendChat(
                                text = viewOnceBody,
                                attachment = ingestResult.ingested,
                                recipientId = recipientId,
                                group = groupInfo,
                                replyTo = if (itemIdx == 0) firstReplyRef else null,
                            )
                        debugLog("[KT->ENGINE] sendNativeMediaEditorBatch sent=$sent preset=${item.qualityPreset} hash=${ingestResult.ingested.hash}")
                        if (!sent) {
                            evaluateJs("if (window.KnitBridge) window.KnitBridge.onAttachmentError('تعذر إرسال إحدى الصور');")
                        }
                    } else if (ingestResult is AttachmentStore.IngestResult.Failed) {
                        val err =
                            when (ingestResult.reason) {
                                AttachmentStore.IngestResult.Reason.TooLarge -> tr("حجم الصورة يتجاوز الحد المسموح به لشبكة الراديو (8MB)", "Image size exceeds mesh radio limit (8MB)")
                                AttachmentStore.IngestResult.Reason.Unreadable -> tr("تعذر قراءة الصورة من وحدة التخزين", "Could not read image from storage")
                                else -> "فشل معالجة الصورة: ${ingestResult.reason}"
                            }
                        evaluateJs("if (window.KnitBridge) window.KnitBridge.onAttachmentError('${escapeJs(err)}');")
                    }
                }
            } catch (e: Exception) {
                Log.w(KNIT_UI_TAG, "sendNativeMediaEditorBatch failed", e)
                evaluateJs("if (window.KnitBridge) window.KnitBridge.onAttachmentError('فشل إرسال الصور: ${escapeJs(e.message ?: "")}');")
            }
        }
    }

    fun handlePickerCancelled() {
        evaluateJs("if (window.KnitBridge) window.KnitBridge.onAttachmentCancelled();")
    }

    @JavascriptInterface
    fun sendStagedAttachment(
        conversationId: String,
        token: String,
        replyTo: String,
        viewOnce: Boolean,
    ) {
        debugLog("[JS->KT] sendStagedAttachment(conv=$conversationId, token=$token, viewOnce=$viewOnce)")
        val staged =
            stagedAttachments.remove(token) ?: run {
                evaluateJs("if (window.KnitBridge) window.KnitBridge.onAttachmentError('${escapeJs(tr("المرفق غير متوفر أو تم إلغاؤه", "Attachment is unavailable or was cancelled"))}');")
                return
            }

        scope.launch(Dispatchers.IO) {
            try {
                val kind = Conversations.kindFor(conversationId)
                val groupInfo =
                    if (kind == ConversationKind.GROUP) {
                        groupRepository.find(conversationId)?.toGroupInfo()
                    } else {
                        null
                    }
                val recipientId = if (kind == ConversationKind.DM) conversationId else null

                if (kind == ConversationKind.DM || kind == ConversationKind.GROUP) {
                    settingsStore.accept(conversationId)
                }
                if (kind == ConversationKind.DM) {
                    runCatching { meshController.importContact(conversationId) }
                }
                if (kind == ConversationKind.NEARBY) {
                    val myId = identity.nodeId()
                    if (!devLocalPrefs.getBoolean("unlocked", false)) {
                        val mute = moderationEngine.activeMuteFor(myId)
                        if (mute != null) {
                            val minsLeft = ((mute.expiresAtMs - System.currentTimeMillis()) / 60_000L).coerceAtLeast(1L)
                            evaluateJs("if (window.KnitBridge) window.KnitBridge.onAttachmentError('تم تقييد الإرسال في المجتمع (المتبقي ~$minsLeft دقيقة)');")
                            return@launch
                        }
                    }
                }
                if (kind == ConversationKind.NEARBY && !staged.mime.startsWith("image/")) {
                    evaluateJs(
                        "if (window.KnitBridge) window.KnitBridge.onAttachmentError(" +
                            "'${escapeJs(tr("غرفة Nearby العامة تدعم إرسال الصور والرسائل النصية فقط؛ أرسل الملفات في محادثة خاصة أو مجموعة", "Nearby room supports text and photos only; send files in a private chat or group"))}');",
                    )
                    return@launch
                }

                val replyRef = resolveReplyRef(replyTo)

                val defaultPreset =
                    ImageCompressionPolicy.defaultNonHdPreset(
                        AppUiPrefsStore.getInstance(context).state.value.lowQualityPhotoUpload,
                    )
                val ingestResult =
                    when {
                        staged.inMemoryBytes != null ->
                            attachmentStore.ingest(
                                staged.inMemoryBytes,
                                sourceMime = staged.mime,
                                screen = false,
                                qualityPreset = defaultPreset,
                            )
                        staged.uri != null && staged.mime.startsWith("image/") ->
                            attachmentStore.ingest(
                                staged.uri,
                                screen = false,
                                qualityPreset = defaultPreset,
                            )
                        staged.uri != null && staged.mime.startsWith("video/") ->
                            attachmentStore.ingestVideo(staged.uri, screen = false)
                        staged.uri != null ->
                            attachmentStore.ingestFile(staged.uri, screen = false)
                        else ->
                            AttachmentStore.IngestResult.Failed(AttachmentStore.IngestResult.Reason.Unreadable)
                    }

                if (ingestResult is AttachmentStore.IngestResult.Success) {
                    val viewOnceBody = if (viewOnce && staged.mime.startsWith("image/")) VIEW_ONCE_MARKER else ""
                    val sent =
                        meshController.sendChat(
                            text = viewOnceBody,
                            attachment = ingestResult.ingested,
                            recipientId = recipientId,
                            group = groupInfo,
                            replyTo = replyRef,
                        )
                    debugLog("[KT->ENGINE] sendStagedAttachment sendChat -> sent=$sent hash=${ingestResult.ingested.hash}")
                    if (!sent) {
                        evaluateJs("if (window.KnitBridge) window.KnitBridge.onAttachmentError('تم رفض المرفق بواسطة فاحص المحتوى أو تعذر إرساله');")
                    }
                } else if (ingestResult is AttachmentStore.IngestResult.Failed) {
                    val err =
                        when (ingestResult.reason) {
                            AttachmentStore.IngestResult.Reason.TooLarge -> tr("حجم الملف يتجاوز الحد المسموح به لشبكة الراديو (8MB)", "File size exceeds mesh radio limit (8MB)")
                            AttachmentStore.IngestResult.Reason.Installable -> tr("ملفات التثبيت (APK) محظورة في بروتوكول Wavon لأسباب أمنية", "Installable APK files are blocked by Wavon protocol for security")
                            AttachmentStore.IngestResult.Reason.Unreadable -> tr("تعذر قراءة الملف من وحدة التخزين", "Could not read file from storage")
                            else -> "فشل استيراد الملف: ${ingestResult.reason}"
                        }
                    evaluateJs("if (window.KnitBridge) window.KnitBridge.onAttachmentError('${escapeJs(err)}');")
                }
            } catch (e: Exception) {
                evaluateJs("if (window.KnitBridge) window.KnitBridge.onAttachmentError('خطأ أثناء إرسال المرفق: ${escapeJs(e.message ?: "")}');")
            }
        }
    }

    @JavascriptInterface
    fun startVoiceRecording() {
        debugLog("[JS->KT] startVoiceRecording()")
        val hasAudioPerm =
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (!hasAudioPerm) {
            debugLog("[KT->PERM] RECORD_AUDIO not granted; requesting runtime permission")
            mainHandler.post { onRequestAudioPermission?.invoke() }
            evaluateJs(
                "if (window.KnitBridge && window.KnitBridge.onVoiceRecordingState) " +
                    "window.KnitBridge.onVoiceRecordingState(false, 0, '${escapeJs(tr("يرجى السماح بإذن الميكروفون ثم الضغط للتسجيل مرة أخرى", "Please grant microphone permission and tap to record again"))}');",
            )
            return
        }
        mainHandler.post {
            val started = voiceRecorder.start()
            debugLog("[KT->VOICE] VoiceRecorder.start() -> started=$started")
            if (started) {
                evaluateJs(
                    "if (window.KnitBridge && window.KnitBridge.onVoiceRecordingState) " +
                        "window.KnitBridge.onVoiceRecordingState(true, 0, '', false);",
                )
            } else {
                evaluateJs(
                    "if (window.KnitBridge && window.KnitBridge.onVoiceRecordingState) " +
                        "window.KnitBridge.onVoiceRecordingState(false, 0, '${escapeJs(tr("تعذر فتح الميكروفون (قد يكون قيد الاستخدام)", "Could not open microphone (it may be in use)"))}');",
                )
            }
        }
    }

    @JavascriptInterface
    fun stopVoiceRecording() {
        debugLog("[JS->KT] stopVoiceRecording()")
        val elapsedMs = voiceRecorder.elapsedMs()
        if (elapsedMs < MIN_VOICE_RECORD_MS) {
            voiceRecorder.cancel()
            debugLog("[KT->VOICE] Recording too short (${elapsedMs}ms < ${MIN_VOICE_RECORD_MS}ms); cancelled")
            evaluateJs(
                "if (window.KnitBridge && window.KnitBridge.onVoiceRecordingState) " +
                    "window.KnitBridge.onVoiceRecordingState(false, 0, '${escapeJs(tr("التسجيل قصير جداً — تحدث لمدة ثانية على الأقل", "Recording is too short — speak for at least 1 second"))}');",
            )
            return
        }
        scope.launch {
            val bytes = voiceRecorder.stop()
            val durationMs = bytes?.let { VoiceAudio.durationMs(it) }
            debugLog("[KT->VOICE] VoiceRecorder.stop() -> bytes=${bytes?.size ?: 0} durationMs=$durationMs")
            if (bytes == null || durationMs == null || durationMs < MIN_VOICE_RECORD_MS) {
                evaluateJs(
                    "if (window.KnitBridge && window.KnitBridge.onVoiceRecordingState) " +
                        "window.KnitBridge.onVoiceRecordingState(false, 0, '${escapeJs(tr("تعذر حفظ التسجيل الصوتي", "Could not save voice recording"))}');",
                )
                return@launch
            }
            val durationSec = (durationMs / 1000).coerceAtLeast(1)
            val b64 = "data:${VoiceAudio.MIME};base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
            evaluateJs(
                "if (window.KnitBridge && window.KnitBridge.onVoiceRecorded) " +
                    "window.KnitBridge.onVoiceRecorded('$b64', $durationSec, ${bytes.size});",
            )
        }
    }

    @JavascriptInterface
    fun pauseVoiceRecording() {
        debugLog("[JS->KT] pauseVoiceRecording()")
        mainHandler.post {
            val paused = voiceRecorder.pause()
            val secs = (voiceRecorder.elapsedMs() / 1000L).toInt()
            if (paused) {
                evaluateJs(
                    "if (window.KnitBridge && window.KnitBridge.onVoiceRecordingState) " +
                        "window.KnitBridge.onVoiceRecordingState(true, $secs, '', true);",
                )
            } else {
                evaluateJs(
                    "if (window.KnitBridge && window.KnitBridge.onVoiceRecordingState) " +
                        "window.KnitBridge.onVoiceRecordingState(true, $secs, 'تعذر الإيقاف المؤقت على هذا الجهاز', false);",
                )
            }
        }
    }

    @JavascriptInterface
    fun resumeVoiceRecording() {
        debugLog("[JS->KT] resumeVoiceRecording()")
        mainHandler.post {
            val resumed = voiceRecorder.resume()
            val secs = (voiceRecorder.elapsedMs() / 1000L).toInt()
            if (resumed) {
                evaluateJs(
                    "if (window.KnitBridge && window.KnitBridge.onVoiceRecordingState) " +
                        "window.KnitBridge.onVoiceRecordingState(true, $secs, '', false);",
                )
            } else {
                evaluateJs(
                    "if (window.KnitBridge && window.KnitBridge.onVoiceRecordingState) " +
                        "window.KnitBridge.onVoiceRecordingState(true, $secs, 'تعذر استئناف التسجيل', true);",
                )
            }
        }
    }

    @JavascriptInterface
    fun cancelVoiceRecording() {
        debugLog("[JS->KT] cancelVoiceRecording()")
        mainHandler.post {
            voiceRecorder.cancel()
            evaluateJs(
                "if (window.KnitBridge && window.KnitBridge.onVoiceRecordingState) " +
                    "window.KnitBridge.onVoiceRecordingState(false, 0, '', false);",
            )
        }
    }
    @Volatile private var lastPlayingMsgId: String? = null
    @Volatile private var activeCallId: String? = null
    @Volatile private var lastPlayingHash: String? = null

    @JavascriptInterface
    fun playVoiceMessage(msgId: String) {
        if (msgId.isBlank()) return
        debugLog("[JS->KT] playVoiceMessage(msgId=$msgId)")
        scope.launch(Dispatchers.IO) {
            val msg = messageRepository.find(msgId) ?: return@launch
            val hash = msg.attachmentHash ?: return@launch
            if (!blobs.exists(hash)) {
                meshController.downloadAttachment(hash)
                evaluateJs(
                    "if (window.KnitBridge && window.KnitBridge.onAttachmentSaved) " +
                        "window.KnitBridge.onAttachmentSaved('${escapeJs(msgId)}', false, 'جاري تنزيل الرسالة الصوتية عبر الشبكة...');",
                )
                return@launch
            }
            lastPlayingMsgId = msgId
            lastPlayingHash = hash
            voicePlayer.play(hash, msg.attachmentKey)
        }
    }

    @JavascriptInterface
    fun pauseVoice() {
        voicePlayer.pause()
    }

    @JavascriptInterface
    fun seekVoice(msgId: String, positionMs: Int) {
        scope.launch(Dispatchers.IO) {
            val msg = messageRepository.find(msgId)
            val hash = if (lastPlayingMsgId == msgId && lastPlayingHash != null) lastPlayingHash else msg?.attachmentHash
            if (!hash.isNullOrBlank()) {
                if (voicePlayer.nowPlaying.value?.hash != hash && msg != null && blobs.exists(hash)) {
                    lastPlayingMsgId = msgId
                    lastPlayingHash = hash
                    voicePlayer.play(hash, msg.attachmentKey)
                    delay(80)
                }
                voicePlayer.seek(hash, positionMs.coerceAtLeast(0))
            }
        }
    }
    @JavascriptInterface
    fun sendAttachment(
        conversationId: String,
        type: String,
        dataBase64: String,
        fileName: String,
        fileSize: Long,
        duration: Int,
        viewOnce: Boolean,
        replyTo: String,
    ) {
        debugLog(
            "[JS->KT] sendAttachment(conv=$conversationId, type=$type, name=$fileName, " +
                "size=$fileSize, dur=$duration, viewOnce=$viewOnce, replyTo=$replyTo)",
        )
        scope.launch(Dispatchers.IO) {
            try {
                val kind = Conversations.kindFor(conversationId)
                val groupInfo =
                    if (kind == ConversationKind.GROUP) {
                        groupRepository.find(conversationId)?.toGroupInfo()
                    } else {
                        null
                    }
                val recipientId = if (kind == ConversationKind.DM) conversationId else null
                if (kind == ConversationKind.DM || kind == ConversationKind.GROUP) {
                    settingsStore.accept(conversationId)
                }
                if (kind == ConversationKind.DM) {
                    runCatching { meshController.importContact(conversationId) }
                }
                if (kind == ConversationKind.NEARBY) {
                    val myId = identity.nodeId()
                    if (!devLocalPrefs.getBoolean("unlocked", false)) {
                        val mute = moderationEngine.activeMuteFor(myId)
                        if (mute != null) {
                            val minsLeft = ((mute.expiresAtMs - System.currentTimeMillis()) / 60_000L).coerceAtLeast(1L)
                            evaluateJs("if (window.KnitBridge) window.KnitBridge.onAttachmentError('تم تقييد الإرسال في المجتمع (المتبقي ~$minsLeft دقيقة)');")
                            return@launch
                        }
                    }
                }
                val rawBytes = Base64.decode(dataBase64.substringAfter("base64,"), Base64.NO_WRAP)

                val ingestResult =
                    when (type) {
                        "voice" -> attachmentStore.ingestVoice(rawBytes)
                        "image" -> attachmentStore.ingest(rawBytes, sourceMime = "image/jpeg", screen = false)
                        else ->
                            attachmentStore.ingestFileBytes(
                                bytes = rawBytes,
                                name = fileName.ifBlank { "file" },
                                declared = null,
                                screen = false,
                            )
                    }

                if (ingestResult is AttachmentStore.IngestResult.Success) {
                    val replyRef = resolveReplyRef(replyTo)
                    val viewOnceBody = if (viewOnce && type == "image") VIEW_ONCE_MARKER else ""
                    val sent =
                        meshController.sendChat(
                            text = viewOnceBody,
                            attachment = ingestResult.ingested,
                            recipientId = recipientId,
                            group = groupInfo,
                            replyTo = replyRef,
                        )
                    debugLog("[KT->ENGINE] sendAttachment($type) -> sent=$sent hash=${ingestResult.ingested.hash}")
                } else if (ingestResult is AttachmentStore.IngestResult.Failed) {
                    evaluateJs("if (window.KnitBridge) window.KnitBridge.onAttachmentError('فشل استيراد المرفق: ${ingestResult.reason}');")
                }
            } catch (e: Exception) {
                evaluateJs("if (window.KnitBridge) window.KnitBridge.onAttachmentError('خطأ أثناء إرسال المرفق: ${escapeJs(e.message ?: "")}');")
            }
        }
    }
    @Volatile
    private var cachedEmojiCatalogTsv: String? = null

    /**
     * Returns all base (non-skin-tone-variant) Unicode 17.0.0 emojis from assets/emoji/emoji_en.tsv
     * (1,914 emojis across all 9 official Unicode groups with CLDR names & search keywords) so the
     * WebView emoji picker covers the complete emoji set with zero extra APK bloat.
     */
    @JavascriptInterface
    fun getEmojiCatalogTsv(): String {
        cachedEmojiCatalogTsv?.let { return it }
        return runCatching {
            val sb = StringBuilder(140_000)
            context.assets.open("emoji/emoji_en.tsv").bufferedReader(Charsets.UTF_8).use { reader ->
                reader.forEachLine { line ->
                    if (line.isNotEmpty() && !(line.startsWith("#") && '\t' !in line)) {
                        val t1 = line.indexOf('\t')
                        if (t1 > 0) {
                            val t2 = line.indexOf('\t', t1 + 1)
                            if (t2 > t1) {
                                val t3 = line.indexOf('\t', t2 + 1)
                                if (t3 > t2 && line.substring(t2 + 1, t3) == "0") {
                                    sb.append(line).append('\n')
                                }
                            }
                        }
                    }
                }
            }
            sb.toString().also { cachedEmojiCatalogTsv = it }
        }.getOrDefault("")
    }

    @JavascriptInterface
    fun getAppLanguage(): String = AppLocaleManager.getLanguage(context)

    @JavascriptInterface
    fun setAppLanguage(lang: String) {
        debugLog("[JS->KT] setAppLanguage(lang=$lang)")
        appUiPrefsStore.setLanguage(lang)
    }

    @JavascriptInterface
    fun openViewOnceImage(messageId: String) {
        if (messageId.isBlank()) return
        debugLog("[JS->KT] openViewOnceImage(messageId=$messageId)")
        scope.launch(Dispatchers.IO) {
            try {
                val msg = messageRepository.find(messageId)
                val hash = msg?.attachmentHash
                val devReopen = isDevVoReopenEnabled()
                if (msg == null || hash == null || (!devReopen && viewOnceManager.isConsumed(messageId))) {
                    viewOnceManager.closeAndPurge(messageId = messageId, fallbackBlobHash = hash, clearSecureFlag = true)
                    evaluateJs("if (window.KnitBridge && window.KnitBridge.onViewOnceConsumed) window.KnitBridge.onViewOnceConsumed('${escapeJs(messageId)}', true);")
                    return@launch
                }
                if (!blobs.exists(hash)) {
                    debugLog("[KT->VO] View-Once blob $hash not yet local; requesting downloadAttachment")
                    meshController.downloadAttachment(hash)
                    evaluateJs(
                        "if (window.KnitBridge && window.KnitBridge.onAttachmentError) " +
                            "window.KnitBridge.onAttachmentError('جاري تنزيل الصورة عبر الشبكة، اضغط مجدداً بعد اكتمال التنزيل');",
                    )
                    return@launch
                }
                val keyBase64 = msg.attachmentKey
                val result =
                    if (devReopen) {
                        val raw = blobs.bytes(hash)
                        val decrypted =
                            if (raw != null) {
                                if (!keyBase64.isNullOrBlank()) {
                                    val keyBytes = runCatching { Base64.decode(keyBase64, Base64.NO_WRAP) }.getOrNull()
                                    if (keyBytes != null) AttachmentCrypto.open(raw, keyBytes) else null
                                } else {
                                    raw
                                }
                            } else {
                                null
                            }
                        if (decrypted != null) {
                            ViewOnceProtectionManager.OpenResult.Ready(decrypted)
                        } else {
                            ViewOnceProtectionManager.OpenResult.Unavailable
                        }
                    } else {
                        viewOnceManager.open(
                            messageId = messageId,
                            blobHash = hash,
                        decrypt = { raw ->
                            if (!keyBase64.isNullOrBlank()) {
                                val keyBytes = runCatching { Base64.decode(keyBase64, Base64.NO_WRAP) }.getOrNull()
                                if (keyBytes != null) AttachmentCrypto.open(raw, keyBytes) else null
                            } else {
                                raw
                            }
                        },
                    )
                    }
                when (result) {
                    is ViewOnceProtectionManager.OpenResult.Ready -> {
                        val mime = msg.attachmentMime ?: "image/jpeg"
                        val dataUri = "data:$mime;base64," + Base64.encodeToString(result.bytes, Base64.NO_WRAP)
                        result.bytes.fill(0)
                        _nativeViewOnceViewer.value =
                            ChatImageViewerState(
                                messageId = messageId,
                                imageSource = dataUri,
                                isViewOnce = true,
                                devUnlocked = isDevUnlocked(),
                            )
                        evaluateJs(
                            "if (window.KnitBridge && window.KnitBridge.onViewOnceImageReady) " +
                                "window.KnitBridge.onViewOnceImageReady('${escapeJs(messageId)}', '${escapeJs(dataUri)}');",
                        )
                    }
                    ViewOnceProtectionManager.OpenResult.AlreadyViewed -> {
                        evaluateJs("if (window.KnitBridge && window.KnitBridge.onViewOnceConsumed) window.KnitBridge.onViewOnceConsumed('${escapeJs(messageId)}', true);")
                    }
                    ViewOnceProtectionManager.OpenResult.Unavailable -> {
                        evaluateJs("if (window.KnitBridge && window.KnitBridge.onAttachmentError) window.KnitBridge.onAttachmentError('تعذر فتح صورة المشاهدة لمرة واحدة');")
                    }
                }
            } catch (e: Exception) {
                viewOnceManager.clearSecureFlagIfIdle()
                evaluateJs("if (window.KnitBridge && window.KnitBridge.onAttachmentError) window.KnitBridge.onAttachmentError('خطأ أثناء فتح الصورة المحمية');")
            }
        }
    }

    @JavascriptInterface
    fun closeViewOnceImage(messageId: String) {
        debugLog("[JS->KT] closeViewOnceImage(messageId=$messageId)")
        _nativeViewOnceViewer.value = null
        if (!isDevVoReopenEnabled()) {
            _nativeChatState.value?.let { cur ->
                _nativeChatState.value =
                    cur.copy(messages = cur.messages.map { if (it.id == messageId) it.copy(viewed = true) else it })
            }
        }
        scope.launch(Dispatchers.IO) {
            if (isDevVoReopenEnabled()) {
                viewOnceManager.clearSecureFlagIfIdle()
                return@launch
            }
            val fallbackHash = if (messageId.isNotBlank()) messageRepository.find(messageId)?.attachmentHash else null
            viewOnceManager.closeAndPurge(
                messageId = messageId.ifBlank { null },
                fallbackBlobHash = fallbackHash,
                clearSecureFlag = true,
            )
            if (messageId.isNotBlank()) {
                evaluateJs("if (window.KnitBridge && window.KnitBridge.onViewOnceConsumed) window.KnitBridge.onViewOnceConsumed('${escapeJs(messageId)}', false);")
            }
        }
    }

    @JavascriptInterface
    fun setConversationPinned(
        convId: String,
        pinned: Boolean,
    ) {
        if (convId.isBlank()) return
        debugLog("[JS->KT] setConversationPinned(convId=$convId, pinned=$pinned)")
        pinStore.setPinned(convId, pinned)
    }

    @JavascriptInterface
    fun setAmoledMode(enabled: Boolean) {
        appUiPrefsStore.setAmoledMode(enabled)
        _amoledMode.value = enabled
        applyWindowThemeSurface(appUiPrefsStore.state.value.isDark)
    }

    /** TEMPORARY feature flag check (removed in Phase 5). */
    /** Opens the native Jetpack Compose AppSettingsScreen when feature flag is enabled. */
    @JavascriptInterface
    fun openAppSettings() {
        debugLog("[JS->KT] openAppSettings()")
        mainHandler.post {
            onNavigateRoute?.invoke("appSettings", null)
        }
    }

    @JavascriptInterface
    fun isWebSettingsMigrated(): Boolean = appUiPrefsStore.isMigratedFromWeb()

    /** One-time idempotent migration of legacy WebView localStorage settings to AppUiPrefsStore. */
    @JavascriptInterface
    fun migrateWebSettingsOnce(payloadJson: String): Boolean {
        if (payloadJson.isBlank()) return false
        val migrated = appUiPrefsStore.migrateFromWebOnce(payloadJson)
        if (migrated) {
            val st = appUiPrefsStore.state.value
            liquidGlassEnabled = st.liquidGlass
            _amoledMode.value = st.amoledMode
            scope.launch(Dispatchers.IO) {
                runCatching {
                    settingsStore.setThemeMode(if (st.isDark) ThemeMode.Dark else ThemeMode.Light)
                    settingsStore.setLiquidGlass(st.liquidGlass)
                }
            }
            applyWindowThemeSurface(st.isDark)
            pushAppUiSettingsToJs()
        }
        return migrated
    }

    private fun applyWindowThemeSurface(isDark: Boolean) {
        mainHandler.post {
            val bg = StartupThemeSync.resolveSurfaceColor(context)
            webView.setBackgroundColor(bg)
            (context as? android.app.Activity)?.window?.setBackgroundDrawable(
                android.graphics.drawable.ColorDrawable(bg),
            )
            (context as? android.app.Activity)?.window?.let { win ->
                val barColor = if (isDark) bg else android.graphics.Color.WHITE
                win.statusBarColor = barColor
                win.navigationBarColor = barColor
                androidx.core.view.WindowCompat.getInsetsController(win, win.decorView).apply {
                    isAppearanceLightStatusBars = !isDark
                    isAppearanceLightNavigationBars = !isDark
                }
            }
        }
    }

    fun pushAppUiSettingsToJs() {
        if ((!jsReady && !pageLoaded) || isDestroyed) return
        val payloadJson = sanitizeJsonForJs(appUiPrefsStore.toWebSyncJson())
        evaluateJs("if (window.KnitBridge && window.KnitBridge.onNativeSettingsChanged) window.KnitBridge.onNativeSettingsChanged($payloadJson);")
    }

    @JavascriptInterface
    fun setDevLocalPrefs(
        allowVoReopen: Boolean,
        allowVoDownload: Boolean,
        ghostRead: Boolean,
    ) {
        val enablingAny = allowVoReopen || allowVoDownload || ghostRead
        if (enablingAny && !devLocalPrefs.getBoolean("unlocked", false)) return
        debugLog("[JS->KT] setDevLocalPrefs(voReopen=$allowVoReopen, voDownload=$allowVoDownload, ghostRead=$ghostRead)")
        devLocalPrefs
            .edit()
            .putBoolean("vo_reopen", allowVoReopen)
            .putBoolean("vo_download", allowVoDownload)
            .putBoolean("ghost_read", ghostRead)
            .apply()
    }

    @JavascriptInterface
    fun setDevCosmetics(cosmeticsJson: String) {
        val isClearing = cosmeticsJson.isBlank() || cosmeticsJson == "null"
        if (!isClearing && !devLocalPrefs.getBoolean("unlocked", false)) return
        debugLog("[JS->KT] setDevCosmetics(len=${cosmeticsJson.length})")
        scope.launch(Dispatchers.IO) {
            try {
                val parsed =
                    if (cosmeticsJson.isBlank() || cosmeticsJson == "null") {
                        null
                    } else {
                        runCatching { json.decodeFromString<DevCosmetics>(cosmeticsJson) }.getOrNull()
                    }
                devLocalPrefs.edit().putString("cosmetics_json", if (parsed != null) json.encodeToString(DevCosmetics.serializer(), parsed) else "").apply()
                val curName = settingsStore.displayName.first()
                val curRawBio = settingsStore.status.first()
                val cleanBio = DevCosmeticsCodec.strip(curRawBio)
                val encodedBio = DevCosmeticsCodec.attachToProfileStatus(cleanBio, parsed, app.getknit.knit.TextLimits.STATUS)
                settingsStore.setProfile(curName, encodedBio)
                getInitialData()
            } catch (e: Exception) {
                Log.e(KNIT_UI_TAG, "Error saving dev cosmetics", e)
            }
        }
    }

    @JavascriptInterface
    fun saveViewOnceDevImage(dataUri: String) {
        if (!isDevVoDownloadEnabled() || dataUri.isBlank()) return
        scope.launch(Dispatchers.IO) {
            try {
                val mime = dataUri.substringAfter("data:", "image/jpeg").substringBefore(";")
                val b64 = dataUri.substringAfter("base64,", "")
                val bytes = Base64.decode(b64, Base64.NO_WRAP)
                val savedOk = gallerySaver?.saveToPictures(bytes, "vo-${System.currentTimeMillis()}", mime) ?: false
                val isEn = AppLocaleManager.getLanguage(context) == AppLocaleManager.LANG_EN
                val msgText =
                    if (savedOk) {
                        if (isEn) "Saved to gallery" else "تم حفظ الصورة في المعرض"
                    } else {
                        if (isEn) "Failed to save image" else "تعذر حفظ الصورة"
                    }
                evaluateJs("if (window.KnitBridge && window.KnitBridge.onAttachmentSaved) window.KnitBridge.onAttachmentSaved('vo', $savedOk, '${escapeJs(msgText)}');")
            } catch (e: Exception) {
                Log.e(KNIT_UI_TAG, "Error saving dev view-once image", e)
            }
        }
    }

    fun onStopFromKotlin() {
        notifier?.setVisibleConversation(null)
        if (viewOnceManager.isViewerActive()) {
            debugLog("[KT->VO] App backgrounded while View-Once active; purging bytes and keeping FLAG_SECURE for Recents")
            scope.launch(Dispatchers.IO) {
                viewOnceManager.closeAndPurge(clearSecureFlag = false)
            }
            evaluateJs("if (window.closeImageViewer) window.closeImageViewer(true);")
        }
    }

    private val savedAttachmentHashes = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    
    @JavascriptInterface
    fun saveOrOpenAttachment(msgId: String) {
        if (msgId.isBlank()) return
        debugLog("[JS->KT] saveOrOpenAttachment(msgId=$msgId)")
        scope.launch(Dispatchers.IO) {
            try {
                val msg = messageRepository.find(msgId) ?: return@launch
                if (msg.body.startsWith(VIEW_ONCE_MARKER)) {
                    evaluateJs(
                        "if (window.KnitBridge && window.KnitBridge.onAttachmentSaved) " +
                            "window.KnitBridge.onAttachmentSaved('${escapeJs(msgId)}', false, 'لا يمكن حفظ صور المشاهدة لمرة واحدة');",
                    )
                    return@launch
                }
                val hash = msg.attachmentHash ?: return@launch; if (savedAttachmentHashes.contains(hash)) { evaluateJs("if (window.KnitBridge && window.KnitBridge.onAttachmentSaved) window.KnitBridge.onAttachmentSaved('${escapeJs(msgId)}', true, 'الصورة محفوظة بالفعل في المعرض');"); return@launch }
                val rawBlob = blobs.bytes(hash)
                if (rawBlob == null) {
                    debugLog("[KT->ENGINE] Blob $hash missing locally; calling downloadAttachment($hash)")
                    meshController.downloadAttachment(hash)
                    evaluateJs(
                        "if (window.KnitBridge && window.KnitBridge.onAttachmentSaved) " +
                            "window.KnitBridge.onAttachmentSaved('${escapeJs(msgId)}', false, 'جاري تنزيل الملف من الطرف الآخر عبر الشبكة...');",
                    )
                    return@launch
                }
                val decrypted =
                    if (!msg.attachmentKey.isNullOrBlank()) {
                        val keyBytes = runCatching { Base64.decode(msg.attachmentKey, Base64.NO_WRAP) }.getOrNull()
                        if (keyBytes != null) AttachmentCrypto.open(rawBlob, keyBytes) else null
                    } else {
                        rawBlob
                    }
                if (decrypted == null) {
                    evaluateJs(
                        "if (window.KnitBridge && window.KnitBridge.onAttachmentSaved) " +
                            "window.KnitBridge.onAttachmentSaved('${escapeJs(msgId)}', false, 'تعذر فك تشفير الملف');",
                    )
                    return@launch
                }
                val mime = msg.attachmentMime ?: "application/octet-stream"
                val fileName = msg.attachmentName?.takeIf { it.isNotBlank() } ?: "knit-$hash"

                val savedOk =
                    when {
                        mime.startsWith("image/") && gallerySaver != null -> gallerySaver.saveToPictures(decrypted, hash, mime)
                        mime.startsWith("video/") && gallerySaver != null -> gallerySaver.saveToMovies(decrypted, hash, mime)
                        else -> saveFileToDownloads(decrypted, fileName, mime)
                    }
                if (savedOk) { savedAttachmentHashes.add(hash)
                    evaluateJs(
                        "if (window.KnitBridge && window.KnitBridge.onAttachmentSaved) " +
                            "window.KnitBridge.onAttachmentSaved('${escapeJs(msgId)}', true, 'تم حفظ الملف (${escapeJs(fileName)}) في تنزيلات الهاتف');",
                    )
                } else {
                    evaluateJs(
                        "if (window.KnitBridge && window.KnitBridge.onAttachmentSaved) " +
                            "window.KnitBridge.onAttachmentSaved('${escapeJs(msgId)}', false, 'تعذر حفظ الملف في وحدة التخزين');",
                    )
                }
            } catch (_: Exception) {
                evaluateJs(
                    "if (window.KnitBridge && window.KnitBridge.onAttachmentSaved) " +
                        "window.KnitBridge.onAttachmentSaved('${escapeJs(msgId)}', false, 'خطأ أثناء حفظ الملف');",
                )
            }
        }
    }

    private fun saveFileToDownloads(
        bytes: ByteArray,
        displayName: String,
        mime: String,
    ): Boolean =
        runCatching {
            val values =
                ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, displayName)
                    put(MediaStore.Downloads.MIME_TYPE, mime)
                    put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/Knit")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return false
            resolver.openOutputStream(uri)?.use { out -> out.write(bytes) } ?: return false
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            true
        }.getOrDefault(false)

    @JavascriptInterface
    fun retryMessage(msgId: String) {
        debugLog("[JS->KT] retryMessage(msgId=$msgId)")
        scope.launch(Dispatchers.IO) {
            val msg = messageRepository.find(msgId)
            if (msg == null) {
                evaluateJs("if (window.KnitBridge) window.KnitBridge.onAttachmentError('الرسالة غير موجودة في قاعدة البيانات');")
                return@launch
            }
            try {
                // If the message is already parked pendingKey, trigger key discovery + mesh heal instead of duplicating the row!
                if (msg.pendingKey) {
                    debugLog("[KT->ENGINE] Message $msgId is pendingKey; triggering importContact(${msg.conversationId}) + heal()")
                    if (Conversations.kindFor(msg.conversationId) == ConversationKind.DM) {
                        runCatching { meshController.importContact(msg.conversationId) }
                    }
                    meshController.heal()
                    return@launch
                }
                val kind = Conversations.kindFor(msg.conversationId)
                if (kind == ConversationKind.NEARBY && !devLocalPrefs.getBoolean("unlocked", false)) {
                    val myId = identity.nodeId()
                    val mute = moderationEngine.activeMuteFor(myId)
                    if (mute != null && !CommunityModerationCodec.isModControl(msg.body)) {
                        evaluateJs("if (window.showToast) window.showToast('أنت مقيد حالياً من الكتابة في المجتمع', 'error');")
                        evaluateJs(
                            "if (window.KnitBridge) window.KnitBridge.onMessageStatusChanged(" +
                                "'${escapeJs(msg.conversationId)}', '${escapeJs(msgId)}', 'failed');",
                        )
                        return@launch
                    }
                }
                val groupInfo =
                    if (kind == ConversationKind.GROUP) {
                        groupRepository.find(msg.conversationId)?.toGroupInfo()
                    } else {
                        null
                    }
                val recipientId = if (kind == ConversationKind.DM) msg.conversationId else null
                val success =
                    meshController.sendChat(
                        text = msg.body,
                        recipientId = recipientId,
                        group = groupInfo,
                    )
                if (!success) {
                    evaluateJs(
                        "if (window.KnitBridge) window.KnitBridge.onMessageStatusChanged(" +
                            "'${escapeJs(msg.conversationId)}', '${escapeJs(msgId)}', 'failed');",
                    )
                }
            } catch (_: Exception) {
                evaluateJs(
                    "if (window.KnitBridge) window.KnitBridge.onMessageStatusChanged(" +
                        "'${escapeJs(msg.conversationId)}', '${escapeJs(msgId)}', 'failed');",
                )
            }
        }
    }

    @JavascriptInterface
    fun deleteMessage(
        msgId: String,
        forEveryone: Boolean,
    ) {
        debugLog("[JS->KT] deleteMessage(msgId=$msgId, forEveryone=$forEveryone)")
        scope.launch(Dispatchers.IO) {
            try {
                val msg = messageRepository.find(msgId) ?: return@launch
                val myNodeId = identity.nodeId()
                if (forEveryone) {
                    if (!DeleteForEveryoneCodec.canDeleteForEveryone(myNodeId, msg.senderId)) {
                        evaluateJs("if (window.showToast) window.showToast('يمكن حذف رسائلك فقط لدى الجميع', 'error');")
                        return@launch
                    }
                    deletedMessagesStore.markDeleted(msg.id)
                    val kind = Conversations.kindFor(msg.conversationId)
                    val groupInfo =
                        if (kind == ConversationKind.GROUP) {
                            groupRepository.find(msg.conversationId)?.toGroupInfo()
                        } else {
                            null
                        }
                    val recipientId = if (kind == ConversationKind.DM) msg.conversationId else null
                    val delWire = DeleteForEveryoneCodec.encode(msg.id)
                    meshController.sendChat(
                        text = delWire,
                        recipientId = recipientId,
                        group = groupInfo,
                        replyTo = null,
                    )
                    if (!msg.attachmentHash.isNullOrBlank()) {
                        runCatching { localDelete.delete(msg.id, msg.attachmentHash) }
                    }
                    getInitialData()
                } else {
                    localDelete.delete(msg.id, msg.attachmentHash)
                }
            } catch (e: Exception) {
                Log.e(KNIT_UI_TAG, "Error deleting message", e)
            }
        }
    }

    @JavascriptInterface
    fun forwardMessage(
        msgId: String,
        targetsJson: String,
    ) {
        debugLog("[JS->KT] forwardMessage(msgId=$msgId, targets=$targetsJson)")
        scope.launch(Dispatchers.IO) {
            try {
                val src = messageRepository.find(msgId)
                if (src == null) {
                    evaluateJs("if (window.showToast) window.showToast('تعذر العثور على الرسالة', 'error');")
                    return@launch
                }
                if (src.body.contains(VIEW_ONCE_MARKER)) {
                    evaluateJs("if (window.showToast) window.showToast('لا يمكن إعادة توجيه صور المشاهدة لمرة واحدة', 'error');")
                    return@launch
                }
                val targets = runCatching { json.decodeFromString<List<String>>(targetsJson) }.getOrDefault(emptyList()).distinct()
                if (targets.isEmpty()) return@launch

                val fxDec = DevCosmeticsCodec.decode(src.body)
                val colDec = DevBubbleColorCodec.decode(fxDec.cleanText)
                val cleanText = Regex("^\u2063TINY(?::\\d+)?\u2063").replace(colDec.text, "").trim()
                val rawBytes = src.attachmentHash?.let { blobs.bytes(it) }
                val mime = src.attachmentMime.orEmpty()

                var sentCount = 0
                var blockedCommunity = false
                val myNodeId = identity.nodeId()
                for (targetConvId in targets) {
                    val kind = Conversations.kindFor(targetConvId)
                    if (kind == ConversationKind.NEARBY && !devLocalPrefs.getBoolean("unlocked", false)) {
                        val mute = moderationEngine.activeMuteFor(myNodeId)
                        if (mute != null) {
                            blockedCommunity = true
                            continue
                        }
                    }
                    val groupInfo =
                        if (kind == ConversationKind.GROUP) {
                            groupRepository.find(targetConvId)?.toGroupInfo()
                        } else {
                            null
                        }
                    val recipientId = if (kind == ConversationKind.DM) targetConvId else null
                    if (kind == ConversationKind.DM || kind == ConversationKind.GROUP) {
                        settingsStore.accept(targetConvId)
                    }
                    if (kind == ConversationKind.DM) {
                        runCatching { meshController.importContact(targetConvId) }
                    }

                    val ok =
                        if (rawBytes != null && rawBytes.isNotEmpty()) {
                            if (kind == ConversationKind.NEARBY && !mime.startsWith("image/")) {
                                false
                            } else {
                                val safeName = (src.attachmentName ?: "forward.bin").replace(Regex("[^A-Za-z0-9._-]"), "_")
                                val tmpFile = java.io.File(context.cacheDir, "fwd_${System.currentTimeMillis()}_$safeName")
                                try {
                                    tmpFile.writeBytes(rawBytes)
                                    val uri = android.net.Uri.fromFile(tmpFile)
                                    val ingested =
                                        when {
                                            mime.startsWith("image/") -> attachmentStore.ingest(uri, screen = false)
                                            mime.startsWith("video/") -> attachmentStore.ingestVideo(uri, screen = false)
                                            else -> attachmentStore.ingestFile(uri, screen = false)
                                        }
                                    if (ingested is AttachmentStore.IngestResult.Success) {
                                        meshController.sendChat(
                                            text = cleanText,
                                            attachment = ingested.ingested,
                                            recipientId = recipientId,
                                            group = groupInfo,
                                            replyTo = null,
                                        )
                                    } else {
                                        false
                                    }
                                } finally {
                                    runCatching { tmpFile.delete() }
                                }
                            }
                        } else if (cleanText.isNotBlank()) {
                            meshController.sendChat(
                                text = cleanText,
                                recipientId = recipientId,
                                group = groupInfo,
                                replyTo = null,
                            )
                        } else {
                            false
                        }
                    if (ok) sentCount++
                }
                val isEn = AppLocaleManager.getLanguage(context) == AppLocaleManager.LANG_EN
                if (blockedCommunity && sentCount == 0) {
                    val errMsg = if (isEn) "You are currently muted in Community" else "أنت مقيد حالياً من الكتابة في المجتمع"
                    evaluateJs("if (window.showToast) window.showToast('${escapeJs(errMsg)}', 'error');")
                } else {
                    val toastMsg = if (isEn) "Forwarded to $sentCount chat(s)" else "تمت إعادة التوجيه إلى $sentCount محادثة"
                    evaluateJs("if (window.showToast) window.showToast('${escapeJs(toastMsg)}', 'success');")
                }
            } catch (e: Exception) {
                Log.e(KNIT_UI_TAG, "Error forwarding message", e)
            }
        }
    }

    @JavascriptInterface
    fun unlockDeveloperWithSecret(secret: String): Boolean {
        val ok = AdminAuthorityPolicy.verifyDeveloperSecret(secret)
        if (!ok) return false
        appUiPrefsStore.setDevUnlockedNativeState(true)
        scope.launch(Dispatchers.IO) {
            moderationEngine.setDeveloperNodeId(identity.nodeId())
            pushModerationUpdateToJs()
            getInitialData()
        }
        return true
    }

    @JavascriptInterface
    fun setDevUnlockedNative(unlocked: Boolean) {
        // Security gate: JS can lock developer mode, but can NEVER unlock it without passing unlockDeveloperWithSecret().
        if (unlocked) return
        appUiPrefsStore.setDevUnlockedNativeState(false)
        context.getSharedPreferences("knit_dev_prefs_v1", Context.MODE_PRIVATE).edit().putBoolean("unlocked", false).apply()
        pushModerationUpdateToJs()
    }

    private fun pushModerationUpdateToJs() {
        val snap = moderationEngine.snapshot(includeAuditLog = devLocalPrefs.getBoolean("unlocked", false))
        val modJson = sanitizeJsonForJs(json.encodeToString(snap))
        evaluateJs("if (window.KnitBridge && window.KnitBridge.onModerationUpdated) window.KnitBridge.onModerationUpdated($modJson);")
    }

    fun pushSystemNotificationToJs(payload: SystemNotificationPayload) {
        val notifJson = sanitizeJsonForJs(json.encodeToString(payload))
        evaluateJs(
            "if (window.KnitBridge && window.KnitBridge.onSystemNotification) " +
                "window.KnitBridge.onSystemNotification($notifJson);",
        )
    }

    /**
     * Foundation entry point for future Bluetooth/nearby signed update announcements.
     * Validates authenticity, freshness, version, compatibility, deduplication, and rate-limits
     * before surfacing a localized card in the System Notifications Center.
     * Never downloads or installs APKs.
     */
    fun handleDiscoveredUpdateAnnouncement(
        announcement: UpdateAnnouncement,
        peerNodeId: String,
    ): UpdateValidationResult {
        val result = updateAnnouncementValidator.validate(announcement, peerNodeId)
        if (result is UpdateValidationResult.Accepted) {
            pushSystemNotificationToJs(result.notification)
        }
        return result
    }

    private fun applyModerationPass(
        messages: List<MessageEntity>,
        myNodeId: String,
        dir: PeerDirectory,
    ): Boolean {
        val modMessages = messages.filter { CommunityModerationCodec.isModControl(it.body) }
        if (modMessages.isEmpty()) return false
        val before = moderationEngine.snapshot(includeAuditLog = false)
        val decoded =
            modMessages.mapNotNull { m ->
                CommunityModerationCodec.decode(m.body)?.let { cmd -> m to cmd }
            }
        // Apply role changes (PROMOTE/DEMOTE/SYNC) first so MUTE/PIN commands from promoted moderators apply deterministically.
        val ordered =
            decoded.sortedBy { (_, cmd) ->
                when (cmd) {
                    is CommunityModerationCodec.Command.SyncModerators -> 0
                    is CommunityModerationCodec.Command.Promote -> 1
                    is CommunityModerationCodec.Command.Demote -> 2
                    else -> 3
                }
            }
        for ((m, cmd) in ordered) {
            val isSentByMe = (m.senderId == myNodeId)
            val senderLabel = if (isSentByMe) "You" else dir.label(m.senderId).text.ifBlank { Alias.aliasFor(m.senderId) }
            val senderIsDev =
                AdminAuthorityPolicy.isAuthorizedAdmin(
                    senderNodeId = m.senderId,
                    localNodeId = myNodeId,
                    localDevUnlocked = devLocalPrefs.getBoolean("unlocked", false),
                    cmd = cmd,
                )
            moderationEngine.applyCommand(
                senderNodeId = m.senderId,
                senderName = senderLabel,
                senderIsDeveloperAuthority = senderIsDev,
                cmd = cmd,
                nowMs = m.sentAt,
            )
        }
        val after = moderationEngine.snapshot(includeAuditLog = false)
        return before != after
    }

    @JavascriptInterface
    fun promoteModerator(targetNodeId: String) {
        if (!devLocalPrefs.getBoolean("unlocked", false) || targetNodeId.isBlank()) return
        scope.launch(Dispatchers.IO) {
            val myId = identity.nodeId()
            val myName = settingsStore.displayName.first().ifBlank { "Developer" }
            val cmd = CommunityModerationCodec.Command.Promote(targetNodeId)
            if (moderationEngine.applyCommand(myId, myName, true, cmd)) {
                meshController.sendChat(text = CommunityModerationCodec.encode(cmd), recipientId = null, group = null, replyTo = null)
                pushModerationUpdateToJs()
                getInitialData()
            }
        }
    }

    @JavascriptInterface
    fun demoteModerator(targetNodeId: String) {
        if (!devLocalPrefs.getBoolean("unlocked", false) || targetNodeId.isBlank()) return
        scope.launch(Dispatchers.IO) {
            val myId = identity.nodeId()
            val myName = settingsStore.displayName.first().ifBlank { "Developer" }
            val cmd = CommunityModerationCodec.Command.Demote(targetNodeId)
            if (moderationEngine.applyCommand(myId, myName, true, cmd)) {
                meshController.sendChat(text = CommunityModerationCodec.encode(cmd), recipientId = null, group = null, replyTo = null)
                pushModerationUpdateToJs()
                getInitialData()
            }
        }
    }

    @JavascriptInterface
    fun grantVerificationBadge(targetNodeId: String) {
        // Strict native Tier-1 authority gate: never trust JS alone.
        if (!devLocalPrefs.getBoolean("unlocked", false) || targetNodeId.isBlank()) return
        scope.launch(Dispatchers.IO) {
            val myId = identity.nodeId()
            val myName = settingsStore.displayName.first().ifBlank { "Developer" }
            val issuedAt = maxOf(System.currentTimeMillis(), moderationEngine.verifiedUpdatedAt(targetNodeId) + 1L)
            val auth = AdminAuthorityPolicy.signCommand(myId, "VERIFY", "$targetNodeId|$issuedAt")
            val cmd = CommunityModerationCodec.Command.VerifyUser(targetNodeId, issuedAtMs = issuedAt, auth = auth)
            if (moderationEngine.applyCommand(myId, myName, true, cmd, nowMs = issuedAt)) {
                val wire = CommunityModerationCodec.encode(cmd)
                // 1. Broadcast to Community/Nearby mesh scope
                runCatching { meshController.sendChat(text = wire, recipientId = null, group = null, replyTo = null) }
                // 2. Deliver directly to target + all currently connected peers so users who never visit Community receive it immediately
                if (targetNodeId != myId) {
                    runCatching { meshController.sendChat(text = wire, recipientId = targetNodeId, group = null, replyTo = null) }
                }
                meshController.neighbors.value.forEach { n ->
                    if (n.nodeId != myId && n.nodeId != targetNodeId) {
                        runCatching { meshController.sendChat(text = wire, recipientId = n.nodeId, group = null, replyTo = null) }
                    }
                }
                pushModerationUpdateToJs()
            }
        }
    }

    @JavascriptInterface
    fun revokeVerificationBadge(targetNodeId: String) {
        // Strict native Tier-1 authority gate: never trust JS alone.
        if (!devLocalPrefs.getBoolean("unlocked", false) || targetNodeId.isBlank()) return
        scope.launch(Dispatchers.IO) {
            val myId = identity.nodeId()
            val myName = settingsStore.displayName.first().ifBlank { "Developer" }
            val issuedAt = maxOf(System.currentTimeMillis(), moderationEngine.verifiedUpdatedAt(targetNodeId) + 1L)
            val auth = AdminAuthorityPolicy.signCommand(myId, "UNVERIFY", "$targetNodeId|$issuedAt")
            val cmd = CommunityModerationCodec.Command.RevokeVerify(targetNodeId, issuedAtMs = issuedAt, auth = auth)
            if (moderationEngine.applyCommand(myId, myName, true, cmd, nowMs = issuedAt)) {
                val wire = CommunityModerationCodec.encode(cmd)
                runCatching { meshController.sendChat(text = wire, recipientId = null, group = null, replyTo = null) }
                if (targetNodeId != myId) {
                    runCatching { meshController.sendChat(text = wire, recipientId = targetNodeId, group = null, replyTo = null) }
                }
                meshController.neighbors.value.forEach { n ->
                    if (n.nodeId != myId && n.nodeId != targetNodeId) {
                        runCatching { meshController.sendChat(text = wire, recipientId = n.nodeId, group = null, replyTo = null) }
                    }
                }
                pushModerationUpdateToJs()
            }
        }
    }

    @JavascriptInterface
    fun muteCommunityMember(
        targetNodeId: String,
        durationHours: Int,
    ) {
        if (targetNodeId.isBlank() || durationHours !in CommunityModerationCodec.ALLOWED_MUTE_HOURS) return
        scope.launch(Dispatchers.IO) {
            val myId = identity.nodeId()
            val isDev = devLocalPrefs.getBoolean("unlocked", false)
            if (!isDev && !moderationEngine.isModerator(myId)) return@launch
            val myName = settingsStore.displayName.first().ifBlank { Alias.aliasFor(myId) }
            val nowMs = System.currentTimeMillis()
            val expiresAt = nowMs + (durationHours.toLong() * 3600_000L)
            val cmd = CommunityModerationCodec.Command.Mute(targetNodeId, durationHours, expiresAt, issuedAtMs = nowMs)
            if (moderationEngine.applyCommand(myId, myName, isDev, cmd, nowMs = nowMs)) {
                meshController.sendChat(text = CommunityModerationCodec.encode(cmd), recipientId = null, group = null, replyTo = null)
                pushModerationUpdateToJs()
                getInitialData()
            }
        }
    }

    @JavascriptInterface
    fun unmuteCommunityMember(targetNodeId: String) {
        if (targetNodeId.isBlank()) return
        scope.launch(Dispatchers.IO) {
            val myId = identity.nodeId()
            val isDev = devLocalPrefs.getBoolean("unlocked", false)
            if (!isDev && !moderationEngine.isModerator(myId)) return@launch
            val myName = settingsStore.displayName.first().ifBlank { Alias.aliasFor(myId) }
            val nowMs = System.currentTimeMillis()
            val cmd = CommunityModerationCodec.Command.Unmute(targetNodeId, issuedAtMs = nowMs)
            if (moderationEngine.applyCommand(myId, myName, isDev, cmd, nowMs = nowMs)) {
                meshController.sendChat(text = CommunityModerationCodec.encode(cmd), recipientId = null, group = null, replyTo = null)
                pushModerationUpdateToJs()
                getInitialData()
            }
        }
    }

    @JavascriptInterface
    fun togglePinCommunityMessage(
        convId: String,
        msgId: String,
        pin: Boolean,
    ) {
        if (convId.isBlank() || msgId.isBlank()) return
        scope.launch(Dispatchers.IO) {
            val myId = identity.nodeId()
            val isDev = devLocalPrefs.getBoolean("unlocked", false)
            if (!isDev && !moderationEngine.isModerator(myId)) return@launch
            val myName = settingsStore.displayName.first().ifBlank { Alias.aliasFor(myId) }
            val cmd =
                if (pin) {
                    CommunityModerationCodec.Command.Pin(convId, msgId)
                } else {
                    CommunityModerationCodec.Command.Unpin(convId, msgId)
                }
            if (moderationEngine.applyCommand(myId, myName, isDev, cmd)) {
                val kind = Conversations.kindFor(convId)
                val groupInfo = if (kind == ConversationKind.GROUP) groupRepository.find(convId)?.toGroupInfo() else null
                val recipientId = if (kind == ConversationKind.DM) convId else null
                meshController.sendChat(text = CommunityModerationCodec.encode(cmd), recipientId = recipientId, group = groupInfo, replyTo = null)
                pushModerationUpdateToJs()
                getInitialData()
            }
        }
    }

    @JavascriptInterface
    fun toggleReaction(
        msgId: String,
        emoji: String,
    ) {
        if (emoji.isBlank()) return
        debugLog("[JS->KT] toggleReaction(msgId=$msgId, emoji=$emoji)")
        val mutex = reactionMutexes.computeIfAbsent(msgId) { Mutex() }
        scope.launch(Dispatchers.IO) {
            mutex.withLock {
                try {
                    val msg = messageRepository.find(msgId)
                    if (msg == null) {
                        evaluateJs("if (window.KnitBridge) window.KnitBridge.onReactionFailed('${escapeJs(msgId)}', 'الرسالة غير موجودة');")
                        return@withLock
                    }
                    val kind = Conversations.kindFor(msg.conversationId)
                    val groupInfo =
                        if (kind == ConversationKind.GROUP) {
                            groupRepository.find(msg.conversationId)?.toGroupInfo()
                        } else {
                            null
                        }
                    val recipientId = if (kind == ConversationKind.DM) msg.conversationId else null

                    val myNodeId = identity.nodeId()
                    // MeshManager.sendReaction performs atomic toggle (same emoji -> null retraction; different -> replace).
                    // Passing "" previously caused isValidReactionEmoji("") to reject every retraction!
                    meshController.sendReaction(
                        messageId = msg.id,
                        emoji = emoji,
                        recipientId = recipientId,
                        group = groupInfo,
                    )
                    val authoritativeRows =
                        reactionRepository
                            .observeReactionsFor(msg.id)
                            .first()
                            .filter { !it.emoji.isNullOrBlank() && it.emoji != "\u2063READ\u2063" }
                    val rEntries =
                        authoritativeRows.map { r ->
                            val isMine = r.reactorNodeId == myNodeId
                            UiReaction(emoji = r.emoji!!, userId = if (isMine) "me" else r.reactorNodeId, isMine = isMine)
                        }
                    val addedNow = rEntries.any { it.isMine && it.emoji == emoji }
                    val newKey = canonicalReactionsKey(rEntries)
                    knownMessageStates[msg.id]?.let { snap ->
                        knownMessageStates[msg.id] = snap.copy(reactionsKey = newKey)
                    }
                    val entriesJson = sanitizeJsonForJs(json.encodeToString(rEntries))
                    evaluateJs(
                        "if (window.KnitBridge) window.KnitBridge.onReactionConfirmed(" +
                            "'${escapeJs(msg.conversationId)}', '${escapeJs(msg.id)}', '${escapeJs(emoji)}', $addedNow, 'me', $entriesJson);",
                    )
                } catch (e: Exception) {
                    evaluateJs(
                        "if (window.KnitBridge) window.KnitBridge.onReactionFailed(" +
                            "'${escapeJs(msgId)}', '${escapeJs(e.message ?: "فشل إرسال التفاعل")}');",
                    )
                }
            }
        }
    }

    @JavascriptInterface
    fun updateProfile(
        name: String,
        bio: String,
        avatarBase64: String,
    ) {
        debugLog("[JS->KT] updateProfile(name=$name, bioLen=${bio.length}, hasAvatar=${avatarBase64.isNotBlank()})")
        scope.launch(Dispatchers.IO) {
            try {
                val savedCosmeticsJson = devLocalPrefs.getString("cosmetics_json", "").orEmpty()
                val savedCosmetics = savedCosmeticsJson.takeIf { it.isNotBlank() }?.let { runCatching { json.decodeFromString<DevCosmetics>(it) }.getOrNull() }
                val finalBio = DevCosmeticsCodec.attachToProfileStatus(bio.trim(), savedCosmetics, app.getknit.knit.TextLimits.STATUS)
                settingsStore.setProfile(name.trim(), finalBio)
                var avatarSaved = true
                if (avatarBase64.isNotBlank() && !avatarBase64.startsWith("unchanged")) {
                    val bytes =
                        runCatching {
                            Base64.decode(avatarBase64.substringAfter("base64,"), Base64.NO_WRAP)
                        }.getOrNull()

                    if (bytes != null) {
                        val bitmap = decodeOrientedBounded(bytes, AVATAR_DECODE_MAX_DIM)
                        if (bitmap != null) {
                            val hash = avatarStore.saveOwnAvatar(bitmap)
                            if (hash != null) {
                                settingsStore.setOwnAvatar(hash, System.currentTimeMillis())
                            } else {
                                avatarSaved = false
                            }
                        } else {
                            avatarSaved = false
                        }
                    }
                }
                if (avatarSaved) {
                    evaluateJs(
                        "if (window.KnitBridge) window.KnitBridge.onProfileUpdated(true, 'تم حفظ الملف الشخصي بنجاح وبثه للأجهزة المتصلة');",
                    )
                } else {
                    evaluateJs(
                        "if (window.KnitBridge) window.KnitBridge.onProfileUpdated(false, 'تم حفظ الاسم والحالة لكن تعذر حفظ الصورة');",
                    )
                }
            } catch (e: Exception) {
                evaluateJs(
                    "if (window.KnitBridge) window.KnitBridge.onProfileUpdated(false, '${escapeJs(e.message ?: "فشل تحديث الملف الشخصي")}');",
                )
            }
        }
    }

    @JavascriptInterface
    fun restartMeshService() {
        debugLog("[JS->KT] restartMeshService()")
        scope.launch {
            withContext(Dispatchers.IO) {
                runCatching { settingsStore.setMeshEnabled(true) }
            }
            MeshService.start(context)
            meshController.heal()
        }
    }

    @JavascriptInterface
    fun startVoiceCall(peerId: String) {
        debugLog("[JS->KT] startVoiceCall(peerId=$peerId)")
        if (peerId.isBlank() || Conversations.kindFor(peerId) != ConversationKind.DM) {
            evaluateJs("if (window.KnitBridge) window.KnitBridge.onAttachmentError('المكالمات الصوتية متاحة في المحادثات الفردية المباشرة فقط');")
            return
        }
        val hasAudioPerm =
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (!hasAudioPerm) {
            mainHandler.post { onRequestAudioPermission?.invoke() }
            evaluateJs("if (window.KnitBridge) window.KnitBridge.onAttachmentError('يرجى السماح بإذن الميكروفون لإجراء المكالمة الصوتية');")
            return
        }
        val calls = callManager
        if (calls == null) {
            evaluateJs("if (window.KnitBridge) window.KnitBridge.onAttachmentError('خدمة المكالمات غير مفعلة في هذا البناء');")
            return
        }
        scope.launch {
            // Cross-feature safety on Main thread (VoiceRecorder is not thread-safe): only cancel if actively recording/paused,
            // and stop any active voice-note playback before acquiring Telecom/WebRTC audio resources.
            val wasRecording = voiceRecorder.elapsedMs() > 0L || voiceRecorder.isPaused
            if (wasRecording) {
                runCatching { voiceRecorder.cancel() }
                evaluateJs(
                    "if (window.KnitBridge && window.KnitBridge.onVoiceRecordingState) " +
                        "window.KnitBridge.onVoiceRecordingState(false, 0, '');",
                )
            }
            runCatching { voicePlayer.stop() }
        releaseNativePreviewPlayer()
        nativeVoiceTimerJob?.cancel()
            val preferMesh =
                runCatching {
                    org.koin.core.context.GlobalContext
                        .getOrNull()
                        ?.getOrNull<app.getknit.knit.data.settings.CallPreferenceStore>()
                        ?.preferMesh
                        ?.first()
                        ?: false
                }.getOrDefault(false)
            val kind = if (preferMesh && calls.walkieEnabled) CallKind.WALKIE else CallKind.AUTO
            val refusal = calls.start(peerId, kind)
            debugLog("[KT->CALL] calls.start($peerId, $kind) -> refusal=$refusal")
            if (refusal != null) {
                val msg =
                    when (refusal) {
                        CallRefusal.BUSY -> "توجد مكالمة جارية بالفعل"
                        CallRefusal.SELF -> "لا يمكنك الاتصال بنفسك"
                        CallRefusal.NO_LIVE -> "جهاز الطرف الآخر لا يدعم المكالمات الصوتية أو لم يكتمل تبادل مفاتيحه بعد"
                        CallRefusal.NO_RELAY -> "تعذر بدء المكالمة: يلزم اتصال مباشر أو تفعيل خادم Relay"
                    }
                evaluateJs("if (window.KnitBridge) window.KnitBridge.onAttachmentError('${escapeJs(msg)}');")
                evaluateJs("if (window.KnitBridge) window.KnitBridge.onCallEvent('ended', '${escapeJs(peerId)}');")
            }
        }
    }

    @JavascriptInterface
    fun endVoiceCall() {
        debugLog("[JS->KT] endVoiceCall()")
        val calls = callManager ?: return
        scope.launch {
            runCatching { calls.hangUp() }
        }
    }

    @JavascriptInterface
    fun acceptVoiceCall() {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            mainHandler.post { onRequestAudioPermission?.invoke() }
            evaluateJs("if (window.KnitBridge) window.KnitBridge.onAttachmentError('يرجى السماح بإذن الميكروفون لقبول المكالمة');")
            return
        }
        val calls = callManager ?: return
        val id = activeCallId ?: calls.state.value?.id ?: return
        scope.launch {
            runCatching { calls.answer(id) }
        }
    }

    @JavascriptInterface
    fun declineVoiceCall() {
        val calls = callManager ?: return
        val id = activeCallId ?: calls.state.value?.id
        scope.launch {
            runCatching {
                if (id != null) calls.decline(id, CallPayload.REASON_USER) else calls.hangUp()
            }
        }
    }

    private fun startObservingMeshEvents() {
        scope.launch {
            var activeMsgId: String? = null
            voicePlayer.nowPlaying.collect { pb ->
                if (pb != null) {
                    val mId = lastPlayingMsgId ?: activeMsgId ?: return@collect
                    activeMsgId = mId
_nativeVoicePlayback.value = ChatActiveVoicePlayback(mId, pb.playing, pb.positionMs, pb.durationMs)
                    evaluateJs("window.KnitBridge && window.KnitBridge.onVoicePlaybackState && window.KnitBridge.onVoicePlaybackState('${escapeJs(mId)}', ${pb.playing}, ${pb.positionMs}, ${pb.durationMs});")
                } else if (activeMsgId != null) {
                    val endedId = activeMsgId ?: return@collect
                    activeMsgId = null
_nativeVoicePlayback.value = null
                    evaluateJs("window.KnitBridge && window.KnitBridge.onVoicePlaybackState && window.KnitBridge.onVoicePlaybackState('${escapeJs(endedId)}', false, 0, 0);")
                }
            }
        }
        callManager?.let { calls ->
            scope.launch {
                var lastPhase: CallPhase? = null
                var lastCallId: String? = null
                var lastPeerId: String? = null
                var lastWalkie: Boolean? = null
                calls.state.collect { callState ->
                    _isCallOverlayActive.value = (callState != null)
                    if (callState == null) {
                        if (lastCallId != null || lastPhase != null) {
                            val endedPeer = lastPeerId ?: ""
                            activeCallId = null
                            lastPhase = null
                            lastCallId = null
                            lastPeerId = null
                            lastWalkie = null
                            evaluateJs("if (window.KnitBridge && window.KnitBridge.onCallEvent) window.KnitBridge.onCallEvent('ended', '${escapeJs(endedPeer)}');")
                        }
                        return@collect
                    }
                    activeCallId = callState.id
                    if (callState.phase != lastPhase || callState.id != lastCallId || callState.walkie != lastWalkie) {
                        lastPhase = callState.phase
                        lastCallId = callState.id
                        lastPeerId = callState.peerId
                        lastWalkie = callState.walkie
                        val isEn = AppLocaleManager.getLanguage(context) == AppLocaleManager.LANG_EN
                        val eventName =
                            when (callState.phase) {
                                CallPhase.Calling -> "calling"
                                CallPhase.Ringing -> "ringing"
                                CallPhase.Alerting -> {
                                    if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                                        mainHandler.post { onRequestAudioPermission?.invoke() }
                                    }
                                    "incoming"
                                }
                                CallPhase.Connecting -> "connecting"
                                CallPhase.Connected -> if (callState.walkie) "walkie_connected" else "connected"
                                CallPhase.Reconnecting -> "reconnecting"
                                CallPhase.Ended -> "ended"
                            }
                        val endReasonMsg =
                            when {
                                callState.phase == CallPhase.Connected && callState.walkie && callState.degraded ->
                                    if (isEn) {
                                        "Live audio unavailable — switched to Walkie-Talkie mode (hold to talk)."
                                    } else {
                                        "تعذر الصوت المباشر — تم التحويل إلى وضع اللاسلكي (اضغط مطولاً للتحدث)."
                                    }
                                callState.phase == CallPhase.Ended && callState.reason == CallPayload.REASON_NO_ROUTE ->
                                    if (isEn) {
                                        "Call failed: no audio path found. Ensure both devices share Wi-Fi/Hotspot and 'Relay all calls' is off when offline."
                                    } else {
                                        "تعذر فتح مسار صوتي للمكالمة: تأكد من اتصال الجهازين بنفس الشبكة/الهوتسبوت وإيقاف خيار التمرير الإجباري بدون إنترنت."
                                    }
                                else -> ""
                            }
                        evaluateJs(
                            "if (window.KnitBridge && window.KnitBridge.onCallEvent) " +
                                "window.KnitBridge.onCallEvent('$eventName', '${escapeJs(callState.peerId)}', '${escapeJs(endReasonMsg)}');",
                        )
                        if (callState.phase == CallPhase.Ended) {
                            activeCallId = null
                        }
                    }
                }
            }
        }
        // 1. Live Neighbor Count + Mesh Service Enabled State
        meshStatusJob =
            scope.launch {
                combine(meshController.neighborCount, settingsStore.meshEnabled) { count, enabled ->
                    count to enabled
                }.collect { (count, enabled) ->
                    if (isDestroyed) return@collect
                    debugLog("[MESH->KT] neighborCount=$count meshEnabled=$enabled")
                    val statusText =
                        when {
                            !enabled -> "الخدمة متوقفة — اضغط لإعادة التشغيل"
                            count > 0 -> "متصل بـ $count أجهزة قريبة"
                            else -> "البحث عن أجهزة قريبة..."
                        }
                    val reportedCount = if (enabled) count else 0
                    evaluateJs(
                        "if (window.KnitBridge) window.KnitBridge.onMeshStateChanged($reportedCount, '${escapeJs(statusText)}', $enabled);",
                    )
                }
            }

        // 2. Live Typing Indicators from Peers
        typingWatchJob =
            scope.launch {
                meshController.typing.collect { typingMap ->
                    if (isDestroyed) return@collect
                    val typingList = typingMap.filterValues { it.isNotEmpty() }.keys.toList()
                    activeTypingConvs = typingList.toSet()
                    _nativeChatState.value?.let { cur ->
                        val nextTyping = cur.header.conversationId in activeTypingConvs
                        if (cur.header.isTyping != nextTyping) {
                            _nativeChatState.value = cur.copy(header = cur.header.copy(isTyping = nextTyping))
                        }
                    }
                    val jsonArr = sanitizeJsonForJs(json.encodeToString(typingList))
                    evaluateJs("if (window.KnitBridge && window.KnitBridge.onTypingChanged) window.KnitBridge.onTypingChanged($jsonArr);")
                }
            }

        // 2b. Live Incoming File Transfer Progress
        arrivalsWatchJob =
            scope.launch {
                meshController.arrivals.collect { arrivingMap ->
                    if (isDestroyed) return@collect
                    for ((hashKey, arr) in arrivingMap) {
                        val pct = arr.fraction?.let { (it * 100f).toInt().coerceIn(0, 100) } ?: 0
                        val total = arr.total ?: 0L
                        evaluateJs(
                            "if (window.KnitBridge && window.KnitBridge.onTransferProgress) " +
                                "window.KnitBridge.onTransferProgress('${escapeJs(hashKey)}', $pct, ${arr.bytes}, $total);",
                        )
                    }
                }
            }

        // 3. Live Peer Directory + Discovered Neighbors + Groups + Presence
        peerDirectoryJob =
            scope.launch {
                combine(
                    peerRepository.observeDirectory(),
                    meshController.neighbors,
                    groupRepository.observeGroups(),
                    settingsStore.blockedNodeIds,
                ) { dir, neighbors, groups, blockedIds ->
                    val liveSet = neighbors.map { it.nodeId }.toSet()
                    Triple(dir, liveSet, groups.filter { !it.left } to blockedIds)
                }.collect { (dir, onlineSet, groupsAndBlocked) ->
                    if (isDestroyed) return@collect
                    try {
                        val (activeGroups, blockedIds) = groupsAndBlocked
                        val myNodeId = identity.nodeId()
                        val acceptedIds = withContext(Dispatchers.IO) { settingsStore.acceptedConversations.first() }
                        val verifiedIds = dir.peers.filter { it.verified }.map { it.nodeId }.toSet()
                        val authoredConvs =
                            withContext(Dispatchers.IO) {
                                messageRepository.observeConversationsIAuthoredIn(myNodeId).first().toSet()
                            }
                        val groupSenders =
                            withContext(Dispatchers.IO) {
                                messageRepository.observeGroupSenders(blockedIds).first()
                            }

                        val uiPeers =
                            buildUiContactsList(
                                myNodeId = myNodeId,
                                dir = dir,
                                onlineNeighbors = onlineSet,
                                blockedIds = blockedIds,
                                activeGroups = activeGroups,
                                acceptedIds = acceptedIds,
                                verifiedIds = verifiedIds,
                                authoredConvs = authoredConvs,
                                groupSenders = groupSenders,
                            )
                        debugLog(
                            "[MESH->KT] peerDirectory updated: dirPeers=${dir.peers.size} " +
                                "liveNeighbors=${onlineSet.size} uiPeers=${uiPeers.size} -> firing onPeersUpdated",
                        )
                        val jsonStr = sanitizeJsonForJs(json.encodeToString(uiPeers))
                        evaluateJs("if (window.KnitBridge) window.KnitBridge.onPeersUpdated($jsonStr);")
                    } catch (e: Exception) {
                        if (e !is CancellationException) {
                            Log.e(KNIT_UI_TAG, "Error in peer directory collector", e)
                        }
                    }
                }
            }

        // 3b. Observe Live Community Moderation State (immediate UI enforcement on active Community chat)
        moderationWatchJob?.cancel()
        moderationWatchJob =
            scope.launch {
                val myNodeId = runCatching { withContext(Dispatchers.IO) { identity.nodeId() } }.getOrDefault("")
                lastObservedMyMuteExpiryMs =
                    if (myNodeId.isNotBlank()) moderationEngine.activeMuteFor(myNodeId)?.expiresAtMs else null
                moderationEngine.stateFlow.collect { snap ->
                    if (isDestroyed) return@collect
                    pushModerationUpdateToJs()
                    if (myNodeId.isNotBlank() && !devLocalPrefs.getBoolean("unlocked", false)) {
                        val currentMute = snap.mutes[myNodeId]?.takeIf { it.expiresAtMs > System.currentTimeMillis() }
                        val newExpiry = currentMute?.expiresAtMs
                        val prevExpiry = lastObservedMyMuteExpiryMs
                        if (newExpiry != prevExpiry) {
                            lastObservedMyMuteExpiryMs = newExpiry
                            if (newExpiry != null) {
                                val hrs = currentMute.durationHours
                                pushSystemNotificationToJs(
                                    SystemNotificationPayload(
                                        id = "mod_mute_${currentMute.effectiveIssuedAtMs()}",
                                        dedupKey = "mod_mute_${currentMute.expiresAtMs}",
                                        category = "moderation",
                                        titleAr = "تم تقييد كتابتك في المجتمع",
                                        titleEn = "Community messaging restricted",
                                        bodyAr = "تم تقييد إرسال الرسائل في غرفة المجتمع لمدة $hrs ساعات.",
                                        bodyEn = "You have been muted in Community for $hrs hours.",
                                        timestampMs = System.currentTimeMillis(),
                                        persistent = true,
                                        dismissible = false,
                                    ),
                                )
                            } else if (prevExpiry != null) {
                                pushSystemNotificationToJs(
                                    SystemNotificationPayload(
                                        id = "mod_unmute_${System.currentTimeMillis()}",
                                        dedupKey = "mod_unmute_$prevExpiry",
                                        category = "info",
                                        titleAr = "تم رفع التقييد في المجتمع",
                                        titleEn = "Community restriction lifted",
                                        bodyAr = "يمكنك الآن إرسال الرسائل في غرفة المجتمع مجدداً.",
                                        bodyEn = "You can now send messages in Community again.",
                                        timestampMs = System.currentTimeMillis(),
                                        persistent = false,
                                        dismissible = true,
                                    ),
                                )
                            }
                        }
                    }
                }
            }

        // 4. Observe Active Conversations (DB + Groups + Accepted DMs) & Attach Real-Time Message + Reaction + Blob Collectors
        conversationsWatchJob =
            scope.launch {
                combine(
                    messageRepository.observeConversations(),
                    groupRepository.observeGroups(),
                    settingsStore.acceptedConversations,
                ) { convList, groups, accepted ->
                    (convList + groups.filter { !it.left }.map { it.groupId } + accepted + Conversations.NEARBY).toSet()
                }.collect { allConvs ->
                    if (isDestroyed) return@collect
                    for (convId in allConvs) {
                        if (convId.isNotBlank() && !conversationMessageJobs.containsKey(convId)) {
                            attachConversationCollector(convId)
                        }
                    }
                }
            }
    }

    private fun attachConversationCollector(convId: String) {
        if (convId.isBlank() || conversationMessageJobs.containsKey(convId)) return
        debugLog("Attaching conversation message collector for convId=$convId")
        val job =
            scope.launch(start = CoroutineStart.LAZY) {
                val myNodeId = identity.nodeId()
              var isFirstEmission = true
              combine(
                    messageRepository.observeNewestMessages(convId, 60),
                    reactionRepository.observeReactionsIn(convId),
                ) { messages, reactions ->
                    // CONFIRMED FIX — DO NOT REVERT: Live collector uses local arrival time + monotonic effectiveTs so skewed remote clocks never reorder messages.
                    messages.sortedWith(compareBy<MessageEntity> { if (it.senderId == myNodeId) it.sentAt else (it.arrivedAt ?: it.sentAt) }.thenBy { it.sentAt }.thenBy { it.id }) to reactions.groupBy { it.messageId }
                }.flatMapLatest { (messages, reactionsByMsg) ->
                    val hashes = messages.mapNotNull { it.attachmentHash }.toSet()
                    blobs.observeSizes(hashes).map { blobSizes ->
                        Triple(messages, reactionsByMsg, blobSizes)
                    }
                }.collect { (messages, reactionsByMsg, _) ->
                    if (isDestroyed) return@collect
                    val dir = withContext(Dispatchers.IO) { peerRepository.observeDirectory().first() }; val sortedMessages = messages; val effectiveTsById = HashMap<String, Long>(sortedMessages.size); var lastAssignedTs = 0L; for (sm in sortedMessages) { var t = if (sm.senderId == myNodeId) sm.sentAt else (sm.arrivedAt ?: sm.sentAt); val replyTs = sm.replyToId?.let { effectiveTsById[it] }; if (replyTs != null && t <= replyTs) t = replyTs + 1L; if (t <= lastAssignedTs) t = lastAssignedTs + 1L; effectiveTsById[sm.id] = t; lastAssignedTs = t }; val maxReadIdx = sortedMessages.indexOfLast { m -> m.senderId == myNodeId && reactionsByMsg[m.id]?.any { r -> r.emoji == "\u2063READ\u2063" && r.reactorNodeId != myNodeId } == true }; val maxReadSentAt = messages.filter { m -> m.senderId == myNodeId && reactionsByMsg[m.id]?.any { r -> r.emoji == "\u2063READ\u2063" && r.reactorNodeId != myNodeId } == true }.maxOfOrNull { it.sentAt } ?: -1L
                    if (applyModerationPass(sortedMessages, myNodeId, dir)) {
                        pushModerationUpdateToJs()
                    }
                    for ((idx, m) in sortedMessages.withIndex()) {
                        val rawReacts = reactionsByMsg[m.id]?.filter { !it.emoji.isNullOrBlank() && it.emoji != "\u2063READ\u2063" }.orEmpty()
                        val rList = rawReacts.mapNotNull { it.emoji }
                        val rEntries = rawReacts.map { r ->
                            val isMine = r.reactorNodeId == myNodeId
                            UiReaction(emoji = r.emoji!!, userId = if (isMine) "me" else r.reactorNodeId, isMine = isMine)
                        }
                        val rKey = canonicalReactionsKey(rEntries)
                        val prev = knownMessageStates[m.id]
                        val uiMsg = m.toUiMessageOrNull(myNodeId, dir, blobs, rList, reactionEntries = rEntries, isReadByPeer = (m.senderId == myNodeId && (idx <= maxReadIdx || m.sentAt <= maxReadSentAt)), effectiveTs = effectiveTsById[m.id]) ?: continue
                        val hasBlobDataNow = (uiMsg.data != null)
                        val messageFieldsChanged = (
                            prev == null ||
                            prev.pending != uiMsg.pending ||
                            prev.delivered != uiMsg.delivered || prev.read != uiMsg.read ||
                            prev.failed != uiMsg.failed ||
                            prev.blobAvailable != uiMsg.blobAvailable ||
                            prev.hasBlobData != hasBlobDataNow
                        )
                        val reactionsChanged = (prev != null && prev.reactionsKey != rKey)
                        if (messageFieldsChanged || reactionsChanged) {
                            knownMessageStates[m.id] =
                                MessageDeliverySnapshot(
                                    pending = uiMsg.pending,
                                    delivered = uiMsg.delivered, read = uiMsg.read,
                                    failed = uiMsg.failed,
                                    blobAvailable = uiMsg.blobAvailable,
                                    hasBlobData = hasBlobDataNow,
                                    reactionsKey = rKey,
                                )
                            if (!isFirstEmission) {
                                if (!messageFieldsChanged && reactionsChanged) {
                                    updateNativeChatReactions(convId, m.id, rEntries)
                                    debugLog("[DB->KT] onMessageReactionsUpdated conv=$convId msgId=${m.id} count=${rEntries.size}")
                                    val entriesJson = sanitizeJsonForJs(json.encodeToString(rEntries))
                                    evaluateJs(
                                        "if (window.KnitBridge && window.KnitBridge.onMessageReactionsUpdated) " +
                                            "window.KnitBridge.onMessageReactionsUpdated('${escapeJs(convId)}', '${escapeJs(m.id)}', $entriesJson);",
                                    )
                                } else {
                                    debugLog(
                                        "[DB->KT] onMessageReceived conv=$convId msgId=${m.id} " +
                                            "pending=${uiMsg.pending} delivered=${uiMsg.delivered} blob=${uiMsg.blobAvailable}",
                                    )
                                    upsertNativeChatMessage(convId, uiMsg)
                                    val msgJson = sanitizeJsonForJs(json.encodeToString(uiMsg))
                                    evaluateJs("if (window.KnitBridge) window.KnitBridge.onMessageReceived('${escapeJs(convId)}', $msgJson);")
                                }
                            }
                        }
                        
                    }
                isFirstEmission = false
                }
            }
        if (conversationMessageJobs.putIfAbsent(convId, job) == null) {
            job.start()
        } else {
            job.cancel()
        }
    }

    private suspend fun MessageEntity.toUiMessageOrNull(
        myNodeId: String,
        dir: PeerDirectory,
        blobs: BlobRepository,
        reactionsList: List<String> = emptyList(),
        reactionEntries: List<UiReaction> = emptyList(),
        isReadByPeer: Boolean = false,
        effectiveTs: Long? = null,
        includeMedia: Boolean = true,
    ): UiMessage? {
        if (kind != MessageEntity.KIND_NORMAL) {
            val actorName = if (senderId == myNodeId) "أنت" else dir.label(senderId).text.ifBlank { Alias.aliasFor(senderId) }
            val systemText =
                when (kind) {
                    MessageEntity.KIND_GROUP_CREATED -> "🔒 قام $actorName بإنشاء المجموعة المشفرة"
                    MessageEntity.KIND_GROUP_RENAMED -> "✏️ قام $actorName بتغيير اسم المجموعة إلى «$body»"
                    MessageEntity.KIND_GROUP_PHOTO -> "📷 قام $actorName بتحديث صورة المجموعة"
                    MessageEntity.KIND_MEMBER_LEFT -> "👋 غادر $actorName المجموعة"
                    MessageEntity.KIND_MEMBER_REJOINED -> "↩️ عاد $actorName إلى المجموعة"
                    MessageEntity.KIND_PEER_RENAMED -> {
                        val rename = PeerRename.decode(body)
                        val isEn = AppLocaleManager.getLanguage(context) == AppLocaleManager.LANG_EN
                        DevCosmeticsCodec.formatPeerRenamedNotice(rename.from, rename.to ?: actorName, isEn)
                    }
                    else -> return null
                }
            return UiMessage(
                id = id,
                senderId = if (senderId == myNodeId) "me" else senderId,
                senderName = actorName,
                ts = effectiveTs ?: sentAt,
                text = systemText,
                type = "text",
                delivered = true,
                read = true,
                failed = false,
                reactions = emptyList(),
            )
        }

        val isSentByMe = (senderId == myNodeId)
        val msgType =
            if (attachmentHash != null) {
                when {
                    attachmentMime?.startsWith("audio/") == true -> "voice"
                    attachmentMime?.startsWith("image/") == true -> "image"
                    attachmentMime?.startsWith("video/") == true -> "video"
                    else -> "file"
                }
            } else {
                "text"
            }

        val hasBlob =
            attachmentHash?.let { hash ->
                withContext(Dispatchers.IO) { blobs.exists(hash) }
            } ?: false

        val isViewOnce = (msgType == "image" && body.startsWith(VIEW_ONCE_MARKER))
        val isViewOnceConsumed = isViewOnce && viewOnceManager.isConsumed(id)
        val dataBase64 =
            if (includeMedia && !isViewOnce && (msgType == "image" || msgType == "voice") && hasBlob) {
                attachmentHash?.let { hash ->
                    val rawBlob = withContext(Dispatchers.IO) { blobs.bytes(hash) }
                    if (rawBlob != null) {
                        val decrypted =
                            if (!attachmentKey.isNullOrBlank()) {
                                val keyBytes = runCatching { Base64.decode(attachmentKey, Base64.NO_WRAP) }.getOrNull()
                                if (keyBytes != null) AttachmentCrypto.open(rawBlob, keyBytes) else null
                            } else {
                                rawBlob
                            }
                        if (decrypted != null) {
                            val mime = attachmentMime ?: if (msgType == "voice") VoiceAudio.MIME else "image/jpeg"
                            "data:$mime;base64," + Base64.encodeToString(decrypted, Base64.NO_WRAP)
                        } else {
                            null
                        }
                    } else {
                        null
                    }
                }
            } else {
                null
            }

        val isEnLang = AppLocaleManager.getLanguage(context) == AppLocaleManager.LANG_EN
        val senderLabel = if (isSentByMe) (if (isEnLang) "You" else "أنا") else dir.label(senderId).text.ifBlank { Alias.aliasFor(senderId) }

        if (DeleteForEveryoneCodec.isDeleteControl(body)) {
            val targetId = DeleteForEveryoneCodec.decodeTargetId(body)
            if (!targetId.isNullOrBlank()) {
                val target = messageRepository.find(targetId)
                if (target == null || DeleteForEveryoneCodec.canDeleteForEveryone(senderId, target.senderId)) {
                    deletedMessagesStore.markDeleted(targetId)
                }
            }
            return null
        }
        if (CommunityModerationCodec.isModControl(body)) {
            val cmd = CommunityModerationCodec.decode(body)
            if (cmd != null) {
                val senderIsDev =
                    AdminAuthorityPolicy.isAuthorizedAdmin(
                        senderNodeId = senderId,
                        localNodeId = myNodeId,
                        localDevUnlocked = devLocalPrefs.getBoolean("unlocked", false),
                        cmd = cmd,
                    )
                moderationEngine.applyCommand(
                    senderNodeId = senderId,
                    senderName = senderLabel,
                    senderIsDeveloperAuthority = senderIsDev,
                    cmd = cmd,
                    nowMs = sentAt,
                )
            }
            return null
        }
        if (conversationId == Conversations.NEARBY && moderationEngine.shouldHideCommunityMessage(senderId, sentAt)) {
            return null
        }
        if (deletedMessagesStore.isDeleted(id)) {
            return UiMessage(
                id = id,
                senderId = if (isSentByMe) "me" else senderId,
                senderName = senderLabel,
                ts = effectiveTs ?: sentAt,
                text = "",
                type = "text",
                deleted = true,
            )
        }
        val fxDecoded = DevCosmeticsCodec.decode(body)
        if (fxDecoded.cosmetics != null && senderId.isNotBlank()) {
            peerCosmeticsFromMessages[senderId] = fxDecoded.cosmetics
        }
        val colorDecoded = DevBubbleColorCodec.decode(fxDecoded.cleanText)
        val bodyWithoutColor = colorDecoded.text
        val tinyMatch = Regex("^\\u2063TINY(?::(\\d+))?\\u2063(.*)$", RegexOption.DOT_MATCHES_ALL).matchEntire(bodyWithoutColor)
        val parsedIsTiny = tinyMatch != null
        val parsedTinyScale = tinyMatch?.groupValues?.get(1)?.toIntOrNull()?.coerceIn(1, 100) ?: 80
        val cleanBody =
            when {
                tinyMatch != null -> tinyMatch.groupValues[2]
                isViewOnce -> bodyWithoutColor.removePrefix(VIEW_ONCE_MARKER)
                else -> bodyWithoutColor
            }
        return UiMessage(
            id = id,
            senderId = if (isSentByMe) "me" else senderId,
            senderName = senderLabel,
            ts = effectiveTs ?: sentAt,
            sentAt = sentAt,
            arrivedAt = arrivedAt,
            text = cleanBody,
            type = msgType,
            data = dataBase64,
            attachmentHash = attachmentHash,
            blobAvailable = hasBlob,
            fileName = attachmentName,
            fileSize = attachmentSize ?: 0L,
            duration = voiceDurationMs?.let { (it / 1000).coerceAtLeast(1) } ?: 0,
            durationMs = voiceDurationMs ?: 0,
            voicePeaks = if (msgType == "voice") app.getknit.knit.data.VoiceAudio.decodePeaks(voicePeaks)?.toList() else null,
            replyTo = replyToId,
            pending = pendingKey,
            delivered = received || isReadByPeer,
            read = isReadByPeer,
            failed = false,
            reactions = reactionsList,
            reactionEntries = reactionEntries,
            viewOnce = isViewOnce,
            viewed = isViewOnceConsumed,
            isTiny = parsedIsTiny,
            tinyScale = parsedTinyScale,
            bubbleColor = colorDecoded.bubbleColor,
            senderCosmetics = fxDecoded.cosmetics,
        )
    }

    fun destroy() {
        viewOnceManager.forceReleaseWindow()
        debugLog("KnitBridge.destroy() cancelling all collectors and stopping recorder/player")
        isDestroyed = true
        notifier?.setVisibleConversation(null)
        runCatching { voiceRecorder.cancel() }
        runCatching { voicePlayer.stop() }
        initialDataJob?.cancel()
        openConversationJob?.cancel()
        meshStatusJob?.cancel()
        peerDirectoryJob?.cancel()
        moderationWatchJob?.cancel()
        conversationsWatchJob?.cancel()
        typingWatchJob?.cancel()
        arrivalsWatchJob?.cancel()
        conversationMessageJobs.values.forEach { it.cancel() }
        conversationMessageJobs.clear()
        knownMessageStates.clear()
        peerCosmeticsFromMessages.clear()
        reactionMutexes.clear()
        avatarB64Cache.clear()
        stagedAttachments.clear()
        scope.cancel()
    }

    private fun tr(ar: String, en: String): String =
        if (AppLocaleManager.getLanguage(context) == AppLocaleManager.LANG_EN) en else ar

    private fun escapeJs(str: String): String =
        str
            .replace("\\", "\\\\")
            .replace("'", "\\'")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
            .replace("\r", "\\r")
            .replace("\u2028", "\\u2028")
            .replace("\u2029", "\\u2029")

    private fun sanitizeJsonForJs(rawJson: String): String =
        rawJson
            .replace("\u2028", "\\u2028")
            .replace("\u2029", "\\u2029")

    private fun evaluateJs(script: String) {
        if (isDestroyed) return
        mainHandler.post {
            if (!isDestroyed) {
                try {
                    webView.evaluateJavascript(script, null)
                } catch (e: Exception) {
                    Log.e(KNIT_UI_TAG, "evaluateJavascript failed (len=${script.length})", e)
                }
            }
        }
    }

    private companion object {
        const val KNIT_UI_TAG = "KNITUI"
        const val MAX_ATTACHMENT_BYTES = 8L * 1024L * 1024L
        const val THUMB_MAX_DIM = 160
        const val THUMB_JPEG_QUALITY = 65
        const val AVATAR_DECODE_MAX_DIM = 512
        const val MIN_VOICE_RECORD_MS = 500L
    }
}
