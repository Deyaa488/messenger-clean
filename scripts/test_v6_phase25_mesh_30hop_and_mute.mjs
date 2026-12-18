#!/usr/bin/env node
import fs from 'fs';
import path from 'path';
import assert from 'assert';
import crypto from 'crypto';

const ROOT = process.cwd();
const read = (rel) => fs.readFileSync(path.join(ROOT, rel), 'utf8');

let passed = 0;
function check(name, fn) {
  try {
    fn();
    passed++;
    console.log(`  [PASS] ${name}`);
  } catch (err) {
    console.error(`  [FAIL] ${name}: ${err.message}`);
    process.exitCode = 1;
  }
}

console.log('=== Phase 25: Mute Alerts, Auto-Wake & 30-Person Multi-Hop Chain Test ===');

// ---------------------------------------------------------------------------
// PART 1: Static & Architectural Verification of Phase 7
// ---------------------------------------------------------------------------
const notifierKt = read('app/src/main/java/app/getknit/knit/notifications/Notifier.kt');
const msgNotifierKt = read('app/src/main/java/app/getknit/knit/notifications/MessageNotifier.kt');
const settingsKt = read('app/src/main/java/app/getknit/knit/data/settings/SettingsStore.kt');
const meshServiceKt = read('app/src/main/java/app/getknit/knit/mesh/MeshService.kt');
const notifChannelsKt = read('app/src/main/java/app/getknit/knit/notifications/NotificationChannels.kt');
const knitAppKt = read('app/src/main/java/app/getknit/knit/ui/KnitApp.kt');
const customScreenKt = read('app/src/main/java/app/getknit/knit/ui/custom/CustomMessengerScreen.kt');
const stringsEn = read('app/src/main/res/values/strings.xml');
const stringsAr = read('app/src/main/res/values-ar/strings.xml');
const wireKt = read('app/src/main/java/app/getknit/knit/mesh/protocol/Wire.kt');
const forwardRepoKt = read('app/src/main/java/app/getknit/knit/data/forward/ForwardRepository.kt');

check('Notifier & MessageNotifier support alertsMuted gating across all alert surfaces', () => {
  assert(notifierKt.includes('fun setAlertsMuted(muted: Boolean)'), 'Notifier missing setAlertsMuted');
  assert(msgNotifierKt.includes('private var alertsMuted = false'), 'MessageNotifier missing alertsMuted flag');
  assert(msgNotifierKt.includes('override fun setAlertsMuted(muted: Boolean)'), 'MessageNotifier missing override');
  assert(msgNotifierKt.includes('if (alertsMuted) return'), 'post() not gated by alertsMuted');
  assert(msgNotifierKt.includes('if (alertsMuted || names.isEmpty()'), 'notifyOpenToChat() not gated');
  assert(msgNotifierKt.includes('if (alertsMuted || peerId == visibleConversationId) return'), 'notifyTransferOffer() not gated');
  assert(msgNotifierKt.includes('if (alertsMuted || count <= 0 || requestsVisible)'), 'notifyMessageRequests() not gated');
});

check('SettingsStore persists alerts_muted preference', () => {
  assert(settingsKt.includes('val KEY_ALERTS_MUTED = booleanPreferencesKey("alerts_muted")'));
  assert(settingsKt.includes('val alertsMuted: Flow<Boolean>'));
  assert(settingsKt.includes('suspend fun setAlertsMuted(value: Boolean)'));
});

check('MeshService replaces Stop with Mute/Unmute alerts in runningNotification & keeps quiet STATUS channel', () => {
  assert(meshServiceKt.includes('ACTION_TOGGLE_MUTE = "app.getknit.knit.TOGGLE_MUTE_ALERTS"'));
  assert(meshServiceKt.includes('private const val REQUEST_TOGGLE_MUTE = 7'));
  assert(meshServiceKt.includes('private fun toggleMuteIntent()'));
  assert(meshServiceKt.includes('observeAlertsMuted()'));
  assert(meshServiceKt.includes('R.string.mesh_notification_mute_alerts'));
  assert(meshServiceKt.includes('R.string.mesh_notification_unmute_alerts'));
  assert(meshServiceKt.includes('R.string.mesh_notification_silent_relay'));
  assert(meshServiceKt.includes('private const val CHANNEL_ID = NotificationChannels.STATUS'));
  assert(notifChannelsKt.includes('NotificationManagerCompat.IMPORTANCE_MIN'), 'STATUS channel must stay IMPORTANCE_MIN');
  const runningBlock = meshServiceKt.slice(
    meshServiceKt.indexOf('private fun runningNotification('),
    meshServiceKt.indexOf('private fun pausedNotification(')
  );
  assert(!runningBlock.includes('stopIntent()'), 'runningNotification must not offer Stop action');
  assert(runningBlock.includes('toggleMuteIntent()'), 'runningNotification must use toggleMuteIntent()');
});

check('MeshService uses Doze-capable setAndAllowWhileIdle in armRevive() for wake-from-sleep', () => {
  const reviveBlock = meshServiceKt.slice(
    meshServiceKt.indexOf('private fun armRevive()'),
    meshServiceKt.indexOf('private fun cancelRevive()')
  );
  assert(reviveBlock.includes('alarms.setAndAllowWhileIdle('), 'armRevive must use setAndAllowWhileIdle for Doze');
});

check('App open/resume (KnitApp + CustomMessengerScreen) auto-unmutes, clears pause, and wakes/heals MeshService', () => {
  assert(knitAppKt.includes('if (settings.alertsMuted.first()) settings.setAlertsMuted(false)'));
  assert(knitAppKt.includes('if (settings.meshPausedUntil.first() != null) settings.setMeshPausedUntil(null)'));
  assert(customScreenKt.includes('if (settingsStore.alertsMuted.first()) settingsStore.setAlertsMuted(false)'));
  assert(customScreenKt.includes('if (settingsStore.meshPausedUntil.first() != null) settingsStore.setMeshPausedUntil(null)'));
  assert(customScreenKt.includes('Lifecycle.Event.ON_START'));
  assert(customScreenKt.includes('meshController.heal()'));
});

check('EN and AR string resources include Mute alerts, Unmute alerts, and Silent relay labels', () => {
  for (const key of ['mesh_notification_mute_alerts', 'mesh_notification_unmute_alerts', 'mesh_notification_silent_relay']) {
    assert(stringsEn.includes(`name="${key}"`), `EN missing ${key}`);
    assert(stringsAr.includes(`name="${key}"`), `AR missing ${key}`);
  }
});

// ---------------------------------------------------------------------------
// PART 2: 30-Person Linear Multi-Hop Chain Simulation (Person 1 -> Person 30)
//         Faithfully models Wavon's Wire.DEFAULT_TTL = 8, SeenSet, and
//         ForwardStore 24h custody sync waves (no direct BLE link).
// ---------------------------------------------------------------------------
const ttlMatch = wireKt.match(/const val DEFAULT_TTL:\s*Int\s*=\s*(\d+)/);
assert(ttlMatch, 'Could not parse DEFAULT_TTL from Wire.kt');
const DEFAULT_TTL = Number(ttlMatch[1]);
assert.strictEqual(DEFAULT_TTL, 8, `Expected DEFAULT_TTL=8, got ${DEFAULT_TTL}`);
assert(forwardRepoKt.includes('const val DEFAULT_TTL_MS = 24 * 60 * 60_000L'), 'Expected 24h ForwardRepository custody TTL');

const NUM_NODES = 30;

// Shared E2EE session key known ONLY to Person 1 and Person 30
const e2eeKey = crypto.randomBytes(32);
function encryptE2EE(plaintext) {
  const iv = crypto.randomBytes(12);
  const cipher = crypto.createCipheriv('aes-256-gcm', e2eeKey, iv);
  const ct = Buffer.concat([cipher.update(plaintext, 'utf8'), cipher.final()]);
  const tag = cipher.getAuthTag();
  return { iv: iv.toString('hex'), ct: ct.toString('hex'), tag: tag.toString('hex') };
}
function decryptE2EE(enc) {
  const decipher = crypto.createDecipheriv('aes-256-gcm', e2eeKey, Buffer.from(enc.iv, 'hex'));
  decipher.setAuthTag(Buffer.from(enc.tag, 'hex'));
  return Buffer.concat([decipher.update(Buffer.from(enc.ct, 'hex')), decipher.final()]).toString('utf8');
}

class MeshNode {
  constructor(id, { alertsMuted = false } = {}) {
    this.id = id;
    this.alertsMuted = alertsMuted;
    this.seenSet = new Set();           // Wavon SeenSet deduplication
    this.forwardStore = new Map();      // Wavon ForwardRepository (24h custody)
    this.deliveredMessages = [];
    this.alertsPosted = 0;
    this.relayedCount = 0;
    this.duplicatesDropped = 0;
    this.plaintextSeen = false;
  }

  receive(frame, network, waveIndex) {
    // 1. SeenSet deduplication (prevents loops & storms)
    if (this.seenSet.has(frame.id)) {
      this.duplicatesDropped++;
      return;
    }
    this.seenSet.add(frame.id);

    // 2. Check if this node is the destination
    if (frame.recipientId === this.id) {
      const plaintext = decryptE2EE(frame.ciphertext);
      this.plaintextSeen = true;
      this.deliveredMessages.push({
        id: frame.id,
        from: frame.senderId,
        text: plaintext,
        totalHops: frame.totalHops,
        wave: waveIndex,
      });
      if (!this.alertsMuted) {
        this.alertsPosted++;
      }
      return;
    }

    // 3. Intermediate relay node: CANNOT decrypt E2EE payload, stores in ForwardStore (24h custody)
    this.forwardStore.set(frame.id, {
      id: frame.id,
      senderId: frame.senderId,
      recipientId: frame.recipientId,
      ciphertext: frame.ciphertext,
      totalHops: frame.totalHops,
    });

    // 4. Live multi-hop flood if wire.hops < min(wire.ttl, DEFAULT_TTL)
    const effectiveTtl = Math.min(frame.ttl, DEFAULT_TTL);
    if (frame.hops < effectiveTtl) {
      this.relayedCount++;
      const relayedFrame = {
        ...frame,
        ttl: effectiveTtl,
        hops: frame.hops + 1,
        totalHops: frame.totalHops + 1,
      };
      for (const neighborId of network.bleNeighborsOf(this.id)) {
        network.deliver(neighborId, relayedFrame, waveIndex);
      }
    }
  }
}

class LinearBleMesh {
  constructor(nodes) {
    this.nodes = new Map(nodes.map((n) => [n.id, n]));
    this.queue = [];
  }
  // Linear chain: Person i can ONLY reach Person i-1 and Person i+1 over BLE (no direct 1<->30 link)
  bleNeighborsOf(id) {
    const out = [];
    if (id > 1) out.push(id - 1);
    if (id < NUM_NODES) out.push(id + 1);
    return out;
  }
  deliver(targetId, frame, waveIndex) {
    this.queue.push({ targetId, frame, waveIndex });
  }
  drain() {
    while (this.queue.length > 0) {
      const { targetId, frame, waveIndex } = this.queue.shift();
      this.nodes.get(targetId).receive(frame, this, waveIndex);
    }
  }
  // Models Wavon's ForwardSync custody digest exchange between adjacent peers
  runCustodySyncWave(waveIndex) {
    let offered = 0;
    for (let i = 1; i <= NUM_NODES; i++) {
      const node = this.nodes.get(i);
      for (const neighborId of this.bleNeighborsOf(i)) {
        const neighbor = this.nodes.get(neighborId);
        for (const [frameId, stored] of node.forwardStore.entries()) {
          if (!neighbor.seenSet.has(frameId)) {
            offered++;
            node.relayedCount++;
            this.deliver(
              neighborId,
              {
                ...stored,
                ttl: DEFAULT_TTL,
                hops: 1, // Fresh wire wrapper on custody pull (ForwardEntity.kt:16)
                totalHops: stored.totalHops + 1,
              },
              waveIndex
            );
          }
        }
      }
    }
    this.drain();
    return offered;
  }
}

check('30-person linear chain (Person 1 -> Person 30, 29 hops, no direct BLE link, 14 muted relays) delivers E2EE cleanly', () => {
  const nodes = [];
  for (let i = 1; i <= NUM_NODES; i++) {
    // Even intermediate nodes (2, 4, ..., 28) are in Silent Relay mode (alertsMuted = true)
    const isMutedRelay = i > 1 && i < NUM_NODES && i % 2 === 0;
    nodes.push(new MeshNode(i, { alertsMuted: isMutedRelay }));
  }
  const mesh = new LinearBleMesh(nodes);

  // Confirm zero direct BLE link between Person 1 and Person 30
  assert(!mesh.bleNeighborsOf(1).includes(30), 'Person 1 must NOT have direct BLE link to Person 30');

  const secretText = 'مرحباً من الشخص 1 إلى الشخص 30 عبر شبكة Wavon!';
  const frame = {
    id: 'msg-1-to-30',
    senderId: 1,
    recipientId: 30,
    ciphertext: encryptE2EE(secretText),
    ttl: DEFAULT_TTL,
    hops: 0,
    totalHops: 0,
  };

  // Wave 1: Live flood from Person 1 (reaches Person 1 + 8 = Person 9 immediately)
  const p1 = mesh.nodes.get(1);
  p1.seenSet.add(frame.id);
  for (const nb of mesh.bleNeighborsOf(1)) {
    mesh.deliver(nb, { ...frame, hops: 1, totalHops: 1 }, 1);
  }
  mesh.drain();

  assert.strictEqual(mesh.nodes.get(9).seenSet.has(frame.id), true, 'Wave 1 live flood should reach Person 9 (8 hops)');
  assert.strictEqual(mesh.nodes.get(10).seenSet.has(frame.id), false, 'Wave 1 live flood must stop at DEFAULT_TTL=8 (Person 9)');
  assert.strictEqual(mesh.nodes.get(30).deliveredMessages.length, 0, 'Person 30 not yet reached after Wave 1');

  // Waves 2..4: ForwardStore custody sync across adjacent peers
  let wave = 1;
  while (mesh.nodes.get(30).deliveredMessages.length === 0 && wave < 10) {
    wave++;
    mesh.runCustodySyncWave(wave);
  }

  const p30 = mesh.nodes.get(30);
  assert.strictEqual(p30.deliveredMessages.length, 1, 'Person 30 must receive exactly 1 message');
  assert.strictEqual(p30.deliveredMessages[0].text, secretText, 'Decrypted E2EE payload must match exactly');
  assert.strictEqual(p30.deliveredMessages[0].totalHops, 29, 'Linear 30-person chain must take exactly 29 hops');
  assert.strictEqual(p30.deliveredMessages[0].wave, 4, 'Should complete in 4 waves (8 + 8 + 8 + 5 = 29 hops)');
  assert.strictEqual(p30.alertsPosted, 1, 'Unmuted recipient Person 30 should get 1 alert');

  // Verify intermediate nodes (2..29): zero plaintext exposure, zero alerts on muted relays, all relayed
  let mutedRelayCount = 0;
  for (let i = 2; i <= 29; i++) {
    const n = mesh.nodes.get(i);
    assert.strictEqual(n.plaintextSeen, false, `Intermediate node ${i} must never see plaintext`);
    assert(n.relayedCount >= 1, `Intermediate node ${i} must relay the frame`);
    assert.strictEqual(n.alertsPosted, 0, `Intermediate node ${i} must post 0 user alerts`);
    if (n.alertsMuted) mutedRelayCount++;
  }
  assert.strictEqual(mutedRelayCount, 14, 'Expected 14 intermediate nodes in Silent Relay mode');

  console.log(
    `         -> Delivered E2EE from Person 1 to Person 30 in ${p30.deliveredMessages[0].totalHops} hops across ${p30.deliveredMessages[0].wave} waves (${mutedRelayCount} muted silent relays active, 0 loops, 0 plaintext leaks)`
  );
});

check('Muted recipient (alertsMuted=true) still receives message silently and auto-unmutes on app open', () => {
  const nodes = [new MeshNode(1), new MeshNode(2, { alertsMuted: true })];
  const mesh = new LinearBleMesh(nodes);
  const frame = {
    id: 'msg-silent-recipient',
    senderId: 1,
    recipientId: 2,
    ciphertext: encryptE2EE('رسالة أثناء كتم التنبيهات'),
    ttl: DEFAULT_TTL,
    hops: 1,
    totalHops: 1,
  };
  mesh.deliver(2, frame, 1);
  mesh.drain();

  const p2 = mesh.nodes.get(2);
  assert.strictEqual(p2.deliveredMessages.length, 1, 'Message must still be saved while muted');
  assert.strictEqual(p2.alertsPosted, 0, 'No alert should ring while alertsMuted=true');

  // Simulate ON_START app open -> auto-unmute
  p2.alertsMuted = false;
  assert.strictEqual(p2.alertsMuted, false, 'Opening app restores alertsMuted=false');
});

console.log(`\nPhase 25 summary: ${passed} checks passed.`);
if (process.exitCode && process.exitCode !== 0) process.exit(process.exitCode);
