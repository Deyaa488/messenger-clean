#!/usr/bin/env node
/**
 * Phase 11 / 11.1 Verification Suite — Blue Badge Security Audit & Offline Local-Network Voice Calling
 *
 * Strictly separates:
 *   [A] Executed JS & Real Local Loopback UDP Harness Tests (real Node.js execution)
 *   [B] Simulated Domain & Scenario Matrix Tests (JS mirror of Kotlin logic — NOT kotlinc/JVM)
 *   [C] Static Source & Contract Audits (Kotlin / HTML / Bridge invariants)
 */

import fs from 'node:fs';
import path from 'node:path';
import dgram from 'node:dgram';
import assert from 'node:assert/strict';

const ROOT = process.cwd();
const MOD_KT = path.join(ROOT, 'app/src/main/java/app/getknit/knit/data/CommunityModeration.kt');
const INBOUND_KT = path.join(ROOT, 'app/src/main/java/app/getknit/knit/mesh/InboundPipeline.kt');
const BRIDGE_KT = path.join(ROOT, 'app/src/main/java/app/getknit/knit/ui/custom/KnitBridge.kt');
const LAN_KT = path.join(ROOT, 'app/src/main/java/app/getknit/knit/ui/call/LanInterfaceDiscovery.kt');
const DET_KT = path.join(ROOT, 'app/src/main/java/app/getknit/knit/ui/call/DirectNetworkDetector.kt');
const WIRE_KT = path.join(ROOT, 'app/src/main/java/app/getknit/knit/di/CallWiring.kt');
const RTC_KT = path.join(ROOT, 'app/src/main/java/app/getknit/knit/ui/call/WebRtcCallMedia.kt');
const INDEX_HTML = path.join(ROOT, 'app/src/main/assets/web/index.html');

const modKt = fs.readFileSync(MOD_KT, 'utf8');
const inboundKt = fs.readFileSync(INBOUND_KT, 'utf8');
const bridgeKt = fs.readFileSync(BRIDGE_KT, 'utf8');
const lanKt = fs.readFileSync(LAN_KT, 'utf8');
const detKt = fs.readFileSync(DET_KT, 'utf8');
const wireKt = fs.readFileSync(WIRE_KT, 'utf8');
const rtcKt = fs.readFileSync(RTC_KT, 'utf8');
const html = fs.readFileSync(INDEX_HTML, 'utf8');

let passed = 0;
let failed = 0;
const counts = { A: { p: 0, f: 0 }, B: { p: 0, f: 0 }, C: { p: 0, f: 0 } };

async function test(cat, name, fn) {
  try {
    await fn();
    passed++;
    counts[cat].p++;
    console.log(`  PASS [${cat}] ${name}`);
  } catch (err) {
    failed++;
    counts[cat].f++;
    console.error(`  FAIL [${cat}] ${name}\n       ${err.message}`);
  }
}

console.log('=== Phase 11.1: Security Audit + Offline Local-Network Voice Calling Suite ===\n');

// ============================================================================
// [A] EXECUTED JS & REAL LOCAL LOOPBACK UDP TRANSPORT HARNESS
// ============================================================================

await test('A', 'A1: Embedded JS syntax valid across all <script> blocks in index.html', () => {
  const re = /<script(?:\s[^>]*)?>([\s\S]*?)<\/script>/gi;
  let m;
  let blocks = 0;
  while ((m = re.exec(html)) !== null) {
    if (!m[1].trim()) continue;
    blocks++;
    new Function(m[1]);
  }
  assert.ok(blocks >= 1);
});

await test('A', 'A2: Real local loopback UDP harness — two offline peers exchange signaling & bidirectional media packets without Internet', async () => {
  // Real OS UDP sockets on 127.0.0.1 (does NOT prove Android kernel SoftAP routing or AudioRecord/AudioTrack).
  const peerA = dgram.createSocket('udp4');
  const peerB = dgram.createSocket('udp4');

  const bindSocket = (sock) =>
    new Promise((resolve, reject) => {
      sock.once('error', reject);
      sock.bind(0, '127.0.0.1', () => resolve(sock.address().port));
    });

  const portA = await bindSocket(peerA);
  const portB = await bindSocket(peerB);

  const rxA = [];
  const rxB = [];
  peerA.on('message', (msg) => rxA.push(msg.toString('utf8')));
  peerB.on('message', (msg) => rxB.push(msg.toString('utf8')));

  const sendUdp = (sock, port, payload) =>
    new Promise((resolve, reject) => sock.send(Buffer.from(payload, 'utf8'), port, '127.0.0.1', (e) => (e ? reject(e) : resolve())));

  try {
    await sendUdp(peerA, portB, `OFFER|cand=127.0.0.1:${portA}`);
    await sendUdp(peerB, portA, `ANSWER|cand=127.0.0.1:${portB}`);
    for (let i = 1; i <= 5; i++) {
      await sendUdp(peerA, portB, `RTP_A_${i}`);
      await sendUdp(peerB, portA, `RTP_B_${i}`);
    }
    await new Promise((r) => setTimeout(r, 120));

    const rtpFromA = rxB.filter((x) => x.startsWith('RTP_A_'));
    const rtpFromB = rxA.filter((x) => x.startsWith('RTP_B_'));
    assert.ok(rxB.some((x) => x.startsWith('OFFER|')), 'Peer B must receive OFFER');
    assert.ok(rxA.some((x) => x.startsWith('ANSWER|')), 'Peer A must receive ANSWER');
    assert.equal(rtpFromA.length, 5, 'Peer B must receive all 5 UDP audio frames from A');
    assert.equal(rtpFromB.length, 5, 'Peer A must receive all 5 UDP audio frames from B');
  } finally {
    peerA.close();
    peerB.close();
  }
});

await test('A', 'A3: Executed index.html onCallEvent handler distinguishes walkie_connected (info toast) vs ended (error toast) vs connected (silent)', () => {
  const start = html.indexOf('onCallEvent: function(event, peerId, reasonMsg) {');
  assert.ok(start > 0, 'onCallEvent must exist in index.html');
  const end = html.indexOf('const statusEl = document.getElementById(\'callStatus\');', start);
  assert.ok(end > start, 'native guard block must exist in onCallEvent');
  const nativeGuardBody = html.slice(start + 'onCallEvent: function(event, peerId, reasonMsg) {'.length, end);

  const toasts = [];
  const uiState = { call: { peerId: 'peer1' } };
  const overlayRemoved = [];
  const fn = new Function(
    'window', 'document', 'uiState', 'showToast', 'event', 'peerId', 'reasonMsg',
    nativeGuardBody,
  );
  const fakeWindow = { KnitNative: {} };
  const fakeDoc = {
    getElementById(id) {
      if (id === 'callOverlay') return { classList: { remove: (c) => overlayRemoved.push(c) } };
      if (id === 'callIncomingActions') return { hidden: false };
      return null;
    },
  };
  const showToast = (msg, kind, ms) => toasts.push({ msg, kind, ms });

  fn(fakeWindow, fakeDoc, uiState, showToast, 'connected', 'peer1', '');
  assert.equal(toasts.length, 0, 'connected must not fire error/info toast');
  assert.equal(uiState.call, null);

  fn(fakeWindow, fakeDoc, uiState, showToast, 'walkie_connected', 'peer1', 'Switched to Walkie-Talkie mode');
  assert.equal(toasts.length, 1);
  assert.equal(toasts[0].kind, 'info');
  assert.equal(toasts[0].msg, 'Switched to Walkie-Talkie mode');

  fn(fakeWindow, fakeDoc, uiState, showToast, 'ended', 'peer1', 'Call failed: no audio path found.');
  assert.equal(toasts.length, 2);
  assert.equal(toasts[1].kind, 'error');
  assert.equal(toasts[1].msg, 'Call failed: no audio path found.');
});

// ============================================================================
// [B] SIMULATED DOMAIN & SCENARIO MATRIX TESTS (JS Mirrors of Kotlin Logic)
// ============================================================================

await test('B', 'B1 [SIMULATED]: Blue Badge Security — cosmetic status FX:b=1 spoof rejected by AdminAuthorityPolicy (fail-closed)', () => {
  function isAuthorizedAdmin(senderNodeId, localNodeId, localDevUnlocked, trustedAdmins) {
    if (!senderNodeId || !senderNodeId.trim()) return false;
    if (trustedAdmins.has(senderNodeId)) return true;
    return !!localDevUnlocked && !!localNodeId && !!localNodeId.trim() && senderNodeId === localNodeId;
  }

  const trustedEmpty = new Set(); // Fail-closed default
  assert.equal(isAuthorizedAdmin('attacker-node', 'victim-node', false, trustedEmpty), false);
  assert.equal(isAuthorizedAdmin('attacker-node', 'victim-node', true, trustedEmpty), false);
  assert.equal(isAuthorizedAdmin('', 'victim-node', true, trustedEmpty), false);
  assert.equal(isAuthorizedAdmin('owner-node', 'owner-node', false, trustedEmpty), false);
  assert.equal(isAuthorizedAdmin('owner-node', 'owner-node', true, trustedEmpty), true);

  const trustedPinned = new Set(['pinned-admin-node']);
  assert.equal(isAuthorizedAdmin('pinned-admin-node', 'victim-node', false, trustedPinned), true);
  assert.equal(isAuthorizedAdmin('forged-other-node', 'victim-node', false, trustedPinned), false);
});

await test('B', 'B2 [SIMULATED]: AdminAuthorityPolicy.clampIssuedAt handles Long.MAX_VALUE, Long.MIN_VALUE, 0L, and clock overflow safely', () => {
  const LONG_MAX = 9223372036854775807n;
  const LONG_MIN = -9223372036854775808n;
  const MAX_SKEW = 300000n;

  function clampIssuedAt(issuedAtMs, nowMs) {
    const raw = issuedAtMs > 0n ? issuedAtMs : nowMs;
    const maxAllowed = nowMs > LONG_MAX - MAX_SKEW ? LONG_MAX : nowMs + MAX_SKEW;
    return raw < maxAllowed ? raw : maxAllowed;
  }

  const now = 1700000000000n;
  assert.equal(clampIssuedAt(LONG_MAX, now), now + MAX_SKEW, 'Long.MAX_VALUE must be clamped to now + 5m');
  assert.equal(clampIssuedAt(LONG_MIN, now), now, 'Long.MIN_VALUE falls back to nowMs');
  assert.equal(clampIssuedAt(0n, now), now, '0L falls back to nowMs');
  assert.equal(clampIssuedAt(now - 10000n, now), now - 10000n, 'Valid past timestamp preserved');
  assert.equal(clampIssuedAt(now + 60000n, now), now + 60000n, 'Within-skew future timestamp preserved');
  assert.equal(clampIssuedAt(LONG_MAX, LONG_MAX), LONG_MAX, 'nowMs=Long.MAX_VALUE must not overflow');
  assert.ok(now + MAX_SKEW + 1n > clampIssuedAt(LONG_MAX, now), 'Subsequent revocation after skew window overrides clamped value');
});

await test('B', 'B3 [SIMULATED]: LanInterfaceDiscovery filters loopback, VPN, cellular, P2P, link-local, public, down, and duplicate IPs', () => {
  const ALLOWED = ['ap', 'swlan', 'softap', 'wlan', 'eth', 'rndis', 'en'];
  const EXCLUDED = ['p2p', 'rmnet', 'ccmni', 'tun', 'lo', 'dummy', 'v4-rmnet'];

  const isEligible = (name) => {
    const lower = name.trim().toLowerCase();
    if (!lower) return false;
    if (EXCLUDED.some((p) => lower.startsWith(p))) return false;
    return ALLOWED.some((p) => lower.startsWith(p));
  };
  const isPrivateIpv4 = (ip) => {
    const [a, b] = ip.split('.').map(Number);
    return a === 10 || (a === 172 && b >= 16 && b <= 31) || (a === 192 && b === 168);
  };
  const discover = (snaps, existingNames, existingIps) => {
    const seenNames = new Set(existingNames.map((n) => n.toLowerCase()));
    const seenIps = new Set(existingIps);
    const out = [];
    for (const s of snaps) {
      if (!s.isUp || s.isLoopback || s.isPointToPoint) continue;
      if (!isEligible(s.name)) continue;
      if (seenNames.has(s.name.toLowerCase())) continue;
      const ips = s.ipv4s.filter((ip) => isPrivateIpv4(ip) && !seenIps.has(ip));
      if (!ips.length) continue;
      seenNames.add(s.name.toLowerCase());
      ips.forEach((ip) => seenIps.add(ip));
      out.push({ name: s.name, ipv4s: ips });
    }
    return out;
  };

  const snapshots = [
    { name: 'lo', isUp: true, isLoopback: true, isPointToPoint: false, ipv4s: ['127.0.0.1'] },
    { name: 'tun0', isUp: true, isLoopback: false, isPointToPoint: true, ipv4s: ['10.8.0.2'] },
    { name: 'rmnet_data0', isUp: true, isLoopback: false, isPointToPoint: false, ipv4s: ['10.12.34.56'] },
    { name: 'ccmni0', isUp: true, isLoopback: false, isPointToPoint: false, ipv4s: ['10.20.30.40'] },
    { name: 'p2p-wlan0-0', isUp: true, isLoopback: false, isPointToPoint: false, ipv4s: ['192.168.49.1'] },
    { name: 'wlan0', isUp: true, isLoopback: false, isPointToPoint: false, ipv4s: ['169.254.10.20', '8.8.8.8'] },
    { name: 'ap0', isUp: false, isLoopback: false, isPointToPoint: false, ipv4s: ['192.168.43.1'] },
    { name: 'swlan0', isUp: true, isLoopback: false, isPointToPoint: false, ipv4s: ['192.168.43.1'] },
    { name: 'swlan1', isUp: true, isLoopback: false, isPointToPoint: false, ipv4s: ['192.168.43.1'] }, // duplicate IP
    { name: 'wlan1', isUp: true, isLoopback: false, isPointToPoint: false, ipv4s: ['192.168.137.1'] },
  ];

  const found = discover(snapshots, ['wlan1'], []);
  assert.deepEqual(found, [{ name: 'swlan0', ipv4s: ['192.168.43.1'] }]);
});

await test('B', 'B4 [SIMULATED]: Call state transitions verified individually and in sequence (live transport vs bidirectional audio vs walkie fallback vs failed)', () => {
  function mapBridgeEvent(phase, walkie, degraded, reason) {
    if (phase === 'Calling') return { event: 'calling', msg: '' };
    if (phase === 'Ringing') return { event: 'ringing', msg: '' };
    if (phase === 'Connecting') return { event: 'connecting', msg: '' };
    if (phase === 'Connected') {
      if (walkie) {
        return {
          event: 'walkie_connected',
          msg: degraded ? 'Live audio unavailable — switched to Walkie-Talkie mode (hold to talk).' : '',
        };
      }
      return { event: 'connected', msg: '' };
    }
    if (phase === 'Reconnecting') return { event: 'reconnecting', msg: '' };
    if (phase === 'Ended') {
      return {
        event: 'ended',
        msg: reason === 'no_route' ? 'Call failed: no audio path found.' : '',
      };
    }
    throw new Error(`Unknown phase ${phase}`);
  }

  // Individual transitions
  assert.equal(mapBridgeEvent('Calling', false, false, null).event, 'calling');
  assert.equal(mapBridgeEvent('Ringing', false, false, null).event, 'ringing');
  assert.equal(mapBridgeEvent('Connecting', false, false, null).event, 'connecting');
  assert.equal(mapBridgeEvent('Connected', false, false, null).event, 'connected');
  assert.equal(mapBridgeEvent('Reconnecting', false, false, null).event, 'reconnecting');

  // Full sequence: live call connects -> loses path -> degrades to walkie -> ends
  const seq = [
    mapBridgeEvent('Calling', false, false, null),
    mapBridgeEvent('Ringing', false, false, null),
    mapBridgeEvent('Connecting', false, false, null),
    mapBridgeEvent('Connected', false, false, null),
    mapBridgeEvent('Reconnecting', false, false, null),
    mapBridgeEvent('Connected', true, true, null),
    mapBridgeEvent('Ended', true, true, 'hangup'),
  ];
  assert.deepEqual(
    seq.map((x) => x.event),
    ['calling', 'ringing', 'connecting', 'connected', 'reconnecting', 'walkie_connected', 'ended'],
  );
  assert.ok(seq[5].msg.includes('Walkie-Talkie'), 'Degraded walkie fallback must carry user-visible notice');

  // Bidirectional audio confirmation requires BOTH txPackets > 0 and rxPackets > 0
  const diag = (tx, rx) => ({ transport_connected: true, remote_audio_received: rx > 0, bidirectional_audio_confirmed: tx > 0 && rx > 0 });
  assert.equal(diag(0, 0).bidirectional_audio_confirmed, false, 'ICE connected alone is NOT bidirectional audio');
  assert.equal(diag(40, 0).bidirectional_audio_confirmed, false, 'One-way TX is NOT bidirectional audio');
  assert.equal(diag(0, 40).bidirectional_audio_confirmed, false, 'One-way RX is NOT bidirectional audio');
  assert.equal(diag(40, 42).bidirectional_audio_confirmed, true, 'Both TX and RX > 0 confirms bidirectional audio');

  // No-walkie failure ends honestly with no_route
  const failedEnd = mapBridgeEvent('Ended', false, false, 'no_route');
  assert.equal(failedEnd.event, 'ended');
  assert.ok(failedEnd.msg.includes('no audio path'));
});

await test('B', 'B5 [SIMULATED]: Hotspot toggled ON mid-call, OFF mid-call, and NEVER enabled — DirectNetworkDetector handle 0L lifecycle', () => {
  function createDetector(getLan) {
    const events = [];
    let reportedGroup = null;
    let reportedLan = null;
    let reportedLanSig = '';
    let destroyed = false;
    const UNBOUND = 0;

    const sigOf = (info) => (info ? `${info.name}:${info.ips.join(',')}` : '');

    function refreshLocalLanInterfaces() {
      if (destroyed) return;
      if (reportedGroup != null) return;
      const lanInfo = getLan();
      const newSig = sigOf(lanInfo);
      if (newSig === reportedLanSig) return;
      const hadOld = reportedLan != null;
      reportedLan = lanInfo;
      reportedLanSig = newSig;
      if (hadOld) events.push({ op: 'disconnect', handle: UNBOUND });
      if (lanInfo != null && !destroyed) events.push({ op: 'connect', handle: UNBOUND, name: lanInfo.name, ips: lanInfo.ips });
    }

    function onLink(groupInfo) {
      if (destroyed) return;
      const oldGroup = reportedGroup;
      const hadLan = reportedLan != null;
      reportedGroup = groupInfo;
      if (groupInfo != null) {
        reportedLan = null;
        reportedLanSig = '';
      }
      if (oldGroup != null || (groupInfo != null && hadLan)) events.push({ op: 'disconnect', handle: UNBOUND });
      if (groupInfo != null && !destroyed) {
        events.push({ op: 'connect', handle: UNBOUND, name: groupInfo.name, ips: groupInfo.ips });
      } else if (groupInfo == null && !destroyed) {
        refreshLocalLanInterfaces();
      }
    }

    function destroy() {
      destroyed = true;
      reportedGroup = null;
      reportedLan = null;
      reportedLanSig = '';
    }

    return { refreshLocalLanInterfaces, onLink, destroy, events };
  }

  // Case 1: Hotspot NEVER enabled
  let lan = null;
  const detNever = createDetector(() => lan);
  detNever.refreshLocalLanInterfaces();
  detNever.refreshLocalLanInterfaces();
  assert.equal(detNever.events.length, 0, 'No hotspot means zero synthetic network announcements');

  // Case 2: Hotspot toggled ON mid-call, then OFF mid-call
  lan = null;
  const detToggle = createDetector(() => lan);
  detToggle.refreshLocalLanInterfaces(); // call starts before hotspot is on
  assert.equal(detToggle.events.length, 0);

  lan = { name: 'ap0', ips: ['192.168.43.1'] }; // hotspot enabled mid-call -> ICE restart refreshes
  detToggle.refreshLocalLanInterfaces();
  assert.deepEqual(detToggle.events, [{ op: 'connect', handle: 0, name: 'ap0', ips: ['192.168.43.1'] }]);

  lan = null; // hotspot turned OFF mid-call -> DISCONNECTED refreshes
  detToggle.refreshLocalLanInterfaces();
  assert.deepEqual(detToggle.events, [
    { op: 'connect', handle: 0, name: 'ap0', ips: ['192.168.43.1'] },
    { op: 'disconnect', handle: 0 },
  ]);
});

await test('B', 'B6 [SIMULATED]: Rapid repeated refreshLocalLanInterfaces() deduplication, destroy() race, and Wi-Fi Direct onLink() 0L handover', () => {
  let lan = { name: 'swlan0', ips: ['192.168.43.1'] };
  const events = [];
  let reportedGroup = null;
  let reportedLan = null;
  let reportedLanSig = '';
  let destroyed = false;
  const sigOf = (info) => (info ? `${info.name}:${info.ips.join(',')}` : '');

  function refresh() {
    if (destroyed || reportedGroup != null) return;
    const info = lan;
    const s = sigOf(info);
    if (s === reportedLanSig) return;
    const hadOld = reportedLan != null;
    reportedLan = info;
    reportedLanSig = s;
    if (hadOld) events.push('disconnect:0');
    if (info != null && !destroyed) events.push(`connect:0:${info.name}`);
  }
  function onLink(group) {
    if (destroyed) return;
    const oldG = reportedGroup;
    const hadL = reportedLan != null;
    reportedGroup = group;
    if (group != null) { reportedLan = null; reportedLanSig = ''; }
    if (oldG != null || (group != null && hadL)) events.push('disconnect:0');
    if (group != null && !destroyed) events.push(`connect:0:${group.name}`);
    else if (group == null && !destroyed) refresh();
  }
  function destroy() {
    destroyed = true;
    reportedGroup = null;
    reportedLan = null;
    reportedLanSig = '';
  }

  // 10 rapid repeated refreshes -> exactly 1 connect
  for (let i = 0; i < 10; i++) refresh();
  assert.deepEqual(events, ['connect:0:swlan0']);

  // Wi-Fi Direct group arrives -> cleanly disconnects LAN on 0L, connects group on 0L
  onLink({ name: 'p2p-wlan0-0', ips: ['192.168.49.1'] });
  assert.deepEqual(events, ['connect:0:swlan0', 'disconnect:0', 'connect:0:p2p-wlan0-0']);

  // Refresh while group active -> ignored (no handle 0L collision)
  refresh();
  assert.equal(events.length, 3);

  // Wi-Fi Direct group ends -> disconnects group, restores SoftAP LAN immediately
  onLink(null);
  assert.deepEqual(events, ['connect:0:swlan0', 'disconnect:0', 'connect:0:p2p-wlan0-0', 'disconnect:0', 'connect:0:swlan0']);

  // Destroy -> subsequent refreshes and onLink are no-ops
  destroy();
  lan = { name: 'ap0', ips: ['192.168.43.2'] };
  refresh();
  onLink({ name: 'p2p-wlan0-1', ips: ['192.168.49.2'] });
  assert.equal(events.length, 5, 'No observer callbacks may fire after destroy()');
});

await test('B', 'B7 [SIMULATED]: Two near-simultaneous call attempts (glare) between same pair resolve deterministically without BUSY leak', () => {
  // Mirrors CallManager glare tie-breaker: lexicographically higher NodeId wins outgoing offer; loser adopts peer's offer.
  function resolveGlare(meId, peerId, myCallId, peerCallId) {
    const iWin = meId > peerId;
    return iWin
      ? { keptCallId: myCallId, droppedCallId: peerCallId, action: 'keep_outgoing' }
      : { keptCallId: peerCallId, droppedCallId: myCallId, action: 'adopt_incoming' };
  }

  const resA = resolveGlare('node-A', 'node-B', 'call-from-A', 'call-from-B');
  const resB = resolveGlare('node-B', 'node-A', 'call-from-B', 'call-from-A');
  assert.equal(resA.keptCallId, resB.keptCallId, 'Both sides must converge on the exact same call ID');
  assert.equal(resA.action, 'adopt_incoming');
  assert.equal(resB.action, 'keep_outgoing');
});

await test('B', 'B8 [SIMULATED]: Call attempted while previous call or VoiceRecorder/VoicePlayer resources are active releases safely', () => {
  // 1. VoiceRecorder + VoicePlayer contention guard
  let recorderActive = true;
  let recorderCancelledOnMain = false;
  let jsStateReset = false;
  let playerStopped = false;

  function startVoiceCallOnMain() {
    if (recorderActive) {
      recorderActive = false;
      recorderCancelledOnMain = true;
      jsStateReset = true;
    }
    playerStopped = true;
  }
  startVoiceCallOnMain();
  assert.equal(recorderCancelledOnMain, true);
  assert.equal(jsStateReset, true);
  assert.equal(playerStopped, true);

  // 2. WebRtcCallMedia open-session tracking while previous session is still closing
  const openSessions = [];
  let tapRunning = false;
  let moduleDisposed = false;

  function openSession(id) {
    if (openSessions.length === 0) tapRunning = true;
    openSessions.push(id);
  }
  function closeSession(id) {
    const idx = openSessions.indexOf(id);
    if (idx >= 0) openSessions.splice(idx, 1);
    if (openSessions.length === 0) tapRunning = false;
  }
  function canDisposeModule() {
    return openSessions.length === 0;
  }

  openSession('call-1');
  // call-2 opens before call-1 finishes closing (glare / rapid redial)
  openSession('call-2');
  assert.equal(canDisposeModule(), false, 'Audio module must not be disposed while call-1/call-2 are open');
  closeSession('call-1');
  assert.equal(tapRunning, true, 'Closing call-1 must NOT stop CaptureTap while call-2 is still active');
  assert.equal(canDisposeModule(), false);
  closeSession('call-2');
  assert.equal(tapRunning, false, 'CaptureTap stops once all sessions are closed');
  assert.equal(canDisposeModule(), true);
});

// ============================================================================
// [C] STATIC SOURCE & CONTRACT AUDITS (Kotlin / Security / Bridge Parity)
// ============================================================================

await test('C', 'C1: Security — AdminAuthorityPolicy enforced at ALL 3 authority sites (InboundPipeline, KnitBridge replay, KnitBridge toUiMessage) with valid identifiers', () => {
  assert.ok(modKt.includes('object AdminAuthorityPolicy'));
  assert.ok(modKt.includes('val TRUSTED_ADMIN_NODE_IDS: Set<String> = emptySet()'));
  assert.ok(modKt.includes('fun clampIssuedAt(issuedAtMs: Long, nowMs: Long): Long'));
  assert.ok(modKt.includes('AdminAuthorityPolicy.clampIssuedAt(cmd.issuedAtMs, nowMs)'));

  assert.ok(inboundKt.includes('AdminAuthorityPolicy.isAuthorizedAdmin('));
  const inModSlice = inboundKt.slice(inboundKt.indexOf('val isModControl ='), inboundKt.indexOf('val isModControl =') + 900);
  assert.equal(inModSlice.includes('DevCosmeticsCodec'), false, 'InboundPipeline must NEVER derive senderIsDev from DevCosmeticsCodec');

  // Verify BOTH KnitBridge sites use AdminAuthorityPolicy and valid `localNodeId = myNodeId` (never undefined `myId`)
  const matches = bridgeKt.match(/AdminAuthorityPolicy\.isAuthorizedAdmin\([\s\S]*?\)/g) || [];
  assert.equal(matches.length, 2, `Expected 2 AdminAuthorityPolicy sites in KnitBridge.kt, found ${matches.length}`);
  for (const m of matches) {
    assert.ok(m.includes('localNodeId = myNodeId'), `KnitBridge site must pass myNodeId, got:\n${m}`);
    assert.equal(m.includes('localNodeId = myId'), false, 'Must not reference out-of-scope myId');
  }
  // Ensure no DevCosmeticsCodec appears near applyCommand in KnitBridge
  let idx = 0;
  while ((idx = bridgeKt.indexOf('moderationEngine.applyCommand(', idx)) !== -1) {
    const windowBefore = bridgeKt.slice(Math.max(0, idx - 450), idx);
    assert.equal(windowBefore.includes('DevCosmeticsCodec'), false, 'No moderationEngine.applyCommand site may depend on DevCosmeticsCodec');
    idx += 30;
  }
});

await test('C', 'C2: Voice Calling — DirectNetworkDetector uses UNBOUND_HANDLE=0L, destroyed guard, P2P coordination; WebRtcCallMedia refreshes on open/DISCONNECTED/restart', () => {
  assert.equal(detKt.includes('LAN_HANDLE_BASE'), false, 'Broken synthetic negative LAN_HANDLE_BASE (-100L) must be removed');
  assert.equal(detKt.includes('-100L'), false, 'Negative -100L handle must not exist');
  assert.ok(detKt.includes('private const val UNBOUND_HANDLE = 0L'));
  assert.ok(detKt.includes('@Volatile private var destroyed = false'));
  assert.ok(detKt.includes('fun refreshLocalLanInterfaces()'));
  assert.ok(detKt.includes('observer.onNetworkConnect(lanInfo)'));
  assert.ok(detKt.includes('if (reported != null)'));

  assert.ok(lanKt.includes('fun hasActiveLocalLanInterface('));
  assert.ok(wireKt.includes('if (LanInterfaceDiscovery.hasActiveLocalLanInterface()) return true'));

  const refreshMatches = rtcKt.match(/DirectNetworkDetector\.current\?\.refreshLocalLanInterfaces\(\)/g) || [];
  assert.equal(refreshMatches.length, 3, `Expected 3 refreshLocalLanInterfaces() calls in WebRtcCallMedia.kt (open, DISCONNECTED, restart), found ${refreshMatches.length}`);
  assert.ok(rtcKt.includes('call_diag: transport_connected=true'));
  assert.ok(rtcKt.includes('packets_sent=$txPackets packets_received=$rxPackets'));
  assert.ok(rtcKt.includes('bidirectional_audio_confirmed=${txOk && rxOk}'));
});

await test('C', 'C3: Call State & Audio Lifecycle — KnitBridge cancels VoiceRecorder safely on Main scope, stops VoicePlayer, and distinguishes walkie_connected vs connected', () => {
  const startCallSlice = bridgeKt.slice(bridgeKt.indexOf('fun startVoiceCall('), bridgeKt.indexOf('fun endVoiceCall('));
  assert.ok(startCallSlice.includes('scope.launch {'), 'startVoiceCall must dispatch recorder cleanup on Main scope');
  assert.ok(startCallSlice.indexOf('scope.launch {') < startCallSlice.indexOf('voiceRecorder.cancel()'), 'voiceRecorder.cancel() must run INSIDE scope.launch, never on Binder thread');
  assert.ok(startCallSlice.includes('onVoiceRecordingState(false, 0, \'\')'), 'Must sync WebView recording state when cancelling recorder');
  assert.ok(startCallSlice.includes('voicePlayer.stop()'), 'Must stop VoicePlayer before acquiring call audio');

  assert.ok(bridgeKt.includes('CallPhase.Connected -> if (callState.walkie) "walkie_connected" else "connected"'), 'KnitBridge must emit distinct walkie_connected event');
  assert.ok(bridgeKt.includes('callState.walkie != lastWalkie'), 'KnitBridge must detect live -> walkie transition');
  assert.ok(html.includes("event === 'walkie_connected'"), 'index.html must handle walkie_connected event');
});

await test('C', 'C4: All modified Kotlin files have balanced braces and zero duplicate imports', () => {
  for (const fp of [MOD_KT, INBOUND_KT, BRIDGE_KT, LAN_KT, DET_KT, WIRE_KT, RTC_KT]) {
    const txt = fs.readFileSync(fp, 'utf8');
    const imports = txt.split('\n').filter((l) => l.startsWith('import '));
    assert.equal(imports.length, new Set(imports).size, `Duplicate import in ${path.basename(fp)}`);
    const opens = (txt.match(/\{/g) || []).length;
    const closes = (txt.match(/\}/g) || []).length;
    assert.equal(opens, closes, `Unbalanced braces in ${path.basename(fp)}: {=${opens} }=${closes}`);
  }
});

console.log(`\nSummary: ${passed} passed, ${failed} failed (A-Executed: ${counts.A.p}/${counts.A.p + counts.A.f}, B-Simulated: ${counts.B.p}/${counts.B.p + counts.B.f}, C-Static: ${counts.C.p}/${counts.C.p + counts.C.f})`);
if (failed > 0) process.exit(1);
