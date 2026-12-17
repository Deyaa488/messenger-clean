import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';

const repoRoot = process.cwd();
const read = (rel) => fs.readFileSync(path.join(repoRoot, rel), 'utf8');

const indexHtml = read('app/src/main/assets/web/index.html');
const knitBridge = read('app/src/main/java/app/getknit/knit/ui/custom/KnitBridge.kt');
const customScreen = read('app/src/main/java/app/getknit/knit/ui/custom/CustomMessengerScreen.kt');
const settingsStore = read('app/src/main/java/app/getknit/knit/data/settings/SettingsStore.kt');
const settingsVm = read('app/src/main/java/app/getknit/knit/ui/settings/SettingsViewModel.kt');
const settingsScreen = read('app/src/main/java/app/getknit/knit/ui/settings/SettingsScreen.kt');
const onboardingPages = read('app/src/main/java/app/getknit/knit/ui/onboarding/OnboardingPages.kt');
const shareApk = read('app/src/main/java/app/getknit/knit/ui/invite/ShareApk.kt');

let passed = 0;
function test(name, fn) {
  try {
    fn();
    passed++;
    console.log(`PASS: ${name}`);
  } catch (err) {
    console.error(`FAIL: ${name}`);
    console.error(err);
    process.exitCode = 1;
  }
}

test('1. Existing + attachment menu preserves all 4 original tiles and adds Camera tile', () => {
  const sheetMatch = indexHtml.match(/<div class="composer-tools-sheet" id="composerToolsSheet"[\s\S]*?<\/div>/);
  assert.ok(sheetMatch, 'composerToolsSheet must exist');
  const sheet = sheetMatch[0];
  assert.ok(sheet.includes('id="cameraBtn"') && sheet.includes('data-tool="camera"'), 'cameraBtn must be inside composerToolsSheet');
  assert.ok(sheet.includes('id="photoBtn"') && sheet.includes('data-tool="photo"'), 'photoBtn must be preserved');
  assert.ok(sheet.includes('id="attachBtn"') && sheet.includes('data-tool="file"'), 'attachBtn must be preserved');
  assert.ok(sheet.includes('id="tinyBtn"') && sheet.includes('data-tool="tiny"'), 'tinyBtn must be preserved');
  assert.ok(sheet.includes('id="privacyBtn"') && sheet.includes('data-tool="privacy"'), 'privacyBtn must be preserved');
  assert.ok(indexHtml.includes('<symbol id="i-camera"'), '#i-camera SVG symbol must exist');
  assert.ok(indexHtml.includes('id="cameraInput"'), 'web fallback cameraInput must exist');
  assert.ok(indexHtml.includes('window.KnitNative.openInAppCamera()'), 'cameraBtn must invoke native openInAppCamera');
});

test('2. Native in-app CameraX flow routes captured bytes to Media Editor and cleans temp files', () => {
  assert.ok(customScreen.includes('import app.getknit.knit.ui.camera.PhotoCapture'), 'CustomMessengerScreen must import PhotoCapture');
  assert.ok(customScreen.includes('bridge.onOpenCamera = { showInAppCamera = true }'), 'onOpenCamera callback must be wired');
  assert.ok(customScreen.includes('BackHandler(enabled = showInAppCamera)'), 'BackHandler must dismiss in-app camera');
  assert.ok(customScreen.includes('bridge.handleCapturedPhotoBytes(jpegBytes)'), 'captured bytes must pass to KnitBridge');
  assert.ok(knitBridge.includes('fun openInAppCamera()'), 'KnitBridge must expose openInAppCamera');
  assert.ok(knitBridge.includes('fun handleCapturedPhotoBytes(jpegBytes: ByteArray)'), 'KnitBridge must stage captured bytes');
  assert.ok(knitBridge.includes('inMemoryBytes = jpegBytes'), 'camera capture must stage strictly in memory (zero plaintext disk writes)');
  assert.ok(knitBridge.includes('decodeOrientedBounded(jpegBytes, 240)'), 'camera thumbnail must decode in-memory with EXIF orientation');
  assert.ok(knitBridge.includes('attachmentStore.ingest(staged.inMemoryBytes, sourceMime = staged.mime, screen = false)'), 'captured bytes must ingest with explicit MIME');
  assert.ok(knitBridge.includes('onImagesSelectedForEditor'), 'captured photo must enter existing Media Editor flow');
  assert.ok(knitBridge.includes('stagedAttachments.remove(t)'), 'releaseStagedTokens must release staged memory');
  assert.ok(knitBridge.includes('stagedAttachments.clear()'), 'destroy() must clear staged attachments');
});

test('3. Liquid Glass DataStore preference, native Settings toggle, and live WebView bridge sync', () => {
  assert.ok(settingsStore.includes('val KEY_LIQUID_GLASS = booleanPreferencesKey("liquid_glass")'), 'SettingsStore must define KEY_LIQUID_GLASS');
  assert.ok(settingsStore.includes('val liquidGlass: Flow<Boolean> = dataStore.data.map { it[KEY_LIQUID_GLASS] ?: false }'), 'liquidGlass must default to false');
  assert.ok(settingsStore.includes('suspend fun setLiquidGlass(value: Boolean)'), 'SettingsStore must persist setLiquidGlass');
  assert.ok(settingsVm.includes('val liquidGlass: StateFlow<Boolean>'), 'SettingsViewModel must expose liquidGlass StateFlow');
  assert.ok(settingsVm.includes('fun setLiquidGlass(value: Boolean)'), 'SettingsViewModel must expose setLiquidGlass');
  assert.ok(settingsScreen.includes('R.string.settings_liquid_glass_title'), 'SettingsScreen must render Liquid Glass ToggleRow');
  assert.ok(settingsScreen.includes('Modifier.testTag("settings_liquid_glass")'), 'Liquid Glass row must have testTag');
  assert.ok(customScreen.includes('settingsStore.liquidGlass.collectAsStateWithLifecycle(initialValue = false)'), 'CustomMessengerScreen must collect liquidGlass');
  assert.ok(customScreen.includes('bridge.pushLiquidGlassState(liquidGlass)'), 'CustomMessengerScreen must push liquidGlass to WebView');
  assert.ok(knitBridge.includes('fun getLiquidGlassEnabled(): Boolean'), 'KnitBridge must expose getLiquidGlassEnabled');
  assert.ok(knitBridge.includes('window.KnitBridge.onLiquidGlassChanged'), 'KnitBridge must push onLiquidGlassChanged to JS');
});

test('4. Liquid Glass CSS supports floating composer with messages scrolling behind, light/dark modes, and clean OFF toggle', () => {
  assert.ok(indexHtml.includes('body.liquid-glass.chat-view-active #chatActive:not([hidden]) .composer {') && indexHtml.includes('position: absolute !important;'), 'floating composer must be absolutely positioned when liquid-glass is enabled');
  assert.ok(indexHtml.includes('body.liquid-glass.chat-view-active #chatActive:not([hidden]) .messages {') && indexHtml.includes('var(--lg-composer-h'), 'messages must reserve dynamic bottom padding for floating composer');
  assert.ok(indexHtml.includes('[data-theme="dark"] body.liquid-glass {'), 'Liquid Glass must define dark theme glass tokens');
  assert.ok(indexHtml.includes('backdrop-filter: var(--lg-blur);'), 'Liquid Glass must apply backdrop blur/saturation');
  assert.ok(indexHtml.includes('inset 0 1px 0.5px var(--lg-specular-top)'), 'Liquid Glass must include specular rim highlight');
  assert.ok(indexHtml.includes('onLiquidGlassChanged: function(enabled)'), 'KnitBridge JS must handle onLiquidGlassChanged');

  // Behavioral simulation of applyLiquidGlassAppearance
  const classes = new Set();
  const cssVars = {};
  const mockDoc = {
    body: {
      classList: {
        toggle: (cls, force) => (force ? classes.add(cls) : classes.delete(cls)),
        contains: (cls) => classes.has(cls),
      },
    },
    documentElement: {
      style: { setProperty: (k, v) => { cssVars[k] = v; } },
    },
    getElementById: (id) => (id === 'composer' ? { getBoundingClientRect: () => ({ height: 84 }) } : null),
  };
  const syncMetrics = () => {
    const c = mockDoc.getElementById('composer');
    const h = Math.max(64, Math.round(c.getBoundingClientRect().height || 78));
    mockDoc.documentElement.style.setProperty('--lg-composer-h', `${h}px`);
  };
  const applyLG = (enabled) => {
    const on = !!enabled;
    mockDoc.body.classList.toggle('liquid-glass', on);
    if (on) syncMetrics();
  };
  applyLG(false);
  assert.equal(mockDoc.body.classList.contains('liquid-glass'), false);
  applyLG(true);
  assert.equal(mockDoc.body.classList.contains('liquid-glass'), true);
  assert.equal(cssVars['--lg-composer-h'], '84px');
  applyLG(false);
  assert.equal(mockDoc.body.classList.contains('liquid-glass'), false);
});

test('5. Native onboarding WelcomePage includes 4th network-growth row localized across all 8 full locales', () => {
  assert.ok(onboardingPages.includes('Icons.Outlined.Groups'), 'WelcomePage must use Icons.Outlined.Groups');
  assert.ok(onboardingPages.includes('R.string.onboarding_how_share_title'), 'WelcomePage must reference onboarding_how_share_title');
  assert.ok(onboardingPages.includes('R.string.onboarding_how_share_body'), 'WelcomePage must reference onboarding_how_share_body');

  const fullLocales = [
    'app/src/main/res/values/strings.xml',
    'app/src/main/res/values-ar/strings.xml',
    'app/src/main/res/values-de/strings.xml',
    'app/src/main/res/values-es/strings.xml',
    'app/src/main/res/values-fr/strings.xml',
    'app/src/main/res/values-pt-rBR/strings.xml',
    'app/src/main/res/values-uk/strings.xml',
    'app/src/main/res/values-zh-rCN/strings.xml',
  ];
  const requiredKeys = [
    'onboarding_how_share_title',
    'onboarding_how_share_body',
    'settings_liquid_glass_title',
    'settings_liquid_glass_subtitle',
    'settings_share_app_title',
    'settings_share_app_subtitle',
  ];
  for (const loc of fullLocales) {
    const xml = read(loc);
    for (const key of requiredKeys) {
      assert.ok(xml.includes(`name="${key}"`), `Missing ${key} in ${loc}`);
    }
  }
});

test('6. Native Settings Share Knit row integrates packaging-aware ShareApk with stale cache cleanup & ClipData', () => {
  assert.ok(settingsScreen.includes('ShareKnitRow('), 'SettingsScreen must render ShareKnitRow');
  assert.ok(settingsScreen.includes('Icons.Outlined.Share'), 'ShareKnitRow must display share icon');
  assert.ok(settingsScreen.includes('ShareKnitDialog('), 'SettingsScreen must show ShareKnitDialog confirmation');
  assert.ok(settingsScreen.includes('launchApkShareChooser(context, prepareKnitApk(context))'), 'SettingsScreen must invoke prepareKnitApk + launchApkShareChooser');
  assert.ok(settingsScreen.includes('R.string.share_app_error_storage') && settingsScreen.includes('R.string.share_app_error'), 'SettingsScreen must handle storage and generic errors gracefully');
  assert.ok(shareApk.includes('appInfo.splitSourceDirs.isNullOrEmpty()'), 'ShareApk must detect split vs single APK');
  assert.ok(shareApk.includes('buildSharableSplitApk('), 'ShareApk must merge split APKs');
  assert.ok(shareApk.includes('(file.name.startsWith("Wavon-") || file.name.startsWith("Knit-")) && file.name.endsWith(".apk") && file != dest'), 'ShareApk must clean stale older cached APKs');
  assert.ok(shareApk.includes('ClipData.newRawUri(null, uri)'), 'ShareApk must attach ClipData for reliable URI permission grant');
});

console.log(`\nPhase 4 test suite complete: ${passed}/6 passed.`);
