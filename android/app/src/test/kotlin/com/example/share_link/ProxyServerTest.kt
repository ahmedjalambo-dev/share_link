package com.example.share_link

import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import kotlin.concurrent.thread

/** Runs the real proxy on this computer's loopback addresses, without internet behind it. */
class ProxyServerTest {

    private val loopback = InetAddress.getByName("127.0.0.1")
    private val port = ServerSocket(0).use { it.localPort }

    /** While true, no thread can be started, as when Android runs out of room for them. */
    @Volatile
    private var outOfThreads = false
    private val server = ProxyServer(port, { null }, newThread = { task ->
        if (outOfThreads) throw OutOfMemoryError("pthread_create (1040KB stack) failed: Try again")
        Thread(task)
    })
    private val sockets = mutableListOf<Socket>()

    @After
    fun tearDown() {
        sockets.forEach(::closeQuietly)
        server.stop()
    }

    private fun connect(from: String = "127.0.0.1", to: Int = port) = Socket().also {
        sockets.add(it)
        it.bind(InetSocketAddress(from, 0))
        it.soTimeout = 5_000
        it.connect(InetSocketAddress(loopback, to), 5_000)
    }

    /** True if the proxy answers a SOCKS5 greeting on this connection, false if it closed it. */
    private fun Socket.isServed(): Boolean = try {
        getOutputStream().write(byteArrayOf(5, 1, 0))
        getInputStream().read() == 5
    } catch (e: IOException) {
        false
    }

    @Test
    fun oneDeviceWithEveryConnection_doesNotShutOthersOut() {
        server.start(loopback)
        val busy = List(ProxyServer.MAX_CONNECTIONS) { connect() }
        assertTrue(busy.last().isServed())

        assertFalse(connect().isServed())
        assertTrue(connect(from = "127.0.0.2").isServed())
        // It took the place of one of the busy device's connections; the rest go on.
        assertEquals(1, busy.dropLast(1).count { !it.isServed() })
    }

    @Test
    fun noRoomForAnotherThread_costsOnlyThatConnection() {
        server.start(loopback)
        outOfThreads = true
        assertFalse(connect().isServed())
        outOfThreads = false
        assertTrue(connect().isServed())
    }

    @Test
    fun noRoomForTheSecondThreadOfATunnel_isAnOrdinaryFailure() {
        ServerSocket(0, 1, loopback).use { listener ->
            val client = connect(to = listener.localPort)
            outOfThreads = true
            assertThrows(IOException::class.java) {
                server.tunnel(client, client.getInputStream(), Socket())
            }
        }
    }

    @Test
    fun startWithoutAThread_throwsAndFreesThePort() {
        outOfThreads = true
        assertThrows(IOException::class.java) { server.start(loopback) }
        outOfThreads = false
        server.start(loopback)
        assertTrue(connect().isServed())
    }

    @Test
    fun tunnel_carriesBothWays() {
        ServerSocket(0, 2, loopback).use { listener ->
            // phone ↔ (client, proxied) … (upstream, site)
            val phone = connect(to = listener.localPort)
            val client = listener.accept().also(sockets::add)
            val upstream = connect(to = listener.localPort)
            val site = listener.accept().also(sockets::add)
            site.soTimeout = 5_000
            assertTrue(server.limiter.admit(loopback, client))
            val tunnel = thread { server.tunnel(client, client.getInputStream(), upstream) }

            phone.getOutputStream().write("question".toByteArray())
            phone.shutdownOutput()
            assertArrayEquals("question".toByteArray(), site.getInputStream().readBytes())
            site.getOutputStream().write("answer".toByteArray())
            site.close()
            assertArrayEquals("answer".toByteArray(), phone.getInputStream().readBytes())

            tunnel.join(5_000)
            assertFalse(tunnel.isAlive)
            assertEquals(8L, server.bytesUp.get())
            assertEquals(6L, server.bytesDown.get())
        }
    }

    @Test
    fun tunnelOfAPhoneThatLeft_endsWhenItsPlaceIsNeeded() {
        ServerSocket(0, 2, loopback).use { listener ->
            val phone = connect(to = listener.localPort)
            val client = listener.accept().also(sockets::add)
            val upstream = connect(to = listener.localPort)
            sockets.add(listener.accept())
            assertTrue(server.limiter.admit(loopback, client))
            val tunnel = thread { server.tunnel(client, client.getInputStream(), upstream) }

            // The phone is gone, but the site neither answers nor closes.
            phone.close()
            tunnel.join(300)
            assertTrue(tunnel.isAlive)

            // Its device fills the rest, then another one needs places.
            val other = InetAddress.getByName("127.0.0.2")
            repeat(ProxyServer.MAX_CONNECTIONS - 1) { assertTrue(server.limiter.admit(loopback, Socket())) }
            repeat(ProxyServer.MAX_CONNECTIONS / 2) { server.limiter.admit(other, Socket()) }
            tunnel.join(5_000)
            assertFalse(tunnel.isAlive)
        }
    }

    @Test
    fun aDeviceThatLeft_losesItsTunnel_evenWhileTheSiteKeepsSending() {
        ServerSocket(0, 2, loopback).use { listener ->
            connect(to = listener.localPort) // The phone: it never reads again.
            val client = listener.accept().also(sockets::add)
            val upstream = connect(to = listener.localPort)
            val site = listener.accept().also(sockets::add)
            val phone = InetAddress.getByName("192.168.49.37")
            assertTrue(server.limiter.admit(phone, client))
            server.devices.opened(phone, client)
            val tunnel = thread { server.tunnel(client, client.getInputStream(), upstream) }
            val sending = thread {
                try {
                    while (true) site.getOutputStream().write(ByteArray(64 * 1024))
                } catch (e: IOException) {
                    // The proxy closed its side.
                }
            }
            tunnel.join(300)
            assertTrue(tunnel.isAlive)

            server.deviceLeft(phone)
            tunnel.join(5_000)
            sending.join(5_000)
            assertFalse(tunnel.isAlive)
            assertFalse(sending.isAlive)
            assertFalse(phone in server.devices.present())
        }
    }

    @Test
    fun aPassingAcceptError_doesNotStopAccepting() {
        server.start(loopback)
        var failures = 2
        val flaky = object : ServerSocket(0, 5, loopback) {
            override fun accept(): Socket =
                if (failures-- > 0) throw IOException("Network is unreachable") else super.accept()
        }
        val loop = thread { server.acceptLoop(flaky) { it.use { client -> client.getOutputStream().write(5) } } }
        assertTrue(connect(to = flaky.localPort).isServed())

        // Closing the listener is what ends it.
        flaky.close()
        loop.join(5_000)
        assertFalse(loop.isAlive)
    }

    @Test
    fun rebind_acceptsAgain_butNotAfterStop() {
        server.start(loopback)
        server.rebind(loopback)
        assertTrue(connect().isServed())

        server.stop()
        assertThrows(IOException::class.java) { server.rebind(loopback) }
        assertThrows(IOException::class.java) { connect() }
    }
}
