package com.example.share_link

import android.util.Log
import java.io.Closeable
import java.net.InetAddress
import java.util.concurrent.ConcurrentHashMap

/**
 * Shares the proxy's connection limit between the devices. When it's reached, a new connection
 * takes the place of the longest-idle one of the device that has the most, so one busy device
 * can't shut the others out, and idle connections don't hold places that others need.
 *
 * Called from any thread; unit-tested in ConnectionLimiterTest.
 */
internal class ConnectionLimiter(
    private val max: Int,
    private val nowMs: () -> Long = { System.nanoTime() / 1_000_000 },
) {
    private class Slot(val device: InetAddress, @Volatile var lastActive: Long) {
        var upstream: Closeable? = null
    }

    private val open = ConcurrentHashMap<Closeable, Slot>()

    /** Connections closed by [admit] whose threads haven't finished yet (see [release]). */
    private var closing = 0

    private var lastLogged: Long? = null

    /**
     * Takes a place for [connection], if needed by closing another one. False if there's none for
     * it; otherwise [release] must be called once when its thread is done.
     */
    @Synchronized
    fun admit(device: InetAddress, connection: Closeable): Boolean {
        if (open.size >= max) {
            val victim = if (closing < MAX_CLOSING) pickVictim(device) else null
            logFull(refused = victim == null)
            if (victim == null) return false
            val slot = open.remove(victim)
            closing++
            closeQuietly(victim)
            closeQuietly(slot?.upstream)
        }
        open[connection] = Slot(device, nowMs())
        return true
    }

    /**
     * [upstream] is the internet side of [connection] and gets closed along with it. Otherwise a
     * thread waiting for the site to answer a phone that already left would go on for minutes.
     */
    @Synchronized
    fun attach(connection: Closeable, upstream: Closeable) {
        val slot = open[connection]
        // No slot: [connection] was closed while it was still connecting to the site.
        if (slot != null) slot.upstream = upstream else closeQuietly(upstream)
    }

    /** [connection] just moved data, so it isn't idle. */
    fun touch(connection: Closeable) {
        open[connection]?.lastActive = nowMs()
    }

    /**
     * Closes every connection of [device] with its internet side, and returns how many. Each keeps
     * its place until its thread is done (see [release]).
     */
    @Synchronized
    fun closeAll(device: InetAddress): Int {
        val connections = open.filterValues { it.device == device }
        for ((connection, slot) in connections) {
            closeQuietly(connection)
            closeQuietly(slot.upstream)
        }
        return connections.size
    }

    @Synchronized
    fun release(connection: Closeable) {
        if (open.remove(connection) == null) closing--
    }

    /**
     * The longest-idle connection of the device(s) with the most. One that's in use is only given
     * up for a device that has clearly fewer; between equals that would just cut both in turns.
     */
    private fun pickVictim(newcomer: InetAddress): Closeable? {
        val counts = open.values.groupingBy { it.device }.eachCount()
        val most = counts.values.maxOrNull() ?: return null
        val (connection, slot) = open.entries
            .filter { counts[it.value.device] == most }
            .minByOrNull { it.value.lastActive } ?: return null
        val idle = nowMs() - slot.lastActive >= IDLE_MS
        return if (idle || (counts[newcomer] ?: 0) + 1 < most) connection else null
    }

    private fun logFull(refused: Boolean) {
        val now = nowMs()
        if (lastLogged?.let { now - it < LOG_INTERVAL_MS } == true) return
        lastLogged = now
        val devices = open.values.distinctBy { it.device }.size
        val action = if (refused) "refused a new one" else "closed the longest-idle one"
        Log.w(TAG, "All $max connections in use by $devices device(s): $action")
    }

    companion object {
        /** No data for this long makes a connection idle. */
        const val IDLE_MS = 10_000L

        /**
         * A closed connection can keep its thread for a while (e.g. still connecting to a site
         * that doesn't answer). This many may do so before new ones are refused instead.
         */
        const val MAX_CLOSING = 32

        private const val LOG_INTERVAL_MS = 10_000L
    }
}
