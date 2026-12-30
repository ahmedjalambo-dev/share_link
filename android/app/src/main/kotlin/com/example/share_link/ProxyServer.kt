package com.example.share_link

import android.net.Network
import android.util.Log
import java.io.BufferedInputStream
import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.FutureTask
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * Proxy on a single port. The first byte picks the protocol:
 * - 0x05 → SOCKS5 ([Socks5Handler]): CONNECT and UDP ASSOCIATE, e.g. Telegram's own proxy setting.
 * - anything else → HTTP ([HttpProxyHandler]): plain requests and CONNECT, for a manual Wi-Fi proxy.
 *
 * One thread per client plus one pump thread per tunnel; [ConnectionLimiter] caps the clients.
 * Outgoing sockets and DNS go through the network returned by [upstreamNetwork] (Phone A's Wi-Fi).
 */
class ProxyServer(
    private val port: Int,
    internal val upstreamNetwork: () -> Network?,
    /** DNS server of the Wi-Fi network; UDP DNS queries from clients are redirected to it. */
    internal val upstreamDns: () -> InetAddress? = { null },
    /** Replaced in tests, to act like Android when it can't create another thread. */
    newThread: (Runnable) -> Thread = { Thread(it) },
) {
    val activeConnections = AtomicInteger()
    val bytesUp = AtomicLong()
    val bytesDown = AtomicLong()

    /** Per-client traffic and blocking, for the devices list. */
    internal val devices = DeviceRegistry(::isThisPhone)

    private val threadCounter = AtomicInteger()
    private val executor: ExecutorService = Executors.newCachedThreadPool { runnable ->
        newThread(runnable).apply {
            name = "proxy-${threadCounter.incrementAndGet()}"
            isDaemon = true
        }
    }

    internal val limiter = ConnectionLimiter(MAX_CONNECTIONS)

    /** Everything still open, so [stop] can unblock every thread at once. */
    private val openSockets: MutableSet<Socket> = ConcurrentHashMap.newKeySet()
    internal val openDatagrams: MutableSet<DatagramSocket> = ConcurrentHashMap.newKeySet()

    /**
     * What depends on the current upstream Wi-Fi network: outgoing TCP sockets and UDP sessions.
     * [resetUpstream] closes them all when that network changes.
     */
    private val upstreamConnections: MutableSet<Closeable> = ConcurrentHashMap.newKeySet()

    private val http = HttpProxyHandler(this)
    private val socks = Socks5Handler(this)

    @Volatile
    private var serverSocket: ServerSocket? = null

    /** A fixed-target port from [startTcpRelay], remembered so [rebind] can reopen it. */
    private data class Relay(val listenPort: Int, val targetHost: String, val targetPort: Int)

    private val relays = CopyOnWriteArrayList<Relay>()

    /** Extra listeners from [startTcpRelay] (e.g. the WhatsApp proxy ports). */
    private val relayServers: MutableSet<ServerSocket> = ConcurrentHashMap.newKeySet()

    @Volatile
    private var running = false

    /** Binds to [bindAddress]:[port] and starts accepting. Throws if that fails. */
    @Throws(IOException::class)
    fun start(bindAddress: InetAddress) {
        val server = bindServer(bindAddress, port)
        serverSocket = server
        running = true
        listen(server, ::handleClient)
        Log.i(TAG, "Proxy listening on ${bindAddress.hostAddress}:$port")
    }

    /**
     * Also listens on [listenPort] and pipes every connection, unchanged, to the fixed
     * [targetHost]:[targetPort] over Wi-Fi. Only that target is reachable, so it isn't an open
     * relay. Call after [start]; throws if the port can't be bound.
     */
    @Throws(IOException::class)
    fun startTcpRelay(bindAddress: InetAddress, listenPort: Int, targetHost: String, targetPort: Int) {
        val relay = Relay(listenPort, targetHost, targetPort)
        listenRelay(bindAddress, relay)
        relays.add(relay)
    }

    /**
     * Listens again on [bindAddress] after Android recreated the Wi-Fi Direct group. Counters,
     * devices and blocks are kept. Throws if the proxy port can't be bound (yet).
     */
    @Throws(IOException::class)
    fun rebind(bindAddress: InetAddress) {
        // The old listener holds the same address and port, so it has to go first.
        closeQuietly(serverSocket)
        serverSocket = null
        val server = bindServer(bindAddress, port)
        serverSocket = server
        listen(server, ::handleClient)
        relayServers.forEach(::closeQuietly)
        relayServers.clear()
        for (relay in relays) {
            try {
                listenRelay(bindAddress, relay)
            } catch (e: IOException) {
                Log.w(TAG, "Relay port ${relay.listenPort} not reopened: ${e.message}")
            }
        }
        Log.i(TAG, "Proxy listening again on ${bindAddress.hostAddress}:$port")
    }

    private fun listenRelay(bindAddress: InetAddress, relay: Relay) {
        val server = bindServer(bindAddress, relay.listenPort)
        relayServers.add(server)
        listen(server) { client -> handleRelay(client, relay.targetHost, relay.targetPort) }
        Log.i(TAG, "Relay ${bindAddress.hostAddress}:${relay.listenPort} → ${relay.targetHost}:${relay.targetPort}")
    }

    private fun bindServer(bindAddress: InetAddress, listenPort: Int): ServerSocket {
        val server = ServerSocket()
        try {
            server.reuseAddress = true
            server.bind(InetSocketAddress(bindAddress, listenPort), BACKLOG)
        } catch (e: IOException) {
            closeQuietly(server)
            throw e
        }
        return server
    }

    fun stop() {
        running = false
        closeQuietly(serverSocket)
        serverSocket = null
        relayServers.forEach(::closeQuietly)
        relayServers.clear()
        openSockets.forEach(::closeQuietly)
        openSockets.clear()
        openDatagrams.forEach(::closeQuietly)
        openDatagrams.clear()
        upstreamConnections.clear()
        executor.shutdownNow()
        Log.i(TAG, "Proxy stopped")
    }

    /**
     * Closes every connection going out through the Wi-Fi, after that network dropped or came
     * back. Otherwise clients keep waiting on dead connections for minutes; this way their apps
     * reconnect at once, through the current network. Returns how many were closed.
     */
    fun resetUpstream(): Int {
        val connections = upstreamConnections.toList()
        upstreamConnections.clear()
        connections.forEach(::closeQuietly)
        return connections.size
    }

    /**
     * [address] left the network. Closes what it left open: while sites keep sending to it, Linux
     * would keep trying to deliver that for some 15 minutes.
     */
    internal fun deviceLeft(address: InetAddress) {
        devices.markLeft(address)
        val closed = limiter.closeAll(address)
        Log.i(TAG, "${address.hostAddress} left the network: closed $closed connections")
    }

    /** Tracks [connection] until [untrackUpstream], so [resetUpstream] can close it. */
    internal fun trackUpstream(connection: Closeable) {
        upstreamConnections.add(connection)
    }

    internal fun untrackUpstream(connection: Closeable) {
        upstreamConnections.remove(connection)
    }

    /**
     * Runs [task] on a proxy thread. False if it can't: after [stop], or when Android has no room
     * for another thread, which must only cost that one connection and not the whole app.
     */
    internal fun launch(task: Runnable): Boolean = try {
        executor.execute(task)
        true
    } catch (e: RejectedExecutionException) {
        false
    } catch (e: OutOfMemoryError) {
        // What Thread.start() throws when pthread_create fails.
        Log.w(TAG, "No thread for a connection: ${e.message}")
        false
    }

    /** Accepts connections on [server] in the background. Closes it and throws if that can't start. */
    private fun listen(server: ServerSocket, handler: (Socket) -> Unit) {
        if (launch { acceptLoop(server, handler) }) return
        closeQuietly(server)
        throw IOException("No thread to accept connections")
    }

    /** Internal for ProxyServerTest. */
    internal fun acceptLoop(server: ServerSocket, handler: (Socket) -> Unit) {
        while (running) {
            val client = try {
                server.accept()
            } catch (e: IOException) {
                // Closed by [stop] or [rebind].
                if (!running || server.isClosed) break
                // Linux also reports passing network errors here (accept(2)); the listener is fine.
                Log.w(TAG, "accept failed, trying again", e)
                try {
                    Thread.sleep(ACCEPT_RETRY_MS)
                } catch (e: InterruptedException) {
                    break
                }
                continue
            }
            val address = client.inetAddress
            if (devices.isBlocked(address)) {
                devices.touch(address)
                closeQuietly(client)
                continue
            }
            if (!limiter.admit(address, client)) {
                closeQuietly(client)
                continue
            }
            val started = launch {
                try {
                    handler(client)
                } finally {
                    limiter.release(client)
                }
            }
            if (!started) {
                closeQuietly(client)
                limiter.release(client)
            }
        }
    }

    /** One relay connection: no protocol, just bytes both ways to the fixed target. */
    private fun handleRelay(client: Socket, targetHost: String, targetPort: Int) {
        activeConnections.incrementAndGet()
        openSockets.add(client)
        devices.opened(client.inetAddress, client)
        try {
            client.tcpNoDelay = true
            val upstream = connectUpstream(targetHost, targetPort)
            try {
                tunnel(client, client.getInputStream(), upstream)
            } finally {
                release(upstream)
            }
        } catch (e: IOException) {
            Log.d(TAG, "Relay to $targetHost:$targetPort failed: ${e.message}")
        } catch (e: Exception) {
            Log.w(TAG, "Unexpected relay error", e)
        } finally {
            release(client)
            devices.closed(client.inetAddress, client)
            activeConnections.decrementAndGet()
        }
    }

    private fun handleClient(client: Socket) {
        activeConnections.incrementAndGet()
        openSockets.add(client)
        devices.opened(client.inetAddress, client)
        try {
            client.soTimeout = HEADER_TIMEOUT_MS
            client.tcpNoDelay = true
            val input = BufferedInputStream(client.getInputStream())
            input.mark(1)
            val first = input.read()
            if (first < 0) return
            input.reset()
            if (first == SOCKS_VERSION) socks.handle(client, input) else http.handle(client, input)
        } catch (e: IOException) {
            // Timeouts, resets and closes are normal for a proxy.
        } catch (e: Exception) {
            Log.w(TAG, "Unexpected proxy error", e)
        } finally {
            release(client)
            devices.closed(client.inetAddress, client)
            activeConnections.decrementAndGet()
        }
    }

    /** Counts bytes sent from [client] to the internet, in total and for that device. */
    internal fun countUp(client: InetAddress, bytes: Long) {
        bytesUp.addAndGet(bytes)
        devices.countUp(client, bytes)
    }

    /** Counts bytes sent from the internet to [client], in total and for that device. */
    internal fun countDown(client: InetAddress, bytes: Long) {
        bytesDown.addAndGet(bytes)
        devices.countDown(client, bytes)
    }

    /** An address of this phone itself (e.g. its own 192.168.49.1), not another device. */
    private fun isThisPhone(address: InetAddress): Boolean = try {
        address.isLoopbackAddress || address.isAnyLocalAddress || NetworkInterface.getByInetAddress(address) != null
    } catch (e: IOException) {
        false
    }

    /** Opens a TCP connection over Wi-Fi; the caller must [release] it. */
    internal fun connectUpstream(host: String, targetPort: Int): Socket {
        val network = upstreamNetwork() ?: throw IOException("Wi-Fi network unavailable")
        val addresses = network.getAllByName(host)
        var lastError: IOException? = null
        for (address in addresses) {
            // Don't let clients reach services on this phone itself (any of its addresses).
            if (isThisPhone(address)) {
                throw IOException("Blocked address $address")
            }
            val socket = Socket()
            try {
                network.bindSocket(socket)
                socket.tcpNoDelay = true
                socket.connect(InetSocketAddress(address, targetPort), CONNECT_TIMEOUT_MS)
                openSockets.add(socket)
                trackUpstream(socket)
                return socket
            } catch (e: IOException) {
                closeQuietly(socket)
                lastError = e
            }
        }
        throw lastError ?: UnknownHostException(host)
    }

    internal fun release(socket: Socket) {
        closeQuietly(socket)
        openSockets.remove(socket)
        untrackUpstream(socket)
    }

    /**
     * Pipes bytes both ways until the server finishes. Client EOF half-closes the upstream so the
     * response can still arrive; server EOF ends the whole tunnel.
     */
    internal fun tunnel(client: Socket, clientIn: InputStream, upstream: Socket) {
        val lastActivity = AtomicLong(System.currentTimeMillis())
        val address = client.inetAddress
        limiter.attach(client, upstream)
        client.soTimeout = READ_TIMEOUT_MS
        upstream.soTimeout = READ_TIMEOUT_MS

        val downstream = FutureTask(Runnable {
            try {
                pipe(upstream.getInputStream(), client.getOutputStream(), lastActivity) {
                    countDown(address, it)
                    limiter.touch(client)
                }
            } catch (e: IOException) {
                // Connection ended.
            } finally {
                closeQuietly(client)
                closeQuietly(upstream)
            }
        }, Unit)
        if (!launch(downstream)) throw IOException("No thread for the tunnel")
        try {
            pipe(clientIn, upstream.getOutputStream(), lastActivity) {
                countUp(address, it)
                limiter.touch(client)
            }
            if (!upstream.isClosed) upstream.shutdownOutput()
            downstream.get()
        } catch (e: Exception) {
            downstream.cancel(true)
        }
    }

    private fun pipe(input: InputStream, output: OutputStream, lastActivity: AtomicLong, count: (Long) -> Unit) {
        val buffer = ByteArray(BUFFER_SIZE)
        while (true) {
            val read = try {
                input.read(buffer)
            } catch (e: SocketTimeoutException) {
                // Only give up when *both* directions have been idle (e.g. a long download has no upload).
                if (System.currentTimeMillis() - lastActivity.get() < IDLE_TIMEOUT_MS) continue
                throw e
            }
            if (read < 0) return
            output.write(buffer, 0, read)
            count(read.toLong())
            lastActivity.set(System.currentTimeMillis())
        }
    }

    companion object {
        private const val BACKLOG = 128
        internal const val MAX_CONNECTIONS = 256
        private const val ACCEPT_RETRY_MS = 200L
        private const val BUFFER_SIZE = 32 * 1024
        private const val CONNECT_TIMEOUT_MS = 15_000
        private const val HEADER_TIMEOUT_MS = 30_000
        internal const val READ_TIMEOUT_MS = 60_000
        private const val IDLE_TIMEOUT_MS = 5 * 60_000L
    }
}
