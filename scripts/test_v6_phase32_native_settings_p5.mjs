import fs from 'node:fs';
import assert from 'node:assert/strict';

const read = (p) => fs.readFileSync(p, 'utf8');
const exists = (p) => fs.existsSync(p);

console.log('=== Phase 5 Audit: Feature Flag Removal, Legacy HTML Cleanup & Archival ===');

// 1. Temporary NativeSettingsFeatureFlag permanently removed
assert(!exists('app/src/main/java/app/getknit/knit/data/settings/NativeSettingsFeatureFlag.kt'), 'NativeSettingsFeatureFlag.kt must be deleted');
const bridge = read('app/src/main/java/app/getknit/knit/ui/custom/KnitBridge.kt');
assert(!bridge.includes('NativeSettingsFeatureFlag'), 'KnitBridge.kt still references NativeSettingsFeatureFlag');
assert(!bridge.includes('isNativeSettingsEnabled'), 'KnitBridge.kt still exposes isNativeSettingsEnabled');
assert(bridge.includes('fun openAppSettings()'), 'KnitBridge.kt must keep openAppSettings()');
assert(bridge.includes('fun migrateWebSettingsOnce('), 'KnitBridge.kt must keep migrateWebSettingsOnce()');
console.log('  PASS: 1. NativeSettingsFeatureFlag permanently deleted; openAppSettings & migrateWebSettingsOnce intact');

// 2. Legacy settings HTML/CSS/JS removed from index.html
const html = read('app/src/main/assets/web/index.html');
for (const forbidden of [
  'id="settingsModal"',
  'id="tinyCustomModal"',
  'id="languagePageModal"',
  'id="devCodeModal"',
  'id="p2pUpdateStatusModal"',
  'id="wallpaperInput"',
  'function renderWallpaperGrid()',
  'function syncTinyCustomizeUI()',
  'function syncLanguagePageUi(',
  'isNativeSettingsEnabled',
]) {
  assert(!html.includes(forbidden), `index.html still contains legacy settings artifact: ${forbidden}`);
}
// Must keep still-used modals & native sync hooks
for (const required of [
  'id="confirmModal"',
  'id="devMenuModal"',
  'id="privacyOverlay"',
  'window.KnitNative.openAppSettings()',
  'onNativeSettingsChanged',
  'migrateWebSettingsToNativeOnce',
  'window._applyWebLanguage',
]) {
  assert(html.includes(required), `index.html missing required active hook/modal: ${required}`);
}
console.log('  PASS: 2. Legacy HTML/CSS/JS settings deleted from index.html; active modals & native sync intact');

// 3. Archive exists outside app/src with README
for (const f of [
  'legacy/settings-html/settings_modal.html',
  'legacy/settings-html/settings_modal.css',
  'legacy/settings-html/settings_modal.js',
  'legacy/settings-html/README.md',
]) {
  assert(exists(f) && fs.statSync(f).size > 200, `Archive file missing or empty: ${f}`);
}
console.log('  PASS: 3. Legacy archive exists in legacy/settings-html/ outside app/src with README.md');

console.log('=== ALL PHASE 5 AUDITS PASSED ===');
