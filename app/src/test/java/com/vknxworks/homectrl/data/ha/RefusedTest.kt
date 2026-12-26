package com.vknxworks.homectrl.data.ha

import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.concurrent.thread

/** A sign-in the server refused goes out once, not again by itself. With a stand-in on this computer. */
class RefusedTest {
    private val open = mutableListOf<AutoCloseable>()

    /** Every request with a sign-in: its path. */
    private val asked = ConcurrentLinkedQueue<String>()
    @Volatile private var tokenAnswer = 400
    @Volatile private var tokenBody = "{\"error\":\"invalid_request\"}"

    @After
    fun close() {
        open.forEach { runCatching { it.close() } }
        forgetConnections()
    }

    private fun server(): Int {
        val s = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1")).also { open += it }
        thread(isDaemon = true) {
            while (!s.isClosed) {
                val c = runCatching { s.accept() }.getOrNull() ?: break
                open += c
                thread(isDaemon = true) { runCatching { answer(c) }; runCatching { c.close() } }
            }
        }
        return s.localPort
    }

    private fun answer(c: Socket) {
        val r = c.getInputStream().bufferedReader()
        val path = r.readLine().split(' ')[1]
        var signed = false
        var length = 0
        while (true) {
            val h = r.readLine()
            if (h.isNullOrEmpty()) break
            if (h.startsWith("Authorization:", true)) signed = true
            if (h.startsWith("Content-Length:", true)) length = h.substringAfter(':').trim().toInt()
        }
        repeat(length) { r.read() }
        val (code, body) = when {
            path == "/auth/token" -> { asked += path; tokenAnswer to if (tokenAnswer == 200) "{\"access_token\":\"new\",\"expires_in\":1800}" else tokenBody }
            signed -> { asked += path; 401 to "" }
            else -> 200 to "{\"providers\":[{\"type\":\"homeassistant\"}]}"
        }
        c.getOutputStream().write("HTTP/1.1 $code X\r\nConnection: close\r\nContent-Length: ${body.length}\r\n\r\n$body".toByteArray())
    }

    private fun why(block: suspend () -> Unit): Throwable? = runBlocking { runCatching { block() }.exceptionOrNull() }

    @Test
    fun aRefusedRenewalGoesOutOnce() {
        val refused = Refused()
        val s = Server(id = "a", externalUrl = "http://127.0.0.1:${server()}")
        val old = Tokens("old", "renew", 1)
        fun session(t: Tokens = old) = Session(s, t, null, refused)
        val first = session()
        assertEquals(ApiError.SignedOut, why { first.getJson("api/states/light.one") })
        assertEquals(ApiError.SignedOut, why { first.getJson("api/states/light.one") })
        // A session made anew after a network change or an unlock.
        assertEquals(ApiError.SignedOut, why { session().getJson("api/states/light.one") })
        assertEquals(listOf("/auth/token"), asked.toList())
        // "Reload page": once more.
        refused.forget("a")
        assertEquals(ApiError.SignedOut, why { session().getJson("api/states/light.one") })
        assertEquals(ApiError.SignedOut, why { session().getJson("api/states/light.one") })
        assertEquals(2, asked.size)
        // A new sign-in isn't held back by the old one.
        tokenAnswer = 200
        why { session(Tokens("old", "another", 1)).getJson("api/states/light.one") }
        assertTrue("/api/states/light.one" in asked)
    }

    /** Asks twice, the second time after a change of network: how often the sign-in went out, and why it failed first. */
    private fun twice(code: Int, body: String): Pair<Int, Throwable?> {
        asked.clear()
        tokenAnswer = code
        tokenBody = body
        val refused = Refused()
        val s = Server(id = "a", externalUrl = "http://127.0.0.1:${server()}")
        fun session() = Session(s, Tokens("old", "renew", 1), null, refused)
        val first = why { session().getJson("api/states") }
        why { session().getJson("api/states") }
        return asked.size to first
    }

    @Test
    fun onlyHomeAssistantsOwnRefusalCounts() {
        assertEquals(1 to ApiError.SignedOut, twice(400, "{\"error\":\"invalid_grant\"}"))
        assertEquals(1 to ApiError.SignedOut, twice(401, "{\"error\":\"invalid_request\"}"))
        // A page in between.
        for (code in listOf(400, 401, 403)) {
            assertEquals(2 to ApiError.NotHomeAssistant, twice(code, "<html>Sign in to the network</html>"))
            assertEquals(2 to ApiError.NotHomeAssistant, twice(code, ""))
            assertEquals(2 to ApiError.NotHomeAssistant, twice(code, "{\"message\":\"no\"}"))
        }
        // A user who may only sign in at home.
        assertEquals(2 to ApiError.SignedOut, twice(403, "{\"error\":\"access_denied\"}"))
        // The server has trouble.
        for (code in listOf(500, 502, 503)) assertEquals(2, twice(code, "{\"error\":\"invalid_grant\"}").first)
        assertEquals(2, twice(429, "").first)
    }

    @Test
    fun noConnectionIsNoRefusal() {
        val refused = Refused()
        val port = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1")).use { it.localPort }
        val s = Server(id = "a", externalUrl = "http://127.0.0.1:$port")
        fun session() = Session(s, Tokens("old", "renew", 1), null, refused)
        assertTrue((why { session().getJson("api/states") } as ApiError).unreachable)
        // The network is back, at the same address.
        ServerSocket(port, 50, InetAddress.getByName("127.0.0.1")).also { open += it }.let { l -> thread(isDaemon = true) { while (!l.isClosed) { val c = runCatching { l.accept() }.getOrNull() ?: break; runCatching { answer(c) }; runCatching { c.close() } } } }
        assertEquals(ApiError.SignedOut, why { session().getJson("api/states") })
        assertEquals(listOf("/auth/token"), asked.toList())
    }

    @Test
    fun atTheOtherAddressOnceToo() {
        val refused = Refused()
        val home = "http://127.0.0.1:${server()}"
        val away = "http://127.0.0.1:${server()}"
        fun at(url: String) = why { Session(Server(id = "a", externalUrl = url), Tokens("old", "renew", 1), null, refused).getJson("api/states") }
        repeat(3) { at(home); at(away) }
        assertEquals(2, asked.size)
    }

    @Test
    fun anOrdinaryRequestThatIsRefusedDoesNotCount() {
        val refused = Refused()
        val s = Server(id = "a", externalUrl = "http://127.0.0.1:${server()}")
        repeat(2) { assertEquals(ApiError.Unauthorized, why { Session(s, Tokens("long", "", 0), null, refused).getJson("api/states") }) }
        assertEquals(2, asked.size)
    }

    @Test
    fun onlyThatServerThatAddressAndThatSignIn() {
        val r = Refused()
        val t = Tokens("x", "", 0)
        r.note("a", "http://one/", t)
        assertTrue(r.stands("a", "http://one/", t))
        assertFalse(r.stands("a", "http://two/", t))
        assertFalse(r.stands("b", "http://one/", t))
        assertFalse(r.stands("a", "http://one/", Tokens("y", "", 0)))
        r.forget("a")
        assertFalse(r.stands("a", "http://one/", t))
    }

    /** The page asks for another token once Home Assistant has refused the one it had. */
    @Test
    fun aRefusedLongLivedTokenIsNotGivenToThePageAgain() {
        val refused = Refused()
        val home = Server(id = "a", externalUrl = "http://127.0.0.1:${server()}")
        val away = Server(id = "a", externalUrl = "http://127.0.0.1:${server()}")
        fun page(s: Server, force: Boolean, token: String = "long") = why {
            val session = Session(s, Tokens(token, "", 0), null, refused)
            session.connect()
            assertEquals(token, session.tokenForPage(force).first)
        }
        assertEquals(null, page(home, false))
        assertEquals(ApiError.SignedOut, page(home, true))
        // The page loaded anew after a network change, and back at this address later.
        assertEquals(ApiError.SignedOut, page(home, false))
        assertEquals(null, page(away, false))
        assertEquals(ApiError.SignedOut, page(away, true))
        assertEquals(ApiError.SignedOut, page(home, false))
        // A new sign-in, and "Reload page".
        assertEquals(null, page(home, false, "another"))
        refused.forget("a")
        assertEquals(null, page(home, false))
    }
}
