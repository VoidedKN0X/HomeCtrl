package com.vknxworks.homectrl.data.ha

import com.vknxworks.homectrl.data.get
import com.vknxworks.homectrl.data.jo
import com.vknxworks.homectrl.data.list
import com.vknxworks.homectrl.data.str
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class LovelaceTest {
    @Before
    fun names() {
        Tr.get = { "#$it" }
        Tr.fmt = { id, a -> "#$id ${a.joinToString()}" }
        Tr.language = { "en" }
    }

    private fun p(url: String, component: String = "lovelace", title: String = url, mode: String = "storage", visible: Boolean = true) =
        Panel(url, component, title, "mdi:x", true, visible, mode)

    @Test
    fun strategyOf() {
        assertEquals("map", Lovelace.strategy(jo("strategy" to mapOf("type" to "map"))))
        assertEquals(null, Lovelace.strategy(jo("views" to emptyList<Any>())))
    }

    @Test
    fun defaultDashboard() {
        val withHome = listOf(p("home", "home", "home", ""), p("lovelace", "lovelace", "", ""), p("kitchen"))
        assertEquals("home", Lovelace.keyOfPanel("", withHome))
        assertEquals("kitchen", Lovelace.keyOfPanel("kitchen", withHome))
        assertEquals("home", Lovelace.keyOfPanel("energy", withHome))
        // A server with its own Overview (the default dashboard saved in storage mode).
        val legacy = listOf(p("lovelace", "lovelace", "", "storage"), p("kitchen"))
        assertEquals("", Lovelace.keyOfPanel("lovelace", legacy))
        assertEquals("", Lovelace.keyOfPanel("", legacy))
    }

    @Test
    fun sidebarOrder() {
        val panels = listOf(
            p("home", "home", "home", ""), p("zeta"), p("alpha"), p("energy", "energy", "energy", ""), p("history", "history", "history", ""),
            p("logbook", "logbook", "logbook", ""), p("map", "map", "map", ""), p("config", "config", "config", ""), p("secret"), p("hiddenbydefault", visible = false),
        )
        val sorted = Lovelace.sortSidebar(panels, order = listOf("zeta"), hidden = listOf("secret"), default = "")
        assertEquals(listOf("zeta", "home", "alpha", "energy", "map", "logbook", "history"), sorted.map { it.url_path })
    }

    private fun conn(): Conn {
        val c = Conn("s", { null }, { _, _ -> }, { _, _ -> }, CoroutineScope(Dispatchers.Unconfined))
        fun e(id: String, state: String, vararg a: Pair<String, Any?>) = id to Entity(id, state, jo(*a) as JsonObject)
        c.entities.value = mapOf(
            e("light.kitchen", "on", "friendly_name" to "Kitchen light", "supported_color_modes" to listOf("brightness")),
            e("light.desk", "off", "friendly_name" to "Desk"),
            e("sensor.kitchen_temp", "21.5", "device_class" to "temperature", "unit_of_measurement" to "°C"),
            e("sensor.phone_battery", "15", "device_class" to "battery"),
            e("lock.front", "unlocked", "friendly_name" to "Front door"),
            e("media_player.tv", "playing"),
            e("weather.home", "sunny"),
            e("person.me", "home"),
            e("update.core", "on"),
            e("automation.night", "on"),
        )
        c.meta.value = Meta(
            areas = listOf(Area("kitchen", "Kitchen", "mdi:silverware-fork-knife", temperature = "sensor.kitchen_temp", order = 0), Area("office", "Office", order = 1)),
            devices = mapOf("d1" to Device("Hue bridge", "office", jo())),
            registry = mapOf(
                "light.kitchen" to RegEntry(areaId = "kitchen"),
                "sensor.kitchen_temp" to RegEntry(areaId = "kitchen"),
                "light.desk" to RegEntry(deviceId = "d1"),
                "lock.front" to RegEntry(category = false),
                "automation.night" to RegEntry(areaId = "kitchen"),
            ),
            user = jo("name" to "Sam", "is_admin" to true, "id" to "u1"),
        )
        return c
    }

    @Test
    fun generatedByArea() {
        val c = conn()
        val g = Lovelace.generated(c, false)
        val sections = g["views"][0]["sections"].list
        // Kitchen first (areas by name), then Office, then kinds without an area.
        assertEquals("Kitchen", sections[0]["cards"][0]["heading"].str)
        assertEquals("Office", sections[1]["cards"][0]["heading"].str)
        assertTrue(sections.drop(2).any { it["cards"][0]["heading"].str == "#${com.vknxworks.homectrl.R.string.d_locks}" })
        // Automations, updates and people stay off a generated dashboard (people are its badges).
        assertTrue(g.toString().contains("person.me"))
        assertTrue(!sections.toString().contains("automation.night"))
    }

    @Test
    fun overview() {
        val c = conn()
        val home = HomeStrategy.generate(c, jo("type" to "home"))
        val views = home["views"].list
        assertEquals("overview", views[0]["path"].str)
        assertEquals(listOf("areas-kitchen", "areas-office"), views.drop(1).take(2).map { it["path"].str })
        val s = views[0].toString()
        assertTrue(s.contains("home-summary") && s.contains("\"light\""))
        assertTrue(s.contains("Welcome") || s.contains("welcome") || s.contains("#"))
        assertEquals("#${com.vknxworks.homectrl.R.string.n_on} 1", HomeStrategy.summaryState(c, "light"))
        assertEquals("21.5°", HomeStrategy.summaryState(c, "climate"))
        assertEquals("#${com.vknxworks.homectrl.R.string.n_unlocked} 1", HomeStrategy.summaryState(c, "security"))
        assertEquals("#${com.vknxworks.homectrl.R.string.n_playing} 1", HomeStrategy.summaryState(c, "media_players"))
        assertEquals("#${com.vknxworks.homectrl.R.string.n_update} 1", HomeStrategy.summaryState(c, "updates"))
        // The kitchen's page: its lights with the area's on/off button, then its automations.
        val kitchen = views[1].toString()
        assertTrue(kitchen.contains("light.turn_off") && kitchen.contains("automation.night"))
    }
}
