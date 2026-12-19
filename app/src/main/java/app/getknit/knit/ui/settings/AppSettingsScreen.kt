package app.getknit.knit.ui.settings

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Wallpaper
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.getknit.knit.data.settings.AppUiPrefs
import app.getknit.knit.update.P2pUpdateState
import org.koin.androidx.compose.koinViewModel

/**
 * Native Jetpack Compose replacement for the legacy HTML `#settingsModal` in `index.html`.
 *
 * Preserves 100% of the 25 settings items, 5 grouped cards, Light / Dark / AMOLED / Liquid Glass
 * visual hierarchy, bilingual AR/EN copy, RTL/LTR directionality, and spring animations.
 */
@Composable
fun AppSettingsScreen(
    onClose: () -> Unit,
    onShareApp: () -> Unit,
    onNavigateBlockedUsers: () -> Unit,
    onNavigateBackup: () -> Unit,
    onNavigateRelays: () -> Unit,
    onNavigateLora: () -> Unit,
    onNavigateYourMesh: () -> Unit,
    onNavigateDiagnostics: () -> Unit,
    onNavigateAdvancedSystemSettings: () -> Unit,
    onNavigateDeveloperInfo: () -> Unit,
    onOpenDevMenu: () -> Unit,
    onSignOutAndWipe: () -> Unit,
    viewModel: AppSettingsViewModel = koinViewModel(),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val palette =
        rememberAnimatedAppSettingsPalette(
            isDark = uiState.isDark,
            isAmoled = uiState.isAmoledActive,
            isLiquidGlass = uiState.prefs.liquidGlass,
        )

    var showLanguageDialog by remember { mutableStateOf(false) }
    var showTinyDialog by remember { mutableStateOf(false) }
    var showP2pStatusDialog by remember { mutableStateOf(false) }
    var showDevCodeDialog by remember { mutableStateOf(false) }
    var showSignOutConfirmDialog by remember { mutableStateOf(false) }
    var pendingWallpaperMode by rememberSaveable { mutableStateOf(AppUiPrefs.THEME_LIGHT) }

    val wallpaperPicker =
        rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            val targetMode = pendingWallpaperMode
            val isEn = uiState.isEnglish
            scope.launch {
                val saved =
                    withContext(Dispatchers.IO) {
                        val bytes = decodeDownscaledWallpaperJpeg(context, uri)
                        if (bytes != null) viewModel.setCustomWallpaperBytes(targetMode, bytes) else false
                    }
                val msg =
                    if (saved) {
                        if (isEn) "Wallpaper updated" else "تم تحديث الخلفية بنجاح"
                    } else {
                        if (isEn) "Could not load selected image" else "تعذر تحميل الصورة المختارة"
                    }
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            }
        }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                AppSettingsEvent.OpenDevCodeDialog -> showDevCodeDialog = true
                is AppSettingsEvent.DevCodeResult -> {
                    if (event.unlocked) {
                        val msg = if (viewModel.uiState.value.isEnglish) "Developer options unlocked" else "تم تفعيل خيارات المطور"
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    BackHandler(onBack = onClose)

    AppSettingsContent(
        uiState = uiState,
        onClose = onClose,
        onOpenLanguageDialog = { showLanguageDialog = true },
        onShareApp = onShareApp,
        onPrivacyScreenChanged = viewModel::setPrivacyScreenEnabled,
        onPrivacyPhraseChanged = viewModel::setPrivacyPhrase,
        onNavigateBlockedUsers = onNavigateBlockedUsers,
        onNavigateBackup = onNavigateBackup,
        onSelectLightMode = { viewModel.setTheme(isDark = false) },
        onTapDarkMode = viewModel::onDarkModeButtonTapped,
        onAmoledChanged = viewModel::setAmoledMode,
        onLiquidGlassChanged = viewModel::setLiquidGlass,
        onSwipeBackChanged = viewModel::setSwipeBack,
        onSoundChanged = viewModel::setSound,
        onSendOnEnterChanged = viewModel::setSendOnEnter,
        onLowQualityPhotoUploadChanged = viewModel::setLowQualityPhotoUpload,
        onOpenTinyCustomDialog = { showTinyDialog = true },
        onSelectPlainWallpaper = { mode -> viewModel.setWallpaperPlain(mode) },
        onPickCustomWallpaper = { mode ->
            pendingWallpaperMode = mode
            wallpaperPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        },
        onNavigateRelays = onNavigateRelays,
        onNavigateLora = onNavigateLora,
        onNavigateYourMesh = onNavigateYourMesh,
        onNavigateDiagnostics = onNavigateDiagnostics,
        onAutoDownloadUpdatesChanged = viewModel::setAutoDownloadUpdates,
        onOpenP2pStatusDialog = { showP2pStatusDialog = true },
        onNavigateAdvancedSystemSettings = onNavigateAdvancedSystemSettings,
        onOpenDevMenu = onOpenDevMenu,
        onRequestSignOutConfirm = { showSignOutConfirmDialog = true },
        onNavigateDeveloperInfo = onNavigateDeveloperInfo,
    )

    val dialogDirection = if (uiState.isEnglish) LayoutDirection.Ltr else LayoutDirection.Rtl
    CompositionLocalProvider(LocalLayoutDirection provides dialogDirection) {
    if (showLanguageDialog) {
        AppLanguageDialog(
            currentLang = uiState.prefs.language,
            isEn = uiState.isEnglish,
            palette = palette,
            onSelect = viewModel::setLanguage,
            onDismiss = { showLanguageDialog = false },
        )
    }

    if (showTinyDialog) {
        TinyTextCustomDialog(
            tinyScale = uiState.prefs.tinyScale,
            tinyOpacity = uiState.prefs.tinyOpacity,
            isEn = uiState.isEnglish,
            palette = palette,
            onScaleChange = viewModel::setTinyScale,
            onOpacityChange = viewModel::setTinyOpacity,
            onReset = {
                viewModel.setTinyScale(AppUiPrefs.DEFAULT_TINY_SCALE)
                viewModel.setTinyOpacity(AppUiPrefs.DEFAULT_TINY_OPACITY)
            },
            onDismiss = { showTinyDialog = false },
        )
    }

    if (showP2pStatusDialog) {
        P2pUpdateStatusDialog(
            state = uiState.p2pUpdateState,
            autoDownloadEnabled = uiState.autoDownloadUpdates,
            isEn = uiState.isEnglish,
            palette = palette,
            onDismiss = { showP2pStatusDialog = false },
        )
    }

    if (showDevCodeDialog) {
        DeveloperSecretCodeDialog(
            isEn = uiState.isEnglish,
            palette = palette,
            onSubmit = viewModel::submitDeveloperSecret,
            onDismiss = { showDevCodeDialog = false },
        )
    }

    if (showSignOutConfirmDialog) {
        SignOutConfirmDialog(
            isEn = uiState.isEnglish,
            palette = palette,
            onConfirm = {
                viewModel.resetUiPrefsOnSignOut()
                onSignOutAndWipe()
            },
            onDismiss = { showSignOutConfirmDialog = false },
        )
    }
    }
}

@Composable
internal fun AppSettingsContent(
    uiState: AppSettingsUiState,
    onClose: () -> Unit,
    onOpenLanguageDialog: () -> Unit,
    onShareApp: () -> Unit,
    onPrivacyScreenChanged: (Boolean) -> Unit,
    onPrivacyPhraseChanged: (String) -> Unit,
    onNavigateBlockedUsers: () -> Unit,
    onNavigateBackup: () -> Unit,
    onSelectLightMode: () -> Unit,
    onTapDarkMode: () -> Unit,
    onAmoledChanged: (Boolean) -> Unit,
    onLiquidGlassChanged: (Boolean) -> Unit,
    onSwipeBackChanged: (Boolean) -> Unit,
    onSoundChanged: (Boolean) -> Unit,
    onSendOnEnterChanged: (Boolean) -> Unit,
    onLowQualityPhotoUploadChanged: (Boolean) -> Unit = {},
    onOpenTinyCustomDialog: () -> Unit,
    onSelectPlainWallpaper: (mode: String) -> Unit,
    onPickCustomWallpaper: (mode: String) -> Unit,
    onNavigateRelays: () -> Unit,
    onNavigateLora: () -> Unit,
    onNavigateYourMesh: () -> Unit,
    onNavigateDiagnostics: () -> Unit,
    onAutoDownloadUpdatesChanged: (Boolean) -> Unit,
    onOpenP2pStatusDialog: () -> Unit,
    onNavigateAdvancedSystemSettings: () -> Unit,
    onOpenDevMenu: () -> Unit,
    onRequestSignOutConfirm: () -> Unit,
    onNavigateDeveloperInfo: () -> Unit,
) {
    val prefs = uiState.prefs
    val isEn = uiState.isEnglish
    val layoutDirection = if (isEn) LayoutDirection.Ltr else LayoutDirection.Rtl
    val palette =
        rememberAnimatedAppSettingsPalette(
            isDark = uiState.isDark,
            isAmoled = uiState.isAmoledActive,
            isLiquidGlass = prefs.liquidGlass,
        )

    fun t(
        ar: String,
        en: String,
    ): String = if (isEn) en else ar

    val activeMode = if (uiState.isDark) AppUiPrefs.THEME_DARK else AppUiPrefs.THEME_LIGHT
    val activeWallpaperIsCustom =
        if (uiState.isDark) {
            prefs.darkWallpaperMode == AppUiPrefs.WALLPAPER_CUSTOM && !prefs.darkWallpaperPath.isNullOrBlank()
        } else {
            prefs.lightWallpaperMode == AppUiPrefs.WALLPAPER_CUSTOM && !prefs.lightWallpaperPath.isNullOrBlank()
        }

    val p2p = uiState.p2pUpdateState
    val p2pTransferActive = p2p.totalChunks > 0 && p2p.verifiedChunks < p2p.totalChunks
    val p2pProgressFraction =
        if (p2p.totalChunks > 0) (p2p.verifiedChunks.toFloat() / p2p.totalChunks.toFloat()).coerceIn(0f, 1f) else 0f
    val p2pProgressPct = (p2pProgressFraction * 100f).toInt().coerceIn(0, 100)

    CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(palette.background)
                    .imePadding(),
        ) {
            // Header bar matching #settingsModal .modal-header
            Surface(
                color = palette.headerBackground,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars)) {
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                                .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = t("الإعدادات", "Settings"),
                            color = palette.textPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        IconButton(
                            onClick = onClose,
                            modifier = Modifier.size(40.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = t("إغلاق", "Close"),
                                tint = palette.textSecondary,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                    HorizontalDivider(color = palette.divider, thickness = 0.8.dp)
                }
            }

            LazyColumn(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .navigationBarsPadding(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Group 1: General & Language
                item(key = "group_general") {
                    Column {
                        SettingsGroupTitle(
                            text = t("عام واللغة", "General & Language"),
                            palette = palette,
                        )
                        SettingsCardContainer(palette = palette) {
                            SettingsNavigationRow(
                                title = t("لغة التطبيق", "App Language"),
                                subtitle = if (isEn) "English" else "العربية",
                                palette = palette,
                                onClick = onOpenLanguageDialog,
                            )
                            SettingsCardDivider(palette = palette)
                            SettingsNavigationRow(
                                title = t("مشاركة التطبيق", "Share App"),
                                subtitle = t("أرسل تطبيق Wavon مباشرة إلى هاتف آخر", "Send Wavon APK directly to another phone"),
                                palette = palette,
                                onClick = onShareApp,
                            )
                        }
                    }
                }

                // Group 2: Privacy & Security
                item(key = "group_privacy") {
                    Column {
                        SettingsGroupTitle(
                            text = t("الخصوصية والأمان", "Privacy & Security"),
                            palette = palette,
                        )
                        SettingsCardContainer(palette = palette) {
                            SettingsToggleRow(
                                title = t("شاشة الخصوصية", "Privacy Screen"),
                                subtitle =
                                    t(
                                        "اضغط مرتين متتاليتين في مكان فارغ داخل المحادثة لإخفاء الرسائل أو إظهارها",
                                        "Double-tap an empty area in chat to hide or reveal messages",
                                    ),
                                checked = prefs.privacyScreenEnabled,
                                palette = palette,
                                onCheckedChange = onPrivacyScreenChanged,
                            )
                            AnimatedVisibility(
                                visible = prefs.privacyScreenEnabled,
                                enter = expandVertically(tween(200)) + fadeIn(tween(180)),
                                exit = shrinkVertically(tween(180)) + fadeOut(tween(140)),
                            ) {
                                Column(
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                                ) {
                                    Text(
                                        text = t("العبارة المخصصة في شاشة الخصوصية", "Custom Privacy Screen Message"),
                                        color = palette.textSecondary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.padding(bottom = 6.dp),
                                    )
                                    OutlinedTextField(
                                        value = prefs.privacyPhrase,
                                        onValueChange = { next ->
                                            if (next.length <= AppUiPrefs.MAX_PRIVACY_PHRASE_LEN) {
                                                onPrivacyPhraseChanged(next)
                                            }
                                        },
                                        singleLine = true,
                                        placeholder = {
                                            Text(
                                                text = t("ممكن تشوف شوية لهيه عفاك", "Could you look away for a sec, please?"),
                                                color = palette.textSecondary.copy(alpha = 0.7f),
                                                fontSize = 13.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        colors =
                                            OutlinedTextFieldDefaults.colors(
                                                focusedContainerColor = palette.surface2,
                                                unfocusedContainerColor = palette.surface2,
                                                focusedBorderColor = palette.accent,
                                                unfocusedBorderColor = palette.cardBorder,
                                                focusedTextColor = palette.textPrimary,
                                                unfocusedTextColor = palette.textPrimary,
                                                cursorColor = palette.accent,
                                            ),
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                            SettingsCardDivider(palette = palette)
                            SettingsNavigationRow(
                                title = t("قائمة المحظورين", "Blocked Users"),
                                subtitle = t("إدارة المستخدمين المحظورين", "Manage blocked contacts"),
                                palette = palette,
                                onClick = onNavigateBlockedUsers,
                            )
                            SettingsCardDivider(palette = palette)
                            SettingsNavigationRow(
                                title = t("النسخ الاحتياطي والاستعادة", "Backup & Restore"),
                                subtitle = t("حفظ أو استرجاع هويتك ومحادثاتك المشفرة", "Save or restore your encrypted identity and chats"),
                                palette = palette,
                                onClick = onNavigateBackup,
                            )
                        }
                    }
                }

                // Group 3: Appearance & Chat
                item(key = "group_appearance") {
                    Column {
                        SettingsGroupTitle(
                            text = t("المظهر والمحادثة", "Appearance & Chat"),
                            palette = palette,
                        )
                        SettingsCardContainer(palette = palette) {
                            // Light / Dark segmented mode selector (5 rapid taps on Dark triggers Dev Code)
                            Row(
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                ThemeModeTabButton(
                                    label = t("الوضع العادي", "Light Mode"),
                                    selected = !uiState.isDark,
                                    isDarkTab = false,
                                    palette = palette,
                                    onClick = onSelectLightMode,
                                    modifier = Modifier.weight(1f),
                                )
                                ThemeModeTabButton(
                                    label = t("الوضع الليلي", "Dark Mode"),
                                    selected = uiState.isDark,
                                    isDarkTab = true,
                                    palette = palette,
                                    onClick = onTapDarkMode,
                                    modifier = Modifier.weight(1f),
                                )
                            }

                            // Conditional AMOLED True Black row (strictly visible when Dark Mode is active)
                            AnimatedVisibility(
                                visible = uiState.isDark,
                                enter = expandVertically(tween(200)) + fadeIn(tween(180)),
                                exit = shrinkVertically(tween(180)) + fadeOut(tween(140)),
                            ) {
                                Column {
                                    SettingsCardDivider(palette = palette)
                                    SettingsToggleRow(
                                        title = t("الأسود الحقيقي (AMOLED)", "True Black (AMOLED)"),
                                        subtitle =
                                            t(
                                                "خلفية سوداء نقية 100% لشاشات AMOLED وتوفير البطارية",
                                                "Pure 100% black background for AMOLED screens and battery savings",
                                            ),
                                        checked = prefs.amoledMode,
                                        palette = palette,
                                        onCheckedChange = onAmoledChanged,
                                    )
                                }
                            }

                            SettingsCardDivider(palette = palette)
                            SettingsToggleRow(
                                title = t("الزجاج السائل (Liquid Glass)", "Liquid Glass"),
                                subtitle =
                                    t(
                                        "مظهر زجاجي متكامل مع كبسولات عائمة في جميع واجهات التطبيق",
                                        "Integrated translucent glass look with floating capsules across the app",
                                    ),
                                checked = prefs.liquidGlass,
                                palette = palette,
                                onCheckedChange = onLiquidGlassChanged,
                            )
                            SettingsCardDivider(palette = palette)
                            SettingsToggleRow(
                                title = t("السحب التفاعلي للرجوع", "Interactive Swipe Back"),
                                subtitle =
                                    t(
                                        "اسحب من حافة الشاشة للرجوع للخلف بسلاسة",
                                        "Swipe from the screen edge to go back smoothly",
                                    ),
                                checked = prefs.swipeBack,
                                palette = palette,
                                onCheckedChange = onSwipeBackChanged,
                            )
                            SettingsCardDivider(palette = palette)
                            SettingsToggleRow(
                                title = t("أصوات الإشعارات داخل المحادثة", "In-chat Notification Sounds"),
                                subtitle = t("تشغيل نغمة عند وصول رسالة", "Play a tone when a message arrives"),
                                checked = prefs.sound,
                                palette = palette,
                                onCheckedChange = onSoundChanged,
                            )
                            SettingsCardDivider(palette = palette)
                            SettingsToggleRow(
                                title = t("الإرسال بمفتاح Enter", "Send with Enter Key"),
                                subtitle =
                                    t(
                                        "Enter يرسل، Shift+Enter سطر جديد",
                                        "Enter sends, Shift+Enter adds a new line",
                                    ),
                                checked = prefs.sendOnEnter,
                                palette = palette,
                                onCheckedChange = onSendOnEnterChanged,
                            )
                            SettingsCardDivider(palette = palette)
                            SettingsToggleRow(
                                title = t("إرسال الصور بأقل جودة ممكنة", "Send Photos at Lowest Quality"),
                                subtitle =
                                    t(
                                        "ضغط الصور تلقائياً إلى 65% لسرعة الإرسال والفتح (ما لم يتم تفعيل HD)",
                                        "Automatically compress photos to 65% for faster sending & opening (unless HD is on)",
                                    ),
                                checked = prefs.lowQualityPhotoUpload,
                                palette = palette,
                                onCheckedChange = onLowQualityPhotoUploadChanged,
                            )
                            SettingsCardDivider(palette = palette)

                            // Tiny text customization row
                            Row(
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .clickable(onClick = onOpenTinyCustomDialog)
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = t("الرسائل المصغرة", "Tiny Text"),
                                        color = palette.textPrimary,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text =
                                            t(
                                                "الحجم ${prefs.tinyScale}% • الشفافية ${prefs.tinyOpacity}%",
                                                "Size ${prefs.tinyScale}% • Opacity ${prefs.tinyOpacity}%",
                                            ),
                                        color = palette.textSecondary,
                                        fontSize = 12.5.sp,
                                    )
                                }
                                Surface(
                                    color = palette.accentContainer,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.35f)),
                                ) {
                                    Text(
                                        text = t("تخصيص الحجم", "Customize Size"),
                                        color = palette.accent,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                    )
                                }
                            }

                            SettingsCardDivider(palette = palette)

                            // Independent Light/Dark Wallpaper selector panel
                            Column(
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                            ) {
                                Text(
                                    text =
                                        if (uiState.isDark) {
                                            t("خلفية المحادثة (الوضع الليلي)", "Chat Wallpaper (Dark Mode)")
                                        } else {
                                            t("خلفية المحادثة (الوضع العادي)", "Chat Wallpaper (Light Mode)")
                                        },
                                    color = palette.textPrimary,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text =
                                        t(
                                            "تُحفظ خلفية مستقلة لكل وضع تلقائياً",
                                            "Each mode keeps its own independent wallpaper",
                                        ),
                                    color = palette.textSecondary,
                                    fontSize = 12.5.sp,
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    WallpaperOptionTile(
                                        label = t("افتراضي سادة", "Plain Default"),
                                        selected = !activeWallpaperIsCustom,
                                        isCustomTile = false,
                                        isDark = uiState.isDark,
                                        palette = palette,
                                        onClick = { onSelectPlainWallpaper(activeMode) },
                                        modifier = Modifier.weight(1f),
                                    )
                                    WallpaperOptionTile(
                                        label =
                                            if (activeWallpaperIsCustom) {
                                                t("تغيير الصورة", "Change Photo")
                                            } else {
                                                t("صورة مخصصة", "Custom Photo")
                                            },
                                        selected = activeWallpaperIsCustom,
                                        isCustomTile = true,
                                        isDark = uiState.isDark,
                                        palette = palette,
                                        onClick = { onPickCustomWallpaper(activeMode) },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }
                }

                // Group 4: Wavon Mesh & Connectivity
                item(key = "group_mesh") {
                    Column {
                        SettingsGroupTitle(
                            text = t("شبكة Wavon والاتصال", "Wavon Mesh & Connectivity"),
                            palette = palette,
                        )
                        SettingsCardContainer(palette = palette) {
                            SettingsNavigationRow(
                                title = t("مرحّلات الإنترنت", "Internet Relays"),
                                subtitle = t("إدارة الاتصال عبر مرحّلات الشبكة", "Manage Internet relay connections"),
                                palette = palette,
                                onClick = onNavigateRelays,
                            )
                            SettingsCardDivider(palette = palette)
                            SettingsNavigationRow(
                                title = t("راديو LoRa / Meshtastic", "LoRa / Meshtastic Radio"),
                                subtitle = t("الاتصال بعيد المدى عبر أجهزة LoRa", "Long-range messaging via LoRa hardware"),
                                palette = palette,
                                onClick = onNavigateLora,
                            )
                            SettingsCardDivider(palette = palette)
                            SettingsNavigationRow(
                                title = t("حالة شبكتك", "Your Mesh"),
                                subtitle = t("نظرة عامة على الأجهزة المتصلة والتوجيه", "Overview of nearby peers and mesh routing"),
                                palette = palette,
                                onClick = onNavigateYourMesh,
                            )
                            SettingsCardDivider(palette = palette)
                            SettingsNavigationRow(
                                title = t("تشخيص الراديو والشبكة", "Radio & Network Diagnostics"),
                                subtitle = t("فحص حالة البلوتوث وWi-Fi والسجلات", "Inspect Bluetooth, Wi-Fi state, and logs"),
                                palette = palette,
                                onClick = onNavigateDiagnostics,
                            )
                        }
                    }
                }

                // Group 5: Updates & System
                item(key = "group_updates_system") {
                    Column {
                        SettingsGroupTitle(
                            text = t("التحديثات والنظام", "Updates & System"),
                            palette = palette,
                        )
                        SettingsCardContainer(palette = palette) {
                            SettingsToggleRow(
                                title = t("التنزيل التلقائي للتحديثات من الأجهزة القريبة", "Auto-download P2P Updates"),
                                subtitle =
                                    t(
                                        "استقبال وتجميع تحديثات التطبيق تلقائياً عبر الشبكة المحلية",
                                        "Automatically fetch verified app updates from nearby peers",
                                    ),
                                checked = uiState.autoDownloadUpdates,
                                palette = palette,
                                onCheckedChange = onAutoDownloadUpdatesChanged,
                            )

                            // Dynamic P2P transfer progress row (visible only during active transfer)
                            AnimatedVisibility(
                                visible = p2pTransferActive,
                                enter = expandVertically(tween(200)) + fadeIn(tween(180)),
                                exit = shrinkVertically(tween(180)) + fadeOut(tween(140)),
                            ) {
                                Column {
                                    SettingsCardDivider(palette = palette)
                                    Column(
                                        modifier =
                                            Modifier
                                                .fillMaxWidth()
                                                .clickable(onClick = onOpenP2pStatusDialog)
                                                .padding(horizontal = 16.dp, vertical = 12.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = t("جاري تنزيل تحديث P2P...", "Downloading P2P update..."),
                                                color = palette.textPrimary,
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                            Text(
                                                text = "$p2pProgressPct%",
                                                color = palette.accent,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold,
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(8.dp))
                                        LinearProgressIndicator(
                                            progress = { p2pProgressFraction },
                                            color = palette.accent,
                                            trackColor = palette.surface3,
                                            strokeCap = StrokeCap.Round,
                                            modifier =
                                                Modifier
                                                    .fillMaxWidth()
                                                    .height(6.dp)
                                                    .clip(RoundedCornerShape(3.dp)),
                                        )
                                    }
                                }
                            }

                            SettingsCardDivider(palette = palette)
                            SettingsNavigationRow(
                                title = t("حالة توزيع التحديثات P2P", "P2P Update Distribution Status"),
                                subtitle =
                                    t(
                                        "عرض الإصدار المثبّت وحالة الحزم والأقران",
                                        "View installed version, verified chunks, and peer status",
                                    ),
                                palette = palette,
                                onClick = onOpenP2pStatusDialog,
                            )
                            SettingsCardDivider(palette = palette)
                            SettingsNavigationRow(
                                title = t("إعدادات النظام المتقدمة والبطارية", "Advanced System & Battery Settings"),
                                subtitle =
                                    t(
                                        "تحسين البطارية وWi-Fi Aware ووضع الطاقة المنخفضة",
                                        "Battery optimization, Wi-Fi Aware, and low-power mode",
                                    ),
                                palette = palette,
                                onClick = onNavigateAdvancedSystemSettings,
                            )

                            // Conditional Developer Options row (visible only when unlocked via 5-tap secret)
                            AnimatedVisibility(
                                visible = prefs.devUnlocked,
                                enter = expandVertically(tween(200)) + fadeIn(tween(180)),
                                exit = shrinkVertically(tween(180)) + fadeOut(tween(140)),
                            ) {
                                Column {
                                    SettingsCardDivider(palette = palette)
                                    SettingsNavigationRow(
                                        title = t("خيارات المطور", "Developer Options"),
                                        subtitle =
                                            t(
                                                "أدوات التشخيص والشارات والمظاهر التجريبية",
                                                "Diagnostics, badges, and experimental cosmetics",
                                            ),
                                        palette = palette,
                                        onClick = onOpenDevMenu,
                                    )
                                }
                            }
                        }
                    }
                }

                // Bottom Actions: Sign Out & App/Developer Info
                item(key = "bottom_actions") {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(top = 4.dp, bottom = 20.dp),
                    ) {
                        Surface(
                            color = palette.redContainer,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, palette.red.copy(alpha = 0.28f)),
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable(onClick = onRequestSignOutConfirm),
                        ) {
                            Box(
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 15.dp, horizontal = 16.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = t("تسجيل الخروج ومسح جميع البيانات", "Sign Out & Erase All Data"),
                                    color = palette.red,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }

                        Surface(
                            color = palette.cardBackground,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, palette.cardBorder),
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable(onClick = onNavigateDeveloperInfo),
                        ) {
                            Row(
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Info,
                                    contentDescription = null,
                                    tint = palette.accent,
                                    modifier = Modifier.size(20.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = t("معلومات التطبيق والمطور", "App & Developer Info"),
                                        color = palette.textPrimary,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = t("نبذة عن Wavon، المطور، وروابط التواصل", "About Wavon, developer profile & links"),
                                        color = palette.textSecondary,
                                        fontSize = 12.5.sp,
                                    )
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = palette.textTertiary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsGroupTitle(
    text: String,
    palette: AppSettingsPalette,
) {
    Text(
        text = text,
        color = palette.textSecondary,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(start = 6.dp, end = 6.dp, bottom = 7.dp, top = 4.dp),
    )
}

@Composable
private fun SettingsCardContainer(
    palette: AppSettingsPalette,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        color = palette.cardBackground,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, palette.cardBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth(), content = content)
    }
}

@Composable
private fun SettingsCardDivider(palette: AppSettingsPalette) {
    HorizontalDivider(
        color = palette.divider,
        thickness = 0.8.dp,
        modifier = Modifier.padding(horizontal = 16.dp),
    )
}

@Composable
private fun SettingsNavigationRow(
    title: String,
    subtitle: String,
    palette: AppSettingsPalette,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = palette.textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
            )
            if (subtitle.isNotBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    color = palette.textSecondary,
                    fontSize = 12.5.sp,
                    lineHeight = 17.sp,
                )
            }
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = palette.textTertiary,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    palette: AppSettingsPalette,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(
                    role = Role.Switch,
                    onClick = { onCheckedChange(!checked) },
                )
                .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = palette.textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
            )
            if (subtitle.isNotBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    color = palette.textSecondary,
                    fontSize = 12.5.sp,
                    lineHeight = 17.sp,
                )
            }
        }
        IosStyleSwitch(
            checked = checked,
            palette = palette,
            contentDesc = title,
            onCheckedChange = onCheckedChange,
        )
    }
}

/**
 * Custom iOS-style animated toggle switch matching the `#settingsModal .toggle` visual spec
 * (48×28dp capsule, `#30D158` green track when ON, spring-gliding white circular thumb).
 */
@Composable
private fun IosStyleSwitch(
    checked: Boolean,
    palette: AppSettingsPalette,
    contentDesc: String,
    onCheckedChange: (Boolean) -> Unit,
) {
    val trackColor by animateColorAsState(
        targetValue = if (checked) palette.green else palette.toggleOffTrack,
        animationSpec = tween(180),
        label = "iosSwitchTrack",
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 22.dp else 2.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioNoBouncy),
        label = "iosSwitchThumb",
    )
    val interactionSource = remember { MutableInteractionSource() }

    Box(
        modifier =
            Modifier
                .size(width = 48.dp, height = 28.dp)
                .clip(CircleShape)
                .background(trackColor)
                .semantics {
                    role = Role.Switch
                    contentDescription = contentDesc
                }
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = { onCheckedChange(!checked) },
                ),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier =
                Modifier
                    .offset(x = thumbOffset)
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(palette.toggleThumb),
        )
    }
}

@Composable
private fun ThemeModeTabButton(
    label: String,
    selected: Boolean,
    isDarkTab: Boolean,
    palette: AppSettingsPalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bgColor by animateColorAsState(
        targetValue = if (selected) palette.accentContainer else palette.surface2,
        animationSpec = tween(180),
        label = "themeTabBg",
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) palette.accent else palette.cardBorder,
        animationSpec = tween(180),
        label = "themeTabBorder",
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) palette.accent else palette.textPrimary,
        animationSpec = tween(180),
        label = "themeTabText",
    )

    Row(
        modifier =
            modifier
                .height(44.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(bgColor)
                .border(
                    width = if (selected) 1.5.dp else 1.dp,
                    color = borderColor,
                    shape = RoundedCornerShape(12.dp),
                )
                .clickable(onClick = onClick)
                .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = if (isDarkTab) Icons.Outlined.DarkMode else Icons.Outlined.LightMode,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            color = contentColor,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun WallpaperOptionTile(
    label: String,
    selected: Boolean,
    isCustomTile: Boolean,
    isDark: Boolean,
    palette: AppSettingsPalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val borderColor = if (selected) palette.accent else palette.cardBorder
    val tileBg =
        if (!isCustomTile) {
            if (isDark) Color(0xFF000000) else Color(0xFFFFFFFF)
        } else {
            palette.surface2
        }

    Row(
        modifier =
            modifier
                .height(50.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(tileBg)
                .border(
                    width = if (selected) 1.6.dp else 1.dp,
                    color = borderColor,
                    shape = RoundedCornerShape(12.dp),
                )
                .clickable(onClick = onClick)
                .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = if (isCustomTile) Icons.Outlined.Image else Icons.Outlined.Wallpaper,
            contentDescription = null,
            tint = if (selected) palette.accent else palette.textSecondary,
            modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            color = if (selected) palette.accent else palette.textPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Preview(name = "Settings Light AR", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun PreviewAppSettingsLight() {
    AppSettingsContent(
        uiState = AppSettingsUiState(prefs = AppUiPrefs(theme = AppUiPrefs.THEME_LIGHT)),
        onClose = {},
        onOpenLanguageDialog = {},
        onShareApp = {},
        onPrivacyScreenChanged = {},
        onPrivacyPhraseChanged = {},
        onNavigateBlockedUsers = {},
        onNavigateBackup = {},
        onSelectLightMode = {},
        onTapDarkMode = {},
        onAmoledChanged = {},
        onLiquidGlassChanged = {},
        onSwipeBackChanged = {},
        onSoundChanged = {},
        onSendOnEnterChanged = {},
        onOpenTinyCustomDialog = {},
        onSelectPlainWallpaper = {},
        onPickCustomWallpaper = {},
        onNavigateRelays = {},
        onNavigateLora = {},
        onNavigateYourMesh = {},
        onNavigateDiagnostics = {},
        onAutoDownloadUpdatesChanged = {},
        onOpenP2pStatusDialog = {},
        onNavigateAdvancedSystemSettings = {},
        onOpenDevMenu = {},
        onRequestSignOutConfirm = {},
        onNavigateDeveloperInfo = {},
    )
}

@Preview(name = "Settings Dark AR", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun PreviewAppSettingsDark() {
    AppSettingsContent(
        uiState = AppSettingsUiState(prefs = AppUiPrefs(theme = AppUiPrefs.THEME_DARK, amoledMode = false)),
        onClose = {},
        onOpenLanguageDialog = {},
        onShareApp = {},
        onPrivacyScreenChanged = {},
        onPrivacyPhraseChanged = {},
        onNavigateBlockedUsers = {},
        onNavigateBackup = {},
        onSelectLightMode = {},
        onTapDarkMode = {},
        onAmoledChanged = {},
        onLiquidGlassChanged = {},
        onSwipeBackChanged = {},
        onSoundChanged = {},
        onSendOnEnterChanged = {},
        onOpenTinyCustomDialog = {},
        onSelectPlainWallpaper = {},
        onPickCustomWallpaper = {},
        onNavigateRelays = {},
        onNavigateLora = {},
        onNavigateYourMesh = {},
        onNavigateDiagnostics = {},
        onAutoDownloadUpdatesChanged = {},
        onOpenP2pStatusDialog = {},
        onNavigateAdvancedSystemSettings = {},
        onOpenDevMenu = {},
        onRequestSignOutConfirm = {},
        onNavigateDeveloperInfo = {},
    )
}

@Preview(name = "Settings AMOLED AR", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun PreviewAppSettingsAmoled() {
    AppSettingsContent(
        uiState = AppSettingsUiState(prefs = AppUiPrefs(theme = AppUiPrefs.THEME_DARK, amoledMode = true)),
        onClose = {},
        onOpenLanguageDialog = {},
        onShareApp = {},
        onPrivacyScreenChanged = {},
        onPrivacyPhraseChanged = {},
        onNavigateBlockedUsers = {},
        onNavigateBackup = {},
        onSelectLightMode = {},
        onTapDarkMode = {},
        onAmoledChanged = {},
        onLiquidGlassChanged = {},
        onSwipeBackChanged = {},
        onSoundChanged = {},
        onSendOnEnterChanged = {},
        onOpenTinyCustomDialog = {},
        onSelectPlainWallpaper = {},
        onPickCustomWallpaper = {},
        onNavigateRelays = {},
        onNavigateLora = {},
        onNavigateYourMesh = {},
        onNavigateDiagnostics = {},
        onAutoDownloadUpdatesChanged = {},
        onOpenP2pStatusDialog = {},
        onNavigateAdvancedSystemSettings = {},
        onOpenDevMenu = {},
        onRequestSignOutConfirm = {},
        onNavigateDeveloperInfo = {},
    )
}
