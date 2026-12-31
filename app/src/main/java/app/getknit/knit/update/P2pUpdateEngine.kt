package app.getknit.knit.update

import app.getknit.knit.transfer.DirectWifi
import app.getknit.knit.transfer.DirectWifiLease
import app.getknit.knit.transfer.GroupCredentials
import app.getknit.knit.ui.call.LanInterfaceDiscovery
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.InetAddress
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Single authoritative native Kotlin coordinator for Peer-to-Peer App Update Distribution.
 *
 * Responsibilities:
 * - Cheap authenticated version-handshake (`TYPE_HELLO`) before any chunk bytes move.
 * - Strict two-notification sequence: Discovery (#1 before any chunk) -> Ready to Install (#2 only
 *   after full chunk + cryptographic APK Signature Scheme v2+ verification).
 * - Multi-transport delivery: Tier 1 SoftAP/LAN TCP -> Tier 2 Wi-Fi Direct (`DirectWifiLease.UPDATE`,
 *   immediately preempted by voice calls/manual transfers) -> Tier 3 Mesh/Bluetooth chunk fallback.
 * - Exact partial-completion reconciliation, single corrupted-chunk replacement, mid-transfer source
 *   peer switching, and full persistence across process death and device restarts.
 */
class P2pUpdateEngine(
    private val storage: P2pUpdateStorage,
    private val verifier: ApkSignatureVerifier,
    private val notifier: P2pUpdateNotifier,
    private val signals: P2pUpdateSignals,
    private val localInfoProvider: () -> LocalInstalledApkInfo,
    private val stagingFileProvider: (versionName: String) -> File,
    private val autoDownloadFlow: Flow<Boolean>,
    private val scope: CoroutineScope,
    private val wifiLease: DirectWifiLease? = null,
    private val lanEndpointsProvider: () -> List<InetAddress> = { discoverLocalLanAddresses() },
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val log: (String) -> Unit = {},
) {
    private val _state = MutableStateFlow(P2pUpdateState())
    val state: StateFlow<P2pUpdateState> = _state.asStateFlow()

    private val started = AtomicBoolean(false)
    private val autoDownloadEnabled = AtomicBoolean((autoDownloadFlow as? StateFlow<Boolean>)?.value ?: true)
    private val engineLock = Mutex()
    private val finalizeLock = Mutex()
    private var lastReadyOutcome: Pair<String, AssemblyOutcome.Ready>? = null

    // Cached manifest of THIS device's installed APK (only when sourceEligible == true).
    @Volatile private var cachedOwnManifest: P2pUpdateManifest? = null
    @Volatile private var cachedOwnSourceFile: File? = null

    // Track connected peers and which peers hold which apkSha256 update.
    private val connectedPeers = ConcurrentHashMap.newKeySet<String>()
    private val sourcesByHash = ConcurrentHashMap<String, MutableSet<String>>()
    private val peerHellos = ConcurrentHashMap<String, P2pUpdateHello>()
    private val lastHelloSentAt = ConcurrentHashMap<String, Long>()

    // Active download / upload jobs (strictly bounded: 1 download job, 1 server job).
    @Volatile private var activeDownloadJob: Job? = null
    @Volatile private var activeDownloadHash: String? = null
    @Volatile private var activeWifiDirectJob: Job? = null
    @Volatile private var activeServerJob: Job? = null
    @Volatile private var activeServer: P2pUpdateTcpTransport.BoundChunkServer? = null

    // Pending session handshake responses keyed by sessionId.
    private val pendingSessions = ConcurrentHashMap<String, kotlinx.coroutines.CompletableDeferred<P2pUpdateWireMessage>>()

    // Mesh/Bluetooth fallback segment reassembly buffer: "$apkSha256:$chunkIndex" -> array of segments.
    private val pendingMeshSegments = ConcurrentHashMap<String, Array<ByteArray?>>()

    // Emits chunkIndex whenever a Mesh/Bluetooth chunk is verified on disk so the download loop
    // awaits real delivery instead of returning 0 immediately and terminating at 0%.
    private val meshChunkVerifiedEvents = MutableSharedFlow<Pair<String, Int>>(replay = 8, extraBufferCapacity = 64)

    private var autoWatchJob: Job? = null

    private val leasedWifi: DirectWifi?
        get() = wifiLease?.leasedTo(DirectWifiLease.UPDATE)

    fun start() {
        if (!started.compareAndSet(false, true)) return
        wifiLease?.registerPreemptCallback(DirectWifiLease.UPDATE) {
            onWifiDirectPreempted()
        }
        autoWatchJob =
            scope.launch(io) {
                autoDownloadFlow.collect { enabled ->
                    val prev = autoDownloadEnabled.getAndSet(enabled)
                    if (prev != enabled) {
                        onAutoDownloadToggled(enabled)
                    }
                }
            }
        scope.launch(io) {
            recoverPersistedStateOnStartup()
        }
    }

    fun stop() {
        if (!started.compareAndSet(true, false)) return
        wifiLease?.unregisterPreemptCallback(DirectWifiLease.UPDATE)
        autoWatchJob?.cancel()
        autoWatchJob = null
        activeDownloadJob?.cancel()
        activeDownloadJob = null
        activeWifiDirectJob?.cancel()
        activeWifiDirectJob = null
        activeServerJob?.cancel()
        activeServerJob = null
        activeServer?.close()
        activeServer = null
        pendingSessions.values.forEach { it.cancel() }
        pendingSessions.clear()
        pendingMeshSegments.clear()
        scope.launch(NonCancellable + io) {
            runCatching { leasedWifi?.release() }
        }
    }

    /** Called immediately when a voice call or manual file transfer preempts [DirectWifiLease.UPDATE]. */
    private fun onWifiDirectPreempted() {
        log("p2p-update: Wi-Fi Direct preempted by higher-priority operation; releasing lease safely")
        activeWifiDirectJob?.cancel()
        activeServer?.close()
        scope.launch(NonCancellable + io) {
            runCatching { leasedWifi?.release() }
        }
    }

    private suspend fun onAutoDownloadToggled(enabled: Boolean) {
        if (!enabled) {
            activeDownloadJob?.cancel()
            activeDownloadJob = null
            activeWifiDirectJob?.cancel()
            runCatching { leasedWifi?.release() }
            val cur = _state.value
            if (cur.phase == P2pUpdatePhase.DOWNLOADING || cur.phase == P2pUpdatePhase.DISCOVERED) {
                _state.value =
                    cur.copy(
                        phase = P2pUpdatePhase.PAUSED_AUTO_OFF,
                        activeTransport = P2pUpdateTransportKind.NONE,
                    )
            }
        } else {
            // Resume any persisted or discovered eligible update without losing verified chunks.
            val cur = _state.value
            if (cur.apkSha256.isNotBlank() && cur.phase != P2pUpdatePhase.READY_TO_INSTALL) {
                ensureDownloadRunning(cur.apkSha256)
            } else {
                recoverPersistedStateOnStartup()
            }
        }
    }

    /**
     * Startup recovery: inspects persisted manifests on disk, runs exact [P2pUpdateStorage.reconcileDiskState],
     * restores READY_TO_INSTALL if already verified and staged, or WAITING_FOR_PEER / PAUSED_AUTO_OFF
     * with exact verified chunk progress.
     */
    suspend fun recoverPersistedStateOnStartup() {
        val local = localInfoProvider()
        val persisted = storage.listPersistedManifests()
        for (manifest in persisted) {
            if (manifest.versionCode <= local.versionCode) {
                // Already installed this or a newer version — clean up obsolete update directory.
                storage.deleteUpdate(manifest.apkSha256)
                continue
            }
            if (storage.isRejected(manifest.apkSha256)) {
                storage.deleteUpdate(manifest.apkSha256)
                continue
            }
            val meta = storage.loadMeta(manifest.apkSha256)
            val stagedPath = meta.stagedApkPath
            if (!stagedPath.isNullOrBlank() && File(stagedPath).exists()) {
                _state.value =
                    P2pUpdateState(
                        phase = P2pUpdatePhase.READY_TO_INSTALL,
                        targetVersionCode = manifest.versionCode,
                        targetVersionName = manifest.versionName,
                        apkSha256 = manifest.apkSha256,
                        verifiedChunks = manifest.chunkCount,
                        totalChunks = manifest.chunkCount,
                        bytesDownloaded = manifest.apkSize,
                        totalBytes = manifest.apkSize,
                        progressPercent = 100,
                        activeTransport = P2pUpdateTransportKind.NONE,
                        stagedApkPath = stagedPath,
                    )
                return
            }

            val recon = storage.reconcileDiskState(manifest)
            val pct = computePercent(recon.verifiedBytes, manifest.apkSize)
            if (recon.isComplete(manifest.chunkCount)) {
                finalizeAndVerify(manifest)
                return
            }
            _state.value =
                P2pUpdateState(
                    phase = if (autoDownloadEnabled.get()) P2pUpdatePhase.WAITING_FOR_PEER else P2pUpdatePhase.PAUSED_AUTO_OFF,
                    targetVersionCode = manifest.versionCode,
                    targetVersionName = manifest.versionName,
                    apkSha256 = manifest.apkSha256,
                    verifiedChunks = recon.verifiedIndices.size,
                    totalChunks = manifest.chunkCount,
                    bytesDownloaded = recon.verifiedBytes,
                    totalBytes = manifest.apkSize,
                    progressPercent = pct,
                    activeTransport = P2pUpdateTransportKind.NONE,
                    sourcePeerCount = sourcesByHash[manifest.apkSha256]?.size ?: 0,
                )
            return
        }
    }

    /** Called when a Mesh neighbor becomes connected. Sends lightweight version handshake once. */
    fun onPeerConnected(peerId: String) {
        if (peerId.isBlank()) return
        connectedPeers.add(peerId)
        val now = clock()
        val last = lastHelloSentAt[peerId] ?: 0L
        if (now - last < HELLO_COOLDOWN_MS) return
        lastHelloSentAt[peerId] = now
        scope.launch(io) {
            sendHelloTo(peerId)
        }
    }

    /** Called when a Mesh neighbor disconnects. Removes it from source pools; active downloads switch peers. */
    fun onPeerDisconnected(peerId: String) {
        connectedPeers.remove(peerId)
        peerHellos.remove(peerId)
        sourcesByHash.values.forEach { it.remove(peerId) }
        val cur = _state.value
        if (cur.apkSha256.isNotBlank()) {
            val remaining = sourcesByHash[cur.apkSha256]?.size ?: 0
            _state.value = cur.copy(sourcePeerCount = remaining)
        }
    }

    /** Entry point for authenticated `CTL_P2P_UPDATE` signals delivered by [InboundPipeline]. */
    fun onSignal(
        peerId: String,
        payloadJson: String,
    ) {
        val msg = P2pUpdateWireMessage.decode(payloadJson) ?: return
        scope.launch(io) {
            handleSignal(peerId, msg)
        }
    }

    /** Suspending signal handler (directly callable from JVM unit tests for deterministic execution). */
    internal suspend fun handleSignal(
        peerId: String,
        msg: P2pUpdateWireMessage,
    ) {
        when (msg.type) {
            P2pUpdateWireMessage.TYPE_HELLO -> msg.hello?.let { handleHello(peerId, it) }
            P2pUpdateWireMessage.TYPE_MANIFEST_REQ -> msg.apkSha256?.let { handleManifestReq(peerId, it) }
            P2pUpdateWireMessage.TYPE_MANIFEST_RESP -> msg.manifest?.let { handleManifestResp(peerId, it) }
            P2pUpdateWireMessage.TYPE_SESSION_REQ -> handleSessionReq(peerId, msg)
            P2pUpdateWireMessage.TYPE_SESSION_RESP -> {
                msg.sessionId?.let { id -> pendingSessions.remove(id)?.complete(msg) }
            }
            P2pUpdateWireMessage.TYPE_CHUNK_REQ -> handleMeshChunkReq(peerId, msg)
            P2pUpdateWireMessage.TYPE_CHUNK_SEG -> handleMeshChunkSeg(peerId, msg)
            else -> {}
        }
    }

    private suspend fun ensureOwnManifest(): Pair<LocalInstalledApkInfo, P2pUpdateManifest?> {
        val info = localInfoProvider()
        if (!info.sourceEligible || info.sourceApkFile == null) {
            return info to null
        }
        val existing = cachedOwnManifest
        if (existing != null && existing.versionCode == info.versionCode && cachedOwnSourceFile == info.sourceApkFile) {
            return info to existing
        }
        val built =
            runCatching {
                P2pUpdateChunkManager.buildManifestFromApk(
                    apkFile = info.sourceApkFile,
                    packageName = info.packageName,
                    versionCode = info.versionCode,
                    versionName = info.versionName,
                )
            }.getOrNull()
        cachedOwnManifest = built
        cachedOwnSourceFile = info.sourceApkFile
        return info to built
    }

    internal suspend fun buildLocalHello(): P2pUpdateHello {
        val (info, manifest) = ensureOwnManifest()
        val lanIps = lanEndpointsProvider().mapNotNull { it.hostAddress }
        val nonce = ByteArray(8).also { SecureRandom().nextBytes(it) }
        return P2pUpdateHello(
            packageName = info.packageName,
            versionCode = info.versionCode,
            versionName = info.versionName,
            apkSha256 = manifest?.apkSha256.orEmpty(),
            apkSize = manifest?.apkSize ?: 0L,
            chunkSize = manifest?.chunkSize ?: P2pUpdateConstants.DEFAULT_CHUNK_SIZE,
            chunkCount = manifest?.chunkCount ?: 0,
            manifestSha256 = manifest?.manifestSha256.orEmpty(),
            sourceEligible = manifest != null && info.sourceEligible,
            lanEndpoints = lanIps,
            canHostWifiDirect = wifiLease?.mayHost() == true && wifiLease.owner == null,
            nonceHex = P2pUpdateConstants.bytesToHex(nonce),
        )
    }

    private suspend fun sendHelloTo(peerId: String) {
        val hello = buildLocalHello()
        val wire = P2pUpdateWireMessage.encode(P2pUpdateWireMessage(type = P2pUpdateWireMessage.TYPE_HELLO, hello = hello))
        signals.sendP2pUpdateSignal(peerId, wire)
    }

    private suspend fun handleHello(
        peerId: String,
        hello: P2pUpdateHello,
    ) {
        val local = localInfoProvider()
        // Reply with our own hello if we haven't greeted this peer recently (so older peers discover us).
        val now = clock()
        if (now - (lastHelloSentAt[peerId] ?: 0L) >= HELLO_COOLDOWN_MS) {
            lastHelloSentAt[peerId] = now
            sendHelloTo(peerId)
        }

        // Strict eligibility gate: package name, structural validity, and numeric longVersionCode comparison.
        if (!hello.isStructurallyValid(local.packageName)) return
        if (hello.versionCode <= local.versionCode) return

        val hash = P2pUpdateConstants.normalizeHex(hello.apkSha256)
        if (storage.isRejected(hash)) {
            log("p2p-update: ignoring previously rejected APK hash ${hash.take(12)}")
            return
        }

        // Register this peer as a source for this content-addressed APK.
        peerHellos[peerId] = hello
        sourcesByHash.computeIfAbsent(hash) { ConcurrentHashMap.newKeySet() }.add(peerId)
        val sourceCount = sourcesByHash[hash]?.size ?: 1

        // NOTIFICATION #1 (Discovery): fires FIRST, BEFORE any manifest or chunk bytes are transferred,
        // deduplicated across reconnects and app restarts via persisted meta.discoveryNotified.
        val meta = storage.loadMeta(hash)
        val autoOn = autoDownloadEnabled.get()
        if (!meta.discoveryNotified) {
            storage.updateMeta(hash) { it.copy(discoveryNotified = true, lastUpdatedMs = clock()) }
            notifier.notifyUpdateDiscovered(hello.versionName, autoOn)
        }

        // Update state without overwriting an already READY_TO_INSTALL state of equal/newer version.
        val cur = _state.value
        if (cur.phase == P2pUpdatePhase.READY_TO_INSTALL && cur.targetVersionCode >= hello.versionCode) {
            return
        }
        if (cur.apkSha256 != hash) {
            val existingManifest = storage.loadManifest(hash)
            val recon = existingManifest?.let { storage.reconcileDiskState(it) }
            _state.value =
                P2pUpdateState(
                    phase = if (autoOn) P2pUpdatePhase.DISCOVERED else P2pUpdatePhase.PAUSED_AUTO_OFF,
                    targetVersionCode = hello.versionCode,
                    targetVersionName = hello.versionName,
                    apkSha256 = hash,
                    verifiedChunks = recon?.verifiedIndices?.size ?: 0,
                    totalChunks = hello.chunkCount,
                    bytesDownloaded = recon?.verifiedBytes ?: 0L,
                    totalBytes = hello.apkSize,
                    progressPercent = computePercent(recon?.verifiedBytes ?: 0L, hello.apkSize),
                    activeTransport = P2pUpdateTransportKind.NONE,
                    sourcePeerCount = sourceCount,
                )
        } else {
            _state.value = cur.copy(sourcePeerCount = sourceCount)
        }

        // Respect Auto-download toggle: if OFF, never request manifest or chunks automatically.
        if (!autoOn) return

        // Request manifest if we don't have it yet; otherwise start/resume chunk transfer immediately.
        val manifest = storage.loadManifest(hash)
        if (manifest == null) {
            val req = P2pUpdateWireMessage.encode(P2pUpdateWireMessage(type = P2pUpdateWireMessage.TYPE_MANIFEST_REQ, apkSha256 = hash))
            signals.sendP2pUpdateSignal(peerId, req)
        } else {
            ensureDownloadRunning(hash)
        }
    }

    private suspend fun handleManifestReq(
        peerId: String,
        requestedHash: String,
    ) {
        val (_, ownManifest) = ensureOwnManifest()
        if (ownManifest == null) return
        if (!P2pUpdateConstants.normalizeHex(ownManifest.apkSha256).equals(P2pUpdateConstants.normalizeHex(requestedHash), ignoreCase = true)) {
            return
        }
        val resp =
            P2pUpdateWireMessage.encode(
                P2pUpdateWireMessage(
                    type = P2pUpdateWireMessage.TYPE_MANIFEST_RESP,
                    apkSha256 = ownManifest.apkSha256,
                    manifest = ownManifest,
                ),
            )
        signals.sendP2pUpdateSignal(peerId, resp)
    }

    private suspend fun handleManifestResp(
        peerId: String,
        manifest: P2pUpdateManifest,
    ) {
        val local = localInfoProvider()
        if (manifest.validate(local.packageName) != null) return
        if (manifest.versionCode <= local.versionCode) return
        val hash = P2pUpdateConstants.normalizeHex(manifest.apkSha256)
        if (storage.isRejected(hash)) return

        // Verify manifest matches the advertised hello hash if present.
        val peerHello = peerHellos[peerId]
        if (peerHello != null &&
            !P2pUpdateConstants.normalizeHex(peerHello.manifestSha256).equals(P2pUpdateConstants.normalizeHex(manifest.manifestSha256), ignoreCase = true)
        ) {
            return
        }

        storage.saveManifest(manifest)
        sourcesByHash.computeIfAbsent(hash) { ConcurrentHashMap.newKeySet() }.add(peerId)
        storage.pruneExcessUpdates(protectedHashes = setOf(hash))

        if (autoDownloadEnabled.get()) {
            ensureDownloadRunning(hash)
        }
    }

    /**
     * Sender-side session setup: starts either Tier 1 (SoftAP/LAN TCP) or Tier 2 (Wi-Fi Direct TCP)
     * server if eligible, never preempting voice calls or manual file transfers.
     */
    private suspend fun handleSessionReq(
        peerId: String,
        req: P2pUpdateWireMessage,
    ) {
        val sessionId = req.sessionId ?: return
        val (info, ownManifest) = ensureOwnManifest()
        val apkFile = info.sourceApkFile
        if (ownManifest == null || apkFile == null) return
        val reqHash = req.apkSha256?.let(P2pUpdateConstants::normalizeHex) ?: return
        if (reqHash != P2pUpdateConstants.normalizeHex(ownManifest.apkSha256)) return

        val sessionKey = P2pUpdateTcpTransport.generateSessionKey()
        val sessionKeyHex = P2pUpdateConstants.bytesToHex(sessionKey)

        // Tier 1: Prefer active SoftAP / Shared Local LAN TCP (zero radio disruption!).
        val lanAddrs = lanEndpointsProvider()
        val allowLan = req.transport == null || req.transport == P2pUpdateTransportKind.SOFTAP_LAN
        if (lanAddrs.isNotEmpty() && allowLan) {
            val server = runCatching { P2pUpdateTcpTransport.bindServer(lanAddrs) }.getOrNull()
            if (server != null) {
                activeServer?.close()
                activeServer = server
                activeServerJob?.cancel()
                activeServerJob =
                    scope.launch(io) {
                        try {
                            server.serveOneSession(sessionId, sessionKey, apkFile, ownManifest, io)
                        } finally {
                            server.close()
                        }
                    }
                val resp =
                    P2pUpdateWireMessage.encode(
                        P2pUpdateWireMessage(
                            type = P2pUpdateWireMessage.TYPE_SESSION_RESP,
                            sessionId = sessionId,
                            apkSha256 = ownManifest.apkSha256,
                            transport = P2pUpdateTransportKind.SOFTAP_LAN,
                            sessionKeyHex = sessionKeyHex,
                            lanEndpoints = lanAddrs.mapNotNull { it.hostAddress },
                            tcpPort = server.port,
                        ),
                    )
                signals.sendP2pUpdateSignal(peerId, resp)
                return
            }
        }

        // Tier 2: Wi-Fi Direct via DirectWifiLease.UPDATE (lowest priority — only if completely free).
        val lease = wifiLease
        val wifi = leasedWifi
        val allowWifiDirect = req.transport != P2pUpdateTransportKind.MESH_BLUETOOTH
        if (allowWifiDirect && lease != null && wifi != null && lease.owner == null && lease.mayHost() && wifi.hostRefusal() == null) {
            val creds = GroupCredentials.random()
            activeWifiDirectJob?.cancel()
            activeWifiDirectJob =
                scope.launch(io) {
                    var server: P2pUpdateTcpTransport.BoundChunkServer? = null
                    try {
                        val hosted = wifi.host(creds, WIFI_DIRECT_HOST_TIMEOUT_MS)
                        val addrs = hosted.addresses.map { it.address }
                        server = P2pUpdateTcpTransport.bindServer(addrs)
                        activeServer = server
                        val resp =
                            P2pUpdateWireMessage.encode(
                                P2pUpdateWireMessage(
                                    type = P2pUpdateWireMessage.TYPE_SESSION_RESP,
                                    sessionId = sessionId,
                                    apkSha256 = ownManifest.apkSha256,
                                    transport = P2pUpdateTransportKind.WIFI_DIRECT,
                                    sessionKeyHex = sessionKeyHex,
                                    tcpPort = server.port,
                                    wifiDirectSsid = creds.ssid,
                                    wifiDirectPassphrase = creds.passphrase,
                                ),
                            )
                        signals.sendP2pUpdateSignal(peerId, resp)
                        server.serveOneSession(sessionId, sessionKey, apkFile, ownManifest, io)
                    } catch (_: CancellationException) {
                        // Preempted by voice call or stopped cleanly.
                    } catch (e: Exception) {
                        log("p2p-update: Wi-Fi Direct host ended: ${e.message}")
                    } finally {
                        withContext(NonCancellable) {
                            server?.close()
                            runCatching { wifi.release() }
                        }
                    }
                }
            return
        }

        // Tier 3: Fall back cleanly to Mesh/Bluetooth chunk delivery.
        val fallbackResp =
            P2pUpdateWireMessage.encode(
                P2pUpdateWireMessage(
                    type = P2pUpdateWireMessage.TYPE_SESSION_RESP,
                    sessionId = sessionId,
                    apkSha256 = ownManifest.apkSha256,
                    transport = P2pUpdateTransportKind.MESH_BLUETOOTH,
                ),
            )
        signals.sendP2pUpdateSignal(peerId, fallbackResp)
    }

    /** Sender-side Tier 3 Mesh/Bluetooth chunk server (bounded segments, paced so chat keeps priority). */
    private suspend fun handleMeshChunkReq(
        peerId: String,
        req: P2pUpdateWireMessage,
    ) {
        val (info, ownManifest) = ensureOwnManifest()
        val apkFile = info.sourceApkFile
        if (ownManifest == null || apkFile == null) return
        val reqHash = req.apkSha256?.let(P2pUpdateConstants::normalizeHex) ?: return
        if (reqHash != P2pUpdateConstants.normalizeHex(ownManifest.apkSha256)) return

        for (idx in req.chunkIndices.take(MAX_MESH_CHUNKS_PER_BATCH)) {
            if (!scope.isActive) break
            val bytes = P2pUpdateChunkManager.readChunk(apkFile, ownManifest, idx) ?: continue
            val segSize = P2pUpdateConstants.MESH_FALLBACK_SEGMENT_BYTES
            val segCount = (bytes.size + segSize - 1) / segSize
            for (seg in 0 until segCount) {
                val start = seg * segSize
                val end = minOf(bytes.size, start + segSize)
                val slice = bytes.copyOfRange(start, end)
                val b64 = Base64.getEncoder().encodeToString(slice)
                val msg =
                    P2pUpdateWireMessage.encode(
                        P2pUpdateWireMessage(
                            type = P2pUpdateWireMessage.TYPE_CHUNK_SEG,
                            apkSha256 = ownManifest.apkSha256,
                            chunkIndex = idx,
                            segmentIndex = seg,
                            segmentCount = segCount,
                            dataBase64 = b64,
                        ),
                    )
                if (!signals.sendP2pUpdateSignal(peerId, msg)) return
                delay(MESH_SEGMENT_PACE_MS)
            }
        }
    }

    /** Receiver-side Tier 3 Mesh/Bluetooth segment reassembler -> verified chunk write. */
    private suspend fun handleMeshChunkSeg(
        peerId: String,
        msg: P2pUpdateWireMessage,
    ) {
        val hash = msg.apkSha256?.let(P2pUpdateConstants::normalizeHex) ?: return
        if (msg.chunkIndex < 0 || msg.segmentCount <= 0 || msg.segmentIndex !in 0 until msg.segmentCount) return
        val b64 = msg.dataBase64 ?: return
        val raw = runCatching { Base64.getDecoder().decode(b64) }.getOrNull() ?: return
        val manifest = storage.loadManifest(hash) ?: return
        if (msg.chunkIndex >= manifest.chunkCount) return

        val key = "$hash:${msg.chunkIndex}"
        val slots = pendingMeshSegments.computeIfAbsent(key) { arrayOfNulls(msg.segmentCount) }
        if (slots.size != msg.segmentCount) return
        slots[msg.segmentIndex] = raw

        if (slots.all { it != null }) {
            pendingMeshSegments.remove(key)
            val baos = ByteArrayOutputStream(manifest.expectedChunkLength(msg.chunkIndex))
            for (part in slots) baos.write(part!!)
            val assembledChunk = baos.toByteArray()
            if (storage.writeVerifiedChunk(manifest, msg.chunkIndex, assembledChunk)) {
                val recon = storage.reconcileDiskState(manifest)
                updateDownloadProgress(manifest, recon, P2pUpdateTransportKind.MESH_BLUETOOTH)
                meshChunkVerifiedEvents.tryEmit(hash to msg.chunkIndex)
                if (recon.isComplete(manifest.chunkCount) && activeDownloadJob?.isActive != true) {
                    finalizeAndVerify(manifest)
                }
            }
        }
    }

    private suspend fun ensureDownloadRunning(apkSha256: String) {
        val hash = P2pUpdateConstants.normalizeHex(apkSha256)
        engineLock.withLock {
            if (!autoDownloadEnabled.get()) return
            if (activeDownloadHash == hash && activeDownloadJob?.isActive == true) return
            activeDownloadHash = hash
            activeDownloadJob =
                scope.launch(io) {
                    runDownloadLoop(hash)
                }
        }
    }

    /**
     * Core resumable, peer-switching, multi-transport download loop.
     * Reconciles disk state before every session and across every peer switch so ONLY missing
     * or corrupted chunks are ever requested.
     */
    private suspend fun runDownloadLoop(apkSha256: String) {
        val manifest = storage.loadManifest(apkSha256) ?: return
        var consecutiveEmptyRounds = 0
        while (scope.isActive && autoDownloadEnabled.get()) {
            val recon = storage.reconcileDiskState(manifest)
            if (recon.isComplete(manifest.chunkCount)) {
                finalizeAndVerify(manifest)
                return
            }

            val candidatePeers = sourcesByHash[apkSha256]?.toList().orEmpty()
            if (candidatePeers.isEmpty()) {
                _state.value =
                    _state.value.copy(
                        phase = P2pUpdatePhase.WAITING_FOR_PEER,
                        verifiedChunks = recon.verifiedIndices.size,
                        totalChunks = manifest.chunkCount,
                        bytesDownloaded = recon.verifiedBytes,
                        totalBytes = manifest.apkSize,
                        progressPercent = computePercent(recon.verifiedBytes, manifest.apkSize),
                        activeTransport = P2pUpdateTransportKind.NONE,
                        sourcePeerCount = 0,
                    )
                return
            }

            var madeProgress = false
            for (peerId in candidatePeers) {
                if (!scope.isActive || !autoDownloadEnabled.get()) return
                val freshRecon = storage.reconcileDiskState(manifest)
                if (freshRecon.isComplete(manifest.chunkCount)) {
                    finalizeAndVerify(manifest)
                    return
                }
                val transferred = transferMissingFromPeer(peerId, manifest, freshRecon.missingIndices)
                if (transferred > 0) {
                    madeProgress = true
                }
            }

            if (madeProgress) {
                consecutiveEmptyRounds = 0
            } else {
                consecutiveEmptyRounds++
                if (consecutiveEmptyRounds >= MAX_EMPTY_RETRY_ROUNDS) {
                    val latestRecon = storage.reconcileDiskState(manifest)
                    _state.value =
                        _state.value.copy(
                            phase = P2pUpdatePhase.WAITING_FOR_PEER,
                            verifiedChunks = latestRecon.verifiedIndices.size,
                            totalChunks = manifest.chunkCount,
                            bytesDownloaded = latestRecon.verifiedBytes,
                            totalBytes = manifest.apkSize,
                            progressPercent = computePercent(latestRecon.verifiedBytes, manifest.apkSize),
                            activeTransport = P2pUpdateTransportKind.NONE,
                            sourcePeerCount = sourcesByHash[apkSha256]?.size ?: 0,
                        )
                    return
                }
                delay(RETRY_BACKOFF_MS)
            }
        }
    }

    private suspend fun negotiateSession(
        peerId: String,
        apkSha256: String,
        preferredTransport: P2pUpdateTransportKind?,
    ): Pair<String, P2pUpdateWireMessage>? {
        val sessionId = P2pUpdateTcpTransport.generateSessionId()
        val deferred = kotlinx.coroutines.CompletableDeferred<P2pUpdateWireMessage>()
        pendingSessions[sessionId] = deferred

        val localLanIps = lanEndpointsProvider().mapNotNull { it.hostAddress }
        val req =
            P2pUpdateWireMessage.encode(
                P2pUpdateWireMessage(
                    type = P2pUpdateWireMessage.TYPE_SESSION_REQ,
                    sessionId = sessionId,
                    apkSha256 = apkSha256,
                    transport = preferredTransport,
                    lanEndpoints = localLanIps,
                ),
            )
        if (!signals.sendP2pUpdateSignal(peerId, req)) {
            pendingSessions.remove(sessionId)
            return null
        }

        val resp = withTimeoutOrNull(SESSION_NEGOTIATE_TIMEOUT_MS) { deferred.await() }
        pendingSessions.remove(sessionId)
        return if (resp != null) sessionId to resp else null
    }

    private suspend fun transferMissingFromPeer(
        peerId: String,
        manifest: P2pUpdateManifest,
        missingIndices: List<Int>,
    ): Int {
        if (missingIndices.isEmpty()) return 0

        // Step 1: Always probe the fastest available path first (Tier 1 SoftAP/LAN TCP).
        // Because runDownloadLoop re-enters this method after every Bluetooth batch, joining the
        // same Wi-Fi network or enabling a Hotspot mid-transfer automatically upgrades to TCP!
        val initial = negotiateSession(peerId, manifest.apkSha256, preferredTransport = null) ?: return 0
        val (sessionId, resp) = initial

        if (resp.transport == P2pUpdateTransportKind.SOFTAP_LAN) {
            val keyHex = resp.sessionKeyHex
            val key = keyHex?.let { runCatching { P2pUpdateConstants.hexToBytes(it) }.getOrNull() }
            if (key != null && resp.lanEndpoints.isNotEmpty() && resp.tcpPort > 0) {
                updateDownloadProgress(manifest, storage.reconcileDiskState(manifest), P2pUpdateTransportKind.SOFTAP_LAN)
                val written =
                    P2pUpdateTcpTransport.fetchMissingChunks(
                        endpoints = resp.lanEndpoints,
                        port = resp.tcpPort,
                        sessionId = sessionId,
                        sessionKey = key,
                        manifest = manifest,
                        missingIndices = missingIndices,
                        storage = storage,
                        onChunkVerified = { _, _ ->
                            updateDownloadProgress(manifest, storage.reconcileDiskState(manifest), P2pUpdateTransportKind.SOFTAP_LAN)
                        },
                        io = io,
                    )
                if (written > 0) return written
                log("p2p-update: LAN/Hotspot TCP unreachable from peer $peerId; falling back cleanly")
            }

            // Step 2: LAN/Hotspot was unreachable (different networks) -> try Tier 2 Wi-Fi Direct if free.
            val peerHello = peerHellos[peerId]
            if (peerHello?.canHostWifiDirect == true && leasedWifi != null && wifiLease?.owner == null) {
                val wfdSession = negotiateSession(peerId, manifest.apkSha256, preferredTransport = P2pUpdateTransportKind.WIFI_DIRECT)
                if (wfdSession != null && wfdSession.second.transport == P2pUpdateTransportKind.WIFI_DIRECT) {
                    val wfdWritten = fetchOverWifiDirect(wfdSession.first, wfdSession.second, manifest, missingIndices)
                    if (wfdWritten > 0) return wfdWritten
                }
            }

            // Step 3: Guaranteed Tier 3 Bluetooth Mesh fallback (never stall at 0%).
            return fetchBatchOverMeshBluetooth(peerId, manifest, missingIndices)
        }

        if (resp.transport == P2pUpdateTransportKind.WIFI_DIRECT) {
            val wfdWritten = fetchOverWifiDirect(sessionId, resp, manifest, missingIndices)
            if (wfdWritten > 0) return wfdWritten
            return fetchBatchOverMeshBluetooth(peerId, manifest, missingIndices)
        }

        if (resp.transport == P2pUpdateTransportKind.MESH_BLUETOOTH || resp.transport == null) {
            return fetchBatchOverMeshBluetooth(peerId, manifest, missingIndices)
        }

        return 0
    }

    private suspend fun fetchOverWifiDirect(
        sessionId: String,
        resp: P2pUpdateWireMessage,
        manifest: P2pUpdateManifest,
        missingIndices: List<Int>,
    ): Int {
        val ssid = resp.wifiDirectSsid ?: return 0
        val pass = resp.wifiDirectPassphrase ?: return 0
        val keyHex = resp.sessionKeyHex ?: return 0
        val key = runCatching { P2pUpdateConstants.hexToBytes(keyHex) }.getOrNull() ?: return 0
        val wifi = leasedWifi ?: return 0
        if (wifiLease?.owner != null) return 0
        return try {
            val joined = wifi.join(GroupCredentials(ssid, pass), WIFI_DIRECT_JOIN_TIMEOUT_MS)
            val hostIp = joined.ownerAddress.hostAddress ?: return 0
            updateDownloadProgress(manifest, storage.reconcileDiskState(manifest), P2pUpdateTransportKind.WIFI_DIRECT)
            P2pUpdateTcpTransport.fetchMissingChunks(
                endpoints = listOf(hostIp),
                port = resp.tcpPort,
                sessionId = sessionId,
                sessionKey = key,
                manifest = manifest,
                missingIndices = missingIndices,
                storage = storage,
                onChunkVerified = { _, _ ->
                    updateDownloadProgress(manifest, storage.reconcileDiskState(manifest), P2pUpdateTransportKind.WIFI_DIRECT)
                },
                io = io,
            )
        } catch (_: Exception) {
            0
        } finally {
            withContext(NonCancellable) { runCatching { wifi.release() } }
        }
    }

    /**
     * Requests a bounded batch of chunks over Bluetooth Mesh and awaits real verified chunk
     * arrivals (with per-chunk timeout) before returning the exact number of newly verified chunks.
     * Returning after each small batch lets [runDownloadLoop] automatically re-check for a faster
     * Wi-Fi / Hotspot LAN connection and upgrade seamlessly mid-transfer.
     */
    private suspend fun fetchBatchOverMeshBluetooth(
        peerId: String,
        manifest: P2pUpdateManifest,
        missingIndices: List<Int>,
    ): Int {
        val batch = missingIndices.take(MAX_MESH_CHUNKS_PER_BATCH)
        if (batch.isEmpty()) return 0
        val hash = P2pUpdateConstants.normalizeHex(manifest.apkSha256)
        val beforeCount = storage.reconcileDiskState(manifest).verifiedIndices.size
        updateDownloadProgress(manifest, storage.reconcileDiskState(manifest), P2pUpdateTransportKind.MESH_BLUETOOTH)

        val pendingSet = batch.toMutableSet()
        val chunkReq =
            P2pUpdateWireMessage.encode(
                P2pUpdateWireMessage(
                    type = P2pUpdateWireMessage.TYPE_CHUNK_REQ,
                    apkSha256 = manifest.apkSha256,
                    chunkIndices = batch,
                ),
            )
        if (!signals.sendP2pUpdateSignal(peerId, chunkReq)) return 0

        // Wait up to MESH_CHUNK_WAIT_TIMEOUT_MS per chunk in the batch so slow Bluetooth links
        // keep making steady progress without timing out prematurely or hanging forever.
        // Re-check disk state before every await so chunks that arrived synchronously or before
        // subscription are never missed.
        while (pendingSet.isNotEmpty() && scope.isActive && autoDownloadEnabled.get()) {
            val alreadyOnDisk = storage.reconcileDiskState(manifest).verifiedIndices
            pendingSet.removeAll(alreadyOnDisk)
            if (pendingSet.isEmpty()) break
            val arrived =
                withTimeoutOrNull(MESH_CHUNK_WAIT_TIMEOUT_MS) {
                    meshChunkVerifiedEvents.first { (evHash, evIdx) -> evHash == hash && evIdx in pendingSet }
                } ?: break
            pendingSet.remove(arrived.second)
        }

        val afterCount = storage.reconcileDiskState(manifest).verifiedIndices.size
        return (afterCount - beforeCount).coerceAtLeast(0)
    }

    private fun updateDownloadProgress(
        manifest: P2pUpdateManifest,
        recon: ReconciliationResult,
        transport: P2pUpdateTransportKind,
    ) {
        _state.value =
            P2pUpdateState(
                phase = P2pUpdatePhase.DOWNLOADING,
                targetVersionCode = manifest.versionCode,
                targetVersionName = manifest.versionName,
                apkSha256 = manifest.apkSha256,
                verifiedChunks = recon.verifiedIndices.size,
                totalChunks = manifest.chunkCount,
                bytesDownloaded = recon.verifiedBytes,
                totalBytes = manifest.apkSize,
                progressPercent = computePercent(recon.verifiedBytes, manifest.apkSize),
                activeTransport = transport,
                sourcePeerCount = sourcesByHash[manifest.apkSha256]?.size ?: 0,
            )
    }

    /**
     * Mandatory assembly + APK Signature Scheme v2+ verification gate.
     * Fires Notification #2 ONLY on [AssemblyOutcome.Ready].
     */
    internal suspend fun finalizeAndVerify(manifest: P2pUpdateManifest): AssemblyOutcome =
        finalizeLock.withLock {
            val cached = lastReadyOutcome
            if (cached != null && cached.first == manifest.apkSha256 && cached.second.stagedApkFile.isFile) {
                return@withLock cached.second
            }
            finalizeAndVerifyLocked(manifest).also { out ->
                if (out is AssemblyOutcome.Ready) {
                    lastReadyOutcome = manifest.apkSha256 to out
                }
            }
        }

    private suspend fun finalizeAndVerifyLocked(manifest: P2pUpdateManifest): AssemblyOutcome {
        val local = localInfoProvider()
        _state.value =
            _state.value.copy(
                phase = P2pUpdatePhase.VERIFYING,
                progressPercent = 100,
                activeTransport = P2pUpdateTransportKind.NONE,
            )
        val stagingFile = stagingFileProvider(manifest.versionName)
        val outcome =
            P2pUpdateChunkManager.assembleAndVerify(
                manifest = manifest,
                storage = storage,
                verifier = verifier,
                installedVersionCode = local.versionCode,
                finalStagingFile = stagingFile,
                expectedPackageName = local.packageName,
            )

        when (outcome) {
            is AssemblyOutcome.Ready -> {
                val meta = storage.loadMeta(manifest.apkSha256)
                storage.updateMeta(manifest.apkSha256) {
                    it.copy(
                        readyNotified = true,
                        stagedApkPath = outcome.stagedApkFile.absolutePath,
                        lastUpdatedMs = clock(),
                    )
                }
                _state.value =
                    P2pUpdateState(
                        phase = P2pUpdatePhase.READY_TO_INSTALL,
                        targetVersionCode = manifest.versionCode,
                        targetVersionName = manifest.versionName,
                        apkSha256 = manifest.apkSha256,
                        verifiedChunks = manifest.chunkCount,
                        totalChunks = manifest.chunkCount,
                        bytesDownloaded = manifest.apkSize,
                        totalBytes = manifest.apkSize,
                        progressPercent = 100,
                        activeTransport = P2pUpdateTransportKind.NONE,
                        stagedApkPath = outcome.stagedApkFile.absolutePath,
                    )
                if (!meta.readyNotified) {
                    notifier.notifyUpdateReady(manifest.versionName, outcome.stagedApkFile)
                }
            }

            is AssemblyOutcome.SecurityRejected -> {
                log("p2p-update: security gate rejected update (${outcome.reason})")
                notifier.cancelDiscovery()
                _state.value =
                    P2pUpdateState(
                        phase = P2pUpdatePhase.FAILED,
                        targetVersionCode = manifest.versionCode,
                        targetVersionName = manifest.versionName,
                        apkSha256 = manifest.apkSha256,
                        errorCode = outcome.reason,
                    )
            }

            is AssemblyOutcome.Incomplete -> {
                _state.value =
                    _state.value.copy(
                        phase = P2pUpdatePhase.WAITING_FOR_PEER,
                        verifiedChunks = outcome.reconciliation.verifiedIndices.size,
                        bytesDownloaded = outcome.reconciliation.verifiedBytes,
                        progressPercent = computePercent(outcome.reconciliation.verifiedBytes, manifest.apkSize),
                    )
            }

            is AssemblyOutcome.Failed -> {
                _state.value = _state.value.copy(phase = P2pUpdatePhase.FAILED, errorCode = outcome.reason)
            }
        }
        return outcome
    }

    companion object {
        private const val HELLO_COOLDOWN_MS = 30_000L
        private const val SESSION_NEGOTIATE_TIMEOUT_MS = 10_000L
        private const val WIFI_DIRECT_HOST_TIMEOUT_MS = 15_000L
        private const val WIFI_DIRECT_JOIN_TIMEOUT_MS = 12_000L
        private const val MESH_SEGMENT_PACE_MS = 20L
        private const val MAX_MESH_CHUNKS_PER_BATCH = 4
        private const val MESH_CHUNK_WAIT_TIMEOUT_MS = 12_000L
        private const val MAX_EMPTY_RETRY_ROUNDS = 3
        private const val RETRY_BACKOFF_MS = 5_000L

        internal fun computePercent(
            bytesDone: Long,
            totalBytes: Long,
        ): Int {
            if (totalBytes <= 0L) return 0
            return ((bytesDone * 100L) / totalBytes).toInt().coerceIn(0, 100)
        }

        fun discoverLocalLanAddresses(): List<InetAddress> =
            LanInterfaceDiscovery
                .discoverExtraLanInterfaces(
                    snapshots = LanInterfaceDiscovery.readSystemSnapshots(),
                    existingInterfaceNames = emptySet(),
                    existingIpv4Keys = emptySet(),
                ).flatMap { cand ->
                    cand.ipv4Addresses.mapNotNull { bytes ->
                        runCatching { InetAddress.getByAddress(bytes) }.getOrNull()
                    }
                }
    }
}
