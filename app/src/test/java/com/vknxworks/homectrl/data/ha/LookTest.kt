package com.vknxworks.homectrl.data.ha

import com.vknxworks.homectrl.data.jo
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LookTest {
    @Test
    fun colours() {
        assertEquals("red", Look.named("red"))
        assertEquals("red", Look.named("#ff0000"))
        assertEquals("blue", Look.named("#2196F3"))
        assertNull(Look.named("state"))
        assertEquals("amber", Look.nearest(255.0, 255.0, 250.0))
        assertEquals("accent", Look.named("primary"))
        assertEquals("green", Look.named("rgb(76, 175, 80)"))
    }

    @Test
    fun stateColours() {
        assertEquals("amber", Look.stateColour(Entity("light.a", "on")))
        assertEquals("red", Look.stateColour(Entity("light.a", "on", jo("rgb_color" to listOf(255, 0, 0)) as JsonObject)))
        assertEquals("deep-orange", Look.stateColour(Entity("climate.a", "heat")))
        assertEquals("red", Look.stateColour(Entity("lock.a", "unlocked")))
        assertEquals("red", Look.stateColour(Entity("sensor.b", "10", jo("device_class" to "battery") as JsonObject)))
        assertNull(Look.stateColour(Entity("light.a", "unavailable")))
    }

    @Test
    fun icons() {
        // The icons HomeCtrl bundles (the same file as HomeCtrl for Linux).
        val tsv = File("src/main/assets/mdi.tsv").takeIf { it.exists() } ?: File("app/src/main/assets/mdi.tsv")
        Look.available = tsv.readLines().map { it.substringBefore('\t') }.toSet()
        assertEquals("mdi:sofa", Look.mdi("mdi:sofa"))
        assertEquals("mdi:lock-open-variant", Look.mdi("mdi:lock-open-variant"))
        assertEquals("mdi:lightbulb", Look.mdi("mdi:ceiling-light-zz"))
        assertEquals("mdi:weather-lightning", Look.mdi("mdi:weather-lightning-zz"))
        assertNull(Look.mdi("mdi:zzzz"))
        assertNull(Look.mdi("sofa"))
        // Every icon HomeCtrl picks itself is bundled.
        for (d in Model.DOMAINS + listOf("zone", "todo", "calendar", "remote")) {
            for (s in listOf("on", "off", "open", "closed", "locked", "unlocked", "home", "heat", "above_horizon", "15", "95")) {
                for (dc in listOf("", "door", "window", "motion", "battery", "temperature", "tv", "garage", "smoke")) {
                    val icon = Look.modelIcon(Entity("$d.x", s, jo("device_class" to dc) as JsonObject))
                    assertEquals(icon, Look.bundled(icon))
                }
            }
        }
        for (w in listOf("sunny", "clear-night", "partlycloudy", "cloudy", "fog", "rainy", "pouring", "lightning", "lightning-rainy", "snowy", "snowy-rainy", "hail", "windy", "windy-variant", "exceptional")) {
            assertEquals("mdi:" + Look.weatherIcon(w), Look.bundled("mdi:" + Look.weatherIcon(w)))
        }
    }

    /** Every icon name the app's code, custom cards and bundled data use is in the bundled set, so none falls back to a generic icon. */
    @Test
    fun referencedIconsAreBundled() {
        val main = File("src/main").takeIf { it.exists() } ?: File("app/src/main")
        val bundled = File(main, "assets/mdi.tsv").readLines().map { it.substringBefore('\t') }.toSet()
        val name = Regex("""(?:mdi|hass):([a-z0-9-]+)(?=["\\])""")
        val missing = sortedSetOf<String>()
        var seen = 0
        val files = File(main, "java").walk().filter { it.extension == "kt" } + File(main, "assets/vacuum-platforms.json")
        for (f in files) for (m in name.findAll(f.readText())) {
            seen++
            if (m.groupValues[1] !in bundled) missing += "${f.name}: ${m.groupValues[1]}"
        }
        for (l in listOf("0", "1", "2", "3", "negative-1")) assertTrue("home-floor-$l", "home-floor-$l" in bundled)
        assertTrue("only $seen icon names found", seen > 100)
        assertEquals(emptySet<String>(), missing)
    }
}
