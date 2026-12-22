package com.vknxworks.homectrl.data.ha

import com.vknxworks.homectrl.data.get
import com.vknxworks.homectrl.data.list
import com.vknxworks.homectrl.data.str
import kotlinx.serialization.json.JsonElement

/**
 * The Quick Settings tile: one entity of your choice, switched from Android's quick settings. Pure logic: which
 * entities can be picked, what a tap does to each kind, and when the tile shows as on.
 */
object QuickTile {
    data class Choice(val id: String, val name: String)

    /** Kinds a single tap can switch without a confirmation. Locks, alarm panels and garage-style covers are left out on purpose. */
    private val TOGGLES = setOf("light", "switch", "fan", "input_boolean", "humidifier", "siren", "automation", "media_player")
    private val RUNS = mapOf("scene" to "turn_on", "script" to "turn_on", "button" to "press", "input_button" to "press")

    fun domain(id: String) = id.substringBefore('.', "")

    fun pickable(id: String) = domain(id) in TOGGLES || domain(id) in RUNS

    /** What `/api/states` offers for the tile, by name. */
    fun choices(states: JsonElement): List<Choice> = states.list.mapNotNull { s ->
        val id = s["entity_id"].str ?: return@mapNotNull null
        if (!pickable(id)) return@mapNotNull null
        Choice(id, s["attributes"]["friendly_name"].str?.takeIf { it.isNotBlank() } ?: id)
    }.sortedBy { it.name.lowercase() }

    /** The service a tap calls: (domain, service). */
    fun service(id: String): Pair<String, String> {
        val d = domain(id)
        RUNS[d]?.let { return d to it }
        return "homeassistant" to "toggle"
    }

    /** Scenes, scripts and buttons have no on or off: the tile only runs them. */
    fun stateless(id: String) = domain(id) in RUNS

    fun isOn(state: String) = state in setOf("on", "playing", "paused", "buffering", "idle")

    fun unavailable(state: String) = state == "unavailable" || state == "unknown" || state.isEmpty()
}
