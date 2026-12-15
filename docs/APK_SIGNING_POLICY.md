# Knit Messenger — Permanent APK Signing & Update Policy

This document defines the mandatory signing, versioning, and verification policy required so every future distributable Knit Messenger APK installs cleanly as an in-place update over existing user installations without uninstalling or losing user data.

## 1. Permanent Signing Identity

- **Package Name (`applicationId`)**: `app.getknit.knit` — **never change** for distributable builds.
- **Single Distributable Key**: All distributable builds (`release` and distributable `staging` builds) **must** be signed with the single permanent project release keystore (PKCS12 `.jks`/`.p12`, RSA 4096-bit or EC P-256, 25+ year validity) using APK Signature Scheme v2/v3.
- **Canonical Permanent Release Certificate**:
  - **Alias**: `knit-release`
  - **Format & Algorithm**: PKCS12, RSA 4096-bit, `SHA256withRSA`, valid `2026-12-15` to `2056-12-07`
  - **Subject / Issuer**: `CN=Knit Messenger, OU=Release, O=Knit, C=MA`
  - **SHA-256**: `30:F9:DC:56:36:99:D7:D3:3C:BD:E7:38:DB:1C:72:4A:46:1E:74:F9:F8:B5:8B:4E:F8:CB:22:BD:AB:42:BC:D7`
  - **SHA-1**: `1E:34:DC:2C:82:62:25:64:85:AF:3A:28:24:1A:77:BE:27:2C:30:46`
  - **New Baseline Version**: `versionName = 2.11.0-alpha.4`, `versionCode = 21100004` (first version signed with this permanent identity; requires one-time reinstall over historical ephemeral-debug GitHub Actions APKs).
  - Every CI build automatically asserts that the built APK's v2 signing certificate matches this exact SHA-256.
- **Debug vs. Distributable Separation**: `debug` builds are strictly for local developer iteration and must never be distributed as user updates. Distributable builds must **never** fall back to Android's ephemeral `~/.android/debug.keystore`.

## 2. Secure Key Storage

- **Primary Offline Backup**: Store the encrypted keystore file and its credentials (`storePassword`, `keyAlias`, `keyPassword`) in a dedicated password manager and an offline encrypted backup controlled by the repository owner.
- **GitHub Actions CI**: Store the base64-encoded keystore and credentials exclusively in GitHub Actions Repository Secrets (never in repository files, workflow logs, or artifacts):
  - `KNIT_KEYSTORE_BASE64` (base64-encoded keystore file)
  - `KNIT_SIGNING_STORE_PASSWORD`
  - `KNIT_SIGNING_KEY_ALIAS`
  - `KNIT_SIGNING_KEY_PASSWORD`
- **Git Exclusions**: `.gitignore` already excludes `keystore.properties`, `*.jks`, `*.keystore`, and `*.p12`. Never override or force-add these files.

## 3. Obtaining Credentials (Local & CI)

Both local Gradle builds and GitHub Actions share `releaseSigningCred(...)` in `app/build.gradle.kts`:

- **Local Builds**: Create a gitignored `keystore.properties` at the repository root (modeled on `keystore.properties.example`) containing `storeFile`, `storePassword`, `keyAlias`, and `keyPassword`, **or** export `KNIT_SIGNING_STORE_FILE`, `KNIT_SIGNING_STORE_PASSWORD`, `KNIT_SIGNING_KEY_ALIAS`, and `KNIT_SIGNING_KEY_PASSWORD` in the local shell.
- **GitHub Actions CI**: Decode `KNIT_KEYSTORE_BASE64` into a temporary runner path (e.g., `$RUNNER_TEMP/knit-release.jks`), export `KNIT_SIGNING_STORE_FILE` + the three secret env vars for the Gradle build step, and delete the temporary keystore file in an `if: always()` cleanup step.
- **Fail-Closed Rule**: Distributable tasks (`assembleRelease`, `bundleRelease`, and distributable `assembleStaging`) **must fail immediately with a clear Gradle error** if signing credentials are missing — never silently emit an unsigned APK or fall back to an ephemeral debug key.

## 4. Monotonic `versionCode` & `versionName` Rules

`app/build.gradle.kts` enforces a strict formula coupling `knit.versionName` and `knit.versionCode` in `gradle.properties`:

```text
versionCode = major * 10_000_000 + minor * 100_000 + patch * 1_000 + stage * 100 + n
where stage: alpha = 0, beta = 1, rc = 2, stable = 9
```

- Every distributable release **must** increment both `knit.versionName` and `knit.versionCode` in `gradle.properties` (for example, `2.11.0-alpha.3` / `21100003` -> `2.11.0-alpha.4` / `21100004`, or `2.11.0` / `21100900`).
- Never reuse or decrease `knit.versionCode` across distributed APKs.

## 5. Pre-Distribution Compatibility Verification

Before distributing any APK, verify all four invariants:

1. **Certificate Match**:
   ```bash
   apksigner verify --print-certs --verbose <new.apk>
   ```
   Confirm `Signer #1 certificate SHA-256 digest` matches the canonical fingerprint in Section 1 byte-for-byte.
2. **Package & Version Check**:
   ```bash
   aapt2 dump badging <new.apk> | grep -E "package:|native-code:"
   ```
   Confirm `name='app.getknit.knit'`, strictly higher `versionCode`, and expected ABIs (e.g., `arm64-v8a` or universal `arm64-v8a,armeabi-v7a`).
3. **Installed Device Comparison (Read-Only, Non-Destructive)**:
   ```bash
   adb shell dumpsys package app.getknit.knit | grep -E "versionCode=|versionName=|signatures:"
   ```
4. **In-Place Upgrade Test (Non-Destructive)**:
   ```bash
   adb install -r <new.apk>
   ```
   If signing or `versionCode` is incompatible, Android rejects the install with `INSTALL_FAILED_UPDATE_INCOMPATIBLE` or `INSTALL_FAILED_VERSION_DOWNGRADE` **without** uninstalling the existing app or deleting user data.

## 6. Prohibited Actions

- **Never** commit keystores, `keystore.properties`, or signing passwords to Git.
- **Never** print signing secrets in chat, logs, or CI output.
- **Never** silently generate a replacement keystore and present it as update-compatible with an older key.
- **Never** overwrite an existing keystore file.
- **Never** change `applicationId` to work around a signature mismatch.
- **Never** ship an APK signed with an ephemeral GitHub Actions `~/.android/debug.keystore`.

## 7. When Signing Credentials Are Unavailable

- Stop the release immediately; do **not** generate a temporary key or distribute an ad-hoc build.
- Locate the canonical keystore from the owner's offline backup / password manager and restore the local `keystore.properties` or GitHub Actions secrets.
- Only if the canonical private key is permanently and irrecoverably lost may the project owner explicitly approve a **one-time baseline transition** (creating a new permanent keystore, updating the canonical SHA-256 in Section 1, and informing existing users that a single manual uninstall + reinstall is required before seamless future updates resume).
