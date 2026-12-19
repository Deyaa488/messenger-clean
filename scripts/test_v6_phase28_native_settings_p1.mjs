#!/usr/bin/env node
/**
 * Phase 1 Verification Suite: Native Settings Migration (Storage, ViewModel, Feature Flag, Bridge & WebView Sync)
 */
import fs from 'node:fs';
import assert from 'node:assert/strict';
import vm from 'node:vm';

const read = (p) => fs.readFileSync(p, 'utf8');

console.log('=== Phase 28 (Native Settings Phase 1): Storage, ViewModel, Feature Flag & Sync ===');

// 1. Temporary Feature Flag file
const flagSrc = read('app/src/main/java/app/getknit/knit/data/settings/NativeSettingsFeatureFlag.kt');
assert(flagSrc.includes('object NativeSettingsFeatureFlag'), 'NativeSettingsFeatureFlag object missing');
assert(flagSrc.includes('const val DEFAULT_ENABLED: Boolean = false'), 'DEFAULT_ENABLED must stay false until Phase 4');
assert(flagSrc.includes('fun isEnabled(context: Context): Boolean'), 'isEnabled missing');
assert(flagSrc.includes('TEMPORARY'), 'TEMPORARY removal notice missing');
console.log('  PASS: 1. Temporary NativeSettingsFeatureFlag exists with safe default=false');

// 2. AppUiPrefsStore
const storeSrc = read('app/src/main/java/app/getknit/knit/data/settings/AppUiPrefsStore.kt');
assert(storeSrc.includes('@Immutable\ndata class AppUiPrefs'), '@Immutable AppUiPrefs missing');
for (const key of [
  'theme', 'amoledMode', 'liquidGlass', 'language',
  'privacyScreenEnabled', 'privacyPhrase', 'swipeBack', 'sound', 'sendOnEnter',
  'tinyScale', 'tinyOpacity', 'lightWallpaperMode', 'lightWallpaperPath',
  'darkWallpaperMode', 'darkWallpaperPath', 'devUnlocked', 'migratedFromWebV1',
]) {
  assert(storeSrc.includes(`val ${key}:`), `AppUiPrefs missing field: ${key}`);
}
assert(storeSrc.includes('fun migrateFromWebOnce(payloadJson: String): Boolean'), 'migrateFromWebOnce missing');
assert(storeSrc.includes('fun toWebSyncJson(): String'), 'toWebSyncJson missing');
assert(storeSrc.includes('writeWallpaperAtomically'), 'atomic wallpaper persistence missing');
assert(!storeSrc.includes('parsed.devUnlocked'), 'Security violation: migrateFromWebOnce must NEVER trust devUnlocked from JS');
console.log('  PASS: 2. AppUiPrefsStore covers all 17 fields, atomic wallpapers, and devUnlocked security gate');

// 3. AppSettingsViewModel
const vmSrc = read('app/src/main/java/app/getknit/knit/ui/settings/AppSettingsViewModel.kt');
assert(vmSrc.includes('@Immutable\ndata class AppSettingsUiState'), '@Immutable AppSettingsUiState missing');
assert(vmSrc.includes('fun onDarkModeButtonTapped()'), '5-tap dark mode trigger missing');
assert(vmSrc.includes('DEV_TAP_REQUIRED_COUNT = 5'), 'DEV_TAP_REQUIRED_COUNT = 5 missing');
assert(vmSrc.includes('AdminAuthorityPolicy.verifyDeveloperSecret(secret)'), 'AdminAuthorityPolicy verification missing');
assert(!vmSrc.includes('import kotlinx.coroutines.flow.MutableStateFlow'), 'Unused MutableStateFlow import found');
console.log('  PASS: 3. AppSettingsViewModel implements UDF StateFlow + 5-tap dev trigger + clean imports');

// 4. Koin DI wiring
const appMod = read('app/src/main/java/app/getknit/knit/di/AppModule.kt');
const uiMod = read('app/src/main/java/app/getknit/knit/di/UiModule.kt');
assert(appMod.includes('AppUiPrefsStore.getInstance(androidContext())'), 'AppUiPrefsStore not registered in AppModule');
assert(uiMod.includes('viewModel { AppSettingsViewModel(get(), get(), getOrNull()) }'), 'AppSettingsViewModel not registered in UiModule');
console.log('  PASS: 4. Koin DI registers AppUiPrefsStore and AppSettingsViewModel');

// 5. KnitBridge wiring
const bridgeSrc = read('app/src/main/java/app/getknit/knit/ui/custom/KnitBridge.kt');
for (const method of [
  'fun isNativeSettingsEnabled(): Boolean',
  'fun openAppSettings()',
  'fun isWebSettingsMigrated(): Boolean',
  'fun migrateWebSettingsOnce(payloadJson: String): Boolean',
  'fun pushAppUiSettingsToJs()',
]) {
  assert(bridgeSrc.includes(method), `KnitBridge missing: ${method}`);
}
assert(bridgeSrc.includes('appUiPrefsStore.state.drop(1).collect'), 'KnitBridge not observing appUiPrefsStore.state');
assert(bridgeSrc.includes('window.KnitBridge.onNativeSettingsChanged'), 'KnitBridge not pushing onNativeSettingsChanged');
console.log('  PASS: 5. KnitBridge exposes migration, feature flag, navigation, and live pushAppUiSettingsToJs');

// 6. index.html JS syntax check & presence of sync + migration + intact #settingsModal
const html = read('app/src/main/assets/web/index.html');
assert(html.includes('id="settingsModal"'), '#settingsModal must stay intact in Phase 1');
assert(html.includes('onNativeSettingsChanged: function(raw)'), 'onNativeSettingsChanged missing in index.html');
assert(html.includes('function migrateWebSettingsToNativeOnce()'), 'migrateWebSettingsToNativeOnce missing in index.html');
assert(html.includes('window._applyWebLanguage = applyWebLanguage;'), 'window._applyWebLanguage not exposed');
assert(html.includes('wavon_privacy_screen_enabled_v1'), 'privacy screen key missing');
assert(html.includes('wavon_privacy_screen_phrase_v1'), 'privacy phrase key missing');

// Validate JS syntax of every inline <script> block in index.html
const scriptRegex = /<script(?:\s[^>]*)?>([\s\S]*?)<\/script>/gi;
let match;
let scriptCount = 0;
while ((match = scriptRegex.exec(html)) !== null) {
  const code = match[1].trim();
  if (!code) continue;
  scriptCount++;
  new vm.Script(code, { filename: `index.html#script-${scriptCount}` });
}
assert(scriptCount >= 5, `Expected >=5 script blocks, found ${scriptCount}`);
console.log(`  PASS: 6. All ${scriptCount} inline <script> blocks in index.html parse with 0 JS syntax errors`);

console.log('ALL PHASE 28 (PHASE 1) STATIC CHECKS PASSED!');
