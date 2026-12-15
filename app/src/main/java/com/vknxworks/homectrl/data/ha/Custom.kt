package com.vknxworks.homectrl.data.ha

import com.vknxworks.homectrl.data.JsonFormat
import com.vknxworks.homectrl.data.bool
import com.vknxworks.homectrl.data.get
import com.vknxworks.homectrl.data.isNull
import com.vknxworks.homectrl.data.jo
import com.vknxworks.homectrl.data.list
import com.vknxworks.homectrl.data.long
import com.vknxworks.homectrl.data.num
import com.vknxworks.homectrl.data.obj
import com.vknxworks.homectrl.data.str
import com.vknxworks.homectrl.data.text
import com.vknxworks.homectrl.data.toJson
import com.vknxworks.homectrl.data.with
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * The custom cards HomeCtrl draws itself (custom/ in HomeCtrl for Linux): which ones, and their logic as pure
 * functions (service calls, geometry, entity lookup). The drawing is in ui/dash/Custom.kt.
 */
object Custom {
    fun kind(cfg: JsonElement): String? = cfg["type"].str?.removePrefix("custom:")?.takeIf { cfg["type"].str!!.startsWith("custom:") }

    fun known(cfg: JsonElement): Boolean {
        val k = kind(cfg) ?: return false
        return k in setOf("ccwgtv-remote-card", "android-tv-card", "universal-remote-card", "xiaomi-vacuum-map-card", "dreame-vacuum-card") || Bambu.KINDS.any { k == "ha-bambulab-$it" }
    }

    /** "#RRGGBB", "#RRGGBBAA" or "#RGB" → (r, g, b, a) from 0 to 1. */
    fun rgba(hex: String?): FloatArray? {
        val h = hex?.trim()?.trimStart('#') ?: return null
        fun p(i: Int) = h.substring(i, i + 2).toIntOrNull(16)?.div(255f)
        return when (h.length) {
            6 -> floatArrayOf(p(0) ?: return null, p(2) ?: return null, p(4) ?: return null, 1f)
            8 -> floatArrayOf(p(0) ?: return null, p(2) ?: return null, p(4) ?: return null, p(6) ?: return null)
            3 -> h.map { c -> "$c$c".toIntOrNull(16)?.div(255f) ?: return null }.let { floatArrayOf(it[0], it[1], it[2], 1f) }
            else -> null
        }
    }

    /** Black or white text on a colour. */
    fun contrast(hex: String?): String = rgba(hex)?.let { if (0.2126 * it[0] + 0.7152 * it[1] + 0.0722 * it[2] > 0.5) "#000000" else "#FFFFFF" } ?: "#FFFFFF"
}

/** A service call a card makes: "domain.service" and its data. */
data class Call(val service: String, val data: JsonElement)

// ---------------------------------------------------------------- remotes

/** One button or area of the Chromecast with Google TV remote, in the remote body's coordinates. */
data class Spot(val name: String, val icon: String, val x: Double, val y: Double, val w: Double, val h: Double, val kind: String)

object Remotes {
    /** The ccwgtv-remote-card's body ([bw] wide): its height and where each button is. */
    fun ccwSpots(bw: Double): Pair<Double, List<Spot>> {
        val bh = bw * 10.0 / 3.0
        val cx = bw / 2
        val cy = bh / 2
        val v = mutableListOf<Spot>()
        val dy = cy - bh * 7.0 / 20.0
        var r = bw * 17.0 / 120.0
        for ((name, icon, x, y) in listOf(
            Q("up", "mdi:menu-up", cx, dy - bh * 9.0 / 100.0), Q("down", "mdi:menu-down", cx, dy + bh * 9.0 / 100.0),
            Q("left", "mdi:menu-left", cx - bw * 3.0 / 10.0, dy), Q("right", "mdi:menu-right", cx + bw * 3.0 / 10.0, dy), Q("select", "mdi:circle-small", cx, dy),
        )) v += Spot(name, icon, x, y, r * 2, r * 2, "dpad")
        r = bw / 6.0
        val y0 = cy - bh * 5.0 / 40.0
        for ((name, icon, xy, kind) in listOf(
            Q("back", "mdi:arrow-left", cx - bw / 4 to y0, "key"), Q("assistant", "mdi:google-assistant", cx + bw / 4 to y0, "assistant"),
            Q("home", "mdi:home", cx - bw / 4 to y0 + bh / 8, "key"), Q("volume_mute", "mdi:volume-off", cx + bw / 4 to y0 + bh / 8, "key"),
            Q("youtube", "mdi:youtube", cx - bw / 4 to y0 + bh / 4, "key"), Q("netflix", "mdi:netflix", cx + bw / 4 to y0 + bh / 4, "key"),
        )) v += Spot(name, icon, xy.first, xy.second, r * 2, r * 2, kind)
        r = bw / 10.0
        val yo = cy + bh * 11.0 / 50.0 + bh * 13.0 / 400.0
        v += Spot("power", "mdi:power", cx - bw / 4, yo, r * 2, r * 2, "key")
        v += Spot("input", "mdi:import", cx + bw / 4, yo, r * 2, r * 2, "key")
        val vw = bw / 3.0
        val vh = bh * 3.0 / 80.0
        val vy = cy + bh * 15.0 / 40.0
        v += Spot("volume_down", "mdi:volume-minus", cx - vw / 2 - bw / 144.0, vy + vh / 2, vw, vh, "vol-left")
        v += Spot("volume_up", "mdi:volume-plus", cx + vw / 2 + bw / 144.0, vy + vh / 2, vw, vh, "vol-right")
        return bh to v
    }

    data class Q<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)

    /** A ccwgtv button's call: its domain, service and service_data as configured. */
    fun ccwCall(a: JsonElement): Call? {
        val d = a["domain"].str ?: return null
        val s = a["service"].str ?: return null
        return Call("$d.$s", a["service_data"].obj ?: JsonObject(emptyMap()))
    }

    /** name, key, icon, repeats when held. */
    val KEYS: List<Q<String, String, String, Boolean>> = listOf(
        Q("power", "POWER", "mdi:power", false), Q("home", "HOME", "mdi:home", false), Q("back", "BACK", "mdi:keyboard-backspace", false), Q("menu", "MENU", "mdi:menu", false),
        Q("top_menu", "MEDIA_TOP_MENU", "mdi:backburger", false), Q("settings", "SETTINGS", "mdi:cog", false), Q("volume_up", "VOLUME_UP", "mdi:volume-high", true),
        Q("volume_down", "VOLUME_DOWN", "mdi:volume-medium", true), Q("volume_mute", "MUTE", "mdi:volume-low", false), Q("up", "DPAD_UP", "mdi:chevron-up", true),
        Q("down", "DPAD_DOWN", "mdi:chevron-down", true), Q("left", "DPAD_LEFT", "mdi:chevron-left", true), Q("right", "DPAD_RIGHT", "mdi:chevron-right", true),
        Q("center", "DPAD_CENTER", "mdi:checkbox-blank-circle", false), Q("play_pause", "MEDIA_PLAY_PAUSE", "mdi:play-pause", false), Q("play", "MEDIA_PLAY", "mdi:play", false),
        Q("pause", "MEDIA_PAUSE", "mdi:pause", false), Q("rewind", "MEDIA_REWIND", "mdi:rewind", false), Q("fast_forward", "MEDIA_FAST_FORWARD", "mdi:fast-forward", false),
        Q("previous", "MEDIA_PREVIOUS", "mdi:skip-previous", false), Q("next", "MEDIA_NEXT", "mdi:skip-next", false), Q("stop", "MEDIA_STOP", "mdi:stop", false),
        Q("record", "MEDIA_RECORD", "mdi:record", false), Q("page_up", "PAGE_UP", "mdi:arrow-collapse-up", true), Q("page_down", "PAGE_DOWN", "mdi:arrow-collapse-down", true),
        Q("delete", "DEL", "mdi:backspace-outline", true), Q("forward_delete", "FORWARD_DEL", "mdi:backspace-reverse-outline", true), Q("enter", "ENTER", "mdi:keyboard-return", false),
        Q("move_home", "MOVE_HOME", "mdi:page-first", false), Q("move_end", "MOVE_END", "mdi:page-last", false), Q("channel_up", "CHANNEL_UP", "mdi:arrow-up-circle", true),
        Q("channel_down", "CHANNEL_DOWN", "mdi:arrow-down-circle", true), Q("info", "INFO", "mdi:information-outline", false), Q("guide", "GUIDE", "mdi:television-guide", false),
        Q("captions", "CAPTIONS", "mdi:closed-caption", false), Q("tv", "TV", "mdi:television-box", false), Q("source", "TV_INPUT", "mdi:swap-horizontal", false),
        Q("red", "PROG_RED", "", false), Q("green", "PROG_GREEN", "", false), Q("yellow", "PROG_YELLOW", "", false), Q("blue", "PROG_BLUE", "", false),
    ) + (0..9).map { Q("n$it", "$it", "", false) }

    val SOURCES: List<Triple<String, String, String>> = listOf(
        Triple("youtube", "https://www.youtube.com", "mdi:youtube"), Triple("youtubetv", "https://tv.youtube.com", "mdi:youtube-tv"), Triple("netflix", "com.netflix.ninja", "mdi:netflix"),
        Triple("spotify", "spotify://", "mdi:spotify"), Triple("plex", "plex://", "mdi:plex"), Triple("twitch", "twitch://home", "mdi:twitch"), Triple("kodi", "org.xbmc.kodi", "mdi:kodi"),
        Triple("disney", "https://www.disneyplus.com", ""), Triple("primevideo", "https://app.primevideo.com", ""), Triple("max", "https://play.max.com", ""), Triple("hulu", "hulu://", ""),
        Triple("appletv", "https://tv.apple.com", "mdi:apple"), Triple("jellyfin", "org.jellyfin.androidtv", ""), Triple("vlc", "vlc://", ""), Triple("crunchyroll", "crunchyroll://", ""),
        Triple("paramount", "pplus://", ""), Triple("peacock", "https://www.peacocktv.com", ""), Triple("tubi", "tubitv://", ""), Triple("steam", "steam://", ""), Triple("viaplay", "viaplay://", ""),
        Triple("videoland", "videoland://", ""), Triple("npostart", "nl.uitzendinggemist", ""), Triple("skyshowtime", "skyshowtime://", ""), Triple("dazn", "https://open.dazn.com/", ""),
    )

    /** The universal remote card's settings. */
    data class Config(val platform: String, val remoteId: String?, val mediaPlayerId: String?, val keyboardId: String?, val custom: List<JsonElement>, val haptics: Boolean, val repeatDelay: Long, val holdTime: Long) {
        companion object {
            fun of(cfg: JsonElement) = Config(
                cfg["platform"].str ?: "Android TV", cfg["remote_id"].str, cfg["media_player_id"].str, cfg["keyboard_id"].str, cfg["custom_actions"].list,
                cfg["haptics"].bool ?: true, cfg["repeat_delay"].long ?: 100, cfg["hold_time"].long ?: 500,
            )
        }

        /** An element by name: the custom action over the built-in key, source or control of that name. */
        fun element(name: String): JsonObject {
            val custom = custom.firstOrNull { it["name"].str == name }?.obj
            val default: JsonObject? = KEYS.firstOrNull { it.a == name }?.let { (n, k, i, rep) ->
                var v: JsonElement = jo("name" to n, "icon" to i, "tap_action" to mapOf("action" to "key", "key" to k))
                if (rep) v = v.with("hold_action", mapOf("action" to "repeat"))
                if (i.isEmpty()) v = v.with("label", n.trimStart('n').uppercase())
                v.obj
            } ?: SOURCES.firstOrNull { it.first == name }?.let { (n, src, i) ->
                var v: JsonElement = jo("name" to n, "icon" to i, "tap_action" to mapOf("action" to "source", "source" to src))
                if (i.isEmpty()) v = v.with("label", n)
                v.obj
            } ?: when (name) {
                "slider" -> jo("type" to "slider", "name" to "slider", "range" to listOf(0, 1), "step" to 0.01, "value_attribute" to "volume_level")
                "touchpad" -> jo("type" to "touchpad", "name" to "touchpad", "tap_action" to mapOf("action" to "key", "key" to "DPAD_CENTER"))
                "circlepad" -> jo("type" to "circlepad", "name" to "circlepad", "tap_action" to mapOf("action" to "key", "key" to "DPAD_CENTER"))
                "keyboard" -> jo("name" to "keyboard", "icon" to "mdi:keyboard", "tap_action" to mapOf("action" to "keyboard"))
                "textbox" -> jo("name" to "textbox", "icon" to "mdi:text-box-outline", "tap_action" to mapOf("action" to "textbox"))
                "search" -> jo("name" to "search", "icon" to "mdi:magnify", "tap_action" to mapOf("action" to "search"))
                else -> null
            }
            return when {
                custom != null && default != null -> JsonObject(default + custom)
                custom != null -> custom
                default != null -> default
                else -> jo("name" to name, "label" to name)
            }
        }

        /** A key press on the TV, as the platform wants it. */
        fun key(key: String, held: Boolean): Call? {
            val remote = remoteId ?: mediaPlayerId ?: return null
            return when (platform) {
                "Kodi" -> Call("kodi.call_method", jo("entity_id" to remote, "method" to "Input.ExecuteAction", "action" to key))
                "LG webOS" -> Call("webostv.button", jo("entity_id" to (mediaPlayerId ?: remote), "button" to key))
                else -> Call("remote.send_command", jo("entity_id" to remote, "command" to key).let { if (held) it.with("hold_secs", 1) else it })
            }
        }

        /** Opening an app or source. */
        fun source(src: String): Call = when (platform) {
            "Fire TV", "Roku", "Apple TV", "Samsung TV", "LG webOS" -> Call("media_player.select_source", jo("entity_id" to mediaPlayerId, "source" to src))
            "Sony BRAVIA" -> Call("media_player.play_media", jo("entity_id" to mediaPlayerId, "media_content_id" to src, "media_content_type" to "app"))
            "Kodi" -> Call("kodi.call_method", jo("entity_id" to mediaPlayerId, "method" to "Addons.ExecuteAddon", "addonid" to src))
            else -> Call("remote.turn_on", jo("entity_id" to remoteId, "activity" to src))
        }

        /** Typing (or searching for) [text] on the TV: through ADB with a media_player keyboard, else the remote. */
        fun type(kind: String, text: String): List<Call> {
            val target = keyboardId ?: remoteId ?: return emptyList()
            val adb = keyboardId?.startsWith("media_player.") == true
            return when {
                kind == "search" && adb -> listOf(Call("androidtv.adb_command", jo("entity_id" to target, "command" to "am start -a \"android.search.action.GLOBAL_SEARCH\" --es query \"$text\"")))
                adb -> listOf(Call("androidtv.adb_command", jo("entity_id" to target, "command" to "input text \"$text\"")))
                kind == "search" -> listOfNotNull(key("SEARCH", false), Call("remote.send_command", jo("entity_id" to target, "command" to "text:$text")))
                else -> listOf(Call("remote.send_command", jo("entity_id" to target, "command" to "text:$text")))
            }
        }

        /** Another action of an element (perform-action, more-info, …) aimed at the remote when it names no target. */
        fun withTarget(a: JsonElement): JsonElement {
            if (a["target"].isNull && a["data"]["entity_id"].isNull) {
                val id = remoteId ?: mediaPlayerId ?: return a
                return a.with("target", mapOf("entity_id" to id))
            }
            return a
        }
    }

    /** The default rows when the card sets none. */
    val DEFAULT_ROWS: JsonArray = JsonArray(
        listOf(
            toJson(listOf("back", "power", "home", "menu")), toJson(listOf("touchpad", listOf("volume_buttons"))),
            toJson(listOf("rewind", "previous", "play_pause", "next", "fast_forward")),
        ),
    )

    /** A slider's action with its value filled in ("{{ value }}"). */
    fun sliderAction(a: JsonElement, v: Double): JsonElement? {
        val text = a.toString().replace("{{ value | float }}", v.toString()).replace("{{ value }}", v.toString())
        return runCatching { JsonFormat.parseToJsonElement(text) }.getOrNull()
    }
}

// ---------------------------------------------------------------- vacuum map

/** Map ↔ vacuum coordinates from 3 (affine) or 4 (perspective) calibration points. */
class Calibration private constructor(private val toVac: DoubleArray, private val toMap: DoubleArray) {
    fun vac(x: Double, y: Double) = apply(toVac, x, y)
    fun map(x: Double, y: Double) = apply(toMap, x, y)

    companion object {
        private fun apply(m: DoubleArray, x: Double, y: Double): Pair<Double, Double> {
            val w = m[6] * x + m[7] * y + m[8]
            return (m[0] * x + m[1] * y + m[2]) / w to (m[3] * x + m[4] * y + m[5]) / w
        }

        private fun det(m: Array<DoubleArray>) = m[0][0] * (m[1][1] * m[2][2] - m[1][2] * m[2][1]) - m[0][1] * (m[1][0] * m[2][2] - m[1][2] * m[2][0]) + m[0][2] * (m[1][0] * m[2][1] - m[1][1] * m[2][0])

        private fun solve3(m: Array<DoubleArray>, b: DoubleArray): DoubleArray? {
            val d = det(m)
            if (abs(d) < 1e-12) return null
            return DoubleArray(3) { i -> det(Array(3) { r -> m[r].copyOf().also { it[i] = b[r] } }) / d }
        }

        private fun affine(from: List<Pair<Double, Double>>, to: List<Pair<Double, Double>>): DoubleArray? {
            val m = Array(3) { doubleArrayOf(from[it].first, from[it].second, 1.0) }
            val r1 = solve3(m, DoubleArray(3) { to[it].first }) ?: return null
            val r2 = solve3(m, DoubleArray(3) { to[it].second }) ?: return null
            return doubleArrayOf(r1[0], r1[1], r1[2], r2[0], r2[1], r2[2], 0.0, 0.0, 1.0)
        }

        private fun homography(from: List<Pair<Double, Double>>, to: List<Pair<Double, Double>>): DoubleArray? {
            val a = Array(8) { DoubleArray(9) }
            for (i in 0 until 4) {
                val (x, y) = from[i]
                val (u, v) = to[i]
                a[2 * i] = doubleArrayOf(x, y, 1.0, 0.0, 0.0, 0.0, -u * x, -u * y, u)
                a[2 * i + 1] = doubleArrayOf(0.0, 0.0, 0.0, x, y, 1.0, -v * x, -v * y, v)
            }
            for (c in 0 until 8) {
                val p = (c until 8).maxBy { abs(a[it][c]) }
                if (abs(a[p][c]) < 1e-12) return null
                val t = a[c]; a[c] = a[p]; a[p] = t
                for (r in 0 until 8) if (r != c) {
                    val f = a[r][c] / a[c][c]
                    for (k in c until 9) a[r][k] -= f * a[c][k]
                }
            }
            val h = DoubleArray(8) { a[it][8] / a[it][it] }
            return doubleArrayOf(h[0], h[1], h[2], h[3], h[4], h[5], h[6], h[7], 1.0)
        }

        fun of(points: JsonElement): Calibration? {
            val pts = points.list.mapNotNull { p ->
                val mx = p["map"]["x"].num ?: return@mapNotNull null
                val my = p["map"]["y"].num ?: return@mapNotNull null
                val vx = p["vacuum"]["x"].num ?: return@mapNotNull null
                val vy = p["vacuum"]["y"].num ?: return@mapNotNull null
                (mx to my) to (vx to vy)
            }
            val map = pts.map { it.first }
            val vac = pts.map { it.second }
            return when (pts.size) {
                3 -> Calibration(affine(map, vac) ?: return null, affine(vac, map) ?: return null)
                4 -> Calibration(homography(map, vac) ?: return null, homography(vac, map) ?: return null)
                else -> null
            }
        }
    }
}

/** A map mode of the vacuum map card (rooms, zone, go to, …). */
data class MapMode(
    val name: String,
    val icon: String,
    val selection: String,
    val repeatsType: String,
    val maxRepeats: Int,
    val maxSelections: Int,
    val rounding: Boolean,
    val idType: String?,
    val schema: JsonElement,
    val predefined: List<JsonElement>,
)

/** What's picked on the map. */
data class MapSelection(
    val picked: List<Int> = emptyList(),
    val zones: List<DoubleArray> = emptyList(),
    val points: List<Pair<Double, Double>> = emptyList(),
)

object VacuumMap {
    /** The card's vacuum platform templates (the bundled vacuum-platforms.json) for its `vacuum_platform`. */
    fun platform(all: JsonElement, name: String?): JsonElement {
        val key = when (name ?: "default") {
            "default", "Xiaomi Miio" -> "xiaomiMiio"
            "Roborock" -> "roborock"
            "Neato" -> "neato"
            "Roomba" -> "roomba"
            "send_command" -> "send-command"
            "BenjaminPaap/home-assistant-myneato" -> "BenjaminPaap_myneato"
            "johnnyh1975/ha_roomba_plus" -> "johnnyh1975_roomba_plus"
            "Hypfer/Valetudo" -> "hypfer_valetudo"
            "rand256/ValetudoRE" -> "rand256_valetudo_re"
            else -> {
                val want = name!!.replace('/', '_')
                return all.obj?.entries?.firstOrNull { it.key.equals(want, ignoreCase = true) }?.value ?: all["xiaomiMiio"]
            }
        }
        return all[key]
    }

    fun modeLabel(key: String): String = when (key.removePrefix("map_mode.")) {
        "vacuum_clean_segment" -> Tr.t(com.vknxworks.homectrl.R.string.vac_rooms)
        "vacuum_clean_zone", "vacuum_clean_zone_predefined" -> Tr.t(com.vknxworks.homectrl.R.string.vac_zone)
        "vacuum_goto" -> Tr.t(com.vknxworks.homectrl.R.string.vac_pin_go)
        "vacuum_goto_predefined" -> Tr.t(com.vknxworks.homectrl.R.string.vac_points)
        "vacuum_clean_point" -> Tr.t(com.vknxworks.homectrl.R.string.vac_clean_spot)
        "vacuum_clean_point_predefined" -> Tr.t(com.vknxworks.homectrl.R.string.vac_spots)
        "vacuum_follow_path" -> Tr.t(com.vknxworks.homectrl.R.string.vac_follow_path)
        else -> Model.capitalise(key.removePrefix("map_mode.").replace('_', ' '))
    }

    /** A room from a Dreame map camera's "rooms" attribute as a predefined selection. */
    fun roomSelection(id: String, r: JsonElement): JsonElement? {
        val x0 = r["x0"].num ?: return null
        val y0 = r["y0"].num ?: return null
        val x1 = r["x1"].num ?: return null
        val y1 = r["y1"].num ?: return null
        val cx = r["x"].num ?: ((x0 + x1) / 2)
        val cy = r["y"].num ?: ((y0 + y1) / 2)
        return jo(
            "id" to id, "outline" to listOf(listOf(x0, y0), listOf(x1, y0), listOf(x1, y1), listOf(x0, y1)),
            "label" to mapOf("text" to (r["name"].str ?: id), "x" to cx, "y" to cy), "icon" to mapOf("name" to (r["icon"].str ?: "mdi:broom"), "x" to cx, "y" to cy),
        )
    }

    /** The card's map modes: its own, else the platform's defaults (rooms first when the map camera has rooms). */
    fun modes(cfg: JsonElement, plat: JsonElement, cam: Entity?): List<MapMode> {
        val templates = plat["map_modes"]["templates"]
        var list = cfg["map_modes"].list
        if (list.isEmpty()) {
            list = plat["map_modes"]["default_templates"].list.map { jo("template" to it) }
            val rooms = cam?.attr("rooms")?.obj?.takeIf { it.isNotEmpty() }
            val roomTemplate = templates.obj?.entries?.firstOrNull { it.value["selection_type"].str == "ROOM" }?.key
            if (rooms != null && roomTemplate != null) {
                val sel = rooms.mapNotNull { (id, r) -> roomSelection(id, r) }
                if (sel.isNotEmpty()) list = listOf(jo("template" to roomTemplate, "predefined_selections" to sel)) + list
            }
        }
        return list.map { m ->
            val base = m["template"].str?.let { templates[it] } ?: JsonNull
            fun get(k: String) = if (m[k].isNull) base[k] else m[k]
            MapMode(
                name = get("name").str?.let { modeLabel(it) } ?: Tr.t(com.vknxworks.homectrl.R.string.vac_map_mode),
                icon = get("icon").str ?: "mdi:map-marker",
                selection = get("selection_type").str ?: "MANUAL_RECTANGLE",
                repeatsType = get("repeats_type").str ?: "NONE",
                maxRepeats = maxOf(1, (get("max_repeats").long ?: 1).toInt()),
                maxSelections = maxOf(1, (get("max_selections").long ?: 99).toInt()),
                rounding = get("coordinates_rounding").bool ?: true,
                idType = get("id_type").str,
                schema = get("service_call_schema"),
                predefined = get("predefined_selections").list,
            )
        }
    }

    fun pointIn(poly: List<Pair<Double, Double>>, x: Double, y: Double): Boolean {
        var inside = false
        val n = poly.size
        for (i in 0 until n) {
            val (xi, yi) = poly[i]
            val (xj, yj) = poly[(i + n - 1) % n]
            if ((yi > y) != (yj > y) && x < (xj - xi) * (y - yi) / (yj - yi) + xi) inside = !inside
        }
        return inside
    }

    fun outline(sel: JsonElement): List<Pair<Double, Double>> = sel["outline"].list.mapNotNull { p -> (p[0].num ?: return@mapNotNull null) to (p[1].num ?: return@mapNotNull null) }

    private fun round(v: Double, r: Boolean): JsonElement = if (r) JsonPrimitive(Math.round(v)) else JsonPrimitive((v * 100).roundToLong() / 100.0)

    /** The selection as the platform's service wants it ([[selection]]). */
    fun selectionValue(m: MapMode, s: MapSelection, repeats: Int): List<JsonElement> {
        val internal = if (m.repeatsType == "INTERNAL") repeats else null
        var out: List<JsonElement> = when (m.selection) {
            "ROOM" -> {
                val v = s.picked.mapNotNull { m.predefined.getOrNull(it) }.map { p ->
                    val id = p["id"]
                    when {
                        m.idType == "number" && id.str != null -> id.str!!.toLongOrNull()?.let { JsonPrimitive(it) } ?: id
                        m.idType == "string" && id.num != null -> JsonPrimitive(id.text!!)
                        else -> id
                    }
                }.toMutableList()
                if (internal != null && v.isNotEmpty()) v += JsonPrimitive(internal)
                v
            }
            "MANUAL_RECTANGLE" -> s.zones.map { z ->
                val a = mutableListOf(round(minOf(z[0], z[2]), m.rounding), round(minOf(z[1], z[3]), m.rounding), round(maxOf(z[0], z[2]), m.rounding), round(maxOf(z[1], z[3]), m.rounding))
                if (internal != null) a += JsonPrimitive(internal)
                JsonArray(a)
            }
            "PREDEFINED_RECTANGLE" -> s.picked.mapNotNull { m.predefined.getOrNull(it) }.flatMap { it["zones"].list }.map { z ->
                val a = z.list.toMutableList()
                if (internal != null) a += JsonPrimitive(internal)
                JsonArray(a)
            }
            "MANUAL_POINT" -> s.points.firstOrNull()?.let { (x, y) -> listOfNotNull(round(x, m.rounding), round(y, m.rounding), internal?.let { JsonPrimitive(it) }) } ?: emptyList()
            "PREDEFINED_POINT" -> s.picked.mapNotNull { m.predefined.getOrNull(it) }.map { it["position"] }
            "MANUAL_PATH" -> s.points.map { (x, y) -> JsonArray(listOf(round(x, m.rounding), round(y, m.rounding))) }
            else -> emptyList()
        }
        if (m.repeatsType == "REPEAT") out = (0 until maxOf(1, repeats)).flatMap { out }
        return out
    }

    private fun fill(v: JsonElement, vars: Map<String, JsonElement>): JsonElement = when (v) {
        is JsonPrimitive -> if (!v.isString) v else {
            val s = v.content
            val whole = s.removePrefix("[[").removeSuffix("]]").takeIf { s.startsWith("[[") && s.endsWith("]]") && !it.contains("[[") }
            if (whole != null && vars.containsKey(whole)) vars.getValue(whole)
            else {
                var out = s
                for ((k, x) in vars) out = out.replace("[[$k]]", (x as? JsonPrimitive)?.takeIf { it.isString }?.content ?: x.toString())
                JsonPrimitive(out)
            }
        }
        is JsonArray -> JsonArray(v.map { fill(it, vars) })
        is JsonObject -> JsonObject(v.mapValues { fill(it.value, vars) })
    }

    /** The service call for running [m] on [entityId] with [selection]. */
    fun serviceCall(m: MapMode, entityId: String, selection: List<JsonElement>, repeats: Int): Call? {
        val svc = m.schema["service"].str ?: return null
        val isPoint = selection.size == 2 && selection[0].num != null
        val vars = mapOf(
            "entity_id" to JsonPrimitive(entityId),
            "selection" to JsonArray(selection),
            "selection_size" to JsonPrimitive(selection.size),
            "selection_unwrapped" to JsonPrimitive(JsonArray(selection).toString().replace("[", "").replace("]", "").replace("\"", "")),
            "repeats" to JsonPrimitive(repeats),
            "point_x" to if (isPoint) selection[0] else JsonPrimitive(""),
            "point_y" to if (isPoint) selection[1] else JsonPrimitive(""),
        )
        var data = fill(m.schema["service_data"], vars)
        if (data.isNull) data = JsonObject(emptyMap())
        if (m.schema["target"] is JsonObject) {
            val target = fill(m.schema["target"], vars)
            data = JsonObject((data.obj ?: emptyMap()) + (target.obj ?: emptyMap()))
        }
        return Call(svc, data)
    }

    fun unitText(u: String) = when (u) {
        "unit.meter_squared_shortcut" -> "m²"
        "unit.minute_shortcut" -> "min"
        "unit.hour_shortcut" -> "h"
        "unit.meter_shortcut" -> "m"
        else -> u
    }

    fun attrText(v: JsonElement): String = when {
        v.isNull -> ""
        v.num != null -> Model.trimNum(v.num!!)
        v.str != null -> v.str!!.replace('_', ' ')
        v.bool != null -> Tr.t(if (v.bool == true) com.vknxworks.homectrl.R.string.on else com.vknxworks.homectrl.R.string.off)
        else -> v.toString()
    }
}

// ---------------------------------------------------------------- Bambu Lab

/** One AMS tray (or the external spool). */
data class Tray(val id: String, val colour: String, val name: String, val kind: String, val remain: Double?, val active: Boolean, val empty: Boolean)

data class PrinterError(val severity: String, val message: String, val code: String?, val url: String?)

object Bambu {
    val KINDS = listOf("print_status-card", "print_control-card", "ams-card", "ams-graphic-card", "ams-gauge-card", "spool-card", "error-card", "skip_objects-card", "filament-inventory-card")
    private val PRINTER_MODELS = setOf("A1", "A1 MINI", "A1MINI", "A2L", "H2C", "H2D", "H2DPRO", "H2S", "H3C", "P1P", "P1S", "P2S", "P3C", "X1C", "X1E", "X2D")
    private val AMS_MODELS = setOf("AMS", "AMS LITE", "AMS 2 PRO", "AMS 3H", "AMS 3P", "AMS HT")

    val PRINTER_KEYS = listOf(
        "aux_fan", "aux_fan_speed", "bed_temp", "camera|camera", "chamber_fan", "chamber_fan_speed", "chamber_light", "chamber_temp", "target_chamber_temp", "cooling_fan", "cooling_fan_speed", "cover_image", "current_layer", "developer_lan_mode", "door_open", "end_time", "exhaust_fan", "exhaust_fan_speed", "humidity", "mqtt_encryption", "nozzle_temp", "part_fan", "part_fan_speed", "pause", "pick_image", "power", "print_progress", "print_status", "printable_objects", "printing_speed", "remaining_time", "resume", "right_aux_fan", "right_aux_fan_speed", "skipped_objects", "speed_profile", "stage", "stop", "target_bed_temp", "target_bed_temperature", "target_nozzle_temp", "target_nozzle_temperature", "total_layers", "active_tray", "hms_errors", "print_error", "printer_name", "image|p1p_camera", "subtask_name",
    )
    val AMS_KEYS = listOf("ams_temp", "humidity", "humidity_index") + (1..9).map { "tray_$it" } + listOf("remaining_drying_time", "zone_temperature", "zone_humidity", "external_spool")

    fun modelOf(m: Meta, dev: String): String = m.devices[dev]?.info?.get("model")?.str?.uppercase().orEmpty()

    /** The printer's or AMS's device: the one named, or ("MOCK", as the card's editor writes it) the first Bambu Lab one. */
    fun device(m: Meta, id: String?, printer: Boolean): String? {
        val want = id?.takeIf { it.isNotEmpty() } ?: return null
        if (want != "MOCK") return want.takeIf { m.devices.containsKey(it) }
        val models = if (printer) PRINTER_MODELS else AMS_MODELS
        return m.devices.entries.filter { it.value.info["manufacturer"].str == "Bambu Lab" }.sortedBy { it.key }
            .firstOrNull { it.value.info["model"].str?.uppercase() in models }?.key
    }

    /** The device's entities by what ha-bambulab calls them (translation key), as the cards find them. */
    fun entities(m: Meta, states: Map<String, Entity>, dev: String, keys: List<String>): Map<String, String> {
        val out = HashMap<String, String>()
        for (id in m.registry.keys.sorted()) {
            val r = m.registry.getValue(id)
            if (r.deviceId != dev) continue
            val tk = r.translationKey.orEmpty()
            for (key in keys) {
                when (r.platform) {
                    "bambu_lab" -> {
                        if (key.contains('|')) {
                            val (domain, name) = key.split('|', limit = 2)
                            if (id.startsWith(domain) && tk == name) out[name] = id
                        } else if (tk == key) out[key] = id
                        else {
                            val base = key.substringBeforeLast('_')
                            val n = key.substringAfterLast('_')
                            if (n.isNotEmpty() && n.all { it.isDigit() } && key.contains('_') && tk == base) {
                                val slot = states[id]?.attr("slot")?.text
                                if (slot == n) out[key] = id
                            }
                        }
                    }
                    "mqtt" -> if (id.endsWith(key.trimStart('^'))) out[key] = id
                }
            }
        }
        return out
    }

    fun minutesText(m0: Double): String {
        val m = Math.round(maxOf(0.0, m0))
        val d = m / 1440
        val h = (m / 60) % 24
        val mm = m % 60
        return buildString {
            if (d > 0) append("${d}d ")
            if (h > 0) append("${h}h ")
            append("${mm}m")
        }
    }

    fun asMinutes(e: Entity): Double? {
        val v = e.state.toDoubleOrNull() ?: return null
        return when (e.attrStr("unit_of_measurement") ?: "min") {
            "s" -> v / 60
            "h" -> v * 60
            "d" -> v * 1440
            else -> v
        }
    }

    /** Where each part goes on the printer picture: key, x %, y %, height % (pictures). */
    fun layout(model: String): List<Pair<String, DoubleArray>> {
        fun l(vararg p: Pair<String, DoubleArray>) = p.toList()
        fun d(x: Double, y: Double, h: Double = 0.0) = doubleArrayOf(x, y, h)
        val a1 = l("power" to d(95.0, 9.0), "chamber_light" to d(46.0, 30.0), "nozzle_temp" to d(46.0, 42.0), "cover_image" to d(46.0, 60.0, 42.0), "bed_temp" to d(46.0, 81.0), "print_progress" to d(85.0, 81.0), "remaining_time" to d(85.0, 85.0), "stage" to d(46.0, 92.5), "end_time" to d(85.0, 94.5), "second_light" to d(62.0, 30.0), "power_usage" to d(85.0, 70.0))
        val mini = l("power" to d(95.0, 9.0), "chamber_light" to d(88.0, 29.0), "nozzle_temp" to d(41.0, 38.0), "cover_image" to d(41.0, 59.0, 42.0), "bed_temp" to d(41.0, 80.0), "print_progress" to d(74.0, 89.0), "remaining_time" to d(74.0, 93.0), "stage" to d(41.0, 93.0), "end_time" to d(74.0, 79.0), "second_light" to d(88.0, 40.0), "power_usage" to d(74.0, 69.0))
        val enclosed = l(
            "power" to d(95.5, 10.0), "print_progress" to d(29.0, 6.0), "remaining_time" to d(29.0, 11.0), "end_time" to d(57.0, 11.0), "chamber_light" to d(13.0, 24.0),
            "chamber_fan_speed" to d(86.0, 24.0), "nozzle_temp" to d(50.0, 31.0), "chamber_temp" to d(86.0, 33.0), "second_light" to d(13.0, 35.0), "humidity" to d(86.0, 42.0),
            "aux_fan_speed" to d(13.0, 60.0), "cover_image" to d(50.0, 60.0, 50.0), "door_open" to d(86.0, 60.0), "power_usage" to d(13.0, 85.0), "bed_temp" to d(50.0, 88.0), "stage" to d(50.0, 95.0),
        )
        return when (model) {
            "A1", "A2L" -> a1
            "A1 MINI", "A1MINI" -> mini
            else -> enclosed
        }
    }

    fun openFrame(model: String) = model in setOf("A1", "A1 MINI", "A1MINI", "A2L", "P1P")

    /** Skipping objects is possible: 2 to 64 objects, the pick image, and no encryption without LAN mode. */
    fun skipPossible(states: Map<String, Entity>, ents: Map<String, String>): Boolean {
        fun av(k: String) = ents[k]?.let { states[it] }?.takeIf { !it.unavailable }
        val n = av("printable_objects")?.attr("objects")?.obj?.size ?: 0
        val pick = ents["pick_image"]?.let { states[it] } != null
        val encrypted = av("mqtt_encryption")?.state == "on"
        val lan = av("developer_lan_mode")?.state == "on"
        return pick && n in 2..64 && (!encrypted || lan)
    }

    fun tray(e: Entity, custom: Entity?): Tray {
        val empty = e.attr("empty").bool == true || e.attrStr("type") == "Empty" || e.state == "Empty"
        var remain = if (e.attr("remain_enabled").bool == true) e.attrNum("remain")?.takeIf { it >= 0 } else null
        custom?.state?.toDoubleOrNull()?.let { remain = it }
        return Tray(e.id, e.attrStr("color") ?: "#00000000", e.attrStr("name") ?: e.state, e.attrStr("type").orEmpty(), remain, e.attr("active").bool == true || e.attr("in_extruder").bool == true, empty)
    }

    /** The printer's errors: the print error first, then the HMS errors by severity. */
    fun errors(printError: Entity?, hms: Entity?): List<PrinterError> {
        val out = mutableListOf<PrinterError>()
        if (printError != null && printError.state == "on") printError.attrStr("error")?.takeIf { it.isNotBlank() }?.let { out += PrinterError("fatal", it, printError.attrStr("code"), null) }
        if (hms != null && hms.state == "on") {
            val n = (hms.attr("Count").long ?: hms.attrStr("Count")?.toLongOrNull() ?: 0).toInt()
            val list = (1..n).mapNotNull { i ->
                val m = hms.attrStr("$i-Error")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                PrinterError(
                    (hms.attrStr("$i-Severity") ?: "unknown").lowercase(), m, hms.attrStr("$i-Code"),
                    hms.attrStr("$i-Wiki")?.takeIf { it.startsWith("https://") || it.startsWith("http://") },
                )
            }
            val rank = mapOf("fatal" to 0, "serious" to 1, "common" to 2, "info" to 3)
            out += list.sortedBy { rank[it.severity] ?: 4 }
        }
        return out
    }
}
