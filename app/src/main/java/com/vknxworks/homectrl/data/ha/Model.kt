package com.vknxworks.homectrl.data.ha

import com.vknxworks.homectrl.R
import com.vknxworks.homectrl.data.isNumber
import com.vknxworks.homectrl.data.isString
import com.vknxworks.homectrl.data.long
import com.vknxworks.homectrl.data.list
import com.vknxworks.homectrl.data.num
import kotlinx.serialization.json.JsonArray
import java.util.Locale

/** Texts in the phone's language, outside of the UI (set up by the app; ids in tests). */
object Tr {
    var get: (Int) -> String = { "#$it" }
    var fmt: (Int, Array<out Any>) -> String = { id, a -> "#$id ${a.joinToString()}" }
    var language: () -> String = { Locale.getDefault().language }

    fun t(id: Int) = get(id)
    fun f(id: Int, vararg args: Any) = fmt(id, args)
}

/**
 * What HomeCtrl knows about each kind of entity: whether it's "on", how its state reads in your language, and
 * what a tap on its icon does (as model.rs in HomeCtrl for Linux).
 */
object Model {
    /** Domains with a tile on the dashboard (in this order on "All"). */
    val DOMAINS = listOf(
        "light", "switch", "fan", "cover", "climate", "water_heater", "humidifier", "media_player", "lock", "alarm_control_panel", "vacuum", "valve", "siren", "camera", "weather", "scene",
        "script", "automation", "button", "input_boolean", "input_number", "input_select", "input_text", "input_datetime", "input_button", "number", "select", "text", "counter", "timer", "sensor",
        "binary_sensor", "person", "device_tracker", "sun", "update", "event", "lawn_mower",
    )

    fun domainName(d: String): String = Tr.t(
        when (d) {
            "light" -> R.string.d_lights
            "switch" -> R.string.d_switches
            "fan" -> R.string.d_fans
            "cover" -> R.string.d_covers
            "climate" -> R.string.d_climate
            "water_heater" -> R.string.d_water_heaters
            "humidifier" -> R.string.d_humidifiers
            "media_player" -> R.string.d_media_players
            "lock" -> R.string.d_locks
            "alarm_control_panel" -> R.string.d_alarm_panels
            "vacuum" -> R.string.d_vacuums
            "lawn_mower" -> R.string.d_lawn_mowers
            "valve" -> R.string.d_valves
            "siren" -> R.string.d_sirens
            "camera" -> R.string.d_cameras
            "weather" -> R.string.d_weather
            "scene" -> R.string.d_scenes
            "script" -> R.string.d_scripts
            "automation" -> R.string.d_automations
            "button", "input_button" -> R.string.d_buttons
            "input_boolean" -> R.string.d_toggles
            "input_number", "number" -> R.string.d_numbers
            "input_select", "select" -> R.string.d_choices
            "input_text", "text" -> R.string.d_texts
            "input_datetime", "date", "time", "datetime" -> R.string.d_dates
            "counter" -> R.string.d_counters
            "timer" -> R.string.d_timers
            "sensor" -> R.string.d_sensors
            "binary_sensor" -> R.string.d_binary_sensors
            "person" -> R.string.d_people
            "device_tracker" -> R.string.d_devices
            "sun" -> R.string.d_sun
            "update" -> R.string.d_updates
            "event" -> R.string.d_events
            "air_quality" -> R.string.d_air_quality
            "calendar" -> R.string.d_calendars
            "remote" -> R.string.d_remotes
            "todo" -> R.string.d_todo
            "zone" -> R.string.d_zones
            "image", "image_processing" -> R.string.d_images
            "tts" -> R.string.d_tts
            "stt" -> R.string.d_stt
            "conversation" -> R.string.d_conversation
            "notify" -> R.string.d_notify
            "group" -> R.string.d_groups
            else -> R.string.other
        },
    )

    /** The entity is "on" in the widest sense (its tile shows the accent). */
    fun isOn(e: Entity): Boolean = when (e.domain) {
        "cover", "valve" -> e.state in setOf("open", "opening", "closing")
        "lock" -> e.state in setOf("unlocked", "unlocking", "open", "opening", "jammed")
        "media_player" -> e.state in setOf("playing", "on", "paused", "buffering")
        "climate", "water_heater" -> e.state !in setOf("off", "unavailable", "unknown")
        "vacuum", "lawn_mower" -> e.state in setOf("cleaning", "returning", "mowing")
        "alarm_control_panel" -> e.state.startsWith("armed") || e.state == "triggered"
        "person", "device_tracker" -> e.state == "home"
        "timer" -> e.state == "active"
        "sun" -> e.state == "above_horizon"
        else -> e.state == "on"
    }

    /** A tap on the icon does something straight away (rather than opening the details). */
    fun hasQuickAction(e: Entity): Boolean {
        if (e.unavailable && e.domain !in setOf("scene", "script", "button", "input_button")) return false
        return e.domain in setOf("light", "switch", "fan", "input_boolean", "automation", "siren", "humidifier", "cover", "lock", "scene", "script", "button", "input_button", "media_player", "valve")
    }

    /** (domain, service) for the icon tap. */
    fun quickAction(e: Entity): Pair<String, String> {
        val s = when (e.domain) {
            "cover" -> if (isOn(e)) "close_cover" else "open_cover"
            "valve" -> if (isOn(e)) "close_valve" else "open_valve"
            "lock" -> if (e.state == "locked") "unlock" else "lock"
            "scene" -> "turn_on"
            "script" -> if (e.state == "on") "turn_off" else "turn_on"
            "button", "input_button" -> "press"
            "media_player" -> "media_play_pause"
            else -> "toggle"
        }
        return e.domain to s
    }

    /** Changing it needs a confirmation (unlocking, opening a lock, disarming). */
    fun needsConfirm(e: Entity, service: String): Boolean =
        (e.domain == "lock" && (service == "unlock" || service == "open")) || (e.domain == "alarm_control_panel" && service.startsWith("alarm_disarm"))

    /** The entity's history makes a line graph (numbers), else a timeline. */
    fun isNumeric(e: Entity): Boolean = when (e.domain) {
        "sensor", "number", "input_number", "counter" -> e.attr("unit_of_measurement").isString || e.attr("state_class").isString || e.state.toDoubleOrNull() != null
        else -> false
    }

    fun mediaState(e: Entity): String = Tr.t(
        when (e.state) {
            "playing" -> R.string.st_playing
            "paused" -> R.string.st_paused
            "idle" -> R.string.st_idle
            "standby" -> R.string.st_standby
            "buffering" -> R.string.st_buffering
            "on" -> R.string.on
            "off" -> R.string.off
            "unavailable" -> R.string.st_unavailable
            else -> R.string.st_unknown
        },
    )

    /** The state in words. */
    fun stateText(e: Entity): String {
        val s = e.state
        if (s == "unavailable") return Tr.t(R.string.st_unavailable)
        if (s == "unknown") return Tr.t(R.string.st_unknown)
        return when (e.domain) {
            "sensor", "number", "input_number", "counter" -> numberWithUnit(e)
            "binary_sensor" -> binaryText(e.deviceClass, s == "on")
            "cover", "valve" -> {
                val base = Tr.t(
                    when (s) {
                        "open" -> R.string.st_open
                        "closed" -> R.string.st_closed
                        "opening" -> R.string.st_opening
                        "closing" -> R.string.st_closing
                        else -> return s
                    },
                )
                val p = e.attrNum("current_position")
                if (p != null && s == "open" && p < 100) "$base · ${percent("%.0f".format(Locale.ROOT, p))}" else base
            }
            "lock" -> when (s) {
                "locked" -> Tr.t(R.string.st_locked)
                "unlocked" -> Tr.t(R.string.st_unlocked)
                "locking" -> Tr.t(R.string.st_locking)
                "unlocking" -> Tr.t(R.string.st_unlocking)
                "jammed" -> Tr.t(R.string.st_jammed)
                "open" -> Tr.t(R.string.st_open)
                "opening" -> Tr.t(R.string.st_opening)
                else -> s
            }
            "light" -> if (s == "on") e.attrNum("brightness")?.let { percent("%.0f".format(Locale.ROOT, Math.round(it / 255.0 * 100.0).toDouble())) } ?: Tr.t(R.string.on) else Tr.t(R.string.off)
            "fan" -> if (s == "on") e.attrNum("percentage")?.takeIf { it > 0 }?.let { percent("%.0f".format(Locale.ROOT, it)) } ?: Tr.t(R.string.on) else Tr.t(R.string.off)
            "climate" -> {
                val mode = hvacText(s)
                e.attrNum("current_temperature")?.let { "$mode · ${temp(it)}" } ?: mode
            }
            "water_heater" -> e.attrNum("temperature")?.let { "${modeText(s)} · ${temp(it)}" } ?: modeText(s)
            "media_player" -> {
                val title = e.attrStr("media_title")
                if (title != null && (s == "playing" || s == "paused")) title
                else if (s in setOf("playing", "paused", "idle", "standby", "buffering", "on", "off")) mediaState(e) else s
            }
            "weather" -> {
                val w = weatherText(s)
                e.attrNum("temperature")?.let { "$w · ${trimNum(it)}${e.attrStr("temperature_unit") ?: "°"}" } ?: w
            }
            "person", "device_tracker" -> when (s) {
                "home" -> Tr.t(R.string.st_home)
                "not_home" -> Tr.t(R.string.st_away)
                else -> s
            }
            "sun" -> Tr.t(if (s == "above_horizon") R.string.st_above_horizon else R.string.st_below_horizon)
            "vacuum", "lawn_mower" -> when (s) {
                "cleaning" -> Tr.t(R.string.st_cleaning)
                "mowing" -> Tr.t(R.string.st_mowing)
                "docked" -> Tr.t(R.string.st_docked)
                "returning" -> Tr.t(R.string.st_returning)
                "idle" -> Tr.t(R.string.st_idle)
                "paused" -> Tr.t(R.string.st_paused)
                "error" -> Tr.t(R.string.st_error)
                else -> s
            }
            "alarm_control_panel" -> alarmText(s)
            "timer" -> when (s) {
                "active" -> Tr.t(R.string.st_running)
                "paused" -> Tr.t(R.string.st_paused)
                "idle" -> Tr.t(R.string.st_idle)
                else -> s
            }
            "update" -> Tr.t(if (s == "on") R.string.st_update_available else R.string.st_up_to_date)
            "scene", "button", "input_button", "event" -> Rest.parseTime(s)?.let { Fmt.relative(it) } ?: Tr.t(R.string.never)
            "automation", "script" -> Tr.t(if (e.domain == "script" && s == "on") R.string.st_running else if (s == "on") R.string.on else R.string.off)
            "input_datetime" -> s
            else -> when (s) {
                "on" -> Tr.t(R.string.on)
                "off" -> Tr.t(R.string.off)
                else -> s
            }
        }
    }

    /** The mode above a thermostat's target: HVAC mode, the water heater's mode, or on/off. */
    fun hvacTextOr(e: Entity): String = when (e.domain) {
        "climate" -> hvacText(e.state)
        "water_heater" -> modeText(e.state)
        else -> stateText(e)
    }

    fun binaryText(cls: String, on: Boolean): String = Tr.t(
        when (cls) {
            "door", "garage_door", "opening", "window" -> if (on) R.string.st_open else R.string.st_closed
            "motion", "occupancy", "presence", "smoke", "gas", "carbon_monoxide", "sound", "vibration", "tamper" -> if (on) R.string.st_detected else R.string.st_clear
            "moisture" -> if (on) R.string.st_wet else R.string.st_dry
            "battery" -> if (on) R.string.st_low else R.string.st_normal
            "battery_charging" -> if (on) R.string.st_charging else R.string.st_not_charging
            "connectivity" -> if (on) R.string.st_connected else R.string.st_disconnected
            "lock" -> if (on) R.string.st_unlocked else R.string.st_locked
            "plug" -> if (on) R.string.st_plugged_in else R.string.st_unplugged
            "problem", "safety" -> if (on) R.string.st_problem else R.string.st_ok
            "running" -> if (on) R.string.st_running else R.string.st_not_running
            "heat" -> if (on) R.string.st_hot else R.string.st_normal
            "cold" -> if (on) R.string.st_cold else R.string.st_normal
            "update" -> if (on) R.string.st_update_available else R.string.st_up_to_date
            else -> if (on) R.string.on else R.string.off
        },
    )

    fun hvacText(m: String): String = Tr.t(
        when (m) {
            "off" -> R.string.off
            "heat" -> R.string.hvac_heat
            "cool" -> R.string.hvac_cool
            "heat_cool" -> R.string.hvac_heat_cool
            "auto" -> R.string.hvac_auto
            "dry" -> R.string.hvac_dry
            "fan_only" -> R.string.hvac_fan_only
            else -> R.string.st_unknown
        },
    )

    fun modeText(m: String): String = when (m) {
        "off" -> Tr.t(R.string.off)
        "eco" -> Tr.t(R.string.wh_eco)
        "electric" -> Tr.t(R.string.wh_electric)
        "gas" -> Tr.t(R.string.wh_gas)
        "heat_pump" -> Tr.t(R.string.wh_heat_pump)
        "high_demand" -> Tr.t(R.string.wh_high_demand)
        "performance" -> Tr.t(R.string.wh_performance)
        else -> capitalise(m)
    }

    fun alarmText(s: String): String = Tr.t(
        when (s) {
            "disarmed" -> R.string.al_disarmed
            "armed_home" -> R.string.al_armed_home
            "armed_away" -> R.string.al_armed_away
            "armed_night" -> R.string.al_armed_night
            "armed_vacation" -> R.string.al_armed_vacation
            "armed_custom_bypass" -> R.string.al_armed_custom
            "pending" -> R.string.al_pending
            "arming" -> R.string.al_arming
            "disarming" -> R.string.al_disarming
            "triggered" -> R.string.al_triggered
            else -> R.string.st_unknown
        },
    )

    fun weatherText(s: String): String = Tr.t(
        when (s) {
            "clear-night" -> R.string.w_clear_night
            "cloudy" -> R.string.w_cloudy
            "exceptional" -> R.string.w_exceptional
            "fog" -> R.string.w_fog
            "hail" -> R.string.w_hail
            "lightning" -> R.string.w_lightning
            "lightning-rainy" -> R.string.w_thunderstorms
            "partlycloudy" -> R.string.w_partly_cloudy
            "pouring" -> R.string.w_pouring
            "rainy" -> R.string.w_rainy
            "snowy" -> R.string.w_snowy
            "snowy-rainy" -> R.string.w_sleet
            "sunny" -> R.string.w_sunny
            "windy", "windy-variant" -> R.string.w_windy
            else -> R.string.st_unknown
        },
    )

    fun capitalise(s: String): String = s.replace('_', ' ').replaceFirstChar { it.uppercase() }

    private val nonEnglish: Boolean get() = Tr.language() != "en"

    /** A number without needless decimals: 21.333 → "21.3", 3.0 → "3" (decimal comma outside English). */
    fun trimNum(v: Double): String {
        val decimals = if (kotlin.math.abs(v) >= 100) 0 else if (kotlin.math.abs(v) >= 10) 1 else 2
        var s = "%.${decimals}f".format(Locale.ROOT, v)
        if (s.contains('.')) s = s.trimEnd('0').trimEnd('.')
        if (s == "-0") s = "0"
        return if (nonEnglish) s.replace('.', ',') else s
    }

    fun temp(v: Double) = "${trimNum(v)} °"

    /** A percentage as Home Assistant writes it in the app's language: "54%" (en, nl), "54 %" (fr, de). */
    fun percent(n: String): String = if (Tr.language() == "fr" || Tr.language() == "de") "$n %" else "$n%"

    /** A sensor's value with its unit, its timestamp as a time, or its text. */
    fun numberWithUnit(e: Entity): String {
        if (e.deviceClass == "timestamp") Rest.parseTime(e.state)?.let { return Fmt.relative(it) }
        val unit = e.attrStr("unit_of_measurement").orEmpty()
        val v = e.state.toDoubleOrNull()
        if (v != null && e.state.any { it.isDigit() }) {
            val p = e.attr("display_precision").long
            val num = if (p != null) {
                val s = "%.${p.coerceIn(0, 10)}f".format(Locale.ROOT, v)
                if (nonEnglish) s.replace('.', ',') else s
            } else trimNum(v)
            return when {
                unit.isEmpty() -> num
                unit == "%" -> percent(num)
                else -> "$num $unit"
            }
        }
        return if (e.attr("options") is JsonArray) capitalise(e.state) else e.state
    }

    /** Only the state, without units or what's playing (glance and badges). */
    fun stateOnly(e: Entity): String = when (e.domain) {
        "weather" -> weatherText(e.state)
        "media_player" -> mediaState(e)
        else -> stateText(e)
    }

    /** Feature bits of an entity's supported_features. */
    fun supports(e: Entity, bit: Long) = e.supported and bit != 0L

    /** The colour modes a light supports beyond on/off. */
    fun colourModes(e: Entity): List<String> = e.attr("supported_color_modes").list.mapNotNull { (it as? kotlinx.serialization.json.JsonPrimitive)?.content }

    fun dimmable(e: Entity) = colourModes(e).any { it != "onoff" } || e.attr("brightness").isNumber
}
