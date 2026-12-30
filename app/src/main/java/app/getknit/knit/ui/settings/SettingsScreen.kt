// The file's single top-level class (SettingsFormState, the content composable's state holder) rides
// along with the screen composable that is the file's real subject.
@file:Suppress("MatchingDeclarationName")

package app.getknit.knit.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PhonelinkErase
import android.widget.Toast
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.foundation.BorderStroke
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.BatterySaver
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.getknit.knit.BuildConfig
import app.getknit.knit.R
import app.getknit.knit.di.CALL_SETTINGS_WIRED
import app.getknit.knit.mesh.lora.BoardBattery
import app.getknit.knit.mesh.lora.LoraPlane
import app.getknit.knit.mesh.power.LOW_POWER_OFFERED
import app.getknit.knit.mesh.power.LowPowerReason
import app.getknit.knit.ui.BackgroundBattery
import app.getknit.knit.ui.DeviceSupervision
import app.getknit.knit.ui.UnusedAppPause
import app.getknit.knit.ui.backgroundBattery
import app.getknit.knit.ui.camera.openAppSettings
import app.getknit.knit.ui.components.AdaptiveRow
import app.getknit.knit.ui.components.Avatar
import app.getknit.knit.ui.components.PeerNameText
import app.getknit.knit.ui.components.BarTitle
import app.getknit.knit.ui.deviceSupervision
import app.getknit.knit.ui.openUnusedAppPauseSettings
import app.getknit.knit.ui.preview.KnitPreview
import app.getknit.knit.ui.rememberOnResume
import app.getknit.knit.ui.rememberWifiAwareSupported
import app.getknit.knit.ui.requestIgnoreBatteryOptimizations
import app.getknit.knit.ui.invite.ShareKnitDialog
import app.getknit.knit.ui.invite.ShareStorageException
import app.getknit.knit.ui.invite.launchApkShareChooser
import app.getknit.knit.ui.invite.prepareKnitApk
import app.getknit.knit.ui.signout.SignOut
import app.getknit.knit.ui.signout.SignOutDialog
import app.getknit.knit.ui.theme.DYNAMIC_COLOR_SUPPORTED
import app.getknit.knit.ui.theme.THEME_MODE_SUPPORTED
import app.getknit.knit.ui.theme.AppLocaleManager
import app.getknit.knit.ui.theme.ThemeMode
import app.getknit.knit.update.P2pUpdateInstaller
import app.getknit.knit.update.P2pUpdatePhase
import app.getknit.knit.update.P2pUpdateState
import app.getknit.knit.update.P2pUpdateTransportKind
import androidx.compose.material3.LinearProgressIndicator
import java.io.File
import app.getknit.knit.ui.unusedAppPause
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel

/** UI-local projection of [SettingsViewModel]'s per-setting flows for the stateless content. */
internal data class SettingsFormState(
    val header: ProfileHeader = ProfileHeader(),
    val themeMode: ThemeMode = ThemeMode.System,
    /** The Calls row's subtitle (docs/VOICE_CALLS.md §3.14), shown only where calls are wired. */
    val calls: CallsSummary = CallsSummary(),
    val dynamicColor: Boolean = false,
    val liquidGlass: Boolean = false,
    val autoDownloadUpdates: Boolean = true,
    val p2pUpdateState: P2pUpdateState = P2pUpdateState(),
    val relay: RelaySummary = RelaySummary(),
    val lora: LoraSummary = LoraSummary(),
    /** The "also active on another phone" row (ADR 2026-09.ypcc), shown while the chat list's banner is. */
    val cloneVisible: Boolean = false,
    /** Low-power mode's switch and what holds it on (ADR 2026-10.d44b); its row shows only while it is offered. */
    val lowPower: LowPowerSummary = LowPowerSummary(),
    /** Settings › Wi-Fi Aware (GitHub #44): on by default. */
    val wifiAwareOn: Boolean = true,
)

/**
 * App settings. Everything here persists the moment it is touched — there is no Save button, because the
 * one thing that batches its writes is the profile editor behind the header row at the top.
 */
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onOpenProfile: () -> Unit = {},
    onOpenChats: () -> Unit = {},
    onOpenRelays: () -> Unit = {},
    onOpenLora: () -> Unit = {},
    onOpenYourMesh: () -> Unit = {},
    onOpenDiagnostics: () -> Unit = {},
    onOpenCalls: () -> Unit = {},
    onOpenAbout: () -> Unit = {},
    onOpenDeveloperInfo: () -> Unit = {},
    onOpenLicenses: () -> Unit = {},
    onOpenBackup: () -> Unit = {},
    onOpenBlockedUsers: () -> Unit = {},
    onOpenWhatsNew: () -> Unit = {},
    viewModel: SettingsViewModel = koinViewModel(),
) {
    val header by viewModel.header.collectAsStateWithLifecycle()
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val calls by viewModel.callsSummary.collectAsStateWithLifecycle()
    val dynamicColor by viewModel.dynamicColor.collectAsStateWithLifecycle()
    val liquidGlass by viewModel.liquidGlass.collectAsStateWithLifecycle()
    val autoDownloadUpdates by viewModel.autoDownloadUpdates.collectAsStateWithLifecycle()
    val p2pUpdateState by viewModel.p2pUpdateState.collectAsStateWithLifecycle()
    val relay by viewModel.relaySummary.collectAsStateWithLifecycle()
    val lora by viewModel.loraSummary.collectAsStateWithLifecycle()
    val cloneVisible by viewModel.cloneVisible.collectAsStateWithLifecycle()
    val lowPower by viewModel.lowPower.collectAsStateWithLifecycle()
    val wifiAwareOn by viewModel.wifiAwareOn.collectAsStateWithLifecycle()
    // The clone row's "Sign out here": one confirmation, then the wipe (ui/signout/SignOut).
    var showSignOut by remember { mutableStateOf(false) }
    var showShareApp by remember { mutableStateOf(false) }
    var showP2pStatusDialog by remember { mutableStateOf(false) }
    var preparingShare by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    if (showP2pStatusDialog) {
        val isEn = AppLocaleManager.getLanguage(context) == AppLocaleManager.LANG_EN
        val sysDark = isSystemInDarkTheme()
        val isDark =
            when (themeMode) {
                ThemeMode.Dark -> true
                ThemeMode.Light -> false
                ThemeMode.System -> sysDark
            }
        val uiPrefs = app.getknit.knit.data.settings.AppUiPrefsStore.getInstance(context).state.value
        val dialogPalette =
            rememberAnimatedAppSettingsPalette(
                isDark = isDark,
                isAmoled = isDark && uiPrefs.amoledMode,
                isLiquidGlass = uiPrefs.liquidGlass,
            )
        P2pUpdateStatusDialog(
            state = p2pUpdateState,
            autoDownloadEnabled = autoDownloadUpdates,
            isEn = isEn,
            palette = dialogPalette,
            onDismiss = { showP2pStatusDialog = false },
        )
    }
    if (showSignOut) {
        SignOutDialog(
            onConfirm = {
                showSignOut = false
                SignOut.here(context)
            },
            onDismiss = { showSignOut = false },
        )
    }
    if (showShareApp) {
        ShareKnitDialog(
            onConfirm = {
                showShareApp = false
                if (preparingShare) return@ShareKnitDialog
                preparingShare = true
                if (!context.applicationInfo.splitSourceDirs.isNullOrEmpty()) {
                    Toast.makeText(context, R.string.share_app_preparing, Toast.LENGTH_SHORT).show()
                }
                scope.launch {
                    try {
                        runCatching {
                            launchApkShareChooser(context, prepareKnitApk(context))
                        }.onFailure { e ->
                            val msg =
                                if (e is ShareStorageException) {
                                    R.string.share_app_error_storage
                                } else {
                                    R.string.share_app_error
                                }
                            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                        }
                    } finally {
                        preparingShare = false
                    }
                }
            },
            onDismiss = { showShareApp = false },
        )
    }
    SettingsScreenContent(
        form =
            SettingsFormState(
                header = header,
                themeMode = themeMode,
                calls = calls,
                dynamicColor = dynamicColor,
                liquidGlass = liquidGlass,
                autoDownloadUpdates = autoDownloadUpdates,
                p2pUpdateState = p2pUpdateState,
                relay = relay,
                lora = lora,
                cloneVisible = cloneVisible,
                lowPower = lowPower,
                wifiAwareOn = wifiAwareOn,
            ),
        battery = rememberOnResume { backgroundBattery(context) },
        unusedPause = rememberOnResume { unusedAppPause(context) },
        supervision = rememberOnResume { deviceSupervision(context) },
        onBack = onBack,
        onOpenProfile = onOpenProfile,
        onOpenChats = onOpenChats,
        onSelectThemeMode = viewModel::setThemeMode,
        onToggleDynamicColor = viewModel::setDynamicColor,
        onToggleLiquidGlass = viewModel::setLiquidGlass,
        onToggleAutoDownloadUpdates = viewModel::setAutoDownloadUpdates,
        onInstallReadyUpdate = {
            val path = p2pUpdateState.stagedApkPath
            if (!path.isNullOrBlank()) P2pUpdateInstaller.launchInstaller(context, File(path))
        },
        preparingShare = preparingShare,
        onShareApp = { if (!preparingShare) showShareApp = true },
        onToggleLowPower = viewModel::setLowPowerMode,
        onToggleWifiAware = viewModel::setWifiAwareOn,
        onOpenRelays = onOpenRelays,
        onOpenLora = onOpenLora,
        onOpenYourMesh = onOpenYourMesh,
        onOpenDiagnostics = onOpenDiagnostics,
        onOpenP2pStatusDialog = { showP2pStatusDialog = true },
        onOpenCalls = onOpenCalls,
        onOpenAbout = onOpenAbout,
        onOpenDeveloperInfo = onOpenDeveloperInfo,
        onOpenLicenses = onOpenLicenses,
        onOpenBackup = onOpenBackup,
        onOpenBlockedUsers = onOpenBlockedUsers,
        onOpenWhatsNew = onOpenWhatsNew,
        onSignOut = { showSignOut = true },
        onAllowBattery = { requestIgnoreBatteryOptimizations(context) },
        onOpenBatterySettings = { openAppSettings(context) },
        onOpenUnusedPauseSettings = { openUnusedAppPauseSettings(context) },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsScreenContent(
    form: SettingsFormState,
    battery: BackgroundBattery,
    onBack: () -> Unit,
    onOpenProfile: () -> Unit = {},
    onOpenChats: () -> Unit = {},
    onSelectThemeMode: (ThemeMode) -> Unit = {},
    onToggleDynamicColor: (Boolean) -> Unit = {},
    onToggleLiquidGlass: (Boolean) -> Unit = {},
    onToggleAutoDownloadUpdates: (Boolean) -> Unit = {},
    onInstallReadyUpdate: () -> Unit = {},
    preparingShare: Boolean = false,
    onShareApp: () -> Unit = {},
    onToggleLowPower: (Boolean) -> Unit = {},
    onToggleWifiAware: (Boolean) -> Unit = {},
    onOpenRelays: () -> Unit,
    onOpenLora: () -> Unit = {},
    onOpenYourMesh: () -> Unit = {},
    onOpenDiagnostics: () -> Unit = {},
    onOpenP2pStatusDialog: () -> Unit = {},
    onOpenCalls: () -> Unit = {},
    onOpenAbout: () -> Unit = {},
    onOpenDeveloperInfo: () -> Unit = {},
    onOpenLicenses: () -> Unit = {},
    onOpenBackup: () -> Unit = {},
    onOpenBlockedUsers: () -> Unit = {},
    onOpenWhatsNew: () -> Unit = {},
    // The clone row's action — opens the confirmation in the stateful wrapper, never the wipe itself.
    onSignOut: () -> Unit = {},
    // Whether the Internet-relay plane is introduced at all in this build. A parameter rather than a
    // bare BuildConfig read so the hidden case is previewable and testable; see app/build.gradle.kts.
    showInternetRelays: Boolean = BuildConfig.INTERNET_PLANE,
    // Same, for the LoRa plane.
    showLoraRadio: Boolean = BuildConfig.LORA_PLANE,
    // Same, for calls (experimental): only a build that wires live calls or speech (`CALL_SETTINGS_WIRED`) has a Calls
    // screen.
    showCalls: Boolean = CALL_SETTINGS_WIRED,
    // Whether the platform can do wallpaper colours at all (API 31+). A parameter for the same reason as
    // the two above: the hidden case stays previewable and testable rather than depending on the device.
    showDynamicColor: Boolean = DYNAMIC_COLOR_SUPPORTED,
    // Same, for the platform's per-app night mode — a different fact that happens to carry the same
    // API level; see ui/theme/ThemeMode.kt.
    showThemeMode: Boolean = THEME_MODE_SUPPORTED,
    // Whether this phone has Wi-Fi Aware at all, so the Wi-Fi Aware switch shows only where there is a plane to switch.
    wifiAware: Boolean = rememberWifiAwareSupported(),
    // Whether low-power mode is offered (`LOW_POWER_OFFERED`, false since GitHub #44): its row stays in the code.
    showLowPower: Boolean = LOW_POWER_OFFERED,
    onAllowBattery: () -> Unit,
    onOpenBatterySettings: () -> Unit = {},
    // Who else holds this phone's switches (a Family Link parent, an administrator). Read in the stateful
    // wrapper like `battery`, so the preview and the content test can show either phone.
    supervision: DeviceSupervision = DeviceSupervision.None,
    // Android's "Pause app activity if unused" switch, read the same way; null where the platform has none.
    unusedPause: UnusedAppPause? = null,
    onOpenUnusedPauseSettings: () -> Unit = {},
) {
    var menuOpen by remember { mutableStateOf(false) }
    Scaffold(
        modifier = Modifier.testTag("screen_settings"),
        topBar = {
            TopAppBar(
                title = { BarTitle(stringResource(R.string.settings_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
                // Blocked users, What's new, About and the licenses list live behind the overflow rather than as rows:
                // none is a setting, and the column below is for things that change how Knit behaves.
                actions = {
                    Box {
                        IconButton(
                            onClick = { menuOpen = true },
                            modifier = Modifier.size(48.dp).testTag("settings_menu"),
                        ) {
                            Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.chat_more_options))
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.blocked_users_title)) },
                                leadingIcon = { Icon(Icons.Filled.Block, contentDescription = null) },
                                onClick = {
                                    menuOpen = false
                                    onOpenBlockedUsers()
                                },
                                modifier = Modifier.testTag("settings_menu_blocked"),
                            )
                            // Where the announcements stay once the chat list's card has gone.
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.settings_menu_whats_new)) },
                                leadingIcon = { Icon(Icons.Outlined.NewReleases, contentDescription = null) },
                                onClick = {
                                    menuOpen = false
                                    onOpenWhatsNew()
                                },
                                modifier = Modifier.testTag("settings_menu_whats_new"),
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.settings_menu_about)) },
                                leadingIcon = { Icon(Icons.Outlined.Info, contentDescription = null) },
                                onClick = {
                                    menuOpen = false
                                    onOpenAbout()
                                },
                                modifier = Modifier.testTag("settings_menu_about"),
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.settings_menu_licenses)) },
                                leadingIcon = { Icon(Icons.AutoMirrored.Outlined.Article, contentDescription = null) },
                                onClick = {
                                    menuOpen = false
                                    onOpenLicenses()
                                },
                                modifier = Modifier.testTag("settings_menu_licenses"),
                            )
                        }
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            ProfileHeaderRow(header = form.header, onClick = onOpenProfile)

            // First, above every switch: an identity on two phones is the most consequential thing this
            // screen can say, and the row goes with the chat list's banner.
            if (form.cloneVisible) {
                CloneNoticeRow(onClick = onSignOut)
            }

            // Card 1: Chats & Appearance
            SettingsSectionCard {
                NavigatingRow(
                    title = stringResource(R.string.settings_chats_title),
                    subtitle = stringResource(R.string.settings_chats_subtitle),
                    onClick = onOpenChats,
                    modifier = Modifier.testTag("settings_chats"),
                    leadingIcon = Icons.Outlined.ChatBubbleOutline,
                )

                if (showThemeMode) {
                    SettingsCardDivider()
                    ThemeModeRow(
                        selected = form.themeMode,
                        onSelect = onSelectThemeMode,
                        modifier = Modifier.testTag("settings_theme_mode"),
                    )
                }

                if (showDynamicColor) {
                    SettingsCardDivider()
                    ToggleRow(
                        title = stringResource(R.string.settings_dynamic_color_title),
                        subtitle = stringResource(R.string.settings_dynamic_color_subtitle),
                        enabled = form.dynamicColor,
                        onToggle = onToggleDynamicColor,
                        modifier = Modifier.testTag("settings_dynamic_color"),
                        leadingIcon = Icons.Outlined.Palette,
                    )
                }

                SettingsCardDivider()
                ToggleRow(
                    title = stringResource(R.string.settings_liquid_glass_title),
                    subtitle = stringResource(R.string.settings_liquid_glass_subtitle),
                    enabled = form.liquidGlass,
                    onToggle = onToggleLiquidGlass,
                    modifier = Modifier.testTag("settings_liquid_glass"),
                    leadingIcon = Icons.Outlined.AutoAwesome,
                )
                SettingsCardDivider()
                ToggleRow(
                    title = stringResource(R.string.settings_auto_download_updates_title),
                    subtitle = stringResource(R.string.settings_auto_download_updates_subtitle),
                    enabled = form.autoDownloadUpdates,
                    onToggle = onToggleAutoDownloadUpdates,
                    modifier = Modifier.testTag("settings_auto_download_updates"),
                    leadingIcon = Icons.Outlined.SystemUpdate,
                )

                if (form.p2pUpdateState.phase != P2pUpdatePhase.IDLE && form.p2pUpdateState.phase != P2pUpdatePhase.FAILED) {
                    SettingsCardDivider()
                    P2pUpdateProgressRow(
                        state = form.p2pUpdateState,
                        onInstallClick = onInstallReadyUpdate,
                    )
                }
                SettingsCardDivider()
                val isEnAdv = AppLocaleManager.getLanguage(LocalContext.current) == AppLocaleManager.LANG_EN
                NavigatingRow(
                    title = if (isEnAdv) "P2P Update Distribution Status" else "حالة توزيع التحديثات P2P",
                    subtitle =
                        if (isEnAdv) {
                            "View installed version, verified chunks, and peer status"
                        } else {
                            "عرض الإصدار المثبّت وحالة الحزم والأقران"
                        },
                    onClick = onOpenP2pStatusDialog,
                    modifier = Modifier.testTag("settings_p2p_update_status"),
                    leadingIcon = Icons.Outlined.SystemUpdate,
                )
            }

            // Card 2: Connectivity & Radios (Wavon Mesh, Relays, LoRa, Diagnostics, Wi-Fi Aware)
            run {
                val isEnMesh = AppLocaleManager.getLanguage(LocalContext.current) == AppLocaleManager.LANG_EN
                SettingsSectionCard {
                    var hasPrev = false
                    if (showCalls) {
                        CallsRow(summary = form.calls, onClick = onOpenCalls)
                        hasPrev = true
                    }
                    if (showInternetRelays) {
                        if (hasPrev) SettingsCardDivider()
                        InternetRelayRow(summary = form.relay, onClick = onOpenRelays)
                        hasPrev = true
                    }
                    if (showLoraRadio) {
                        if (hasPrev) SettingsCardDivider()
                        LoraRadioRow(summary = form.lora, onClick = onOpenLora)
                        hasPrev = true
                    }
                    if (hasPrev) SettingsCardDivider()
                    NavigatingRow(
                        title = if (isEnMesh) "Your Mesh" else "حالة شبكتك",
                        subtitle =
                            if (isEnMesh) {
                                "Overview of nearby peers and mesh routing"
                            } else {
                                "نظرة عامة على الأجهزة المتصلة والتوجيه"
                            },
                        onClick = onOpenYourMesh,
                        modifier = Modifier.testTag("settings_your_mesh"),
                        leadingIcon = Icons.Outlined.Wifi,
                    )
                    SettingsCardDivider()
                    NavigatingRow(
                        title = if (isEnMesh) "Radio & Network Diagnostics" else "تشخيص الراديو والشبكة",
                        subtitle =
                            if (isEnMesh) {
                                "Inspect Bluetooth, Wi-Fi state, and logs"
                            } else {
                                "فحص حالة البلوتوث وWi-Fi والسجلات"
                            },
                        onClick = onOpenDiagnostics,
                        modifier = Modifier.testTag("settings_diagnostics"),
                        leadingIcon = Icons.Outlined.Info,
                    )
                    hasPrev = true
                    if (wifiAware) {
                        if (hasPrev) SettingsCardDivider()
                        ToggleRow(
                            title = stringResource(R.string.settings_wifi_aware_title),
                            subtitle =
                                stringResource(
                                    if (form.wifiAwareOn) R.string.settings_wifi_aware_subtitle_on else R.string.settings_wifi_aware_subtitle_off,
                                ),
                            enabled = form.wifiAwareOn,
                            onToggle = onToggleWifiAware,
                            modifier = Modifier.testTag("settings_wifi_aware"),
                            leadingIcon = Icons.Outlined.Wifi,
                        )
                        hasPrev = true
                    }
                    if (showLowPower) {
                        if (hasPrev) SettingsCardDivider()
                        ToggleRow(
                            title = stringResource(R.string.settings_low_power_title),
                            subtitle = lowPowerSubtitle(form.lowPower),
                            enabled = form.lowPower.switchOn,
                            onToggle = onToggleLowPower,
                            modifier = Modifier.testTag("settings_low_power"),
                            leadingIcon = Icons.Outlined.BatterySaver,
                        )
                    }
                }
            }

            // Card 3: Data & Sharing
            SettingsSectionCard {
                NavigatingRow(
                    title = stringResource(R.string.settings_backup_title),
                    subtitle = stringResource(R.string.settings_backup_subtitle),
                    onClick = onOpenBackup,
                    modifier = Modifier.testTag("settings_backup"),
                    leadingIcon = Icons.Outlined.Backup,
                )
                SettingsCardDivider()
                ShareKnitRow(
                    preparing = preparingShare,
                    onClick = onShareApp,
                    modifier = Modifier.testTag("settings_share_app"),
                )
            }

            // Card 4: Battery & Device Health
            SettingsSectionCard {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    BatteryOptimizationRow(battery = battery, onAllow = onAllowBattery, onOpenSettings = onOpenBatterySettings)
                    if (unusedPause != null) {
                        SettingsCardDivider()
                        UnusedAppPauseRow(unusedPause = unusedPause, onOpenSettings = onOpenUnusedPauseSettings)
                    }
                    if (supervision != DeviceSupervision.None) {
                        SettingsCardDivider()
                        SupervisionRow(supervision = supervision)
                    }
                }
            }

            // Card 5: App & Developer Info (Native Jetpack Compose screen)
            SettingsSectionCard {
                NavigatingRow(
                    title = stringResource(R.string.settings_app_and_dev_info_title),
                    subtitle = stringResource(R.string.settings_app_and_dev_info_subtitle),
                    onClick = onOpenDeveloperInfo,
                    modifier = Modifier.testTag("settings_developer_info"),
                    leadingIcon = Icons.Outlined.Info,
                )
            }
        }
    }
}

@Composable
private fun ShareKnitRow(
    preparing: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .clickable(enabled = !preparing, onClick = onClick, role = Role.Button)
                .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SettingsLeadingIconBadge(icon = Icons.Outlined.Share)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.settings_share_app_title),
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                text =
                    stringResource(
                        if (preparing) R.string.share_app_preparing else R.string.settings_share_app_subtitle,
                    ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (preparing) {
            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
        } else {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * You, at the top of Settings: photo, name, alias, and a chevron into the profile editor. One tap target
 * carrying its own name, so a screen reader announces the person rather than an unlabelled row of parts.
 */
@Composable
private fun ProfileHeaderRow(
    header: ProfileHeader,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
    ) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick, role = Role.Button)
                .padding(horizontal = 14.dp, vertical = 12.dp)
                .testTag("settings_profile_row"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(
            avatarHash = header.avatarHash,
            name = header.name,
            nodeId = header.nodeId,
            size = 56.dp,
            textStyle = MaterialTheme.typography.titleLarge,
            // Decorative: the row carries the accessible name, and tapping it does the same thing.
            contentDescription = null,
        )
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            PeerNameText(
                text = header.name,
                discriminator = null,
                nodeId = header.nodeId,
                style = MaterialTheme.typography.titleMedium,
            )
            header.alias?.let { alias ->
                Text(
                    text = stringResource(R.string.profile_alias, alias),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    }
}

/** The light/dark choice: the theme's [ChoiceRow]. */
@Composable
private fun ThemeModeRow(
    selected: ThemeMode,
    onSelect: (ThemeMode) -> Unit,
    modifier: Modifier = Modifier,
) = ChoiceRow(
    title = stringResource(R.string.settings_theme_title),
    subtitle = stringResource(R.string.settings_theme_subtitle),
    choices = THEME_MODES,
    selected = selected,
    onSelect = onSelect,
    modifier = modifier,
    leadingIcon = Icons.Outlined.DarkMode,
)

/** The three choices in the order they read, each with the string that names it. */
private val THEME_MODES =
    listOf(
        ThemeMode.System to R.string.settings_theme_system,
        ThemeMode.Light to R.string.settings_theme_light,
        ThemeMode.Dark to R.string.settings_theme_dark,
    )

/**
 * Entry point to the Internet (spool) plane's own screen, with its current state as the subtitle.
 *
 * A navigating row rather than the switch it used to be: the switch alone was `BuildConfig.DEBUG`-gated,
 * because the app seeds a default relay and a release user who could enable the plane but not edit the
 * list would be stuck with an endpoint they could not remove. The editor lives behind this row, which is
 * what makes the control shippable.
 */
@Composable
private fun InternetRelayRow(
    summary: RelaySummary,
    onClick: () -> Unit,
) {
    // "None added" and "none in use" both mean nothing crosses the plane, but they ask different things
    // of the user — add a relay, or switch one back on — so the empty list keeps its own line.
    val subtitle =
        when {
            !summary.enabled -> stringResource(R.string.relays_summary_off)
            summary.configured == 0 -> stringResource(R.string.relays_summary_none)
            summary.active == 0 -> stringResource(R.string.relays_summary_none_active)
            else -> stringResource(R.string.relays_summary_on, summary.connected, summary.active)
        }
    NavigatingRow(
        title = stringResource(R.string.relays_title),
        subtitle = subtitle,
        onClick = onClick,
        modifier = Modifier.testTag("settings_relays"),
    )
}

/** Entry point to the Calls screen (docs/VOICE_CALLS.md §3.14): whose servers a call uses, and relay-all. */
@Composable
private fun CallsRow(
    summary: CallsSummary,
    onClick: () -> Unit,
) {
    val servers =
        stringResource(
            when {
                summary.ownStun && summary.ownTurn -> R.string.settings_calls_summary_own_both
                summary.ownTurn -> R.string.settings_calls_summary_own_turn
                summary.ownStun -> R.string.settings_calls_summary_own_stun
                else -> R.string.settings_calls_summary_relays
            },
        )
    NavigatingRow(
        title = stringResource(R.string.settings_calls_title),
        subtitle =
            when {
                summary.refusesAll -> stringResource(R.string.settings_calls_summary_none)

                summary.refusesLive -> stringResource(R.string.settings_calls_summary_no_live)

                summary.refusesWalkie -> stringResource(R.string.settings_calls_summary_no_walkie)

                // A build with mesh calls alone uses no servers to name.
                !summary.live -> stringResource(R.string.settings_calls_summary_walkie)

                summary.relayAll -> stringResource(R.string.settings_calls_summary_relayed, servers)

                else -> servers
            },
        onClick = onClick,
        modifier = Modifier.testTag("settings_calls"),
    )
}

/** Entry point to the LoRa radio screen, with its current state as the subtitle. */
@Composable
private fun LoraRadioRow(
    summary: LoraSummary,
    onClick: () -> Unit,
) {
    val subtitle =
        when {
            !summary.enabled -> {
                stringResource(R.string.lora_summary_off)
            }

            summary.plane == LoraPlane.Live && summary.boardName != null -> {
                loraConnectedSubtitle(summary.boardName, summary.battery)
            }

            summary.boardName != null -> {
                stringResource(R.string.lora_summary_disconnected, summary.boardName)
            }

            else -> {
                stringResource(R.string.lora_summary_connecting)
            }
        }
    NavigatingRow(
        title = stringResource(R.string.lora_title),
        subtitle = subtitle,
        onClick = onClick,
        modifier = Modifier.testTag("settings_lora"),
    )
}

/**
 * The "also active on another phone" row (ADR 2026-09.ypcc): the screen's one danger row, in the chat-list
 * banner's colours, whose tap is "Sign out here". Not a [NavigatingRow] — it leads to a confirmation, not a screen.
 */
@Composable
private fun CloneNoticeRow(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        tonalElevation = 3.dp,
        modifier = modifier.fillMaxWidth().testTag("settings_clone_row"),
    ) {
        // The action's label moves under the message, at the end, when a longer language would squeeze the message.
        AdaptiveRow(
            modifier =
                Modifier
                    .clickable(onClick = onClick, role = Role.Button)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            stackedAtEnd = true,
            trailing = {
                Text(
                    text = stringResource(R.string.chatlist_clone_banner_action),
                    style = MaterialTheme.typography.labelLarge,
                )
            },
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.PhonelinkErase, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(
                        text = stringResource(R.string.settings_clone_title),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = stringResource(R.string.settings_clone_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
    }
}

/**
 * What low-power mode is doing now (ADR 2026-10.d44b). The switch shows the user's own choice, so the subtitle says
 * when the posture differs from it: Battery Saver holding it on with the switch off, or the charger holding it off
 * with the switch on.
 */
@Composable
private fun lowPowerSubtitle(summary: LowPowerSummary): String =
    when {
        summary.switchOn && summary.reason == null -> {
            stringResource(R.string.settings_low_power_subtitle_charging)
        }

        !summary.switchOn && summary.reason == LowPowerReason.BATTERY_SAVER -> {
            stringResource(R.string.settings_low_power_subtitle_saver)
        }

        else -> {
            stringResource(R.string.settings_low_power_subtitle)
        }
    }

/** "On · <board> · connected", with the board's battery appended once it has reported one. */
@Composable
private fun loraConnectedSubtitle(
    boardName: String,
    battery: BoardBattery?,
): String =
    when {
        battery == null -> stringResource(R.string.lora_summary_connected, boardName)
        battery.percent != null -> stringResource(R.string.lora_summary_connected_battery, boardName, battery.percent)
        else -> stringResource(R.string.lora_summary_connected_powered, boardName)
    }

/**
 * The app's battery position and what it means for the mesh, with the one action that can move it:
 * the exemption prompt from Optimized, the app-info page from Restricted (no prompt of ours lifts that one —
 * ADR 2026-09.f69x is what a Restricted install used to crash on).
 */
@Composable
private fun BatteryOptimizationRow(
    battery: BackgroundBattery,
    onAllow: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp).testTag("settings_battery"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text =
                stringResource(
                    when (battery) {
                        BackgroundBattery.Unrestricted -> R.string.battery_allowed
                        BackgroundBattery.Optimized -> R.string.battery_optimized
                        BackgroundBattery.Restricted -> R.string.battery_restricted
                    },
                ),
            style = MaterialTheme.typography.bodySmall,
            color =
                if (battery == BackgroundBattery.Restricted) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            textAlign = TextAlign.Center,
        )
        when (battery) {
            BackgroundBattery.Unrestricted -> {
                // Nothing to press: the quiet state.
            }

            BackgroundBattery.Optimized -> {
                TextButton(onClick = onAllow, modifier = Modifier.testTag("settings_battery_allow")) {
                    Text(stringResource(R.string.battery_allow_button))
                }
            }

            BackgroundBattery.Restricted -> {
                TextButton(onClick = onOpenSettings, modifier = Modifier.testTag("settings_battery_settings")) {
                    Text(stringResource(R.string.action_open_settings))
                }
            }
        }
    }
}

/**
 * Android's "Pause app activity if unused" switch and what it means for the grants, in the battery row's
 * shape: a status line, and "Open settings" while the switch is on — no prompt of ours flips it, and its
 * default is not a fault, so the line keeps the quiet colour. Absent where the platform has no switch.
 */
@Composable
private fun UnusedAppPauseRow(
    unusedPause: UnusedAppPause?,
    onOpenSettings: () -> Unit,
) {
    if (unusedPause == null) return
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp).testTag("settings_unused"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text =
                stringResource(
                    when (unusedPause) {
                        UnusedAppPause.Off -> R.string.unused_pause_off
                        UnusedAppPause.On -> R.string.unused_pause_on
                    },
                ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (unusedPause == UnusedAppPause.On) {
            TextButton(onClick = onOpenSettings, modifier = Modifier.testTag("settings_unused_settings")) {
                Text(stringResource(R.string.action_open_settings))
            }
        }
    }
}

/**
 * One quiet line on a phone somebody else administers — a Family Link parent, an organisation — saying so,
 * and what it means for Knit. Nothing to press: the switches it talks about live in the parent app or the
 * EMM, not in Settings. A plain consumer phone renders nothing here. ADR 2026-09.a8ud.
 */
@Composable
private fun SupervisionRow(supervision: DeviceSupervision) {
    val text =
        when (supervision) {
            DeviceSupervision.None -> return
            DeviceSupervision.FamilyLink -> R.string.settings_supervised_family_link
            DeviceSupervision.Managed -> R.string.settings_supervised_managed
        }
    Text(
        text = stringResource(text),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp).testTag("settings_supervised"),
    )
}

@Preview(showBackground = true)
@Composable
fun ToggleRowPreview() =
    KnitPreview {
        Column {
            ToggleRow(
                title = stringResource(R.string.settings_content_filtering_title),
                subtitle = stringResource(R.string.settings_content_filtering_subtitle),
                enabled = true,
                onToggle = {},
            )
            ToggleRow(
                title = stringResource(R.string.settings_dynamic_color_title),
                subtitle = stringResource(R.string.settings_dynamic_color_subtitle),
                enabled = false,
                onToggle = {},
            )
        }
    }

@Preview(showBackground = true)
@Composable
fun ThemeModeRowPreview() =
    KnitPreview {
        Column {
            ThemeModeRow(selected = ThemeMode.System, onSelect = {})
            ThemeModeRow(selected = ThemeMode.Dark, onSelect = {})
        }
    }

@Preview(showBackground = true)
@Composable
fun BatteryOptimizationRowPreview() =
    KnitPreview {
        Column {
            BatteryOptimizationRow(battery = BackgroundBattery.Unrestricted, onAllow = {}, onOpenSettings = {})
            BatteryOptimizationRow(battery = BackgroundBattery.Optimized, onAllow = {}, onOpenSettings = {})
            BatteryOptimizationRow(battery = BackgroundBattery.Restricted, onAllow = {}, onOpenSettings = {})
        }
    }

@Preview(showBackground = true)
@Composable
fun SupervisionRowPreview() =
    KnitPreview {
        Column {
            SupervisionRow(supervision = DeviceSupervision.FamilyLink)
            SupervisionRow(supervision = DeviceSupervision.Managed)
        }
    }

@Preview(showBackground = true)
@Composable
fun SettingsScreenPreview() =
    KnitPreview {
        SettingsScreenContent(
            form =
                SettingsFormState(
                    header =
                        ProfileHeader(
                            name = "Ada Lovelace",
                            alias = "GentlyRustlingRabbit",
                        ),
                    relay = RelaySummary(enabled = true, configured = 2, active = 2, connected = 1),
                    lora = LoraSummary(enabled = true, boardName = "Meshtastic_1a2b", plane = LoraPlane.Live),
                ),
            battery = BackgroundBattery.Optimized,
            onBack = {},
            onOpenRelays = {},
            onAllowBattery = {},
            // The screen a shipped build shows: it has no calls (`CALL_SETTINGS_WIRED` off), and so no Calls row.
            showCalls = false,
        )
    }

// The identity was seen on another phone (ADR 2026-09.ypcc): the sign-out row leads the column.
@Preview(showBackground = true)
@Composable
fun SettingsScreenClonePreview() =
    KnitPreview {
        SettingsScreenContent(
            form = SettingsFormState(header = ProfileHeader(name = "Ada Lovelace", alias = "GentlyRustlingRabbit"), cloneVisible = true),
            battery = BackgroundBattery.Unrestricted,
            onBack = {},
            onOpenRelays = {},
            onAllowBattery = {},
            showCalls = false,
        )
    }

// A fresh install: no name yet, so the header falls back to the generated alias — and drops the alias line
// under it, which would otherwise print the same word twice. Both planes are off.
@Preview(showBackground = true)
@Composable
fun SettingsScreenNewUserPreview() =
    KnitPreview {
        SettingsScreenContent(
            form = SettingsFormState(header = ProfileHeader(name = "GentlyRustlingRabbit")),
            battery = BackgroundBattery.Unrestricted,
            onBack = {},
            onOpenRelays = {},
            onAllowBattery = {},
            showCalls = false,
        )
    }

@Composable
private fun P2pUpdateProgressRow(
    state: P2pUpdateState,
    onInstallClick: () -> Unit,
) {
    val label =
        when (state.phase) {
            P2pUpdatePhase.DOWNLOADING, P2pUpdatePhase.DISCOVERED ->
                stringResource(R.string.settings_p2p_update_status_downloading, state.targetVersionName, state.progressPercent)
            P2pUpdatePhase.WAITING_FOR_PEER ->
                stringResource(R.string.settings_p2p_update_status_waiting, state.targetVersionName, state.progressPercent)
            P2pUpdatePhase.PAUSED_AUTO_OFF ->
                stringResource(R.string.settings_p2p_update_status_paused, state.targetVersionName, state.progressPercent)
            P2pUpdatePhase.VERIFYING ->
                stringResource(R.string.settings_p2p_update_status_verifying)
            P2pUpdatePhase.READY_TO_INSTALL ->
                stringResource(R.string.settings_p2p_update_status_ready, state.targetVersionName)
            else -> ""
        }
    val transportBadge =
        when (state.activeTransport) {
            P2pUpdateTransportKind.SOFTAP_LAN -> "Wi-Fi / Hotspot"
            P2pUpdateTransportKind.WIFI_DIRECT -> "Wi-Fi Direct"
            P2pUpdateTransportKind.MESH_BLUETOOTH -> "Bluetooth Mesh"
            P2pUpdateTransportKind.NONE -> ""
        }
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .testTag("settings_p2p_update_progress")
                .clickable(enabled = state.phase == P2pUpdatePhase.READY_TO_INSTALL, onClick = onInstallClick)
                .padding(horizontal = 20.dp, vertical = 10.dp),
    ) {
        Text(
            text = if (transportBadge.isNotEmpty()) "$label ($transportBadge)" else label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        if (state.phase == P2pUpdatePhase.DOWNLOADING || state.phase == P2pUpdatePhase.WAITING_FOR_PEER || state.phase == P2pUpdatePhase.PAUSED_AUTO_OFF) {
            LinearProgressIndicator(
                progress = { (state.progressPercent.coerceIn(0, 100)) / 100f },
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            )
        }
    }
}
