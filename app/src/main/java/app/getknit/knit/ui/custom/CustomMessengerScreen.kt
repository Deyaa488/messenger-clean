package app.getknit.knit.ui.custom

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.net.Uri
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.getknit.knit.BuildConfig
import app.getknit.knit.call.CallManager
import app.getknit.knit.data.AttachmentStore
import app.getknit.knit.data.AvatarStore
import app.getknit.knit.data.BlobRepository
import app.getknit.knit.data.GallerySaver
import app.getknit.knit.data.GroupRepository
import app.getknit.knit.data.LocalMessageDelete
import app.getknit.knit.data.MessageRepository
import app.getknit.knit.data.PeerRepository
import app.getknit.knit.data.ReactionRepository
import app.getknit.knit.data.settings.AppUiPrefsStore
import app.getknit.knit.data.settings.SettingsStore
import app.getknit.knit.ui.mediaeditor.MediaEditorInput
import app.getknit.knit.ui.mediaeditor.MediaEditorScreen
import app.getknit.knit.ui.home.HomeScreen
import app.getknit.knit.ui.chat.NativeChatHost
import app.getknit.knit.di.CALLS_WIRED
import app.getknit.knit.ui.theme.AppLocaleManager
import app.getknit.knit.ui.theme.StartupThemeSync
import app.getknit.knit.ui.theme.ThemeMode
import app.getknit.knit.identity.Identity
import app.getknit.knit.mesh.MeshController
import app.getknit.knit.mesh.MeshService
import app.getknit.knit.mesh.MeshStartGate
import app.getknit.knit.notifications.Notifier
import app.getknit.knit.update.P2pUpdateEngine
import app.getknit.knit.ui.camera.PhotoCapture
import app.getknit.knit.ui.hasRadioPermissions
import app.getknit.knit.ui.requiredRadioPermissions
import app.getknit.knit.ui.share.ShareInbox
import app.getknit.knit.ui.shouldStartMeshFromUi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.koin.compose.getKoin
import org.koin.compose.koinInject

private const val KNIT_UI_TAG = "KNITUI"

private fun logUi(message: String) {
    if (BuildConfig.DEBUG) {
        Log.d(KNIT_UI_TAG, message)
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun CustomMessengerScreen(
    initialConversationId: String? = null,
    openConversationId: String? = null,
    onConsumedOpenConversation: () -> Unit = {},
    openDevMenu: Boolean = false,
    onConsumedOpenDevMenu: () -> Unit = {},
    onNavigateRoute: (screen: String, param: String?) -> Unit = { _, _ -> },
    onBackFromChat: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val koin = getKoin()

    val identity = koinInject<Identity>()
    val messageRepository = koinInject<MessageRepository>()
    val peerRepository = koinInject<PeerRepository>()
    val groupRepository = koinInject<GroupRepository>()
    val reactionRepository = koinInject<ReactionRepository>()
    val meshController = koinInject<MeshController>()
    val attachmentStore = koinInject<AttachmentStore>()
    val avatarStore = koinInject<AvatarStore>()
    val settingsStore = koinInject<SettingsStore>()
    val blobRepository = koinInject<BlobRepository>()
    val localDelete = koinInject<LocalMessageDelete>()
    val gallerySaver = koinInject<GallerySaver>()
    val shareInbox = koinInject<ShareInbox>()
    val startGate = koinInject<MeshStartGate>()
    val notifier = koinInject<Notifier>()
    val appScope = koinInject<CoroutineScope>()
    val callManager = remember(koin) { if (CALLS_WIRED) koin.getOrNull<CallManager>() else null }
    val p2pUpdateEngine = remember(koin) { koin.getOrNull<P2pUpdateEngine>() }

    var radioGranted by remember { mutableStateOf(BuildConfig.SEED_DEMO || hasRadioPermissions(context)) }

    val permissionLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions(),
        ) { _ ->
            radioGranted = BuildConfig.SEED_DEMO || hasRadioPermissions(context)
            logUi("Radio permissions result: radioGranted=$radioGranted")
        }

    var pendingWebPermissionRequest by remember { mutableStateOf<PermissionRequest?>(null) }
    val audioPermissionLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission(),
        ) { granted ->
            logUi("Audio permission result: granted=$granted")
            val req = pendingWebPermissionRequest
            pendingWebPermissionRequest = null
            if (granted && req != null) {
                req.grant(req.resources)
            } else {
                req?.deny()
            }
        }

    LaunchedEffect(Unit) {
        if (!radioGranted) {
            logUi("Requesting requiredRadioPermissions on startup")
            permissionLauncher.launch(requiredRadioPermissions())
        }
    }

    val meshEnabledKey by settingsStore.meshEnabled.collectAsStateWithLifecycle(initialValue = null)

    LaunchedEffect(radioGranted, meshEnabledKey) {
        if (radioGranted && shouldStartMeshFromUi(pastOnboarding = true, meshEnabled = settingsStore.meshEnabled.first())) {
            logUi("Starting MeshService from CustomMessengerScreen")
            startGate.record(MeshService.start(context))
        }
    }

    var fileUploadCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }

    val fileChooserLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.StartActivityForResult(),
        ) { result ->
            val uriList = mutableListOf<Uri>()
            result.data?.data?.let { uriList.add(it) }
            result.data?.clipData?.let { clip ->
                for (i in 0 until clip.itemCount) {
                    uriList.add(clip.getItemAt(i).uri)
                }
            }
            fileUploadCallback?.onReceiveValue(if (uriList.isNotEmpty()) uriList.toTypedArray() else null)
            fileUploadCallback = null
        }

    val hostActivity = AppLocaleManager.findComponentActivity(context)
    val canRetain = initialConversationId == null && hostActivity != null
    val retainedSession = remember(hostActivity, canRetain) { if (canRetain) CustomWebViewCache.get(hostActivity) else null }
    val wasReused = retainedSession != null

    val webView =
        remember(retainedSession) {
            if (retainedSession != null) {
                logUi("Reusing retained WebView instance (zero-lag return)")
                (retainedSession.webView.parent as? ViewGroup)?.removeView(retainedSession.webView)
                retainedSession.webView.overScrollMode = View.OVER_SCROLL_NEVER
                retainedSession.webView.isVerticalScrollBarEnabled = false
                retainedSession.webView.isHorizontalScrollBarEnabled = false
                retainedSession.webView.onResume()
                retainedSession.webView
            } else {
                logUi("Creating WebView instance (initialConversationId=$initialConversationId)")
                WebView(hostActivity ?: context).apply {
                    setBackgroundColor(StartupThemeSync.resolveSurfaceColor(context))
                    overScrollMode = View.OVER_SCROLL_NEVER
                    isVerticalScrollBarEnabled = false
                    isHorizontalScrollBarEnabled = false
                    layoutParams =
                        ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                    settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        databaseEnabled = true
                        allowFileAccess = true
                        allowContentAccess = true
                        mediaPlaybackRequiresUserGesture = false
                        setSupportMultipleWindows(false)
                        cacheMode = WebSettings.LOAD_NO_CACHE
                        // Keep mobile CSS pixel width accurate (do not force 980px desktop wide viewport)
                        useWideViewPort = false
                        loadWithOverviewMode = false
                        // Clamp system font scaling so large accessibility settings never blow up the UI
                        textZoom = clampWebViewTextZoom(textZoom)
                    }
                }
            }
        }

    val bridge =
        remember(webView, retainedSession) {
            retainedSession?.bridge ?: KnitBridge(
                context = context,
                webView = webView,
                identity = identity,
                settingsStore = settingsStore,
                messageRepository = messageRepository,
                peerRepository = peerRepository,
                groupRepository = groupRepository,
                reactionRepository = reactionRepository,
                meshController = meshController,
                attachmentStore = attachmentStore,
                avatarStore = avatarStore,
                blobs = blobRepository,
                localDelete = localDelete,
                gallerySaver = gallerySaver,
                shareInbox = shareInbox,
                callManager = callManager,
                notifier = notifier,
                p2pUpdateEngine = p2pUpdateEngine,
                initialConversationId = initialConversationId,
            ).also { createdBridge ->
                if (canRetain) {
                    CustomWebViewCache.put(hostActivity, RetainedWebSession(webView, createdBridge))
                }
            }
        }

    // Whenever a native screen (Contacts, ProfileDetails, AddContact, MessageRequests, Notification)
    // requests opening a specific conversation, hand it to KnitBridge immediately.
    LaunchedEffect(openConversationId, bridge) {
        if (!openConversationId.isNullOrBlank()) {
            logUi("LaunchedEffect handoff: openConversationFromNative($openConversationId)")
            bridge.openConversationFromNative(openConversationId)
            onConsumedOpenConversation()
        }
    }

    LaunchedEffect(openDevMenu, webView) {
        if (openDevMenu) {
            bridge.openHomeWebAction("if (typeof openModal === 'function') openModal('devMenuModal');")
            onConsumedOpenDevMenu()
        }
    }

    // Refresh data whenever returning from a native Knit screen
    DisposableEffect(lifecycleOwner, bridge) {
        val observer =
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_START) {
                    appScope.launch {
                        if (settingsStore.alertsMuted.first()) settingsStore.setAlertsMuted(false)
                        if (settingsStore.meshPausedUntil.first() != null) settingsStore.setMeshPausedUntil(null)
                        val enabled = settingsStore.meshEnabled.first()
                        if (hasRadioPermissions(context) && shouldStartMeshFromUi(pastOnboarding = true, meshEnabled = enabled)) {
                            startGate.record(MeshService.start(context))
                            meshController.heal()
                        }
                    }
                } else if (event == Lifecycle.Event.ON_RESUME) {
                    logUi("Lifecycle ON_RESUME -> healing mesh and refreshing bridge")
                    appScope.launch {
                        if (settingsStore.alertsMuted.first()) settingsStore.setAlertsMuted(false)
                        if (hasRadioPermissions(context) &&
                            shouldStartMeshFromUi(pastOnboarding = true, meshEnabled = settingsStore.meshEnabled.first())
                        ) {
                            startGate.record(MeshService.start(context))
                        }
                    }
                    meshController.heal()
                    bridge.onResumeFromKotlin()
                } else if (event == Lifecycle.Event.ON_STOP) {
                    bridge.onStopFromKotlin()
                }
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    var pendingPickerCategory by remember { mutableStateOf("file") }

    val nativeFilePickerLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.OpenDocument(),
        ) { uri: Uri? ->
            if (uri != null) {
                logUi("Native file picker selected URI: $uri")
                bridge.handleSelectedUri(uri)
            } else {
                logUi("Native file picker cancelled")
                bridge.handlePickerCancelled()
            }
        }

    val photoPickerLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.PickVisualMedia(),
        ) { uri: Uri? ->
            if (uri != null) {
                logUi("Photo picker selected URI (category=$pendingPickerCategory): $uri")
                if (pendingPickerCategory == "wallpaper") {
                    bridge.handleSelectedWallpaperUri(uri)
                } else {
                    bridge.handleSelectedUri(uri)
                }
            } else {
                logUi("Photo picker cancelled (category=$pendingPickerCategory)")
                bridge.handlePickerCancelled()
            }
        }

    val multiPhotoPickerLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.PickMultipleVisualMedia(maxItems = 5),
        ) { uris: List<Uri> ->
            if (uris.isNotEmpty()) {
                logUi("Multi photo picker selected ${uris.size} URI(s)")
                bridge.handleSelectedImageUris(uris)
            } else {
                logUi("Multi photo picker cancelled")
                bridge.handlePickerCancelled()
            }
        }

    var showInAppCamera by remember { mutableStateOf(false) }
    var activeMediaEditorInputs by remember { mutableStateOf<List<MediaEditorInput>?>(null) }
    val uiPrefs by remember(context) { AppUiPrefsStore.getInstance(context).state }.collectAsStateWithLifecycle()
    val homeState by bridge.homeState.collectAsStateWithLifecycle()
    val isHomeOverlayVisible by bridge.isHomeOverlayVisible.collectAsStateWithLifecycle()

    DisposableEffect(bridge, onNavigateRoute) {
        bridge.onOpenCamera = { showInAppCamera = true }
        bridge.onOpenNativeMediaEditor = { inputs -> activeMediaEditorInputs = inputs }
        bridge.onOpenPicker = { category ->
            pendingPickerCategory = category
            when (category) {
                "image" -> {
                    multiPhotoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                    )
                }
                "wallpaper" -> {
                    photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                    )
                }
                "video" -> {
                    photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly),
                    )
                }
                else -> {
                    nativeFilePickerLauncher.launch(arrayOf("*/*"))
                }
            }
        }
        bridge.onNavigateRoute = { screen, param ->
            logUi("Navigating to native route: screen=$screen param=$param")
            onNavigateRoute(screen, param)
        }
        bridge.onRequestAudioPermission = {
            logUi("Requesting RECORD_AUDIO runtime permission from CustomMessengerScreen")
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
        onDispose {
            bridge.onOpenCamera = null
            bridge.onOpenNativeMediaEditor = null
            bridge.onOpenPicker = null
            bridge.onNavigateRoute = null
            bridge.onRequestAudioPermission = null
        }
    }

    BackHandler {
        webView.evaluateJavascript(
            """
            (function() {
               const imgv = document.getElementById('imageViewer');
               if (imgv && imgv.classList.contains('active')) {
                   if (window.closeImageViewer) window.closeImageViewer();
                   else imgv.classList.remove('active');
                   return true;
               }
               const ctxm = document.getElementById('contextMenu');
               if (ctxm && (ctxm.classList.contains('active') || ctxm.classList.contains('open'))) {
                   if (window.hideContextMenu) window.hideContextMenu(); else ctxm.classList.remove('active', 'open');
                   return true;
               }
               var devSheet = document.getElementById('devColorSheet');
               if (devSheet && devSheet.classList.contains('active')) {
                   if (window.closeDevColorSheet) window.closeDevColorSheet();
                   else devSheet.classList.remove('active');
                   return true;
               }
               if (document.body.classList.contains('privacy-mode')) {
                   if (typeof togglePrivacy === 'function') togglePrivacy();
                   return true;
               }
               var activeModals = Array.prototype.slice.call(document.querySelectorAll('.modal-overlay.active'));
               if (activeModals.length > 0) {
                   activeModals.sort(function(a, b) {
                       var za = parseInt(window.getComputedStyle(a).zIndex, 10) || 0;
                       var zb = parseInt(window.getComputedStyle(b).zIndex, 10) || 0;
                       return za - zb;
                   });
                   var topModal = activeModals[activeModals.length - 1];
                   if (typeof closeModal === 'function' && topModal.id) closeModal(topModal.id);
                   else topModal.classList.remove('active');
                   return true;
               }
               var emojiKb = document.getElementById('emojiPicker');
               if (emojiKb && emojiKb.classList.contains('active')) {
                   if (window.closeEmojiPicker) window.closeEmojiPicker();
                   else emojiKb.classList.remove('active');
                   return true;
               }
               var chatSearch = document.getElementById('chatSearchWrap');
               if (chatSearch && chatSearch.classList.contains('active')) {
                   chatSearch.classList.remove('active');
                   var csi = document.getElementById('chatSearchInput');
                   if (csi) csi.value = '';
                   return true;
               }
               var toolsSheet = document.getElementById('composerToolsSheet');
               if (toolsSheet && !toolsSheet.hidden) {
                   toolsSheet.hidden = true;
                   var moreBtn = document.getElementById('composerMoreBtn');
                   if (moreBtn) { moreBtn.classList.remove('open'); moreBtn.setAttribute('aria-expanded', 'false'); }
                   return true;
               }
               var ep = document.querySelector('#emojiPicker.active');
               if (ep) { ep.classList.remove('active'); return true; }
               if (typeof closeChatOnMobile === 'function' && (document.body.classList.contains('chat-view-active') || (document.getElementById('chatActive') && !document.getElementById('chatActive').hidden))) {
                   closeChatOnMobile();
                   return true;
               }
                return false;
            })();
            """.trimIndent(),
        ) { handled ->
            logUi("BackHandler JS handled=$handled")
            if (handled == "true") {
                if (!isHomeOverlayVisible) {
                    webView.evaluateJavascript(
                        "(function(){ var inChat = document.body.classList.contains('chat-view-active') || (document.getElementById('chatActive') && !document.getElementById('chatActive').hidden); var anyModal = document.querySelector('.modal-overlay.active, .confirm-modal.active'); return (!inChat && !anyModal); })();",
                    ) { shouldShowHome ->
                        if (shouldShowHome == "true") {
                            bridge.showHomeOverlay()
                        }
                    }
                }
            } else {
                if (onBackFromChat != null) {
                    onBackFromChat()
                } else {
                    (hostActivity ?: AppLocaleManager.findComponentActivity(context))?.finish()
                }
            }
        }
    }

    DisposableEffect(bridge) {
        if (!wasReused) webView.addJavascriptInterface(bridge, "KnitNative")
        webView.webViewClient =
            object : WebViewClient() {
                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?,
                ): Boolean {
                    val uri = request?.url ?: return true
                    val urlStr = uri.toString()
                    if (urlStr.startsWith("file:///android_asset/") || urlStr == "about:blank") {
                        return false
                    }
                    if (uri.scheme == "https" || uri.scheme == "http") {
                        runCatching {
                            val external = android.content.Intent(android.content.Intent.ACTION_VIEW, uri).apply {
                                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            context.startActivity(external)
                        }
                    }
                    logUi("Blocked WebView navigation to non-asset URL: ${uri.scheme}")
                    return true
                }

                override fun onPageFinished(
                    view: WebView?,
                    url: String?,
                ) {
                    super.onPageFinished(view, url)
                    logUi("WebView.onPageFinished: url=$url")
                    bridge.onPageReady()
                }
            }
        webView.webChromeClient =
            object : WebChromeClient() {
                override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                    if (BuildConfig.DEBUG && consoleMessage != null) {
                        Log.d(
                            KNIT_UI_TAG,
                            "[JS Console ${consoleMessage.messageLevel()}] ${consoleMessage.message()} " +
                                "(${consoleMessage.sourceId()}:${consoleMessage.lineNumber()})",
                        )
                    }
                    return super.onConsoleMessage(consoleMessage)
                }

                override fun onShowFileChooser(
                    wv: WebView?,
                    filePathCallback: ValueCallback<Array<Uri>>?,
                    fileChooserParams: FileChooserParams?,
                ): Boolean {
                    fileUploadCallback?.onReceiveValue(null)
                    fileUploadCallback = filePathCallback
                    val intent =
                        fileChooserParams?.createIntent() ?: android.content.Intent(android.content.Intent.ACTION_GET_CONTENT).apply {
                            type = "*/*"
                            addCategory(android.content.Intent.CATEGORY_OPENABLE)
                        }
                    fileChooserLauncher.launch(intent)
                    return true
                }

                override fun onPermissionRequest(request: PermissionRequest?) {
                    if (request == null) return
                    val originStr = request.origin?.toString().orEmpty()
                    val isLocalOrigin = originStr.isEmpty() || originStr == "null" || originStr.startsWith("file://")
                    if (!isLocalOrigin) {
                        request.deny()
                        return
                    }
                    val allowed = request.resources.filter { it == PermissionRequest.RESOURCE_AUDIO_CAPTURE }.toTypedArray()
                    if (allowed.isEmpty()) {
                        request.deny()
                        return
                    }
                    if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                        pendingWebPermissionRequest = request
                        audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    } else {
                        request.grant(allowed)
                    }
                }
            }

        if (!wasReused || !bridge.isContentLoaded) {
            val initialLang = AppLocaleManager.getLanguage(context)
            val entryUrl = "file:///android_asset/web/index.html?lang=$initialLang"
            if (wasReused) {
                logUi("Retained WebView had not finished booting (isContentLoaded=false) — recovering with reload of $entryUrl")
                webView.onResume()
                webView.stopLoading()
            } else {
                logUi("Loading $entryUrl")
            }
            webView.loadUrl(entryUrl)
        } else {
            logUi("Skipping WebView reload on retained session return")
            bridge.onResumeFromKotlin()
        }

        onDispose {
            if (canRetain && hostActivity != null && !hostActivity.isFinishing && !hostActivity.isDestroyed) {
                logUi("Detaching retained WebView without destroying (preserving instant Back return)")
                (webView.parent as? ViewGroup)?.removeView(webView)
                webView.onPause()
            } else {
                logUi("Disposing CustomMessengerScreen WebView and KnitBridge")
                bridge.destroy()
                webView.removeJavascriptInterface("KnitNative")
                (webView.parent as? ViewGroup)?.removeView(webView)
                webView.stopLoading()
                webView.destroy()
            }
        }
    }
    val themeMode = settingsStore.themeMode.collectAsStateWithLifecycle(initialValue = ThemeMode.System).value
    val liquidGlass = settingsStore.liquidGlass.collectAsStateWithLifecycle(initialValue = false).value
    val amoledMode by bridge.amoledMode.collectAsStateWithLifecycle()
    val isNativeChatVisible by bridge.isNativeChatVisible.collectAsStateWithLifecycle()
    val nativeChatState by bridge.nativeChatState.collectAsStateWithLifecycle()
    val nativeForwardTargets by bridge.nativeForwardTargets.collectAsStateWithLifecycle()
    val nativeVoicePlayback by bridge.nativeVoicePlayback.collectAsStateWithLifecycle()
    val nativeVoiceRecorder by bridge.nativeVoiceRecorder.collectAsStateWithLifecycle()
    val nativePendingAttachment by bridge.nativePendingAttachment.collectAsStateWithLifecycle()
    val nativeViewOnceViewer by bridge.nativeViewOnceViewer.collectAsStateWithLifecycle()
    val isCallOverlayActive by bridge.isCallOverlayActive.collectAsStateWithLifecycle()
    var privacyShieldActive by remember { mutableStateOf(false) }
    LaunchedEffect(bridge, liquidGlass) {
        bridge.pushLiquidGlassState(liquidGlass)
    }
    val systemDark = isSystemInDarkTheme()
    val isDark =
        when (themeMode) {
            ThemeMode.Dark -> true
            ThemeMode.Light -> false
            ThemeMode.System -> systemDark
        }
    val isAmoledActive = isDark && amoledMode
    SideEffect {
        (hostActivity ?: AppLocaleManager.findComponentActivity(context))?.window?.let { win ->
            val barColor =
                when {
                    isAmoledActive -> android.graphics.Color.BLACK
                    isDark -> android.graphics.Color.parseColor("#0F172A")
                    else -> android.graphics.Color.WHITE
                }
            @Suppress("DEPRECATION")
            win.statusBarColor = barColor
            @Suppress("DEPRECATION")
            win.navigationBarColor = barColor
            androidx.core.view.WindowCompat.getInsetsController(win, win.decorView).apply {
                isAppearanceLightStatusBars = !isDark
                isAppearanceLightNavigationBars = !isDark
            }
        }
    }
    BackHandler(enabled = showInAppCamera) {
        showInAppCamera = false
        bridge.handlePickerCancelled()
    }
    val rootBgColor =
        when {
            isAmoledActive -> androidx.compose.ui.graphics.Color.Black
            isDark -> androidx.compose.ui.graphics.Color(0xFF0F172A)
            else -> androidx.compose.ui.graphics.Color.White
        }
    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            factory = { webView },
            modifier = Modifier.fillMaxSize().background(rootBgColor).systemBarsPadding().imePadding(),
        )
        if (isHomeOverlayVisible && !isCallOverlayActive && !showInAppCamera && activeMediaEditorInputs == null) {
            HomeScreen(
                state = homeState,
                isDark = isDark,
                isAmoled = isAmoledActive,
                isLiquidGlass = uiPrefs.liquidGlass,
                isEnglish = uiPrefs.language == AppLocaleManager.LANG_EN,
                onOpenConversation = { convId -> bridge.openConversationFromHome(convId) },
                onOpenProfile = { bridge.navigateToNativeScreen("profile", "") },
                onOpenSystemNotifications = { bridge.openHomeWebAction("if (typeof window.openSystemNotifModalFromNative === 'function') window.openSystemNotifModalFromNative();") },
                onOpenQrAddContact = { bridge.navigateToNativeScreen("addContact", "") },
                onOpenNewChat = { bridge.openHomeWebAction("if (typeof window.openNewChatModalFromNative === 'function') window.openNewChatModalFromNative();") },
                onOpenSettings = { onNavigateRoute("appSettings", null) },
                onStartMesh = { bridge.startMeshFromHome() },
                onOpenRequests = { bridge.navigateToNativeScreen("messageRequests", "") },
                onOpenConnectedPeer = { peerId -> bridge.openConversationFromHome(peerId) },
                onTogglePin = { id, pinned -> bridge.togglePinFromHome(id, pinned) },
                onToggleMute = { id, muted -> bridge.toggleMuteFromHome(id, muted) },
                onToggleArchive = { id, archived -> bridge.toggleArchiveFromHome(id, archived) },
                onMarkRead = { id -> bridge.markReadFromHome(id) },
                onClearMessages = { id -> bridge.clearMessagesFromHome(id) },
                onOpenConversationDetails = { id, isGroup -> bridge.openConversationDetailsFromHome(id, isGroup) },
                onDeleteConversation = { id -> bridge.deleteConversationFromHome(id) },
            )
        }
        val activeChat = nativeChatState
        if (isNativeChatVisible && activeChat != null && !isHomeOverlayVisible && !isCallOverlayActive && !showInAppCamera && activeMediaEditorInputs == null) {
            val themedChat =
                activeChat.copy(
                    isDark = isDark,
                    isAmoled = isAmoledActive,
                    isLiquidGlass = uiPrefs.liquidGlass,
                    isEnglish = uiPrefs.language == AppLocaleManager.LANG_EN,
                    activeVoicePlayback = nativeVoicePlayback,
                )
            val convId = themedChat.header.conversationId
            NativeChatHost(
                state = themedChat,
                forwardTargets = nativeForwardTargets,
                activeVoicePlayback = nativeVoicePlayback,
                voiceRecorderState = nativeVoiceRecorder,
                pendingAttachment = nativePendingAttachment,
                viewOnceViewer = nativeViewOnceViewer,
                devUnlocked = bridge.isDevUnlocked(),
                privacyShieldActive = privacyShieldActive,
                onRevealPrivacyShield = { privacyShieldActive = false },
                onBack = {
                    if (onBackFromChat != null) {
                        onBackFromChat()
                    } else {
                        bridge.showHomeOverlay()
                    }
                },
                onOpenPeerProfile = {
                    bridge.openConversationDetailsFromHome(convId, themedChat.header.isGroup)
                },
                onStartCall = {
                    if (themedChat.header.canCall && themedChat.header.peerId.isNotBlank()) {
                        bridge.startVoiceCall(themedChat.header.peerId)
                    }
                },
                onOpenChatMoreMenu = {
                    bridge.openConversationDetailsFromHome(convId, themedChat.header.isGroup)
                },
                onLoadOlderMessages = {
                    val oldest = themedChat.messages.firstOrNull()
                    if (oldest != null) {
                        bridge.loadOlderMessages(convId, oldest.sentAtMs, oldest.id, 60)
                    }
                },
                onSendText = { text, replyToId, isTiny, tinyScale, devBubbleColor ->
                    bridge.sendNativeChatText(convId, text, replyToId, isTiny, tinyScale, devBubbleColor)
                },
                onSendTypingIndicator = { bridge.sendTypingIndicator(convId) },
                onSendPendingAttachment = { caption, replyToId ->
                    bridge.sendNativePendingAttachment(convId, caption, replyToId)
                },
                onTogglePendingViewOnce = { bridge.toggleNativePendingAttachmentViewOnce() },
                onCancelPendingAttachment = { bridge.clearNativePendingAttachment() },
                onPickCamera = { bridge.openInAppCamera() },
                onPickPhoto = { bridge.openFilePicker("image") },
                onPickFile = { bridge.openFilePicker("file") },
                onStartVoiceRecord = { bridge.startNativeVoiceRecord() },
                onPauseResumeVoiceRecord = { bridge.pauseResumeNativeVoiceRecord() },
                onStopVoiceRecordToPreview = { bridge.stopNativeVoiceToPreview() },
                onCancelVoiceRecord = { bridge.cancelNativeVoiceRecord() },
                onSendVoiceRecord = { bridge.sendNativeVoiceRecord() },
                onToggleVoicePreviewPlay = { bridge.toggleNativeVoicePreviewPlay() },
                onSeekVoicePreview = { bridge.seekNativeVoicePreview(it) },
                onDeleteVoicePreview = { bridge.cancelNativeVoiceRecord() },
                onSendVoicePreview = { bridge.sendNativeVoicePreview() },
                onPlayPauseVoiceMessage = { msg ->
                    if (nativeVoicePlayback?.messageId == msg.id && nativeVoicePlayback?.isPlaying == true) {
                        bridge.pauseVoice()
                    } else {
                        bridge.playVoiceMessage(msg.id)
                    }
                },
                onSeekVoiceMessage = { msgId, posMs -> bridge.seekVoice(msgId, posMs) },
                onToggleReaction = { msgId, emoji -> bridge.toggleReaction(msgId, emoji) },
                onTogglePinMessage = { msgId, pin -> bridge.togglePinCommunityMessage(convId, msgId, pin) },
                onForwardMessage = { msgId, targetConvId ->
                    bridge.forwardMessage(msgId, "[\"$targetConvId\"]")
                },
                onDeleteMessage = { msgId, forEveryone -> bridge.deleteMessage(msgId, forEveryone) },
                onRetryMessage = { msgId -> bridge.retryMessage(msgId) },
                onSaveOrOpenAttachment = { msgId -> bridge.saveOrOpenAttachment(msgId) },
                onOpenViewOnceImage = { msgId -> bridge.openViewOnceImage(msgId) },
                onCloseViewOnceImage = { msgId -> bridge.closeViewOnceImage(msgId) },
                onSenderHeaderClick = { senderId ->
                    if (senderId.isNotBlank() && senderId != "me") {
                        bridge.openConversationDetailsFromHome(senderId, false)
                    }
                },
            )
        }
        if (showInAppCamera) {
            PhotoCapture(
                onCaptured = { jpegBytes ->
                    showInAppCamera = false
                    bridge.handleCapturedPhotoBytes(jpegBytes)
                },
                onCancel = {
                    showInAppCamera = false
                    bridge.handlePickerCancelled()
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
        activeMediaEditorInputs?.let { editorInputs ->
            MediaEditorScreen(
                inputs = editorInputs,
                lowQualitySettingEnabled = uiPrefs.lowQualityPhotoUpload,
                isEnglish = uiPrefs.language == AppLocaleManager.LANG_EN,
                onDismiss = { remainingTokens ->
                    activeMediaEditorInputs = null
                    bridge.releaseStagedTokensList(remainingTokens)
                    bridge.handlePickerCancelled()
                },
                onRemoveToken = { removedToken ->
                    bridge.releaseStagedTokensList(listOf(removedToken))
                },
                onSendBatch = { preparedItems ->
                    activeMediaEditorInputs = null
                    bridge.sendNativeMediaEditorBatch(preparedItems)
                },
            )
        }
    }
}

/** Bounds Android WebView textZoom so oversized system font settings never break chat bubbles or composer. */
internal fun clampWebViewTextZoom(rawZoomPercent: Int): Int = rawZoomPercent.coerceIn(85, 115)


/**
 * Retains the main WebView + KnitBridge across NavHost push/pop transitions to native settings
 * screens (Relays, LoRa, Your Mesh, Diagnostics, etc.) so pressing Back returns instantaneously
 * with `#settingsModal` still open in memory — zero reload, zero lag, and clean teardown on
 * Activity destroy.
 */
private data class RetainedWebSession(
    val webView: WebView,
    val bridge: KnitBridge,
)

private object CustomWebViewCache {
    private val sessions = java.util.WeakHashMap<ComponentActivity, RetainedWebSession>()

    fun get(activity: ComponentActivity?): RetainedWebSession? =
        if (activity == null || activity.isFinishing || activity.isDestroyed) null else sessions[activity]

    fun put(
        activity: ComponentActivity?,
        session: RetainedWebSession,
    ) {
        if (activity == null || activity.isFinishing || activity.isDestroyed) return
        if (sessions[activity] != null) return
        sessions[activity] = session
        activity.lifecycle.addObserver(
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_DESTROY) {
                    destroy(activity)
                }
            },
        )
    }

    fun destroy(activity: ComponentActivity?) {
        val session = sessions.remove(activity) ?: return
        runCatching { session.bridge.destroy() }
        runCatching { session.webView.removeJavascriptInterface("KnitNative") }
        runCatching { (session.webView.parent as? ViewGroup)?.removeView(session.webView) }
        runCatching { session.webView.stopLoading() }
        runCatching { session.webView.destroy() }
    }
}
