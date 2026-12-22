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
    fun messagesToThePage() {
        assertEquals("""window.externalAuthSetToken&&window.externalAuthSetToken(true,{"access_token":"a\"b","expires_in":1800});""", WebRules.tokenJs("a\"b", 1800))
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
}
