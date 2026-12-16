#!/usr/bin/env node
/**
 * Phase 14 Verification Suite:
 * 1. Blue verified badge / DevCosmeticsCodec broadcast & decode across DM, Group, and Public Profile
 * 2. Voice message bubble redesigned as real-amplitude animated waveform player with scrubbing & MM:SS
 * 3. Interactive swipe-back cancel glitch eliminated via continuous background visibility (no z-index/hidden flash)
 * 4. Regression guard for true chronological message ordering across skewed device clocks (DO NOT REVERT)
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

console.log('=== Phase 14: Badges Everywhere, Voice Waveform Player, Swipe-Back Cancel & Ordering Guard ===\n');

// ---------------------------------------------------------------------------
// ITEM 1: Blue verified badge / DevCosmeticsCodec everywhere (DM, Group, Profile)
// ---------------------------------------------------------------------------
test('Item 1A: KnitBridge attaches DevCosmeticsCodec to outgoing DM, Group, and Community text messages', () => {
  const bridge = read('app/src/main/java/app/getknit/knit/ui/custom/KnitBridge.kt');
  const sendMatch = bridge.match(/fun sendTextMessage\([\s\S]*?meshController\.sendChat\(/);
  assert.ok(sendMatch, 'sendTextMessage must exist');
  assert.ok(
    sendMatch[0].includes('DevCosmeticsCodec.attachToText('),
    'Bug reproduced: sendTextMessage does not attach DevCosmeticsCodec to outgoing DM/Group/Community messages'
  );
});

test('Item 1B: KnitBridge caches decoded senderCosmetics from DM/Group/Community messages into peer profiles and syncs VerifyUser to target DM', () => {
  const bridge = read('app/src/main/java/app/getknit/knit/ui/custom/KnitBridge.kt');
  assert.ok(
    bridge.includes('peerCosmeticsFromMessages'),
    'Bug reproduced: KnitBridge does not cache decoded senderCosmetics from DM/Group messages for peer profile fallback'
  );
  const grantMatch = bridge.match(/fun grantVerificationBadge\([\s\S]*?\n    \}/);
  assert.ok(grantMatch, 'grantVerificationBadge must exist');
  assert.ok(
    grantMatch[0].includes('recipientId = targetNodeId'),
    'Bug reproduced: grantVerificationBadge only broadcasts in Community (recipientId = null), not to target DM'
  );
});

test('Item 1C: index.html _getPeerCosmetics resolves badge from peer profile OR DM/Group/Community messages (second account sees badge everywhere)', () => {
  const html = read('app/src/main/assets/web/index.html');
  const fnMatch = html.match(/window\._getPeerCosmetics\s*=\s*function\(peer\)\s*\{[\s\S]*?\n\s*\};/);
  assert.ok(fnMatch, 'window._getPeerCosmetics must exist');
  assert.ok(
    fnMatch[0].includes('senderCosmetics'),
    'Bug reproduced: _getPeerCosmetics only checks peer.cosmetics/status and ignores decoded senderCosmetics from DM/Group messages'
  );
});

// ---------------------------------------------------------------------------
// ITEM 2: Voice message bubble redesigned as real-amplitude animated waveform player
// ---------------------------------------------------------------------------
test('Item 2A: KnitBridge UiMessage exposes real voicePeaks from VoiceAudio.decodePeaks and durationMs', () => {
  const bridge = read('app/src/main/java/app/getknit/knit/ui/custom/KnitBridge.kt');
  assert.ok(
    bridge.includes('val voicePeaks: List<Float>? = null'),
    'Bug reproduced: UiMessage does not expose real voicePeaks array to WebView'
  );
  assert.ok(
    bridge.includes('VoiceAudio.decodePeaks(voicePeaks)'),
    'Bug reproduced: toUiMessageOrNull does not decode real amplitude peaks from MessageEntity.voicePeaks'
  );
});

test('Item 2B: index.html voice bubble renders real amplitude peaks, draggable scrub thumb, MM:SS live duration, and no fake sawtooth', () => {
  const html = read('app/src/main/assets/web/index.html');
  assert.ok(
    !html.includes('((idx * 7 + 5) % 14) + 4'),
    'Bug reproduced: index.html still renders a fake hardcoded sawtooth waveform'
  );
  assert.ok(
    html.includes('function formatVoiceDuration(') || html.includes('function formatVoiceMmSs('),
    'Bug reproduced: missing MM:SS voice duration formatter'
  );
  assert.ok(
    html.includes('voice-scrubber-thumb'),
    'Bug reproduced: voice player lacks draggable scrubber thumb indicator'
  );
  assert.ok(
    html.includes('setPointerCapture'),
    'Bug reproduced: voice waveform scrubbing does not capture pointer for smooth dragging'
  );
});

// ---------------------------------------------------------------------------
// ITEM 3: Interactive swipe-back cancel glitch (continuous background visibility)
// ---------------------------------------------------------------------------
test('Item 3: Sidebar stays continuously mounted underneath .chat (no z-index jump or !important transition race on cancel)', () => {
  const html = read('app/src/main/assets/web/index.html');

  // The root cause of the cancel flash: body.swipe-back-animating had !important overriding inline transition:none
  // while .sidebar toggled z-index 8 -> 10 on cleanup and toggled .hidden class during gesture start/cancel.
  assert.ok(
    !html.includes('activeTarget.sidebar.classList.remove(\'hidden\');'),
    'Bug reproduced: swipe-back still toggles .hidden on .sidebar at gesture start/cancel instead of continuous visibility underneath .chat'
  );
  assert.ok(
    html.includes('data-swipe-continuous="1"') || html.includes('body.native-app .sidebar.hidden'),
    'Sidebar mobile CSS must exist'
  );
  // Ensure .sidebar.hidden stays underneath .chat (z-index lower than .chat) instead of jumping above it
  const hiddenRule = html.match(/body\.native-app\s+\.sidebar\.hidden[^{]*\{[^}]*\}/);
  assert.ok(hiddenRule, 'body.native-app .sidebar.hidden rule must exist');
  assert.ok(
    hiddenRule[0].includes('pointer-events: none') && hiddenRule[0].includes('z-index: 5'),
    'Bug reproduced: .sidebar.hidden still uses translateX(100%) at z-index 10 instead of staying continuously mounted at z-index 5 underneath .chat'
  );
});

// ---------------------------------------------------------------------------
// ITEM 4: Regression guard for true chronological message ordering (DO NOT REVERT)
// ---------------------------------------------------------------------------
test('Item 4A: Chronological ordering guard comment exists in KnitBridge.kt and index.html without altering logic', () => {
  const bridge = read('app/src/main/java/app/getknit/knit/ui/custom/KnitBridge.kt');
  const html = read('app/src/main/assets/web/index.html');
  assert.ok(
    bridge.includes('DO NOT REVERT') && bridge.includes('if (it.senderId == myNodeId) it.sentAt else (it.arrivedAt ?: it.sentAt)'),
    'KnitBridge.kt must mark the arrivedAt/monotonic effectiveTs ordering mechanism with a DO NOT REVERT guard comment'
  );
  assert.ok(
    html.includes('DO NOT REVERT') && html.includes('function sortMessagesCausally('),
    'index.html must mark sortMessagesCausally with a DO NOT REVERT guard comment'
  );
});

test('Item 4B: Regression test — Phone A (10:00) followed by Phone B (clock skewed to 09:50, arrivedAt 10:00:05) always renders A before B', () => {
  const html = read('app/src/main/assets/web/index.html');
  const fnMatch = html.match(/function sortMessagesCausally\(list\)\s*\{[\s\S]*?return res;\s*\}/);
  assert.ok(fnMatch, 'sortMessagesCausally must exist in index.html');
  const sortMessagesCausally = new Function(`${fnMatch[0]}; return sortMessagesCausally;`)();

  // Mirror KnitBridge's exact Kotlin comparator + monotonic effectiveTs algorithm:
  function computeEffectiveOrder(messages, myNodeId) {
    const sorted = [...messages].sort((a, b) => {
      const ka = a.senderId === myNodeId ? a.sentAt : (a.arrivedAt ?? a.sentAt);
      const kb = b.senderId === myNodeId ? b.sentAt : (b.arrivedAt ?? b.sentAt);
      if (ka !== kb) return ka - kb;
      if (a.sentAt !== b.sentAt) return a.sentAt - b.sentAt;
      return String(a.id).localeCompare(String(b.id));
    });
    const effectiveTsById = new Map();
    let lastAssignedTs = 0;
    for (const sm of sorted) {
      let t = sm.senderId === myNodeId ? sm.sentAt : (sm.arrivedAt ?? sm.sentAt);
      const replyTs = sm.replyTo ? effectiveTsById.get(sm.replyTo) : undefined;
      if (replyTs !== undefined && t <= replyTs) t = replyTs + 1;
      if (t <= lastAssignedTs) t = lastAssignedTs + 1;
      effectiveTsById.set(sm.id, t);
      lastAssignedTs = t;
    }
    return sorted.map(m => ({ ...m, ts: effectiveTsById.get(m.id) }));
  }

  const T_10_00 = Date.UTC(2026, 11, 16, 10, 0, 0);
  const T_09_50_SKEWED = Date.UTC(2026, 11, 16, 9, 50, 0); // Phone B's clock is 10 min behind!
  const T_10_00_05 = Date.UTC(2026, 11, 16, 10, 0, 5);     // Real arrival time on Phone A

  const rawFromDb = [
    { id: 'msg_b', senderId: 'phone_b', sentAt: T_09_50_SKEWED, arrivedAt: T_10_00_05, replyTo: null },
    { id: 'msg_a', senderId: 'phone_a', sentAt: T_10_00, arrivedAt: T_10_00, replyTo: null },
  ];

  const withEffectiveTs = computeEffectiveOrder(rawFromDb, 'phone_a');
  const rendered = sortMessagesCausally(withEffectiveTs);

  assert.equal(rendered[0].id, 'msg_a', 'Phone A message sent at 10:00 MUST appear first');
  assert.equal(rendered[1].id, 'msg_b', 'Phone B message (skewed 09:50 clock, arrived 10:00:05) MUST appear second');
  assert.ok(rendered[1].ts > rendered[0].ts, 'Monotonic effectiveTs must strictly increase');
});

test('Item 1D (Runtime): Second account sees developer badge in DM, Group, and Profile even without Community history', () => {
  const html = read('app/src/main/assets/web/index.html');
  const fnMatch = html.match(/window\._getPeerCosmetics\s*=\s*function\(peer\)\s*\{[\s\S]*?\n\s*\};/);
  assert.ok(fnMatch, 'window._getPeerCosmetics must exist');

  const windowObj = {};
  const state = {
    conversations: [
      { id: 'dm:dev_node', type: 'dm', messages: [{ senderId: 'dev_node', senderCosmetics: { badge: true, badgeColor: 'blue' } }] },
      { id: 'grp:team1', type: 'group', messages: [{ senderId: 'dev_node', senderCosmetics: { badge: true, badgeColor: 'blue' } }] },
    ],
  };
  const decodeFx = () => null;
  const run = new Function('window', 'state', 'decodeCosmeticsFromStatus', `${fnMatch[0]}; return window._getPeerCosmetics;`);
  const getPeerCosmetics = run(windowObj, state, decodeFx);

  const peerProfile = { id: 'dev_node', name: 'Deyaa', status: '', cosmetics: null };
  const resolved = getPeerCosmetics(peerProfile);
  assert.ok(resolved && resolved.badge === true, 'Second account must resolve badge=true from DM/Group senderCosmetics');
  assert.equal(peerProfile.cosmetics?.badge, true, 'Resolved cosmetics should cache onto peer object for profile view');
});

test('Item 2C (Runtime): formatVoiceMmSs and sampleVoicePeaks accurately reflect real audio amplitude & MM:SS time', () => {
  const html = read('app/src/main/assets/web/index.html');
  const fmtMatch = html.match(/function formatVoiceMmSs\(ms\)\s*\{[^\n]*?return String\(m\)\.padStart\(2, '0'\) \+ ':' \+ String\(s\)\.padStart\(2, '0'\);\s*\}/);
  const sampleMatch = html.match(/function sampleVoicePeaks\(rawPeaks,\s*barCount\s*=\s*30\)\s*\{[\s\S]*?return out;\s*\}/);
  assert.ok(fmtMatch, 'formatVoiceMmSs must exist');
  assert.ok(sampleMatch, 'sampleVoicePeaks must exist');

  const { formatVoiceMmSs, sampleVoicePeaks } = new Function(`${fmtMatch[0]}
${sampleMatch[0]}
return { formatVoiceMmSs, sampleVoicePeaks };`)();

  assert.equal(formatVoiceMmSs(0), '00:00');
  assert.equal(formatVoiceMmSs(5400), '00:05');
  assert.equal(formatVoiceMmSs(65000), '01:05');
  assert.equal(formatVoiceMmSs(600000), '10:00');

  const quietHalfLoudHalf = [...Array(32).fill(0.05), ...Array(32).fill(0.95)];
  const sampled = sampleVoicePeaks(quietHalfLoudHalf, 30);
  assert.equal(sampled.length, 30);
  assert.ok(sampled[25] > sampled[3] * 3, `Loud half (${sampled[25]}) must be significantly taller than quiet half (${sampled[3]})`);
});

test('Sanity: index.html JS parses cleanly and KnitBridge.kt has delay import, balanced braces & zero duplicate imports', () => {
  const html = read('app/src/main/assets/web/index.html');
  const scripts = [...html.matchAll(/<script[^>]*>([\s\S]*?)<\/script>/gi)];
  assert.ok(scripts.length > 0, 'index.html must contain script blocks');
  for (const [, code] of scripts) {
    new Function(code);
  }

  const bridge = read('app/src/main/java/app/getknit/knit/ui/custom/KnitBridge.kt');
  assert.ok(bridge.includes('import kotlinx.coroutines.delay'), 'KnitBridge.kt must import kotlinx.coroutines.delay for seekVoice');
  const imports = bridge.split('\n').filter(l => l.startsWith('import '));
  assert.equal(new Set(imports).size, imports.length, 'KnitBridge.kt must have zero duplicate imports');

  let depth = 0;
  for (const ch of bridge) {
    if (ch === '{') depth++;
    else if (ch === '}') depth--;
  }
  assert.equal(depth, 0, `KnitBridge.kt braces must balance (got ${depth})`);
});

console.log(`\nSummary: ${passed} passed, ${failed} failed`);
if (failed > 0) process.exit(1);
