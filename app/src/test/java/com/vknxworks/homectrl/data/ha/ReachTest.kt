package com.vknxworks.homectrl.data.ha

import kotlinx.coroutines.runBlocking
import okhttp3.Dns
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import kotlin.concurrent.thread

/** Finding a server with several addresses, with a stand-in on this computer: nothing goes over the network. */
class ReachTest {
    private val open = mutableListOf<AutoCloseable>()

    @After
    fun close() {
        open.forEach { runCatching { it.close() } }
        names = Dns.SYSTEM
        forgetConnections()
    }

    /** Listens but never accepts and its queue is full: a connection to it gets no answer, like a way that leads nowhere. */
    private fun dead(addr: String, port: Int) {
        val s = ServerSocket().also { open += it }
        s.bind(InetSocketAddress(addr, port), 1)
        repeat(8) { val c = Socket().also { open += it }; runCatching { c.connect(InetSocketAddress(addr, port), 200) } }
        val probe = Socket()
        assumeTrue(runCatching { probe.use { it.connect(InetSocketAddress(addr, port), 300) } }.isFailure)
    }

    private fun server(addr: String = "127.0.0.1", answer: (Socket) -> Unit = ::homeAssistant): Int {
        val s = ServerSocket(0, 50, InetAddress.getByName(addr)).also { open += it }
        thread(isDaemon = true) {
            while (!s.isClosed) {
                val c = runCatching { s.accept() }.getOrNull() ?: break
                open += c
                thread(isDaemon = true) { runCatching { answer(c) }; runCatching { c.close() } }
            }
        }
        return s.localPort
    }

    private fun request(c: Socket) {
        val r = c.getInputStream().bufferedReader()
        while (!r.readLine().isNullOrEmpty()) Unit
    }

    private fun homeAssistant(c: Socket) {
        request(c)
        val b = "{\"providers\":[{\"type\":\"homeassistant\"}]}"
        c.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Length: ${b.length}\r\n\r\n$b".toByteArray())
    }

    private fun lookup(vararg a: String) {
        names = object : Dns { override fun lookup(hostname: String) = a.map(InetAddress::getByName) }
        forgetConnections()
    }

    private fun session(port: Int, scheme: String = "http") = Session(Server("a", "A", "", "$scheme://ha.test:$port"), null, null)

    private fun failure(s: Session) = runBlocking { ApiError.from(runCatching { s.connect() }.exceptionOrNull()!!) }

    @Test
    fun deadAddressesDontHoldUpTheOneThatAnswers() {
        val port = server()
        dead("127.0.0.2", port)
        dead("127.0.0.3", port)
        lookup("127.0.0.2", "127.0.0.3", "127.0.0.1")
        val s = session(port)
        val t = System.nanoTime()
        runBlocking { s.connect() }
        val ms = (System.nanoTime() - t) / 1_000_000
        // One after the other this took 15 seconds and ended in "Network error".
        assertTrue("$ms ms", ms < 5_000)
        assertEquals(null, s.trouble())
    }

    /** Accepts and never says a word, on [port] of another local address. */
    private fun silent(addr: String, port: Int) {
        val s = ServerSocket(port, 50, InetAddress.getByName(addr)).also { open += it }
        thread(isDaemon = true) { while (!s.isClosed) open += runCatching { s.accept() }.getOrNull() ?: break }
    }

    @Test
    fun anAddressThatAcceptsAndStaysSilentGoesLast() {
        val port = server()
        silent("127.0.0.2", port)
        lookup("127.0.0.2", "127.0.0.1")
        val s = session(port)
        assertEquals(ApiError.NoAnswer, failure(s))
        // The next try starts with the other address, at once.
        val t = System.nanoTime()
        runBlocking { s.connect() }
        assertTrue((System.nanoTime() - t) / 1_000_000 < 3_000)
        // Until the network changes: then the order is the network's own again.
        forgetConnections()
        s.resetBase()
        assertEquals(ApiError.NoAnswer, failure(s))
    }

    @Test
    fun theOnlyAddressIsNeverLeftOut() {
        val d = com.vknxworks.homectrl.data.net.SilentLast { object : Dns { override fun lookup(hostname: String) = listOf("127.0.0.2", "127.0.0.3", "127.0.0.1").map(InetAddress::getByName) } }
        fun order() = d.lookup("ha.test").map { it.hostAddress }
        d.wasSilent(InetAddress.getByName("127.0.0.2"))
        assertEquals(listOf("127.0.0.3", "127.0.0.1", "127.0.0.2"), order())
        d.wasSilent(InetAddress.getByName("127.0.0.3"))
        d.wasSilent(InetAddress.getByName("127.0.0.1"))
        assertEquals(listOf("127.0.0.2", "127.0.0.3", "127.0.0.1"), order())
        d.forget()
        assertEquals(listOf("127.0.0.2", "127.0.0.3", "127.0.0.1"), order())
    }

    @Test
    fun theNotificationSaysWhatNeedsYouFirst() {
        assertEquals(null, BackgroundTrouble.of(listOf(Status.Connected, Status.Connected)))
        assertEquals(BackgroundTrouble.NO_CONNECTION, BackgroundTrouble.of(listOf(Status.Connected, Status.Offline(ApiError.Timeout))))
        assertEquals(BackgroundTrouble.LOCKED, BackgroundTrouble.of(listOf(Status.Connecting, Status.Locked)))
        assertEquals(BackgroundTrouble.SIGNED_OUT, BackgroundTrouble.of(listOf(Status.Locked, Status.SignedOut)))
    }

    @Test
    fun ipv6Only() {
        assumeTrue(runCatching { ServerSocket(0, 1, InetAddress.getByName("::1")).close() }.isSuccess)
        val port = server("::1")
        lookup("::1")
        runBlocking { session(port).connect() }
    }

    @Test
    fun saysWhatHappened() {
        lookup("127.0.0.1")
        val cut = session(server { request(it) })
        assertEquals(ApiError.Closed, failure(cut))
        assertTrue(cut.trouble()!!, Regex("EOFException · \\d+\\.\\d s|IOException · .*s").containsMatchIn(cut.trouble()!!))
        assertEquals(ApiError.Closed, failure(session(server { it.setSoLinger(true, 0) })))
        assertEquals(ApiError.Closed, failure(session(server { it.getInputStream().read(ByteArray(50)) }, "https")))
        val free = ServerSocket(0).use { it.localPort }
        assertEquals(ApiError.Refused, failure(session(free)))
        assertTrue(ApiError.Closed.unreachable && ApiError.NoAnswer.unreachable && ApiError.NoRoute.unreachable && ApiError.Interrupted.unreachable)
    }

    @Test
    fun closedOnceIsTriedOnceMore() {
        lookup("127.0.0.1")
        var n = 0
        val s = session(server { if (++n == 1) request(it) else homeAssistant(it) })
        runBlocking { s.connect() }
        assertEquals(2, n)
        // Always closed: said after the second try, not tried on and on. (OkHttp repeats a request itself only on a connection used before.)
        n = 0
        assertEquals(ApiError.Closed, failure(session(server { n++; request(it) })))
        assertEquals(2, n)
    }

    @Test
    fun saysWhatKindOfAddressButNeverWhich() {
        fun kinds(vararg a: String) = com.vknxworks.homectrl.data.net.AddressKind.kinds(a.map(InetAddress::getByName)).map { (k, v6) -> "$k${if (v6) "6" else ""}" }
        assertEquals(listOf("HOME", "TAILSCALE", "PUBLIC"), kinds("10.0.0.2", "192.168.0.10", "100.64.0.9", "100.128.0.1", "198.51.100.7"))
        assertEquals(listOf("TAILSCALE6", "HOME6", "PUBLIC6", "THIS_PHONE"), kinds("fd7a:115c:a1e0::1", "fd00::1", "fe80::1", "2001:db8::1", "127.0.0.1"))
        lookup("127.0.0.1")
        val free = ServerSocket(0).use { it.localPort }
        val s = session(free)
        assertEquals(ApiError.Refused, failure(s))
        val line = s.trouble()!!
        assertTrue(line, line.startsWith("#") && "127.0.0.1" !in line && "ha.test" !in line && "ConnectException" in line)
    }

    @Test
    fun reachedButNoAnswerIsNotNetworkError() {
        lookup("127.0.0.1")
        val s = session(server { request(it); Thread.sleep(30_000) })
        assertEquals(ApiError.NoAnswer, failure(s))
        assertTrue(s.trouble()!!, s.trouble()!!.contains("1") && !s.trouble()!!.contains("ha.test"))
    }

    @Test
    fun noAddressAnswers() {
        val port = server()
        dead("127.0.0.2", port)
        lookup("127.0.0.2")
        assertEquals(ApiError.Timeout, failure(session(port)))
    }

    @Test
    fun aRefusedAddressSaysMoreThanOneWithoutARoute() {
        val e = java.net.ConnectException("Failed to connect to ha.test/[2001:db8::1]:443").apply { initCause(IOException("connect failed: ENETUNREACH (Network is unreachable)")) }
        assertEquals(ApiError.NoRoute, ApiError.from(e))
        e.addSuppressed(java.net.ConnectException("failed to connect: ECONNREFUSED (Connection refused)"))
        assertEquals(ApiError.Refused, ApiError.from(e))
        assertEquals(ApiError.Interrupted, ApiError.from(java.net.SocketException("Software caused connection abort")))
        assertEquals(ApiError.NoRoute, ApiError.from(java.net.NoRouteToHostException("No route to host")))
        assertEquals(ApiError.Timeout, ApiError.from(java.io.InterruptedIOException("timeout")))
    }

    @Test
    fun thePageDecidesOnlyWithOneAddress() {
        assertTrue(WebRules.pageDecides(1, ApiError.Timeout))
        assertTrue(WebRules.pageDecides(1, ApiError.Status(502, null)))
        assertTrue(!WebRules.pageDecides(2, ApiError.Timeout))
        assertTrue(!WebRules.pageDecides(1, ApiError.NotHomeAssistant))
        assertTrue(!WebRules.pageDecides(1, ApiError.PinMismatch))
        assertTrue(!WebRules.pageDecides(1, ApiError.UntrustedCertificate))
    }
}
