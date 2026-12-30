package com.example.share_link

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.system.ErrnoException
import android.system.OsConstants
import java.io.IOException
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NoRouteToHostException
import java.net.Socket

object NetworkUtils {
    /** The "discard" port, which phones and computers keep closed. */
    private const val PROBE_PORT = 9

    /** Longer than the 3 seconds Linux takes to give up on finding an address (ARP). */
    private const val PROBE_TIMEOUT_MS = 4000

    /** The Wi-Fi network that has internet access, or null if Wi-Fi isn't connected. */
    fun findWifiNetwork(context: Context): Network? {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return null
        @Suppress("DEPRECATION")
        return cm.allNetworks.firstOrNull { network ->
            val caps = cm.getNetworkCapabilities(network) ?: return@firstOrNull false
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }
    }

    /**
     * True when Android refuses to let this app use [network] directly (EPERM), which it does while
     * a VPN covers the app and doesn't allow bypassing it. Sends nothing.
     */
    fun isForbidden(network: Network): Boolean = Socket().use { socket ->
        try {
            network.bindSocket(socket)
            false
        } catch (e: IOException) {
            // Any other error (e.g. that Wi-Fi is just gone) isn't the VPN's doing.
            (e.cause as? ErrnoException)?.errno == OsConstants.EPERM
        }
    }

    /**
     * Whether the device at [address] on the Wi-Fi Direct network is still there, or null if that
     * can't be told (e.g. its firewall ignores us). Blocks for up to 8 seconds.
     */
    fun isDeviceThere(address: InetAddress): Boolean? {
        val answer = askDevice(address)
        // A phone that was asleep can miss one try, so only a second one counts.
        return if (answer == false) askDevice(address) else answer
    }

    /** Tries a closed port: a device that is there refuses it, one that isn't can't be found. */
    private fun askDevice(address: InetAddress): Boolean? = Socket().use { socket ->
        try {
            socket.connect(InetSocketAddress(address, PROBE_PORT), PROBE_TIMEOUT_MS)
            true
        } catch (e: NoRouteToHostException) {
            false
        } catch (e: IOException) {
            // Android reports "host unreachable" either way, depending on when it finds out.
            when ((e.cause as? ErrnoException)?.errno) {
                OsConstants.ECONNREFUSED -> true
                OsConstants.EHOSTUNREACH -> false
                else -> null
            }
        }
    }

    fun isOnDirectSubnet(link: LinkProperties): Boolean = link.linkAddresses.any {
        it.address is Inet4Address && isDirectSubnetAddress(it.address.hostAddress)
    }

    /** The Wi-Fi Direct subnet (192.168.49.x), which Android always gives the group. */
    fun isDirectSubnetAddress(address: String?): Boolean = address?.startsWith(DIRECT_SUBNET_PREFIX) == true

}
