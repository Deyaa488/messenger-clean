# CODEMAP — Wavon (`messenger-clean`)

> **Branch:** `wavon-privacy-screen`  
> **Latest App Code Commit:** `cd7c081` (`2.11.0-alpha.6` / `versionCode 21100006`)  
> **Module Layout:** Single Gradle module (`:app`), Kotlin `2.4.21`, AGP `9.5.0`, `compileSdk 37.1`, `minSdk 29`, `targetSdk 36`, Koin DI `4.2.2`, Room 3 (`androidx.room3` `3.0.3`) + SQLCipher `4.19.1`, Jetpack Compose BOM `2026.09.00` + Hybrid WebView SPA (`index.html`).

---

## 1. Repository Root & Build/CI Files

| Path | Role |
|---|---|
| `settings.gradle.kts` | Single-module project (`rootProject.name = "Knit"`, `include(":app")`). |
| `build.gradle.kts` | Root plugin declarations + overrides AGP's bundled Kotlin with `kotlin-gradle-plugin` `2.4.21`. |
| `gradle.properties` | Authoritative `knit.versionName=2.11.0-alpha.6`, `knit.versionCode=21100006`, config cache enabled (`org.gradle.configuration-cache=true`), JVM heap `-Xmx2048m`. |
| `gradle/libs.versions.toml` | Central Version Catalog (dependencies, plugins, and toolchain/16KB-page-alignment rationale). |
| `app/build.gradle.kts` | App module config: `applicationId = "app.getknit.knit"`, feature-flag `BuildConfig` fields, monotonic `versionCode` formula check, fail-closed release/staging signing, conditional manifest/R8 injection for `calls`/`liveCalls`/`stt`, `checkModerationModels` preBuild task, `StripPlatformCopies` artifact transform. |
| `.github/workflows/build-apk.yml` | Single CI workflow: runs `:app:testDebugUnitTest`, fetches/optimizes `AppleColorEmoji.ttf`, decodes permanent keystore from GitHub Secrets, builds `:app:assembleStaging -Pknit.stagingAbis=arm64-v8a`, verifies `index.html` script syntax + APK v2 signing SHA-256, uploads `knit-messenger-staging-apk`. |
| `docs/` | Maintained architecture & handoff docs: `HANDOFF.md`, `README.md`, `APK_SIGNING_POLICY.md`, `01`–`05`. |

---

## 2. Source & Overlay Directories under `app/src/`

> **Important:** `app/src/calls`, `app/src/liveCalls`, and `app/src/stt` are **not** Kotlin source sets or Gradle submodules — they are conditional manifest and R8 keep-rule overlays injected by `app/build.gradle.kts` (`androidComponents.onVariants`) based on `BuildConfig` flags.

| Directory | Contents & Activation |
|---|---|
| `app/src/main/` | All Kotlin source code (`java/app/getknit/knit/`), resources (`res/`), WebView & ML assets (`assets/`), base `AndroidManifest.xml`, and base R8 rules (`keepRules/knit-r8.keep`, `keepRules/rules.keep`). |
| `app/src/calls/` | `AndroidManifest.xml` — injected when `LIVE_CALLS` or `MESH_CALLS` is true (default: on in Debug & Release/Staging). Declares `CallActivity`, `CallService` (`microphone\|phoneCall`), `CallActionReceiver`, and Telecom/FGS permissions. |
| `app/src/liveCalls/` | `keepRules/webrtc.keep` — injected when `LIVE_CALLS` is true. Pins `org.webrtc.**` and `@CalledByNative` in `org.jni_zero.**`. |
| `app/src/stt/` | `AndroidManifest.xml` (`SttDownloadService`, `dataSync`) + `keepRules/moonshine.keep` (`ai.moonshine.voice.**`) — injected when `STT` is true (**default: ON in Debug, OFF in Release/Staging** unless `-Pstt=true`). |
| `app/src/test/` | 21 JVM unit test files (`JUnit 4`, `kotlinx-coroutines-test`, `MockK`). |
| `app/src/androidTest/` | **Not present** (no instrumented Android tests). |

---

## 3. Assets & Android Resources (`app/src/main/`)

| Path | Purpose |
|---|---|
| `assets/web/index.html` | **Primary Messaging UI** (~13,968 lines): single-file SPA (HTML + CSS + JS) for chat list, chats, gestures, voice waveform player, media editor, Liquid Glass, AMOLED True Black, Double-Tap Privacy Screen, Dev Console, P2P Update modal, System Notifications Center, and AR/EN i18n. |
| `assets/web/fonts/AppleColorEmoji.ttf` | Experimental bundled emoji font (~9 MB; personal testing only, must be replaced before public release). |
| `assets/moderation/` | On-device LiteRT/TFLite models (`nsfw.tflite` 16.9 MB, `toxicity.tflite` 14.3 MB, `tokenizer.json`, word lists) validated by `checkModerationModels`. |
| `assets/emoji/` | Localized emoji TSV catalogs (~2.15 MB, mainly used by legacy native picker). |
| `res/values*/strings.xml` | 8 locales (`en`, `ar`, `de`, `es`, `fr`, `pt-rBR`, `uk`, `zh-rCN`) + `spools.xml` (default public spool relay URLs). |
| `res/xml/backup_rules.xml` & `data_extraction_rules.xml` | Excludes `db.key`, `identity.key`, `datastore/`, `knit.db*`, and all `sharedpref` from Cloud Backup & D2D transfer. |
| `res/xml/file_paths.xml` | Scoped `FileProvider` cache subdirectories: `apk/`, `crash/`, `fieldlog/`. |

---

## 4. Kotlin Core Packages (`app/src/main/java/app/getknit/knit/`)

### Entry Points & Dependency Injection
| File / Package | Responsibility |
|---|---|
| `KnitApplication.kt` | Process boot: warms `AppLocaleManager`, installs `AppForegroundTracker` & `CrashHandler`, applies pending backup restores (`RestoreApplier`), starts Koin (`appModule`, `meshModule`, `moderationModule`, `uiModule`, optional `callModule`/`translateModule`/`devViewModule`/`directLinkModule`), registers notification channels, seeds default spools, imports platform ANRs, configures Coil `ImageLoader` (no disk cache, no network fetcher). |
| `MainActivity.kt` | Single-task host Activity: `enableEdgeToEdge()`, `requestHighRefreshRate()` (120Hz), `disableContentCapture()`, `watchForUndrawnWindow()` (Pixel/Android 17 blank-window recovery), validates incoming `ACTION_SEND`, `EXTRA_ROUTE`, contact links, and relay invites, gates UI on `StorageGate` before rendering `WithCallBar { KnitApp(...) }`. |
| `StorageGate.kt` | Opens SQLCipher DB and Android Keystore identity off the main thread while holding first frame draw (`OnPreDrawListener`). |
| `di/` | Koin modules: `AppModule.kt`, `MeshModule.kt`, `UiModule.kt`, `CallWiring.kt`, `DirectLinkWiring.kt`, `TranslateWiring.kt`, `DevViewWiring.kt`. |

### Hybrid UI & Bridge (`knit/ui/`)
| File / Package | Responsibility |
|---|---|
| `ui/KnitApp.kt` | Root Jetpack Compose `NavHost` (28+ routes), mesh auto-start lifecycle observer, `LocalDevBadges` + `LocalPeerBadges` providers. Routes primary chat list to `CustomMessengerScreen`. |
| `ui/custom/CustomMessengerScreen.kt` | Hosts the single cached `WebView` (`CustomWebViewCache`), configures `WebSettings` / `WebViewClient` / `WebChromeClient`, wires `BackHandler` into JS modals, handles Photo Picker / file pickers / `PhotoCapture` (CameraX), syncs AMOLED system bar colors and Liquid Glass state. |
| `ui/custom/KnitBridge.kt` | **JS ↔ Kotlin Bridge** (~3,763 lines, **66 `@JavascriptInterface` methods** exposed as `window.KnitNative`; pushes Kotlin→JS events to `window.KnitBridge` via `evaluateJavascript`). Connects Room flows, `MeshController`, `CallManager`, `VoiceRecorder`/`VoicePlayer`, `P2pUpdateEngine`, `CommunityModerationEngine`, and `ViewOnceProtectionManager`. |
| `ui/call/` & `ui/call/stt/` | `CallActivity.kt`, `CallService.kt`, `WebRtcCallMedia.kt` (WebRTC + offline LAN/SoftAP ICE refresh), `LanInterfaceDiscovery.kt`, `DirectNetworkDetector.kt`, `WalkieTalk.kt`, `TelecomCalls.kt`, `AppForegroundTracker.kt`, `MoonshineSpeech.kt`, `SttDownloadService.kt`. |
| `ui/camera/` | `PhotoCaptureContent.kt` (4:3 CameraX capture, in-memory bytes only, RTL-safe tap-to-focus), `CameraZoomPolicy.kt`. |
| `ui/voice/` | `VoiceRecorder.kt`, `VoicePlayer.kt`, `VoiceNote.kt`, `MicGate.kt` — native recording, amplitude peak extraction, playback bridged to WebView. |
| `ui/settings/`, `ui/profile/`, `ui/onboarding/`, `ui/backup/`, `ui/contacts/`, `ui/group/`, `ui/commons/`, `ui/diagnostics/`, `ui/invite/`, `ui/signout/`, `ui/theme/` | Active native Compose screens (Settings, Profile, Onboarding, Encrypted Backup/Restore + `RestartActivity`, Contacts, QR Scanner, Group/Commons Details, Share Target, Diagnostics/Crash/Field Logs, Share APK + `ApkMerger`, SignOut, `AppLocaleManager`, `Theme.kt`). |
| `ui/chat/` & `ui/chatlist/` *(mostly dormant)* | **Warning:** Legacy upstream `ChatScreen.kt` (6.6kL), `ChatViewModel.kt` (3.9kL), `ChatListScreen.kt` (1.3kL), `ChatListViewModel.kt` are **unreachable** from `KnitApp.kt` (except `MessageDetailsScreen.kt`, which is active). |

### Mesh, Calls, Transfer & P2P Update Subsystems
| Package | Key Files & Responsibility |
|---|---|
| `mesh/` | `MeshService.kt` (always-on FGS, `stopWithTask="false"`, heartbeat alarm, `TaskRemovalPolicy`), `MeshManager.kt` (6.2kL core orchestrator), `InboundPipeline.kt` (5.5kL signature/decrypt/moderation/Room/notify pipeline), `BlobExchange.kt` (multi-hop encrypted blobs), `CompositeMeshTransport.kt`, `MeshRouter.kt`, `BootReceiver.kt`. |
| `mesh/bluetooth/`, `wifiaware/`, `lora/`, `spool/`, `inet/`, `link/` | Transport planes: BLE GATT + Coded PHY + Meshtastic bridge, Wi-Fi Aware (NAN), LoRa/Meshtastic, Internet Spool Relays (`ScopeSync`, `OkHttpSpoolDialer`, `TicketRefresher`), Direct UDP hole-punching + `LinkArq`, stream framing. |
| `mesh/crypto/` & `mesh/protocol/` | Double Ratchet (`RatchetEngine`), Group Ratchet (`GroupRatchetEngine`), XEdDSA (`XeddsaVerify`), `PresenceKeyPolicy`, `ScopeCrypto`, `SpoolPow`, CBOR wire protocol (`Wire.kt`). |
| `call/` | `CallManager.kt` (call state machine & glare resolution), `Walkie.kt`, `WalkieTranscript.kt`, `DirectCallPath.kt`, `CallCaptions.kt`, `SttModel.kt`. |
| `transfer/` | `DirectWifiLease.kt` (radio priority arbiter: `CALL` > `TRANSFER` > `UPDATE`), `AndroidDirectWifi.kt`, `TransferManager.kt`, `DirectHostGuard.kt`. |
| `update/` | `P2pUpdateEngine.kt` (offline APK discovery/transfer orchestrator), `P2pUpdateChunkManager.kt` (256 KiB resumable chunks), `P2pUpdateTransport.kt` (local TCP), `P2pUpdateStorage.kt`, `ApkSignatureVerifier.kt` (fail-closed SHA-256 + v2/v3 cert pinning), `P2pUpdateNotifier.kt`, plus legacy `UpdateAnnouncement.kt`/`UpdateAnnouncementValidator.kt`. |

### Data, Security, Moderation & Utilities
| Package | Key Files & Responsibility |
|---|---|
| `data/` | `KnitDatabase.kt` (Room 3 + SQLCipher), `KnitMigrations.kt`, `MessageDao.kt` / `MessageRepository.kt` (keyset-cursor pagination via `effectiveTs`), `BlobRepository.kt`, `AttachmentStore.kt`, `ImageStrip.kt`, `CommunityModeration.kt` (`AdminAuthorityPolicy`, LWW mutes/badges), `VerificationGossipCoordinator.kt`, `DevCosmeticsCodec.kt`, `DevBubbleColorCodec.kt`, `DeleteForEveryoneCodec.kt`, `ViewOnceProtectionManager.kt`, `ConversationPinStore.kt`. |
| `data/crypto/` | `IdentityKeyStore.kt`, `DatabaseKey.kt`, `SqlCipherKey.kt`, `AndroidDeviceKeystore.kt` (hardware-backed Keystore wrapping). |
| `data/settings/` & `data/backup/` | `SettingsStore.kt` (DataStore), `SettingsSnapshot.kt` (bundles DataStore + 7 custom `SharedPreferences` stores), `BackupWriter.kt`, `RestoreStager.kt`, `RestoreApplier.kt`. |
| `notifications/` | `MessageNotifier.kt` (visible-chat suppression, inline reply, `NotificationTextFormatter`), `NotificationActionReceiver.kt`, `ConversationShortcuts.kt`. |
| `moderation/`, `translate/`, `linkpreview/`, `location/`, `crash/`, `fieldlog/`, `identity/`, `contacts/`, `badge/` | On-device LiteRT text/image moderation, upstream offline translation (not wired to WebView), SSRF-guarded OpenGraph previews (`OkHttpPreviewFetcher`, `PublicAddressPolicy`), `geo:` location sharing, PII-redacted crash/ANR capture, diagnostic ring buffer, Ed25519 identity/aliases, QR contacts, upstream supporter badges. |

---

## 5. Verification Scripts (`scripts/`)

- **21 Node.js suites (`scripts/test_v6_*.mjs`):** JS syntax checks, behavioral simulations (scroll plan, reactions, swipe-back, pagination, privacy UX, liquid glass, AMOLED/i18n), loopback UDP/TCP harnesses (calls & P2P updates), and Kotlin static contract checks.
- **2 Headless Chromium suites (`scripts/test_v6_phase22_e2e_chromium.py`, `test_v6_phase23_stress_suite.py`):** Full DOM/JS E2E and stress verification across AR/RTL and EN/LTR.
- **1 Asset script (`scripts/fetch_optimize_apple_emoji.py`):** Fetches/optimizes `AppleColorEmoji.ttf` in CI.
