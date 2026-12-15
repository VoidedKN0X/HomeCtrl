package com.vknxworks.homectrl.data.ha

import com.vknxworks.homectrl.data.get
import com.vknxworks.homectrl.data.jo
import com.vknxworks.homectrl.data.list
import com.vknxworks.homectrl.data.str
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Talks to the local mock Home Assistant (scripts/mock-ha.py): REST, the WebSocket API with live states, a
 * service call coming back as a state change, and the dashboards. Runs only with HOMECTRL_MOCK set to its address,
 * e.g. HOMECTRL_MOCK=http://127.0.0.1:18123 ./gradlew testDebugUnitTest.
 */
class MockServerTest {
    private val base: String? = System.getenv("HOMECTRL_MOCK")

    @Test
    fun againstTheMock(): Unit = runBlocking {
        assumeTrue(base != null)
        Tr.get = { "#$it" }
        Tr.fmt = { id, a -> "#$id ${a.joinToString()}" }
        // An unreachable local address first: the remote one is used.
        val server = Server(id = "m", internalUrl = "http://127.0.0.1:1", externalUrl = base!!)
        val tokens = Tokens("test-token", "", 0)
        val s = Session(server, tokens, null)
        assertEquals("$base/", s.connect().toString())
        assertTrue(!s.onLocal)
        assertEquals("Mock Home", Rest.config(s)["location_name"].str)
        assertEquals(24, Rest.history(s, "sensor.outside_temperature", 0, 1).size)
        assertTrue(Rest.logbook(s, 0, 1).isNotEmpty())
        assertTrue(Rest.converse(s, "hello", null, null, "en").first.contains("hello"))
        assertTrue(Rest.cameraImage(s, "camera.demo").size > 8)
        // A refused token: signed out, never retried with another server.
        val bad = Session(server.copy(externalUrl = base), Tokens("wrong", "", 0), null)
        try {
            Rest.config(bad)
            throw AssertionError("refused")
        } catch (e: ApiError) {
            assertEquals(ApiError.Unauthorized, e)
        }

        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val c = Conn("m", { s }, { _, _ -> }, { _, _ -> }, scope)
        c.users += User.UI
        c.start()
        withTimeout(10_000) { c.loaded.first { it } }
        assertEquals("on", c.entity("light.kitchen")?.state)
        withTimeout(10_000) { c.meta.first { it.areas.isNotEmpty() && it.user.toString() != "null" } }
        assertEquals(listOf("Kitchen", "Living room", "Office"), c.meta.value.areas.map { it.name })
        assertEquals("kitchen", c.areaOf("light.kitchen"))
        assertEquals("office", c.areaOf("light.desk"))
        assertTrue(c.isAdmin)
        // A service call comes back as a state change.
        c.service("light", "turn_off", "light.kitchen")
        withTimeout(10_000) { c.entities.first { it["light.kitchen"]?.state == "off" } }
        c.service("light", "turn_on", "light.kitchen", jo("brightness_pct" to 50))
        withTimeout(10_000) { c.entities.first { it["light.kitchen"]?.state == "on" } }
        assertEquals("1", c.call(jo("type" to "todo/item/list", "entity_id" to "todo.shopping_list"))["items"][0]["uid"].str)
        withTimeout(10_000) { c.notifications.first { it.isNotEmpty() } }
        // Dashboards: the list, the default one's views, the Overview generated from the registries.
        val dir = java.nio.file.Files.createTempDirectory("dash").toFile()
        val lovelace = Lovelace(dir) { ByteArray(32) }
        val dashes = lovelace.refreshList(c)
        assertTrue(dashes.any { it.key == "" } && dashes.any { it.key == "home" })
        assertEquals("home", lovelace.defaultKey("m"))
        assertEquals(listOf("Home", "Masonry", "Custom", "Sub"), lovelace.fetchConfig(c, "")["views"].list.map { it["title"].str })
        val home = HomeStrategy.generate(c, lovelace.fetchConfig(c, "home")["strategy"])
        assertTrue(home["views"].list.any { it["path"].str == "areas-kitchen" })
        assertEquals("21.2°", HomeStrategy.summaryState(c, "climate"))
        assertTrue(Lovelace(dir) { ByteArray(32) }.config("m", "") != null)
        // The mobile app registration and its webhook.
        val reg = Rest.register(s, "com.vknxworks.homectrl", "dev", "Test phone", "Test", "Phone", "16")
        assertTrue(reg.webhookId.startsWith("hook-"))
        Rest.webhook(s, reg, "update_sensor_states", kotlinx.serialization.json.JsonArray(emptyList()))
        c.stop()
        scope.cancel()
        dir.deleteRecursively()
        Unit
    }
}

/** The custom cards' entities from the mock, found as the cards find them. */
class MockCustomTest {
    @Test
    fun customCardsAgainstTheMock(): Unit = kotlinx.coroutines.runBlocking {
        val base = System.getenv("HOMECTRL_MOCK")
        org.junit.Assume.assumeTrue(base != null)
        Tr.get = { "#$it" }
        Tr.fmt = { id, a -> "#$id ${a.joinToString()}" }
        val s = Session(Server(id = "m", externalUrl = base!!), Tokens("test-token", "", 0), null)
        val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO)
        val c = Conn("m", { s }, { _, _ -> }, { _, _ -> }, scope)
        c.users += User.UI
        c.start()
        kotlinx.coroutines.withTimeout(10_000) { c.loaded.first { it } }
        kotlinx.coroutines.withTimeout(10_000) { c.meta.first { it.registry.isNotEmpty() && it.devices.isNotEmpty() } }
        val meta = c.meta.value
        val printer = Bambu.device(meta, "MOCK", true)!!
        val p = Bambu.entities(meta, c.entities.value, printer, Bambu.PRINTER_KEYS)
        org.junit.Assert.assertEquals("sensor.x1c_nozzle_temperature", p["nozzle_temp"])
        org.junit.Assert.assertTrue(Bambu.skipPossible(c.entities.value, p))
        org.junit.Assert.assertEquals("X1C", Bambu.modelOf(meta, printer))
        val ams = Bambu.entities(meta, c.entities.value, Bambu.device(meta, "MOCK", false)!!, Bambu.AMS_KEYS)
        org.junit.Assert.assertEquals((1..4).map { "sensor.ams_1_tray_$it" }, (1..4).map { ams["tray_$it"] })
        org.junit.Assert.assertEquals(1, Bambu.errors(null, c.entity("binary_sensor.x1c_hms_errors")).size)
        val inv = c.call(com.vknxworks.homectrl.data.jo("type" to "call_service", "domain" to "bambu_lab", "service" to "get_filament_inventory", "service_data" to emptyMap<String, Any>(), "return_response" to true))
        org.junit.Assert.assertEquals("PLA Basic Red", inv["response"]["hits"][0]["displayName"].str)
        // The vacuum map: calibration and rooms from the map camera, the room call for the Dreame platform.
        val cam = c.entity("camera.dreame_map")!!
        val cal = Calibration.of(cam.attr("calibration_points"))!!
        val (mx, my) = cal.map(2000.0, 4500.0)
        org.junit.Assert.assertEquals(100.0, mx, 0.01)
        org.junit.Assert.assertEquals(75.0, my, 0.01)
        val plats = com.vknxworks.homectrl.data.JsonFormat.parseToJsonElement((java.io.File("src/main/assets/vacuum-platforms.json").takeIf { it.exists() } ?: java.io.File("app/src/main/assets/vacuum-platforms.json")).readText())
        val modes = VacuumMap.modes(com.vknxworks.homectrl.data.jo(), VacuumMap.platform(plats, "Tasshack/dreame-vacuum"), cam)
        org.junit.Assert.assertEquals(3, modes[0].predefined.size)
        val call = VacuumMap.serviceCall(modes[0], "vacuum.dreame", VacuumMap.selectionValue(modes[0], MapSelection(picked = listOf(0)), 1), 1)!!
        c.call(com.vknxworks.homectrl.data.jo("type" to "call_service", "domain" to call.service.substringBefore('.'), "service" to call.service.substringAfter('.'), "service_data" to call.data))
        // A remote key goes through.
        val r = Remotes.Config.of(com.vknxworks.homectrl.data.jo("remote_id" to "remote.android_tv"))
        val k = r.key("DPAD_UP", false)!!
        c.call(com.vknxworks.homectrl.data.jo("type" to "call_service", "domain" to "remote", "service" to "send_command", "service_data" to k.data))
        c.stop()
        scope.coroutineContext[kotlinx.coroutines.Job]?.cancel()
    }
}
