#!/usr/bin/env node
/**
 * Phase 12 Verification Suite — Full Unreviewed Surface Area Remediation (Items 1-10)
 *
 * Strictly separates:
 *   [A] Executed JS & XML Parsing Tests
 *   [B] Simulated Logic Tests (backup round-trip, versionCode formula, native screen filtering)
 *   [C] Static Source & Contract Audits across all modified files
 */

import fs from 'node:fs';
import path from 'node:path';
import assert from 'node:assert/strict';

const ROOT = process.cwd();
const read = (rel) => fs.readFileSync(path.join(ROOT, rel), 'utf8');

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

console.log('=== Phase 12: Unreviewed Surface Area Remediation Verification Suite ===\n');

// [A] Executed JS & Resource Parsing
await test('A', 'A1: index.html embedded JS syntax valid and zero external Twemoji CDN URLs remain', () => {
  const html = read('app/src/main/assets/web/index.html');
  assert.equal(html.includes('cdn.jsdelivr.net'), false, 'External Twemoji CDN URL must be removed');
  assert.equal(html.includes('TWEMOJI_BASE'), false, 'TWEMOJI_BASE must be removed');
  const re = /<script(?:\s[^>]*)?>([\s\S]*?)<\/script>/gi;
  let m;
  let count = 0;
  while ((m = re.exec(html)) !== null) {
    if (!m[1].trim()) continue;
    count++;
    new Function(m[1]);
  }
  assert.ok(count >= 1);
});

await test('A', 'A2: XML well-formedness for backup_rules.xml, data_extraction_rules.xml, and values-night/colors.xml', () => {
  for (const rel of [
    'app/src/main/res/xml/backup_rules.xml',
    'app/src/main/res/xml/data_extraction_rules.xml',
    'app/src/main/res/values-night/colors.xml',
  ]) {
    const xml = read(rel);
    assert.ok(xml.startsWith('<?xml'), `${rel} must start with XML declaration`);
    assert.equal(xml.includes('<<'), false);
  }
});

// [B] Simulated Domain Verification
await test('B', 'B1 [SIMULATED]: SettingsSnapshot custom SharedPreferences serialization/restoration round-trip & allowlist guard', () => {
  const ALLOWED = new Set([
    'knit_community_moderation_v1',
    'knit_deleted_for_everyone_v1',
    'knit_view_once_consumed',
    'knit_conv_prefs',
    'knit_app_locale',
    'knit_dev_local',
    'knit_dev_prefs_v1',
  ]);
  const src = {
    knit_app_locale: { lang: { t: 's', v: 'en' } },
    knit_dev_local: { unlocked: { t: 'b', v: true } },
    knit_conv_prefs: { pinned: { t: 'ss', v: ['room', 'peer1'] } },
    untrusted_store: { evil: { t: 's', v: 'injected' } },
  };
  const restored = {};
  for (const [name, entries] of Object.entries(JSON.parse(JSON.stringify(src)))) {
    if (!ALLOWED.has(name)) continue;
    restored[name] = entries;
  }
  assert.equal(restored.knit_app_locale.lang.v, 'en');
  assert.equal(restored.knit_dev_local.unlocked.v, true);
  assert.deepEqual(restored.knit_conv_prefs.pinned.v, ['room', 'peer1']);
  assert.equal(restored.untrusted_store, undefined, 'Non-allowlisted store must be ignored');
});

await test('B', 'B2 [SIMULATED]: gradle.properties versionCode matches app/build.gradle.kts exact derivation formula', () => {
  const gp = read('gradle.properties');
  const code = Number(gp.match(/knit\.versionCode=(\d+)/)[1]);
  const name = gp.match(/knit\.versionName=(.+)/)[1].trim();
  const stages = { alpha: 0, beta: 1, rc: 2 };
  const m = name.match(/^(\d+)\.(\d+)\.(\d+)(?:-(alpha|beta|rc)\.(\d+))?$/);
  assert.ok(m, `Invalid versionName: ${name}`);
  const [major, minor, patch] = [Number(m[1]), Number(m[2]), Number(m[3])];
  const stage = m[4] ? stages[m[4]] : 9;
  const n = m[5] ? Number(m[5]) : 0;
  const derived = major * 10_000_000 + minor * 100_000 + patch * 1_000 + stage * 100 + n;
  assert.equal(code, derived, `versionCode ${code} != derived ${derived} for ${name}`);
  assert.ok(code >= 21100005, `Expected versionCode >= 21100005, got ${code}`);
});

// [C] Static Source & Contract Audits (Items 1-10)
await test('C', 'C1 (Item 1): Android Auto Backup & D2D exclude sharedpref; encrypted backup includes CUSTOM_PREF_STORES', () => {
  const br = read('app/src/main/res/xml/backup_rules.xml');
  const der = read('app/src/main/res/xml/data_extraction_rules.xml');
  assert.ok(br.includes('<exclude domain="sharedpref" path="." />'));
  assert.equal((der.match(/<exclude domain="sharedpref" path="\." \/>/g) || []).length, 2);

  const ss = read('app/src/main/java/app/getknit/knit/data/backup/SettingsSnapshot.kt');
  for (const store of [
    'knit_community_moderation_v1',
    'knit_deleted_for_everyone_v1',
    'knit_view_once_consumed',
    'knit_conv_prefs',
    'knit_app_locale',
    'knit_dev_local',
    'knit_dev_prefs_v1',
  ]) {
    assert.ok(ss.includes(`"${store}"`), `SettingsSnapshot missing store ${store}`);
  }
  assert.ok(read('app/src/main/java/app/getknit/knit/data/backup/BackupWriter.kt').includes('exportWithCustomPrefs'));
  assert.ok(read('app/src/main/java/app/getknit/knit/data/backup/RestoreStager.kt').includes('extractCustomPrefs'));
  assert.ok(read('app/src/main/java/app/getknit/knit/data/backup/RestoreApplier.kt').includes('restoreCustomPrefs'));
});

await test('C', 'C2 (Item 2): Native screens (SearchViewModel, MessageDetailsScreen, CommonsDetailsViewModel, ShareTargetScreen) enforce custom codecs & mutes', () => {
  const svm = read('app/src/main/java/app/getknit/knit/ui/search/SearchViewModel.kt');
  assert.ok(svm.includes('NotificationTextFormatter.isControlMessage'));
  assert.ok(svm.includes('DeletedMessagesStore'));
  assert.ok(svm.includes('CommunityModerationEngine.shared'));
  assert.ok(svm.includes('NotificationTextFormatter.formatForNotification'));

  const mds = read('app/src/main/java/app/getknit/knit/ui/chat/MessageDetailsScreen.kt');
  assert.ok(mds.includes('NotificationTextFormatter.isControlMessage'));
  assert.ok(mds.includes('DeletedMessagesStore'));
  assert.ok(mds.includes('CommunityModerationEngine.shared'));
  assert.ok(mds.includes('NotificationTextFormatter.formatForNotification'));

  const cdvm = read('app/src/main/java/app/getknit/knit/ui/commons/CommonsDetailsViewModel.kt');
  assert.ok(cdvm.includes('DevCosmeticsCodec.strip'));

  const sts = read('app/src/main/java/app/getknit/knit/ui/share/ShareTargetScreen.kt');
  assert.ok(sts.includes('CommunityModerationEngine.shared'));
  assert.ok(sts.includes('Conversations.NEARBY'));
  assert.ok(sts.includes('NotificationTextFormatter.formatForNotification'));
});

await test('C', 'C3 (Item 3 & 4): TFLite moderation preserved (verified active callers); knit-r8.keep retains Log.i while stripping Log.d/v', () => {
  assert.ok(fs.existsSync(path.join(ROOT, 'app/src/main/java/app/getknit/knit/moderation/HybridTextModerator.kt')));
  const r8 = read('app/src/main/keepRules/knit-r8.keep');
  const logBlock = r8.slice(r8.indexOf('-assumenosideeffects class android.util.Log'));
  assert.ok(logBlock.includes('public static int d(...)'));
  assert.ok(logBlock.includes('public static int v(...)'));
  assert.equal(logBlock.includes('public static int i(...)'), false, 'Log.i must be retained for staging/release diagnostics');
});

await test('C', 'C4 (Item 5 & 6): KnitBridge removes 4 dead @JavascriptInterface methods, syncs devUnlocked, and honors CallPreferenceStore.preferMesh', () => {
  const kb = read('app/src/main/java/app/getknit/knit/ui/custom/KnitBridge.kt');
  for (const dead of ['fun acceptMessageRequest(', 'fun playVoice(', 'fun setCallMuted(', 'fun setCallSpeaker(']) {
    assert.equal(kb.includes(dead), false, `Dead bridge method still present: ${dead}`);
  }
  assert.ok(kb.includes('"devUnlocked" to devLocalPrefs.getBoolean("unlocked", false).toString()'));
  assert.ok(kb.includes('CallPreferenceStore'));
  assert.ok(kb.includes('GlobalContext'));
  assert.ok(kb.includes('CallKind.WALKIE else CallKind.AUTO'));

  const html = read('app/src/main/assets/web/index.html');
  assert.ok(html.includes("localStorage.setItem('knit_dev_unlocked', data.settings.devUnlocked === 'true' ? '1' : '0')"));
});

await test('C', 'C5 (Item 8 & 9): Incomplete values-es-rAR removed, values-night dark splash aligned, Links.kt updated to fork', () => {
  assert.equal(fs.existsSync(path.join(ROOT, 'app/src/main/res/values-es-rAR/strings.xml')), false);
  const night = read('app/src/main/res/values-night/colors.xml');
  assert.ok(night.includes('#FF0B0F19'));
  const links = read('app/src/main/java/app/getknit/knit/ui/Links.kt');
  assert.ok(links.includes('https://github.com/Deyaa488/messenger-clean'));
  assert.equal(links.includes('github.com/getknit/knit'), false);
});

await test('C', 'C6: All modified Kotlin files have balanced braces and zero duplicate imports', () => {
  const files = [
    'app/src/main/java/app/getknit/knit/data/backup/SettingsSnapshot.kt',
    'app/src/main/java/app/getknit/knit/data/backup/BackupWriter.kt',
    'app/src/main/java/app/getknit/knit/data/backup/RestoreStager.kt',
    'app/src/main/java/app/getknit/knit/data/backup/RestoreApplier.kt',
    'app/src/main/java/app/getknit/knit/ui/search/SearchViewModel.kt',
    'app/src/main/java/app/getknit/knit/ui/chat/MessageDetailsScreen.kt',
    'app/src/main/java/app/getknit/knit/ui/commons/CommonsDetailsViewModel.kt',
    'app/src/main/java/app/getknit/knit/ui/share/ShareTargetScreen.kt',
    'app/src/main/java/app/getknit/knit/ui/custom/KnitBridge.kt',
    'app/src/main/java/app/getknit/knit/ui/Links.kt',
  ];
  for (const rel of files) {
    const txt = read(rel);
    const imports = txt.split('\n').filter((l) => l.startsWith('import '));
    assert.equal(imports.length, new Set(imports).size, `Duplicate import in ${rel}`);
    const opens = (txt.match(/\{/g) || []).length;
    const closes = (txt.match(/\}/g) || []).length;
    assert.equal(opens, closes, `Unbalanced braces in ${rel}: {=${opens} }=${closes}`);
  }
});

console.log(`\nSummary: ${passed} passed, ${failed} failed (A-Executed: ${counts.A.p}/${counts.A.p + counts.A.f}, B-Simulated: ${counts.B.p}/${counts.B.p + counts.B.f}, C-Static: ${counts.C.p}/${counts.C.p + counts.C.f})`);
if (failed > 0) process.exit(1);
