package app.getknit.knit.data.settings

import android.content.Context
import android.net.Uri
import android.util.Base64
import android.util.Log
import androidx.compose.runtime.Immutable
import app.getknit.knit.ui.theme.AppLocaleManager
import app.getknit.knit.ui.theme.StartupThemeSync
import app.getknit.knit.ui.theme.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

private const val TAG = "AppUiPrefsStore"

/**
 * Immutable snapshot of all UI, chat, privacy, appearance, wallpaper, and developer-visibility
 * preferences that were previously stored in WebView `localStorage`.
 */
@Immutable
data class AppUiPrefs(
    val theme: String = THEME_LIGHT,
    val amoledMode: Boolean = false,
    val liquidGlass: Boolean = false,
    val language: String = AppLocaleManager.LANG_AR,
    val privacyScreenEnabled: Boolean = true,
    val privacyPhrase: String = "",
    val swipeBack: Boolean = true,
    val sound: Boolean = true,
    val sendOnEnter: Boolean = true,
    val lowQualityPhotoUpload: Boolean = false,
    val tinyScale: Int = DEFAULT_TINY_SCALE,
    val tinyOpacity: Int = DEFAULT_TINY_OPACITY,
    val lightWallpaperMode: String = WALLPAPER_PLAIN,
    val lightWallpaperPath: String? = null,
    val darkWallpaperMode: String = WALLPAPER_PLAIN,
    val darkWallpaperPath: String? = null,
    val devUnlocked: Boolean = false,
    val migratedFromWebV1: Boolean = false,
) {
    val isDark: Boolean get() = theme == THEME_DARK

    companion object {
        const val THEME_LIGHT = "light"
        const val THEME_DARK = "dark"
        const val WALLPAPER_PLAIN = "plain"
        const val WALLPAPER_CUSTOM = "custom"
        const val DEFAULT_TINY_SCALE = 80
        const val DEFAULT_TINY_OPACITY = 100
        const val MIN_TINY_SCALE = 1
        const val MAX_TINY_SCALE = 100
        const val MIN_TINY_OPACITY = 0
        const val MAX_TINY_OPACITY = 100
        const val MAX_PRIVACY_PHRASE_LEN = 90
    }
}

@Serializable
data class WebSettingsMigrationPayload(
    val theme: String? = null,
    val amoledMode: Boolean? = null,
    val liquidGlass: Boolean? = null,
    val language: String? = null,
    val privacyScreenEnabled: Boolean? = null,
    val privacyPhrase: String? = null,
    val swipeBack: Boolean? = null,
    val sound: Boolean? = null,
    val sendOnEnter: Boolean? = null,
    val tinyScale: Int? = null,
    val tinyOpacity: Int? = null,
    val lightWallpaperMode: String? = null,
    val lightCustomWallpaper: String? = null,
    val darkWallpaperMode: String? = null,
    val darkCustomWallpaper: String? = null,
)

@Serializable
data class NativeSettingsWebSyncPayload(
    val theme: String,
    val amoledMode: Boolean,
    val liquidGlass: Boolean,
    val language: String,
    val privacyScreenEnabled: Boolean,
    val privacyPhrase: String,
    val swipeBack: Boolean,
    val sound: Boolean,
    val sendOnEnter: Boolean,
    val tinyScale: Int,
    val tinyOpacity: Int,
    val lightWallpaperMode: String,
    val lightWallpaperUri: String? = null,
    val darkWallpaperMode: String,
    val darkWallpaperUri: String? = null,
    val devUnlocked: Boolean,
)

/**
 * Process-wide single source of truth for native UI & chat preferences.
 *
 * - Keeps synchronous SharedPreferences backing so cold start & WebView sync never block on IO.
 * - Exposes reactive [StateFlow] for both Compose (`AppSettingsViewModel`) and `KnitBridge`.
 * - Performs idempotent one-time migration from WebView `localStorage`, converting large base64
 *   custom wallpaper DataURLs into files under `filesDir/wallpapers/`.
 * - Never trusts `devUnlocked` from JS migration payloads (strictly reads native `knit_dev_local`).
 */
class AppUiPrefsStore private constructor(
    context: Context,
) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val devLocalPrefs = appContext.getSharedPreferences(DEV_LOCAL_PREFS_NAME, Context.MODE_PRIVATE)
    private val json =
        Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

    private val _state = MutableStateFlow(readFromDisk())
    val state: StateFlow<AppUiPrefs> = _state.asStateFlow()

    private fun readFromDisk(): AppUiPrefs {
        val rawTheme =
            prefs.getString(KEY_THEME, null)
                ?: if (StartupThemeSync.isDarkPreferred(appContext)) AppUiPrefs.THEME_DARK else AppUiPrefs.THEME_LIGHT
        val normalizedTheme = if (rawTheme == AppUiPrefs.THEME_DARK) AppUiPrefs.THEME_DARK else AppUiPrefs.THEME_LIGHT
        val amoled =
            if (prefs.contains(KEY_AMOLED)) {
                prefs.getBoolean(KEY_AMOLED, false)
            } else {
                StartupThemeSync.isAmoledPreferred(appContext) || devLocalPrefs.getBoolean("amoled_true_black", false)
            }
        val lang = AppLocaleManager.normalize(prefs.getString(KEY_LANGUAGE, null) ?: AppLocaleManager.getLanguage(appContext))
        val lightPath = prefs.getString(KEY_LIGHT_WALLPAPER_PATH, null)?.takeIf { it.isNotBlank() && File(it).exists() }
        val darkPath = prefs.getString(KEY_DARK_WALLPAPER_PATH, null)?.takeIf { it.isNotBlank() && File(it).exists() }
        val lightMode =
            if (prefs.getString(KEY_LIGHT_WALLPAPER_MODE, AppUiPrefs.WALLPAPER_PLAIN) == AppUiPrefs.WALLPAPER_CUSTOM && lightPath != null) {
                AppUiPrefs.WALLPAPER_CUSTOM
            } else {
                AppUiPrefs.WALLPAPER_PLAIN
            }
        val darkMode =
            if (prefs.getString(KEY_DARK_WALLPAPER_MODE, AppUiPrefs.WALLPAPER_PLAIN) == AppUiPrefs.WALLPAPER_CUSTOM && darkPath != null) {
                AppUiPrefs.WALLPAPER_CUSTOM
            } else {
                AppUiPrefs.WALLPAPER_PLAIN
            }
        return AppUiPrefs(
            theme = normalizedTheme,
            amoledMode = amoled,
            liquidGlass = prefs.getBoolean(KEY_LIQUID_GLASS, false),
            language = lang,
            privacyScreenEnabled = prefs.getBoolean(KEY_PRIVACY_SCREEN_ENABLED, true),
            privacyPhrase = sanitizePrivacyPhrase(prefs.getString(KEY_PRIVACY_PHRASE, "").orEmpty()),
            swipeBack = prefs.getBoolean(KEY_SWIPE_BACK, true),
            sound = prefs.getBoolean(KEY_SOUND, true),
            sendOnEnter = prefs.getBoolean(KEY_SEND_ON_ENTER, true),
            lowQualityPhotoUpload = prefs.getBoolean(KEY_LOW_QUALITY_PHOTO_UPLOAD, false),
            tinyScale = clampTinyScale(prefs.getInt(KEY_TINY_SCALE, AppUiPrefs.DEFAULT_TINY_SCALE)),
            tinyOpacity = clampTinyOpacity(prefs.getInt(KEY_TINY_OPACITY, AppUiPrefs.DEFAULT_TINY_OPACITY)),
            lightWallpaperMode = lightMode,
            lightWallpaperPath = lightPath,
            darkWallpaperMode = darkMode,
            darkWallpaperPath = darkPath,
            devUnlocked = devLocalPrefs.getBoolean("unlocked", false),
            migratedFromWebV1 = prefs.getBoolean(KEY_MIGRATED_V1, false),
        )
    }

    fun isMigratedFromWeb(): Boolean = _state.value.migratedFromWebV1

    fun setTheme(
        isDark: Boolean,
        isSystemMode: Boolean = false,
    ) {
        val theme = if (isDark) AppUiPrefs.THEME_DARK else AppUiPrefs.THEME_LIGHT
        prefs.edit().putString(KEY_THEME, theme).apply()
        StartupThemeSync.saveThemeMode(
            appContext,
            when {
                isSystemMode -> ThemeMode.System
                isDark -> ThemeMode.Dark
                else -> ThemeMode.Light
            },
        )
        updateState { it.copy(theme = theme) }
    }

    fun setAmoledMode(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AMOLED, enabled).apply()
        devLocalPrefs.edit().putBoolean("amoled_true_black", enabled).apply()
        StartupThemeSync.saveAmoled(appContext, enabled)
        updateState { it.copy(amoledMode = enabled) }
    }

    fun setLiquidGlass(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LIQUID_GLASS, enabled).apply()
        updateState { it.copy(liquidGlass = enabled) }
    }

    fun setLanguage(lang: String): String {
        val normalized = AppLocaleManager.applyImmediately(appContext, lang)
        prefs.edit().putString(KEY_LANGUAGE, normalized).apply()
        updateState { it.copy(language = normalized) }
        return normalized
    }

    fun setPrivacyScreenEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_PRIVACY_SCREEN_ENABLED, enabled).apply()
        updateState { it.copy(privacyScreenEnabled = enabled) }
    }

    fun setPrivacyPhrase(phrase: String) {
        val clean = sanitizePrivacyPhrase(phrase)
        prefs.edit().putString(KEY_PRIVACY_PHRASE, clean).apply()
        updateState { it.copy(privacyPhrase = clean) }
    }

    fun setSwipeBack(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SWIPE_BACK, enabled).apply()
        updateState { it.copy(swipeBack = enabled) }
    }

    fun setSound(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SOUND, enabled).apply()
        updateState { it.copy(sound = enabled) }
    }

    fun setSendOnEnter(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SEND_ON_ENTER, enabled).apply()
        updateState { it.copy(sendOnEnter = enabled) }
    }

    fun setLowQualityPhotoUpload(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LOW_QUALITY_PHOTO_UPLOAD, enabled).apply()
        updateState { it.copy(lowQualityPhotoUpload = enabled) }
    }

    fun setTinyScale(scale: Int) {
        val clamped = clampTinyScale(scale)
        prefs.edit().putInt(KEY_TINY_SCALE, clamped).apply()
        updateState { it.copy(tinyScale = clamped) }
    }

    fun setTinyOpacity(opacity: Int) {
        val clamped = clampTinyOpacity(opacity)
        prefs.edit().putInt(KEY_TINY_OPACITY, clamped).apply()
        updateState { it.copy(tinyOpacity = clamped) }
    }

    fun setWallpaperPlain(mode: String) {
        val isDarkMode = mode == AppUiPrefs.THEME_DARK
        val existingPath = if (isDarkMode) _state.value.darkWallpaperPath else _state.value.lightWallpaperPath
        if (!existingPath.isNullOrBlank()) {
            runCatching { File(existingPath).delete() }
        }
        if (isDarkMode) {
            prefs.edit()
                .putString(KEY_DARK_WALLPAPER_MODE, AppUiPrefs.WALLPAPER_PLAIN)
                .remove(KEY_DARK_WALLPAPER_PATH)
                .apply()
            updateState { it.copy(darkWallpaperMode = AppUiPrefs.WALLPAPER_PLAIN, darkWallpaperPath = null) }
        } else {
            prefs.edit()
                .putString(KEY_LIGHT_WALLPAPER_MODE, AppUiPrefs.WALLPAPER_PLAIN)
                .remove(KEY_LIGHT_WALLPAPER_PATH)
                .apply()
            updateState { it.copy(lightWallpaperMode = AppUiPrefs.WALLPAPER_PLAIN, lightWallpaperPath = null) }
        }
    }

    fun setCustomWallpaperBytes(
        mode: String,
        bytes: ByteArray,
    ): Boolean {
        if (bytes.isEmpty() || bytes.size > MAX_WALLPAPER_BYTES) return false
        val isDarkMode = mode == AppUiPrefs.THEME_DARK
        val fileName = if (isDarkMode) "dark_custom.jpg" else "light_custom.jpg"
        val savedFile = writeWallpaperAtomically(fileName, bytes) ?: return false
        if (isDarkMode) {
            prefs.edit()
                .putString(KEY_DARK_WALLPAPER_MODE, AppUiPrefs.WALLPAPER_CUSTOM)
                .putString(KEY_DARK_WALLPAPER_PATH, savedFile.absolutePath)
                .apply()
            updateState { it.copy(darkWallpaperMode = AppUiPrefs.WALLPAPER_CUSTOM, darkWallpaperPath = savedFile.absolutePath) }
        } else {
            prefs.edit()
                .putString(KEY_LIGHT_WALLPAPER_MODE, AppUiPrefs.WALLPAPER_CUSTOM)
                .putString(KEY_LIGHT_WALLPAPER_PATH, savedFile.absolutePath)
                .apply()
            updateState { it.copy(lightWallpaperMode = AppUiPrefs.WALLPAPER_CUSTOM, lightWallpaperPath = savedFile.absolutePath) }
        }
        return true
    }

    fun refreshDevUnlockedFromNative() {
        val unlocked = devLocalPrefs.getBoolean("unlocked", false)
        updateState { it.copy(devUnlocked = unlocked) }
    }

    fun setDevUnlockedNativeState(unlocked: Boolean) {
        devLocalPrefs.edit().putBoolean("unlocked", unlocked).apply()
        updateState { it.copy(devUnlocked = unlocked) }
    }

    /**
     * One-time idempotent migration from WebView `localStorage`.
     * Preserves all existing user settings and converts base64 custom wallpapers into local files.
     * Intentionally ignores any `devUnlocked` claim from JS (native `knit_dev_local` is authoritative).
     */
    @Synchronized
    fun migrateFromWebOnce(payloadJson: String): Boolean {
        if (prefs.getBoolean(KEY_MIGRATED_V1, false)) {
            return false
        }
        val parsed =
            runCatching { json.decodeFromString(WebSettingsMigrationPayload.serializer(), payloadJson) }
                .onFailure { Log.w(TAG, "Failed to parse web settings migration payload", it) }
                .getOrNull()
                ?: return false

        val current = _state.value
        val theme =
            when (parsed.theme?.trim()?.lowercase()) {
                AppUiPrefs.THEME_DARK -> AppUiPrefs.THEME_DARK
                AppUiPrefs.THEME_LIGHT -> AppUiPrefs.THEME_LIGHT
                else -> current.theme
            }
        val amoled = parsed.amoledMode ?: current.amoledMode
        val liquidGlass = parsed.liquidGlass ?: current.liquidGlass
        val lang = parsed.language?.let(AppLocaleManager::normalize) ?: current.language
        val privacyEnabled = parsed.privacyScreenEnabled ?: current.privacyScreenEnabled
        val privacyPhrase = parsed.privacyPhrase?.let(::sanitizePrivacyPhrase) ?: current.privacyPhrase
        val swipeBack = parsed.swipeBack ?: current.swipeBack
        val sound = parsed.sound ?: current.sound
        val sendOnEnter = parsed.sendOnEnter ?: current.sendOnEnter
        val tinyScale = parsed.tinyScale?.let(::clampTinyScale) ?: current.tinyScale
        val tinyOpacity = parsed.tinyOpacity?.let(::clampTinyOpacity) ?: current.tinyOpacity

        var lightWpMode = AppUiPrefs.WALLPAPER_PLAIN
        var lightWpPath: String? = null
        if (parsed.lightWallpaperMode == AppUiPrefs.WALLPAPER_CUSTOM && !parsed.lightCustomWallpaper.isNullOrBlank()) {
            val saved = decodeAndSaveWallpaperDataUrl("light_custom.jpg", parsed.lightCustomWallpaper)
            if (saved != null) {
                lightWpMode = AppUiPrefs.WALLPAPER_CUSTOM
                lightWpPath = saved.absolutePath
            }
        }

        var darkWpMode = AppUiPrefs.WALLPAPER_PLAIN
        var darkWpPath: String? = null
        if (parsed.darkWallpaperMode == AppUiPrefs.WALLPAPER_CUSTOM && !parsed.darkCustomWallpaper.isNullOrBlank()) {
            val saved = decodeAndSaveWallpaperDataUrl("dark_custom.jpg", parsed.darkCustomWallpaper)
            if (saved != null) {
                darkWpMode = AppUiPrefs.WALLPAPER_CUSTOM
                darkWpPath = saved.absolutePath
            }
        }

        val editor =
            prefs.edit()
                .putString(KEY_THEME, theme)
                .putBoolean(KEY_AMOLED, amoled)
                .putBoolean(KEY_LIQUID_GLASS, liquidGlass)
                .putString(KEY_LANGUAGE, lang)
                .putBoolean(KEY_PRIVACY_SCREEN_ENABLED, privacyEnabled)
                .putString(KEY_PRIVACY_PHRASE, privacyPhrase)
                .putBoolean(KEY_SWIPE_BACK, swipeBack)
                .putBoolean(KEY_SOUND, sound)
                .putBoolean(KEY_SEND_ON_ENTER, sendOnEnter)
                .putInt(KEY_TINY_SCALE, tinyScale)
                .putInt(KEY_TINY_OPACITY, tinyOpacity)
                .putString(KEY_LIGHT_WALLPAPER_MODE, lightWpMode)
                .putString(KEY_DARK_WALLPAPER_MODE, darkWpMode)
                .putBoolean(KEY_MIGRATED_V1, true)
        if (lightWpPath != null) editor.putString(KEY_LIGHT_WALLPAPER_PATH, lightWpPath) else editor.remove(KEY_LIGHT_WALLPAPER_PATH)
        if (darkWpPath != null) editor.putString(KEY_DARK_WALLPAPER_PATH, darkWpPath) else editor.remove(KEY_DARK_WALLPAPER_PATH)
        editor.apply()

        StartupThemeSync.saveTheme(appContext, theme == AppUiPrefs.THEME_DARK)
        StartupThemeSync.saveAmoled(appContext, amoled)
        devLocalPrefs.edit().putBoolean("amoled_true_black", amoled).apply()
        AppLocaleManager.applyImmediately(appContext, lang)

        _state.value =
            AppUiPrefs(
                theme = theme,
                amoledMode = amoled,
                liquidGlass = liquidGlass,
                language = lang,
                privacyScreenEnabled = privacyEnabled,
                privacyPhrase = privacyPhrase,
                swipeBack = swipeBack,
                sound = sound,
                sendOnEnter = sendOnEnter,
                lowQualityPhotoUpload = current.lowQualityPhotoUpload,
                tinyScale = tinyScale,
                tinyOpacity = tinyOpacity,
                lightWallpaperMode = lightWpMode,
                lightWallpaperPath = lightWpPath,
                darkWallpaperMode = darkWpMode,
                darkWallpaperPath = darkWpPath,
                devUnlocked = devLocalPrefs.getBoolean("unlocked", false),
                migratedFromWebV1 = true,
            )
        return true
    }

    fun toWebSyncJson(): String {
        val st = _state.value
        val payload =
            NativeSettingsWebSyncPayload(
                theme = st.theme,
                amoledMode = st.amoledMode,
                liquidGlass = st.liquidGlass,
                language = st.language,
                privacyScreenEnabled = st.privacyScreenEnabled,
                privacyPhrase = st.privacyPhrase,
                swipeBack = st.swipeBack,
                sound = st.sound,
                sendOnEnter = st.sendOnEnter,
                tinyScale = st.tinyScale,
                tinyOpacity = st.tinyOpacity,
                lightWallpaperMode = st.lightWallpaperMode,
                lightWallpaperUri = filePathToCacheBustedUri(st.lightWallpaperPath),
                darkWallpaperMode = st.darkWallpaperMode,
                darkWallpaperUri = filePathToCacheBustedUri(st.darkWallpaperPath),
                devUnlocked = st.devUnlocked,
            )
        return json.encodeToString(NativeSettingsWebSyncPayload.serializer(), payload)
    }

    fun resetAll() {
        runCatching {
            val dir = File(appContext.filesDir, WALLPAPERS_DIR)
            if (dir.exists()) dir.deleteRecursively()
        }
        prefs.edit().clear().apply()
        _state.value = readFromDisk()
    }

    private fun decodeAndSaveWallpaperDataUrl(
        fileName: String,
        raw: String,
    ): File? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        if (trimmed.startsWith("file://")) {
            val path = Uri.parse(trimmed).path ?: return null
            val existing = File(path)
            return if (existing.exists() && existing.isFile) existing else null
        }
        if (!trimmed.startsWith("data:image/", ignoreCase = true)) return null
        val base64Part = trimmed.substringAfter("base64,", "")
        if (base64Part.isBlank()) return null
        val bytes =
            runCatching { Base64.decode(base64Part, Base64.DEFAULT) }
                .onFailure { Log.w(TAG, "Invalid base64 wallpaper during migration", it) }
                .getOrNull()
                ?: return null
        if (bytes.isEmpty() || bytes.size > MAX_WALLPAPER_BYTES) return null
        return writeWallpaperAtomically(fileName, bytes)
    }

    private fun writeWallpaperAtomically(
        fileName: String,
        bytes: ByteArray,
    ): File? =
        runCatching {
            val dir = File(appContext.filesDir, WALLPAPERS_DIR).apply { mkdirs() }
            val tmp = File(dir, "$fileName.tmp")
            val dest = File(dir, fileName)
            tmp.writeBytes(bytes)
            if (dest.exists()) dest.delete()
            if (!tmp.renameTo(dest)) {
                dest.writeBytes(bytes)
                tmp.delete()
            }
            dest
        }.onFailure { Log.w(TAG, "Failed writing wallpaper $fileName", it) }.getOrNull()

    private fun filePathToCacheBustedUri(path: String?): String? {
        if (path.isNullOrBlank()) return null
        val file = File(path)
        if (!file.exists()) return null
        return Uri.fromFile(file).toString() + "?t=${file.lastModified()}"
    }

    private inline fun updateState(transform: (AppUiPrefs) -> AppUiPrefs) {
        _state.value = transform(_state.value)
    }

    companion object {
        private const val PREFS_NAME = "wavon_app_ui_prefs_v1"
        private const val DEV_LOCAL_PREFS_NAME = "knit_dev_local"
        private const val WALLPAPERS_DIR = "wallpapers"
        private const val MAX_WALLPAPER_BYTES = 10 * 1024 * 1024 // 10 MB cap

        private const val KEY_THEME = "theme"
        private const val KEY_AMOLED = "amoled_mode"
        private const val KEY_LIQUID_GLASS = "liquid_glass"
        private const val KEY_LANGUAGE = "language"
        private const val KEY_PRIVACY_SCREEN_ENABLED = "privacy_screen_enabled"
        private const val KEY_PRIVACY_PHRASE = "privacy_phrase"
        private const val KEY_SWIPE_BACK = "swipe_back"
        private const val KEY_SOUND = "sound"
        private const val KEY_SEND_ON_ENTER = "send_on_enter"
        private const val KEY_LOW_QUALITY_PHOTO_UPLOAD = "low_quality_photo_upload"
        private const val KEY_TINY_SCALE = "tiny_scale"
        private const val KEY_TINY_OPACITY = "tiny_opacity"
        private const val KEY_LIGHT_WALLPAPER_MODE = "light_wallpaper_mode"
        private const val KEY_LIGHT_WALLPAPER_PATH = "light_wallpaper_path"
        private const val KEY_DARK_WALLPAPER_MODE = "dark_wallpaper_mode"
        private const val KEY_DARK_WALLPAPER_PATH = "dark_wallpaper_path"
        private const val KEY_MIGRATED_V1 = "migrated_from_web_v1"

        @Volatile
        private var instance: AppUiPrefsStore? = null

        fun getInstance(context: Context): AppUiPrefsStore =
            instance ?: synchronized(this) {
                instance ?: AppUiPrefsStore(context.applicationContext).also { instance = it }
            }

        fun clampTinyScale(value: Int): Int = value.coerceIn(AppUiPrefs.MIN_TINY_SCALE, AppUiPrefs.MAX_TINY_SCALE)

        fun clampTinyOpacity(value: Int): Int = value.coerceIn(AppUiPrefs.MIN_TINY_OPACITY, AppUiPrefs.MAX_TINY_OPACITY)

        fun sanitizePrivacyPhrase(raw: String): String =
            raw.replace("\r", " ").replace("\n", " ").take(AppUiPrefs.MAX_PRIVACY_PHRASE_LEN)
    }
}
