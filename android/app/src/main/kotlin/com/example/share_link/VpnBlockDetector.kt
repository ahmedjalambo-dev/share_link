package com.example.share_link

/**
 * Tells whether a VPN on this phone keeps the app off the Wi-Fi it shares. Such a VPN (Android 10+)
 * also drops the other phones' connections to the proxy, so sharing stops working while it's on.
 * A VPN that leaves this app out, or lets apps bypass it, doesn't count.
 *
 * [N] is the network type and [isForbidden] asks Android whether the app may use that network;
 * both are passed in so this can be unit-tested (VpnBlockDetectorTest). Called from any thread.
 */
internal class VpnBlockDetector<N : Any>(private val isForbidden: (N) -> Boolean) {
    private var defaultIsVpn = false
    private var wifi: N? = null

    @Volatile
    var blocking = false
        private set

    /** The app's default network changed; a VPN that covers the app becomes its default network. */
    @Synchronized
    fun onDefaultNetwork(isVpn: Boolean): Boolean {
        defaultIsVpn = isVpn
        return refresh()
    }

    /** The shared Wi-Fi changed, or is gone (null). */
    @Synchronized
    fun onWifi(network: N?): Boolean {
        wifi = network
        return refresh()
    }

    /** Returns true when [blocking] changed. */
    private fun refresh(): Boolean {
        val network = wifi
        val now = defaultIsVpn && network != null && isForbidden(network)
        val changed = now != blocking
        blocking = now
        return changed
    }
}
