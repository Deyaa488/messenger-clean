# GEMINI.md — Wavon (`messenger-clean`) Project Guide

## 1. Project Overview & Ground Truth
- **App:** Wavon (forked/rebranded from Knit) — offline-first, E2EE P2P mesh messenger for Android.
- **Active Branch:** `wavon-privacy-screen` (latest verified APK commit: `cd7c081`).
- **Stack (verified in code):** Single Gradle module `:app`, Kotlin `2.4.21`, AGP `9.5.0`, `compileSdk 37.1`, `minSdk 29`, `targetSdk 36`, **Koin `4.2.2`** (not Hilt), **Room 3** (`androidx.room3` `3.0.3`) + **SQLCipher `4.19.1`**, Jetpack DataStore `1.3.0`, **Jetpack Compose** (`2026.09.00`) for native shell/utility screens + **Hybrid WebView SPA** (`app/src/main/assets/web/index.html`) bridged via `KnitBridge.kt` (`window.KnitNative` / `window.KnitBridge`).
- **Conditional Overlays (NOT submodules):** `app/src/calls/`, `app/src/liveCalls/`, and `app/src/stt/` inject manifests and R8 keep rules per variant (`STT` is **OFF** in Release/Staging by default).

---

## 2. Hard Project Rules & Invariants

1. **Read Docs First:** Before editing any subsystem, check `docs/HANDOFF.md`, `docs/04_CROSS_FEATURE_DEPENDENCY_MAP.md`, and `docs/APK_SIGNING_POLICY.md`.
2. **Do Not Edit Dormant Chat Screens:** `ui/chat/ChatScreen.kt`, `ChatViewModel.kt`, `ui/chatlist/ChatListScreen.kt`, and `ChatListViewModel.kt` are **unreachable**. Live chat UI lives in `app/src/main/assets/web/index.html` + `ui/custom/CustomMessengerScreen.kt` + `ui/custom/KnitBridge.kt`. (`MessageDetailsScreen.kt` is active.)
3. **Permanent Signing & Staging-Only CI Policy:**
   - Every distributable build **must** be `:app:assembleStaging -Pknit.stagingAbis=arm64-v8a` signed with the permanent release keystore (canonical SHA-256 in `docs/APK_SIGNING_POLICY.md` and `.github/workflows/build-apk.yml`). Never ship debug-signed APKs or add Debug APK CI jobs.
   - Bump `knit.versionName` and `knit.versionCode` together in `gradle.properties` using the enforced formula:
     `major * 10_000_000 + minor * 100_000 + patch * 1_000 + stage * 100 + n` (`alpha=0, beta=1, rc=2, stable=9`).
4. **Never Commit Secrets:** Never commit `keystore.properties`, `.jks` files, or API/GitHub tokens. Never modify, delete, or force-push permanent stable tags (`stable-v1-calls-working-2026-12-12`, `stable-v2-polish-working-2026-12-12`, `stable-v3-wavon-rebrand-2026-12-17`).
5. **Explicit Git Approval:** Never `git commit`, `git push`, or trigger CI builds without explicit user approval.
6. **Hardware & Contention Invariants:**
   - `DirectWifiLease` priority is strictly `CALL` > `TRANSFER` > `UPDATE`.
   - `MeshService.onCreate()` must call `startForeground()` before resolving Koin.
   - `PhotoCaptureContent` must keep captured bytes in RAM (zero disk writes) and never claim audio/mic or `DirectWifiLease`.
   - Any new `SharedPreferences` file **must** be registered in `SettingsSnapshot.CUSTOM_PREF_STORES` so Backup/Restore preserves it.
   - Keep `resolveConversationScrollPlan` pure function contract intact (tested by `test_v6_part2.mjs`, `phase3`, `phase17`).
7. **OkHttp Isolation & 16 KB Page Alignment:**
   - `okhttp3` is strictly confined to `mesh/spool/OkHttpSpoolDialer.kt` and `linkpreview/OkHttpPreviewFetcher.kt`.
   - Keep LiteRT on `1.4.x` (do not bump to `2.x`) and verify all native `.so` libraries remain 16 KB-page-aligned (`LOAD align 0x4000`).
8. **Experimental Emoji Font:** `AppleColorEmoji.ttf` is for personal testing only and must be replaced with Twemoji or OpenMoji before any public release.

---

## 3. Build, Lint & Test Commands

### Node.js Regression & Contract Suites (21 suites)
```bash
PASS=0; FAIL=0
for f in scripts/test_v6_*.mjs; do
  node "$f" >/dev/null 2>&1 && PASS=$((PASS+1)) || { echo "FAIL: $f"; FAIL=$((FAIL+1)); }
done
echo "PASS=$PASS FAIL=$FAIL"
```

### Headless Chromium E2E & Stress Suites (AR/RTL + EN/LTR)
```bash
python3 scripts/test_v6_phase22_e2e_chromium.py
python3 scripts/test_v6_phase23_stress_suite.py
```

### Android JVM Unit Tests (21 test files; JDK 21 + Android SDK)
```bash
./gradlew :app:testDebugUnitTest --no-daemon --stacktrace --console=plain
```

### Permanently Signed Staging APK (Local — requires gitignored `keystore.properties`)
```bash
./gradlew :app:assembleStaging -Pknit.stagingAbis=arm64-v8a --no-daemon --stacktrace --console=plain
```

### R8 Config Analysis (AGP 9.5.0)
```bash
./gradlew :app:analyzeReleaseR8Config
```

---

## 4. Coding Patterns & Conventions
- **DI:** Koin (`single`, `factory`, `viewModel`) wired in `knit/di/`; do not introduce Hilt.
- **Persistence:** Room 3 (`androidx.room3` + `withWriteTransaction`, no `room3-ktx`) with SQLCipher + Android Keystore; prefer DataStore (`SettingsStore`) over adding new `SharedPreferences`.
- **Bridge (`KnitBridge.kt` ↔ `index.html`):**
  - Always route Kotlin→JS calls through `evaluateJs(...)` (respects `isDestroyed` + `try/catch`) with properly escaped/sanitized JSON (`sanitizeJsonForJs`).
  - Gate every privileged developer/moderation `@JavascriptInterface` method on native `devLocalPrefs.getBoolean("unlocked", false)` + `AdminAuthorityPolicy`.
- **Localization:** Update all 8 `res/values-*/strings.xml` locales (and `index.html` i18n dictionary for WebView UI) and run `AppLocaleCoverageTest`.
- **Pagination:** Use `(effectiveTs, id)` keyset cursors (`COALESCE(NULLIF(arrivedAt, 0), sentAt)`); never use `OFFSET`.

---

## 5. Skill Routing Matrix (Which Skill for Which Task)

| Task Type | Skills to Use |
|---|---|
| Architecture, DI (Koin), module refactoring | `kotlin-android-architecture`, `kotlin-data-layer` |
| Coroutines, Flows, StateFlow/SharedFlow, threading | `kotlin-coroutines`, `kotlin-flow` |
| Native Compose screens (Settings, Profile, Onboarding, Camera, Calls) | `jetpack-compose`, `compose-state-management`, `compose-navigation`, `edge-to-edge`, `adaptive`, `android-accessibility`, `compose-convention-lint`, `jetpack-compose-performance` |
| Localization & RTL/LTR fixes (`AppLocaleManager`, `strings.xml`) | `android-localization` |
| CameraX photo capture & Coil image loading | `camerax`, `compose-images` |
| Background mesh, Foreground Service, Alarms, Doze | `android-background-work` |
| Security audits (WebView, Intents, Permissions, Backup, Keystore) | `security-and-hardening`, `android-intent-security`, `android-permissions-security` |
| Native library / JNI boundary audits (SQLCipher, WebRTC, Moonshine, LiteRT) | `android-jni-security`, `litert-runtime` |
| ANR audits & stack-dump triage (`runBlocking`, main-thread I/O) | `anr-audit-and-fix` |
| Gradle build speed, Kotlin DSL, R8 keep rules & APK size | `gradle-build-performance`, `gradle-kotlin-dsl`, `r8-analyzer` |
| Unit tests, test strategy, Compose UI tests, device E2E | `testing-setup`, `kotlin-testing`, `compose-ui-testing`, `android-e2e-verification` |
| CI/CD pipelines & signing | `kotlin-android-ci` |
