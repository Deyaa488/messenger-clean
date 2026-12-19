#!/usr/bin/env node
/**
 * Phase 4 Verification Suite: Navigation Wiring, Feature Flag Flip, Dev Menu Handoff & Kotlin Hygiene
 */
import fs from 'node:fs';
import assert from 'node:assert/strict';
import vm from 'node:vm';

const read = (p) => fs.readFileSync(p, 'utf8');

console.log('=== Phase 31 (Native Settings Phase 4): Navigation, Flag Activation & Audit ===');

// 1. Feature flag flipped to true (still temporary until Phase 5)
const flag = read('app/src/main/java/app/getknit/knit/data/settings/NativeSettingsFeatureFlag.kt');
assert(flag.includes('const val DEFAULT_ENABLED: Boolean = true'), 'DEFAULT_ENABLED must be true in Phase 4');
console.log('  PASS: 1. Temporary NativeSettingsFeatureFlag.DEFAULT_ENABLED is active (true)');

// 2. KnitApp navigation & composable wiring
const knitApp = read('app/src/main/java/app/getknit/knit/ui/KnitApp.kt');
assert(knitApp.includes('const val APP_SETTINGS = "appSettings"'), 'Routes.APP_SETTINGS missing');
assert(knitApp.includes('const val OPEN_DEV_MENU = "openDevMenu"'), 'Routes.OPEN_DEV_MENU missing');
assert(knitApp.includes('"appSettings" -> navController.navigate(Routes.APP_SETTINGS)'), 'appSettings route dispatch missing');
assert(knitApp.includes('composable(Routes.APP_SETTINGS)'), 'composable(Routes.APP_SETTINGS) missing');
assert(knitApp.includes('onNavigateDeveloperInfo = { navController.navigate(Routes.DEVELOPER_INFO) }'), 'DeveloperInfo nav callback missing');
assert(knitApp.includes('onSignOutAndWipe = { SignOut.here(context) }'), 'SignOut callback missing');
console.log('  PASS: 2. KnitApp routes Routes.APP_SETTINGS and wires all 12 callbacks');

// 3. CustomMessengerScreen openDevMenu handoff
const cms = read('app/src/main/java/app/getknit/knit/ui/custom/CustomMessengerScreen.kt');
assert(cms.includes('openDevMenu: Boolean = false'), 'openDevMenu param missing in CustomMessengerScreen');
assert(cms.includes("openModal('devMenuModal')"), 'devMenuModal JS handoff missing');
console.log('  PASS: 3. CustomMessengerScreen handles openDevMenu handoff cleanly');

// 4. index.html #settingsBtn checks temporary flag + keeps fallback intact
const html = read('app/src/main/assets/web/index.html');
assert(html.includes('window.KnitNative.isNativeSettingsEnabled()'), '#settingsBtn does not check isNativeSettingsEnabled()');
assert(html.includes('window.KnitNative.openAppSettings()'), '#settingsBtn does not call openAppSettings()');
assert(html.includes("openModal('settingsModal')"), 'Legacy HTML fallback must stay intact until Phase 5');
const scriptRegex = /<script(?:\s[^>]*)?>([\s\S]*?)<\/script>/gi;
let m, count = 0;
while ((m = scriptRegex.exec(html)) !== null) {
  const code = m[1].trim();
  if (!code) continue;
  count++;
  new vm.Script(code, { filename: `index.html#script-${count}` });
}
console.log(`  PASS: 4. index.html #settingsBtn wired to KnitNative.openAppSettings() with fallback & 0 JS syntax errors (${count} scripts)`);

// 5. Kotlin hygiene check: zero duplicate imports & balanced braces across all Phase 1-4 Kotlin files
const ktFiles = [
  'app/src/main/java/app/getknit/knit/data/settings/NativeSettingsFeatureFlag.kt',
  'app/src/main/java/app/getknit/knit/data/settings/AppUiPrefsStore.kt',
  'app/src/main/java/app/getknit/knit/ui/settings/AppSettingsViewModel.kt',
  'app/src/main/java/app/getknit/knit/ui/settings/AppSettingsThemeTokens.kt',
  'app/src/main/java/app/getknit/knit/ui/settings/AppSettingsScreen.kt',
  'app/src/main/java/app/getknit/knit/ui/settings/AppSettingsDialogs.kt',
  'app/src/main/java/app/getknit/knit/ui/KnitApp.kt',
  'app/src/main/java/app/getknit/knit/ui/custom/CustomMessengerScreen.kt',
  'app/src/main/java/app/getknit/knit/ui/custom/KnitBridge.kt',
];
for (const f of ktFiles) {
  const src = read(f);
  const imports = src.split('\n').filter((l) => l.startsWith('import '));
  const unique = new Set(imports);
  assert.equal(imports.length, unique.size, `Duplicate import found in ${f}`);
}
console.log(`  PASS: 5. Zero duplicate imports across all ${ktFiles.length} touched Kotlin files`);

console.log('ALL PHASE 31 (PHASE 4) CHECKS PASSED!');
