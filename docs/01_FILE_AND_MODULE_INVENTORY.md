# Section 1 — Complete File & Module Inventory

> **Provenance Legend**:
> - **Upstream**: Unchanged from the earliest imported commit (`b6e998f0`) of Knit.
> - **Modified**: Originated upstream, modified in this fork.
> - **New**: Created from scratch in this fork.

---

## 1.1 Repository Root, Build, CI & Scripts

| Directory / File | Layer | Files | Lines | Size | Provenance | Responsibility |
|---|---|---:|---:|---:|---|---|
| `(repo root)` (`build.gradle.kts`, `settings.gradle.kts`, `gradle.properties`, `gradlew*`, `.gitignore`, `.gitattributes`, `keystore.properties`) | Build / Config | 8 | 447 | 14.6 KB | 5 up, 2 mod, 1 new (`keystore.properties` untracked local) | Root Gradle config, authoritative `versionName`/`versionCode` in `gradle.properties`, wrapper scripts |
| `.github/workflows/` | CI/CD | 1 | 143 | 6.4 KB | 1 mod | GitHub Actions Staging APK build, unit test execution, permanent keystore decode/cleanup, SHA-256 verification |
| `app/` (`build.gradle.kts`, `AndroidManifest.xml`, `proguard-rules.pro`, `knit-r8.keep`, schemas) | Build / Manifest | 10 | 995 | 52.4 KB | 7 up, 3 mod | Android app module config, dependencies, permanent release signing for staging/release, R8 keep rules, service/activity declarations |
| `gradle/` (`libs.versions.toml`, `verification-metadata.xml`, wrapper) | Build / Security | 6 | 7,452 | 503.9 KB | 6 up | Version catalog and Gradle dependency checksum verification metadata |
| `docs/` | Documentation | 1 (+6 new) | 86 | 6.3 KB | 1 new (`APK_SIGNING_POLICY.md`) + Phase 14 docs | Permanent APK signing policy and reverse-engineering reference documentation |
| `scripts/` (`test_v6_*.mjs`, etc.) | Test / Verification | 19 | 4,733 | 246.5 KB | 19 new | Node.js behavioral, simulated, loopback-network, and static-contract regression suites (18 `test_v6_*.mjs` suites + helpers) |

---

## 1.2 Assets & Android Resources

| Directory | Layer | Files | Lines | Size | Provenance | Responsibility |
|---|---|---:|---:|---:|---|---|
| `app/src/main/assets/web/` | WebView / HTML+CSS+JS | 2 | 12,326+ | 9.6 MB | 1 mod (`index.html`, 575 KB), 1 new (`fonts/AppleColorEmoji.ttf`, 9.04 MB) | Entire primary chat/chatlist UI, media editor, voice waveform player, swipe gestures, Dev Console modal, P2P Update Status modal, and bundled Apple Color Emoji font |
| `app/src/main/assets/moderation/` | ML Models / Assets | 5 | — | 33.2 MB | 5 up | On-device TFLite models (`nsfw.tflite` 16.9 MB, `toxicity.tflite` 14.3 MB), `tokenizer.json` (1.9 MB), `profanity_en.txt`, `slurs_en.txt`, `labels.txt` |
| `app/src/main/assets/emoji/` | Data / Assets | 8 | — | 2.15 MB | 8 up | Localized emoji search TSV tables (`de`, `en`, `es`, `es-419`, `fr`, `pt`, `uk`, `zh-CN`) |
| `app/src/main/assets/legal/` | Legal / Assets | 11 | — | 106.8 KB | 11 up | Third-party open-source license texts (Apache-2.0, GPL-2.0, WebRTC BSD, SQLCipher, Unicode, etc.) |
| `app/src/main/res/values*` | XML Resources | 12 | 14,957 | 1.44 MB | 3 up, 8 mod, 1 new (`values-ar/strings.xml`) | Localized strings for 8 locales (`en`, `ar`, `de`, `es`, `fr`, `pt-rBR`, `uk`, `zh-rCN`), `colors.xml`, `values-night/colors.xml`, `themes.xml`, `spools.xml` |
| `app/src/main/res/drawable*` + `mipmap*` | XML / Graphics | 30 | 711 | 108.5 KB | 30 up | Launcher icons, notification icons (`ic_stat_mesh`), call controls, supporter badge (`ic_badge_supporter`), room/group glyphs |
| `app/src/main/res/raw/` | Audio | 2 | — | 32.9 KB | 2 up | Message chime (`knit.ogg`) and incoming call ringtone (`knit_ring.ogg`) |
| `app/src/main/res/xml/` | XML Config | 3 | 63 | 3.6 KB | 1 up (`file_paths.xml`), 2 mod (`backup_rules.xml`, `data_extraction_rules.xml`) | FileProvider paths and Android Auto Backup / D2D exclusion rules (blocking unencrypted pref leaks) |

---

## 1.3 Native Kotlin Core Packages (`app/src/main/java/app/getknit/knit/`)

### Top-Level & Infrastructure Packages

| Package | Files | Lines | Provenance | Key Files | Responsibility |
|---|---:|---:|---|---|---|
| `knit/` (root) | 3 | 669 | 1 up, 2 mod | `MainActivity.kt` (358L), `KnitApplication.kt` (210L), `StorageGate.kt` | Process boot, Koin startup, locale warming, deep links (`getknit.app/c`, `getknit.app/r`, `knit://`), storage readiness gate |
| `knit/di/` | 12 | 2,737 | 9 up, 3 mod | `CallWiring.kt` (732L), `MeshModule.kt` (682L), `AppModule.kt` (410L), `UiModule.kt` (284L), `DirectLinkWiring.kt`, `TranslateWiring.kt` | Koin dependency injection graph wiring database, mesh transports, calls, P2P updates, and UI ViewModels |
| `knit/identity/` | 8 | 1,538 | 8 up | `Identity.kt`, `NodeId.kt`, `Alias.kt`, `AliasWords.kt` (794L), `PeerLabels.kt` (402L), `DeviceTag.kt` | Ed25519 node identity abstraction, deterministic human-readable fallback aliases, peer label resolution |
| `knit/contacts/` | 4 | 369 | 4 up | `ContactImporter.kt`, `DirectContacts.kt`, `ContactRemover.kt`, `ContactCards.kt` | QR/link contact card import, direct contact management, contact deletion |
| `knit/notifications/` | 11 | 2,664 | 7 up, 3 mod, 1 new | `MessageNotifier.kt` (811L*m), `ConversationShortcuts.kt` (413L), `Notifier.kt` (329L), `NotificationChannels.kt` (305L*m), `NotificationActionReceiver.kt` (150L*m), `NotificationTextFormatter.kt` (50L*n) | Message notifications, inline quick-reply (with Community mute guard), Android Conversation Shortcuts, visible-chat suppression, clean text formatting |
| `knit/update/` | 9 | 2,831 | **9 new** | `P2pUpdateEngine.kt` (927L), `P2pUpdateStorage.kt` (364L), `P2pUpdateModels.kt` (300L), `ApkSignatureVerifier.kt` (279L), `P2pUpdateChunkManager.kt` (260L), `P2pUpdateTransport.kt` (251L), `P2pUpdateNotifier.kt` (202L), `UpdateAnnouncementValidator.kt` (173L), `UpdateAnnouncement.kt` (75L) | Native offline P2P APK update distribution (mesh discovery, 256 KiB chunked TCP transfer, SHA-256 + v2/v3 signing certificate verification, install prompt) + Phase 8 text announcement validator |
| `knit/call/` | 33 | 7,716 | 32 up, 1 mod | `CallManager.kt` (1,931L*m), `Walkie.kt` (816L), `WalkieTranscript.kt` (597L), `DirectCallPath.kt` (521L), `CallCaptions.kt` (416L), `SystemCalls.kt` (328L), `SttModel.kt` | Call state machine, signaling over mesh/direct path, walkie-talkie push-to-talk audio/transcripts, live captions, telecom/audio focus integration |
| `knit/transfer/` | 16 | 2,779 | 15 up, 1 mod | `TransferManager.kt` (831L), `AndroidDirectWifi.kt` (488L), `TransferStream.kt` (306L), `DirectHostGuard.kt` (224L), `DirectWifiLease.kt` (130L*m) | Direct high-speed Wi-Fi Direct / SoftAP file transfer + shared `DirectWifiLease` priority arbiter (`CALL` > `TRANSFER` > `UPDATE`) |
| `knit/moderation/` | 15 | 1,549 | 15 up | `MlTextModerator.kt` (250L), `ImageScreeningService.kt` (211L), `SentencePieceTokenizer.kt` (194L), `NsfwImageModerator.kt` (177L), `ModelLoadGuard.kt`, `ModelLease.kt` | Upstream on-device TFLite toxicity/NSFW screening for public room messages and images |
| `knit/translate/` | 16 | 1,805 | 16 up | `MessageTranslator.kt` (332L), `TranslateDirections.kt`, `ModelBundleSink.kt`, `LanguagePick.kt`, `VerbatimSpans.kt` | Upstream on-device offline translation (Bergamot/Slimt models) |
| `knit/linkpreview/` | 7 | 1,076 | 7 up | `OpenGraphParser.kt`, `OkHttpPreviewFetcher.kt`, `LinkPreviewService.kt`, `PublicAddressPolicy.kt` | Optional OpenGraph link preview fetcher with SSRF/private-IP guard |
| `knit/location/` | 5 | 414 | 5 up | `GeoUri.kt`, `AndroidLocationSource.kt`, `LocationFixPolicy.kt` | Location-pin sharing (`geo:` URI parsing and GPS fix policy) |
| `knit/badge/` | 4 | 739 | 4 up | `BadgeRefresher.kt`, `Badges.kt`, `BadgeHolder.kt`, `PeerBadges.kt` | Upstream supporter/donor badge verification & refresh (distinct from our Blue Verification Badge) |
| `knit/net/` | 4 | 439 | 4 up | `AndroidInternetGate.kt`, `AndroidLinkDatagrams.kt`, `AndroidPublicSpoolDirectory.kt` | Internet connectivity gate, UDP datagram socket wrapper, public spool directory |
| `knit/presence/` | 2 | 290 | 2 up | `OpenToChatPolicy.kt`, `OpenToChatWatch.kt` | "Open to chat" nearby presence visibility policy |
| `knit/fieldlog/` | 11 | 2,136 | 11 up | `FieldEvent.kt` (1,150L), `FieldLog.kt` (332L), `FieldCounters.kt`, `FieldLogExport.kt` | Structured diagnostic field event ring-buffer and export |
| `knit/crash/` | 10 | 1,453 | 10 up | `CrashStore.kt` (384L), `CrashRedactor.kt` (227L), `AnrTrace.kt`, `ProcessExitReasons.kt` | Uncaught crash capture, PII redaction, Android 11+ `ApplicationExitInfo` inspection |
| `knit/legal/` | 4 | 602 | 4 up | `ThirdPartyNotices.kt` (461L), `License.kt`, `InstallSource.kt` | Open-source license viewer metadata and install-source detector |
| `knit/review/` | 2 | 150 | 2 up | `ReviewPrompter.kt`, `ReviewPromptPolicy.kt` | Play Store / feedback review prompt cadence |
| `knit/wearstatus/` | 2 | 274 | 2 up | `WearStatus.kt`, `WearStatusFrame.kt` | Prototype Wear OS companion status model (`BuildConfig.WEAR_STATUS`) |
| `knit/demo/` | 1 | 44 | 1 up | `DemoComposer.kt` | Seeded demo-mode helper (`BuildConfig.SEED_DEMO`) |
| `knit/device/` | 1 | 96 | 1 up | `SystemImage.kt` | Device/ROM build-fingerprint inspection helper |

---

### Mesh Networking Package (`knit/mesh/` — 276 files, 93,619 lines)

| Subpackage | Files | Lines | Provenance | Key Files | Responsibility |
|---|---:|---:|---|---|---|
| `mesh/` (root) | 53 | 27,399 | 50 up, 3 mod | `MeshManager.kt` (6,234L*m), `InboundPipeline.kt` (5,563L*m), `BlobExchange.kt` (3,661L), `MeshMetrics.kt` (2,204L), `MeshService.kt` (1,200L*m), `CompositeMeshTransport.kt` (820L), `MeshRouter.kt`, `BootReceiver.kt`, `BackgroundBattery.kt` | Core mesh orchestrator, foreground service lifecycle, inbound frame validation/decryption/persistence, multi-hop blob exchange, routing, boot/battery resilience |
| `mesh/bluetooth/` | 51 | 13,772 | 51 up | `BluetoothMeshTransport.kt` (3,811L), `AdvertAliases.kt`, `CodedPhyPolicy.kt`, `OrphanAclPolicy.kt`, `BleSideChannel.kt`, `BleAdvertiser.kt` | BLE advertising/scanning, GATT server/client, LE Coded PHY long-range tuning, orphan ACL recovery |
| `mesh/bluetooth/meshtastic/` | 3 | 670 | 3 up | `MeshtasticGatt.kt`, `MeshtasticPairing.kt`, `MeshtasticUuids.kt` | BLE GATT bridge to external Meshtastic LoRa hardware nodes |
| `mesh/bluetooth/wear/` | 1 | 365 | 1 up | `WearStatusServer.kt` | BLE GATT status server for Wear OS prototype |
| `mesh/wifiaware/` | 19 | 7,576 | 19 up | `WifiAwareTransport.kt` (5,050L), `NanDormancyPolicy.kt`, `NanInitiatorPolicy.kt`, `NanIcmPolicy.kt`, `NanMessagePlanePolicy.kt` | Wi-Fi Aware (NAN) publish/subscribe discovery, NDP data-path setup, dormancy & fault handling |
| `mesh/lora/` | 35 | 11,755 | 35 up | `LoraMeshTransport.kt` (2,783L), `MeshtasticProto.kt` (1,650L), `MeshtasticSession.kt` (1,555L), `LoraPacePolicy.kt`, `LoraAirtime.kt` | LoRa radio transport over paired Meshtastic devices, airtime budgeting, compact DM framing |
| `mesh/spool/` | 34 | 11,735 | 34 up | `ScopeSync.kt` (3,453L), `SpoolConnection.kt` (1,121L), `TicketRefresher.kt`, `SpoolRecords.kt`, `ScopeFrames.kt`, `DeviceKeys.kt` | Optional Internet Spool Relay sync (zero-knowledge store-and-forward over HTTPS/WebSockets, blind-signed tickets, Commons sync) |
| `mesh/inet/` | 16 | 4,354 | 16 up | `DirectLinks.kt` (1,088L), `LinkArq.kt` (894L), `DirectLinkTransport.kt`, `LinkSession.kt`, `PunchPolicy.kt` | Direct UDP hole-punched P2P links with custom ARQ reliability |
| `mesh/link/` | 19 | 5,267 | 19 up | `FramedLink.kt` (1,001L), `FrameTranscoder.kt`, `FastFrameCodec.kt`, `FeedWindow.kt`, `FileIntake.kt` | Stream framing, backpressure windows, fast binary frame transcoding shared across transports |
| `mesh/crypto/` | 18 | 2,745 | 17 up, 1 mod | `PresenceKeyPolicy.kt`, `MessageContentV2.kt`, `LoraDirectSeal.kt`, `MessageContent.kt` (*m), `ContactCard.kt`, `XeddsaVerify.kt` | Wire sealing, XEdDSA signatures, presence-key rotation, contact-card crypto |
| `mesh/crypto/ratchet/` | 9 | 3,469 | 9 up | `RatchetSessions.kt` (1,112L), `RatchetEngine.kt` (1,102L), `GroupRatchetEngine.kt`, `GroupRatchetSessions.kt`, `RatchetCrypto.kt` | Double Ratchet (DM E2EE) and Sender-Key / Group Ratchet engines |
| `mesh/crypto/scope/` | 2 | 798 | 2 up | `ScopeCrypto.kt` (566L), `SpoolPow.kt` (232L) | Scope-key derivation for Internet spools/Commons and proof-of-work anti-spam |
| `mesh/protocol/` | 10 | 2,892 | 10 up | `Wire.kt` (1,224L), `Protocol.kt`, `StyleSpans.kt`, `CborText.kt`, `LinkPreviewBlob.kt`, `LanguageRegistry.kt` | CBOR wire codec, `FrameType` definitions, `RelayEnvelope`, inline rich-text spans |
| `mesh/power/` | 5 | 551 | 5 up | `LowPower.kt`, `PowerState.kt`, `PowerMonitor.kt`, `ElapsedWait.kt`, `AppVisibility.kt` | Battery-level / Doze / screen-state posture driving scan/motion heal throttling |
| `mesh/wear/` | 1 | 271 | 1 up | `WearStatusSource.kt` | Aggregates mesh state for Wear OS GATT server |

---

### Data & Persistence Package (`knit/data/` — 172 files, 24,513 lines)

| Subpackage | Files | Lines | Provenance | Key Files | Responsibility |
|---|---:|---:|---|---|---|
| `data/` (root) | 34 | 7,689 | 24 up, 3 mod, 7 new | `CommunityModeration.kt` (931L*n), `KnitMigrations.kt` (801L), `AttachmentStore.kt` (742L), `ImageStrip.kt` (558L), `MessageRepository.kt` (463L*m), `BlobRepository.kt` (394L*m), `DevCosmeticsCodec.kt` (184L*n), `ViewOnceProtectionManager.kt` (182L*n), `VerificationGossipCoordinator.kt` (165L*n), `DevBubbleColorCodec.kt` (86L*n), `DeleteForEveryoneCodec.kt` (60L*n), `ConversationPinStore.kt` (32L*n) | Room DB definition & migrations, attachment ingestion/EXIF stripping, encrypted blobs, plus all fork-added codecs (moderation, verification gossip, dev cosmetics, bubble colors, view-once, delete-for-everyone, pins) |
| `data/backup/` | 9 | 1,383 | 5 up, 4 mod | `BackupArchive.kt`, `RestoreStager.kt` (*m), `SettingsSnapshot.kt` (*m), `BackupWriter.kt` (*m), `RestoreApplier.kt` (*m), `DatabaseExport.kt` | Passphrase-encrypted full backup/restore of Room DB, identity, blobs, DataStore, and custom `SharedPreferences` |
| `data/message/` | 12 | 2,652 | 11 up, 1 mod | `MessageDao.kt` (1,014L*m), `MessageEntity.kt` (533L), `StatusNotices.kt`, `Conversations.kt`, `QuoteCheck.kt`, `CallRecord.kt` | Message table schema, keyset-cursor pagination queries, conversation ID normalization, call log rows |
| `data/settings/` | 31 | 3,081 | 30 up, 1 mod | `SettingsStore.kt` (1,237L*m), `TicketKeyStore.kt`, `SettingsKeys.kt`, `RelayRename.kt`, `HomeStore.kt`, `BadgeStore.kt` | Jetpack DataStore preferences (mesh state, theme, Liquid Glass, auto-download updates, call preferences, relay settings) |
| `data/crypto/` | 9 | 1,366 | 9 up | `IdentityKeyStore.kt`, `KeystoreSecret.kt`, `AndroidDeviceKeystore.kt`, `SqlCipherKey.kt`, `DatabaseKey.kt` | Hardware-backed Android Keystore wrapping SQLCipher DB key & Ed25519 identity keypair |
| `data/ratchet/` | 10 | 1,160 | 10 up | `RatchetRepository.kt`, `GroupRatchetRepository.kt`, `RatchetDao.kt`, `GroupRatchetDao.kt` | Persistent Double Ratchet & Group Ratchet session state in Room |
| `data/peer/`, `group/`, `commons/`, `reaction/`, `receipt/`, `pin/`, `draft/`, `forward/`, `blob/`, `presencekey/`, `scopeconfig/`, `relay/`, `search/`, `emoji/`, `video/`, `webp/` | 67 | 7,182 | 67 up | `ForwardRepository.kt` (444L), `PeerDao.kt`, `GroupDao.kt`, `ReactionDao.kt`, `VideoTranscoder.kt`, `AnimatedFrames.kt`, `RelayReach.kt`, `EmojiCatalog.kt` | Room DAOs/entities for peers, groups, commons, reactions, receipts, pinned messages, drafts, store-and-forward custody, blobs, video/WebP transcoding, and full-text search |

---

### UI Package (`knit/ui/` — 240 files, 68,113 lines)

| Subpackage | Files | Lines | Provenance | Key Files | Responsibility |
|---|---:|---:|---|---|---|
| `ui/custom/` | 2 | 4,354 | **2 mod (fork core)** | `KnitBridge.kt` (3,741L), `CustomMessengerScreen.kt` (613L) | **Active primary UI host**: `CustomWebViewCache`, `WebView` setup, 65 `@JavascriptInterface` methods, live Room/mesh → JS event pushing |
| `ui/` (root) | 19 | 2,113 | 16 up, 3 mod | `KnitApp.kt` (745L*m), `ConversationTitles.kt`, `StorageUnavailableScreen.kt`, `Permissions.kt`, `Links.kt` (*m), `MeshStartPolicy.kt` (*m) | Root Compose `NavHost` (28+ routes), mesh auto-start lifecycle observer, `LocalDevBadges` provider |
| `ui/call/` + `call/stt/` | 31 | 9,347 | 23 up, 6 mod, 2 new | `CallActivity.kt` (1,922L*m), `WebRtcCallMedia.kt` (977L*m), `WalkieTalk.kt` (652L), `DirectNetworkDetector.kt` (*m), `LanInterfaceDiscovery.kt` (*n), `AppForegroundTracker.kt` (*n), `MoonshineSpeech.kt` | Full-screen call UI, WebRTC audio media & offline LAN/SoftAP ICE refresh, walkie-talkie PTT + on-device Moonshine STT |
| `ui/chat/` *(mostly dormant)* | 30 | 17,136 | 28 up, 2 mod | `ChatScreen.kt` (6,604L*m — **unreachable**), `ChatViewModel.kt` (3,927L — **unreachable**), `MessageDetailsScreen.kt` (689L*m — **active**) | Legacy upstream Compose chat screen (replaced by `index.html`), except `MessageDetailsScreen` which is still actively routed |
| `ui/chatlist/` *(dormant)* | 8 | 2,564 | 7 up, 1 mod | `ChatListScreen.kt` (1,301L*m — **unreachable**), `ChatListViewModel.kt` (523L — **unreachable**) | Legacy upstream Compose chat list (replaced by `index.html`) |
| `ui/camera/` | 3 | 939 | 1 up, 1 mod, 1 new | `PhotoCaptureContent.kt` (656L*m), `CameraSupport.kt`, `CameraZoomPolicy.kt` (82L*n) | In-app CameraX capture with 4:3 framing, RTL-safe tap-to-focus, hardware zoom pinch/presets, in-memory byte staging |
| `ui/voice/` | 4 | 1,531 | 2 up, 2 mod | `VoiceNote.kt` (843L), `VoiceRecorder.kt` (327L*m), `VoicePlayer.kt` (245L*m), `MicGate.kt` | Native audio recording, amplitude peak extraction, playback engine bridged to WebView waveform player |
| `ui/profile/` | 5 | 2,679 | 1 up, 4 mod | `ProfileDetailsScreen.kt` (1,154L*m), `ProfileScreen.kt` (568L*m), `ProfileDetailsViewModel.kt` (*m), `ProfileViewModel.kt` (*m), `AvatarCropDialog.kt` | Own profile editor (preserving `DevCosmeticsCodec` tags) and peer profile details view |
| `ui/settings/`, `callsettings/` | 7 | 2,680 | 5 up, 2 mod | `SettingsScreen.kt` (1,049L*m), `SettingsViewModel.kt` (*m), `ChatSettingsScreen.kt`, `CallSettingsScreen.kt` | Native Settings screens (Share App, Language, Liquid Glass, Auto-Download Updates, Calls, Backup, Relays, LoRa) |
| `ui/onboarding/` | 4 | 1,367 | 3 up, 1 mod | `OnboardingPages.kt` (*m), `OnboardingScreen.kt`, `OnboardingPermissions.kt`, `OnboardingViewModel.kt` | First-launch Welcome, Display Name, and Radio/Battery Permission wizard |
| `ui/backup/`, `signout/`, `invite/` | 8 | 1,203 | 5 up, 3 mod | `BackupScreen.kt`, `BackupViewModel.kt`, `RestartActivity.kt`, `SignOut.kt`, `ShareApk.kt` (*m), `ApkMerger.kt` | Encrypted backup/restore UI, process restart, full data wipe sign-out, APK sharing sheet |
| `ui/contacts/`, `addcontact/`, `scan/`, `requests/`, `blocked/`, `search/`, `share/`, `group/`, `commons/`, `verify/` | 24 | 5,976 | 14 up, 10 mod | `ContactsScreen.kt`, `AddContactScreen.kt`, `QrScannerContent.kt`, `MessageRequestsScreen.kt`, `BlockedUsersScreen.kt`, `SearchScreen.kt`, `ShareTargetScreen.kt`, `GroupDetailsScreen.kt`, `CommonsDetailsScreen.kt`, `EncryptionSection.kt` | Active native Compose utility/detail screens routed from `KnitApp` and `KnitBridge.navigateToNativeScreen` |
| `ui/diagnostics/`, `devview/`, `yourmesh/`, `relay/`, `lora/` | 30 | 9,767 | 29 up, 1 mod | `DiagnosticsScreen.kt` (2,135L*m), `MeshHud.kt`, `EventConsoleScreen.kt`, `YourMeshScreen.kt`, `InternetRelayScreen.kt`, `LoraRadioScreen.kt` | Mesh diagnostics, crash/field log viewers, upstream dev HUD/event console, relay & LoRa config screens |
| `ui/components/`, `theme/`, `image/`, `translate/`, `about/`, `donate/`, `whatsnew/`, `review/`, `util/`, `icons/`, `preview/` | 68 | 7,964 | 61 up, 5 mod, 2 new | `DevBadges.kt` (*n), `PeerNameText.kt` (*m), `AppLocaleManager.kt` (*n), `Theme.kt` (*m), `TranslationBlock.kt`, `AboutScreen.kt` | Shared Compose UI primitives, blue badge component, locale manager, Material 3 theme, Coil blob image loader, translation widgets |

---

## 1.4 Automated Test Suites

| Directory | Layer | Files | Lines | Provenance | Responsibility |
|---|---|---:|---:|---|---|
| `app/src/test/java/app/getknit/knit/` | JVM Unit Tests (JUnit) | 21 | 2,666 | **21 new** | Unit tests for `P2pUpdateEngine`, `CommunityModeration`, `GlobalVerificationAndHistory`, `TaskRemovalPolicy` (`BackgroundAndFirstLaunchTest`), `BackupRestoreAudit`, `CallFlowAudit`, `LanInterfaceDiscovery`, `ViewOnceProtection`, `AppLocaleCoverage`, codecs, and mesh restart/stop |
| `scripts/test_v6_*.mjs` | Node.js Verification | 18 | ~4,600 | **18 new** | End-to-end JS syntax checks, behavioral simulations (scroll, reactions, swipe-back, voice state machine, pagination merge, cross-feature interactions), real loopback UDP/TCP harnesses (voice call & P2P update chunks), and Kotlin static contract assertions |
