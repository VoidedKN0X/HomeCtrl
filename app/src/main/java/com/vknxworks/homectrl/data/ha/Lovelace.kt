package com.vknxworks.homectrl.data.ha

import com.vknxworks.homectrl.R
import com.vknxworks.homectrl.data.JsonFormat
import com.vknxworks.homectrl.data.bool
import com.vknxworks.homectrl.data.crypto.SealedFile
import com.vknxworks.homectrl.data.get
import com.vknxworks.homectrl.data.jo
import com.vknxworks.homectrl.data.list
import com.vknxworks.homectrl.data.obj
import com.vknxworks.homectrl.data.str
import com.vknxworks.homectrl.data.strings
import com.vknxworks.homectrl.data.with
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import java.io.File

/** A dashboard in the drawer: its url_path ("" for the default one, "home" for the Overview). */
@Serializable
data class Dash(val key: String = "", val title: String = "", val icon: String = "", val show_in_sidebar: Boolean = true, val mode: String = "")

/** A page of Home Assistant's sidebar (get_panels). */
@Serializable
data class Panel(
    val url_path: String = "",
    val component: String = "",
    val title: String = "",
    val icon: String = "",
    val show_in_sidebar: Boolean = true,
    val default_visible: Boolean = true,
    val mode: String = "",
)

@Serializable
private data class Store(
    val dashboards: List<Dash> = emptyList(),
    val configs: Map<String, JsonElement> = emptyMap(),
    val resources: Int = 0,
    val panels: List<Panel> = emptyList(),
    val order: List<String> = emptyList(),
    val hidden: List<String> = emptyList(),
    val default_panel: String = "",
)

/**
 * Your Home Assistant dashboards (Lovelace): the list, each one's configuration, and the sidebar's order, kept
 * per server (sealed at rest) so they show at once, also offline (as lovelace.rs in HomeCtrl for Linux).
 */
class Lovelace(private val dir: File, private val key: () -> ByteArray?) {
    private val stores = HashMap<String, Store>()

    companion object {
        /** HomeCtrl's own layout ("All entities"). */
        const val OWN = "#entities"

        private val HIDDEN_DOMAINS = setOf(
            "ai_task", "automation", "configurator", "conversation", "device_tracker", "event", "geo_location", "image_processing", "notify", "persistent_notification", "script", "stt", "sun", "tag", "todo", "tts", "wake_word", "zone", "assist_satellite", "update",
        )

        fun keyOfPanel(panel: String, panels: List<Panel>): String {
            val legacy = panels.any { it.url_path == "lovelace" && it.mode.isNotEmpty() }
            val hasHome = panels.any { it.url_path == "home" }
            return when {
                panel == "lovelace" && (legacy || !hasHome) -> ""
                panel == "lovelace" || panel == "" -> if (hasHome) "home" else ""
                panels.any { it.url_path == panel && it.component == "lovelace" } -> panel
                else -> if (hasHome) "home" else ""
            }
        }

        fun panelOfKey(key: String) = key.ifEmpty { "lovelace" }

        fun panelTitle(p: Panel): String = when (p.title) {
            "home" -> Tr.t(R.string.overview)
            "energy" -> Tr.t(R.string.energy)
            "map" -> Tr.t(R.string.map)
            "logbook" -> Tr.t(R.string.activity)
            "history" -> Tr.t(R.string.history)
            "media_browser" -> Tr.t(R.string.media)
            "todo" -> Tr.t(R.string.d_todo)
            "calendar" -> Tr.t(R.string.calendar)
            "config" -> Tr.t(R.string.settings)
            "light" -> Tr.t(R.string.d_lights)
            "climate" -> Tr.t(R.string.d_climate)
            "security" -> Tr.t(R.string.security)
            "maintenance" -> Tr.t(R.string.maintenance)
            "" -> if (p.url_path == "lovelace") Tr.t(R.string.overview) else p.url_path
            else -> p.title
        }

        /** Home Assistant's sidebar for you: your order and hidden pages, then its own order. */
        fun sortSidebar(panels: List<Panel>, order: List<String>, hidden: List<String>, default: String): List<Panel> {
            val defaultPath = panelOfKey(keyOfPanel(default, panels))
            val list = panels.filter { it.url_path !in setOf("profile", "config", "notfound") }.filter { p ->
                p.url_path == defaultPath || !(
                    (p.title.isEmpty() && p.url_path != "lovelace" && p.url_path != "home") ||
                        (p.url_path == "lovelace" && p.mode.isEmpty()) || !p.show_in_sidebar || p.url_path in hidden ||
                        (!p.default_visible && p.url_path !in order)
                    )
            }
            val builtin = mapOf("energy" to 1, "map" to 2, "logbook" to 3, "history" to 4)
            val titles = list.associate { it.url_path to panelTitle(it).lowercase() }
            return list.sortedWith { a, b ->
                val ra = order.indexOf(a.url_path).takeIf { it >= 0 }
                val rb = order.indexOf(b.url_path).takeIf { it >= 0 }
                when {
                    ra != null && rb != null && ra != rb -> ra.compareTo(rb)
                    ra != null && rb == null -> -1
                    ra == null && rb != null -> 1
                    a.url_path == defaultPath -> -1
                    b.url_path == defaultPath -> 1
                    a.component == "lovelace" && b.component == "lovelace" -> titles[a.url_path]!!.compareTo(titles[b.url_path]!!)
                    a.component == "lovelace" -> -1
                    b.component == "lovelace" -> 1
                    else -> {
                        val x = builtin[a.url_path]
                        val y = builtin[b.url_path]
                        when {
                            x != null && y != null -> x.compareTo(y)
                            x != null -> -1
                            y != null -> 1
                            else -> titles[a.url_path]!!.compareTo(titles[b.url_path]!!)
                        }
                    }
                }
            }
        }

        fun strategy(cfg: JsonElement): String? = cfg["strategy"]["type"].str

        private fun autoCard(id: String): JsonElement = when (id.substringBefore('.')) {
            "camera" -> jo("type" to "picture-entity", "entity" to id)
            "weather" -> jo("type" to "weather-forecast", "entity" to id, "show_forecast" to true)
            "media_player" -> jo("type" to "media-control", "entity" to id)
            else -> jo("type" to "tile", "entity" to id)
        }

        /** Entities for HomeCtrl's own layout ([allDomains]) or a generated dashboard. */
        fun shownEntities(c: Conn, allDomains: Boolean, showHidden: Boolean): List<String> =
            c.entities.value.keys.filter { id ->
                val d = id.substringBefore('.')
                c.visible(id, showHidden) && if (allDomains) d in Model.DOMAINS else d !in HIDDEN_DOMAINS && d != "person"
            }.sortedBy { c.name(it).lowercase() }

        /** By area (then by device inside an area), then by kind: (area id, title, [(device name, ids)]). */
        fun grouped(c: Conn, ids: List<String>): List<Triple<String, String, List<Pair<String, List<String>>>>> {
            val out = mutableListOf<Triple<String, String, List<Pair<String, List<String>>>>>()
            val areas = c.meta.value.areas
            fun byDevice(list: List<String>): List<Pair<String, List<String>>> {
                val keys = mutableListOf("")
                val groups = mutableListOf("" to mutableListOf<String>())
                for (id in list) {
                    val dev = c.deviceOf(id)?.let { (d, n) -> d to n.ifEmpty { c.name(id) } }
                    if (dev == null) {
                        groups[0].second += id
                        continue
                    }
                    val i = keys.indexOf(dev.first)
                    if (i >= 0) groups[i].second += id else {
                        keys += dev.first
                        groups += dev.second to mutableListOf(id)
                    }
                }
                val (plain, rest) = groups.partition { (n, l) -> n.isEmpty() || l.size == 1 }
                val lone = plain.flatMap { it.second }.sortedBy { c.name(it).lowercase() }
                val v = mutableListOf<Pair<String, List<String>>>()
                if (lone.isNotEmpty()) v += "" to lone
                v += rest.sortedBy { it.first.lowercase() }
                return v
            }
            for (a in areas) {
                val list = ids.filter { c.areaOf(it) == a.id }
                if (list.isNotEmpty()) out += Triple(a.id, a.name, byDevice(list))
            }
            val rest = ids.filter { id -> c.areaOf(id).let { a -> a == null || areas.none { it.id == a } } }
            for (d in Model.DOMAINS + "") {
                val list = rest.filter { i -> val dom = i.substringBefore('.'); if (d.isEmpty()) dom !in Model.DOMAINS else dom == d }
                if (list.isNotEmpty()) out += Triple("", if (d.isEmpty()) Tr.t(R.string.other) else Model.domainName(d), listOf("" to list))
            }
            return out
        }

        /** The dashboard Home Assistant generates when there's no saved one (by area, then by device). */
        fun generated(c: Conn, showHidden: Boolean): JsonElement {
            val ids = shownEntities(c, false, showHidden)
            val sections = grouped(c, ids).map { (area, title, groups) ->
                val icon = c.meta.value.areas.firstOrNull { it.id == area }?.icon
                val cards = mutableListOf<JsonElement>(jo("type" to "heading", "heading" to title, "icon" to icon, "heading_style" to "title"))
                for ((dev, list) in groups) {
                    if (dev.isNotEmpty()) cards += jo("type" to "heading", "heading" to dev, "heading_style" to "subtitle")
                    cards += list.map { autoCard(it) }
                }
                jo("type" to "grid", "cards" to cards)
            }
            val people = c.entities.value.keys.filter { it.startsWith("person.") && c.visible(it, showHidden) }.map { jo("type" to "entity", "entity" to it, "show_name" to true) }
            val title = c.locationName.ifEmpty { Tr.t(R.string.st_home) }
            return jo("views" to listOf(jo("title" to title, "path" to "home", "type" to "sections", "badges" to people, "sections" to sections, "homectrl_generated" to true)))
        }
    }

    private fun path(server: String) = File(dir, "dashboards/${server.replace('/', '_').replace('.', '_')}.json")

    @Synchronized
    private fun store(server: String): Store = stores.getOrPut(server) {
        runCatching {
            val f = path(server)
            val bytes = f.readBytes()
            val plain = if (SealedFile.isSealed(bytes)) SealedFile.open(key() ?: error("no key"), bytes) else bytes
            JsonFormat.decodeFromString(Store.serializer(), String(plain))
        }.getOrDefault(Store())
    }

    @Synchronized
    private fun update(server: String, f: (Store) -> Store) {
        val s = f(store(server))
        stores[server] = s
        val k = key() ?: return
        runCatching {
            val file = path(server)
            file.parentFile?.mkdirs()
            SealedFile.writeAtomic(file, File(file.path + ".tmp"), SealedFile.seal(k, JsonFormat.encodeToString(Store.serializer(), s).toByteArray()))
        }
    }

    @Synchronized
    fun forget(server: String) {
        stores.remove(server)
        path(server).delete()
    }

    @Synchronized
    fun forgetAll() {
        stores.clear()
        File(dir, "dashboards").deleteRecursively()
    }

    fun dashboards(server: String): List<Dash> = store(server).dashboards.ifEmpty { listOf(defaultDash(null)) }

    fun config(server: String, key: String): JsonElement? = store(server).configs[key]

    fun hasCustomResources(server: String) = store(server).resources > 0

    fun defaultKey(server: String): String = store(server).let { keyOfPanel(it.default_panel, it.panels) }

    fun sidebar(server: String): List<Panel> = store(server).let { sortSidebar(it.panels, it.order, it.hidden, it.default_panel) }

    private fun defaultDash(title: String?) = Dash("", title?.takeIf { it.isNotEmpty() } ?: Tr.t(R.string.overview), "mdi:view-dashboard", true, "storage")

    /** Fetches the list of dashboards and the sidebar from Home Assistant. */
    suspend fun refreshList(c: Conn): List<Dash> {
        val pv = c.call(jo("type" to "get_panels"))
        val panels = (pv.obj ?: JsonObject(emptyMap())).map { (k, p) ->
            Panel(p["url_path"].str ?: k, p["component_name"].str.orEmpty(), p["title"].str.orEmpty(), p["icon"].str.orEmpty(), p["show_in_sidebar"].bool ?: true, p["default_visible"].bool ?: true, p["config"]["mode"].str.orEmpty())
        }.sortedBy { it.url_path }
        val items = runCatching { c.call(jo("type" to "lovelace/dashboards/list")) }.getOrDefault(JsonNull).list
        val defaultTitle = items.firstOrNull { it["url_path"].str == "lovelace" }?.get("title").str
        var defaultPanel = ""
        for (kind in listOf("frontend/get_user_data", "frontend/get_system_data")) {
            val p = runCatching { c.call(jo("type" to kind, "key" to "core")) }.getOrNull()?.get("value")?.get("default_panel").str
            if (!p.isNullOrEmpty()) {
                defaultPanel = p
                break
            }
        }
        val side = runCatching { c.call(jo("type" to "frontend/get_user_data", "key" to "sidebar")) }.getOrDefault(JsonNull)
        val order = side["value"]["panelOrder"].strings
        val hidden = side["value"]["hiddenPanels"].strings
        val shown = sortSidebar(panels, order, hidden, defaultPanel)
        val dashes = mutableListOf<Dash>()
        val seen = HashSet<String>()
        for ((p, visible) in shown.map { it to true } + panels.map { it to false }) {
            if (!(p.component == "lovelace" || p.url_path == "home") || !seen.add(p.url_path)) continue
            if (p.url_path == "lovelace") {
                if (p.mode.isEmpty()) continue
                dashes += defaultDash(defaultTitle).copy(show_in_sidebar = visible)
                continue
            }
            val item = items.firstOrNull { it["url_path"].str == p.url_path }
            val title = if (p.url_path == "home") panelTitle(p) else item?.get("title").str ?: panelTitle(p)
            val icon = item?.get("icon").str ?: p.icon.ifEmpty { "mdi:view-dashboard" }
            dashes += Dash(p.url_path, title, icon, visible, if (p.url_path == "home") "home" else p.mode)
        }
        if (dashes.isEmpty()) dashes += defaultDash(defaultTitle)
        val resources = runCatching { c.call(jo("type" to "lovelace/resources")).list.size }.getOrDefault(0)
        update(c.serverId) { it.copy(dashboards = dashes, resources = resources, panels = panels, order = order, hidden = hidden, default_panel = defaultPanel) }
        return dashes
    }

    /** Fetches one dashboard's configuration ("home": the Overview strategy's settings). */
    suspend fun fetchConfig(c: Conn, key: String): JsonElement {
        if (key == "home") {
            var strategy: JsonElement = runCatching { c.call(jo("type" to "frontend/get_system_data", "key" to "home"))["value"] }.getOrNull()?.takeIf { it is JsonObject } ?: JsonObject(emptyMap())
            strategy = strategy.with("type", "home")
            runCatching { c.call(jo("type" to "usage_prediction/common_control")) }.onSuccess { strategy = strategy.with("homectrl_common", it["entities"]) }
            runCatching { c.call(jo("type" to "energy/get_prefs")) }.onSuccess { r ->
                val grid = r["energy_sources"].list.any { s -> s["type"].str == "grid" && (s["stat_energy_from"].str != null || s["flow_from"].list.isNotEmpty()) }
                strategy = strategy.with("homectrl_energy", grid)
            }
            val cfg = jo("strategy" to strategy)
            update(c.serverId) { it.copy(configs = it.configs + (key to cfg)) }
            return cfg
        }
        var msg: JsonElement = jo("type" to "lovelace/config", "force" to false)
        if (key.isNotEmpty()) msg = msg.with("url_path", key)
        val cfg = try {
            c.call(msg)
        } catch (e: ApiError.Ha) {
            if (e.code == "config_not_found") jo("strategy" to mapOf("type" to "original-states")) else throw e
        }
        update(c.serverId) { it.copy(configs = it.configs + (key to cfg)) }
        return cfg
    }
}
