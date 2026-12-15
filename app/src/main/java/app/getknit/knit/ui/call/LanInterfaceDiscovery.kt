package app.getknit.knit.ui.call

import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface

/**
 * Discovers active local-only Wi-Fi Hotspot (SoftAP) and LAN IPv4 interfaces that Android's
 * [android.net.ConnectivityManager] does not expose as a registered [android.net.Network].
 *
 * On Android, a phone hosting a local-only Wi-Fi Hotspot reports `wifiManager.isWifiEnabled == false`
 * (blocking Wi-Fi Direct) and its SoftAP interface (`ap0`, `swlan0`, `wlan1`, etc.) is invisible to
 * libwebrtc's `NetworkMonitorAutoDetect`. Injecting those private IPv4 interfaces allows ICE host
 * candidates to pair directly across the local subnet without Internet or Wi-Fi Direct.
 */
internal object LanInterfaceDiscovery {
    data class InterfaceSnapshot(
        val name: String,
        val isUp: Boolean,
        val isLoopback: Boolean,
        val isPointToPoint: Boolean,
        val addresses: List<InetAddress>,
    )

    data class LanInterfaceCandidate(
        val name: String,
        val ipv4Addresses: List<ByteArray>,
    )

    private val ALLOWED_PREFIXES = listOf("ap", "swlan", "softap", "wlan", "eth", "rndis", "en")
    private val SOFTAP_PREFIXES = listOf("ap", "swlan", "softap", "wlan1", "rndis")
    private val EXCLUDED_PREFIXES = listOf("p2p", "rmnet", "ccmni", "tun", "lo", "dummy", "v4-rmnet")

    fun isEligibleLanInterfaceName(name: String): Boolean {
        val lower = name.trim().lowercase()
        if (lower.isEmpty()) return false
        if (EXCLUDED_PREFIXES.any { lower.startsWith(it) }) return false
        return ALLOWED_PREFIXES.any { lower.startsWith(it) }
    }

    /** RFC1918 private IPv4 ranges only: 10.0.0.0/8, 172.16.0.0/12, 192.168.0.0/16. */
    fun isPrivateLanIpv4(bytes: ByteArray): Boolean {
        if (bytes.size != 4) return false
        val b0 = bytes[0].toInt() and 0xFF
        val b1 = bytes[1].toInt() and 0xFF
        return when {
            b0 == 10 -> true
            b0 == 172 && b1 in 16..31 -> true
            b0 == 192 && b1 == 168 -> true
            else -> false
        }
    }

    fun ipv4Key(bytes: ByteArray): String =
        if (bytes.size == 4) {
            "${bytes[0].toInt() and 0xFF}.${bytes[1].toInt() and 0xFF}.${bytes[2].toInt() and 0xFF}.${bytes[3].toInt() and 0xFF}"
        } else {
            ""
        }

    fun discoverExtraLanInterfaces(
        snapshots: List<InterfaceSnapshot>,
        existingInterfaceNames: Set<String>,
        existingIpv4Keys: Set<String>,
    ): List<LanInterfaceCandidate> {
        val normalizedExistingNames = existingInterfaceNames.map { it.lowercase() }.toSet()
        val seenIps = existingIpv4Keys.toMutableSet()
        val results = mutableListOf<LanInterfaceCandidate>()

        for (iface in snapshots) {
            if (!iface.isUp || iface.isLoopback || iface.isPointToPoint) continue
            val lowerName = iface.name.trim().lowercase()
            if (!isEligibleLanInterfaceName(lowerName)) continue
            if (lowerName in normalizedExistingNames) continue

            val validIpv4s =
                iface.addresses
                    .filterIsInstance<Inet4Address>()
                    .map { it.address }
                    .filter { bytes ->
                        isPrivateLanIpv4(bytes) && seenIps.add(ipv4Key(bytes))
                    }

            if (validIpv4s.isNotEmpty()) {
                results.add(LanInterfaceCandidate(name = iface.name, ipv4Addresses = validIpv4s))
            }
        }
        return results
    }

    /** Returns true if any UP non-loopback LAN/SoftAP interface carries an RFC1918 private IPv4 address. */
    fun hasActiveLocalLanInterface(snapshots: List<InterfaceSnapshot> = readSystemSnapshots()): Boolean =
        discoverExtraLanInterfaces(snapshots, emptySet(), emptySet()).isNotEmpty()

    /** Returns true if a local Wi-Fi Hotspot (SoftAP) interface is UP with an RFC1918 private IPv4 address. */
    fun hasActiveSoftApInterface(snapshots: List<InterfaceSnapshot> = readSystemSnapshots()): Boolean =
        discoverExtraLanInterfaces(snapshots, emptySet(), emptySet()).any { cand ->
            val lower = cand.name.trim().lowercase()
            SOFTAP_PREFIXES.any { lower.startsWith(it) }
        }

    fun readSystemSnapshots(): List<InterfaceSnapshot> =
        runCatching {
            val out = mutableListOf<InterfaceSnapshot>()
            val ifaces = NetworkInterface.getNetworkInterfaces() ?: return@runCatching emptyList()
            while (ifaces.hasMoreElements()) {
                val nif = ifaces.nextElement()
                val up = runCatching { nif.isUp }.getOrDefault(false)
                val loopback = runCatching { nif.isLoopback }.getOrDefault(true)
                val p2p = runCatching { nif.isPointToPoint }.getOrDefault(false)
                val addrs = runCatching { nif.inetAddresses?.toList().orEmpty() }.getOrDefault(emptyList())
                out.add(
                    InterfaceSnapshot(
                        name = nif.name.orEmpty(),
                        isUp = up,
                        isLoopback = loopback,
                        isPointToPoint = p2p,
                        addresses = addrs,
                    ),
                )
            }
            out
        }.getOrDefault(emptyList())
}
