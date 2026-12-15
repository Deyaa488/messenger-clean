package app.getknit.knit.ui.call

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress

class LanInterfaceDiscoveryTest {
    private fun ip(addr: String): InetAddress = InetAddress.getByName(addr)

    @Test
    fun discoversSoftApHotspotInterfaces_omittedByConnectivityManager() {
        val snapshots =
            listOf(
                LanInterfaceDiscovery.InterfaceSnapshot(
                    name = "ap0",
                    isUp = true,
                    isLoopback = false,
                    isPointToPoint = false,
                    addresses = listOf(ip("192.168.43.1")),
                ),
                LanInterfaceDiscovery.InterfaceSnapshot(
                    name = "swlan0",
                    isUp = true,
                    isLoopback = false,
                    isPointToPoint = false,
                    addresses = listOf(ip("192.168.137.1")),
                ),
            )

        val discovered =
            LanInterfaceDiscovery.discoverExtraLanInterfaces(
                snapshots = snapshots,
                existingInterfaceNames = emptySet(),
                existingIpv4Keys = emptySet(),
            )

        assertEquals(2, discovered.size)
        assertEquals("ap0", discovered[0].name)
        assertEquals("192.168.43.1", LanInterfaceDiscovery.ipv4Key(discovered[0].ipv4Addresses.single()))
        assertEquals("swlan0", discovered[1].name)
        assertEquals("192.168.137.1", LanInterfaceDiscovery.ipv4Key(discovered[1].ipv4Addresses.single()))
    }

    @Test
    fun deduplicatesInterfacesAndIpsAlreadyKnownToConnectivityManager() {
        val snapshots =
            listOf(
                LanInterfaceDiscovery.InterfaceSnapshot(
                    name = "wlan0",
                    isUp = true,
                    isLoopback = false,
                    isPointToPoint = false,
                    addresses = listOf(ip("192.168.1.25")),
                ),
                LanInterfaceDiscovery.InterfaceSnapshot(
                    name = "wlan1",
                    isUp = true,
                    isLoopback = false,
                    isPointToPoint = false,
                    addresses = listOf(ip("192.168.43.1")),
                ),
            )

        val discovered =
            LanInterfaceDiscovery.discoverExtraLanInterfaces(
                snapshots = snapshots,
                existingInterfaceNames = setOf("wlan0"),
                existingIpv4Keys = setOf("192.168.43.1"),
            )

        assertTrue(discovered.isEmpty())
    }

    @Test
    fun excludesWifiDirectCellularVpnLoopbackLinkLocalPublicAndDownInterfaces() {
        val snapshots =
            listOf(
                // Wi-Fi Direct is handled separately by DirectLink
                LanInterfaceDiscovery.InterfaceSnapshot("p2p-wlan0-0", true, false, false, listOf(ip("192.168.49.1"))),
                // Cellular
                LanInterfaceDiscovery.InterfaceSnapshot("rmnet_data0", true, false, false, listOf(ip("10.12.34.56"))),
                // VPN tunnel
                LanInterfaceDiscovery.InterfaceSnapshot("tun0", true, false, true, listOf(ip("10.8.0.2"))),
                // Loopback
                LanInterfaceDiscovery.InterfaceSnapshot("lo", true, true, false, listOf(ip("127.0.0.1"))),
                // Link-local 169.254.x.x
                LanInterfaceDiscovery.InterfaceSnapshot("wlan0", true, false, false, listOf(ip("169.254.10.20"))),
                // Public IP on wlan
                LanInterfaceDiscovery.InterfaceSnapshot("wlan2", true, false, false, listOf(ip("8.8.8.8"))),
                // Down SoftAP interface
                LanInterfaceDiscovery.InterfaceSnapshot("ap0", false, false, false, listOf(ip("192.168.43.1"))),
            )

        val discovered =
            LanInterfaceDiscovery.discoverExtraLanInterfaces(
                snapshots = snapshots,
                existingInterfaceNames = emptySet(),
                existingIpv4Keys = emptySet(),
            )

        assertTrue(discovered.isEmpty())
        assertTrue(LanInterfaceDiscovery.isPrivateLanIpv4(ip("10.0.0.1").address))
        assertTrue(LanInterfaceDiscovery.isPrivateLanIpv4(ip("172.16.5.1").address))
        assertTrue(LanInterfaceDiscovery.isPrivateLanIpv4(ip("192.168.43.1").address))
        assertFalse(LanInterfaceDiscovery.isPrivateLanIpv4(ip("172.32.0.1").address))
        assertFalse(LanInterfaceDiscovery.isPrivateLanIpv4(ip("169.254.1.1").address))
    }
}
