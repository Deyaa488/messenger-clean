package app.getknit.knit.update

import app.getknit.knit.transfer.DirectWifi
import app.getknit.knit.transfer.DirectWifiException
import app.getknit.knit.transfer.DirectWifiLease
import app.getknit.knit.transfer.GroupAddress
import app.getknit.knit.transfer.GroupCredentials
import app.getknit.knit.transfer.HostedGroup
import app.getknit.knit.transfer.JoinedGroup
import app.getknit.knit.transfer.TransferRefusal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.net.InetAddress
import java.util.Random
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

class P2pUpdateEngineTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private class RecordingNotifier : P2pUpdateNotifier {
        val discovered = CopyOnWriteArrayList<Pair<String, Boolean>>()
        val ready = CopyOnWriteArrayList<Pair<String, File>>()
        val cancelledDiscovery = AtomicInteger(0)

        override fun notifyUpdateDiscovered(
            versionName: String,
            autoDownloadEnabled: Boolean,
        ) {
            discovered.add(versionName to autoDownloadEnabled)
        }

        override fun notifyUpdateReady(
            versionName: String,
            stagedApkFile: File,
        ) {
            ready.add(versionName to stagedApkFile)
        }

        override fun cancelDiscovery() {
            cancelledDiscovery.incrementAndGet()
        }
    }

    private fun createSyntheticApk(
        name: String,
        sizeBytes: Int,
        seed: Long = 42L,
    ): File {
        val file = File(tempFolder.root, name)
        val rng = Random(seed)
        val data = ByteArray(sizeBytes)
        rng.nextBytes(data)
        file.writeBytes(data)
        return file
    }

    private fun acceptingVerifier(expectedVersionCode: Long): ApkSignatureVerifier =
        object : ApkSignatureVerifier {
            override fun verifyAssembledApk(
                apkFile: File,
                expectedPackageName: String,
                expectedVersionCode: Long,
                installedVersionCode: Long,
            ): ApkVerificationResult {
                if (expectedPackageName != P2pUpdateConstants.EXPECTED_PACKAGE_NAME) {
                    return ApkVerificationResult.Rejected("package_name_mismatch")
                }
                if (expectedVersionCode <= installedVersionCode) {
                    return ApkVerificationResult.Rejected("downgrade_or_same_version")
                }
                return ApkVerificationResult.Verified(
                    packageName = expectedPackageName,
                    versionCode = expectedVersionCode,
                    versionName = "2.0.0",
                    signerSha256 = P2pUpdateConstants.PERMANENT_RELEASE_CERT_SHA256,
                )
            }
        }

    private fun rejectingVerifier(reason: String = "signing_certificate_mismatch"): ApkSignatureVerifier =
        object : ApkSignatureVerifier {
            override fun verifyAssembledApk(
                apkFile: File,
                expectedPackageName: String,
                expectedVersionCode: Long,
                installedVersionCode: Long,
            ): ApkVerificationResult = ApkVerificationResult.Rejected(reason)
        }

    @Test
    fun versionHandshakeDetectsNewerAndSkipsEqualOrOlder() =
        runBlocking {
            val apkV2 = createSyntheticApk("knit-v2.apk", 512 * 1024, seed = 100L)
            val manifestV2 = P2pUpdateChunkManager.buildManifestFromApk(apkV2, P2pUpdateConstants.EXPECTED_PACKAGE_NAME, 200L, "2.0.0", chunkSize = 64 * 1024)
            val storage = P2pUpdateStorage(tempFolder.newFolder("store1"))
            val notifier = RecordingNotifier()
            val sentSignals = CopyOnWriteArrayList<Pair<String, P2pUpdateWireMessage>>()

            val engine =
                P2pUpdateEngine(
                    storage = storage,
                    verifier = acceptingVerifier(200L),
                    notifier = notifier,
                    signals = { peerId, raw ->
                        P2pUpdateWireMessage.decode(raw)?.let { sentSignals.add(peerId to it) }
                        true
                    },
                    localInfoProvider = {
                        LocalInstalledApkInfo(
                            packageName = P2pUpdateConstants.EXPECTED_PACKAGE_NAME,
                            versionCode = 150L,
                            versionName = "1.5.0",
                            sourceApkFile = null,
                            isSplitInstall = false,
                            signerMatchesPermanentKey = true,
                            sourceEligible = false,
                        )
                    },
                    stagingFileProvider = { File(tempFolder.root, "staged-$it.apk") },
                    autoDownloadFlow = MutableStateFlow(true),
                    scope = this,
                    io = Dispatchers.IO,
                )

            // 1. Equal version (150) and older version (100) must trigger ZERO notifications & ZERO manifest requests.
            val helloOlder =
                P2pUpdateHello(
                    packageName = P2pUpdateConstants.EXPECTED_PACKAGE_NAME,
                    versionCode = 100L,
                    versionName = "1.0.0",
                    apkSha256 = manifestV2.apkSha256,
                    apkSize = manifestV2.apkSize,
                    chunkSize = manifestV2.chunkSize,
                    chunkCount = manifestV2.chunkCount,
                    manifestSha256 = manifestV2.manifestSha256,
                )
            engine.handleSignal("peer-old", P2pUpdateWireMessage(type = P2pUpdateWireMessage.TYPE_HELLO, hello = helloOlder))
            assertEquals(0, notifier.discovered.size)
            assertTrue(sentSignals.none { it.second.type == P2pUpdateWireMessage.TYPE_MANIFEST_REQ })

            // 2. Newer version (200) must fire Discovery Notification #1 BEFORE any chunk transfer.
            val helloNewer =
                helloOlder.copy(
                    versionCode = 200L,
                    versionName = "2.0.0",
                )
            engine.handleSignal("peer-new", P2pUpdateWireMessage(type = P2pUpdateWireMessage.TYPE_HELLO, hello = helloNewer))
            assertEquals(1, notifier.discovered.size)
            assertEquals("2.0.0", notifier.discovered[0].first)
            assertEquals(0, notifier.ready.size)
            assertTrue(sentSignals.any { it.second.type == P2pUpdateWireMessage.TYPE_MANIFEST_REQ })

            // 3. Reconnect with same peer must NOT spam Notification #1 again.
            engine.handleSignal("peer-new", P2pUpdateWireMessage(type = P2pUpdateWireMessage.TYPE_HELLO, hello = helloNewer))
            assertEquals(1, notifier.discovered.size)
        }

    @Test
    fun interruptionAt10_50_90ResumesOnlyMissingChunksOverRealLoopbackTcp() =
        runBlocking {
            val chunkSize = 32 * 1024
            val apkFile = createSyntheticApk("knit-resume.apk", chunkSize * 20 + 1234, seed = 77L) // 21 chunks
            val manifest = P2pUpdateChunkManager.buildManifestFromApk(apkFile, P2pUpdateConstants.EXPECTED_PACKAGE_NAME, 300L, "3.0.0", chunkSize = chunkSize)
            val storage = P2pUpdateStorage(tempFolder.newFolder("store-resume"))
            storage.saveManifest(manifest)

            // Simulate interruptions at ~10% (2 chunks), ~50% (10 chunks), ~90% (19 chunks)
            val checkpoints = listOf(0 until 2, 2 until 10, 10 until 19, 19 until manifest.chunkCount)
            for (range in checkpoints) {
                val reconBefore = storage.reconcileDiskState(manifest)
                val targetIndices = range.toList()
                assertTrue(reconBefore.missingIndices.containsAll(targetIndices))

                val sessionKey = P2pUpdateTcpTransport.generateSessionKey()
                val sessionId = P2pUpdateTcpTransport.generateSessionId()
                val server = P2pUpdateTcpTransport.bindServer(listOf(InetAddress.getLoopbackAddress()))
                val serveJob =
                    launch(Dispatchers.IO) {
                        server.serveOneSession(sessionId, sessionKey, apkFile, manifest, Dispatchers.IO)
                    }
                val fetched =
                    P2pUpdateTcpTransport.fetchMissingChunks(
                        endpoints = listOf("127.0.0.1"),
                        port = server.port,
                        sessionId = sessionId,
                        sessionKey = sessionKey,
                        manifest = manifest,
                        missingIndices = targetIndices,
                        storage = storage,
                        io = Dispatchers.IO,
                    )
                serveJob.join()
                server.close()
                assertEquals(targetIndices.size, fetched)
            }

            val finalRecon = storage.reconcileDiskState(manifest)
            assertTrue(finalRecon.isComplete(manifest.chunkCount))
            assertEquals(0, finalRecon.corruptedIndices.size)
        }

    @Test
    fun singleCorruptedChunkOnlyRefetchesThatChunkAndPreservesAllOthers() =
        runBlocking {
            val chunkSize = 16 * 1024
            val apkFile = createSyntheticApk("knit-corrupt.apk", chunkSize * 10, seed = 99L)
            val manifest = P2pUpdateChunkManager.buildManifestFromApk(apkFile, P2pUpdateConstants.EXPECTED_PACKAGE_NAME, 310L, "3.1.0", chunkSize = chunkSize)
            val storage = P2pUpdateStorage(tempFolder.newFolder("store-corrupt"))
            storage.saveManifest(manifest)

            // Write all 10 valid chunks
            for (i in 0 until manifest.chunkCount) {
                val bytes = P2pUpdateChunkManager.readChunk(apkFile, manifest, i)!!
                assertTrue(storage.writeVerifiedChunk(manifest, i, bytes))
            }

            // Corrupt ONLY chunk 5 on disk
            val chunk5File = storage.chunkFile(manifest.apkSha256, 5)
            val tampered = chunk5File.readBytes()
            tampered[0] = (tampered[0].toInt() xor 0xFF).toByte()
            chunk5File.writeBytes(tampered)

            val recon = storage.reconcileDiskState(manifest)
            assertEquals(listOf(5), recon.corruptedIndices)
            assertEquals(listOf(5), recon.missingIndices)
            assertEquals(9, recon.verifiedIndices.size)
            assertFalse(chunk5File.exists()) // Corrupted file was deleted

            // Re-fetch ONLY chunk 5 and verify full assembly succeeds
            val replacement = P2pUpdateChunkManager.readChunk(apkFile, manifest, 5)!!
            assertTrue(storage.writeVerifiedChunk(manifest, 5, replacement))

            val staged = File(tempFolder.root, "staged-corrupt-fixed.apk")
            val outcome =
                P2pUpdateChunkManager.assembleAndVerify(
                    manifest = manifest,
                    storage = storage,
                    verifier = acceptingVerifier(310L),
                    installedVersionCode = 100L,
                    finalStagingFile = staged,
                )
            assertTrue(outcome is AssemblyOutcome.Ready)
            assertTrue(staged.exists())
        }

    @Test
    fun peerSwitchMidTransferFetchesOnlyRemaining40PercentFromPeerB() =
        runBlocking {
            val chunkSize = 16 * 1024
            val apkFile = createSyntheticApk("knit-switch.apk", chunkSize * 10, seed = 123L)
            val manifest = P2pUpdateChunkManager.buildManifestFromApk(apkFile, P2pUpdateConstants.EXPECTED_PACKAGE_NAME, 320L, "3.2.0", chunkSize = chunkSize)
            val storage = P2pUpdateStorage(tempFolder.newFolder("store-switch"))
            storage.saveManifest(manifest)

            // Peer A supplies 60% (chunks 0..5) then disconnects
            for (i in 0 until 6) {
                val bytes = P2pUpdateChunkManager.readChunk(apkFile, manifest, i)!!
                assertTrue(storage.writeVerifiedChunk(manifest, i, bytes))
            }

            // Peer B joins with identical manifest: reconcileDiskState must request ONLY chunks 6..9
            val recon = storage.reconcileDiskState(manifest)
            assertEquals(listOf(6, 7, 8, 9), recon.missingIndices)
            assertEquals(6, recon.verifiedIndices.size)

            val sessionKey = P2pUpdateTcpTransport.generateSessionKey()
            val sessionId = P2pUpdateTcpTransport.generateSessionId()
            val serverB = P2pUpdateTcpTransport.bindServer(listOf(InetAddress.getLoopbackAddress()))
            val serveJob =
                launch(Dispatchers.IO) {
                    serverB.serveOneSession(sessionId, sessionKey, apkFile, manifest, Dispatchers.IO)
                }
            val fetchedFromB =
                P2pUpdateTcpTransport.fetchMissingChunks(
                    endpoints = listOf("127.0.0.1"),
                    port = serverB.port,
                    sessionId = sessionId,
                    sessionKey = sessionKey,
                    manifest = manifest,
                    missingIndices = recon.missingIndices,
                    storage = storage,
                    io = Dispatchers.IO,
                )
            serveJob.join()
            serverB.close()
            assertEquals(4, fetchedFromB)
            assertTrue(storage.reconcileDiskState(manifest).isComplete(manifest.chunkCount))
        }

    @Test
    fun tamperedApkPassingAllChunkHashesIsRejectedAtSignatureGateAndNeverNotifies() =
        runBlocking {
            val chunkSize = 16 * 1024
            val maliciousApk = createSyntheticApk("malicious.apk", chunkSize * 4, seed = 666L)
            val craftedManifest =
                P2pUpdateChunkManager.buildManifestFromApk(
                    apkFile = maliciousApk,
                    packageName = P2pUpdateConstants.EXPECTED_PACKAGE_NAME,
                    versionCode = 999L,
                    versionName = "9.9.9",
                    chunkSize = chunkSize,
                )
            val storage = P2pUpdateStorage(tempFolder.newFolder("store-malicious"))
            storage.saveManifest(craftedManifest)
            for (i in 0 until craftedManifest.chunkCount) {
                assertTrue(storage.writeVerifiedChunk(craftedManifest, i, P2pUpdateChunkManager.readChunk(maliciousApk, craftedManifest, i)!!))
            }

            val notifier = RecordingNotifier()
            val staged = File(tempFolder.root, "staged-malicious.apk")
            val engine =
                P2pUpdateEngine(
                    storage = storage,
                    verifier = rejectingVerifier("signing_certificate_mismatch"),
                    notifier = notifier,
                    signals = { _, _ -> true },
                    localInfoProvider = {
                        LocalInstalledApkInfo(P2pUpdateConstants.EXPECTED_PACKAGE_NAME, 100L, "1.0.0", null, false, true, false)
                    },
                    stagingFileProvider = { staged },
                    autoDownloadFlow = MutableStateFlow(true),
                    scope = this,
                    io = Dispatchers.IO,
                )

            val outcome = engine.finalizeAndVerify(craftedManifest)
            assertTrue(outcome is AssemblyOutcome.SecurityRejected)
            assertFalse(staged.exists())
            assertEquals(0, notifier.ready.size)
            assertTrue(storage.isRejected(craftedManifest.apkSha256))
            assertNull(engine.state.value.stagedApkPath)
            assertEquals(P2pUpdatePhase.FAILED, engine.state.value.phase)
        }

    @Test
    fun autoDownloadToggleOffBlocksTransferAndPreservesPartialChunks() =
        runBlocking {
            val chunkSize = 16 * 1024
            val apk = createSyntheticApk("knit-auto.apk", chunkSize * 4, seed = 55L)
            val manifest = P2pUpdateChunkManager.buildManifestFromApk(apk, P2pUpdateConstants.EXPECTED_PACKAGE_NAME, 400L, "4.0.0", chunkSize = chunkSize)
            val storage = P2pUpdateStorage(tempFolder.newFolder("store-auto"))
            storage.saveManifest(manifest)
            assertTrue(storage.writeVerifiedChunk(manifest, 0, P2pUpdateChunkManager.readChunk(apk, manifest, 0)!!))

            val notifier = RecordingNotifier()
            val sent = CopyOnWriteArrayList<P2pUpdateWireMessage>()
            val autoFlow = MutableStateFlow(false)
            val engine =
                P2pUpdateEngine(
                    storage = storage,
                    verifier = acceptingVerifier(400L),
                    notifier = notifier,
                    signals = { _, raw ->
                        P2pUpdateWireMessage.decode(raw)?.let { sent.add(it) }
                        true
                    },
                    localInfoProvider = {
                        LocalInstalledApkInfo(P2pUpdateConstants.EXPECTED_PACKAGE_NAME, 100L, "1.0.0", null, false, true, false)
                    },
                    stagingFileProvider = { File(tempFolder.root, "staged-auto.apk") },
                    autoDownloadFlow = autoFlow,
                    scope = this,
                    io = Dispatchers.IO,
                )
            engine.start()
            val hello =
                P2pUpdateHello(
                    packageName = P2pUpdateConstants.EXPECTED_PACKAGE_NAME,
                    versionCode = 400L,
                    versionName = "4.0.0",
                    apkSha256 = manifest.apkSha256,
                    apkSize = manifest.apkSize,
                    chunkSize = manifest.chunkSize,
                    chunkCount = manifest.chunkCount,
                    manifestSha256 = manifest.manifestSha256,
                )
            engine.handleSignal("peer-1", P2pUpdateWireMessage(type = P2pUpdateWireMessage.TYPE_HELLO, hello = hello))

            assertEquals(1, notifier.discovered.size)
            assertTrue(sent.none { it.type == P2pUpdateWireMessage.TYPE_SESSION_REQ || it.type == P2pUpdateWireMessage.TYPE_CHUNK_REQ })
            assertEquals(1, storage.reconcileDiskState(manifest).verifiedIndices.size)
            engine.stop()
        }

    @Test
    fun directWifiLeaseVoiceCallAlwaysPreemptsUpdateAndNeverGetsBlocked() =
        runBlocking {
            val fakeRadio =
                object : DirectWifi {
                    val released = AtomicInteger(0)
                    override fun refusal(): TransferRefusal? = null
                    override suspend fun host(credentials: GroupCredentials, timeoutMs: Long): HostedGroup =
                        HostedGroup(listOf(GroupAddress(InetAddress.getLoopbackAddress(), 8)), 5180, "p2p-wlan0-0")
                    override suspend fun join(credentials: GroupCredentials, attemptMs: Long, ipv4: Boolean): JoinedGroup =
                        JoinedGroup(InetAddress.getLoopbackAddress(), "p2p-wlan0-0")
                    override suspend fun release() {
                        released.incrementAndGet()
                    }
                }
            val lease = DirectWifiLease(fakeRadio)
            val updateView = lease.leasedTo(DirectWifiLease.UPDATE)
            val callView = lease.leasedTo("call-42")
            val transferView = lease.leasedTo(DirectWifiLease.TRANSFER)

            // 1. Update acquires lease when free; registers preempt callback that releases cleanly.
            val preempted = AtomicBoolean(false)
            lease.registerPreemptCallback(DirectWifiLease.UPDATE) {
                preempted.set(true)
                runBlocking { updateView.release() }
            }
            updateView.host(GroupCredentials.random(), 1000L)
            assertEquals(DirectWifiLease.UPDATE, lease.owner)

            // 2. Voice call requests radio -> preempts UPDATE immediately and acquires lease!
            callView.host(GroupCredentials.random(), 1000L)
            assertTrue(preempted.get())
            assertEquals("call-42", lease.owner)

            // 3. While call holds lease, UPDATE cannot acquire it (Busy) and updateView.release() cannot drop call's lease!
            var busyThrown = false
            try {
                updateView.host(GroupCredentials.random(), 1000L)
            } catch (e: DirectWifiException) {
                busyThrown = (e.refusal == TransferRefusal.Busy)
            }
            assertTrue(busyThrown)
            updateView.release()
            assertEquals("call-42", lease.owner)

            // 4. Call releases; manual TRANSFER takes lease; UPDATE cannot preempt manual TRANSFER.
            callView.release()
            assertNull(lease.owner)
            transferView.host(GroupCredentials.random(), 1000L)
            assertEquals(DirectWifiLease.TRANSFER, lease.owner)
            var transferProtected = false
            try {
                updateView.host(GroupCredentials.random(), 1000L)
            } catch (e: DirectWifiException) {
                transferProtected = (e.refusal == TransferRefusal.Busy)
            }
            assertTrue(transferProtected)
            transferView.release()
        }

    @Test
    fun manifestBoundsValidationRejectsMalformedAndWrongPackageAndDowngrade() {
        val fakeHash = "a".repeat(64)
        val wrongPkg =
            P2pUpdateManifest("com.evil.app", 200L, "2.0", 65536L, 32768, 2, fakeHash, listOf(fakeHash, fakeHash)).withCanonicalHash()
        assertEquals("package_mismatch", wrongPkg.validate(P2pUpdateConstants.EXPECTED_PACKAGE_NAME))

        val badChunkCount =
            P2pUpdateManifest(P2pUpdateConstants.EXPECTED_PACKAGE_NAME, 200L, "2.0", 65536L, 32768, 5, fakeHash, listOf(fakeHash, fakeHash)).withCanonicalHash()
        assertNotNull(badChunkCount.validate(P2pUpdateConstants.EXPECTED_PACKAGE_NAME))

        val hugeApk =
            P2pUpdateManifest(P2pUpdateConstants.EXPECTED_PACKAGE_NAME, 200L, "2.0", P2pUpdateConstants.MAX_APK_SIZE_BYTES + 1L, 262144, 1, fakeHash, listOf(fakeHash)).withCanonicalHash()
        assertEquals("invalid_apk_size", hugeApk.validate(P2pUpdateConstants.EXPECTED_PACKAGE_NAME))
    }

    @Test
    fun unreachableLanFallsBackToBluetoothAndCompletes100Percent() =
        runBlocking {
            // Simulate a 1.5 MiB APK (~6 chunks of 256 KiB -> requires 2 Bluetooth batches of 4 + 2 chunks!)
            val apkV2 = createSyntheticApk("knit-bt-v2.apk", 1536 * 1024, seed = 777L)
            val senderStore = P2pUpdateStorage(tempFolder.newFolder("sim-bt-sender"))
            val receiverStore = P2pUpdateStorage(tempFolder.newFolder("sim-bt-receiver"))
            val senderNotifier = RecordingNotifier()
            val receiverNotifier = RecordingNotifier()

            lateinit var senderEngine: P2pUpdateEngine
            lateinit var receiverEngine: P2pUpdateEngine

            // Sender advertises an unreachable RFC 5737 IP (simulating Sender on home Wi-Fi while Receiver is Bluetooth-only)
            val unreachableLan = InetAddress.getByName("192.0.2.1")

            senderEngine =
                P2pUpdateEngine(
                    storage = senderStore,
                    verifier = acceptingVerifier(300L),
                    notifier = senderNotifier,
                    signals = { _, raw ->
                        receiverEngine.onSignal("peer-sender", raw)
                        true
                    },
                    localInfoProvider = {
                        LocalInstalledApkInfo(
                            packageName = P2pUpdateConstants.EXPECTED_PACKAGE_NAME,
                            versionCode = 300L,
                            versionName = "3.0.0",
                            sourceApkFile = apkV2,
                            isSplitInstall = false,
                            signerMatchesPermanentKey = true,
                            sourceEligible = true,
                        )
                    },
                    stagingFileProvider = { File(tempFolder.root, "sim-bt-s-$it.apk") },
                    autoDownloadFlow = MutableStateFlow(true),
                    scope = this,
                    lanEndpointsProvider = { listOf(unreachableLan) },
                    io = Dispatchers.IO,
                )

            receiverEngine =
                P2pUpdateEngine(
                    storage = receiverStore,
                    verifier = acceptingVerifier(300L),
                    notifier = receiverNotifier,
                    signals = { _, raw ->
                        senderEngine.onSignal("peer-receiver", raw)
                        true
                    },
                    localInfoProvider = {
                        LocalInstalledApkInfo(
                            packageName = P2pUpdateConstants.EXPECTED_PACKAGE_NAME,
                            versionCode = 200L,
                            versionName = "2.0.0",
                            sourceApkFile = null,
                            isSplitInstall = false,
                            signerMatchesPermanentKey = true,
                            sourceEligible = false,
                        )
                    },
                    stagingFileProvider = { File(tempFolder.root, "sim-bt-r-$it.apk") },
                    autoDownloadFlow = MutableStateFlow(true),
                    scope = this,
                    lanEndpointsProvider = { emptyList() },
                    io = Dispatchers.IO,
                )

            senderEngine.start()
            receiverEngine.start()
            try {
                // Connect over Bluetooth Mesh
                senderEngine.onPeerConnected("peer-receiver")
                receiverEngine.onPeerConnected("peer-sender")

                // Wait up to 25s for unreachable LAN timeout -> automatic Bluetooth fallback -> 2 batches -> 100% READY
                val deadline = System.currentTimeMillis() + 25_000L
                while (System.currentTimeMillis() < deadline && receiverEngine.state.value.phase != P2pUpdatePhase.READY_TO_INSTALL) {
                    kotlinx.coroutines.delay(100)
                }

                val finalState = receiverEngine.state.value
                assertEquals(P2pUpdatePhase.READY_TO_INSTALL, finalState.phase)
                assertEquals(100, finalState.progressPercent)
                assertEquals(6, finalState.verifiedChunks)
                assertEquals(1, receiverNotifier.discovered.size)
                assertEquals(1, receiverNotifier.ready.size)
                assertTrue(File(finalState.stagedApkPath!!).readBytes().contentEquals(apkV2.readBytes()))
            } finally {
                senderEngine.stop()
                receiverEngine.stop()
            }
        }

    @Test
    fun bluetoothTransferUpgradesLiveToSoftApLanMidTransferWithoutLosingChunks() =
        runBlocking {
            // 2 MiB APK (8 chunks of 256 KiB): first 4 chunks over Bluetooth, then Hotspot/LAN turns ON ->
            // remaining 4 chunks automatically upgrade to SOFTAP_LAN TCP without re-downloading first 4!
            val apkV2 = createSyntheticApk("knit-upgrade-v2.apk", 2048 * 1024, seed = 888L)
            val senderStore = P2pUpdateStorage(tempFolder.newFolder("sim-upg-sender"))
            val receiverStore = P2pUpdateStorage(tempFolder.newFolder("sim-upg-receiver"))
            val senderNotifier = RecordingNotifier()
            val receiverNotifier = RecordingNotifier()
            val hotspotActive = AtomicBoolean(false)
            val observedTransports = CopyOnWriteArrayList<P2pUpdateTransportKind>()

            lateinit var senderEngine: P2pUpdateEngine
            lateinit var receiverEngine: P2pUpdateEngine

            senderEngine =
                P2pUpdateEngine(
                    storage = senderStore,
                    verifier = acceptingVerifier(400L),
                    notifier = senderNotifier,
                    signals = { _, raw ->
                        receiverEngine.onSignal("peer-sender", raw)
                        true
                    },
                    localInfoProvider = {
                        LocalInstalledApkInfo(
                            packageName = P2pUpdateConstants.EXPECTED_PACKAGE_NAME,
                            versionCode = 400L,
                            versionName = "4.0.0",
                            sourceApkFile = apkV2,
                            isSplitInstall = false,
                            signerMatchesPermanentKey = true,
                            sourceEligible = true,
                        )
                    },
                    stagingFileProvider = { File(tempFolder.root, "sim-upg-s-$it.apk") },
                    autoDownloadFlow = MutableStateFlow(true),
                    scope = this,
                    lanEndpointsProvider = {
                        if (hotspotActive.get()) listOf(InetAddress.getLoopbackAddress()) else emptyList()
                    },
                    io = Dispatchers.IO,
                )

            receiverEngine =
                P2pUpdateEngine(
                    storage = receiverStore,
                    verifier = acceptingVerifier(400L),
                    notifier = receiverNotifier,
                    signals = { _, raw ->
                        senderEngine.onSignal("peer-receiver", raw)
                        true
                    },
                    localInfoProvider = {
                        LocalInstalledApkInfo(
                            packageName = P2pUpdateConstants.EXPECTED_PACKAGE_NAME,
                            versionCode = 200L,
                            versionName = "2.0.0",
                            sourceApkFile = null,
                            isSplitInstall = false,
                            signerMatchesPermanentKey = true,
                            sourceEligible = false,
                        )
                    },
                    stagingFileProvider = { File(tempFolder.root, "sim-upg-r-$it.apk") },
                    autoDownloadFlow = MutableStateFlow(true),
                    scope = this,
                    lanEndpointsProvider = {
                        if (hotspotActive.get()) listOf(InetAddress.getLoopbackAddress()) else emptyList()
                    },
                    io = Dispatchers.IO,
                )

            val observerJob =
                launch(Dispatchers.Default) {
                    receiverEngine.state.collect { state ->
                        if (state.activeTransport != P2pUpdateTransportKind.NONE) {
                            observedTransports.add(state.activeTransport)
                        }
                        // Turn on Hotspot/LAN right after the first chunk arrives over Bluetooth!
                        if (state.verifiedChunks >= 1 && !hotspotActive.get()) {
                            hotspotActive.set(true)
                        }
                    }
                }

            senderEngine.start()
            receiverEngine.start()
            try {
                senderEngine.onPeerConnected("peer-receiver")
                receiverEngine.onPeerConnected("peer-sender")

                val deadline = System.currentTimeMillis() + 25_000L
                while (System.currentTimeMillis() < deadline && receiverEngine.state.value.phase != P2pUpdatePhase.READY_TO_INSTALL) {
                    kotlinx.coroutines.delay(50)
                }

                val finalState = receiverEngine.state.value
                assertEquals(P2pUpdatePhase.READY_TO_INSTALL, finalState.phase)
                assertEquals(100, finalState.progressPercent)
                assertTrue("Expected initial Bluetooth transfer", P2pUpdateTransportKind.MESH_BLUETOOTH in observedTransports)
                assertTrue("Expected live upgrade to SOFTAP_LAN TCP", P2pUpdateTransportKind.SOFTAP_LAN in observedTransports)
                assertTrue(File(finalState.stagedApkPath!!).readBytes().contentEquals(apkV2.readBytes()))
            } finally {
                observerJob.cancel()
                senderEngine.stop()
                receiverEngine.stop()
            }
        }

    @Test
    fun wildcardTcpServerAcceptsSecondaryHotspotInterface() =
        runBlocking {
            val apkV2 = createSyntheticApk("knit-ap0-v2.apk", 512 * 1024, seed = 999L)
            val manifest = P2pUpdateChunkManager.buildManifestFromApk(apkV2, P2pUpdateConstants.EXPECTED_PACKAGE_NAME, 500L, "5.0.0")
            val storage = P2pUpdateStorage(tempFolder.newFolder("sim-ap0-store"))
            val sessionKey = P2pUpdateTcpTransport.generateSessionKey()
            val sessionId = P2pUpdateTcpTransport.generateSessionId()

            // Pass a non-loopback primary + loopback secondary (simulating wlan0 + ap0/swlan0 Hotspot)
            val server = P2pUpdateTcpTransport.bindServer(listOf(InetAddress.getByName("192.0.2.1"), InetAddress.getLoopbackAddress()))
            val serverJob =
                launch(Dispatchers.IO) {
                    server.serveOneSession(sessionId, sessionKey, apkV2, manifest, Dispatchers.IO)
                }
            try {
                val written =
                    P2pUpdateTcpTransport.fetchMissingChunks(
                        endpoints = listOf("127.0.0.1"),
                        port = server.port,
                        sessionId = sessionId,
                        sessionKey = sessionKey,
                        manifest = manifest,
                        missingIndices = (0 until manifest.chunkCount).toList(),
                        storage = storage,
                        io = Dispatchers.IO,
                    )
                assertEquals(manifest.chunkCount, written)
            } finally {
                server.close()
                serverJob.cancel()
            }
        }
}
