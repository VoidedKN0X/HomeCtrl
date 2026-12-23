package com.vknxworks.homectrl.data.ha

import com.vknxworks.homectrl.data.get
import com.vknxworks.homectrl.data.list
import com.vknxworks.homectrl.data.str
import com.vknxworks.homectrl.data.text
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/**
 * The favourites on the home-screen widget. Pure logic: what can be picked, what a tap does to each, and what the
 * widget shows for a state.
 */
object Favourites {
    /** The widget is a handful of things you use, not a dashboard; it also keeps a refresh to a few small requests. */
    const val MAX = 12

    /** One favourite as the widget last knew it. */
    @Serializable
    data class Item(val id: String, val name: String, val state: String = "", val unit: String = "")

    /** Shown, never switched: a tap opens it in HomeCtrl. Locks, alarm panels and covers never move from a widget. */
    private val SHOWN = setOf(
        "sensor", "binary_sensor", "climate", "cover", "lock", "alarm_control_panel", "person", "device_tracker", "weather",
        "vacuum", "lawn_mower", "valve", "water_heater", "input_number", "number", "input_select", "select", "timer", "counter", "sun", "zone",
    )

    fun pickable(id: String) = QuickTile.pickable(id) || QuickTile.domain(id) in SHOWN

    /** What `/api/states` offers for the widget, by name. */
    fun items(states: JsonElement): List<Item> = states.list.mapNotNull(::item).filter { pickable(it.id) }.sortedBy { it.name.lowercase() }

    /** One entry of `/api/states`, or the answer of `/api/states/<id>`. */
    fun item(s: JsonElement): Item? {
        val id = s["entity_id"].str ?: return null
        val a = s["attributes"]
        return Item(id, a["friendly_name"].str?.takeIf { it.isNotBlank() } ?: id, s["state"].text.orEmpty(), a["unit_of_measurement"].str.orEmpty())
    }

    /** The saved choice in its own order, with what is known of each. */
    fun merge(chosen: List<String>, known: List<Item>): List<Item> {
        val byId = known.associateBy { it.id }
        return chosen.distinct().filter(::pickable).take(MAX).map { byId[it] ?: Item(it, it) }
    }

    fun gone(i: Item) = !QuickTile.stateless(i.id) && i.state in setOf("unavailable", "unknown", "")

    fun isOn(i: Item) = QuickTile.pickable(i.id) && !QuickTile.stateless(i.id) && QuickTile.isOn(i.state)

    /**
     * What a tap does: (domain, service), or null when it only opens HomeCtrl. The widget can be minutes old, so a tap
     * asks for the opposite of what it shows ("turn on") and never for a blind switch: a lamp somebody turned on
     * meanwhile stays on instead of going off.
     */
    fun service(i: Item): Pair<String, String>? = when {
        !QuickTile.pickable(i.id) -> null
        QuickTile.stateless(i.id) -> QuickTile.service(i.id)
        gone(i) -> null
        isOn(i) -> "homeassistant" to "turn_off"
        else -> "homeassistant" to "turn_on"
    }

    /** A state in words: [word] gives the app's own word for the usual ones, the rest is shown as Home Assistant wrote it. */
    fun label(i: Item, word: (String) -> String?): String {
        if (QuickTile.stateless(i.id)) return word("run").orEmpty()
        if (gone(i)) return word("unavailable").orEmpty()
        if (i.unit.isNotEmpty()) return "${i.state} ${i.unit}"
        return word(i.state) ?: i.state.replace('_', ' ').replaceFirstChar(Char::uppercase)
    }

    /** Columns and rows of cells that fit in a widget of [w] x [h] dp for [n] favourites; [scale] is the phone's text size. */
    fun grid(w: Float, h: Float, n: Int, scale: Float, header: Boolean): Pair<Int, Int> {
        val cell = 54f * scale.coerceIn(1f, 1.8f)
        val cols = (w / 116f).toInt().coerceIn(1, 4)
        val rows = ((h - 20f - if (header) HEADER_DP else 0f) / cell).toInt().coerceIn(1, MAX)
        // Fewer favourites than places: fewer rows, so the cells fill the widget.
        val need = ((n + cols - 1) / cols).coerceAtLeast(1)
        return cols to rows.coerceAtMost(need)
    }

    /** A widget one cell high has no room for the line with the time. */
    fun header(h: Float) = h >= 110f

    const val HEADER_DP = 34f
}
