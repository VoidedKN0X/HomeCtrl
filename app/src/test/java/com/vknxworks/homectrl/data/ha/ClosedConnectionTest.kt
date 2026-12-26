package com.vknxworks.homectrl.data.ha

import com.vknxworks.homectrl.data.jo
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread

/** A server that ends a connection after half a second without a request, as many do after a few. */
class ClosedConnectionTest {
    private val taken = CopyOnWriteArrayList<String>()

    private fun serve(server: ServerSocket) = thread(isDaemon = true) {
        while (true) {
            val c = runCatching { server.accept() }.getOrNull() ?: break
            c.soTimeout = 500
            thread(isDaemon = true) {
                runCatching {
                    val input = c.getInputStream()
                    while (true) {
                        val head = StringBuilder()
                        while (!head.endsWith("\r\n\r\n")) { val b = input.read(); if (b < 0) return@runCatching; head.append(b.toChar()) }
                        var left = Regex("(?i)content-length: (\\d+)").find(head)?.groupValues?.get(1)?.toInt() ?: 0
                        while (left-- > 0) input.read()
                        taken += head.substring(0, head.indexOf(" HTTP/"))
                        val answer = if ("auth/providers" in head) """[{"type":"homeassistant"}]""" else "{}"
                        c.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${answer.length}\r\n\r\n$answer".toByteArray())
                    }
                }
                runCatching { c.close() }
            }
        }
    }

    @Test fun aChangeAfterAPauseArrivesOnce() = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1")).use { server ->
        serve(server)
        val url = "http://127.0.0.1:${server.localPort}"
        val s = Session(Server(id = "m", externalUrl = url), Tokens("token", "", 0), null)
        runBlocking {
            val changes = listOf<Pair<String, suspend () -> Unit>>(
                "/api/services/light/toggle" to { s.postJson("api/services/light/toggle", jo("entity_id" to "light.kitchen")) },
                "/api/webhook/x" to { s.postPlain("$url/api/webhook/x", jo("type" to "fire_event")) },
            )
            for ((path, change) in changes) {
                s.getJson("api/config")
                Thread.sleep(1200)
                taken.clear()
                change()
                assertEquals(listOf("POST $path"), taken)
            }
        }
    }
}
