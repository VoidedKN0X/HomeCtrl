package com.vknxworks.homectrl.data.ha

import com.vknxworks.homectrl.data.get
import com.vknxworks.homectrl.data.list
import com.vknxworks.homectrl.data.str
import com.vknxworks.homectrl.notify.Battery
import com.vknxworks.homectrl.notify.Sensors
import com.vknxworks.homectrl.ui.dash.Md
import com.vknxworks.homectrl.ui.dash.MdBlock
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

    @Test
    fun markdown() {
        val b = Md.blocks("# Title\n\n**Hi** *there*\n- a\n- b\n1. one\n> quote\n---\nline one<br>line two <ha-icon icon=\"mdi:x\"></ha-icon>")
        assertEquals(MdBlock.Heading(1, "Title"), b[0])
        assertEquals(MdBlock.Para("**Hi** *there*"), b[1])
        assertEquals(MdBlock.Item("a", null), b[2])
        assertEquals(MdBlock.Item("one", "1."), b[4])
        assertEquals(MdBlock.Quote("quote"), b[5])
        assertEquals(MdBlock.Rule, b[6])
        assertEquals(MdBlock.Para("line one line two"), b[7])
    }

    @Test
    fun oauthPage() {
        val p = OAuthFlow.page("You're <signed> in", "Go back", "Back")
        assertTrue(p.startsWith("HTTP/1.1 200 OK"))
        assertTrue(p.contains("&lt;signed&gt;") && p.contains("homectrl://signed-in"))
        val body = p.substringAfter("\r\n\r\n")
        assertTrue(p.contains("Content-Length: ${body.toByteArray().size}"))
    }
}
