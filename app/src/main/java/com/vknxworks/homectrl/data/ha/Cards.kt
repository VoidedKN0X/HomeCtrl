package com.vknxworks.homectrl.data.ha

import com.vknxworks.homectrl.data.bool
import com.vknxworks.homectrl.data.get
import com.vknxworks.homectrl.data.isNull
import com.vknxworks.homectrl.data.list
import com.vknxworks.homectrl.data.long
import com.vknxworks.homectrl.data.num
import com.vknxworks.homectrl.data.obj
import com.vknxworks.homectrl.data.str
import com.vknxworks.homectrl.data.text
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.time.LocalDateTime

/** Visibility rules of views, sections, cards and badges (state, numeric state, screen, user, time, and/or/not). */
object Cond {
    private fun resolve(c: Conn?, v: JsonElement): String? {
        val s = (v as? JsonPrimitive)?.takeIf { it !is kotlinx.serialization.json.JsonNull }?.content ?: return null
        if (s.contains('.') && !s.contains(' ') && s.substringBefore('.').all { it.isLowerCase() || it == '_' }) {
            c?.entity(s)?.let { return it.state }
        }
        return s
    }

    private fun values(c: Conn?, v: JsonElement): List<String> = when (v) {
        is JsonArray -> v.mapNotNull { resolve(c, it) }
        is JsonNull -> emptyList()
        else -> listOfNotNull(resolve(c, v))
    }

    private fun number(c: Conn?, v: JsonElement): Double? = v.num ?: resolve(c, v)?.toDoubleOrNull()

    fun mediaMatches(q: String, width: Int): Boolean = q.split(" and ").all { part ->
        val p = part.trim().trim('(', ')')
        val i = p.indexOf(':')
        if (i < 0) return@all true
        val px = p.substring(i + 1).trim().removeSuffix("px").trim().toIntOrNull() ?: 0
        when (p.substring(0, i).trim()) {
            "min-width" -> width >= px
            "max-width" -> width <= px
            else -> true
        }
    }

    fun timeMatches(cond: JsonElement, now: LocalDateTime = LocalDateTime.now()): Boolean {
        val minutes = now.hour * 60 + now.minute
        fun parse(v: JsonElement): Int? {
            val s = v.str ?: return null
            val parts = s.split(':')
            return (parts[0].toIntOrNull() ?: return null) * 60 + (parts.getOrNull(1)?.toIntOrNull() ?: 0)
        }
        val after = parse(cond["after"])
        val before = parse(cond["before"])
        val inTime = when {
            after != null && before != null && after <= before -> minutes in after until before
            after != null && before != null -> minutes >= after || minutes < before
            after != null -> minutes >= after
            before != null -> minutes < before
            else -> true
        }
        val today = listOf("mon", "tue", "wed", "thu", "fri", "sat", "sun")[now.dayOfWeek.value - 1]
        val weekday = when (val w = cond["weekdays"]) {
            is JsonArray -> w.any { it.str == today }
            is JsonPrimitive -> if (w.isString) w.content == today else true
            else -> true
        }
        return inTime && weekday
    }

    /** Whether one condition holds. [width] is the screen width in dp. */
    fun one(c: Conn?, cond: JsonElement, width: Int): Boolean {
        val kind = cond["condition"].str ?: if (!cond["entity"].isNull) "state" else ""
        return when (kind) {
            "state" -> {
                val id = cond["entity"].str ?: return true
                val st = c?.entity(id)?.state ?: "unavailable"
                val yes = values(c, cond["state"])
                val no = values(c, cond["state_not"])
                (yes.isEmpty() || st in yes) && st !in no
            }
            "numeric_state" -> {
                val v = cond["entity"].str?.let { c?.entity(it) }?.state?.toDoubleOrNull() ?: return false
                (number(c, cond["above"])?.let { v > it } ?: true) && (number(c, cond["below"])?.let { v < it } ?: true)
            }
            "screen" -> cond["media_query"].str?.let { mediaMatches(it, width) } ?: true
            "user" -> cond["users"].let { u -> u !is JsonArray || u.any { it.str == c?.userId } }
            "time" -> timeMatches(cond)
            "and" -> all(c, cond["conditions"], width)
            "or" -> cond["conditions"].let { a -> a !is JsonArray || a.any { one(c, it, width) } }
            "not" -> cond["conditions"].let { a -> a !is JsonArray || a.none { one(c, it, width) } }
            else -> true
        }
    }

    fun all(c: Conn?, conds: JsonElement, width: Int): Boolean = conds !is JsonArray || conds.all { one(c, it, width) }

    /** The entities a set of conditions looks at. */
    fun entities(conds: JsonElement): List<String> {
        val out = mutableListOf<String>()
        fun walk(v: JsonElement) {
            when (v) {
                is JsonArray -> v.forEach { walk(it) }
                is JsonObject -> {
                    v["entity"].str?.let { out += it }
                    for (k in listOf("state", "state_not", "above", "below")) {
                        when (val x = v[k]) {
                            is JsonPrimitive -> x.str?.takeIf { it.contains('.') && !it.contains(' ') }?.let { out += it }
                            is JsonArray -> x.mapNotNull { it.str }.filter { it.contains('.') && !it.contains(' ') }.forEach { out += it }
                            else -> {}
                        }
                    }
                    v["conditions"].takeUnless { it.isNull }?.let { walk(it) }
                }
                else -> {}
            }
        }
        walk(conds)
        return out.distinct().sorted()
    }
}

/** Card sizes in a sections view's 12-column grid, and where they go (cards.rs in HomeCtrl for Linux). */
object Grid {
    /** (columns, rows or null for its own height, smallest columns, smallest rows). */
    private fun defaultSize(cfg: JsonElement): IntArray4 {
        val features = cfg["features"].list.size
        val inline = cfg["features_position"].str == "inline" && features > 0
        val vertical = cfg["vertical"].bool == true
        return when (cfg["type"].str.orEmpty()) {
            "tile" -> {
                var rows = 1 + if (inline) 0 else features
                var minC = if (inline) 12 else 6
                if (vertical) {
                    rows += 1
                    minC = 3
                }
                IntArray4(6, rows, minC, rows)
            }
            "home-summary", "repairs", "updates" -> IntArray4(6, if (vertical) 2 else 1, if (vertical) 3 else 6, 1)
            "area" -> {
                val compact = cfg["display_type"].str == "compact"
                var rows = 1 + if (inline) 0 else features
                var minC = 6
                var cols = 6
                if (inline) {
                    cols = 12
                    minC = 12
                }
                if (vertical) {
                    rows += 1
                    minC = 3
                }
                if (!compact) rows += if (inline) 3 else 2
                IntArray4(cols, rows, minC, rows)
            }
            "button" -> {
                val icon = cfg["show_icon"].bool != false
                val text = cfg["show_name"].bool != false || cfg["show_state"].bool == true
                if (icon && text) IntArray4(6, 2, 2, 2) else IntArray4(3, 1, 2, 1)
            }
            "entity", "sensor", "statistic" -> IntArray4(6, 2, 6, 2)
            "thermostat", "humidifier" -> {
                val fh = (features * 2 + 2) / 3
                IntArray4(12, 5 + fh, 6, 2 + fh)
            }
            "weather-forecast" -> {
                val current = cfg["show_current"].bool != false
                val forecast = cfg["show_forecast"].bool != false
                val rows = 1 + (if (current) 1 else 0) + (if (forecast) 1 else 0) + (if (forecast && cfg["forecast_type"].str == "daily") 1 else 0)
                IntArray4(12, rows, 4, rows)
            }
            "picture-entity", "picture-glance", "picture" -> if (cfg["grid_options"]["rows"].num != null) IntArray4(12, null, 3, 1) else IntArray4(12, null, 1, 1)
            "heading" -> IntArray4(12, null, 3, 1)
            else -> IntArray4(12, null, 1, 1)
        }
    }

    data class IntArray4(val cols: Int, val rows: Int?, val minC: Int, val minR: Int)

    /** How many of the 12 columns and how many rows a card takes (rows null: its own height). */
    fun size(cfg: JsonElement): Pair<Int, Int?> {
        val d = defaultSize(cfg)
        var cols = d.cols
        var rows = d.rows
        val go = cfg["grid_options"]
        val lo = cfg["layout_options"]
        when {
            go["columns"].str == "full" || lo["grid_columns"].str == "full" -> cols = 12
            go["columns"].long != null -> cols = go["columns"].long!!.toInt()
            lo["grid_columns"].long != null -> cols = lo["grid_columns"].long!!.toInt() * 3
        }
        if (cfg["type"].str == "heading" && go["columns"].isNull) cols = 12
        val r = go["rows"].long ?: lo["grid_rows"].long
        if (go["rows"].str == "auto" || lo["grid_rows"].str == "auto") rows = null else if (r != null) rows = r.toInt()
        cols = cols.coerceAtLeast(minOf(d.minC, 12)).coerceIn(1, 12)
        go["max_columns"].long?.let { cols = minOf(cols, it.toInt()) }
        val outRows = rows?.let {
            var x = maxOf(it, d.minR)
            go["max_rows"].long?.let { m -> x = minOf(x, m.toInt()) }
            maxOf(x, 1)
        }
        return cols to outRows
    }

    /** Where cards go in a 12-column grid, the way CSS grid places them: (column, row) per card. */
    fun place(sizes: List<Pair<Int, Int>>): List<Pair<Int, Int>> {
        val used = mutableListOf<BooleanArray>()
        var cr = 0
        var cc = 0
        val out = mutableListOf<Pair<Int, Int>>()
        for ((w0, h0) in sizes) {
            val w = w0.coerceIn(1, 12)
            val h = maxOf(h0, 1)
            while (true) {
                if (cc + w > 12) {
                    cr++
                    cc = 0
                    continue
                }
                while (used.size < cr + h) used += BooleanArray(12)
                val free = (cr until cr + h).all { r -> (cc until cc + w).all { !used[r][it] } }
                if (free) {
                    for (r in cr until cr + h) for (c in cc until cc + w) used[r][c] = true
                    out += cc to cr
                    cc += w
                    break
                }
                cc++
            }
        }
        return out
    }

    /** The entity a card or row names ("light.a" or {"entity": …}). */
    fun ent(v: JsonElement): String? = v.str ?: v["entity"].str

    /** Every entity a card mentions (for the fallback list of unknown cards). */
    fun mentioned(cfg: JsonElement): List<String> {
        val out = mutableListOf<String>()
        fun walk(v: JsonElement, key: String?) {
            when (v) {
                is JsonObject -> v.forEach { (k, x) -> walk(x, k) }
                is JsonArray -> v.forEach { walk(it, key) }
                is JsonPrimitive -> v.str?.let { s ->
                    if ((key == "entity" || key == "entities" || key?.endsWith("_entity") == true || key?.endsWith("_id") == true) &&
                        Regex("^[a-z_]+\\.[a-z0-9_]+$").matches(s)) out += s
                }
                else -> {}
            }
        }
        walk(cfg, null)
        return out.distinct()
    }

    @Suppress("unused")
    private fun unused(e: JsonElement) = e.obj ?: e.text
}
