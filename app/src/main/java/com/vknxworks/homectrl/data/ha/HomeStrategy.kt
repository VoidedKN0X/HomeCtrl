package com.vknxworks.homectrl.data.ha

import com.vknxworks.homectrl.R
import com.vknxworks.homectrl.data.bool
import com.vknxworks.homectrl.data.get
import com.vknxworks.homectrl.data.jo
import com.vknxworks.homectrl.data.list
import com.vknxworks.homectrl.data.str
import com.vknxworks.homectrl.data.strings
import com.vknxworks.homectrl.data.with
import kotlinx.serialization.json.JsonElement

/**
 * Home Assistant's Overview (the "home" dashboard strategy since 2025.12), generated as its frontend does it: the
 * entities you use most, the summaries, floors and areas, and a page per area and per kind (home_strategy.rs).
 */
object HomeStrategy {
    private class Kind(val domain: String, val classes: List<String> = emptyList())

    private val LIGHT = listOf(Kind("light"))
    private val CLIMATE = listOf(
        Kind("climate"), Kind("humidifier"), Kind("fan"), Kind("water_heater"),
        Kind("cover", listOf("awning", "blind", "curtain", "shade", "shutter", "window", "none")),
        Kind("binary_sensor", listOf("window")),
    )
    private val SECURITY = listOf(
        Kind("camera"), Kind("alarm_control_panel"), Kind("lock"),
        Kind("cover", listOf("door", "garage", "gate", "window")),
        Kind("binary_sensor", listOf("lock", "door", "window", "garage_door", "opening", "motion", "occupancy", "presence", "tamper", "smoke", "gas", "carbon_monoxide", "safety", "sound", "vibration")),
    )
    private val MEDIA = listOf(Kind("media_player"))
    private val MAINTENANCE = listOf(Kind("sensor", listOf("battery")), Kind("binary_sensor", listOf("battery", "problem")))
    private val HIDDEN = setOf("automation", "configurator", "conversation", "device_tracker", "event", "geo_location", "image_processing", "notify", "persistent_notification", "script", "stt", "sun", "tag", "todo", "tts", "wake_word", "zone", "assist_satellite", "update", "person", "ai_task")

    private class Home(val c: Conn, val ids: List<String>) {
        fun primary(id: String) = c.meta.value.registry[id]?.category != true
        fun isKind(id: String, kinds: List<Kind>, primary: Boolean): Boolean {
            val dom = id.substringBefore('.')
            val dc = c.entity(id)?.deviceClass.orEmpty()
            return kinds.any { k -> k.domain == dom && (k.classes.isEmpty() || k.classes.any { cl -> if (cl == "none") dc.isEmpty() else cl == dc }) } && (!primary || primary(id))
        }
        fun find(kinds: List<Kind>, primary: Boolean) = ids.filter { isKind(it, kinds, primary) }
        fun inArea(id: String, area: String) = c.areaOf(id) == area
        fun state(id: String) = c.entity(id)?.state.orEmpty()
    }

    private fun areaTile(c: Conn, id: String): JsonElement {
        val dom = id.substringBefore('.')
        if (dom == "camera") return jo("type" to "picture-entity", "entity" to id, "show_state" to false, "show_name" to false, "grid_options" to mapOf("columns" to 6, "rows" to 2))
        val e = c.entity(id)
        val sup = e?.supported ?: 0
        val modes = e?.let { Model.colourModes(it) }.orEmpty()
        val feature = when {
            dom == "light" && modes.any { it != "onoff" } -> "light-brightness"
            dom == "cover" && sup and 3L != 0L -> "cover-open-close"
            dom == "climate" && sup and 3L != 0L -> "target-temperature"
            dom == "fan" && sup and 1L != 0L -> "fan-speed"
            dom == "alarm_control_panel" -> "alarm-modes"
            dom == "lock" -> "lock-commands"
            else -> null
        }
        var card: JsonElement = jo("type" to "tile", "entity" to id)
        if (feature != null) card = card.with("features", listOf(mapOf("type" to feature)))
        return card
    }

    private fun favouriteCard(id: String): JsonElement =
        if (id.startsWith("camera.")) jo("type" to "picture-entity", "entity" to id, "show_name" to false, "show_state" to false, "grid_options" to mapOf("columns" to 6, "rows" to 2))
        else jo("type" to "tile", "entity" to id)

    private fun floorIcon(level: Long?) = when (level) {
        in 0L..3L -> "mdi:home-floor-$level"
        -1L -> "mdi:home-floor-negative-1"
        else -> "mdi:home"
    }

    private fun heading(text: String, icon: String? = null): JsonElement {
        var h: JsonElement = jo("type" to "heading", "heading" to text, "heading_style" to "title")
        if (icon != null) h = h.with("icon", icon)
        return h
    }

    fun generate(c: Conn, strategy: JsonElement): JsonElement {
        val reg = c.meta.value.registry
        val ids = c.entities.value.keys.filter { reg[it]?.hidden != true }.sortedBy { c.name(it).lowercase() }
        val h = Home(c, ids)
        val areas = c.meta.value.areas.sortedBy { it.order }
        val views = mutableListOf(overview(h, strategy))
        for (a in areas) views += areaView(h, a.id, a.name)
        views += listView(h, "media-players", Tr.t(R.string.d_media_players), MEDIA, true)
        views += otherDevicesView(h)
        views += listView(h, "light", Tr.t(R.string.d_lights), LIGHT, true)
        views += listView(h, "climate", Tr.t(R.string.d_climate), CLIMATE, true)
        views += listView(h, "security", Tr.t(R.string.security), SECURITY, true)
        views += listView(h, "maintenance", Tr.t(R.string.maintenance), MAINTENANCE, false)
        views += updatesView(h)
        return jo("views" to views, "homectrl_home" to true)
    }

    private fun summary(kind: String, path: String) = jo("type" to "home-summary", "summary" to kind, "tap_action" to mapOf("action" to "navigate", "navigation_path" to path), "grid_options" to mapOf("columns" to 6))

    private fun overview(h: Home, strategy: JsonElement): JsonElement {
        val c = h.c
        val sections = mutableListOf<JsonElement>()
        val favs = strategy["favorite_entities"].strings.filter { c.entity(it) != null }.toMutableList()
        if (strategy["hide_suggested_entities"].bool != true) {
            val limit = maxOf(8, favs.size)
            for (i in strategy["homectrl_common"].strings) {
                if (favs.size >= limit) break
                val hidden = c.meta.value.registry[i]?.hidden == true
                if (c.entity(i) != null && !hidden && i !in favs) favs += i
            }
        }
        if (favs.isNotEmpty()) sections += jo("type" to "grid", "cards" to favs.map { favouriteCard(it) })
        val cards = mutableListOf(heading(Tr.t(R.string.summaries)))
        if (c.isAdmin) {
            cards += jo("type" to "repairs", "hide_empty" to true, "grid_options" to mapOf("columns" to 6))
            cards += jo("type" to "updates", "hide_empty" to true, "tap_action" to mapOf("action" to "navigate", "navigation_path" to "updates"), "grid_options" to mapOf("columns" to 6))
        }
        if (h.find(LIGHT, true).isNotEmpty()) cards += summary("light", "light")
        if (h.find(CLIMATE.take(4), true).isNotEmpty()) cards += summary("climate", "climate")
        if (h.find(SECURITY, true).isNotEmpty()) cards += summary("security", "security")
        if (h.find(MEDIA, true).isNotEmpty()) cards += summary("media_players", "media-players")
        if (maintenanceEntities(h).isNotEmpty()) cards += summary("maintenance", "maintenance")
        h.ids.filter { it.startsWith("weather.") && h.primary(it) }.minOrNull()?.let { w ->
            cards += jo("type" to "tile", "entity" to w, "name" to Tr.t(R.string.d_weather), "state_content" to listOf("temperature", "state"), "grid_options" to mapOf("columns" to 6))
        }
        if (strategy["homectrl_energy"].bool == true) {
            cards += jo("type" to "home-summary", "summary" to "energy", "tap_action" to mapOf("action" to "navigate", "navigation_path" to "/energy"), "grid_options" to mapOf("columns" to 6))
        }
        if (cards.size > 1) sections += jo("type" to "grid", "cards" to cards)
        val areas = c.meta.value.areas.sortedBy { it.order }
        val floors = c.meta.value.floors
        val floored = floors.filter { fl -> areas.any { it.floorId == fl.id } }
        val loose = areas.filter { a -> a.floorId == null || floors.none { it.id == a.floorId } }
        val floorCount = floored.size + if (loose.isNotEmpty()) 1 else 0
        fun areaCard(a: Area) = jo(
            "type" to "area", "area" to a.id, "display_type" to "compact", "sensor_classes" to (if (a.temperature != null) listOf("temperature") else emptyList()),
            "vertical" to true, "tap_action" to mapOf("action" to "navigate", "navigation_path" to "areas-${a.id}"), "grid_options" to mapOf("rows" to 2, "columns" to 4),
        )
        for (fl in floored) {
            val cs = mutableListOf(heading(if (floorCount > 1) fl.name else Tr.t(R.string.areas), fl.icon ?: floorIcon(fl.level)))
            cs += areas.filter { it.floorId == fl.id }.map { areaCard(it) }
            sections += jo("type" to "grid", "cards" to cs)
        }
        val hasOther = otherDeviceEntities(h).any { it.first.isNotEmpty() }
        if (loose.isNotEmpty() || hasOther) {
            val cs = mutableListOf<JsonElement>()
            val title = when {
                floored.isEmpty() && loose.isEmpty() -> null
                floored.isEmpty() -> Tr.t(R.string.areas)
                loose.isEmpty() -> Tr.t(R.string.d_devices)
                else -> Tr.t(R.string.other_areas)
            }
            if (title != null) cs += heading(title)
            cs += loose.map { areaCard(it) }
            if (hasOther) cs += jo(
                "type" to "tile", "entity" to "zone.home", "vertical" to true, "name" to Tr.t(R.string.d_devices), "icon" to "mdi:devices", "hide_state" to true,
                "tap_action" to mapOf("action" to "navigate", "navigation_path" to "other-devices"), "grid_options" to mapOf("rows" to 2, "columns" to 4),
            )
            sections += jo("type" to "grid", "cards" to cs)
        }
        var view: JsonElement = jo("icon" to "mdi:home", "path" to "overview", "type" to "sections", "max_columns" to 3, "sections" to sections)
        if (strategy["hide_welcome_message"].bool != true) {
            val name = c.meta.value.user["name"].str.orEmpty()
            view = view.with("header", mapOf("layout" to "responsive", "card" to mapOf("type" to "markdown", "text_only" to true, "content" to "## " + Tr.f(R.string.welcome_user, name))))
        }
        if (sections.isEmpty()) {
            view = jo("icon" to "mdi:home", "path" to "overview", "type" to "panel", "cards" to listOf(mapOf("type" to "empty-state", "icon" to "mdi:home-assistant", "title" to Tr.t(R.string.welcome_home), "content" to Tr.t(R.string.welcome_home_body))))
        }
        return view
    }

    private fun maintenanceEntities(h: Home): List<String> = h.find(MAINTENANCE, false)
        .filter { h.c.meta.value.registry[it]?.platform != "mobile_app" }
        .filter { i -> val s = h.state(i); if (i.startsWith("sensor.")) (s.toDoubleOrNull()?.let { it <= 20.0 } == true) else s == "on" }

    /** The text of an Overview summary ("3 on", "All secure"); "" when there's nothing to say. */
    fun summaryState(c: Conn, kind: String): String {
        val h = Home(c, c.entities.value.keys.toList())
        return when (kind) {
            "light" -> h.find(LIGHT, true).count { h.state(it) == "on" }.let { if (it > 0) Tr.f(R.string.n_on, it) else Tr.t(R.string.all_off) }
            "climate" -> {
                val vals = c.meta.value.areas.mapNotNull { it.temperature }.mapNotNull { h.state(it).toDoubleOrNull() }
                if (vals.isEmpty()) return ""
                val a = Fmt.number(vals.min(), 1)
                val b = Fmt.number(vals.max(), 1)
                if (a == b) "$a°" else "$a - $b°"
            }
            "security" -> {
                val all = h.find(SECURITY, true)
                val locks = all.filter { it.startsWith("lock.") }
                val alarms = all.filter { it.startsWith("alarm_control_panel.") }
                if (locks.isEmpty() && alarms.isEmpty()) return ""
                val unlocked = locks.count { h.state(it) in setOf("unlocked", "jammed", "open") }
                val disarmed = alarms.count { h.state(it) == "disarmed" }
                when {
                    unlocked > 0 -> Tr.f(R.string.n_unlocked, unlocked)
                    disarmed > 0 -> Tr.f(R.string.n_disarmed, disarmed)
                    else -> Tr.t(R.string.all_secure)
                }
            }
            "media_players" -> h.find(MEDIA, true).count { h.state(it) == "playing" }.let { if (it > 0) Tr.f(R.string.n_playing, it) else Tr.t(R.string.nothing_playing) }
            "maintenance" -> {
                val list = maintenanceEntities(h)
                val low = list.count { it.startsWith("sensor.") || c.entity(it)?.deviceClass == "battery" }
                val problems = list.size - low
                listOfNotNull(
                    if (low > 0) Tr.f(if (low == 1) R.string.n_low_battery else R.string.n_low_batteries, low) else null,
                    if (problems > 0) Tr.f(if (problems == 1) R.string.n_problem else R.string.n_problems, problems) else null,
                ).joinToString(", ")
            }
            "updates" -> h.ids.count { it.startsWith("update.") && h.state(it) == "on" }.let { if (it > 0) Tr.f(if (it == 1) R.string.n_update else R.string.n_updates, it) else "" }
            else -> ""
        }
    }

    private fun otherDeviceEntities(h: Home): List<Pair<String, List<String>>> {
        val groups = mutableListOf<Pair<String, MutableList<String>>>()
        for (id in h.ids) {
            val dom = id.substringBefore('.')
            if (dom in HIDDEN || !h.primary(id) || h.c.areaOf(id) != null || (id.startsWith("sensor.") && h.c.entity(id)?.deviceClass == "battery")) continue
            val dev = h.c.deviceOf(id)?.first.orEmpty()
            val g = groups.firstOrNull { it.first == dev }
            if (g != null) g.second += id else groups += dev to mutableListOf(id)
        }
        return groups
    }

    private fun deviceName(c: Conn, dev: String) = c.meta.value.devices[dev]?.name?.takeIf { it.isNotEmpty() } ?: Tr.t(R.string.unnamed_device)

    private fun otherDevicesView(h: Home): JsonElement {
        val groups = otherDeviceEntities(h).filter { it.first.isNotEmpty() }.sortedBy { deviceName(h.c, it.first).lowercase() }
        val sections = groups.map { (d, list) -> jo("type" to "grid", "cards" to listOf(jo("type" to "heading", "heading" to deviceName(h.c, d))) + list.map { areaTile(h.c, it) }) }
        return jo("title" to Tr.t(R.string.d_devices), "path" to "other-devices", "subview" to true, "icon" to "mdi:devices", "type" to "sections", "max_columns" to 3, "sections" to sections)
    }

    private fun listView(h: Home, path: String, title: String, kinds: List<Kind>, primary: Boolean): JsonElement {
        val list = h.find(kinds, primary)
        val sections = mutableListOf<JsonElement>()
        val done = HashSet<String>()
        fun card(i: String) = if (path == "media-players") jo("type" to "media-control", "entity" to i) else areaTile(h.c, i)
        for (a in h.c.meta.value.areas) {
            val here = list.filter { h.inArea(it, a.id) }
            if (here.isEmpty()) continue
            done += here
            sections += jo("type" to "grid", "cards" to listOf(jo("type" to "heading", "heading" to a.name, "icon" to a.icon)) + here.map { card(it) })
        }
        val rest = list.filter { it !in done }
        if (rest.isNotEmpty()) sections += jo("type" to "grid", "cards" to listOf(jo("type" to "heading", "heading" to if (sections.isEmpty()) title else Tr.t(R.string.unassigned))) + rest.map { card(it) })
        return jo("title" to title, "path" to path, "subview" to true, "type" to "sections", "max_columns" to 3, "sections" to sections)
    }

    private fun updatesView(h: Home): JsonElement {
        val list = h.ids.filter { it.startsWith("update.") && h.state(it) == "on" }.map { jo("type" to "tile", "entity" to it) }
        return jo("title" to Tr.t(R.string.d_updates), "path" to "updates", "subview" to true, "type" to "sections", "sections" to listOf(jo("type" to "grid", "cards" to listOf(jo("type" to "heading", "heading" to Tr.t(R.string.d_updates))) + list)))
    }

    private fun areaView(h: Home, area: String, name: String): JsonElement {
        val c = h.c
        val a = c.meta.value.areas.firstOrNull { it.id == area } ?: Area(area, name)
        val badges = mutableListOf<JsonElement>()
        a.temperature?.let { badges += jo("type" to "entity", "entity" to it, "color" to "red") }
        a.humidity?.let { badges += jo("type" to "entity", "entity" to it, "color" to "indigo") }
        val here = h.ids.filter { h.inArea(it, area) }
        fun pick(kinds: List<Kind>) = here.filter { h.isKind(it, kinds, true) }
        val used = HashSet<String>()
        val sections = mutableListOf<JsonElement>()
        val lights = pick(LIGHT)
        if (lights.isNotEmpty()) {
            val anyOn = jo("condition" to "or", "conditions" to lights.map { mapOf("condition" to "state", "entity" to it, "state" to "on") })
            val head = jo(
                "type" to "heading", "heading" to Tr.t(R.string.d_lights), "icon" to "mdi:lamps", "tap_action" to mapOf("action" to "navigate", "navigation_path" to "light"),
                "badges" to listOf(
                    mapOf("type" to "button", "icon" to "mdi:power", "text" to Tr.t(R.string.off), "tap_action" to mapOf("action" to "perform-action", "perform_action" to "light.turn_on", "target" to mapOf("area_id" to area)), "visibility" to listOf(mapOf("condition" to "not", "conditions" to listOf(anyOn)))),
                    mapOf("type" to "button", "icon" to "mdi:power", "color" to "orange", "text" to Tr.t(R.string.on), "tap_action" to mapOf("action" to "perform-action", "perform_action" to "light.turn_off", "target" to mapOf("area_id" to area)), "visibility" to listOf(anyOn)),
                ),
            )
            sections += jo("type" to "grid", "cards" to listOf(head) + lights.map { areaTile(c, it) })
            used += lights
        }
        for ((kinds, title, icon, path) in listOf(
            Quad(CLIMATE, Tr.t(R.string.d_climate), "mdi:home-thermometer", "climate"),
            Quad(SECURITY, Tr.t(R.string.security), "mdi:security", "security"),
            Quad(MEDIA, Tr.t(R.string.d_media_players), "mdi:multimedia", "media-players"),
        )) {
            val list = pick(kinds).filter { it !in used }
            if (list.isEmpty()) continue
            sections += jo("type" to "grid", "cards" to listOf(jo("type" to "heading", "heading" to title, "icon" to icon, "tap_action" to mapOf("action" to "navigate", "navigation_path" to path))) + list.map { areaTile(c, it) })
            used += list
        }
        val scenes = here.filter { it.startsWith("scene.") && h.primary(it) }
        if (scenes.isNotEmpty()) {
            sections += jo("type" to "grid", "cards" to listOf(jo("type" to "heading", "heading" to Tr.t(R.string.d_scenes), "icon" to "mdi:palette")) + scenes.map { areaTile(c, it) })
            used += scenes
        }
        data class Dev(val id: String, val list: MutableList<String> = mutableListOf(), var battery: String? = null)
        val devices = mutableListOf<Dev>()
        for (id in here) {
            val dom = id.substringBefore('.')
            if (id in used || dom in HIDDEN || dom == "scene") continue
            val dev = c.deviceOf(id)?.first.orEmpty()
            val battery = id.startsWith("sensor.") && c.entity(id)?.deviceClass == "battery"
            val slot = devices.firstOrNull { it.id == dev } ?: Dev(dev).also { devices += it }
            if (battery) { if (slot.battery == null) slot.battery = id } else if (h.primary(id)) slot.list += id
        }
        for (d in devices.filter { it.list.isNotEmpty() }) {
            var head: JsonElement = jo("type" to "heading", "heading" to if (d.id.isEmpty()) Tr.t(R.string.others) else deviceName(c, d.id))
            d.battery?.let { b -> head = head.with("badges", listOf(mapOf("type" to "entity", "entity" to b, "tap_action" to mapOf("action" to "more-info")))) }
            sections += jo("type" to "grid", "cards" to listOf(head) + d.list.map { areaTile(c, it).with("name", mapOf("type" to "entity")) })
        }
        val autos = here.filter { it.startsWith("automation.") }
        if (autos.isNotEmpty()) sections += jo("type" to "grid", "cards" to listOf(jo("type" to "heading", "heading" to Tr.t(R.string.d_automations), "icon" to "mdi:robot")) + autos.map { areaTile(c, it) })
        if (sections.isEmpty()) {
            return jo("title" to name, "path" to "areas-$area", "subview" to true, "type" to "panel", "cards" to listOf(mapOf("type" to "empty-state", "icon" to (a.icon ?: "mdi:texture-box"), "title" to Tr.t(R.string.blank_canvas), "content" to Tr.t(R.string.blank_canvas_body))))
        }
        return jo("title" to name, "path" to "areas-$area", "subview" to true, "type" to "sections", "max_columns" to 3, "badges" to badges, "sections" to sections)
    }

    private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)

    @Suppress("unused")
    private fun unusedList(e: JsonElement) = e.list
}
