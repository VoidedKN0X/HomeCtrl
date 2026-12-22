package com.vknxworks.homectrl.data.ha

import com.vknxworks.homectrl.data.get
import com.vknxworks.homectrl.data.list
import com.vknxworks.homectrl.data.str
import com.vknxworks.homectrl.notify.Battery
import com.vknxworks.homectrl.notify.Sensors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MiscTest {
    @Test
    fun times() {
        assertEquals("2026-01-02T03:04:05Z", Rest.iso(1767323045).replace("+00:00", "Z"))
        assertEquals(1767323045.5, Rest.parseTime("2026-01-02T03:04:05.500000+00:00")!!, 1e-6)
        assertEquals(1767323045.0, Rest.parseTime("2026-01-02T04:04:05+01:00")!!, 1e-6)
        assertEquals(null, Rest.parseTime("never"))
    }

    @Test
    fun notifyService() {
        assertEquals("notify.mobile_app_fairphone_6", Sensors.notifyService("Fairphone 6"))
        assertEquals("notify.mobile_app_sam_s_phone", Sensors.notifyService("Sam's phone!"))
    }

    @Test
    fun batterySensors() {
        assertTrue(Sensors.definitions(Battery()).isEmpty())
        val defs = Sensors.definitions(Battery(present = true, percent = 54.4, state = "charging", charging = true, temperature = 31.25))
        assertEquals(listOf("battery_level", "battery_state", "is_charging", "battery_temperature"), defs.map { it.first })
        assertEquals("54", defs[0].second["state"].toString())
        val states = Sensors.states(Battery(present = true, percent = 80.0, state = "discharging"), { "dev_$it" }).list
        assertEquals("dev_battery_level", states[0]["unique_id"].str)
        assertTrue(states[1]["attributes"]["options"].list.isNotEmpty())
    }
}
