package com.vknxworks.homectrl.data.ha

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WebRulesTest {
    private val server = Server(id = "s", internalUrl = "http://homeassistant.local:8123", externalUrl = "https://ha.example.com")
    private val o = WebRules.origins(server)

    @Test
    fun origins() {
        assertEquals(setOf("http://homeassistant.local:8123", "https://ha.example.com:443"), o)
        assertEquals("https://ha.example.com:443", WebRules.origin("HTTPS://HA.Example.com/lovelace/0?x=1#y"))
        assertEquals("http://[fd00::1]:8123", WebRules.origin("http://[fd00::1]:8123/"))
        assertNull(WebRules.origin("file:///etc/passwd"))
        assertNull(WebRules.origin("https://ha.example.com@evil.example/"))
        assertNull(WebRules.origin("javascript:alert(1)"))
        assertEquals("https://ha.example.com", WebRules.bridgeRule("https://ha.example.com:443"))
        assertEquals("http://homeassistant.local:8123", WebRules.bridgeRule("http://homeassistant.local:8123"))
        assertEquals("https://ha.example.com:8443", WebRules.bridgeRule("https://ha.example.com:8443"))
    }

    @Test
    fun onlyTheServerFillsThePage() {
        assertEquals(WebRules.Main.SERVER, WebRules.main("https://ha.example.com/config/dashboard", o))
        assertEquals(WebRules.Main.SERVER, WebRules.main("http://homeassistant.local:8123/?external_auth=1", o))
        // Another port, another scheme, a look-alike name or a name in the user part is another website.
        assertEquals(WebRules.Main.BROWSER, WebRules.main("https://ha.example.com:8443/", o))
        assertEquals(WebRules.Main.BROWSER, WebRules.main("http://ha.example.com/", o))
        assertEquals(WebRules.Main.BROWSER, WebRules.main("https://ha.example.com.evil.example/", o))
        assertEquals(WebRules.Main.BROWSER, WebRules.main("https://www.home-assistant.io/docs", o))
        assertEquals(WebRules.Main.BLOCKED, WebRules.main("https://ha.example.com@evil.example/", o))
        assertEquals(WebRules.Main.APP, WebRules.main("mailto:someone@example.com", o))
        for (bad in listOf("file:///sdcard/x.html", "content://media/external/1", "javascript:alert(1)", "intent://x#Intent;end", "data:text/html,<b>x</b>", "homectrl://settings", "about:srcdoc")) {
            assertEquals(bad, WebRules.Main.BLOCKED, WebRules.main(bad, o))
        }
        assertEquals(WebRules.Main.CALLBACK, WebRules.main("http://127.0.0.1:47803/auth-callback?code=abc&state=s1", o))
    }

    @Test
    fun whatDashboardsMayEmbed() {
        assertTrue(WebRules.resource("https://cdn.example.org/card.js", o))
        assertTrue(WebRules.resource("wss://ha.example.com/api/websocket", o))
        assertTrue(WebRules.resource("http://homeassistant.local:8123/api/camera_proxy/camera.x", o))
        assertTrue(WebRules.resource("ws://homeassistant.local:8123/api/websocket", o))
        assertTrue(WebRules.resource("http://10.0.0.7/snapshot.jpg", o))
        assertTrue(WebRules.resource("data:image/png;base64,AAAA", o))
        assertTrue(WebRules.resource("blob:https://ha.example.com/1234", o))
        // Plain HTTP across the internet, files and other apps' data never.
        assertFalse(WebRules.resource("http://example.org/picture.jpg", o))
        assertFalse(WebRules.resource("ws://example.org/socket", o))
        assertFalse(WebRules.resource("file:///data/data/x/servers.json", o))
        assertFalse(WebRules.resource("content://com.android.contacts/contacts", o))
        assertFalse(WebRules.resource("intent://x#Intent;end", o))
    }

    @Test
    fun signInComesBackWithItsCode() {
        val url = WebRules.authorizeUrl("https://ha.example.com/", "s1")
        assertEquals("https://ha.example.com/auth/authorize?response_type=code&client_id=http%3A%2F%2F127.0.0.1%3A47803%2F&redirect_uri=http%3A%2F%2F127.0.0.1%3A47803%2Fauth-callback&state=s1", url)
        assertEquals("abc", WebRules.callbackCode("http://127.0.0.1:47803/auth-callback?code=abc&state=s1", "s1"))
        assertEquals("a b", WebRules.callbackCode("http://127.0.0.1:47803/auth-callback?state=s1&code=a%20b", "s1"))
        // Someone else's state, no code, another address or no state of our own: nothing.
        assertNull(WebRules.callbackCode("http://127.0.0.1:47803/auth-callback?code=abc&state=other", "s1"))
        assertNull(WebRules.callbackCode("http://127.0.0.1:47803/auth-callback?state=s1", "s1"))
        assertNull(WebRules.callbackCode("http://127.0.0.1:47804/auth-callback?code=abc&state=s1", "s1"))
        assertNull(WebRules.callbackCode("http://127.0.0.1:47803/auth-callback?code=abc&state=", ""))
    }

    @Test
    fun messagesFromThePage() {
        assertEquals(WebRules.Msg.GetAuth(false), WebRules.parse("""{"type":"getExternalAuth","payload":{"callback":"externalAuthSetToken"}}"""))
        assertEquals(WebRules.Msg.GetAuth(true), WebRules.parse("""{"type":"getExternalAuth","payload":{"callback":"externalAuthSetToken","force":true}}"""))
        // Another callback name could run something else in the page: refused.
        assertNull(WebRules.parse("""{"type":"getExternalAuth","payload":{"callback":"alert"}}"""))
        assertNull(WebRules.parse("""{"type":"revokeExternalAuth","payload":{"callback":"x"}}"""))
        assertEquals(WebRules.Msg.Revoke, WebRules.parse("""{"type":"revokeExternalAuth","payload":{"callback":"externalAuthRevokeToken"}}"""))
        val bus = WebRules.parse("""{"type":"externalBus","payload":{"id":3,"type":"config/get"}}""") as WebRules.Msg.Bus
        assertEquals(3L, bus.id)
        assertEquals("config/get", bus.type)
        val haptic = WebRules.parse("""{"type":"externalBus","payload":{"type":"haptic","payload":{"hapticType":"light"}}}""") as WebRules.Msg.Bus
        assertNull(haptic.id)
        assertTrue(haptic.payload.toString().contains("light"))
        assertNull(WebRules.parse("not json"))
        assertNull(WebRules.parse("""{"type":"somethingElse"}"""))
        assertNull(WebRules.parse("""[1,2]"""))
    }

    @Test
    fun aPageThatFailsSaysWhat() {
        fun e(d: String) = WebRules.pageError(WebRules.netError(d))
        assertEquals("ERR_HTTP2_PROTOCOL_ERROR", WebRules.netError("net::ERR_HTTP2_PROTOCOL_ERROR"))
        assertEquals(ApiError.Interrupted, e("net::ERR_NETWORK_CHANGED"))
        assertEquals(ApiError.NoRoute, e("net::ERR_ADDRESS_UNREACHABLE"))
        assertEquals(ApiError.NoRoute, e("net::ERR_INTERNET_DISCONNECTED"))
        for (d in listOf("RESET", "CLOSED")) assertEquals(ApiError.Closed, e("net::ERR_CONNECTION_$d"))
        for (d in listOf("QUIC_PROTOCOL_ERROR", "HTTP2_PING_FAILED", "EMPTY_RESPONSE")) assertEquals(ApiError.Closed, e("net::ERR_$d"))
        assertEquals(ApiError.UnknownHost, e("net::ERR_NAME_NOT_RESOLVED"))
        assertEquals(ApiError.Refused, e("net::ERR_CONNECTION_REFUSED"))
        assertEquals(ApiError.Timeout, e("net::ERR_CONNECTION_TIMED_OUT"))
        assertEquals(ApiError.Tls("ERR_SSL_PROTOCOL_ERROR"), e("net::ERR_SSL_PROTOCOL_ERROR"))
        assertEquals(ApiError.Network, WebRules.pageError(null))
        // One quiet new try only for what may be over in a moment.
        assertTrue(listOf("ERR_NETWORK_CHANGED", "ERR_CONNECTION_RESET", "ERR_ADDRESS_UNREACHABLE", "ERR_QUIC_PROTOCOL_ERROR").all { WebRules.transient(WebRules.pageError(it)) })
        assertFalse(listOf("ERR_NAME_NOT_RESOLVED", "ERR_CONNECTION_REFUSED", "ERR_CONNECTION_TIMED_OUT", "ERR_CERT_DATE_INVALID", null).any { WebRules.transient(WebRules.pageError(it)) })
    }

    @Test
    fun plainHttpGetsTheSignInOnlyAfterAPassedCheck() {
        val https = "https://ha.example.com"
        val http = "http://192.168.0.10:8123"
        // One address, encrypted: its certificate vouches for it, also while the check hangs or after it failed.
        assertTrue(WebRules.mayHaveToken(https, null))
        // One address, plain http: not before the check passed, and not after it failed.
        assertFalse(WebRules.mayHaveToken(http, null))
        assertTrue(WebRules.mayHaveToken(http, http))
        // Two addresses: the one the page is on counts, not that the other one answered.
        assertFalse(WebRules.mayHaveToken(http, https))
        assertTrue(WebRules.mayHaveToken(https, http))
        assertFalse(WebRules.mayHaveToken(http, "http://192.168.0.10:8124"))
        assertFalse(WebRules.mayHaveToken(null, http))
        assertFalse(WebRules.mayHaveToken("about:blank", http))
    }

    @Test
    fun messagesToThePage() {
        // Only a page of the server's own runs it: the page checks its own address in the same moment.
        assertEquals("""if(["https://ha.example.com","http://192.168.0.10:8123"].indexOf(location.origin)>=0&&window.externalAuthSetToken)window.externalAuthSetToken(true,{"access_token":"a\"b","expires_in":1800});""",
            WebRules.tokenJs("a\"b", 1800, linkedSetOf("https://ha.example.com:443", "http://192.168.0.10:8123")))
        assertTrue(WebRules.resultJs(3, WebRules.config("0.2.0")).contains(""""id":3,"type":"result","success":true,"result":{"hasSettingsScreen":true"""))
        assertEquals("""window.externalBus&&window.externalBus({"id":7,"type":"command","command":"notifications/show"});""", WebRules.commandJs(7, "notifications/show"))
    }

    @Test
    fun whereLinksOpen() {
        assertEquals(WebRules.Target.MoreInfo("light.kitchen"), WebRules.target("entity/light.kitchen"))
        assertEquals(WebRules.Target.MoreInfo("camera.door"), WebRules.target("camera/camera.door"))
        // Nothing that isn't an entity id reaches the page's script.
        assertNull(WebRules.target("entity/light.x'});alert(1);//"))
        assertNull(WebRules.target("entity/"))
        assertEquals(WebRules.Target.Path("/lovelace/1"), WebRules.target("dashboard/lovelace/1"))
        assertEquals(WebRules.Target.Path("/lovelace"), WebRules.target("dashboard"))
        assertNull(WebRules.target("dashboard//evil.example/x"))
        assertNull(WebRules.target("dashboard/a\"b"))
        assertEquals(WebRules.Target.Path("/energy"), WebRules.target("energy"))
        assertEquals(WebRules.Target.Path("/media-browser"), WebRules.target("media"))
        assertEquals(WebRules.Target.Path("/logbook?entity_id=light.kitchen"), WebRules.target("logbook/light.kitchen"))
        assertEquals(WebRules.Target.Notifications, WebRules.target("notifications/abc"))
        assertEquals(WebRules.Target.Native("settings"), WebRules.target("settings"))
        assertEquals(WebRules.Target.Native("server/abc"), WebRules.target("server/abc"))
        assertEquals(WebRules.Target.Native("add-server"), WebRules.target("add-server"))
        assertNull(WebRules.target("nonsense"))
        assertTrue(WebRules.moreInfoJs("light.kitchen").contains("entityId:'light.kitchen'"))
    }

    @Test
    fun coloursOfThePage() {
        assertEquals(0xFF03A9F4.toInt(), WebRules.cssColour("rgb(3, 169, 244)"))
        assertEquals(0xFF111111.toInt(), WebRules.cssColour("rgba(17, 17, 17, 0.5)"))
        assertEquals(0xFF0A141E.toInt(), WebRules.cssColour("rgb(10 20 30)"))
        assertNull(WebRules.cssColour("color(srgb 0.1 0.2 0.3)"))
        assertNull(WebRules.cssColour(""))
        assertTrue(WebRules.isDark(0xFF111111.toInt()))
        assertTrue(WebRules.isDark(0xFF03A9F4.toInt()))
        assertFalse(WebRules.isDark(0xFFFAFAFA.toInt()))
    }

    @Test
    fun aRequestMadeAheadOfTimeNeverFailsThePage() {
        // What Cloudflare's "Speed Brain" makes the web view do: touching a link to /energy fetches it ahead of time,
        // and Cloudflare answers 503 to that. The page on screen (the overview) is untouched.
        assertTrue(WebRules.speculative(mapOf("Sec-Purpose" to "prefetch")))
        assertTrue(WebRules.speculative(mapOf("sec-purpose" to "prefetch;prerender")))
        assertTrue(WebRules.speculative(mapOf("Purpose" to "prefetch")))
        assertFalse(WebRules.speculative(mapOf("Accept" to "text/html", "User-Agent" to "x prefetch")))
        assertFalse(WebRules.speculative(null))
        val ahead = WebRules.HttpFailure("https://ha.example.com/energy", 503, 1_000)
        assertFalse(WebRules.pageFailed(ahead, "https://ha.example.com/lovelace/0", 1_050, ready = true))
        assertFalse(WebRules.pageFailed(ahead, "https://ha.example.com/?external_auth=1", 1_050, ready = false))
        // Moving to that page inside Home Assistant a minute later isn't a load of it either.
        assertFalse(WebRules.pageFailed(ahead, "https://ha.example.com/energy", 61_000, ready = true))
        assertFalse(WebRules.pageFailed(null, "https://ha.example.com/energy", 1_000, ready = true))
    }

    @Test
    fun anErrorAnswerForThePageItselfShowsHomeCtrlsPage() {
        val start = "https://ha.example.com/?external_auth=1"
        assertTrue(WebRules.pageFailed(WebRules.HttpFailure(start, 503, 1_000), start, 1_200, ready = false))
        assertTrue(WebRules.pageFailed(WebRules.HttpFailure(start, 502, 1_000), start, 1_200, ready = true))
        assertTrue(WebRules.pageFailed(WebRules.HttpFailure(start, 502, 1_000), "$start#x", 1_200, ready = true))
        assertTrue(WebRules.pageFailed(WebRules.HttpFailure(start, WebRules.NO_ANSWER, 1_000), start, 1_200, ready = true))
        assertFalse(WebRules.pageFailed(WebRules.HttpFailure("https://ha.example.com/energy", WebRules.NO_ANSWER, 1_000), start, 1_200, ready = true))
        // "Not allowed" or "not found" for the start page (a proxy that wants its own sign-in, a wrong path).
        assertTrue(WebRules.pageFailed(WebRules.HttpFailure(start, 403, 1_000), start, 1_200, ready = false))
        assertTrue(WebRules.pageFailed(WebRules.HttpFailure(start, 404, 1_000), start, 1_200, ready = false))
        // A missing file behind a link inside Home Assistant shows Home Assistant's own answer.
        assertFalse(WebRules.pageFailed(WebRules.HttpFailure("https://ha.example.com/local/x.pdf", 404, 1_000), "https://ha.example.com/local/x.pdf", 1_200, ready = true))
        assertTrue(WebRules.sameDocument("https://ha.example.com/a#1", "https://ha.example.com/a#2"))
        assertFalse(WebRules.sameDocument("https://ha.example.com/a?x=1", "https://ha.example.com/a"))
        assertFalse(WebRules.sameDocument(null, null))
    }

    @Test
    fun onlyTheServersOwnAddressesFillThePage() {
        for (to in listOf("/energy", "/lovelace/1", "/config/devices/dashboard", "/history?entity_id=light.kitchen", "/profile/general", "/todo", "/lovelace/0?more-info-entity-id=light.kitchen")) {
            assertEquals(to, WebRules.Main.SERVER, WebRules.main("https://ha.example.com$to", o))
        }
        assertEquals(WebRules.Main.SERVER, WebRules.main("http://homeassistant.local:8123/energy", o))
        assertEquals(WebRules.Main.BROWSER, WebRules.main("http://ha.example.com:8123/energy", o))
        assertTrue(WebRules.resource("https://ha.example.com/frontend_latest/1234.abc.js", o))
        assertTrue(WebRules.resource("wss://ha.example.com/api/websocket", o))
    }
}
