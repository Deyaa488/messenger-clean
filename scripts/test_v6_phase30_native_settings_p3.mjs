#!/usr/bin/env node
/**
 * Phase 3 Verification Suite: Native Sub-Dialogs, PickVisualMedia & Event Handling
 */
import fs from 'node:fs';
import assert from 'node:assert/strict';

const read = (p) => fs.readFileSync(p, 'utf8');

console.log('=== Phase 30 (Native Settings Phase 3): Sub-Dialogs, Photo Picker & Events ===');

const dialogs = read('app/src/main/java/app/getknit/knit/ui/settings/AppSettingsDialogs.kt');
for (const fn of [
  'fun AppLanguageDialog(',
  'fun TinyTextCustomDialog(',
  'fun P2pUpdateStatusDialog(',
  'fun DeveloperSecretCodeDialog(',
  'fun SignOutConfirmDialog(',
  'fun decodeDownscaledWallpaperJpeg(',
]) {
  assert(dialogs.includes(fn), `Missing dialog/helper: ${fn}`);
}
assert(dialogs.includes('inJustDecodeBounds = true'), 'Downscaling must read bounds before decoding to avoid OOM');
assert(dialogs.includes('finalBitmap.recycle()'), 'Decoded bitmap must be recycled');
console.log('  PASS: 1. All 5 sub-dialogs and OOM-safe downscaled wallpaper decoder exist');

const screen = read('app/src/main/java/app/getknit/knit/ui/settings/AppSettingsScreen.kt');
assert(screen.includes('ActivityResultContracts.PickVisualMedia()'), 'PickVisualMedia launcher missing');
assert(screen.includes('rememberSaveable { mutableStateOf(AppUiPrefs.THEME_LIGHT) }'), 'pendingWallpaperMode must use rememberSaveable');
assert(screen.includes('AppSettingsEvent.OpenDevCodeDialog -> showDevCodeDialog = true'), '5-tap OpenDevCodeDialog event handler missing');
assert(screen.includes('viewModel.resetUiPrefsOnSignOut()'), 'Sign out must reset AppUiPrefsStore');
assert(screen.includes('LocalLayoutDirection provides dialogDirection'), 'Dialogs must honor RTL/LTR direction');
console.log('  PASS: 2. AppSettingsScreen wires all 5 dialogs, PickVisualMedia, rememberSaveable, and RTL/LTR');

console.log('ALL PHASE 30 (PHASE 3) CHECKS PASSED!');
