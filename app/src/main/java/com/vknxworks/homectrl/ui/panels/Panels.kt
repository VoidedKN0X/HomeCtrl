package com.vknxworks.homectrl.ui.panels

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vknxworks.homectrl.R
import com.vknxworks.homectrl.container
import com.vknxworks.homectrl.data.bool
import com.vknxworks.homectrl.data.get
import com.vknxworks.homectrl.data.ha.Fmt
import com.vknxworks.homectrl.data.ha.Look
import com.vknxworks.homectrl.data.ha.Model
import com.vknxworks.homectrl.data.ha.Rest
import com.vknxworks.homectrl.data.ha.Tr
import com.vknxworks.homectrl.data.jo
import com.vknxworks.homectrl.data.list
import com.vknxworks.homectrl.data.num
import com.vknxworks.homectrl.data.str
import com.vknxworks.homectrl.data.with
import com.vknxworks.homectrl.ui.LocalConn
import com.vknxworks.homectrl.ui.LocalEntities
import com.vknxworks.homectrl.ui.UiState
import com.vknxworks.homectrl.ui.act
import com.vknxworks.homectrl.ui.components.CtrlBottomSheet
import com.vknxworks.homectrl.ui.components.CtrlTextField
import com.vknxworks.homectrl.ui.components.HistoryChart
import com.vknxworks.homectrl.ui.components.MessageView
import com.vknxworks.homectrl.ui.components.bottomClearance
import com.vknxworks.homectrl.ui.dash.CardBox
import com.vknxworks.homectrl.ui.dash.CalendarCard
import com.vknxworks.homectrl.ui.dash.LogbookRow
import com.vknxworks.homectrl.ui.dash.TodoCard
import com.vknxworks.homectrl.ui.entity.ChoiceRow
import com.vknxworks.homectrl.ui.entity.Pill
import com.vknxworks.homectrl.ui.entityColour
import com.vknxworks.homectrl.ui.errorText
import com.vknxworks.homectrl.ui.home.SectionTitle
import com.vknxworks.homectrl.ui.icons.MdiIcon
import com.vknxworks.homectrl.ui.icons.MdiVector
import com.vknxworks.homectrl.ui.rememberPicture
import com.vknxworks.homectrl.ui.theme.CtrlColors
import com.vknxworks.homectrl.ui.theme.CtrlType
import com.vknxworks.homectrl.ui.toast
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonElement

/** The time ranges of Activity and History. */
@Composable
fun RangeChips(selected: Int, onPick: (Int) -> Unit) {
    val opts = listOf(1 to R.string.r_1h, 6 to R.string.r_6h, 24 to R.string.r_24h, 72 to R.string.r_3d, 168 to R.string.r_7d)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((h, label) in opts) Pill(stringResource(label), active = h == selected) { onPick(h) }
    }
}

/** Activity (Home Assistant's logbook): what happened, by day; for one entity when [entityId] is set. */
@Composable
fun LogbookPanel(entityId: String?) {
    val c = LocalContext.current.container
    val conn = LocalConn.current
    val settings by c.settings.settings.collectAsState()
    var reload by remember { mutableIntStateOf(0) }
    val hours = settings.logbookHours
    val entries by produceState<Result<List<JsonElement>>?>(null, hours, entityId, conn, reload) {
        val s = conn?.session ?: return@produceState
        val now = System.currentTimeMillis() / 1000
        value = runCatching { Rest.logbook(s, now - hours * 3600L, now, entityId) }
    }
    Column(Modifier.fillMaxSize()) {
        RangeChips(hours) { h -> c.appScope.launch { c.settings.update { it.copy(logbookHours = h) } } }
        val r = entries
        when {
            r == null -> {}
            r.isFailure -> MessageView(MdiVector("mdi:alert-circle-outline"), stringResource(R.string.something_wrong), errorText(r.exceptionOrNull()!!), actionLabel = stringResource(R.string.try_again), onAction = { reload++ })
            r.getOrThrow().isEmpty() -> MessageView(MdiVector("mdi:format-list-bulleted-type"), stringResource(R.string.nothing_happened), stringResource(R.string.nothing_logged))
            else -> LazyColumn(contentPadding = PaddingValues(horizontal = 16.dp)) {
                var lastDay = ""
                for (x in r.getOrThrow()) {
                    val t = x["when"].str?.let { Rest.parseTime(it) } ?: x["when"].num
                    val day = t?.let { Fmt.day(it) }.orEmpty()
                    if (day != lastDay) {
                        lastDay = day
                        item { Text(day, style = CtrlType.Label, color = CtrlColors.Muted, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)) }
                    }
                    item { LogbookRow(x) }
                }
                item { Spacer(Modifier.size(24.dp).bottomClearance()) }
            }
        }
    }
}

/** History: graphs of the entities you pick, from an hour to 7 days. */
@Composable
fun HistoryPanel() {
    val c = LocalContext.current.container
    val conn = LocalConn.current
    val settings by c.settings.settings.collectAsState()
    var picking by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { RangeChips(settings.historyHours) { h -> c.appScope.launch { c.settings.update { it.copy(historyHours = h) } } } }
            Pill(stringResource(R.string.add_entity), "mdi:plus", modifier = Modifier.padding(end = 12.dp)) { picking = true }
        }
        if (settings.historyEntities.isEmpty()) MessageView(MdiVector("mdi:chart-box"), stringResource(R.string.choose_entities), stringResource(R.string.choose_entities_body), actionLabel = stringResource(R.string.add_entity), onAction = { picking = true })
        else LazyColumn(contentPadding = PaddingValues(horizontal = 12.dp)) {
            items(settings.historyEntities) { id ->
                val e = LocalEntities.current.value[id]
                CardBox(Modifier.padding(vertical = 6.dp), padding = 14) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(conn?.name(id) ?: id, style = MaterialTheme.typography.titleSmall, color = CtrlColors.Text, modifier = Modifier.weight(1f).clickable { UiState.detail.value = id })
                        MdiIcon("mdi:close", size = 20.dp, tint = CtrlColors.Muted, modifier = Modifier.clickable { c.appScope.launch { c.settings.update { it.copy(historyEntities = it.historyEntities - id) } } }, contentDescription = stringResource(R.string.remove))
                    }
                    if (e != null) HistoryChart(e, settings.historyHours.toDouble(), Modifier.fillMaxWidth())
                }
            }
            item { Spacer(Modifier.size(24.dp).bottomClearance()) }
        }
    }
    if (picking) EntityPicker(stringResource(R.string.add_entity), onDismiss = { picking = false }) { id ->
        picking = false
        c.appScope.launch { c.settings.update { if (id in it.historyEntities) it else it.copy(historyEntities = it.historyEntities + id) } }
    }
}

/** A searchable list of entities to pick one from. */
@Composable
fun EntityPicker(title: String, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    val conn = LocalConn.current
    val ents = LocalEntities.current.value
    var q by remember { mutableStateOf("") }
    CtrlBottomSheet(onDismissRequest = onDismiss) {
        Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
        CtrlTextField(value = q, onValueChange = { q = it }, singleLine = true, placeholder = { Text(stringResource(R.string.search_entities)) }, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp))
        val list = remember(q, ents.size) {
            ents.keys.map { it to (conn?.name(it) ?: it) }.filter { (id, n) -> q.isBlank() || n.contains(q, true) || id.contains(q, true) }.sortedBy { it.second.lowercase() }.take(200)
        }
        LazyColumn(Modifier.navigationBarsPadding().heightIn(max = 520.dp), contentPadding = PaddingValues(bottom = 16.dp)) {
            items(list) { (id, name) ->
                val e = ents[id]
                Row(Modifier.fillMaxWidth().clickable { onPick(id) }.padding(horizontal = 24.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    MdiIcon(e?.let { Look.entityIcon(conn, it) }, size = 22.dp, tint = entityColour(e))
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(name, style = MaterialTheme.typography.bodyLarge, color = CtrlColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(id, style = CtrlType.Data, color = CtrlColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

/** Energy: today's grid use and return, solar, battery, gas and water, and your devices' use. */
@Composable
fun EnergyPanel() {
    val conn = LocalConn.current
    data class Stat(val id: String, val label: String, val icon: String, val unit: String)
    val data by produceState<Pair<List<Pair<Stat, Double?>>, List<Pair<String, Double?>>>?>(null, conn) {
        val c = conn ?: return@produceState
        val prefs = runCatching { c.call(jo("type" to "energy/get_prefs")) }.getOrNull()
        val stats = mutableListOf<Stat>()
        for (s in prefs["energy_sources"].list) {
            when (s["type"].str) {
                "grid" -> {
                    (s["flow_from"].list.mapNotNull { it["stat_energy_from"].str } + listOfNotNull(s["stat_energy_from"].str)).forEach { stats += Stat(it, Tr.t(R.string.grid_consumption), "mdi:transmission-tower", "kWh") }
                    (s["flow_to"].list.mapNotNull { it["stat_energy_to"].str } + listOfNotNull(s["stat_energy_to"].str)).forEach { stats += Stat(it, Tr.t(R.string.returned_to_grid), "mdi:transmission-tower", "kWh") }
                }
                "solar" -> s["stat_energy_from"].str?.let { stats += Stat(it, Tr.t(R.string.solar_production), "mdi:solar-power", "kWh") }
                "battery" -> {
                    s["stat_energy_from"].str?.let { stats += Stat(it, Tr.t(R.string.battery_discharge), "mdi:battery", "kWh") }
                    s["stat_energy_to"].str?.let { stats += Stat(it, Tr.t(R.string.battery_charge), "mdi:battery-charging", "kWh") }
                }
                "gas" -> s["stat_energy_from"].str?.let { stats += Stat(it, Tr.t(R.string.wh_gas), "mdi:fire", "") }
                "water" -> s["stat_energy_from"].str?.let { stats += Stat(it, Tr.t(R.string.water), "mdi:water", "") }
            }
        }
        suspend fun today(id: String) = runCatching { c.call(jo("type" to "recorder/statistic_during_period", "statistic_id" to id, "fixed_period" to mapOf("calendar" to mapOf("period" to "day")), "types" to listOf("change")))["change"].num }.getOrNull()
        val devices = prefs["device_consumption"].list.mapNotNull { d -> d["stat_consumption"].str?.let { id -> (d["name"].str ?: c.name(id)) to id } }
        value = stats.map { it to today(it.id) } to devices.map { (n, id) -> n to today(id) }
    }
    val d = data ?: return
    if (d.first.isEmpty() && d.second.isEmpty()) {
        MessageView(MdiVector("mdi:lightning-bolt"), stringResource(R.string.energy_not_set_up), stringResource(R.string.energy_not_set_up_body))
        return
    }
    LazyColumn(contentPadding = PaddingValues(12.dp)) {
        item { SectionTitle(stringResource(R.string.today)) }
        items(d.first.chunked(2)) { row ->
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((s, v) in row) {
                    val unit = s.unit.ifEmpty { conn?.entity(s.id)?.attrStr("unit_of_measurement").orEmpty() }
                    CardBox(Modifier.weight(1f), padding = 12) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            MdiIcon(s.icon, size = 24.dp, tint = androidx.compose.ui.graphics.Color(0xFFFFC107))
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(s.label, style = MaterialTheme.typography.bodyMedium, color = CtrlColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(v?.let { "${Fmt.number(it, 1)} $unit" } ?: "–", style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted)
                            }
                        }
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        if (d.second.isNotEmpty()) {
            item { SectionTitle(stringResource(R.string.d_devices), Modifier.padding(top = 12.dp)) }
            item {
                CardBox(padding = 14) {
                    for ((n, v) in d.second) Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                        Text(n, style = MaterialTheme.typography.bodyMedium, color = CtrlColors.Text, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(v?.let { "${Fmt.number(it, 2)} kWh" } ?: "–", style = MaterialTheme.typography.bodyMedium, color = CtrlColors.Muted)
                    }
                }
            }
        }
        item { Spacer(Modifier.size(24.dp).bottomClearance()) }
    }
}

/** Media: Home Assistant's media sources, folder by folder, played on the player you pick. */
@Composable
fun MediaPanel() {
    val context = LocalContext.current
    val conn = LocalConn.current
    val ents = LocalEntities.current.value
    val players = ents.keys.filter { it.startsWith("media_player.") }.sortedBy { conn?.name(it)?.lowercase() }
    var player by remember { mutableStateOf<String?>(null) }
    val trail = remember { mutableStateListOf<Pair<String?, String>>(null to Tr.t(R.string.media)) }
    val current = trail.last()
    val result by produceState<Result<List<JsonElement>>?>(null, current.first, conn) {
        val c = conn ?: return@produceState
        var msg: JsonElement = jo("type" to "media_source/browse_media")
        current.first?.let { msg = msg.with("media_content_id", it) }
        value = runCatching { c.call(msg)["children"].list }
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        if (players.isNotEmpty()) ChoiceRow(stringResource(R.string.d_media_players), "mdi:cast", player ?: players.first(), players, { conn?.name(it) ?: it }) { player = it }
        Text(trail.joinToString(" › ") { it.second }, style = MaterialTheme.typography.titleSmall, color = CtrlColors.Text, modifier = Modifier.padding(vertical = 10.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
        val r = result
        LazyVerticalGrid(GridCells.Adaptive(150.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
            if (trail.size > 1) item { MediaItem("mdi:arrow-left", stringResource(R.string.back), null) { trail.removeAt(trail.lastIndex) } }
            if (r != null && r.isFailure) item { Text(errorText(r.exceptionOrNull()!!), style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted) }
            if (r != null && r.isSuccess && r.getOrThrow().isEmpty()) item { Text(stringResource(R.string.nothing_here), style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted) }
            items(r?.getOrNull().orEmpty()) { it ->
                val expandable = it["can_expand"].bool == true
                val title = it["title"].str.orEmpty()
                MediaItem(if (expandable) "mdi:folder" else "mdi:play", title, it["thumbnail"].str) {
                    if (expandable) trail += it["media_content_id"].str to title
                    else {
                        val p = player ?: players.firstOrNull()
                        val e = p?.let { conn?.entity(it) }
                        if (e == null) toast(context, Tr.t(R.string.choose_player_first))
                        else {
                            act(context, e, "media_player", "play_media", jo("media_content_id" to it["media_content_id"].str, "media_content_type" to it["media_content_type"].str))
                            toast(context, Tr.t(R.string.st_playing))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MediaItem(icon: String, title: String, thumb: String?, onClick: () -> Unit) {
    val pic = rememberPicture(thumb)
    CardBox(Modifier.clickable(onClick = onClick), padding = 0) {
        Box(Modifier.fillMaxWidth().aspectRatio(1.4f).background(CtrlColors.Raised), contentAlignment = Alignment.Center) {
            if (pic != null) Image(pic.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) else MdiIcon(icon, size = 36.dp, tint = CtrlColors.Muted)
        }
        Text(title, style = MaterialTheme.typography.bodySmall, color = CtrlColors.Text, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(10.dp))
    }
}

/** To-do lists: every todo entity as a list. */
@Composable
fun TodoPanel() {
    val ents = LocalEntities.current.value
    val lists = ents.keys.filter { it.startsWith("todo.") }.sorted()
    if (lists.isEmpty()) {
        MessageView(MdiVector("mdi:clipboard-list"), stringResource(R.string.no_todo_lists), stringResource(R.string.no_todo_lists_body))
        return
    }
    LazyColumn(contentPadding = PaddingValues(12.dp)) {
        items(lists) { id -> Box(Modifier.padding(vertical = 6.dp)) { TodoCard(jo("type" to "todo-list", "entity" to id)) } }
        item { Spacer(Modifier.size(24.dp).bottomClearance()) }
    }
}

/** Calendar: the coming week of every calendar. */
@Composable
fun CalendarPanel() {
    val ents = LocalEntities.current.value
    val cals = ents.keys.filter { it.startsWith("calendar.") }.sorted()
    if (cals.isEmpty()) {
        MessageView(MdiVector("mdi:calendar"), stringResource(R.string.no_calendars), stringResource(R.string.no_calendars_body))
        return
    }
    LazyColumn(contentPadding = PaddingValues(12.dp)) {
        item { CalendarCard(jo("type" to "calendar", "entities" to cals)) }
        item { Spacer(Modifier.size(24.dp).bottomClearance()) }
    }
}

/** Map: people and places as a list (HomeCtrl draws no map); the map itself opens in the browser. */
@Composable
fun MapPanel() {
    val context = LocalContext.current
    val conn = LocalConn.current
    val ents = LocalEntities.current.value
    val ids = ents.keys.filter { it.startsWith("person.") || it.startsWith("device_tracker.") || it.startsWith("zone.") }.sortedBy { it.substringBefore('.') + (conn?.name(it) ?: it) }
    LazyColumn(contentPadding = PaddingValues(12.dp)) {
        item { Text(stringResource(R.string.no_maps), style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted, modifier = Modifier.padding(8.dp)) }
        item { Pill(stringResource(R.string.open_in_browser), "mdi:open-in-new", modifier = Modifier.padding(8.dp)) { com.vknxworks.homectrl.ui.openLink(context, "/map") } }
        items(ids) { id ->
            val e = ents[id] ?: return@items
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { UiState.detail.value = id }.padding(horizontal = 8.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                MdiIcon(Look.entityIcon(conn, e), size = 24.dp, tint = entityColour(e))
                Spacer(Modifier.width(14.dp))
                Text(conn?.name(id) ?: id, style = MaterialTheme.typography.bodyLarge, color = CtrlColors.Text, modifier = Modifier.weight(1f))
                Text(if (e.domain == "zone") "" else Model.stateText(e), style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted)
            }
        }
        item { Spacer(Modifier.size(24.dp).bottomClearance()) }
    }
}
