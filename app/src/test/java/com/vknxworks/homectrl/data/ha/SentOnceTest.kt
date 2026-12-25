package com.vknxworks.homectrl.data.ha

import com.vknxworks.homectrl.data.jo
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

/** A server that takes a change and ends the connection without an answer must have got it once, or a lamp goes on and off. */
class SentOnceTest {
    /** [sendOn]: it answers a change with a 302 to an address that says "ok" to anyone. */
    private class Hangup(sendOn: Boolean = false) {
        val taken = AtomicInteger()
        val server = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
        val url = "http://127.0.0.1:${server.localPort}"

        init {
            thread(isDaemon = true) {
                while (true) {
                    val c = runCatching { server.accept() }.getOrNull() ?: break
                    thread(isDaemon = true) {
                        runCatching {
                            val r = c.getInputStream().bufferedReader()
                            while (true) {
                                val head = generateSequence { r.readLine()?.ifEmpty { null } }.toList().ifEmpty { break }
                                if (head[0].startsWith("POST")) {
                                    repeat(head.first { it.startsWith("Content-Length: ") }.substringAfter(": ").toInt()) { r.read() }
                                    taken.incrementAndGet()
                                    if (!sendOn) break
                                    c.getOutputStream().write("HTTP/1.1 302 Found\r\nLocation: /elsewhere\r\nContent-Length: 0\r\n\r\n".toByteArray())
                                    continue
                                }
                                val body = if ("auth/providers" in head[0]) """[{"type":"homeassistant"}]""" else "{}"
                                c.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${body.length}\r\n\r\n$body".toByteArray())
                            }
                        }
                        runCatching { c.close() }
                    }
                }
            }
        }
    }

    private fun session(h: Hangup) = Session(Server(id = "m", externalUrl = h.url), Tokens("token", "", 0), null)

    private fun error(block: suspend () -> Unit) = runBlocking { runCatching { block() }.exceptionOrNull() }

    @Test fun aTapGoesOutOnce() {
        for (kept in listOf(false, true)) {
            val h = Hangup()
            val s = session(h)
            if (kept) runBlocking { (1..3).map { async { s.getJson("api/config") } }.awaitAll() }
            assertEquals(ApiError.MaybeDone, error { s.postJson("api/services/light/toggle", jo("entity_id" to "light.kitchen")) })
            assertEquals(1, h.taken.get())
            h.server.close()
        }
    }

    @Test fun aChangeThatIsSentOnIsNotDone() {
        val first = Hangup(sendOn = true); val second = Hangup()
        val s = session(first)
        assertEquals(ApiError.ChangeRedirected("127.0.0.1"), error { s.postJson("api/services/light/toggle", jo("entity_id" to "light.kitchen")) })
        assertEquals(1, first.taken.getAndSet(0))
        val reg = Registration("hook", "", second.url + "/cloud", "", "dev")
        assertEquals(ApiError.ChangeRedirected("127.0.0.1"), error { Rest.webhook(s, reg, "fire_event", jo("event_type" to "test")) })
        assertEquals(1, first.taken.get())
        assertEquals(0, second.taken.get())
        assertEquals(null, error { s.getJson("api/config") })
        first.server.close(); second.server.close()
    }

    @Test fun aWebhookDoesNotGoToTheSecondAddressAsWell() {
        val first = Hangup(); val second = Hangup()
        val reg = Registration("hook", "", second.url + "/cloud", "", "dev")
        assertEquals(ApiError.MaybeDone, error { Rest.webhook(session(first), reg, "fire_event", jo("event_type" to "test")) })
        assertEquals(1, first.taken.get())
        assertEquals(0, second.taken.get())
        first.server.close(); second.server.close()
    }
}
