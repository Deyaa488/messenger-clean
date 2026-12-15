package app.getknit.knit.ui.call

import android.content.Context
import app.getknit.knit.call.DirectLink
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.webrtc.NetworkChangeDetector
import org.webrtc.NetworkMonitorAutoDetect
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.NetworkInterface

/**
 * libwebrtc's network list plus the call's Wi-Fi Direct group (docs/VOICE_CALLS.md §3.10, ADR 2026-10.kxnw)
 * and any active local-only Wi-Fi Hotspot (SoftAP) / LAN IPv4 interfaces missed by ConnectivityManager.
 * Installed as the network monitor's detector factory, so the group and SoftAP LAN are networks the call gathers on.
 *
 * **Not `NetworkMonitorAutoDetect.setIncludeWifiDirect`.** Its delegate opens a `WifiP2pManager` channel every time
 * the monitor starts — every call, direct or not — and never closes it; an open channel keeps the P2P interface up
 * for ~150 s and blocks Wi-Fi Aware from coming back (`AndroidDirectWifi`). This reports the group from what the
 * call's own leg already knows ([link]: its interface, read here for its addresses), and opens nothing.
 *
 * **The group is reported as Ethernet** ([reportAs]), handle 0 as upstream's own Wi-Fi Direct delegate reports it.
 * libwebrtc ranks a candidate pair by its network cost before its priority — Ethernet 0, Wi-Fi 10, cellular 900 — so
 * the group's pair beats a LAN, IPv6-global, server-reflexive or relayed one, which all stay up as ICE's fallback.
 * Reported as Wi-Fi it would tie the phone's own Wi-Fi and lose to an IPv6 host pair on priority.
 */
internal class DirectNetworkDetector(
    private val observer: NetworkChangeDetector.Observer,
    context: Context,
    link: StateFlow<DirectLink?>,
    scope: CoroutineScope,
    private val log: (String) -> Unit,
) : NetworkChangeDetector {
    private val base = NetworkMonitorAutoDetect(observer, context)
    private val lock = Any()
    private var reported: NetworkChangeDetector.NetworkInformation? = null
    private var reportedLan: NetworkChangeDetector.NetworkInformation? = null
    private var reportedLanSignature: String = ""
    @Volatile private var destroyed = false
    private val watch = scope.launch { link.collect { onLink(it) } }

    init {
        current = this
    }

    /** libwebrtc's own list of the phone's networks, for [DefaultPath] to name the default one as libwebrtc does. */
    fun networks(): List<NetworkChangeDetector.NetworkInformation> = base.activeNetworkList.orEmpty()

    override fun getCurrentConnectionType(): NetworkChangeDetector.ConnectionType = base.currentConnectionType

    override fun supportNetworkCallback(): Boolean = base.supportNetworkCallback()

    /**
     * Re-scans system interfaces for local-only Wi-Fi Hotspot (SoftAP) / LAN IPv4 addresses and announces
     * additions/changes to libwebrtc via [observer.onNetworkConnect]. Called when a call opens so hotspots
     * enabled after process startup are immediately available for ICE host gathering.
     */
    fun refreshLocalLanInterfaces() {
        if (destroyed) return
        val baseList = base.activeNetworkList.orEmpty()
        val group = synchronized(lock) { reported }
        val lanInfo = buildExtraLanInfo(baseList, group)
        val newSig = lanSignature(lanInfo)
        val (changed, hadOld) =
            synchronized(lock) {
                if (reported != null) {
                    // Wi-Fi Direct group currently owns UNBOUND_HANDLE (0L); do not collide.
                    return
                }
                if (newSig == reportedLanSignature) return
                val prev = reportedLan != null
                reportedLan = lanInfo
                reportedLanSignature = newSig
                true to prev
            }
        if (!changed || destroyed) return
        if (hadOld) observer.onNetworkDisconnect(UNBOUND_HANDLE)
        if (lanInfo != null && !destroyed) {
            log("webrtc: announced local SoftAP/LAN interface ${lanInfo.name} (handle=$UNBOUND_HANDLE, ${lanInfo.ipAddresses.size} addr)")
            observer.onNetworkConnect(lanInfo)
        }
    }

    override fun getActiveNetworkList(): List<NetworkChangeDetector.NetworkInformation>? {
        val baseRaw = base.activeNetworkList
        val baseList = baseRaw.orEmpty()
        val group = synchronized(lock) { reported }
        val known = if (group != null) baseList + group else baseList
        val lanInfo =
            if (group != null) {
                null
            } else {
                buildExtraLanInfo(baseList, null).also { info ->
                    synchronized(lock) {
                        reportedLan = info
                        reportedLanSignature = lanSignature(info)
                    }
                }
            }
        if (group == null && lanInfo == null) return baseRaw
        return if (lanInfo != null) known + lanInfo else known
    }

    private fun buildExtraLanInfo(
        baseList: List<NetworkChangeDetector.NetworkInformation>,
        group: NetworkChangeDetector.NetworkInformation?,
    ): NetworkChangeDetector.NetworkInformation? {
        val known = if (group != null) baseList + group else baseList
        val existingNames = known.map { it.name.lowercase() }.toSet()
        val existingIpv4s =
            known
                .flatMap { it.ipAddresses.toList() }
                .map { LanInterfaceDiscovery.ipv4Key(it.address) }
                .filter { it.isNotEmpty() }
                .toSet()

        val discovered =
            LanInterfaceDiscovery.discoverExtraLanInterfaces(
                snapshots = LanInterfaceDiscovery.readSystemSnapshots(),
                existingInterfaceNames = existingNames,
                existingIpv4Keys = existingIpv4s,
            )
        if (discovered.isEmpty()) return null

        // Use UNBOUND_HANDLE (0L = NETWORK_UNSPECIFIED) so AndroidNetworkMonitor::BindSocketToNetwork
        // never passes an invalid synthetic negative handle to android_setsocknetwork() (which fails with ENONET).
        val primary = discovered.first()
        val mergedIps = discovered.flatMap { it.ipv4Addresses }
        log(
            "webrtc: injecting local SoftAP/LAN interface ${primary.name} (handle=$UNBOUND_HANDLE, " +
                "${mergedIps.joinToString(",") { LanInterfaceDiscovery.ipv4Key(it) }})",
        )
        return NetworkChangeDetector.NetworkInformation(
            primary.name,
            NetworkChangeDetector.ConnectionType.CONNECTION_WIFI,
            NetworkChangeDetector.ConnectionType.CONNECTION_NONE,
            UNBOUND_HANDLE,
            mergedIps.map { NetworkChangeDetector.IPAddress(it) }.toTypedArray(),
            NetworkChangeDetector.NetworkSlice.NO_SLICE,
        )
    }

    private fun lanSignature(info: NetworkChangeDetector.NetworkInformation?): String {
        if (info == null) return ""
        return info.name + ":" + info.ipAddresses.joinToString(",") { LanInterfaceDiscovery.ipv4Key(it.address) }
    }

    override fun destroy() {
        destroyed = true
        if (current === this) current = null
        watch.cancel()
        synchronized(lock) {
            reported = null
            reportedLan = null
            reportedLanSignature = ""
        }
        base.destroy()
    }

    private fun onLink(link: DirectLink?) {
        if (destroyed) return
        val info = link?.let(::infoFor)
        val (oldGroup, hadLan) =
            synchronized(lock) {
                val prevGroup = reported
                val prevLan = reportedLan != null
                reported = info
                if (info != null) {
                    // Wi-Fi Direct group takes over handle 0L cleanly; clear cached LAN tracking.
                    reportedLan = null
                    reportedLanSignature = ""
                }
                prevGroup to prevLan
            }
        if (oldGroup != null || (info != null && hadLan)) observer.onNetworkDisconnect(GROUP_HANDLE)
        if (info != null && !destroyed) {
            log("webrtc: the group is a network (${info.name}, ${info.type}, ${info.ipAddresses.size} address(es))")
            observer.onNetworkConnect(info)
        } else if (info == null && !destroyed) {
            // Wi-Fi Direct group ended: restore any active SoftAP/LAN interface immediately.
            refreshLocalLanInterfaces()
        }
    }

    /** The group interface as libwebrtc sees a network; null while it carries no address libwebrtc would gather on. */
    private fun infoFor(link: DirectLink): NetworkChangeDetector.NetworkInformation? {
        val name = link.interfaceName ?: return null
        val addresses =
            runCatching { NetworkInterface.getByName(name)?.inetAddresses?.toList() }
                .getOrNull()
                .orEmpty()
                // libwebrtc ignores an IPv6 link-local: it carries no scope id through its own address type.
                .filter { it is Inet4Address || (it is Inet6Address && !it.isLinkLocalAddress) }
                .map { NetworkChangeDetector.IPAddress(it.address) }
        if (addresses.isEmpty()) return null
        return NetworkChangeDetector.NetworkInformation(
            name,
            reportAs,
            NetworkChangeDetector.ConnectionType.CONNECTION_NONE,
            GROUP_HANDLE,
            addresses.toTypedArray(),
            NetworkChangeDetector.NetworkSlice.NO_SLICE,
        )
    }

    companion object {
        /**
         * Upstream's unbound handle (0L = NETWORK_UNSPECIFIED): no `android.net.Network` stands behind
         * a Wi-Fi Direct group or SoftAP/LAN interface. Passing any non-zero synthetic negative handle
         * fails Android's `android_setsocknetwork()` with ENONET/EINVAL and breaks UDP/ICE binding.
         */
        private const val GROUP_HANDLE = 0L
        private const val UNBOUND_HANDLE = 0L

        /** The detector of the monitor running now (one per monitor start), or null while none runs. */
        @Volatile
        var current: DirectNetworkDetector? = null
            private set

        /**
         * What the group is reported as: Ethernet, so its pair wins on cost. A debug-bridge knob (`call op=nettype`)
         * for the trial that checks the steering is what wins, not the priority.
         */
        @Volatile
        var reportAs: NetworkChangeDetector.ConnectionType = NetworkChangeDetector.ConnectionType.CONNECTION_ETHERNET
    }
}
