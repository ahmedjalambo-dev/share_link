package com.example.share_link

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import java.net.Inet4Address
import java.net.InetAddress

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

    fun isOnDirectSubnet(link: LinkProperties): Boolean = link.linkAddresses.any {
        it.address is Inet4Address && isDirectSubnetAddress(it.address.hostAddress)
    }

    /** The Wi-Fi Direct subnet (192.168.49.x), which Android always gives the group. */
    fun isDirectSubnetAddress(address: String?): Boolean = address?.startsWith(DIRECT_SUBNET_PREFIX) == true

}
