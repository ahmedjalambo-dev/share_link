package com.example.share_link

import android.annotation.SuppressLint
import android.content.Context
import android.net.wifi.p2p.WifiP2pConfig
import android.net.wifi.p2p.WifiP2pGroup
import android.net.wifi.p2p.WifiP2pManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface

/**
 * Creates and removes the Wi-Fi Direct group that makes this phone the group owner.
 * All callbacks run on the main thread. Permissions are checked by [MainActivity] before starting.
 */
@SuppressLint("MissingPermission")
class WifiDirectController(context: Context) {

    data class GroupDetails(
        val ssid: String,
        val passphrase: String,
        val ownerIp: String,
        /** Channel frequency in MHz; 0 when unknown (below Android 11). */
        val frequencyMhz: Int = 0,
        /** The chosen band failed, so the group was created with an automatic band. */
        val bandFallback: Boolean = false,
    )

    class GroupException(val code: String, message: String) : Exception(message)

    private val appContext = context.applicationContext
    private val manager = appContext.getSystemService(Context.WIFI_P2P_SERVICE) as? WifiP2pManager
    private val handler = Handler(Looper.getMainLooper())
    private var channel: WifiP2pManager.Channel? = null
    private var cancelled = false

    /** Called if the Wi-Fi Direct framework disconnects while a group is active. */
    var onChannelLost: (() -> Unit)? = null

    /**
     * [band] is a saved choice ("auto", "2.4" or "5"); it only applies from Android 10.
     * [wifiFrequencyMhz] is the channel of the Wi-Fi being shared (0 if unknown): the group is put
     * on that same channel when the band allows it (see [groupFrequencyFor]).
     */
    fun createGroup(
        networkName: String,
        passphrase: String,
        band: String,
        wifiFrequencyMhz: Int,
        onResult: (Result<GroupDetails>) -> Unit,
    ) {
        val mgr = manager
        if (mgr == null) {
            onResult(Result.failure(GroupException(ErrorCodes.P2P_UNSUPPORTED, "WifiP2pManager unavailable")))
            return
        }
        cancelled = false
        // Recreating after the group was lost: start from a fresh channel.
        channel?.let(::closeChannel)
        channel = null
        var created: WifiP2pManager.Channel? = null
        val ch = mgr.initialize(appContext, Looper.getMainLooper()) {
            if (channel !== created) return@initialize // An old channel we already replaced.
            Log.w(TAG, "Wi-Fi Direct channel disconnected")
            channel = null
            if (!cancelled) onChannelLost?.invoke()
        }
        if (ch == null) {
            onResult(Result.failure(GroupException(ErrorCodes.P2P_UNSUPPORTED, "Wi-Fi Direct channel unavailable")))
            return
        }
        created = ch
        channel = ch

        val frequency = groupFrequencyFor(band, wifiFrequencyMhz)
        // Remove any leftover group first (e.g. from a crash); failure just means there was none.
        mgr.removeGroup(ch, object : WifiP2pManager.ActionListener {
            override fun onSuccess() {
                handler.postDelayed({ attemptCreate(mgr, ch, networkName, passphrase, band, frequency, 1, onResult) }, 500)
            }

            override fun onFailure(reason: Int) {
                attemptCreate(mgr, ch, networkName, passphrase, band, frequency, 1, onResult)
            }
        })
    }

    /**
     * Asks Android whether our group still exists with us as its owner. Some phones drop the group
     * when their own Wi-Fi disconnects or changes channel, without telling the app.
     * [expectedName] is null below Android 10, where the name is random. Also reports the group's
     * channel frequency (0 when unknown, below Android 11) and the devices in it.
     */
    fun checkGroup(
        expectedName: String?,
        onResult: (ok: Boolean, frequencyMhz: Int, members: List<GroupMember>) -> Unit,
    ) {
        val mgr = manager
        val ch = channel
        if (mgr == null || ch == null) {
            onResult(false, 0, emptyList())
            return
        }
        mgr.requestGroupInfo(ch) { group ->
            if (cancelled) return@requestGroupInfo
            val ok = isOurGroup(group != null, group?.isGroupOwner == true, group?.networkName, expectedName)
            val frequency = if (group != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) group.frequency else 0
            onResult(ok, frequency, membersOf(group))
        }
    }

    fun removeGroup() {
        cancelled = true
        handler.removeCallbacksAndMessages(null)
        val mgr = manager ?: return
        val ch = channel ?: return
        channel = null
        mgr.removeGroup(ch, object : WifiP2pManager.ActionListener {
            override fun onSuccess() {
                Log.i(TAG, "Group removed")
                closeChannel(ch)
            }

            override fun onFailure(reason: Int) {
                Log.w(TAG, "removeGroup failed: reason=$reason")
                closeChannel(ch)
            }
        })
    }

    private fun attemptCreate(
        mgr: WifiP2pManager,
        ch: WifiP2pManager.Channel,
        networkName: String,
        passphrase: String,
        band: String,
        /** Exact channel to use (the shared Wi-Fi's); 0 asks for [band] instead. */
        frequency: Int,
        attempt: Int,
        onResult: (Result<GroupDetails>) -> Unit,
        bandFallback: Boolean = false,
    ) {
        if (cancelled) return
        val listener = object : WifiP2pManager.ActionListener {
            override fun onSuccess() {
                Log.i(TAG, "createGroup succeeded (band=$band frequency=$frequency)")
                if (cancelled) {
                    mgr.removeGroup(ch, null)
                    return
                }
                fetchGroupInfo(mgr, ch, 1) { result ->
                    onResult(result.map { it.copy(bandFallback = bandFallback) })
                }
            }

            override fun onFailure(reason: Int) {
                Log.w(TAG, "createGroup failed: reason=$reason attempt=$attempt band=$band frequency=$frequency")
                if (reason == WifiP2pManager.BUSY && attempt < MAX_CREATE_ATTEMPTS) {
                    handler.postDelayed(
                        {
                            attemptCreate(
                                mgr, ch, networkName, passphrase, band, frequency, attempt + 1, onResult, bandFallback,
                            )
                        },
                        RETRY_DELAY_MS,
                    )
                    return
                }
                // The chip couldn't use that channel or band (e.g. a radar channel, or a band it
                // can't run next to the current Wi-Fi); let Android pick.
                if ((frequency > 0 || band != BAND_AUTO) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    fallBackToAuto(mgr, ch, networkName, passphrase, band, onResult)
                    return
                }
                onResult(Result.failure(GroupException(codeForReason(reason), "createGroup failed (reason $reason)")))
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val config = try {
                WifiP2pConfig.Builder()
                    .setNetworkName(networkName)
                    .setPassphrase(passphrase)
                    .enablePersistentMode(false)
                    .apply {
                        // Same channel as the shared Wi-Fi, so the one radio doesn't keep
                        // hopping between two channels (that slows this phone's own internet).
                        if (frequency > 0) setGroupOperatingFrequency(frequency) else setGroupOperatingBand(configBand(band))
                    }
                    .build()
            } catch (e: IllegalArgumentException) {
                if (frequency > 0) {
                    attemptCreate(mgr, ch, networkName, passphrase, band, 0, attempt, onResult, bandFallback)
                } else {
                    onResult(Result.failure(GroupException(ErrorCodes.INVALID_SETTINGS, e.message ?: "Invalid config")))
                }
                return
            }
            mgr.createGroup(ch, config, listener)
        } else {
            mgr.createGroup(ch, listener)
        }
    }

    /**
     * Last try with an automatic band. Only a specific band the user chose counts as a fallback
     * ([GroupDetails.bandFallback]); a missed channel with "auto" is still what they asked for.
     */
    private fun fallBackToAuto(
        mgr: WifiP2pManager,
        ch: WifiP2pManager.Channel,
        networkName: String,
        passphrase: String,
        band: String,
        onResult: (Result<GroupDetails>) -> Unit,
    ) {
        handler.postDelayed(
            {
                attemptCreate(
                    mgr, ch, networkName, passphrase, BAND_AUTO, 0, 1, onResult, bandFallback = band != BAND_AUTO,
                )
            },
            RETRY_DELAY_MS,
        )
    }

    /** Group info can be null for a short while after createGroup succeeds, so poll a few times. */
    private fun fetchGroupInfo(
        mgr: WifiP2pManager,
        ch: WifiP2pManager.Channel,
        attempt: Int,
        onResult: (Result<GroupDetails>) -> Unit,
    ) {
        if (cancelled) return
        mgr.requestGroupInfo(ch) { group ->
            if (cancelled) return@requestGroupInfo
            val ssid = group?.networkName
            val pass = group?.passphrase
            if (group == null || !group.isGroupOwner || ssid.isNullOrEmpty() || pass.isNullOrEmpty()) {
                if (attempt < MAX_INFO_ATTEMPTS) {
                    handler.postDelayed({ fetchGroupInfo(mgr, ch, attempt + 1, onResult) }, INFO_POLL_MS)
                } else {
                    onResult(Result.failure(GroupException(ErrorCodes.P2P_ERROR, "Group info unavailable")))
                }
                return@requestGroupInfo
            }
            mgr.requestConnectionInfo(ch) { info ->
                if (cancelled) return@requestConnectionInfo
                val ip = info?.groupOwnerAddress?.hostAddress
                    ?: interfaceIpv4(group.`interface`)
                    ?: DIRECT_OWNER_IP
                val frequency = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) group.frequency else 0
                Log.i(TAG, "Group ready: ssid=$ssid ip=$ip frequency=$frequency")
                onResult(Result.success(GroupDetails(ssid, pass, ip, frequency)))
            }
        }
    }

    /**
     * The devices in the group by IP address. Only Android 15+ reports the IPs, so this is empty
     * below that.
     */
    fun requestClients(onResult: (Map<InetAddress, GroupMember>) -> Unit) {
        val mgr = manager
        val ch = channel
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM || mgr == null || ch == null) {
            onResult(emptyMap())
            return
        }
        mgr.requestGroupInfo(ch) { group ->
            onResult(membersOf(group).mapNotNull { member -> member.ip?.let { it to member } }.toMap())
        }
    }

    private fun membersOf(group: WifiP2pGroup?): List<GroupMember> = group?.clientList.orEmpty().map { device ->
        GroupMember(
            mac = device.deviceAddress?.takeIf { it.isNotBlank() && it != "02:00:00:00:00:00" },
            name = device.deviceName?.takeIf { it.isNotBlank() },
            ip = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) device.ipAddress else null,
        )
    }

    private fun interfaceIpv4(name: String?): String? = try {
        name?.let { NetworkInterface.getByName(it) }
            ?.inetAddresses?.toList()
            ?.firstOrNull { it is Inet4Address && !it.isLoopbackAddress }
            ?.hostAddress
    } catch (e: Exception) {
        null
    }

    private fun closeChannel(ch: WifiP2pManager.Channel) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) ch.close()
    }

    private fun codeForReason(reason: Int) = when (reason) {
        WifiP2pManager.P2P_UNSUPPORTED -> ErrorCodes.P2P_UNSUPPORTED
        WifiP2pManager.BUSY -> ErrorCodes.P2P_BUSY
        else -> ErrorCodes.P2P_ERROR
    }

    companion object {
        /** Broadcast Android sends when Wi-Fi Direct connections change (the group may be gone). */
        const val CONNECTION_CHANGED = WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION
        private const val MAX_CREATE_ATTEMPTS = 3
        private const val RETRY_DELAY_MS = 1000L
        private const val MAX_INFO_ATTEMPTS = 10
        private const val INFO_POLL_MS = 500L
    }
}

/** True when Android still reports our group with us as owner (and its name, when known). */
internal fun isOurGroup(present: Boolean, isOwner: Boolean, name: String?, expectedName: String?): Boolean =
    present && isOwner && (expectedName == null || name == expectedName)
