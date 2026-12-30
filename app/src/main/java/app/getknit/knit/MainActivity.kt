package app.getknit.knit
import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import app.getknit.knit.ui.theme.AppLocaleManager
import app.getknit.knit.data.settings.AppUiPrefsStore
import app.getknit.knit.ui.theme.StartupThemeSync

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import android.view.View
import android.view.ViewTreeObserver
import android.view.contentcapture.ContentCaptureManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.core.content.IntentCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import app.getknit.knit.di.WithCallBar
import app.getknit.knit.di.demoSceneRequested
import app.getknit.knit.notifications.ConversationShortcutSync
import app.getknit.knit.ui.KnitApp
import app.getknit.knit.ui.RouteInbox
import app.getknit.knit.ui.StorageGate
import app.getknit.knit.ui.StorageUnavailableScreen
import app.getknit.knit.ui.WindowWedgePolicy
import app.getknit.knit.ui.addcontact.ContactCardInbox
import app.getknit.knit.ui.addcontact.contactLinkFrom
import app.getknit.knit.ui.relay.RelayInviteInbox
import app.getknit.knit.ui.relay.relayInviteFrom
import app.getknit.knit.ui.share.ShareInbox
import app.getknit.knit.ui.share.SharedContent
import app.getknit.knit.ui.signout.SignOut
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.core.view.WindowCompat
import app.getknit.knit.ui.theme.KnitTheme
import app.getknit.knit.ui.theme.ThemeMode
import app.getknit.knit.ui.theme.ThemePreferences
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject
import androidx.compose.ui.contentcapture.ContentCaptureManager as ComposeContentCaptureManager

class MainActivity : ComponentActivity() {
    // Single-shot holder for content arriving via the system share sheet; KnitApp/ChatScreen drain it.
    private val shareInbox: ShareInbox by inject()

    // Single-shot holder for a notification-tap deep-link route (e.g. "chat/<id>"); KnitApp drains it.
    private val routeInbox: RouteInbox by inject()

    // Single-shot holder for a contact link (a tapped getknit.app/c link, or a shared text carrying one).
    private val contactCardInbox: ContactCardInbox by inject()

    // Single-shot holder for a relay invite (a tapped getknit.app/r link, or a shared text carrying one).
    private val relayInviteInbox: RelayInviteInbox by inject()

    // The theme flags, already warmed by KnitApplication so the first composition reads a settled value.
    private val themePrefs: ThemePreferences by inject()

    // Opens the database and the identity off the main thread before KnitApp composes (ADR 2026-10.47rw).
    private val storageGate: StorageGate by inject()

    // Keeps the launcher's conversation shortcuts inside the chat list's universe (ADR 2026-10.jbsa).
    private val shortcutSync: ConversationShortcutSync by inject()

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocaleManager.wrapContext(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestHighRefreshRate()
        disableContentCapture()
        watchForUndrawnWindow()
        // A cold-start share: stage the payload before composition so KnitApp opens the picker.
        handleShareIntent(intent)
        // A cold-start notification tap: stage its deep-link route so KnitApp navigates to that thread.
        handleRouteIntent(intent)
        // A cold-start contact link: stage it so KnitApp opens the Add-contact screen.
        handleContactLinkIntent(intent)
        // A cold-start relay invite: stage it so KnitApp opens the Internet-relays screen.
        handleRelayInviteIntent(intent)
        // Debug builds honor a deep-link route extra so screenshots (demo builds) and automation agents
        // (any debug build, over the real mesh) can jump straight to a screen, e.g.
        // `adb shell am start -n app.getknit.knit/.MainActivity --es demo_route chat/nearby`. Gated to
        // debug so release never reads it. (Demo builds still swap in DemoTransport via SEED_DEMO.)
        val startRoute =
            if (BuildConfig.SEED_DEMO || BuildConfig.DEBUG) {
                intent?.getStringExtra(EXTRA_DEMO_ROUTE)
            } else {
                null
            }
        // The trailer director's scene for this launch (`--es demo_scene call-out`); a no-op seam in every build but
        // the director's, which is the only one that reads the extra.
        if (BuildConfig.DEMO_DIRECTOR) demoSceneRequested(intent?.getStringExtra(EXTRA_DEMO_SCENE))
        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(StartupThemeSync.resolveSurfaceColor(this)))
        storageGate.open()
        retryStorageOnResume()
        setContent {
            // collectAsStateWithLifecycle seeds the first composition from the StateFlow's current value,
            // and keeps the theme live when the switch is toggled in Settings without leaving the app.
            val dynamicColor by themePrefs.dynamicColor.collectAsStateWithLifecycle()
            val themeMode by themePrefs.themeMode.collectAsStateWithLifecycle()
            val isSystemDark = isSystemInDarkTheme()
            val darkTheme =
                when (themeMode) {
                    ThemeMode.Dark -> true
                    ThemeMode.Light -> false
                    ThemeMode.System -> isSystemDark
                }
            LaunchedEffect(themeMode, darkTheme) {
                StartupThemeSync.saveThemeMode(this@MainActivity, themeMode)
                val prefsStore = AppUiPrefsStore.getInstance(this@MainActivity)
                if (prefsStore.state.value.isDark != darkTheme) {
                    prefsStore.setTheme(darkTheme, isSystemMode = themeMode == ThemeMode.System)
                }
            }
            SideEffect {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !darkTheme
                    isAppearanceLightNavigationBars = !darkTheme
                }
            }
            val appLang by AppLocaleManager.languageFlow.collectAsStateWithLifecycle()
            val localizedContext = remember(appLang, isSystemDark) { AppLocaleManager.wrapContext(this@MainActivity, appLang) }
            val localizedConfig = remember(localizedContext) { localizedContext.resources.configuration }
            val layoutDirection = if (appLang == AppLocaleManager.LANG_AR) LayoutDirection.Rtl else LayoutDirection.Ltr
            val storage by storageGate.state.collectAsStateWithLifecycle()
            CompositionLocalProvider(
                LocalContext provides localizedContext,
                LocalConfiguration provides localizedConfig,
                LocalLayoutDirection provides layoutDirection,
                LocalActivityResultRegistryOwner provides this@MainActivity,
                LocalOnBackPressedDispatcherOwner provides this@MainActivity,
                LocalActivity provides this@MainActivity,
            ) {
            KnitTheme(darkTheme = darkTheme, dynamicColor = dynamicColor) {
                when (val state = storage) {
                    StorageGate.State.Ready -> {
                        // A build with calls puts a way back to a live call above every screen (experimental voice calls).
                        WithCallBar { KnitApp(startRoute = startRoute) }
                    }

                    is StorageGate.State.Unavailable -> {
                        // Start over is "Sign out here"'s wipe: the platform's Clear storage, Keystore keys included,
                        // so the next open is onboarding (where a backup can be restored) under a fresh key.
                        StorageUnavailableScreen(
                            trying = state.trying,
                            onRetry = storageGate::open,
                            onStartOver = { SignOut.here(this@MainActivity) },
                        )
                    }

                    StorageGate.State.Opening -> {
                        // Nothing to draw yet, and nothing is: see holdFirstDrawWhileOpening.
                    }
                }
            }
            }
        }
        holdFirstDrawWhileOpening()
    }

    /**
     * Keeps the first frame back while [storageGate] opens storage on its worker, so the launch looks exactly as it
     * did when `KnitApp` opened it on the main thread: the system splash (or, below API 31, the splash-coloured
     * window background) until the app's first real frame. The standard way to hold a splash — what
     * `SplashScreen.setKeepOnScreenCondition` does inside — and it cannot trip [WindowWedgePolicy], which acts on
     * a window the platform reports *not visible*; a held draw leaves the window visible. A healthy open is the
     * few hundred milliseconds the main thread used to block for; a refusal ends in the Try again screen.
     */
    private fun holdFirstDrawWhileOpening() {
        val content = findViewById<View>(android.R.id.content)
        content.viewTreeObserver.addOnPreDrawListener(
            object : ViewTreeObserver.OnPreDrawListener {
                override fun onPreDraw(): Boolean {
                    if (storageGate.state.value == StorageGate.State.Opening) return false
                    content.viewTreeObserver.removeOnPreDrawListener(this)
                    return true
                }
            },
        )
    }

    /** A refusal is worth another try every time the user comes back to the app; [StorageGate.open] is idempotent. */
    private fun retryStorageOnResume() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                if (storageGate.state.value is StorageGate.State.Unavailable) storageGate.open()
            }
        }
    }

    /**
     * Opt the whole app out of content capture (the on-device "app content" feed to Android System
     * Intelligence): an offline, end-to-end-encrypted messenger has no business streaming its screen text to
     * another process. Two switches, because the platform one only silences the events: Compose keeps its own
     * manager and still re-walks every on-screen semantics node whenever the tree changes (measured: ~2 ms per
     * frame across a 120-cell emoji grid fling, ~260 ms per fling), and only its flag stops that.
     *
     * `DEPRECATION`: compileSdk 37.1 deprecates the platform flag with no replacement that reaches minSdk 29 —
     * and the deprecated setter still works, which is the whole point. Extracted into its own function so the
     * suppression covers exactly this call and not the rest of `onCreate`.
     */
    @Suppress("DEPRECATION")
    @OptIn(ExperimentalComposeUiApi::class)
    private fun disableContentCapture() {
        getSystemService(ContentCaptureManager::class.java)?.isContentCaptureEnabled = false
        ComposeContentCaptureManager.isEnabled = false
    }

    /**
     * Recover from a window the platform never makes visible (ADR 2026-09.un9n).
     *
     * Observed on a Pixel 7 (Android 17, `CP2A.260705.006`) after a launcher tap landed ~100 ms into a
     * back-to-home teardown, which made AMS open a *second* task for this `singleTask` Activity
     * (`Add Task{#12257} to hidden list because adding Task{#12260}`). The replacement Activity then held
     * input focus and ran normally — back callbacks registered and unregistered, our own Compose popups
     * drew — while `ViewRootImpl` reported `!mAppVisible` and therefore drew the main window **not once in
     * 94 seconds**. All the user sees is `windowBackground`, so a live, fully interactive app reads as
     * frozen on a blank screen, and reopening from the launcher cannot help: `singleTask` re-resumes the
     * very same window. Nothing an app does causes this and nothing short of a new window clears it.
     *
     * So: poll only while RESUMED (the loop is cancelled at ON_PAUSE), and hand the three observations to
     * [WindowWedgePolicy], which owns the grace period, the cooldown and the per-process ceiling. The
     * ceiling and the last-recreate stamp live in the companion **on purpose** — they must outlive the
     * Activity they are protecting, or every recreate would reset its own loop guard.
     */
    private fun watchForUndrawnWindow() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                var wedgedSince = 0L
                while (true) {
                    delay(WEDGE_POLL_MS)
                    val decision =
                        WindowWedgePolicy.decide(
                            resumed = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED),
                            focused = hasWindowFocus(),
                            windowVisible = window.decorView.windowVisibility == View.VISIBLE,
                            recreatable = !isFinishing && !isChangingConfigurations,
                            now = SystemClock.elapsedRealtime(),
                            wedgedSince = wedgedSince,
                            lastRecreateAt = lastWedgeRecreateAt,
                            recreates = wedgeRecreates,
                            graceMs = WEDGE_GRACE_MS,
                            cooldownMs = WEDGE_COOLDOWN_MS,
                            maxRecreates = MAX_WEDGE_RECREATES,
                        )
                    wedgedSince = decision.nextWedgedSince
                    if (decision.action != WindowWedgePolicy.Action.Recreate) continue
                    lastWedgeRecreateAt = SystemClock.elapsedRealtime()
                    wedgeRecreates++
                    Log.e(TAG, "window resumed+focused but not visible for ${WEDGE_GRACE_MS}ms — recreating (#$wedgeRecreates)")
                    recreate()
                    return@repeatOnLifecycle
                }
            }
        }
    }

    // Leaving the app is when the launcher can show its long-press menu again, so every removal made in here — a
    // deleted chat, a block, a left group — reaches the conversation shortcuts now. A rotation is not leaving.
    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) shortcutSync.requestPass()
    }

    // Share into an already-running instance (launchMode=singleTask). Re-stage into the inbox; KnitApp
    // observes it and routes to the share-target picker.
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleShareIntent(intent)
        // A notification tap on an already-running instance: stage the deep-link route; KnitApp navigates.
        handleRouteIntent(intent)
        handleContactLinkIntent(intent)
        handleRelayInviteIntent(intent)
    }

    /** Stage a contact link (a VIEW of a card link, or a SEND whose text carries one) into the [ContactCardInbox]. */
    private fun handleContactLinkIntent(intent: Intent?) {
        val link = contactLinkFrom(intent?.action, intent?.dataString, intent?.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString())
        if (link != null) contactCardInbox.offer(link)
    }

    /** Stage a relay invite (a VIEW of an invite link, or a SEND whose text carries one) into the [RelayInviteInbox]. */
    private fun handleRelayInviteIntent(intent: Intent?) {
        val link = relayInviteFrom(intent?.action, intent?.dataString, intent?.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString())
        if (link != null) relayInviteInbox.offer(link)
    }

    /** Request highest supported display refresh rate (e.g. 120Hz) so OEMs do not throttle WebView/IME to 60Hz. */
    private fun requestHighRefreshRate() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        runCatching {
            val currentDisplay = display ?: return
            val currentMode = currentDisplay.mode
            val bestMode =
                currentDisplay.supportedModes
                    .filter { it.physicalWidth == currentMode.physicalWidth && it.physicalHeight == currentMode.physicalHeight }
                    .maxByOrNull { it.refreshRate }
                    ?: return
            if (bestMode.modeId != currentMode.modeId && bestMode.refreshRate > currentMode.refreshRate) {
                window.attributes = window.attributes.apply { preferredDisplayModeId = bestMode.modeId }
            }
        }
    }

    /** Stage a notification deep-link route ([EXTRA_ROUTE], e.g. "chat/<id>") into the [RouteInbox]. */
    private fun handleRouteIntent(intent: Intent?) {
        val raw = intent?.getStringExtra(EXTRA_ROUTE)?.trim() ?: return
        if (isAllowedNotificationRoute(raw)) {
            routeInbox.offer(raw)
        } else {
            Log.w(TAG, "Blocked disallowed EXTRA_ROUTE from external intent")
        }
    }

    private fun isAllowedNotificationRoute(route: String): Boolean =
        route == "requests" || (route.startsWith("chat/") && route.length > 5 && !route.contains(".."))

    /** Parse an ACTION_SEND or ACTION_SEND_MULTIPLE intent into the [ShareInbox]. Other intents are ignored. */
    private fun handleShareIntent(intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_SEND && action != Intent.ACTION_SEND_MULTIPLE) return
        val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
        if (action == Intent.ACTION_SEND &&
            (contactLinkFrom(action, null, text) != null || relayInviteFrom(action, null, text) != null)
        ) {
            return
        }
        val collectedUris = LinkedHashSet<String>()
        if (action == Intent.ACTION_SEND_MULTIPLE) {
            IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                ?.mapNotNull { it?.toString() }
                ?.forEach { collectedUris.add(it) }
        } else {
            IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                ?.toString()
                ?.let { collectedUris.add(it) }
        }
        if (collectedUris.isEmpty()) {
            intent.clipData?.let { clip ->
                for (i in 0 until clip.itemCount) {
                    clip.getItemAt(i)?.uri?.toString()?.let { collectedUris.add(it) }
                }
            }
        }
        val uriList = collectedUris.toList().take(5)
        val firstStream = uriList.firstOrNull()
        val resolvedType =
            intent.type?.takeIf { it.isNotBlank() && it != "*/*" }
                ?: firstStream?.let { runCatching { contentResolver.getType(Uri.parse(it)) }.getOrNull() }
                ?: intent.type
        val isImageOrVideo = resolvedType?.let { it.startsWith("image/") || it.startsWith("video/") } == true
        shareInbox.offer(
            SharedContent(
                text = text,
                imageUri = firstStream?.takeIf { isImageOrVideo },
                fileUri = firstStream?.takeIf { !isImageOrVideo },
                imageType = resolvedType?.takeIf { isImageOrVideo && firstStream != null },
                imageUris = if (isImageOrVideo) uriList else emptyList(),
            ),
        )
    }

    companion object {
        /** Deep-link route extra set by [app.getknit.knit.notifications.MessageNotifier] on a notification tap. */
        const val EXTRA_ROUTE = "app.getknit.knit.NOTIF_ROUTE"
        private const val EXTRA_DEMO_ROUTE = "demo_route"
        private const val EXTRA_DEMO_SCENE = "demo_scene"

        private const val TAG = "MainActivity"

        /** How often [watchForUndrawnWindow] samples, and for how long the wedge must hold before it acts. */
        private const val WEDGE_POLL_MS = 500L
        private const val WEDGE_GRACE_MS = 2_500L

        /**
         * Loop guards for [watchForUndrawnWindow]'s `recreate()`, **process-scoped rather than per-Activity**:
         * the thing they protect against is the replacement window wedging too, so an Activity field would
         * reset the guard on the very recreate it is supposed to be counting. A wedge that outlives three
         * attempts is not one we can clear, and flickering at the user forever is worse than a blank screen.
         */
        @Volatile private var lastWedgeRecreateAt = 0L

        @Volatile private var wedgeRecreates = 0
        private const val WEDGE_COOLDOWN_MS = 60_000L
        private const val MAX_WEDGE_RECREATES = 3
    }
}
