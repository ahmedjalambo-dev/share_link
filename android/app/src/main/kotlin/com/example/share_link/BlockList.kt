package com.example.share_link

// Permanent block list (stored in ShareSettings). Devices without the app are only known by their
// IP on the Wi-Fi Direct network, and by their MAC when Android reports it (Android 15+). Pure
// helpers, unit-tested in BlockListTest.

/** A device the user blocked; it stays blocked across sharing sessions until unblocked. */
data class BlockedDevice(
    val ip: String,
    val mac: String? = null,
    /** The name shown when it was blocked (nickname, else the phone's own name). */
    val name: String? = null,
    /** Epoch ms. */
    val blockedAt: Long = 0,
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "ip" to ip,
        "mac" to mac,
        "name" to name,
        "blockedAt" to blockedAt,
    )
}

/** [list] with [device] added, replacing an entry for the same IP or MAC; the newest [max] kept. */
internal fun withBlocked(list: List<BlockedDevice>, device: BlockedDevice, max: Int): List<BlockedDevice> {
    val others = list.filterNot { it.ip == device.ip || sameMac(it.mac, device.mac) }
    return (others + device).takeLast(max)
}

/** [list] without the entry for [ip]. */
internal fun withoutBlocked(list: List<BlockedDevice>, ip: String): List<BlockedDevice> =
    list.filterNot { it.ip == ip }

/** What a newly learned MAC means for the device at that IP. */
internal enum class BlockChange { BLOCK, UNBLOCK, NONE }

/**
 * Android just told us [mac] is the device at [ip]:
 * - that MAC is blocked → block this IP too (the same phone got a new address);
 * - this IP is blocked for a different MAC → unblock it (another phone got that address);
 * - otherwise nothing changes (an IP-only entry keeps blocking by IP).
 */
internal fun reconcileBlock(ip: String, mac: String, blocked: List<BlockedDevice>): BlockChange {
    if (blocked.any { sameMac(it.mac, mac) }) return BlockChange.BLOCK
    val byIp = blocked.firstOrNull { it.ip == ip } ?: return BlockChange.NONE
    return if (byIp.mac != null) BlockChange.UNBLOCK else BlockChange.NONE
}

/**
 * The stored list after learning that [mac] is at [ip]: a blocked phone's entry follows it to its
 * new IP, and an IP-only entry for [ip] learns its MAC (so it keeps working if the IP changes).
 */
internal fun learnMac(blocked: List<BlockedDevice>, ip: String, mac: String): List<BlockedDevice> =
    blocked.map {
        when {
            sameMac(it.mac, mac) -> it.copy(ip = ip)
            it.ip == ip && it.mac == null -> it.copy(mac = mac)
            else -> it
        }
    }

private fun sameMac(a: String?, b: String?) = a != null && b != null && a.equals(b, ignoreCase = true)
