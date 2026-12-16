#!/usr/bin/env node
/**
 * Phase 13 Verification Suite:
 * 1. Profile/bio editing accessibility (KnitBridge.navigateToNativeScreen + #profileBtn + ProfileViewModel)
 * 2. Removal of default auto-generated bio/status placeholders ("Online", "Connected", "متصل الآن", etc.)
 * 3. Camera tap-to-focus RTL coordinate invariance (PhotoCaptureContent.kt)
 * 4. Reaction static render on reopen (no re-animation) & conversation open scroll stability
 */
import fs from 'node:fs';
import path from 'node:path';
import assert from 'node:assert/strict';

const repoRoot = process.cwd();
const read = (rel) => fs.readFileSync(path.join(repoRoot, rel), 'utf8');

let passed = 0;
let failed = 0;

function test(name, fn) {
  try {
    fn();
    console.log(`  PASS: ${name}`);
    passed++;
  } catch (err) {
    console.error(`  FAIL: ${name}\n    ${err.message}`);
    failed++;
  }
}

console.log('=== Phase 13: Profile, Bio, Camera RTL Focus & Reactions Verification Suite ===\n');

// ---------------------------------------------------------------------------
// ISSUE 1: Profile/bio editing is broken or inaccessible
// ---------------------------------------------------------------------------
test('Issue 1A: #profileBtn passes non-null param to KnitNative.navigateToNativeScreen and KnitBridge accepts nullable String?', () => {
  const html = read('app/src/main/assets/web/index.html');
  const bridge = read('app/src/main/java/app/getknit/knit/ui/custom/KnitBridge.kt');

  const btnMatch = html.match(/\$\('#profileBtn'\)\.addEventListener\('click',\s*\(\)\s*=>\s*\{[\s\S]*?\n\s*\}\);/);
  assert.ok(btnMatch, '#profileBtn click handler must exist');
  const handler = btnMatch[0];

  assert.ok(
    !handler.includes("navigateToNativeScreen('profile', null)"),
    'Bug reproduced: #profileBtn passes null to navigateToNativeScreen("profile", null), causing Kotlin NPE'
  );
  assert.ok(
    handler.includes("navigateToNativeScreen('profile', '')"),
    '#profileBtn must pass empty string "" to navigateToNativeScreen'
  );

  const navFnMatch = bridge.match(/@JavascriptInterface\s+fun\s+navigateToNativeScreen\s*\(([\s\S]*?)\)/);
  assert.ok(navFnMatch, 'KnitBridge.navigateToNativeScreen must exist');
  assert.ok(
    /param\s*:\s*String\?/.test(navFnMatch[1]),
    'Bug reproduced: KnitBridge.navigateToNativeScreen param is non-nullable String'
  );
});

test('Issue 1B: ProfileViewModel strips DevCosmeticsCodec on load and preserves it on save', () => {
  const vm = read('app/src/main/java/app/getknit/knit/ui/profile/ProfileViewModel.kt');
  assert.ok(vm.includes('DevCosmeticsCodec.decode('), 'ProfileViewModel must decode DevCosmeticsCodec on load');
  assert.ok(vm.includes('DevCosmeticsCodec.attachToProfileStatus('), 'ProfileViewModel must re-attach saved DevCosmeticsCodec on save');
});

// ---------------------------------------------------------------------------
// ISSUE 2: Remove default auto-generated bio text ("Online", "Connected", etc.)
// ---------------------------------------------------------------------------
test('Issue 2A: KnitBridge.kt leaves UiPeer.status blank when peer has no custom bio', () => {
  const bridge = read('app/src/main/java/app/getknit/knit/ui/custom/KnitBridge.kt');
  assert.ok(!bridge.includes('"Online nearby"'), 'KnitBridge must not inject "Online nearby"');
  assert.ok(!bridge.includes('"متصل في الجوار الآن"'), 'KnitBridge must not inject "متصل في الجوار الآن"');
  assert.ok(!bridge.includes('"Verified contact"'), 'KnitBridge must not inject "Verified contact"');
  assert.ok(!bridge.includes('"جهة اتصال موثقة"'), 'KnitBridge must not inject "جهة اتصال موثقة"');
  assert.ok(!bridge.includes('"جهاز قريب مكتشف الآن (متصل)"'), 'KnitBridge must not inject "جهاز قريب مكتشف الآن (متصل)"');
});

test('Issue 2B: index.html removes auto-generated bio fallbacks ("متصل الآن", "Knit mesh contact", "Online in range", etc.)', () => {
  const html = read('app/src/main/assets/web/index.html');
  assert.ok(!html.includes('<div class="me-status" id="myStatus">متصل الآن</div>'), '#myStatus must not hardcode "متصل الآن"');
  assert.ok(!html.includes("$('#profileBioInput').value.trim() || 'متصل الآن'"), 'profile save must not inject "متصل الآن"');
  assert.ok(!html.includes("window._t('جهة اتصال على شبكة Knit', 'Knit mesh contact')"), '#peerProfileBio must not inject "Knit mesh contact"');
  assert.ok(!html.includes("'متصل في المدى الآن'"), '#chatStatus must not inject "متصل في المدى الآن"');
  assert.ok(!html.includes("'Online in range'"), '#chatStatus must not inject "Online in range"');
  assert.ok(!html.includes("'🟢 متصل في الجوار الآن'"), 'contact-row-status must not inject "🟢 متصل في الجوار الآن"');
});

// ---------------------------------------------------------------------------
// ISSUE 3: Camera focus point is mirrored/inverted in RTL (Arabic)
// ---------------------------------------------------------------------------
test('Issue 3: PhotoCaptureContent.kt pins viewfinder to LayoutDirection.Ltr and uses absoluteOffset for FocusIndicatorRing', () => {
  const cam = read('app/src/main/java/app/getknit/knit/ui/camera/PhotoCaptureContent.kt');

  assert.ok(
    cam.includes('LocalLayoutDirection provides LayoutDirection.Ltr'),
    'Camera viewfinder Box must force LayoutDirection.Ltr so RTL never mirrors coordinates'
  );
  assert.ok(
    cam.includes('layoutDirection = android.view.View.LAYOUT_DIRECTION_LTR'),
    'Android PreviewView must force LAYOUT_DIRECTION_LTR'
  );

  const ringMatch = cam.match(/private fun FocusIndicatorRing[\s\S]*?\n\}/);
  assert.ok(ringMatch, 'FocusIndicatorRing composable must exist');
  const ringBody = ringMatch[0];

  assert.ok(ringBody.includes('.absoluteOffset {'), 'FocusIndicatorRing must use .absoluteOffset { ... }');
  assert.ok(!ringBody.match(/\.\s*offset\s*\{/), 'FocusIndicatorRing must not use RTL-mirroring .offset { ... }');
});

// ---------------------------------------------------------------------------
// ISSUE 4: Reactions re-animate on reopen & conversation jumps to wrong message
// ---------------------------------------------------------------------------
test('Issue 4A: .reaction-chip is static by default and only animates newly added live reactions', () => {
  const html = read('app/src/main/assets/web/index.html');
  const chipCssMatch = html.match(/\.reaction-chip\s*\{[\s\S]*?\}/);
  assert.ok(chipCssMatch, '.reaction-chip CSS rule must exist');
  assert.ok(
    !/animation\s*:\s*reactionPop/.test(chipCssMatch[0]),
    '.reaction-chip must not have unconditional animation: reactionPop'
  );
  assert.ok(html.includes('.reaction-chip.reaction-new'), '.reaction-chip.reaction-new class must exist');

  // Execute buildReactionsHtml logic in isolation to verify static vs live-added classes
  const fnMatch = html.match(/function buildReactionsHtml\(m,\s*animateEmoji\s*=\s*null\)\s*\{[\s\S]*?\n\}/);
  assert.ok(fnMatch, 'buildReactionsHtml(m, animateEmoji = null) must exist');
  const buildFn = new Function(
    'aggregateReactions', 'normalizeReactionEntries', 'escapeHtml', 'window',
    `${fnMatch[0]}; return buildReactionsHtml;`
  )(
    (entries) => entries.map(e => ({ emoji: e.emoji, count: 1, reactedByMe: !!e.isMine })),
    (m) => m.reactionEntries || [],
    (s) => String(s),
    { _t: (ar) => ar }
  );

  const msg = { reactionEntries: [{ emoji: '❤️', isMine: true }, { emoji: '🔥', isMine: false }] };
  const reopenHtml = buildFn(msg);
  assert.ok(!reopenHtml.includes('reaction-new'), 'Reopening a chat must render static reaction chips without reaction-new');
  const liveAddHtml = buildFn(msg, '❤️');
  assert.ok(liveAddHtml.includes('mine reaction-new'), 'Live added reaction must carry reaction-new');
  assert.ok(!liveAddHtml.includes('data-remove-reaction="🔥"') || !liveAddHtml.split('data-remove-reaction="🔥"')[0].endsWith('reaction-new" type="button" '), 'Unchanged sibling chip must not animate');
});

test('Issue 4B: convList click opens chat container before renderAll and preserves pendingOpenTarget until dbLoaded', () => {
  const html = read('app/src/main/assets/web/index.html');

  const clickMatch = html.match(/convList\.addEventListener\('click',\s*\(e\)\s*=>\s*\{[\s\S]*?\n\s*\}\);/);
  assert.ok(clickMatch, 'convList click handler must exist');
  const clickBody = clickMatch[0];
  const openIdx = clickBody.indexOf('openChatOnMobile()');
  const renderIdx = clickBody.indexOf('renderAll()');
  assert.ok(openIdx > -1 && renderIdx > -1, 'Both openChatOnMobile() and renderAll() must be called');
  assert.ok(openIdx < renderIdx, 'openChatOnMobile() must run BEFORE renderAll()');

  const rmMatch = html.match(/if\s*\(pendingOpen\s*&&\s*visibleMessages\.length\s*>\s*0\)\s*\{[\s\S]*?\n\s*\}/);
  assert.ok(rmMatch, 'pendingOpen consumption block must exist in renderMessages');
  assert.ok(
    rmMatch[0].includes('waitingForNativeDb') && rmMatch[0].includes('!pendingOpen.dbLoaded'),
    'renderMessages must guard pendingOpenTarget consumption with waitingForNativeDb until dbLoaded is true'
  );
  assert.ok(
    html.includes('if (container.offsetParent !== null && !stillWaitingDb)'),
    'recordConvScroll must not overwrite saved scroll while container is hidden or awaiting DB load'
  );
});

test('Sanity: index.html embedded JS parses cleanly and modified Kotlin files have balanced braces', () => {
  const html = read('app/src/main/assets/web/index.html');
  const scripts = [...html.matchAll(/<script(?:\s[^>]*)?>([\s\S]*?)<\/script>/gi)].map(m => m[1]);
  assert.ok(scripts.length > 0, 'index.html must contain script blocks');
  for (let i = 0; i < scripts.length; i++) {
    new Function(scripts[i]);
  }

  for (const rel of [
    'app/src/main/java/app/getknit/knit/ui/custom/KnitBridge.kt',
    'app/src/main/java/app/getknit/knit/ui/profile/ProfileViewModel.kt',
    'app/src/main/java/app/getknit/knit/ui/camera/PhotoCaptureContent.kt',
  ]) {
    const src = read(rel).replace(/\/\*[\s\S]*?\*\//g, '').replace(/\/\/.*/g, '');
    let depth = 0;
    let inStr = false;
    let inChar = false;
    let esc = false;
    for (let i = 0; i < src.length; i++) {
      const ch = src[i];
      if (esc) { esc = false; continue; }
      if (ch === '\\' && (inStr || inChar)) { esc = true; continue; }
      if (!inChar && ch === '"') { inStr = !inStr; continue; }
      if (!inStr && ch === "'") { inChar = !inChar; continue; }
      if (!inStr && !inChar) {
        if (ch === '{') depth++;
        else if (ch === '}') depth--;
      }
    }
    assert.equal(depth, 0, `Unbalanced braces in ${rel}: depth=${depth}`);
  }
});

console.log(`\nSummary: ${passed} passed, ${failed} failed`);
if (failed > 0) process.exit(1);
