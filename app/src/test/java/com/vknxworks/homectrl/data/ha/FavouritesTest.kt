package com.vknxworks.homectrl.data.ha

import com.vknxworks.homectrl.data.parseJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FavouritesTest {
    private val states = parseJson(
        """[{"entity_id":"light.kitchen","state":"on","attributes":{"friendly_name":"Kitchen"}},
            {"entity_id":"sensor.attic","state":"21.5","attributes":{"friendly_name":"Attic","unit_of_measurement":"°C"}},
            {"entity_id":"lock.front","state":"locked","attributes":{"friendly_name":"Front door"}},
            {"entity_id":"scene.movie","state":"2026-01-01T00:00:00","attributes":{}},
            {"entity_id":"update.core","state":"off","attributes":{"friendly_name":"Core"}}]""",
    )!!

    @Test fun offersByNameAndLeavesOutTheRest() =
        assertEquals(listOf("sensor.attic", "lock.front", "light.kitchen", "scene.movie"), Favourites.items(states).map { it.id })

    @Test fun keepsTheChosenOrderAndUnknownOnes() {
        val m = Favourites.merge(listOf("light.kitchen", "fan.new", "sensor.attic", "light.kitchen", "update.core"), Favourites.items(states))
        assertEquals(listOf("Kitchen", "fan.new", "Attic"), m.map { it.name })
        assertEquals(Favourites.MAX, Favourites.merge((1..30).map { "light.l$it" }, emptyList()).size)
    }

    @Test fun aTapAsksForTheOppositeOfWhatItShows() {
        assertEquals("homeassistant" to "turn_off", Favourites.service(Favourites.Item("light.a", "A", "on")))
        assertEquals("homeassistant" to "turn_on", Favourites.service(Favourites.Item("light.a", "A", "off")))
        assertEquals("scene" to "turn_on", Favourites.service(Favourites.Item("scene.a", "A", "unknown")))
    }

    @Test fun locksAlarmsAndCoversNeverMoveFromTheWidget() {
        for (id in listOf("lock.front", "alarm_control_panel.home", "cover.garage", "valve.water", "climate.hall")) {
            assertTrue(Favourites.pickable(id))
            assertNull(Favourites.service(Favourites.Item(id, id, "on")))
            assertFalse(Favourites.isOn(Favourites.Item(id, id, "on")))
        }
    }

    @Test fun anUnavailableLampIsNotSwitched() = assertNull(Favourites.service(Favourites.Item("light.a", "A", "unavailable")))

    @Test fun statesInWords() {
        val w = { s: String -> mapOf("on" to "On", "run" to "Tap to run", "unavailable" to "Unavailable")[s] }
        assertEquals("On", Favourites.label(Favourites.Item("light.a", "A", "on"), w))
        assertEquals("21.5 °C", Favourites.label(Favourites.Item("sensor.a", "A", "21.5", "°C"), w))
        assertEquals("Tap to run", Favourites.label(Favourites.Item("scene.a", "A", "unknown"), w))
        assertEquals("Unavailable", Favourites.label(Favourites.Item("sensor.a", "A", "unknown", "°C"), w))
        assertEquals("Partly cloudy", Favourites.label(Favourites.Item("weather.a", "A", "partly_cloudy"), w))
    }

    @Test fun theGridFitsTheWidget() {
        assertEquals(1 to 1, Favourites.grid(110f, 50f, 5, 1f, Favourites.header(50f)))
        assertEquals(3 to 2, Favourites.grid(360f, 170f, 6, 1f, true))
        // Fewer favourites: no empty rows. Larger text: fewer rows.
        assertEquals(3 to 1, Favourites.grid(360f, 170f, 2, 1f, true))
        assertEquals(3 to 1, Favourites.grid(360f, 170f, 6, 1.5f, true))
    }
}
