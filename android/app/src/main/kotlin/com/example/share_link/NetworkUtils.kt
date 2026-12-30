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
import java.net.Socket

object NetworkUtils {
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

    fun isOnDirectSubnet(link: LinkProperties): Boolean = link.linkAddresses.any {
        it.address is Inet4Address && isDirectSubnetAddress(it.address.hostAddress)
    }

    /** The Wi-Fi Direct subnet (192.168.49.x), which Android always gives the group. */
    fun isDirectSubnetAddress(address: String?): Boolean = address?.startsWith(DIRECT_SUBNET_PREFIX) == true

}
