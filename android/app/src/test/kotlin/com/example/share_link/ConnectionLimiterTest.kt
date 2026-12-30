package com.example.share_link

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.Closeable
import java.net.InetAddress

class ConnectionLimiterTest {

    private class FakeConnection : Closeable {
        var closed = false
        override fun close() {
            closed = true
        }
    }

    private val busy = InetAddress.getByName("192.168.49.10")
    private val other = InetAddress.getByName("192.168.49.20")
    private var now = 0L
    private val limiter = ConnectionLimiter(max = 4, nowMs = { now })

    /** Admits [count] connections, one per millisecond so the first is the longest idle. */
    private fun open(device: InetAddress, count: Int) = List(count) {
        now++
        FakeConnection().also { assertTrue(limiter.admit(device, it)) }
    }

    @Test
    fun belowTheLimit_oneDeviceMayUseEverything_andNothingIsClosed() {
        val all = open(busy, 4)
        now += ConnectionLimiter.IDLE_MS
        assertEquals(0, all.count { it.closed })
    }

    @Test
    fun full_closesTheLongestIdleOfTheBiggestDevice() {
        val small = open(other, 1)
        val big = open(busy, 3)
        now += ConnectionLimiter.IDLE_MS
        limiter.touch(big[0])

        assertTrue(limiter.admit(other, FakeConnection()))
        // small[0] has been idle for longer, but its device isn't the one with the most.
        assertFalse(small[0].closed)
        assertEquals(listOf(false, true, false), big.map { it.closed })
    }

    @Test
    fun full_aDeviceReplacesItsOwnIdleConnection() {
        val big = open(busy, 4)
        now += ConnectionLimiter.IDLE_MS
        assertTrue(limiter.admit(busy, FakeConnection()))
        assertEquals(listOf(true, false, false, false), big.map { it.closed })
    }

    @Test
    fun fullOfBusyConnections_refusesTheSameDevice() {
        val big = open(busy, 4)
        assertFalse(limiter.admit(busy, FakeConnection()))
        assertEquals(0, big.count { it.closed })
    }

    @Test
    fun fullOfBusyConnections_makesRoomForAnotherDevice_untilTheyAreEqual() {
        val big = open(busy, 4)
        assertTrue(limiter.admit(other, FakeConnection()))
        assertTrue(limiter.admit(other, FakeConnection()))
        assertEquals(listOf(true, true, false, false), big.map { it.closed })
        // 2 and 2: neither may cut the other's busy connections any more.
        assertFalse(limiter.admit(other, FakeConnection()))
        assertFalse(limiter.admit(busy, FakeConnection()))
        assertEquals(2, big.count { it.closed })
    }

    @Test
    fun closingAConnection_closesItsInternetSide_evenIfThatOpensLater() {
        val big = open(busy, 4)
        val upstreams = big.map { FakeConnection() }
        for (i in 1..3) limiter.attach(big[i], upstreams[i])
        repeat(2) {
            now += ConnectionLimiter.IDLE_MS
            assertTrue(limiter.admit(other, FakeConnection()))
        }
        assertEquals(listOf(false, true, false, false), upstreams.map { it.closed })
        // big[0] was still connecting to its site when it was closed.
        limiter.attach(big[0], upstreams[0])
        assertTrue(upstreams[0].closed)
    }

    @Test
    fun closeAll_closesBothSidesOfOneDevice_andKeepsPlacesUntilReleased() {
        val gone = open(busy, 3)
        val stays = open(other, 1)
        val upstream = FakeConnection()
        limiter.attach(gone[0], upstream)

        assertEquals(3, limiter.closeAll(busy))
        assertEquals(listOf(true, true, true), gone.map { it.closed })
        assertTrue(upstream.closed)
        assertFalse(stays[0].closed)

        gone.forEach(limiter::release)
        assertEquals(0, limiter.closeAll(busy))
        open(other, 3)
        assertFalse(limiter.admit(other, FakeConnection()))
    }

    @Test
    fun release_freesThePlace() {
        val big = open(busy, 4)
        limiter.release(big[2])
        assertTrue(limiter.admit(busy, FakeConnection()))
        assertFalse(limiter.admit(busy, FakeConnection()))
    }

    @Test
    fun refusesNewOnes_whileTooManyClosedConnectionsAreStillFinishing() {
        val closing = ArrayDeque(open(busy, 4))
        repeat(ConnectionLimiter.MAX_CLOSING) {
            now += ConnectionLimiter.IDLE_MS
            closing += FakeConnection().also { assertTrue(limiter.admit(busy, it)) }
        }
        now += ConnectionLimiter.IDLE_MS
        assertFalse(limiter.admit(busy, FakeConnection()))

        val finished = closing.removeFirst()
        assertTrue(finished.closed)
        limiter.release(finished)
        assertTrue(limiter.admit(busy, FakeConnection()))
    }
}
