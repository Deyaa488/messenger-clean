package app.getknit.knit.call

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiManager
import android.net.wifi.WifiNetworkSpecifier
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import app.getknit.knit.ui.call.LanInterfaceDiscovery
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.resume

/** Sends one sealed `CTL_CALL_HOTSPOT` DM to [peerId] over Bluetooth Mesh (never stored in chat). */
fun interface CallHotspotSignals {
    suspend fun sendCallHotspotSignal(
        peerId: String,
        payloadJson: String,
    ): Boolean
}

data class HotspotCredentials(
    val ssid: String,
    val passphrase: String,
)

/** Platform seam so [CallHotspotCoordinator] is 100% deterministic in JVM unit tests. */
interface CallHotspotPlatform {
    suspend fun startLocalOnlyHotspot(): Result<HotspotCredentials>

    suspend fun joinHotspot(credentials: HotspotCredentials): Boolean

    fun stopHotspot()

    fun leaveHotspot()

    fun hasActiveLocalLan(): Boolean
}

enum class CallHotspotPhase {
    Idle,
    StartingHotspot,
    HostingWaitingAck,
    HostingPeerReady,
    JoiningPeerHotspot,
    JoinedPeerHotspot,
    Failed,
}

data class CallHotspotUiState(
    val phase: CallHotspotPhase = CallHotspotPhase.Idle,
    val activeCallId: String? = null,
    val peerId: String? = null,
    val ssid: String? = null,
    val isHost: Boolean = false,
    val hasLocalLan: Boolean = false,
    val errorCode: String? = null,
)

@Serializable
internal data class CallHotspotWireMessage(
    val type: String,
    val callId: String,
    val ssid: String? = null,
    val passphrase: String? = null,
    val seq: Int = 0,
) {
    companion object {
        const val TYPE_OFFER = "OFFER"
        const val TYPE_ACK = "ACK"
        const val TYPE_JOINED = "JOINED"
        const val TYPE_STOP = "STOP"

        private val wireJson =
            Json {
                ignoreUnknownKeys = true
                encodeDefaults = false
            }

        fun encode(msg: CallHotspotWireMessage): String = wireJson.encodeToString(serializer(), msg)

        fun decode(raw: String): CallHotspotWireMessage? =
            runCatching { wireJson.decodeFromString(serializer(), raw) }.getOrNull()
    }
}

/**
 * Coordinates one-tap offline Local-Only Hotspot creation + reliable 1-second Bluetooth credential
 * delivery (with ACK) + automatic peer join for offline voice calls.
 *
 * Works identically before the callee answers (ringing) or after the callee answers (mid-call),
 * and regardless of whether the caller or callee hosts the hotspot.
 */
class CallHotspotCoordinator(
    private val signals: CallHotspotSignals,
    private val platform: CallHotspotPlatform,
    private val scope: CoroutineScope,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val retryIntervalMs: Long = DEFAULT_RETRY_INTERVAL_MS,
    private val maxOfferRetries: Int = DEFAULT_MAX_OFFER_RETRIES,
    private val onHotspotNegotiating: (callId: String) -> Unit = {},
    private val onLocalNetworkReady: (callId: String) -> Unit = {},
    private val log: (String) -> Unit = {},
) {
    private data class PendingOffer(
        val callId: String,
        val peerId: String,
        val credentials: HotspotCredentials,
    )

    private val _state = MutableStateFlow(CallHotspotUiState(hasLocalLan = platform.hasActiveLocalLan()))
    val state: StateFlow<CallHotspotUiState> = _state.asStateFlow()

    private val seqCounter = AtomicInteger(0)
    private val joinedOffers = ConcurrentHashMap.newKeySet<String>()

    @Volatile private var pendingOffer: PendingOffer? = null
    @Volatile private var offerRetryJob: Job? = null
    @Volatile private var joinJob: Job? = null
    @Volatile private var hostJob: Job? = null

    fun refreshLocalLanStatus() {
        val hasLan = platform.hasActiveLocalLan()
        val cur = _state.value
        if (cur.hasLocalLan != hasLan) {
            _state.value = cur.copy(hasLocalLan = hasLan)
        }
    }

    /**
     * Starts a local-only Wi-Fi hotspot (no internet required) and repeatedly sends its encrypted
     * `(SSID, passphrase)` over Bluetooth Mesh every [retryIntervalMs] until the peer ACKs.
     */
    fun startHosting(
        callId: String,
        peerId: String,
    ) {
        if (callId.isBlank() || peerId.isBlank()) return
        runCatching { onHotspotNegotiating(callId) }
        hostJob?.cancel()
        offerRetryJob?.cancel()
        hostJob =
            scope.launch(io) {
                _state.value =
                    CallHotspotUiState(
                        phase = CallHotspotPhase.StartingHotspot,
                        activeCallId = callId,
                        peerId = peerId,
                        isHost = true,
                        hasLocalLan = platform.hasActiveLocalLan(),
                    )

                val result = platform.startLocalOnlyHotspot()
                val creds = result.getOrNull()
                if (creds == null) {
                    val err = result.exceptionOrNull()?.message ?: "hotspot_start_failed"
                    log("call-hotspot: startLocalOnlyHotspot failed ($err)")
                    _state.value =
                        CallHotspotUiState(
                            phase = CallHotspotPhase.Failed,
                            activeCallId = callId,
                            peerId = peerId,
                            isHost = true,
                            hasLocalLan = platform.hasActiveLocalLan(),
                            errorCode = err,
                        )
                    return@launch
                }

                _state.value =
                    CallHotspotUiState(
                        phase = CallHotspotPhase.HostingWaitingAck,
                        activeCallId = callId,
                        peerId = peerId,
                        ssid = creds.ssid,
                        isHost = true,
                        hasLocalLan = true,
                    )

                // Reliably send credentials immediately (t = 0) and every 1s until peer ACKs or call ends.
                offerRetryJob =
                    scope.launch(io) {
                        for (attempt in 1..maxOfferRetries) {
                            if (!isActive) break
                            val cur = _state.value
                            if (cur.activeCallId != callId || cur.phase != CallHotspotPhase.HostingWaitingAck) break
                            val seq = seqCounter.incrementAndGet()
                            val wire =
                                CallHotspotWireMessage.encode(
                                    CallHotspotWireMessage(
                                        type = CallHotspotWireMessage.TYPE_OFFER,
                                        callId = callId,
                                        ssid = creds.ssid,
                                        passphrase = creds.passphrase,
                                        seq = seq,
                                    ),
                                )
                            runCatching { signals.sendCallHotspotSignal(peerId, wire) }
                            delay(retryIntervalMs)
                        }
                    }
            }
    }

    /** Entry point for sealed `CTL_CALL_HOTSPOT` signals delivered by [InboundPipeline]. */
    fun onSignal(
        peerId: String,
        payloadJson: String,
    ) {
        val msg = CallHotspotWireMessage.decode(payloadJson) ?: return
        scope.launch(io) {
            handleSignal(peerId, msg)
        }
    }

    internal suspend fun handleSignal(
        peerId: String,
        msg: CallHotspotWireMessage,
    ) {
        when (msg.type) {
            CallHotspotWireMessage.TYPE_OFFER -> {
                val ssid = msg.ssid?.takeIf { it.isNotBlank() } ?: return
                val pass = msg.passphrase?.takeIf { it.isNotBlank() } ?: return
                // Always ACK immediately so the host stops its 1s retry loop right away.
                val ackWire =
                    CallHotspotWireMessage.encode(
                        CallHotspotWireMessage(
                            type = CallHotspotWireMessage.TYPE_ACK,
                            callId = msg.callId,
                            seq = msg.seq,
                        ),
                    )
                runCatching { signals.sendCallHotspotSignal(peerId, ackWire) }

                val creds = HotspotCredentials(ssid = ssid, passphrase = pass)
                pendingOffer = PendingOffer(callId = msg.callId, peerId = peerId, credentials = creds)
                runCatching { onHotspotNegotiating(msg.callId) }

                val offerKey = "${msg.callId}:$ssid"
                if (!joinedOffers.add(offerKey)) return

                launchJoin(msg.callId, peerId, creds, offerKey)
            }

            CallHotspotWireMessage.TYPE_ACK -> {
                val cur = _state.value
                if (cur.isHost && cur.activeCallId == msg.callId && cur.phase == CallHotspotPhase.HostingWaitingAck) {
                    offerRetryJob?.cancel()
                    offerRetryJob = null
                    _state.value = cur.copy(phase = CallHotspotPhase.HostingPeerReady)
                }
            }

            CallHotspotWireMessage.TYPE_JOINED -> {
                val cur = _state.value
                if (cur.isHost && cur.activeCallId == msg.callId) {
                    offerRetryJob?.cancel()
                    offerRetryJob = null
                    if (cur.phase == CallHotspotPhase.HostingWaitingAck) {
                        _state.value = cur.copy(phase = CallHotspotPhase.HostingPeerReady)
                    }
                    runCatching { onLocalNetworkReady(msg.callId) }
                }
            }

            CallHotspotWireMessage.TYPE_STOP -> {
                val cur = _state.value
                if (!cur.isHost && cur.activeCallId == msg.callId) {
                    pendingOffer = null
                    joinJob?.cancel()
                    joinJob = null
                    joinedOffers.removeIf { it.startsWith("${msg.callId}:") }
                    platform.leaveHotspot()
                    _state.value = CallHotspotUiState(hasLocalLan = platform.hasActiveLocalLan())
                }
            }
        }
    }

    /**
     * Retries joining a pending hotspot offer when `CallActivity` comes into the foreground
     * (on Android 10+, `WifiNetworkSpecifier` may fail with `onUnavailable` if triggered while backgrounded).
     */
    fun retryPendingJoinIfForeground(callId: String) {
        val offer = pendingOffer ?: return
        if (offer.callId != callId) return
        val cur = _state.value
        val shouldRetry =
            (cur.phase == CallHotspotPhase.Failed && cur.errorCode == "join_failed" && cur.activeCallId == callId) ||
                cur.phase == CallHotspotPhase.Idle
        if (!shouldRetry) return
        val offerKey = "${offer.callId}:${offer.credentials.ssid}"
        if (!joinedOffers.add(offerKey)) return
        launchJoin(offer.callId, offer.peerId, offer.credentials, offerKey)
    }

    private fun launchJoin(
        callId: String,
        peerId: String,
        credentials: HotspotCredentials,
        offerKey: String,
    ) {
        joinJob?.cancel()
        joinJob =
            scope.launch(io) {
                _state.value =
                    CallHotspotUiState(
                        phase = CallHotspotPhase.JoiningPeerHotspot,
                        activeCallId = callId,
                        peerId = peerId,
                        ssid = credentials.ssid,
                        isHost = false,
                        hasLocalLan = platform.hasActiveLocalLan(),
                    )
                val ok =
                    try {
                        platform.joinHotspot(credentials)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        log("call-hotspot: joinHotspot failed: ${e.message}")
                        false
                    }
                val cur = _state.value
                if (cur.activeCallId == callId) {
                    if (ok) {
                        pendingOffer = null
                        _state.value =
                            cur.copy(
                                phase = CallHotspotPhase.JoinedPeerHotspot,
                                hasLocalLan = true,
                                errorCode = null,
                            )
                        val joinedWire =
                            CallHotspotWireMessage.encode(
                                CallHotspotWireMessage(
                                    type = CallHotspotWireMessage.TYPE_JOINED,
                                    callId = callId,
                                ),
                            )
                        runCatching { signals.sendCallHotspotSignal(peerId, joinedWire) }
                        runCatching { onLocalNetworkReady(callId) }
                    } else {
                        joinedOffers.remove(offerKey)
                        _state.value =
                            cur.copy(
                                phase = CallHotspotPhase.Failed,
                                hasLocalLan = platform.hasActiveLocalLan(),
                                errorCode = "join_failed",
                            )
                    }
                }
            }
    }

    /** Cleanly stops any hosted hotspot or joined network when the call ends or is dismissed. */
    fun stopForCall(callId: String? = null) {
        val cur = _state.value
        if (callId != null && cur.activeCallId != null && cur.activeCallId != callId) return
        val notifyPeer = cur.peerId
        val activeId = cur.activeCallId
        val wasHost = cur.isHost

        pendingOffer = null
        hostJob?.cancel()
        hostJob = null
        offerRetryJob?.cancel()
        offerRetryJob = null
        joinJob?.cancel()
        joinJob = null
        if (activeId != null) {
            joinedOffers.removeIf { it.startsWith("$activeId:") }
        } else {
            joinedOffers.clear()
        }

        runCatching { platform.stopHotspot() }
        runCatching { platform.leaveHotspot() }
        _state.value = CallHotspotUiState(hasLocalLan = platform.hasActiveLocalLan())

        if (wasHost && !notifyPeer.isNullOrBlank() && !activeId.isNullOrBlank()) {
            scope.launch(io) {
                val stopWire =
                    CallHotspotWireMessage.encode(
                        CallHotspotWireMessage(
                            type = CallHotspotWireMessage.TYPE_STOP,
                            callId = activeId,
                        ),
                    )
                runCatching { signals.sendCallHotspotSignal(notifyPeer, stopWire) }
            }
        }
    }

    companion object {
        const val DEFAULT_RETRY_INTERVAL_MS = 1_000L
        const val DEFAULT_MAX_OFFER_RETRIES = 20
    }
}

/**
 * Production Android implementation backed by [WifiManager.startLocalOnlyHotspot] (API 26+)
 * and [WifiNetworkSpecifier] + [ConnectivityManager.requestNetwork] (API 29+).
 */
class AndroidCallHotspotPlatform(
    context: Context,
) : CallHotspotPlatform {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val wifiManager: WifiManager? = appContext.getSystemService(WifiManager::class.java)
    private val connectivityManager: ConnectivityManager? = appContext.getSystemService(ConnectivityManager::class.java)

    @Volatile private var reservation: WifiManager.LocalOnlyHotspotReservation? = null
    @Volatile private var activeJoinCallback: ConnectivityManager.NetworkCallback? = null
    @Volatile private var legacyNetworkId: Int = -1

    fun hasHotspotPermission(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.NEARBY_WIFI_DEVICES) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
        }

    @Suppress("DEPRECATION")
    override suspend fun startLocalOnlyHotspot(): Result<HotspotCredentials> {
        val wm = wifiManager ?: return Result.failure(IllegalStateException("wifi_unavailable"))
        if (!hasHotspotPermission()) {
            return Result.failure(SecurityException("missing_wifi_permission"))
        }
        stopHotspot()
        return suspendCancellableCoroutine { cont ->
            try {
                wm.startLocalOnlyHotspot(
                    object : WifiManager.LocalOnlyHotspotCallback() {
                        override fun onStarted(res: WifiManager.LocalOnlyHotspotReservation?) {
                            if (res == null) {
                                if (cont.isActive) cont.resume(Result.failure(IllegalStateException("null_reservation")))
                                return
                            }
                            reservation = res
                            val ssid: String?
                            val pass: String?
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                val cfg = res.softApConfiguration
                                ssid = cfg.ssid
                                pass = cfg.passphrase
                            } else {
                                val cfg = res.wifiConfiguration
                                ssid = cfg?.SSID
                                pass = cfg?.preSharedKey
                            }
                            if (!ssid.isNullOrBlank() && !pass.isNullOrBlank()) {
                                if (cont.isActive) cont.resume(Result.success(HotspotCredentials(ssid, pass)))
                            } else {
                                stopHotspot()
                                if (cont.isActive) cont.resume(Result.failure(IllegalStateException("empty_credentials")))
                            }
                        }

                        override fun onStopped() {
                            reservation = null
                        }

                        override fun onFailed(reason: Int) {
                            reservation = null
                            if (cont.isActive) cont.resume(Result.failure(IllegalStateException("hotspot_error_$reason")))
                        }
                    },
                    mainHandler,
                )
            } catch (e: Exception) {
                if (cont.isActive) cont.resume(Result.failure(e))
            }
        }
    }

    @Suppress("DEPRECATION")
    override suspend fun joinHotspot(credentials: HotspotCredentials): Boolean {
        leaveHotspot()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            val wm = wifiManager ?: return false
            val cfg =
                android.net.wifi.WifiConfiguration().apply {
                    SSID = "\"${credentials.ssid}\""
                    preSharedKey = "\"${credentials.passphrase}\""
                }
            val netId = runCatching { wm.addNetwork(cfg) }.getOrDefault(-1)
            if (netId == -1) return false
            legacyNetworkId = netId
            val enabled = runCatching { wm.enableNetwork(netId, true) && wm.reconnect() }.getOrDefault(false)
            if (!enabled) {
                leaveHotspot()
                return false
            }
            repeat(24) {
                if (LanInterfaceDiscovery.hasActiveLocalLanInterface()) return true
                delay(500L)
            }
            return LanInterfaceDiscovery.hasActiveLocalLanInterface()
        }
        val cm = connectivityManager ?: return false
        return suspendCancellableCoroutine { cont ->
            val specifier =
                WifiNetworkSpecifier
                    .Builder()
                    .setSsid(credentials.ssid)
                    .setWpa2Passphrase(credentials.passphrase)
                    .build()
            val request =
                NetworkRequest
                    .Builder()
                    .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                    .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    .setNetworkSpecifier(specifier)
                    .build()
            val cb =
                object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) {
                        runCatching { cm.bindProcessToNetwork(network) }
                        if (cont.isActive) cont.resume(true)
                    }

                    override fun onUnavailable() {
                        if (cont.isActive) cont.resume(false)
                    }

                    override fun onLost(network: Network) {
                        runCatching { cm.bindProcessToNetwork(null) }
                    }
                }
            activeJoinCallback = cb
            try {
                cm.requestNetwork(request, cb, 25_000)
            } catch (_: Exception) {
                activeJoinCallback = null
                if (cont.isActive) cont.resume(false)
            }
            cont.invokeOnCancellation {
                leaveHotspot()
            }
        }
    }

    override fun stopHotspot() {
        val res = reservation
        reservation = null
        runCatching { res?.close() }
    }

    @Suppress("DEPRECATION")
    override fun leaveHotspot() {
        val oldNetId = legacyNetworkId
        legacyNetworkId = -1
        if (oldNetId != -1) {
            runCatching { wifiManager?.disableNetwork(oldNetId) }
            runCatching { wifiManager?.removeNetwork(oldNetId) }
        }
        val cm = connectivityManager ?: return
        val cb = activeJoinCallback
        activeJoinCallback = null
        runCatching { cm.bindProcessToNetwork(null) }
        if (cb != null) {
            runCatching { cm.unregisterNetworkCallback(cb) }
        }
    }

    override fun hasActiveLocalLan(): Boolean = LanInterfaceDiscovery.hasActiveLocalLanInterface()
}
