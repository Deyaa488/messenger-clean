import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';

const ROOT = process.cwd();
const read = (rel) => fs.readFileSync(path.join(ROOT, rel), 'utf8');

let passed = 0;
let failed = 0;

async function test(group, name, fn) {
  try {
    await fn();
    passed++;
    console.log(`PASS [${group}] ${name}`);
  } catch (err) {
    failed++;
    console.error(`FAIL [${group}] ${name}\n  ${err?.message || err}`);
  }
}

const manifest = read('app/src/main/AndroidManifest.xml');
const meshSvc = read('app/src/main/java/app/getknit/knit/mesh/MeshService.kt');
const knitApp = read('app/src/main/java/app/getknit/knit/ui/KnitApp.kt');
const customScreen = read('app/src/main/java/app/getknit/knit/ui/custom/CustomMessengerScreen.kt');
const knitBridge = read('app/src/main/java/app/getknit/knit/ui/custom/KnitBridge.kt');

// ---------------------------------------------------------------------------
// PART A: Background Execution Robustness (onTaskRemoved + stopWithTask=false)
// ---------------------------------------------------------------------------
await test('A', 'A1: AndroidManifest explicitly declares android:stopWithTask="false" on MeshService', () => {
  const svcMatch = manifest.match(/<service[\s\S]*?android:name="\.mesh\.MeshService"[\s\S]*?\/>/);
  assert.ok(svcMatch, 'MeshService declaration must exist in AndroidManifest.xml');
  assert.ok(
    svcMatch[0].includes('android:stopWithTask="false"'),
    'Bug reproduced: MeshService lacks explicit android:stopWithTask="false" for Recents swipe resilience',
  );
});

await test('A', 'A2: MeshService overrides onTaskRemoved with battery-exempt revive guard and explicit-stop separation', () => {
  assert.ok(
    meshSvc.includes('override fun onTaskRemoved('),
    'Bug reproduced: MeshService does not override onTaskRemoved(rootIntent: Intent?)',
  );
  assert.ok(
    meshSvc.includes('TaskRemovalPolicy'),
    'Bug reproduced: MeshService lacks testable TaskRemovalPolicy guarding battery-exempt revive vs explicit stop',
  );
  assert.ok(
    meshSvc.includes('explicitlyStopped') && meshSvc.includes('preserveReviveOnDestroy'),
    'Bug reproduced: onDestroy cancels task-removed revive alarm without distinguishing swipe-kill from ACTION_STOP',
  );
});

// ---------------------------------------------------------------------------
// PART C: First-Launch Freeze Bug (Fresh Install, Backup Restore, New Account)
// ---------------------------------------------------------------------------
await test('C', 'C1 (Path 1 Fresh Install / Path 2 Restore / Path 3 New Account): KnitApp locks NavHost startDestination with remember() so granting permissions never mutates NavGraph mid-session', () => {
  // Check that startDestination is computed inside remember(...) rather than recomputed dynamically on every recomposition
  const badDynamicStart = /val\s+onboarded\s*=\s*BuildConfig\.SEED_DEMO\s*\|\|\s*hasRadioPermissions\(context\)\s*\n\s*val\s+start\s*=\s*\n?\s*startRoute\s*\n?\s*\?:\s*if\s*\(onboarded\)\s*Routes\.CHAT_LIST\s*else\s*Routes\.ONBOARDING/;
  assert.ok(
    !badDynamicStart.test(knitApp),
    'Bug reproduced: KnitApp recomputes NavHost startDestination without remember(), causing NavHost.setGraph() reset when radio permissions flip false->true on fresh install / restore / new account!',
  );
  assert.ok(
    knitApp.includes('remember(startRoute)') && knitApp.includes('Routes.ONBOARDING'),
    'KnitApp must lock initial NavHost startDestination via remember(startRoute)',
  );
});

await test('C', 'C2 (Freeze Trap): CustomMessengerScreen reloads index.html if a retained WebView session was disposed before pageLoaded && jsReady completed', () => {
  assert.ok(
    knitBridge.includes('val isContentLoaded: Boolean'),
    'Bug reproduced: KnitBridge does not expose isContentLoaded (pageLoaded && jsReady)',
  );
  assert.ok(
    customScreen.includes('!wasReused || !bridge.isContentLoaded'),
    'Bug reproduced: CustomMessengerScreen skips webView.loadUrl() when wasReused=true even if index.html never finished loading (jsReady=false), freezing on a blank screen until force-stop!',
  );
});

console.log(`\nPhase 18 Resilience & First-Launch Freeze Summary: ${passed} passed, ${failed} failed`);
if (failed > 0) process.exit(1);
