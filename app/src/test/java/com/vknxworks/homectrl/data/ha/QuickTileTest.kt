package com.vknxworks.homectrl.data.ha

import com.vknxworks.homectrl.data.parseJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickTileTest {
    @Test
    fun whatCanBePicked() {
        val states = parseJson("""[{"entity_id":"light.kitchen","state":"on","attributes":{"friendly_name":"Kitchen"}},
            {"entity_id":"lock.front","state":"locked","attributes":{"friendly_name":"Front door"}},
            {"entity_id":"scene.movie","state":"x","attributes":{}},
            {"entity_id":"alarm_control_panel.home","state":"armed_away","attributes":{}},
            {"entity_id":"cover.garage","state":"closed","attributes":{}},
            {"entity_id":"switch.b","state":"off","attributes":{"friendly_name":"attic fan"}}]""")!!
        // Locks, alarms and covers never: a tile is one tap without asking.
        assertEquals(listOf("attic fan" to "switch.b", "Kitchen" to "light.kitchen", "scene.movie" to "scene.movie"), QuickTile.choices(states).map { it.name to it.id })
    }

    @Test
    fun whatATapDoes() {
        assertEquals("homeassistant" to "toggle", QuickTile.service("light.kitchen"))
        assertEquals("scene" to "turn_on", QuickTile.service("scene.movie"))
        assertEquals("input_button" to "press", QuickTile.service("input_button.bell"))
        assertTrue(QuickTile.stateless("script.goodnight"))
        assertFalse(QuickTile.stateless("fan.attic"))
        assertTrue(QuickTile.isOn("on"))
        assertFalse(QuickTile.isOn("off"))
        assertTrue(QuickTile.unavailable("unavailable"))
        assertFalse(QuickTile.unavailable("off"))
    }
}
