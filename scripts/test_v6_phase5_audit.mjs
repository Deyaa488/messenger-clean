import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';

const repoRoot = process.cwd();
const read = (rel) => fs.readFileSync(path.join(repoRoot, rel), 'utf8');

const indexHtml = read('app/src/main/assets/web/index.html');
const knitBridge = read('app/src/main/java/app/getknit/knit/ui/custom/KnitBridge.kt');
const customScreen = read('app/src/main/java/app/getknit/knit/ui/custom/CustomMessengerScreen.kt');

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

test('1. Full bidirectional Kotlin <-> JS bridge contract has zero missing methods', () => {
  const jsiMethods = new Set();
  for (const m of knitBridge.matchAll(/@JavascriptInterface\s+fun\s+(\w+)\s*\(/g)) {
    jsiMethods.add(m[1]);
  }
  const missingInKt = [];
  for (const m of indexHtml.matchAll(/KnitNative\.(\w+)\s*\(/g)) {
    if (!jsiMethods.has(m[1])) missingInKt.push(m[1]);
  }
  assert.deepEqual([...new Set(missingInKt)], [], 'All JS KnitNative.* calls must exist in KnitBridge');

  const jsBridgeDefs = new Set();
  for (const m of indexHtml.matchAll(/window\.KnitBridge\.(\w+)\s*=/g)) jsBridgeDefs.add(m[1]);
  const kbBlock = indexHtml.match(/window\.KnitBridge\s*=\s*\{([\s\S]*?)\n\};/);
  assert.ok(kbBlock, 'window.KnitBridge object must exist');
  for (const m of kbBlock[1].matchAll(/(?:^|\n|\s)(\w+)\s*:\s*function\s*\(/g)) jsBridgeDefs.add(m[1]);

  const missingInJs = [];
  for (const m of knitBridge.matchAll(/window\.KnitBridge\.(\w+)\s*\(/g)) {
    if (!jsBridgeDefs.has(m[1])) missingInJs.push(m[1]);
  }
  assert.deepEqual([...new Set(missingInJs)], [], 'All Kotlin KnitBridge.* calls must exist in index.html');
});

test('2. CameraX captures stay strictly in memory (zero plaintext cacheDir writes) and preserve MIME', () => {
  assert.ok(!knitBridge.includes('cam_capture_'), 'must not write plaintext cam_capture_ files to disk');
  assert.ok(knitBridge.includes('inMemoryBytes = jpegBytes'), 'handleCapturedPhotoBytes must stage in memory');
  assert.ok(knitBridge.includes('staged.inMemoryBytes?.let { decodeOrientedBounded(it, 1600) }'), 'editor loader must decode in-memory bytes');
  assert.ok(knitBridge.includes('attachmentStore.ingest(staged.inMemoryBytes, sourceMime = staged.mime, screen = false)'), 'sendStagedAttachment must ingest in-memory bytes with explicit MIME');
});

test('3. CustomMessengerScreen clears all retained KnitBridge callbacks onDispose', () => {
  assert.ok(customScreen.includes('DisposableEffect(bridge, onNavigateRoute)'), 'callbacks must use DisposableEffect');
  assert.ok(customScreen.includes('bridge.onOpenCamera = null'), 'onOpenCamera must be cleared onDispose');
  assert.ok(customScreen.includes('bridge.onOpenPicker = null'), 'onOpenPicker must be cleared onDispose');
  assert.ok(customScreen.includes('bridge.onNavigateRoute = null'), 'onNavigateRoute must be cleared onDispose');
  assert.ok(customScreen.includes('bridge.onRequestAudioPermission = null'), 'onRequestAudioPermission must be cleared onDispose');
});

test('4. sendStagedAttachment uses resolveReplyRef instead of broken replyToAuthor', () => {
  const fnStart = knitBridge.indexOf('fun sendStagedAttachment(');
  const fnEnd = knitBridge.indexOf('fun startVoiceRecording()', fnStart);
  assert.ok(fnStart > 0 && fnEnd > fnStart);
  const body = knitBridge.slice(fnStart, fnEnd);
  assert.ok(body.includes('val replyRef = resolveReplyRef(replyTo)'), 'sendStagedAttachment must delegate to resolveReplyRef');
  assert.ok(!body.includes('original.replyToAuthor.orEmpty()'), 'must not use nested replyToAuthor as reply author');
});

test('5. KnitBridge bounds avatarB64Cache and clears reactionMutexes + avatarB64Cache in destroy()', () => {
  assert.ok(knitBridge.includes('if (avatarB64Cache.size > 200) avatarB64Cache.clear()'), 'avatarB64Cache must be bounded');
  const destroyStart = knitBridge.indexOf('fun destroy()');
  const destroyBody = knitBridge.slice(destroyStart, destroyStart + 900);
  assert.ok(destroyBody.includes('reactionMutexes.clear()'), 'destroy() must clear reactionMutexes');
  assert.ok(destroyBody.includes('avatarB64Cache.clear()'), 'destroy() must clear avatarB64Cache');
});

test('6. CustomMessengerScreen BackHandler closes #composerToolsSheet and respects isSystemInDarkTheme()', () => {
  assert.ok(customScreen.includes("var toolsSheet = document.getElementById('composerToolsSheet');"), 'BackHandler must close composerToolsSheet before exiting chat');
  assert.ok(customScreen.includes('import androidx.compose.foundation.isSystemInDarkTheme'), 'CustomMessengerScreen must import isSystemInDarkTheme');
  assert.ok(customScreen.includes('ThemeMode.System -> systemDark'), 'ThemeMode.System must follow system dark theme for system bars');
});

test('7. Liquid Glass toggle preserves bottom scroll position when user was already at bottom', () => {
  assert.ok(indexHtml.includes('const wasNearBottom ='), 'applyLiquidGlassAppearance must capture wasNearBottom');
  assert.ok(indexHtml.includes('if (wasNearBottom && msgs)'), 'applyLiquidGlassAppearance must keep bottom-pinned conversations scrolled to bottom');
});

console.log(`\nPhase 5 audit regression suite complete: ${passed}/7 passed.`);
