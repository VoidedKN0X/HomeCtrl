package com.vknxworks.homectrl.data.ha

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import okhttp3.Request
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.DataInputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.KeyStore
import java.security.MessageDigest
import java.util.Base64
import java.util.concurrent.CopyOnWriteArrayList
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import kotlin.concurrent.thread

/**
 * Redirects, trusted certificates and the live connection on the wire, with stand-ins on this computer. The two
 * certificates are made anew for each run (with the JDK's keytool) and belong to no server.
 */
class WireTest {
    private val open = CopyOnWriteArrayList<AutoCloseable>()
    private val seen = CopyOnWriteArrayList<String>()
    private val scope = CoroutineScope(Dispatchers.IO + Job())
    private val good = "HTTP/1.1 200 OK\r\nContent-Length: 38\r\n\r\n{\"providers\":[{\"type\":\"homeassistant\"}]}".replace("38", "40")

    @After
    fun close() {
        scope.cancel()
        open.forEach { runCatching { it.close() } }
        names = okhttp3.Dns.SYSTEM
        forgetConnections()
    }

    private fun store(name: String) = KeyStore.getInstance("PKCS12").apply { certs.getValue(name).inputStream().use { load(it, "test-only".toCharArray()) } }

    private fun pin(name: String) = Tls.sha256(store(name).getCertificate("s").encoded)

    /** [answer] gets the request's lines; its own label goes into [seen] with each request. */
    private fun server(label: String, cert: String? = null, answer: (Socket, List<String>) -> Unit): Int {
        val s: ServerSocket = if (cert == null) ServerSocket(0, 50, InetAddress.getByName("127.0.0.1")) else {
            val k = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply { init(store(cert), "test-only".toCharArray()) }
            SSLContext.getInstance("TLS").apply { init(k.keyManagers, null, null) }.serverSocketFactory.createServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
        }
        open += s
        thread(isDaemon = true) {
            while (!s.isClosed) {
                val c = runCatching { s.accept() }.getOrNull() ?: break
                open += c
                thread(isDaemon = true) {
                    runCatching {
                        val i = c.getInputStream()
                        val sb = StringBuilder()
                        while (!sb.endsWith("\r\n\r\n")) sb.append(i.read().also { check(it >= 0) }.toChar())
                        val lines = sb.trim().lines()
                        seen += "$label ${lines[0].substringBeforeLast(' ')}" + if (lines.any { it.startsWith("Authorization", true) }) " token" else ""
                        answer(c, lines)
                    }
                    runCatching { c.close() }
                }
            }
        }
        return s.localPort
    }

    private fun Socket.say(t: String) = getOutputStream().write(t.toByteArray())

    private fun session(url: String, pins: Map<String, String> = emptyMap()) = Session(Server("a", "A", url, "", pins), Tokens("secret-token", "", 0), null)

    private fun why(b: suspend () -> Unit): ApiError? = runBlocking { runCatching { b() }.exceptionOrNull()?.let { ApiError.from(it) } }

    @Test
    fun aRedirectToAnotherServerIsRefusedAndGetsNothing() {
        val other = server("other") { c, _ -> c.say(good) }
        val own = server("own") { c, l ->
            if ("/api/config" in l[0]) c.say("HTTP/1.1 302 F\r\nLocation: http://127.0.0.1:$other/api/config\r\nContent-Length: 0\r\n\r\n")
            else if ("/api/moved" in l[0]) c.say("HTTP/1.1 302 F\r\nLocation: /api/here\r\nContent-Length: 0\r\nConnection: close\r\n\r\n")
            else c.say(good)
        }
        val s = session("http://127.0.0.1:$own")
        assertEquals(ApiError.RedirectRefused("127.0.0.1"), why { Rest.config(s) })
        assertTrue(seen.toString(), seen.any { it == "own GET /api/config token" } && seen.none { it.startsWith("other") })
        // Within the server it is followed.
        httpClient(null).newCall(Request.Builder().url("http://127.0.0.1:$own/api/moved").build()).execute().use { assertEquals(200, it.code) }
        assertTrue(seen.any { it == "own GET /api/here" })
    }

    @Test
    fun aRedirectOfTheCheckIsRefusedToo() {
        val other = server("other") { c, _ -> c.say(good) }
        val own = server("own") { c, _ -> c.say("HTTP/1.1 302 F\r\nLocation: http://127.0.0.1:$other/auth/providers\r\nContent-Length: 0\r\n\r\n") }
        assertEquals(ApiError.RedirectRefused("127.0.0.1"), why { session("http://127.0.0.1:$own").connect() })
        assertTrue(seen.none { it.startsWith("other") })
    }

    @Test
    fun onlyTheConfirmedCertificateIsTrusted() {
        val port = server("own", "A") { c, _ -> c.say(good) }
        val url = "https://127.0.0.1:$port"
        val key = "127.0.0.1:$port"
        assertEquals(ApiError.UntrustedCertificate, why { session(url).connect() })
        assertEquals(ApiError.PinMismatch, why { session(url, mapOf(key to pin("B"))).connect() })
        assertEquals(pin("A"), Tls.fetchCert(url).sha256)
        assertTrue("asked before the certificate was trusted: $seen", seen.isEmpty())
        // Confirmed: also for an address its certificate doesn't name.
        assertEquals(null, why { session(url, mapOf(key to pin("A"))).connect() })
        assertEquals(listOf("own GET /auth/providers"), seen.toList())
    }

    @Test
    fun aSilentAddressDuringTheHandshakeGoesLast() {
        val port = server("own", "A") { c, _ -> c.say(good) }
        val mute = ServerSocket(port, 50, InetAddress.getByName("127.0.0.2")).also { open += it }
        thread(isDaemon = true) { while (!mute.isClosed) open += runCatching { mute.accept() }.getOrNull() ?: break }
        names = object : okhttp3.Dns { override fun lookup(hostname: String) = listOf("127.0.0.2", "127.0.0.1").map(InetAddress::getByName) }
        forgetConnections()
        val s = session("https://ha.test:$port", mapOf("ha.test:$port" to pin("A")))
        assertEquals(ApiError.NoAnswer, why { s.connect() })
        assertTrue(seen.isEmpty())
        val t = System.nanoTime()
        assertEquals(null, why { s.connect() })
        assertTrue((System.nanoTime() - t) / 1_000_000 < 3_000)
    }

    /** One connection of the stand-in's WebSocket: what the app sent, and how it ended. */
    private inner class Live(val socket: Socket) {
        val sent = CopyOnWriteArrayList<String>()
        @Volatile var closeCode = 0
        @Volatile var ended = false
        fun frame(op: Int, b: ByteArray) = synchronized(this) {
            socket.getOutputStream().write(byteArrayOf((0x80 or op).toByte()) + (if (b.size < 126) byteArrayOf(b.size.toByte()) else byteArrayOf(126, (b.size shr 8).toByte(), b.size.toByte())) + b)
        }
        fun run(key: String) {
            val accept = Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-1").digest((key + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").toByteArray()))
            socket.say("HTTP/1.1 101 S\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: $accept\r\n\r\n")
            frame(1, """{"type":"auth_required"}""".toByteArray())
            val i = DataInputStream(socket.getInputStream())
            try {
                while (true) {
                    val op = i.readUnsignedByte() and 15
                    var n = i.readUnsignedByte() and 127
                    if (n == 126) n = i.readUnsignedShort()
                    val mask = ByteArray(4).also(i::readFully)
                    val b = ByteArray(n).also(i::readFully)
                    for (k in b.indices) b[k] = (b[k].toInt() xor mask[k % 4].toInt()).toByte()
                    when (op) {
                        8 -> { closeCode = ((b[0].toInt() and 255) shl 8) or (b[1].toInt() and 255); frame(8, b); return }
                        10 -> sent += "pong ${String(b)}"
                        1 -> {
                            val t = String(b)
                            sent += t
                            if ("\"auth\"" in t) frame(1, """{"type":"auth_ok","ha_version":"2026.12.0"}""".toByteArray())
                            else Regex("\"id\":(\\d+)").find(t)?.let { frame(1, """{"id":${it.groupValues[1]},"type":"result","success":true,"result":null}""".toByteArray()) }
                        }
                    }
                }
            } finally { ended = true }
        }
    }

    private fun until(what: String, ms: Long = 8_000, ok: () -> Boolean) {
        val end = System.currentTimeMillis() + ms
        while (!ok()) { assertTrue("not in time: $what", System.currentTimeMillis() < end); Thread.sleep(20) }
    }

    @Test
    fun liveConnectionPingsClosesAndComesBack() {
        val lives = CopyOnWriteArrayList<Live>()
        val port = server("own", "A") { c, l ->
            if ("/api/websocket" in l[0]) Live(c).also { lives += it }.run(l.first { it.startsWith("Sec-WebSocket-Key", true) }.substringAfter(':').trim())
            else c.say(good)
        }
        val s = session("https://127.0.0.1:$port", mapOf("127.0.0.1:$port" to pin("A")))
        val conn = Conn("a", { s }, { _, _ -> }, { _, _ -> }, scope)
        conn.start()
        until("connected") { conn.connected }
        assertEquals(1, lives.size)
        assertTrue(lives[0].sent[0].contains("secret-token"))
        // The server's ping is answered.
        lives[0].frame(9, "hi".toByteArray())
        until("pong") { "pong hi" in lives[0].sent }
        // The line is cut: it comes back by itself.
        lives[0].socket.close()
        until("back after a cut") { lives.size == 2 && conn.connected }
        // The server says goodbye properly.
        lives[1].frame(8, byteArrayOf(3, 0xE9.toByte()))
        until("back after a goodbye") { lives.size == 3 && conn.connected }
        until("its goodbye answered") { lives[1].closeCode == 1000 }
        // Another network: at once on a new connection, the old one is closed.
        conn.reconnect()
        until("back after a network change", 2_000) { lives.size == 4 && conn.connected }
        until("old one closed") { lives[2].closeCode == 1000 }
        conn.stop()
        until("closed") { lives[3].closeCode == 1000 }
        Thread.sleep(2_500)
        assertEquals("nothing opened after the stop", 4, lives.size)
        assertFalse(conn.connected)
    }

    private companion object {
        val certs: Map<String, java.io.File> by lazy {
            val dir = java.nio.file.Files.createTempDirectory("wiretest").toFile()
            listOf("A", "B").associateWith { n ->
                val f = java.io.File(dir, "$n.p12")
                val p = ProcessBuilder(System.getProperty("java.home") + "/bin/keytool", "-genkeypair", "-alias", "s", "-keyalg", "EC", "-groupname", "secp256r1", "-validity", "30",
                    "-dname", "CN=ha-$n.example.org", "-storetype", "PKCS12", "-keystore", f.path, "-storepass", "test-only", "-keypass", "test-only")
                    .redirectErrorStream(true).start()
                p.outputStream.close()
                val said = p.inputStream.bufferedReader().readText()
                check(p.waitFor() == 0) { said }
                f.deleteOnExit()
                dir.deleteOnExit()
                f
            }
        }
    }
}
