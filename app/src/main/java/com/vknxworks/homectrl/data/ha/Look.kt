package com.vknxworks.homectrl.data.ha

import com.vknxworks.homectrl.data.get
import com.vknxworks.homectrl.data.isNull
import com.vknxworks.homectrl.data.list
import com.vknxworks.homectrl.data.obj
import com.vknxworks.homectrl.data.str

/**
 * Home Assistant's colours and icons: named card colours ("red", "#ff0000") to the series' palette, the state
 * colour of an entity, and the icon to draw (look.rs in HomeCtrl for Linux). Icons are Material Design Icons
 * names ("mdi:sofa"); [bundled] says which ones HomeCtrl carries (Pictogrammers, Apache-2.0).
 */
object Look {
    val NAMES = listOf("red", "pink", "purple", "deep-purple", "indigo", "blue", "light-blue", "cyan", "teal", "green", "light-green", "lime", "yellow", "amber", "orange", "deep-orange", "brown", "grey", "blue-grey", "black", "white")

    /** Home Assistant's colour of each name (its CSS variables). */
    val RGB = mapOf(
        "red" to 0xF44336, "pink" to 0xE91E63, "purple" to 0x926BC7, "deep-purple" to 0x6E41AB, "indigo" to 0x3F51B5, "blue" to 0x2196F3,
        "light-blue" to 0x03A9F4, "cyan" to 0x00BCD4, "teal" to 0x009688, "green" to 0x4CAF50, "light-green" to 0x8BC34A, "lime" to 0xCDDC39,
        "yellow" to 0xFFEB3B, "amber" to 0xFFC107, "orange" to 0xFF9800, "deep-orange" to 0xFF6F22, "brown" to 0x795548, "grey" to 0x9E9E9E,
        "blue-grey" to 0x607D8B, "black" to 0x000000, "white" to 0xFFFFFF,
    )

    /** A configured colour as one of the named colours ("accent" for the app's own); null for "state"/none. */
    fun named(c: String?): String? {
        val s = c?.trim()?.lowercase() ?: return null
        return when {
            s.isEmpty() || s == "state" || s == "none" || s == "disabled" -> null
            s == "primary" || s == "accent" -> "accent"
            s == "light-grey" || s == "dark-grey" -> "grey"
            s.startsWith("#") -> hex(s)?.let { (r, g, b) -> nearest(r, g, b) }
            s.startsWith("rgb") -> s.trimStart { !it.isDigit() }.trimEnd(')').split(',').mapNotNull { it.trim().toDoubleOrNull() }.takeIf { it.size >= 3 }?.let { nearest(it[0], it[1], it[2]) }
            s in NAMES -> s
            else -> null
        }
    }

    private fun hex(s: String): Triple<Double, Double, Double>? {
        var h = s.trimStart('#')
        if (h.length == 3) h = h.flatMap { listOf(it, it) }.joinToString("") else h = h.take(6)
        if (h.length != 6) return null
        fun p(i: Int) = h.substring(i, i + 2).toIntOrNull(16)?.toDouble()
        return Triple(p(0) ?: return null, p(2) ?: return null, p(4) ?: return null)
    }

    /** The named colour nearest to an RGB colour (by hue). */
    fun nearest(r0: Double, g0: Double, b0: Double): String {
        val r = r0 / 255
        val g = g0 / 255
        val b = b0 / 255
        val max = maxOf(r, g, b)
        val min = minOf(r, g, b)
        val d = max - min
        if (max < 0.08) return "black"
        if (d / maxOf(max, 1e-6) < 0.18) return "amber"
        var h = when (max) {
            r -> 60 * (((g - b) / d) % 6)
            g -> 60 * ((b - r) / d + 2)
            else -> 60 * ((r - g) / d + 4)
        }
        if (h < 0) h += 360
        return when (h.toInt()) {
            in 0..14, in 346..360 -> "red"
            in 15..24 -> "deep-orange"
            in 25..39 -> "orange"
            in 40..49 -> "amber"
            in 50..64 -> "yellow"
            in 65..79 -> "lime"
            in 80..99 -> "light-green"
            in 100..149 -> "green"
            in 150..174 -> "teal"
            in 175..189 -> "cyan"
            in 190..204 -> "light-blue"
            in 205..234 -> "blue"
            in 235..254 -> "indigo"
            in 255..274 -> "deep-purple"
            in 275..299 -> "purple"
            else -> "pink"
        }
    }

    /** The colour Home Assistant gives an entity in this state (null: none, drawn in the muted colour). */
    fun stateColour(e: Entity): String? {
        val s = e.state
        if (e.unavailable) return null
        return when (e.domain) {
            "light" -> if (s != "on") null else {
                val rgb = e.attr("rgb_color").list.mapNotNull { (it as? kotlinx.serialization.json.JsonPrimitive)?.content?.toDoubleOrNull() }
                if (rgb.size == 3) nearest(rgb[0], rgb[1], rgb[2]) else "amber"
            }
            "switch", "input_boolean", "automation", "script", "sun", "timer" -> if (Model.isOn(e)) "amber" else null
            "fan" -> if (s == "on") "cyan" else null
            "siren" -> if (s == "on") "red" else null
            "humidifier" -> if (s == "on") "blue" else null
            "cover" -> if (Model.isOn(e)) "purple" else null
            "valve" -> if (Model.isOn(e)) "blue" else null
            "climate" -> when (s) {
                "heat" -> "deep-orange"
                "cool" -> "blue"
                "heat_cool" -> "amber"
                "auto" -> "green"
                "dry" -> "orange"
                "fan_only" -> "cyan"
                else -> null
            }
            "water_heater" -> if (s != "off") "orange" else null
            "lock" -> when (s) {
                "locked" -> "green"
                "unlocked", "open", "jammed" -> "red"
                "locking", "unlocking", "opening" -> "orange"
                else -> null
            }
            "alarm_control_panel" -> when (s) {
                "disarmed" -> null
                "triggered" -> "red"
                "arming", "disarming", "pending" -> "orange"
                else -> "green"
            }
            "media_player" -> if (Model.isOn(e)) "light-blue" else null
            "person", "device_tracker" -> if (s == "home") "green" else null
            "vacuum" -> if (Model.isOn(e)) "teal" else null
            "lawn_mower" -> if (Model.isOn(e)) "green" else null
            "update" -> if (s == "on") "orange" else null
            "binary_sensor" -> if (s != "on") null else when (e.deviceClass) {
                "smoke", "gas", "carbon_monoxide", "problem", "safety", "tamper", "battery", "heat" -> "red"
                "moisture", "cold" -> "light-blue"
                else -> "amber"
            }
            "sensor" -> if (e.deviceClass != "battery") null else e.state.toDoubleOrNull()?.let { if (it < 20) "red" else if (it < 50) "orange" else "green" }
            else -> null
        }
    }

    // ------------------------------------------------------------ icons

    /** The icon names HomeCtrl carries (set by the app from its assets). */
    @Volatile var available: Set<String> = emptySet()

    /** "mdi:sofa" when that icon is bundled. */
    fun bundled(name: String?): String? {
        val n = name?.removePrefix("mdi:")?.removePrefix("hass:") ?: return null
        if (n == name) return null
        return if (n in available) "mdi:$n" else null
    }

    private val FALLBACKS: List<Pair<List<String>, String>> = listOf(
        listOf("lightning", "flash", "thunder") to "weather-lightning",
        listOf("weather-night", "moon", "weather-clear-night") to "weather-night",
        listOf("weather-partly", "sun-cloud") to "weather-partly-cloudy",
        listOf("weather-rain", "weather-pouring", "umbrella") to "weather-rainy",
        listOf("snow") to "weather-snowy",
        listOf("fog", "smog", "smoke") to "weather-fog",
        listOf("weather-windy", "weather-tornado", "wind-turbine", "windsock") to "weather-windy",
        listOf("sunny", "white-balance-sunny", "sun") to "weather-sunny",
        listOf("cloud", "cloudy", "weather") to "weather-cloudy",
        listOf("lightbulb", "lamp", "light", "lights", "track-light", "ceiling-light", "floor-lamp", "desk-lamp", "string-lights", "chandelier", "led-", "bulb", "sconce", "spotlight") to "lightbulb",
        listOf("thermometer", "thermostat", "temperature", "radiator", "heat", "fire", "home-thermometer", "hvac") to "thermometer",
        listOf("water", "drop", "humidity", "shower", "pool", "bathtub", "toilet", "faucet", "valve", "pipe") to "water",
        listOf("fan", "air-conditioner", "air-purifier", "air-filter") to "fan",
        listOf("lock-open", "lock-off", "lock-alert") to "lock-open-variant",
        listOf("lock", "key") to "lock",
        listOf("shield", "security", "alarm-panel", "cctv-off") to "shield",
        listOf("door", "gate", "garage") to "door",
        listOf("window", "blind", "blinds", "curtain", "curtains", "roller-shade", "shutter", "awning") to "window-shutter",
        listOf("motion", "walk", "run", "human-greeting") to "motion-sensor",
        listOf("account-group", "account-multiple", "human-male-female") to "account-multiple",
        listOf("account", "person", "human", "face", "user", "baby") to "account",
        listOf("television", "tv", "projector") to "television",
        listOf("speaker", "volume", "music", "radio", "amplifier", "sonos", "headphones") to "speaker",
        listOf("play", "media", "cast", "movie", "filmstrip", "youtube", "spotify", "netflix", "plex") to "play-box-multiple",
        listOf("camera", "cctv", "webcam", "doorbell-video") to "cctv",
        listOf("battery") to "battery",
        listOf("robot", "vacuum", "mower") to "robot-vacuum",
        listOf("map-marker", "crosshairs", "pin", "radar") to "map-marker",
        listOf("map", "earth", "globe", "web", "google-maps") to "map",
        listOf("calendar") to "calendar",
        listOf("alarm", "bell") to "alarm",
        listOf("clock", "timer", "history", "update", "calendar-clock") to "clock-outline",
        listOf("notification", "message", "chat", "email") to "message",
        listOf("power-plug", "power-socket", "socket", "flash-outline", "transmission-tower", "solar", "lightning-bolt", "meter-electric", "current", "ev-station", "car-electric", "energy") to "flash",
        listOf("power") to "power",
        listOf("toggle", "switch") to "toggle-switch",
        listOf("gauge", "chart", "graph", "counter", "speedometer", "meter", "poll", "finance") to "gauge",
        listOf("home", "house", "sofa", "bed", "desk", "office", "floor-plan", "stairs", "door-sliding") to "home",
        listOf("stove", "fridge", "silverware", "food", "coffee", "kettle", "microwave", "dishwasher", "washing", "pot", "chef", "cup", "glass", "fruit", "cake") to "silverware-fork-knife",
        listOf("tree", "flower", "leaf", "sprout", "grass", "nature", "plant", "dog", "cat", "paw", "pine") to "leaf",
        listOf("car", "bike", "bus", "train", "airplane", "truck", "motorbike", "scooter") to "car",
        listOf("cellphone", "phone", "tablet") to "cellphone",
        listOf("wifi", "router", "access-point", "signal") to "wifi",
        listOf("lan", "ethernet", "network", "server", "nas", "database") to "lan",
        listOf("monitor", "desktop", "computer", "laptop", "console") to "monitor",
        listOf("gamepad", "controller", "xbox", "playstation", "nintendo") to "gamepad-variant",
        listOf("printer", "3d") to "printer-3d",
        listOf("view-dashboard", "view-grid", "view-quilt", "view-module", "apps", "widgets", "dashboard") to "view-dashboard",
        listOf("format-list", "clipboard", "checkbox", "check-all", "list", "todo", "cart", "shopping") to "format-list-bulleted",
        listOf("check") to "check",
        listOf("information", "info") to "information-outline",
        listOf("alert", "warning", "exclamation") to "alert",
        listOf("cog", "gear", "settings", "tools", "wrench", "hammer", "tune") to "cog",
        listOf("script", "code", "file", "text", "note", "book", "script-text") to "script-text",
        listOf("robot-happy", "auto", "creation", "magic") to "creation",
        listOf("star") to "star",
        listOf("heart") to "heart-pulse",
        listOf("trash", "delete") to "delete",
        listOf("refresh", "sync", "reload", "restart") to "refresh",
        listOf("eye") to "eye",
        listOf("gesture", "button", "remote", "hand") to "gesture-tap-button",
        listOf("help", "question") to "help-circle-outline",
        listOf("palette", "brush", "color") to "palette",
        listOf("link", "open-in-new") to "link",
        listOf("plus", "add") to "plus",
        listOf("minus") to "minus",
        listOf("arrow-up", "chevron-up") to "chevron-up",
        listOf("arrow-down", "chevron-down") to "chevron-down",
        listOf("arrow-left", "chevron-left") to "chevron-left",
        listOf("arrow-right", "chevron-right") to "chevron-right",
        listOf("magnify", "search") to "magnify",
        listOf("microphone", "voice") to "microphone",
        listOf("image", "picture", "photo") to "image",
    )

    /** The bundled icon, or the closest one HomeCtrl has for an unbundled name. */
    fun mdi(name: String?): String? {
        bundled(name)?.let { return it }
        val n = name?.removePrefix("mdi:")?.removePrefix("hass:")?.takeIf { it != name } ?: return null
        val tokens = n.split('-')
        for ((words, icon) in FALLBACKS) {
            if (words.any { w -> if (w.contains('-')) n.contains(w) else w in tokens }) return "mdi:$icon"
        }
        return null
    }

    /** HomeCtrl's own icon for an entity, when Home Assistant names none. */
    fun modelIcon(e: Entity): String {
        val on = Model.isOn(e)
        val n = when (e.domain) {
            "light" -> if (on) "lightbulb-on" else "lightbulb-outline"
            "switch", "input_boolean" -> if (on) "toggle-switch-variant" else "toggle-switch-variant-off"
            "fan" -> if (on) "fan" else "fan-off"
            "cover" -> when (e.deviceClass) {
                "door" -> if (on) "door-open" else "door-closed"
                "garage" -> if (on) "garage-open" else "garage"
                "gate" -> if (on) "gate-open" else "gate"
                "window" -> if (on) "window-open" else "window-closed"
                "blind", "shade" -> if (on) "blinds-open" else "blinds"
                "curtain" -> if (on) "curtains" else "curtains-closed"
                "awning" -> "awning-outline"
                else -> if (on) "window-shutter-open" else "window-shutter"
            }
            "climate" -> "thermostat"
            "water_heater" -> "water-boiler"
            "humidifier" -> if (on) "air-humidifier" else "air-humidifier-off"
            "valve" -> if (on) "valve-open" else "valve-closed"
            "media_player" -> when (e.deviceClass) {
                "tv" -> if (on) "television-play" else "television"
                "speaker" -> if (on) "speaker-play" else "speaker"
                "receiver" -> "audio-video"
                else -> if (on) "cast-connected" else "cast"
            }
            "lock" -> when (e.state) { "locked" -> "lock"; "jammed" -> "lock-alert"; else -> "lock-open-variant" }
            "alarm_control_panel" -> when (e.state) { "disarmed" -> "shield-off"; "triggered" -> "bell-ring"; "armed_home" -> "shield-home"; "armed_night" -> "shield-moon"; "armed_vacation" -> "shield-airplane"; else -> "shield-lock" }
            "vacuum" -> "robot-vacuum"
            "lawn_mower" -> "robot-mower"
            "siren" -> "alarm-light"
            "camera" -> "cctv"
            "weather" -> weatherIcon(e.state)
            "scene" -> "palette"
            "script" -> "script-text"
            "automation" -> if (on) "robot" else "robot-off"
            "button", "input_button" -> "gesture-tap-button"
            "input_number", "number" -> "ray-vertex"
            "input_select", "select" -> "format-list-bulleted"
            "input_text", "text" -> "form-textbox"
            "input_datetime" -> if (e.attr("has_date").toString() == "true") "calendar" else "clock-outline"
            "counter" -> "counter"
            "timer" -> if (on) "timer" else "timer-outline"
            "person" -> "account"
            "device_tracker" -> if (on) "map-marker" else "map-marker-remove"
            "sun" -> if (e.state == "above_horizon") "white-balance-sunny" else "weather-night"
            "update" -> if (e.state == "on") "package-up" else "package"
            "event" -> "gesture-tap-button"
            "zone" -> "map-marker-radius"
            "todo" -> "clipboard-list"
            "calendar" -> "calendar"
            "remote" -> "remote"
            "sensor" -> sensorIcon(e)
            "binary_sensor" -> when (e.deviceClass) {
                "door" -> if (on) "door-open" else "door-closed"
                "garage_door" -> if (on) "garage-open" else "garage"
                "window" -> if (on) "window-open" else "window-closed"
                "opening" -> if (on) "square-outline" else "square"
                "motion", "occupancy", "presence" -> if (on) "motion-sensor" else "motion-sensor-off"
                "moisture" -> if (on) "water" else "water-off"
                "smoke" -> if (on) "smoke-detector-variant-alert" else "smoke-detector-variant"
                "gas", "carbon_monoxide" -> if (on) "alert" else "check-circle"
                "battery" -> if (on) "battery-alert" else "battery"
                "battery_charging" -> if (on) "battery-charging" else "battery"
                "connectivity" -> if (on) "check-network-outline" else "close-network-outline"
                "lock" -> if (on) "lock-open-variant" else "lock"
                "light" -> if (on) "brightness-7" else "brightness-5"
                "power", "plug" -> if (on) "power-plug" else "power-plug-off"
                "problem", "safety", "tamper" -> if (on) "alert-circle" else "check-circle"
                "sound" -> if (on) "music-note" else "music-note-off"
                "heat" -> if (on) "fire" else "thermometer"
                "cold" -> if (on) "snowflake" else "thermometer"
                "vibration" -> if (on) "vibrate" else "crop-portrait"
                "running" -> if (on) "play" else "stop"
                "update" -> if (on) "package-up" else "package"
                else -> if (on) "checkbox-marked-circle" else "radiobox-blank"
            }
            else -> "checkbox-blank-circle-outline"
        }
        return "mdi:$n"
    }

    private fun sensorIcon(e: Entity): String = when (e.deviceClass) {
        "temperature" -> "thermometer"
        "humidity", "moisture" -> "water-percent"
        "precipitation", "precipitation_intensity", "water" -> "water"
        "battery" -> {
            val v = e.state.toDoubleOrNull() ?: 100.0
            when {
                v < 5 -> "battery-outline"
                v >= 95 -> "battery"
                else -> "battery-${((v + 5) / 10).toInt().coerceIn(1, 9) * 10}"
            }
        }
        "power", "energy", "voltage", "current", "apparent_power", "reactive_power", "power_factor" -> "flash"
        "illuminance", "irradiance" -> "brightness-5"
        "timestamp", "date", "duration" -> "clock-outline"
        "wind_speed" -> "weather-windy"
        "signal_strength" -> "wifi"
        "pressure", "atmospheric_pressure" -> "gauge"
        "monetary" -> "cash"
        "gas" -> "meter-gas"
        "aqi", "pm25", "pm10", "volatile_organic_compounds" -> "air-filter"
        "carbon_dioxide" -> "molecule-co2"
        "carbon_monoxide" -> "molecule-co"
        "speed" -> "speedometer"
        "weight" -> "weight"
        "distance" -> "ruler-square"
        "enum" -> "format-list-bulleted"
        else -> "eye"
    }

    fun weatherIcon(state: String) = when (state) {
        "sunny" -> "weather-sunny"
        "clear-night" -> "weather-night"
        "partlycloudy" -> "weather-partly-cloudy"
        "cloudy" -> "weather-cloudy"
        "fog" -> "weather-fog"
        "rainy" -> "weather-rainy"
        "pouring" -> "weather-pouring"
        "lightning" -> "weather-lightning"
        "lightning-rainy" -> "weather-lightning-rainy"
        "snowy" -> "weather-snowy"
        "snowy-rainy" -> "weather-snowy-rainy"
        "hail" -> "weather-hail"
        "windy" -> "weather-windy"
        "windy-variant" -> "weather-windy-variant"
        "exceptional" -> "alert-circle-outline"
        else -> "weather-cloudy"
    }

    /** The icon Home Assistant would draw: configured, the entity's own, its kind's from the server, else ours. */
    fun entityIcon(c: Conn?, e: Entity, configured: String? = null): String {
        mdi(configured)?.let { return it }
        val reg = c?.meta?.value?.registry?.get(e.id)?.icon
        bundled(e.attrStr("icon") ?: reg)?.let { return it }
        c?.let { haIcon(it, e) }?.let { bundled(it) }?.let { return it }
        if (e.domain !in setOf("lock", "cover", "binary_sensor", "alarm_control_panel", "weather", "sun")) {
            mdi(reg ?: e.attrStr("icon"))?.let { return it }
        }
        return modelIcon(e)
    }

    /** The icon from Home Assistant's icon translations for this kind, state or range. */
    fun haIcon(c: Conn, e: Entity): String? {
        val icons = c.meta.value.icons
        val dom = icons[e.domain]
        if (dom.isNull) return null
        val dc = e.deviceClass
        val entry = if (dc.isNotEmpty() && dom[dc].obj != null) dom[dc] else dom["_"]
        entry["state"][e.state].str?.let { return it }
        val r = entry["range"].obj
        val v = e.state.toDoubleOrNull()
        if (r != null && v != null) {
            val steps = r.mapNotNull { (k, i) -> k.toDoubleOrNull()?.let { it to i.str } }.filter { it.second != null }.sortedBy { it.first }
            (steps.lastOrNull { v >= it.first } ?: steps.firstOrNull())?.second?.let { return it }
        }
        return entry["default"].str ?: dom["_"]["default"].str
    }
}
