package com.vknxworks.homectrl.data.ha

import com.vknxworks.homectrl.R
import com.vknxworks.homectrl.data.jo
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ModelTest {
    private fun e(id: String, state: String, vararg attrs: Pair<String, Any?>) = Entity(id, state, jo(*attrs) as JsonObject)

    @Before
    fun english() {
        Tr.get = { "#$it" }
        Tr.fmt = { id, a -> "#$id ${a.joinToString()}" }
        Tr.language = { "en" }
    }

    @Test
    fun onInTheWidestSense() {
        assertTrue(Model.isOn(e("cover.a", "opening")))
        assertFalse(Model.isOn(e("cover.a", "closed")))
        assertTrue(Model.isOn(e("lock.a", "jammed")))
        assertTrue(Model.isOn(e("climate.a", "heat")))
        assertFalse(Model.isOn(e("climate.a", "off")))
        assertTrue(Model.isOn(e("alarm_control_panel.a", "armed_away")))
        assertTrue(Model.isOn(e("person.a", "home")))
        assertTrue(Model.isOn(e("media_player.a", "paused")))
    }

    @Test
    fun quickActions() {
        assertEquals("cover" to "close_cover", Model.quickAction(e("cover.a", "open")))
        assertEquals("valve" to "open_valve", Model.quickAction(e("valve.a", "closed")))
        assertEquals("lock" to "unlock", Model.quickAction(e("lock.a", "locked")))
        assertEquals("script" to "turn_off", Model.quickAction(e("script.a", "on")))
        assertEquals("input_button" to "press", Model.quickAction(e("input_button.a", "2026-01-01T00:00:00+00:00")))
        assertEquals("light" to "toggle", Model.quickAction(e("light.a", "on")))
        assertFalse(Model.hasQuickAction(e("light.a", "unavailable")))
        assertTrue(Model.hasQuickAction(e("scene.a", "unavailable")))
        assertFalse(Model.hasQuickAction(e("sensor.a", "1")))
    }

    @Test
    fun confirmations() {
        assertTrue(Model.needsConfirm(e("lock.a", "locked"), "unlock"))
        assertTrue(Model.needsConfirm(e("lock.a", "locked"), "open"))
        assertFalse(Model.needsConfirm(e("lock.a", "unlocked"), "lock"))
        assertTrue(Model.needsConfirm(e("alarm_control_panel.a", "armed_home"), "alarm_disarm"))
    }

    @Test
    fun numbers() {
        assertEquals("21.3", Model.trimNum(21.333))
        assertEquals("3", Model.trimNum(3.0))
        assertEquals("150", Model.trimNum(149.6))
        assertEquals("0.25", Model.trimNum(0.25))
        assertEquals("54%", Model.percent("54"))
        assertEquals("21.5 °C", Model.numberWithUnit(e("sensor.t", "21.5", "unit_of_measurement" to "°C")))
        assertEquals("21.50 °C", Model.numberWithUnit(e("sensor.t", "21.5", "unit_of_measurement" to "°C", "display_precision" to 2)))
        assertEquals("80%", Model.numberWithUnit(e("sensor.b", "80", "unit_of_measurement" to "%")))
        assertEquals("Low power", Model.numberWithUnit(e("sensor.m", "low_power", "options" to listOf("low_power", "high"))))
        assertEquals("abc", Model.numberWithUnit(e("sensor.m", "abc")))
    }

    @Test
    fun otherLanguages() {
        Tr.language = { "fr" }
        assertEquals("21,3", Model.trimNum(21.333))
        assertEquals("54 %", Model.percent("54"))
        Tr.language = { "nl" }
        assertEquals("54%", Model.percent("54"))
        assertEquals("1,5 kWh", Model.numberWithUnit(e("sensor.e", "1.5", "unit_of_measurement" to "kWh")))
    }

    @Test
    fun states() {
        assertEquals("#${R.string.st_unavailable}", Model.stateText(e("light.a", "unavailable")))
        assertEquals("50%", Model.stateText(e("light.a", "on", "brightness" to 127.5)))
        assertEquals("#${R.string.st_open} · 40%", Model.stateText(e("cover.a", "open", "current_position" to 40)))
        assertEquals("Song", Model.stateText(e("media_player.a", "playing", "media_title" to "Song")))
        assertEquals("#${R.string.st_detected}", Model.stateText(e("binary_sensor.m", "on", "device_class" to "motion")))
        assertEquals("#${R.string.st_away}", Model.stateText(e("person.a", "not_home")))
        assertEquals("#${R.string.hvac_heat} · 20.5 °", Model.stateText(e("climate.a", "heat", "current_temperature" to 20.5)))
    }

    @Test
    fun numericHistory() {
        assertTrue(Model.isNumeric(e("sensor.t", "21", "unit_of_measurement" to "°C")))
        assertTrue(Model.isNumeric(e("sensor.t", "21")))
        assertFalse(Model.isNumeric(e("sensor.t", "abc")))
        assertFalse(Model.isNumeric(e("light.a", "on")))
    }
}
