package com.vknxworks.homectrl.data.ha

import com.vknxworks.homectrl.data.ja
import com.vknxworks.homectrl.data.jo
import com.vknxworks.homectrl.ui.dash.findView
import com.vknxworks.homectrl.ui.dash.gaugeColour
import com.vknxworks.homectrl.ui.dash.viewTitle
import com.vknxworks.homectrl.ui.dash.viewVisible
import kotlinx.serialization.json.JsonNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

/** The same vectors as HomeCtrl for Linux's cards.rs, cond.rs and lovelace/mod.rs tests. */
class CardsTest {
    @Test
    fun sizes() {
        assertEquals(6 to 1, Grid.size(jo("type" to "tile")))
        assertEquals(12 to null, Grid.size(jo("type" to "entities")))
        // Smaller than a tile can be: its smallest size.
        assertEquals(6 to 1, Grid.size(jo("type" to "tile", "grid_options" to mapOf("columns" to 4))))
        assertEquals(4 to 2, Grid.size(jo("type" to "tile", "vertical" to true, "grid_options" to mapOf("columns" to 4, "rows" to 2))))
        assertEquals(12 to 1, Grid.size(jo("type" to "tile", "grid_options" to mapOf("columns" to "full"))))
        assertEquals(6 to 2, Grid.size(jo("type" to "tile", "features" to listOf(mapOf("type" to "light-brightness")))))
        assertEquals(12 to 1, Grid.size(jo("type" to "tile", "features" to listOf(mapOf("type" to "toggle")), "features_position" to "inline")))
        assertEquals(6 to 2, Grid.size(jo("type" to "button", "entity" to "light.a")))
        assertEquals(12 to 5, Grid.size(jo("type" to "thermostat")))
        assertEquals(6 to 3, Grid.size(jo("type" to "area", "area" to "x")))
        assertEquals(6 to null, Grid.size(jo("type" to "heading", "grid_options" to mapOf("columns" to 6))))
        assertEquals(9 to 2, Grid.size(jo("type" to "entity", "layout_options" to mapOf("grid_columns" to 3))))
    }

    @Test
    fun placing() {
        // Two tiles a row, a two-row tile next to two one-row tiles, three vertical ones.
        assertEquals(
            listOf(0 to 0, 0 to 1, 6 to 1, 0 to 2, 6 to 2, 6 to 3, 0 to 4, 4 to 4, 8 to 4),
            Grid.place(listOf(12 to 1, 6 to 1, 6 to 1, 6 to 2, 6 to 1, 6 to 1, 4 to 2, 4 to 2, 4 to 2)),
        )
        // A wide card after a half one starts a new row; the next half one doesn't go back.
        assertEquals(listOf(0 to 0, 0 to 1, 0 to 2), Grid.place(listOf(6 to 1, 12 to 1, 6 to 1)))
    }

    @Test
    fun gaugeColours() {
        val sev = jo("green" to 0, "yellow" to 50, "red" to 80)
        assertEquals("green", gaugeColour(10.0, sev, JsonNull))
        assertEquals("red", gaugeColour(90.0, sev, JsonNull))
        val seg = ja(mapOf("from" to 0, "color" to "blue"), mapOf("from" to 20, "color" to "#ff0000"))
        assertEquals("red", gaugeColour(25.0, JsonNull, seg))
    }

    @Test
    fun entityRefs() {
        assertEquals("light.a", Grid.ent(kotlinx.serialization.json.JsonPrimitive("light.a")))
        assertEquals("light.b", Grid.ent(jo("entity" to "light.b", "name" to "x")))
        assertEquals(null, Grid.ent(jo("type" to "divider")))
        assertEquals(listOf("vacuum.d", "camera.map"), Grid.mentioned(jo("type" to "custom:x", "entity" to "vacuum.d", "map_source" to mapOf("camera" to "camera.x"), "camera_entity" to "camera.map")))
    }

    @Test
    fun media() {
        assertTrue(Cond.mediaMatches("(max-width: 767px)", 360))
        assertFalse(Cond.mediaMatches("(min-width: 768px)", 360))
        assertTrue(Cond.mediaMatches("(min-width: 0px) and (max-width: 767px)", 360))
    }

    @Test
    fun referenced() {
        val v = ja(mapOf("condition" to "state", "entity" to "light.a", "state" to "on"), mapOf("condition" to "or", "conditions" to listOf(mapOf("entity" to "sensor.b", "state_not" to "input_select.c"))))
        assertEquals(listOf("input_select.c", "light.a", "sensor.b"), Cond.entities(v))
    }

    @Test
    fun times() {
        val mon10 = LocalDateTime.of(2026, 12, 14, 10, 0)
        assertTrue(Cond.timeMatches(jo("after" to "08:00", "before" to "12:00"), mon10))
        assertFalse(Cond.timeMatches(jo("after" to "12:00", "before" to "18:00"), mon10))
        assertTrue(Cond.timeMatches(jo("after" to "22:00", "before" to "11:00"), mon10))
        assertTrue(Cond.timeMatches(jo("weekdays" to listOf("mon", "tue")), mon10))
        assertFalse(Cond.timeMatches(jo("weekdays" to "sat"), mon10))
    }

    @Test
    fun conditionsWithoutConnection() {
        // Without states, an entity counts as unavailable.
        assertTrue(Cond.one(null, jo("condition" to "state", "entity" to "light.a", "state" to "unavailable"), 360))
        assertFalse(Cond.one(null, jo("condition" to "numeric_state", "entity" to "sensor.a", "above" to 1), 360))
        assertTrue(Cond.one(null, jo("condition" to "not", "conditions" to listOf(mapOf("condition" to "screen", "media_query" to "(min-width: 768px)"))), 360))
        assertTrue(Cond.all(null, JsonNull, 360))
    }

    @Test
    fun views() {
        val v = listOf(jo("path" to "home"), jo("title" to "B"), jo("path" to "sub", "subview" to true))
        assertEquals(2, findView(v, "sub"))
        assertEquals(1, findView(v, "1"))
        assertEquals(null, findView(v, "9"))
        assertEquals("home", viewTitle(v[0], 0))
        assertEquals("3", viewTitle(jo(), 2))
        assertFalse(viewVisible(null, jo("visible" to false)))
        assertFalse(viewVisible(null, jo("visible" to listOf(mapOf("user" to "x")))))
        assertTrue(viewVisible(null, jo()))
    }
}
