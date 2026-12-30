package com.example.share_link

import java.io.Closeable
import java.net.InetAddress
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/** Where a device's name came from; a better source replaces a worse one, never the reverse. */
internal enum class NameSource { USER_AGENT, WIFI_DIRECT }

/** One client of the proxy, as sent to Flutter for the devices list. */
data class DeviceSnapshot(
    val address: String,
    val name: String? = null,
    val nickname: String? = null,
    val bytesUp: Long = 0,
    val bytesDown: Long = 0,
    val speedUp: Long = 0,
    val speedDown: Long = 0,
    val connections: Int = 0,
    /** Its Wi-Fi MAC, when Android reported it (Android 15+). */
    val mac: String? = null,
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "address" to address,
        "name" to name,
        "nickname" to nickname,
        "bytesUp" to bytesUp,
        "bytesDown" to bytesDown,
        "speedUp" to speedUp,
        "speedDown" to speedDown,
        "connections" to connections,
        "mac" to mac,
    )
}

/**
 * Per-client traffic, names and blocking for one sharing session (owned by [ProxyServer]).
 * Clients are told apart by their IP address on the Wi-Fi Direct network.
 */
internal class DeviceRegistry(
    /** True for this phone's own addresses: its own apps can use the proxy too, but it isn't a device. */
    private val isOwnAddress: (InetAddress) -> Boolean = { false },
) {

    private class Entry(val order: Long) {
        val bytesUp = AtomicLong()
        val bytesDown = AtomicLong()
        val sockets: MutableSet<Closeable> = ConcurrentHashMap.newKeySet()
        val meter = TrafficMeter()

        @Volatile
        var name: String? = null

        @Volatile
        var nameSource: NameSource? = null

        @Volatile
        var mac: String? = null

        /** False from when the device left the network until it's back. */
        @Volatile
        var present = true
    }

    private val entries = ConcurrentHashMap<InetAddress, Entry>()
    private val blocked: MutableSet<InetAddress> = ConcurrentHashMap.newKeySet()
    private val seen = AtomicLong()

    /** [isOwnAddress] answers, cached: it's asked on every byte count. */
    private val own = ConcurrentHashMap<InetAddress, Boolean>()

    /** Called (on a proxy thread) when an address shows up or comes back, e.g. to look up its name. */
    @Volatile
    var onNewDevice: ((InetAddress) -> Unit)? = null

    fun isBlocked(address: InetAddress) = address in blocked

    /** Tracks [connection] as one of [address]'s open connections until [closed]. */
    fun opened(address: InetAddress, connection: Closeable) {
        if (isOwn(address)) return
        arrived(address).sockets.add(connection)
        // Accepted just before a block: don't let it through.
        if (address in blocked) closeQuietly(connection)
    }

    /**
     * Notes a blocked device that tried to connect. It isn't listed, but [onNewDevice] may find
     * that it's another phone, which only got the blocked one's old IP.
     */
    fun touch(address: InetAddress) {
        if (!isOwn(address)) arrived(address)
    }

    /** The devices on the network as far as known, blocked ones too. */
    fun present(): Set<InetAddress> = entries.filterValues { it.present }.keys

    /** Takes [address] off the list until it connects again, with its name and data kept. */
    fun markLeft(address: InetAddress) {
        entries[address]?.present = false
    }

    fun setMac(address: InetAddress, mac: String) {
        if (!isOwn(address)) entry(address).mac = mac
    }

    fun closed(address: InetAddress, connection: Closeable) {
        entries[address]?.sockets?.remove(connection)
    }

    fun countUp(address: InetAddress, bytes: Long) {
        if (!isOwn(address)) entry(address).bytesUp.addAndGet(bytes)
    }

    fun countDown(address: InetAddress, bytes: Long) {
        if (!isOwn(address)) entry(address).bytesDown.addAndGet(bytes)
    }

    /** Names [address] unless it already has a name from a better [source]. */
    fun nameDevice(address: InetAddress, name: String?, source: NameSource) {
        val clean = name?.trim()?.take(MAX_NAME_LENGTH)
        if (clean.isNullOrEmpty() || isOwn(address)) return
        val entry = entry(address)
        synchronized(entry) {
            val current = entry.nameSource
            if (current == null || source >= current) {
                entry.name = clean
                entry.nameSource = source
            }
        }
    }

    /** Cuts every connection of [address] and refuses new ones until [unblock]. */
    fun block(address: InetAddress) {
        blocked.add(address)
        entries[address]?.sockets?.forEach(::closeQuietly)
    }

    fun unblock(address: InetAddress) {
        blocked.remove(address)
    }

    /**
     * The devices on the network, without the blocked ones: active ones first, then by data used.
     * Samples the speeds.
     */
    fun snapshot(nowMs: Long, nicknames: Map<String, String>): List<DeviceSnapshot> =
        entries.entries
            .filter { (address, entry) -> entry.present && address !in blocked }
            .sortedBy { it.value.order }
            .map { (address, entry) ->
                val up = entry.bytesUp.get()
                val down = entry.bytesDown.get()
                val (speedUp, speedDown) = entry.meter.sample(up, down, nowMs)
                val ip = address.hostAddress ?: address.toString()
                DeviceSnapshot(
                    address = ip,
                    name = entry.name,
                    nickname = nicknames[ip],
                    bytesUp = up,
                    bytesDown = down,
                    speedUp = speedUp,
                    speedDown = speedDown,
                    connections = entry.sockets.size,
                    mac = entry.mac,
                )
            }
            .sortedWith(
                compareByDescending<DeviceSnapshot> { it.connections > 0 }
                    .thenByDescending { it.bytesUp + it.bytesDown },
            )

    private fun isOwn(address: InetAddress): Boolean = own.getOrPut(address) { isOwnAddress(address) }

    /** The entry of a device that is on the network right now. */
    private fun arrived(address: InetAddress): Entry {
        val entry = entry(address)
        if (!entry.present) {
            entry.present = true
            onNewDevice?.invoke(address)
        }
        return entry
    }

    private fun entry(address: InetAddress): Entry {
        entries[address]?.let { return it }
        val created = Entry(seen.incrementAndGet())
        val existing = entries.putIfAbsent(address, created)
        if (existing != null) return existing
        onNewDevice?.invoke(address)
        return created
    }

    private companion object {
        const val MAX_NAME_LENGTH = 40
    }
}

/**
 * A rough device name from a browser's User-Agent ("iPhone", an Android model, …), or null.
 * Recent Chrome hides the Android model ("Android 10; K"), so that gives null too.
 */
internal fun deviceFromUserAgent(userAgent: String): String? {
    when {
        "iPhone" in userAgent -> return "iPhone"
        "iPad" in userAgent -> return "iPad"
    }
    Regex("""Android [\d.]+; ([^;)]+)""").find(userAgent)?.let { match ->
        val model = match.groupValues[1].substringBefore(" Build/").trim()
        return model.takeIf { it.length > 1 && it != "wv" }
    }
    return when {
        "Windows" in userAgent -> "Windows PC"
        "Macintosh" in userAgent -> "Mac"
        else -> null
    }
}
