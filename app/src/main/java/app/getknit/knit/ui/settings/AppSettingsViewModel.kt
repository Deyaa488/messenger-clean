package app.getknit.knit.ui.settings

import android.os.SystemClock
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.getknit.knit.data.AdminAuthorityPolicy
import app.getknit.knit.data.settings.AppUiPrefs
import app.getknit.knit.data.settings.AppUiPrefsStore
import app.getknit.knit.data.settings.SettingsStore
import app.getknit.knit.ui.theme.AppLocaleManager
import app.getknit.knit.ui.theme.ThemeMode
import app.getknit.knit.update.P2pUpdateEngine
import app.getknit.knit.update.P2pUpdateState
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Immutable
data class AppSettingsUiState(
    val prefs: AppUiPrefs = AppUiPrefs(),
    val themeMode: ThemeMode = ThemeMode.System,
    val autoDownloadUpdates: Boolean = true,
    val p2pUpdateState: P2pUpdateState = P2pUpdateState(),
) {
    val isDark: Boolean get() = prefs.isDark
    val isAmoledActive: Boolean get() = prefs.isDark && prefs.amoledMode
    val isEnglish: Boolean get() = prefs.language == AppLocaleManager.LANG_EN
}

sealed interface AppSettingsEvent {
    data object OpenDevCodeDialog : AppSettingsEvent
    data class DevCodeResult(val unlocked: Boolean) : AppSettingsEvent
}

/**
 * Unidirectional Data Flow (UDF) ViewModel for the native Compose `AppSettingsScreen`.
 *
 * Bridges [AppUiPrefsStore] (UI/chat/privacy/wallpaper/tiny/dev prefs), [SettingsStore]
 * (DataStore themeMode, liquidGlass, autoDownloadUpdates), [AppLocaleManager], and
 * [P2pUpdateEngine] into a single immutable [AppSettingsUiState].
 */
class AppSettingsViewModel(
    private val uiPrefsStore: AppUiPrefsStore,
    private val settingsStore: SettingsStore,
    private val p2pUpdateEngine: P2pUpdateEngine? = null,
    private val clockMs: () -> Long = { SystemClock.elapsedRealtime() },
) : ViewModel() {
    private val _events = MutableSharedFlow<AppSettingsEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<AppSettingsEvent> = _events.asSharedFlow()

    private val darkTapTimestamps = ArrayDeque<Long>()

    private val p2pStateFlow = p2pUpdateEngine?.state ?: flowOf(P2pUpdateState())

    val uiState: StateFlow<AppSettingsUiState> =
        combine(
            uiPrefsStore.state,
            settingsStore.themeMode,
            settingsStore.autoDownloadUpdates,
            p2pStateFlow,
            AppLocaleManager.languageFlow,
        ) { uiPrefs, mode, autoDl, p2pState, activeLang ->
            val syncedPrefs =
                if (uiPrefs.language != activeLang) uiPrefs.copy(language = activeLang) else uiPrefs
            AppSettingsUiState(
                prefs = syncedPrefs,
                themeMode = mode,
                autoDownloadUpdates = autoDl,
                p2pUpdateState = p2pState,
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue =
                AppSettingsUiState(
                    prefs = uiPrefsStore.state.value,
                    p2pUpdateState = p2pUpdateEngine?.state?.value ?: P2pUpdateState(),
                ),
        )

    fun setSystemTheme(systemIsDark: Boolean) {
        uiPrefsStore.setTheme(systemIsDark, isSystemMode = true)
        viewModelScope.launch {
            settingsStore.setThemeMode(ThemeMode.System)
        }
    }

    fun setTheme(isDark: Boolean) {
        uiPrefsStore.setTheme(isDark)
        viewModelScope.launch {
            settingsStore.setThemeMode(if (isDark) ThemeMode.Dark else ThemeMode.Light)
        }
    }

    /**
     * Handles taps on the Dark Mode button:
     * 1. Always switches to Dark Mode.
     * 2. Tracks rapid taps (5 taps within 2.5 seconds) to trigger the hidden Developer Code dialog,
     *    matching the exact Easter egg behavior of `#darkModeBtn` in the legacy HTML settings.
     */
    fun onDarkModeButtonTapped() {
        setTheme(isDark = true)
        val now = clockMs()
        darkTapTimestamps.addLast(now)
        while (darkTapTimestamps.isNotEmpty() && now - darkTapTimestamps.first() > DEV_TAP_WINDOW_MS) {
            darkTapTimestamps.removeFirst()
        }
        if (darkTapTimestamps.size >= DEV_TAP_REQUIRED_COUNT) {
            darkTapTimestamps.clear()
            _events.tryEmit(AppSettingsEvent.OpenDevCodeDialog)
        }
    }

    fun setAmoledMode(enabled: Boolean) {
        uiPrefsStore.setAmoledMode(enabled)
    }

    fun setLiquidGlass(enabled: Boolean) {
        uiPrefsStore.setLiquidGlass(enabled)
        viewModelScope.launch {
            settingsStore.setLiquidGlass(enabled)
        }
    }

    fun setLanguage(lang: String) {
        uiPrefsStore.setLanguage(lang)
    }

    fun setPrivacyScreenEnabled(enabled: Boolean) {
        uiPrefsStore.setPrivacyScreenEnabled(enabled)
    }

    fun setPrivacyPhrase(phrase: String) {
        uiPrefsStore.setPrivacyPhrase(phrase)
    }

    fun setSwipeBack(enabled: Boolean) {
        uiPrefsStore.setSwipeBack(enabled)
    }

    fun setSound(enabled: Boolean) {
        uiPrefsStore.setSound(enabled)
    }

    fun setSendOnEnter(enabled: Boolean) {
        uiPrefsStore.setSendOnEnter(enabled)
    }

    fun setLowQualityPhotoUpload(enabled: Boolean) {
        uiPrefsStore.setLowQualityPhotoUpload(enabled)
    }

    fun setTinyScale(scale: Int) {
        uiPrefsStore.setTinyScale(scale)
    }

    fun setTinyOpacity(opacity: Int) {
        uiPrefsStore.setTinyOpacity(opacity)
    }

    fun setWallpaperPlain(mode: String) {
        uiPrefsStore.setWallpaperPlain(mode)
    }

    fun setCustomWallpaperBytes(
        mode: String,
        bytes: ByteArray,
    ): Boolean = uiPrefsStore.setCustomWallpaperBytes(mode, bytes)

    fun setAutoDownloadUpdates(enabled: Boolean) {
        viewModelScope.launch {
            settingsStore.setAutoDownloadUpdates(enabled)
        }
    }

    fun submitDeveloperSecret(secret: String): Boolean {
        val ok = AdminAuthorityPolicy.verifyDeveloperSecret(secret)
        if (ok) {
            uiPrefsStore.setDevUnlockedNativeState(true)
        }
        _events.tryEmit(AppSettingsEvent.DevCodeResult(ok))
        return ok
    }

    fun lockDeveloperMode() {
        uiPrefsStore.setDevUnlockedNativeState(false)
    }

    fun resetUiPrefsOnSignOut() {
        uiPrefsStore.resetAll()
    }

    companion object {
        const val DEV_TAP_REQUIRED_COUNT = 5
        const val DEV_TAP_WINDOW_MS = 2_500L
    }
}
