package com.vknxworks.homectrl.ui.dash

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.vknxworks.homectrl.R
import com.vknxworks.homectrl.data.bool
import com.vknxworks.homectrl.data.get
import com.vknxworks.homectrl.data.ha.Conn
import com.vknxworks.homectrl.data.ha.Grid
import com.vknxworks.homectrl.data.ha.HomeStrategy
import com.vknxworks.homectrl.data.ha.Lovelace
import com.vknxworks.homectrl.data.jo
import com.vknxworks.homectrl.data.list
import com.vknxworks.homectrl.data.obj
import com.vknxworks.homectrl.data.str
import com.vknxworks.homectrl.ui.LocalConn
import com.vknxworks.homectrl.ui.components.MessageView
import com.vknxworks.homectrl.ui.components.bottomClearance
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** A view's name on its tab: its title, else its path, else its number. */
fun viewTitle(v: JsonElement, i: Int): String = v["title"].str?.takeIf { it.isNotEmpty() } ?: v["path"].str ?: (i + 1).toString()

/** The view a path or number points at. */
fun findView(views: List<JsonElement>, want: String): Int? =
    views.indexOfFirst { it["path"].str == want }.takeIf { it >= 0 } ?: want.toIntOrNull()?.takeIf { it in views.indices }

/** The view's `visible`: true/false, or a list of users who see it. */
fun viewVisible(c: Conn?, v: JsonElement): Boolean = when (val x = v["visible"]) {
    is JsonPrimitive -> x.bool ?: true
    is JsonArray -> x.any { it["user"].str == c?.userId }
    else -> true
}

/** A dashboard's configuration with its views ready to draw (strategies generated). */
fun resolveConfig(c: Conn?, cfg: JsonElement, showHidden: Boolean): JsonElement {
    val strategy = Lovelace.strategy(cfg) ?: return cfg
    if (c == null) return jo("views" to emptyList<Any>())
    return when (strategy) {
        "home" -> HomeStrategy.generate(c, cfg["strategy"])
        else -> Lovelace.generated(c, showHidden)
    }
}

/** A view drawn natively: sections in Home Assistant's 12-column grid, or a column of cards (masonry, panel, sidebar). */
@Composable
fun ViewContent(v: JsonElement, showHidden: Boolean, header: (LazyListScope.() -> Unit)? = null) {
    val conn = LocalConn.current
    val loaded by (conn?.loaded ?: remember { kotlinx.coroutines.flow.MutableStateFlow(false) }).collectAsState()
    var view = v
    // A view of its own strategy: the generated layout.
    if (v["strategy"].obj != null) {
        if (conn == null || !loaded) return
        view = (if (v["strategy"]["type"].str == "home") HomeStrategy.generate(conn, v["strategy"]) else Lovelace.generated(conn, showHidden))["views"].list.firstOrNull() ?: return
    }
    val kind = view["type"].str ?: if (view["sections"] is JsonArray) "sections" else "masonry"
    val badges = view["badges"].list
    val sections = view["sections"].list + if (visible(view["sidebar"]["visibility"])) view["sidebar"]["sections"].list else emptyList()
    val empty = view["cards"].list.isEmpty() && sections.isEmpty() && badges.isEmpty() && view["header"]["card"].obj == null
    LazyColumn(Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 12.dp, vertical = if (kind == "sections") 16.dp else 8.dp)) {
        header?.invoke(this)
        view["header"]["card"].obj?.let { h -> item { HaCard(h, Modifier.padding(bottom = 12.dp)) } }
        if (badges.isNotEmpty()) item { Badges(view["badges"]) }
        when (kind) {
            "sections" -> items(sections) { s -> SectionView(s) }
            "panel" -> view["cards"].list.firstOrNull()?.let { c -> item { HaCard(c) } }
            else -> items(view["cards"].list) { c -> Box(Modifier.padding(vertical = 4.dp)) { HaCard(c) } }
        }
        if (empty) item { MessageView(com.vknxworks.homectrl.ui.icons.MdiVector("mdi:view-dashboard"), stringResource(R.string.view_empty), stringResource(R.string.view_empty_body)) }
        item { Spacer(Modifier.size(24.dp).bottomClearance()) }
    }
}

/** A section: its cards in the 12-column grid (rows of 56 dp, 8 dp apart: two tiles side by side on a phone). */
@Composable
fun SectionView(s: JsonElement) {
    if (!visible(s["visibility"])) return
    val cards = buildList {
        s["title"].str?.takeIf { it.isNotEmpty() }?.let { add(jo("type" to "heading", "heading" to it)) }
        addAll(s["cards"].list)
    }.filter { visible(it["visibility"]) }
    if (cards.isEmpty()) return
    if (s["type"].str != "grid" && s["type"].str != null) {
        Column(Modifier.padding(vertical = 12.dp)) { for (c in cards) Box(Modifier.padding(vertical = 4.dp)) { HaCard(c) } }
        return
    }
    val sizes = cards.map { Grid.size(it) }
    val places = Grid.place(sizes.map { (c, r) -> c to (r ?: 1) })
    Box(Modifier.padding(vertical = 12.dp)) {
        SectionGrid(sizes, places) {
            // One layout child per card, also when a card shows nothing.
            for ((i, c) in cards.withIndex()) Box { HaCard(c, fill = sizes[i].second != null) }
        }
    }
}

/** Lays children out at their grid places; fixed rows are 56 dp tall (more when a card needs it) with 8 dp gaps, others as tall as they need. */
@Composable
fun SectionGrid(sizes: List<Pair<Int, Int?>>, places: List<Pair<Int, Int>>, content: @Composable () -> Unit) {
    Layout(content) { measurables, constraints ->
        val width = constraints.maxWidth
        val gap = 8.dp.roundToPx()
        val rowH = 56.dp.roundToPx()
        val colW = (width - 11 * gap).coerceAtLeast(0) / 12f
        fun itemW(cols: Int) = (colW * cols + (cols - 1) * gap).toInt()
        val n = measurables.size.coerceAtMost(sizes.size)
        val heights = IntArray(n)
        val placeables = arrayOfNulls<androidx.compose.ui.layout.Placeable>(n)
        // Auto-height items first, to know their heights.
        for (i in 0 until n) {
            val (cols, rows) = sizes[i]
            if (rows == null) {
                val p = measurables[i].measure(Constraints(minWidth = itemW(cols), maxWidth = itemW(cols)))
                placeables[i] = p
                heights[i] = p.height
            } else {
                // Grid rows are 56 dp, but a card never gets less than it needs (large text, display size): its
                // rows grow instead of cutting it off. Cards that can't tell (lazy lists, maps) keep the grid size.
                val fixed = rows * rowH + (rows - 1) * gap
                val need = runCatching { measurables[i].minIntrinsicHeight(itemW(cols)) }.getOrDefault(0)
                heights[i] = maxOf(fixed, need)
            }
        }
        val nRows = (0 until n).maxOfOrNull { places[it].second + (sizes[it].second ?: 1) } ?: 0
        val rows = IntArray(nRows)
        for (i in 0 until n) if ((sizes[i].second ?: 1) == 1) rows[places[i].second] = maxOf(rows[places[i].second], heights[i])
        for (i in (0 until n).filter { (sizes[it].second ?: 1) > 1 }.sortedBy { sizes[it].second }) {
            val span = sizes[i].second!!
            val a = places[i].second
            val have = (a until a + span).sumOf { rows[it] } + gap * (span - 1)
            if (heights[i] > have) {
                val extra = heights[i] - have
                for (k in 0 until span) rows[a + k] += extra / span + if (k < extra % span) 1 else 0
            }
        }
        val tops = IntArray(nRows + 1)
        var y = 0
        for (r in 0 until nRows) {
            tops[r] = y
            if (rows[r] > 0) y += rows[r] + gap
        }
        tops[nRows] = y
        for (i in 0 until n) {
            if (placeables[i] == null) {
                val span = sizes[i].second!!
                val a = places[i].second
                val h = (a until a + span).sumOf { rows[it] } + gap * (span - 1)
                placeables[i] = measurables[i].measure(Constraints.fixed(itemW(sizes[i].first), h.coerceAtLeast(0)))
            }
        }
        val total = (y - gap).coerceAtLeast(0)
        layout(width, total) {
            for (i in 0 until n) {
                val x = (colW * places[i].first + places[i].first * gap).toInt()
                placeables[i]?.place(x, tops[places[i].second])
            }
        }
    }
}

@Suppress("unused")
private fun keep(o: JsonObject) = o
