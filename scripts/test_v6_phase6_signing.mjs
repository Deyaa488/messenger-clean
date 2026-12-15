import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import { execSync } from 'node:child_process';

const repoRoot = process.cwd();
const read = (rel) => fs.readFileSync(path.join(repoRoot, rel), 'utf8');

const buildGradle = read('app/build.gradle.kts');
const gradleProps = read('gradle.properties');
const workflow = read('.github/workflows/build-apk.yml');
const policy = read('docs/APK_SIGNING_POLICY.md');

const EXPECTED_SHA256 =
  '30:F9:DC:56:36:99:D7:D3:3C:BD:E7:38:DB:1C:72:4A:46:1E:74:F9:F8:B5:8B:4E:F8:CB:22:BD:AB:42:BC:D7';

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

test('1. applicationId remains app.getknit.knit unchanged', () => {
  assert.ok(buildGradle.includes('applicationId = "app.getknit.knit"'));
});

test('2. gradle.properties baseline versionCode > 21100003 and matches Gradle formula', () => {
  const vcMatch = gradleProps.match(/^knit\.versionCode=(\d+)$/m);
  const vnMatch = gradleProps.match(/^knit\.versionName=(.+)$/m);
  assert.ok(vcMatch && vnMatch, 'knit.versionCode and knit.versionName must be set');
  const vc = Number(vcMatch[1]);
  const vn = vnMatch[1].trim();
  assert.ok(vc > 21100003, `versionCode ${vc} must be strictly greater than 21100003`);

  const m = vn.match(/^(\d+)\.(\d+)\.(\d+)(?:-(alpha|beta|rc)\.(\d+))?$/);
  assert.ok(m, `versionName ${vn} must match Gradle schema`);
  const stages = { alpha: 0, beta: 1, rc: 2 };
  const stage = m[4] ? stages[m[4]] : 9;
  const n = m[5] ? Number(m[5]) : 0;
  const derived =
    Number(m[1]) * 10_000_000 +
    Number(m[2]) * 100_000 +
    Number(m[3]) * 1_000 +
    stage * 100 +
    n;
  assert.equal(vc, derived, `versionCode ${vc} must equal formula result ${derived}`);
});

test('3. Gradle signs both release and staging with permanent release signingConfig and fails closed', () => {
  const stagingBlock = buildGradle.slice(
    buildGradle.indexOf('create("staging")'),
    buildGradle.indexOf('compileOptions'),
  );
  assert.ok(
    stagingBlock.includes('signingConfig = signingConfigs.findByName("release")'),
    'staging must use release signingConfig',
  );
  assert.ok(
    !stagingBlock.includes('signingConfigs.getByName("debug")'),
    'staging must NOT fall back to debug signingConfig',
  );
  assert.ok(
    buildGradle.includes('if (distributableRequested && (!hasAllCreds || !storeExists))'),
    'Gradle must fail closed when distributable signing credentials are missing',
  );
  assert.ok(
    buildGradle.includes('throw GradleException('),
    'Gradle must throw GradleException on missing signing credentials',
  );
});

test('4. GitHub Actions workflow uses permanent release secrets, verifies SHA-256, and cleans up always()', () => {
  assert.ok(workflow.includes(`EXPECTED_SIGNING_SHA256: "${EXPECTED_SHA256}"`));
  assert.ok(workflow.includes('secrets.KNIT_KEYSTORE_BASE64'));
  assert.ok(workflow.includes('secrets.KNIT_SIGNING_STORE_PASSWORD'));
  assert.ok(workflow.includes('secrets.KNIT_SIGNING_KEY_ALIAS'));
  assert.ok(workflow.includes('secrets.KNIT_SIGNING_KEY_PASSWORD'));
  assert.ok(workflow.includes('if: always()') && workflow.includes('rm -f "${RUNNER_TEMP}/knit-release.jks"'));
  assert.ok(workflow.includes('Signing certificate mismatch!'));
});

test('5. Policy document records exact canonical SHA-256 and baseline version', () => {
  assert.ok(policy.includes(EXPECTED_SHA256));
  assert.ok(policy.includes('2.11.0-alpha.4') && policy.includes('21100004'));
});

test('6. No keystore or credential files are tracked or staged in Git', () => {
  const tracked = execSync('git ls-files', { encoding: 'utf8' }).split('\n');
  const forbidden = tracked.filter((f) =>
    /(^|\/)(keystore\.properties|.*\.(jks|keystore|p12|pk8|b64))$/.test(f),
  );
  assert.deepEqual(forbidden, [], `Forbidden secret/keystore files tracked in git: ${forbidden.join(', ')}`);
});

console.log(`\nPhase 6 signing verification suite complete: ${passed}/6 passed.`);
