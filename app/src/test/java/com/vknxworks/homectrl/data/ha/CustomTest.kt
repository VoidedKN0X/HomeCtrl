package com.vknxworks.homectrl.data.ha

import com.vknxworks.homectrl.data.JsonFormat
import com.vknxworks.homectrl.data.get
import com.vknxworks.homectrl.data.ja
import com.vknxworks.homectrl.data.jo
import com.vknxworks.homectrl.data.str
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

/** The custom cards: HomeCtrl for Linux's custom/ tests, and the service calls they make. */
class CustomTest {
    @Before
    fun names() {
        Tr.get = { "#$it" }
        Tr.fmt = { id, a -> "#$id ${a.joinToString()}" }
        Tr.language = { "en" }
    }

    private fun platforms(): JsonElement {
        val f = File("src/main/assets/vacuum-platforms.json").takeIf { it.exists() } ?: File("app/src/main/assets/vacuum-platforms.json")
        return JsonFormat.parseToJsonElement(f.readText())
    }

    @Test
    fun colours() {
        assertEquals(listOf(1f, 0f, 0f, 1f), Custom.rgba("#FF0000")!!.toList())
        assertEquals(0f, Custom.rgba("#00000000")!![3])
        assertEquals("#000000", Custom.contrast("#FFFFFF"))
        assertEquals("#FFFFFF", Custom.contrast("#1F79E5"))
        assertTrue(Custom.known(jo("type" to "custom:ha-bambulab-ams-card")))
        assertTrue(Custom.known(jo("type" to "custom:android-tv-card")))
        assertFalse(Custom.known(jo("type" to "custom:mushroom-light-card")))
        assertFalse(Custom.known(jo("type" to "tile")))
    }

    @Test
    fun ccwGeometry() {
        val (h, spots) = Remotes.ccwSpots(216.0)
        assertEquals(720.0, h, 0.01)
        val up = spots.first { it.name == "up" }
        assertEquals(108.0, up.x, 0.01)
        assertEquals(360.0 - 252.0 - 64.8, up.y, 0.01)
        assertEquals(15, spots.size)
        assertEquals(Call("androidtv.adb_command", jo("command" to "HOME")), Remotes.ccwCall(jo("domain" to "androidtv", "service" to "adb_command", "service_data" to mapOf("command" to "HOME"))))
        assertNull(Remotes.ccwCall(jo()))
    }

    @Test
    fun universalRemote() {
        val r = Remotes.Config.of(jo("remote_id" to "remote.tv", "media_player_id" to "media_player.tv", "custom_actions" to listOf(mapOf("name" to "home", "icon" to "mdi:house"))))
        // Built-in keys repeat when held; a custom action keeps the key it doesn't override.
        assertEquals("repeat", r.element("up")["hold_action"]["action"].str)
        assertEquals("mdi:house", r.element("home")["icon"].str)
        assertEquals("HOME", r.element("home")["tap_action"]["key"].str)
        assertEquals("1", r.element("n1")["label"].str)
        assertEquals("source", r.element("netflix")["tap_action"]["action"].str)
        assertEquals(Call("remote.send_command", jo("entity_id" to "remote.tv", "command" to "DPAD_UP")), r.key("DPAD_UP", false))
        assertEquals(Call("remote.send_command", jo("entity_id" to "remote.tv", "command" to "POWER", "hold_secs" to 1)), r.key("POWER", true))
        assertEquals(Call("remote.turn_on", jo("entity_id" to "remote.tv", "activity" to "com.netflix.ninja")), r.source("com.netflix.ninja"))
        assertEquals(listOf(Call("remote.send_command", jo("entity_id" to "remote.tv", "command" to "text:hello"))), r.type("text", "hello"))
        val kodi = Remotes.Config.of(jo("platform" to "Kodi", "media_player_id" to "media_player.kodi"))
        assertEquals(Call("kodi.call_method", jo("entity_id" to "media_player.kodi", "method" to "Input.ExecuteAction", "action" to "left")), kodi.key("left", false))
        val adb = Remotes.Config.of(jo("remote_id" to "remote.tv", "keyboard_id" to "media_player.adb"))
        assertEquals("androidtv.adb_command", adb.type("search", "cats")[0].service)
        assertEquals("media_player.tv", r.withTarget(jo("action" to "perform-action", "perform_action" to "media_player.turn_on"))["target"]["entity_id"].str.let { it?.replace("remote", "media_player") })
        assertEquals(jo("action" to "perform-action", "data" to mapOf("value" to 0.5)), Remotes.sliderAction(jo("action" to "perform-action", "data" to mapOf("value" to "{{ value }}")), 0.5)?.let { jo("action" to it["action"], "data" to mapOf("value" to it["data"]["value"].str?.toDouble())) })
    }

    @Test
    fun calibration() {
        val pts = ja(
            mapOf("vacuum" to mapOf("x" to 0, "y" to 0), "map" to mapOf("x" to 100, "y" to 500)),
            mapOf("vacuum" to mapOf("x" to 10000, "y" to 0), "map" to mapOf("x" to 600, "y" to 500)),
            mapOf("vacuum" to mapOf("x" to 0, "y" to 10000), "map" to mapOf("x" to 100, "y" to 0)),
        )
        val c = Calibration.of(pts)!!
        val (x, y) = c.vac(350.0, 250.0)
        assertEquals(5000.0, x, 0.01)
        assertEquals(5000.0, y, 0.01)
        val (mx, my) = c.map(5000.0, 5000.0)
        assertEquals(350.0, mx, 0.01)
        assertEquals(250.0, my, 0.01)
        val four = ja(
            mapOf("vacuum" to mapOf("x" to 0, "y" to 0), "map" to mapOf("x" to 0, "y" to 0)), mapOf("vacuum" to mapOf("x" to 10, "y" to 0), "map" to mapOf("x" to 100, "y" to 0)),
            mapOf("vacuum" to mapOf("x" to 10, "y" to 10), "map" to mapOf("x" to 100, "y" to 100)), mapOf("vacuum" to mapOf("x" to 0, "y" to 10), "map" to mapOf("x" to 0, "y" to 100)),
        )
        val c4 = Calibration.of(four)!!
        val (x4, y4) = c4.vac(50.0, 50.0)
        assertEquals(5.0, x4, 0.01)
        assertEquals(5.0, y4, 0.01)
        assertNull(Calibration.of(ja()))
    }

    @Test
    fun dreameCalls() {
        val plat = VacuumMap.platform(platforms(), "Tasshack/dreame-vacuum")
        val cam = Entity("camera.map", "idle", jo("rooms" to mapOf("1" to mapOf("name" to "Kitchen", "x0" to 0, "y0" to 0, "x1" to 100, "y1" to 100))) as JsonObject)
        val ms = VacuumMap.modes(jo(), plat, cam)
        assertEquals("ROOM", ms[0].selection)
        assertTrue(ms.any { it.selection == "MANUAL_RECTANGLE" })
        val sel = VacuumMap.selectionValue(ms[0], MapSelection(picked = listOf(0)), 2)
        val call = VacuumMap.serviceCall(ms[0], "vacuum.d", sel, 2)!!
        assertEquals("dreame_vacuum.vacuum_clean_segment", call.service)
        assertEquals(jo("segments" to listOf("1"), "repeats" to 2, "entity_id" to "vacuum.d"), call.data)
        val zone = ms.first { it.selection == "MANUAL_RECTANGLE" }
        val zc = VacuumMap.serviceCall(zone, "vacuum.d", VacuumMap.selectionValue(zone, MapSelection(zones = listOf(doubleArrayOf(100.4, 900.0, 50.0, 20.0))), 1), 1)!!
        assertEquals(ja(listOf(50, 20, 100, 900)), zc.data["zone"])
        val go = ms.first { it.selection == "MANUAL_POINT" && it.repeatsType == "NONE" }
        val gc = VacuumMap.serviceCall(go, "vacuum.d", VacuumMap.selectionValue(go, MapSelection(points = listOf(1234.4 to 567.6)), 1), 1)!!
        assertEquals("dreame_vacuum.vacuum_goto", gc.service)
        assertEquals(jo("x" to 1234, "y" to 568, "entity_id" to "vacuum.d"), gc.data)
        // Unknown platforms use Xiaomi Miio's templates.
        assertEquals(platforms()["xiaomiMiio"], VacuumMap.platform(platforms(), "nobody/nothing"))
        assertTrue(VacuumMap.pointIn(listOf(0.0 to 0.0, 10.0 to 0.0, 10.0 to 10.0, 0.0 to 10.0), 5.0, 5.0))
        assertFalse(VacuumMap.pointIn(listOf(0.0 to 0.0, 10.0 to 0.0, 10.0 to 10.0, 0.0 to 10.0), 15.0, 5.0))
    }

    @Test
    fun durations() {
        assertEquals("1h 23m", Bambu.minutesText(83.0))
        assertEquals("45m", Bambu.minutesText(45.0))
        assertEquals("1d 2h 5m", Bambu.minutesText(60.0 * 26.0 + 5.0))
        assertEquals("0m", Bambu.minutesText(-3.0))
    }

    @Test
    fun layouts() {
        assertTrue(Bambu.layout("X1C").any { (k, p) -> k == "nozzle_temp" && p[0] == 50.0 && p[1] == 31.0 })
        assertTrue(Bambu.layout("A1 MINI").any { it.first == "cover_image" })
        assertTrue(Bambu.openFrame("A1") && !Bambu.openFrame("X1C"))
    }

    @Test
    fun bambuEntities() {
        val meta = Meta(
            devices = mapOf("p1" to Device("X1C", null, jo("manufacturer" to "Bambu Lab", "model" to "X1C")), "a1" to Device("AMS", null, jo("manufacturer" to "Bambu Lab", "model" to "AMS"))),
            registry = mapOf(
                "sensor.x1c_nozzle" to RegEntry(deviceId = "p1", platform = "bambu_lab", translationKey = "nozzle_temp"),
                "camera.x1c" to RegEntry(deviceId = "p1", platform = "bambu_lab", translationKey = "camera"),
                "sensor.ams_tray_2" to RegEntry(deviceId = "a1", platform = "bambu_lab", translationKey = "tray"),
            ),
        )
        val states = mapOf("sensor.ams_tray_2" to Entity("sensor.ams_tray_2", "PLA", jo("slot" to 2) as JsonObject))
        assertEquals("p1", Bambu.device(meta, "MOCK", true))
        assertEquals("a1", Bambu.device(meta, "MOCK", false))
        assertNull(Bambu.device(meta, "x", true))
        val p = Bambu.entities(meta, states, "p1", Bambu.PRINTER_KEYS)
        assertEquals("sensor.x1c_nozzle", p["nozzle_temp"])
        assertEquals("camera.x1c", p["camera"])
        assertEquals("sensor.ams_tray_2", Bambu.entities(meta, states, "a1", Bambu.AMS_KEYS)["tray_2"])
        val hms = Entity("binary_sensor.hms", "on", jo("Count" to 2, "1-Error" to "Low", "1-Severity" to "Common", "2-Error" to "Jam", "2-Severity" to "Fatal", "2-Wiki" to "https://wiki.bambulab.com/x") as JsonObject)
        val errs = Bambu.errors(Entity("binary_sensor.pe", "on", jo("error" to "Print failed", "code" to "0300") as JsonObject), hms)
        assertEquals(listOf("fatal", "fatal", "common"), errs.map { it.severity })
        assertEquals("https://wiki.bambulab.com/x", errs[1].url)
        val t = Bambu.tray(Entity("sensor.t", "PLA", jo("color" to "#FF0000FF", "type" to "PLA", "remain_enabled" to true, "remain" to 40, "active" to true) as JsonObject), null)
        assertEquals(40.0, t.remain!!, 0.0)
        assertTrue(t.active && !t.empty)
        val objs = mapOf("printable_objects" to "s.o", "pick_image" to "image.p")
        assertTrue(Bambu.skipPossible(mapOf("s.o" to Entity("s.o", "3", jo("objects" to mapOf("1" to "a", "2" to "b")) as JsonObject), "image.p" to Entity("image.p", "x")), objs))
        assertFalse(Bambu.skipPossible(mapOf("s.o" to Entity("s.o", "1", jo("objects" to mapOf("1" to "a")) as JsonObject), "image.p" to Entity("image.p", "x")), objs))
    }
}
