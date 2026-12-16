package com.vknxworks.homectrl.ui.dash

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vknxworks.homectrl.R
import com.vknxworks.homectrl.container
import com.vknxworks.homectrl.data.bool
import com.vknxworks.homectrl.data.get
import com.vknxworks.homectrl.data.ha.Cond
import com.vknxworks.homectrl.data.ha.Entity
import com.vknxworks.homectrl.data.ha.Fmt
import com.vknxworks.homectrl.data.ha.Grid
import com.vknxworks.homectrl.data.ha.HomeStrategy
import com.vknxworks.homectrl.data.ha.Look
import com.vknxworks.homectrl.data.ha.Model
import com.vknxworks.homectrl.data.ha.Rest
import com.vknxworks.homectrl.data.ha.Tr
import com.vknxworks.homectrl.data.isNull
import com.vknxworks.homectrl.data.jo
import com.vknxworks.homectrl.data.list
import com.vknxworks.homectrl.data.long
import com.vknxworks.homectrl.data.num
import com.vknxworks.homectrl.data.obj
import com.vknxworks.homectrl.data.str
import com.vknxworks.homectrl.data.strings
import com.vknxworks.homectrl.data.text
import com.vknxworks.homectrl.ui.LocalConn
import com.vknxworks.homectrl.ui.LocalEntities
import com.vknxworks.homectrl.ui.UiState
import com.vknxworks.homectrl.ui.act
import com.vknxworks.homectrl.ui.call
import com.vknxworks.homectrl.ui.components.CtrlSwitch
import com.vknxworks.homectrl.ui.components.CtrlTextField
import com.vknxworks.homectrl.ui.components.HistoryChart
import com.vknxworks.homectrl.ui.components.LineChart
import com.vknxworks.homectrl.ui.entity.AlarmPad
import com.vknxworks.homectrl.ui.entity.MediaControls
import com.vknxworks.homectrl.ui.entity.Pill
import com.vknxworks.homectrl.ui.entity.RoundButton
import com.vknxworks.homectrl.ui.entity.ThermostatDial
import com.vknxworks.homectrl.ui.entity.ValueSlider
import com.vknxworks.homectrl.ui.entity.WeatherDetails
import com.vknxworks.homectrl.ui.entityColour
import com.vknxworks.homectrl.ui.haColour
import com.vknxworks.homectrl.ui.icons.MdiIcon
import com.vknxworks.homectrl.ui.openLink
import com.vknxworks.homectrl.ui.quick
import com.vknxworks.homectrl.ui.rememberEntity
import com.vknxworks.homectrl.ui.rememberPicture
import com.vknxworks.homectrl.ui.theme.CtrlColors
import com.vknxworks.homectrl.ui.theme.CtrlType
import com.vknxworks.homectrl.ui.theme.glass
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.math.roundToInt

val CardShape = RoundedCornerShape(18.dp)

/** A card's surface. */
@Composable
fun CardBox(modifier: Modifier = Modifier, padding: Int = 16, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().clip(CardShape).glass(CardShape).padding(padding.dp), content = content)
}

/** Whether [conds] hold, recomposed whenever a state changes. */
@Composable
fun visible(conds: JsonElement): Boolean {
    if (conds !is JsonArray) return true
    val ents = LocalEntities.current.value
    val conn = LocalConn.current
    val width = LocalConfiguration.current.screenWidthDp
    @Suppress("UNUSED_EXPRESSION") ents
    return Cond.all(conn, conds, width)
}

private fun nameOf(cfg: JsonElement, id: String, conn: com.vknxworks.homectrl.data.ha.Conn?): String {
    val n = cfg["name"]
    n.str?.let { return it }
    if (n.obj != null && n["type"].str == "entity") {
        // The entity's own name, without its device's.
        val reg = conn?.meta?.value?.registry?.get(id)?.name
        if (!reg.isNullOrEmpty()) return reg
        val full = conn?.name(id) ?: id
        val dev = conn?.deviceOf(id)?.second.orEmpty()
        return if (dev.isNotEmpty() && full.startsWith(dev) && full.length > dev.length) full.substring(dev.length).trim() else full
    }
    return conn?.name(id) ?: id.substringAfter('.').replace('_', ' ')
}

/** What a tile or row shows under the name (`state_content`). */
fun stateContent(e: Entity, cfg: JsonElement, tempUnit: String): String {
    val items = when (val sc = cfg["state_content"]) {
        is JsonPrimitive if sc.isString -> listOf(sc.content)
        is JsonArray -> sc.mapNotNull { it.str }
        else -> return Model.stateOnly(e)
    }
    return items.mapNotNull { k ->
        when (k) {
            "state" -> Model.stateOnly(e)
            "temperature", "current_temperature", "target_temperature", "dew_point", "apparent_temperature" -> e.attrNum(k)?.let { "${Model.trimNum(it)} ${e.attrStr("temperature_unit") ?: tempUnit}" }
            "humidity", "current_humidity", "current_position", "current_tilt_position", "percentage" -> e.attrNum(k)?.let { Model.percent(Model.trimNum(it)) }
            "last_changed", "last-changed" -> Fmt.relative(e.lastChanged)
            "last_updated", "last-updated" -> Fmt.relative(e.lastUpdated)
            else -> when (val v = e.attr(k)) {
                is JsonNull -> null
                is JsonPrimitive -> v.num?.let { Model.trimNum(it) } ?: v.content
                else -> v.toString()
            }
        }
    }.joinToString(" · ")
}

/** A row's or entity card's state: an attribute with prefix and suffix, or the state with an optional unit. */
fun stateOf(e: Entity, cfg: JsonElement): String {
    cfg["attribute"].str?.let { a ->
        val v = e.attr(a)
        val s = when {
            v is JsonNull -> Tr.t(R.string.st_unknown)
            v.num != null -> Model.trimNum(v.num!!)
            v is JsonPrimitive -> v.content
            else -> v.toString()
        }
        return (cfg["prefix"].str.orEmpty()) + s + (cfg["suffix"].str.orEmpty())
    }
    val unit = cfg["unit"].str
    val v = e.state.toDoubleOrNull()
    if (unit != null && v != null) return "${Model.trimNum(v)} $unit"
    return Model.stateText(e)
}

@Composable
fun iconOf(e: Entity?, cfg: JsonElement): String {
    val conn = LocalConn.current
    if (e == null) return Look.mdi(cfg["icon"].str) ?: "mdi:help-circle-outline"
    return Look.entityIcon(conn, e, cfg["icon"].str)
}

/** A card by its type. */
@Composable
fun HaCard(cfg: JsonElement, modifier: Modifier = Modifier, fill: Boolean = false) {
    if (!visible(cfg["visibility"])) return
    val m = if (fill) modifier.fillMaxHeight() else modifier
    when (cfg["type"].str.orEmpty()) {
        "tile" -> TileCard(cfg, m)
        "entities" -> EntitiesCard(cfg, m)
        "button" -> ButtonCard(cfg, m)
        "glance" -> GlanceCard(cfg, m)
        "heading" -> HeadingCard(cfg, m)
        "entity", "statistic" -> EntityCard(cfg, m, sensor = false)
        "sensor" -> EntityCard(cfg, m, sensor = true)
        "gauge" -> GaugeCard(cfg, m)
        "history-graph" -> HistoryGraphCard(cfg, m)
        "statistics-graph" -> StatisticsGraphCard(cfg, m)
        "thermostat", "humidifier" -> ThermostatCard(cfg, m)
        "light" -> LightCard(cfg, m)
        "media-control" -> MediaCard(cfg, m)
        "weather-forecast" -> WeatherCard(cfg, m)
        "alarm-panel" -> AlarmCard(cfg, m)
        "area" -> AreaCard(cfg, m)
        "picture" -> PictureCard(cfg, m)
        "picture-entity" -> PictureEntityCard(cfg, m)
        "picture-glance" -> PictureGlanceCard(cfg, m)
        "markdown" -> MarkdownCard(cfg, m)
        "map" -> MapCard(cfg, m)
        "logbook" -> LogbookCard(cfg, m)
        "todo-list" -> TodoCard(cfg, m)
        "shopping-list" -> TodoCard(jo("type" to "todo-list", "entity" to (cfg["entity"].str ?: "todo.shopping_list"), "title" to cfg["title"]), m)
        "calendar" -> CalendarCard(cfg, m)
        "grid" -> GridCard(cfg, m)
        "vertical-stack" -> StackCard(cfg, m, horizontal = false)
        "horizontal-stack" -> StackCard(cfg, m, horizontal = true)
        "conditional" -> if (visible(cfg["conditions"])) HaCard(cfg["card"], m)
        "entity-filter" -> EntityFilterCard(cfg, m)
        "iframe", "webpage" -> WebCard(cfg, m)
        "home-summary", "repairs", "updates" -> SummaryCard(cfg, m)
        "empty-state" -> EmptyStateCard(cfg, m)
        else -> if (com.vknxworks.homectrl.data.ha.Custom.known(cfg)) CustomCard(cfg, m) else UnknownCard(cfg, m)
    }
}

// ---------------------------------------------------------------- tile

@Composable
fun TileCard(cfg: JsonElement, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val conn = LocalConn.current
    val id = Grid.ent(cfg) ?: return
    val e = rememberEntity(id)
    val vertical = cfg["vertical"].bool == true
    val colour = entityColour(e, cfg["color"].str)
    val icon = cfg["icon"].str?.let { Look.mdi(it) } ?: iconOf(e, cfg)
    val name = nameOf(cfg, id, conn)
    val state = if (e == null) stringResource(R.string.not_found) else if (cfg["hide_state"].bool == true) null else stateContent(e, cfg, conn?.temperatureUnit ?: "°C")
    val iconTap = Actions.configured(cfg, "icon_tap_action", if (e != null && Model.hasQuickAction(e)) Default.TOGGLE else Default.MORE_INFO, id)
    val nav = LocalDashNav.current
    CardBox(modifier.haTap(cfg, id, Default.MORE_INFO), padding = 8) {
        val iconBox = @Composable {
            Box(
                Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(colour.copy(alpha = if (e != null && Model.isOn(e)) 0.18f else 0.08f))
                    .clickable { if (e != null && Actions.kind(iconTap) == "toggle") quick(context, e) else Actions.run(context, nav, iconTap, id) },
                contentAlignment = Alignment.Center,
            ) { MdiIcon(icon, size = 22.dp, tint = colour) }
        }
        if (vertical) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                iconBox()
                Text(name, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium), color = CtrlColors.Text, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                if (state != null) Text(state, style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().heightIn(min = 36.dp)) {
                iconBox()
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(name, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium), color = CtrlColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (state != null) Text(state, style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (cfg["features_position"].str == "inline") cfg["features"].list.firstOrNull()?.let { f -> if (e != null) Box(Modifier.width(140.dp)) { Feature(e, f) } }
            }
        }
        if (e != null && cfg["features_position"].str != "inline") {
            for (f in cfg["features"].list) {
                Spacer(Modifier.size(8.dp))
                Feature(e, f)
            }
        }
    }
}

/** A tile's feature (light brightness, cover buttons, target temperature, modes, fan speed, toggle, volume…). */
@Composable
fun Feature(e: Entity, f: JsonElement) {
    val context = LocalContext.current
    when (f["type"].str) {
        "light-brightness" -> ValueSlider(null, if (e.state == "on") ((e.attrNum("brightness") ?: 0.0) / 2.55).toFloat() else 0f, 0f..100f, 1f, { Model.percent(it.roundToInt().toString()) }) {
            if (it < 1f) act(context, e, "light", "turn_off") else act(context, e, "light", "turn_on", jo("brightness_pct" to it.roundToInt()))
        }
        "cover-open-close" -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Pill("", "mdi:arrow-up", modifier = Modifier.weight(1f)) { act(context, e, "cover", "open_cover") }
            if (e.supported and 8L != 0L) Pill("", "mdi:stop", modifier = Modifier.weight(1f)) { act(context, e, "cover", "stop_cover") }
            Pill("", "mdi:arrow-down", modifier = Modifier.weight(1f)) { act(context, e, "cover", "close_cover") }
        }
        "cover-position" -> ValueSlider(null, (e.attrNum("current_position") ?: 0.0).toFloat(), 0f..100f, 1f, { Model.percent(it.roundToInt().toString()) }) {
            act(context, e, "cover", "set_cover_position", jo("position" to it.roundToInt()))
        }
        "cover-tilt-position" -> ValueSlider(null, (e.attrNum("current_tilt_position") ?: 0.0).toFloat(), 0f..100f, 1f, { Model.percent(it.roundToInt().toString()) }) {
            act(context, e, "cover", "set_cover_tilt_position", jo("tilt_position" to it.roundToInt()))
        }
        "target-temperature" -> {
            val t = e.attrNum("temperature")
            val step = e.attrNum("target_temp_step") ?: 0.5
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                RoundButton("mdi:minus", stringResource(R.string.decrease), size = 40.dp, enabled = t != null) { act(context, e, e.domain, "set_temperature", jo("temperature" to (t!! - step))) }
                Text(t?.let { Model.trimNum(it) + "°" } ?: "–", style = MaterialTheme.typography.titleMedium, color = CtrlColors.Text, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                RoundButton("mdi:plus", stringResource(R.string.increase), size = 40.dp, enabled = t != null) { act(context, e, e.domain, "set_temperature", jo("temperature" to (t!! + step))) }
            }
        }
        "climate-hvac-modes" -> FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (m in f["hvac_modes"].strings.ifEmpty { e.attr("hvac_modes").strings }) Pill(Model.hvacText(m), active = e.state == m) { act(context, e, "climate", "set_hvac_mode", jo("hvac_mode" to m)) }
        }
        "climate-preset-modes" -> FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (m in f["preset_modes"].strings.ifEmpty { e.attr("preset_modes").strings }) Pill(Model.capitalise(m), active = e.attrStr("preset_mode") == m) { act(context, e, "climate", "set_preset_mode", jo("preset_mode" to m)) }
        }
        "fan-speed" -> ValueSlider(null, if (e.state == "on") (e.attrNum("percentage") ?: 0.0).toFloat() else 0f, 0f..100f, (e.attrNum("percentage_step") ?: 1.0).toFloat(), { Model.percent(it.roundToInt().toString()) }) {
            if (it < 1f) act(context, e, "fan", "turn_off") else act(context, e, "fan", "set_percentage", jo("percentage" to it.roundToInt()))
        }
        "toggle" -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { CtrlSwitch(Model.isOn(e), { act(context, e, "homeassistant", if (it) "turn_on" else "turn_off") }) }
        "media-player-volume-slider" -> ValueSlider(null, ((e.attrNum("volume_level") ?: 0.0) * 100).toFloat(), 0f..100f, 1f, { Model.percent(it.roundToInt().toString()) }) {
            act(context, e, "media_player", "volume_set", jo("volume_level" to it / 100f))
        }
        "alarm-modes" -> AlarmPad(e, f["modes"].strings.takeIf { it.isNotEmpty() })
        "lock-commands" -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Pill(stringResource(R.string.lock), "mdi:lock", active = e.state == "locked", modifier = Modifier.weight(1f)) { act(context, e, "lock", "lock") }
            Pill(stringResource(R.string.unlock), "mdi:lock-open-variant", active = e.state == "unlocked", modifier = Modifier.weight(1f)) { act(context, e, "lock", "unlock") }
        }
        "numeric-input" -> ValueSlider(null, e.state.toFloatOrNull() ?: 0f, (e.attrNum("min") ?: 0.0).toFloat()..(e.attrNum("max") ?: 100.0).toFloat(), (e.attrNum("step") ?: 1.0).toFloat(), { Model.trimNum(it.toDouble()) }) {
            act(context, e, e.domain, "set_value", jo("value" to it))
        }
        "select-options" -> FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (o in e.attr("options").strings) Pill(o, active = e.state == o) { act(context, e, e.domain, "select_option", jo("option" to o)) }
        }
        "vacuum-commands", "lawn-mower-commands" -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val v = e.domain == "vacuum"
            RoundButton("mdi:play", stringResource(R.string.start), size = 40.dp) { act(context, e, e.domain, if (v) "start" else "start_mowing") }
            RoundButton("mdi:pause", stringResource(R.string.pause), size = 40.dp) { act(context, e, e.domain, "pause") }
            RoundButton("mdi:home-import-outline", stringResource(R.string.dock), size = 40.dp) { act(context, e, e.domain, if (v) "return_to_base" else "dock") }
        }
        else -> {}
    }
}

// ---------------------------------------------------------------- entities

@Composable
fun EntitiesCard(cfg: JsonElement, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val conn = LocalConn.current
    val ents = LocalEntities.current.value
    CardBox(modifier, padding = 14) {
        val title = cfg["title"].str
        val ids = cfg["entities"].list.mapNotNull { Grid.ent(it) }.filter { Actions.canToggle(it) && it.substringBefore('.') !in setOf("scene", "script", "button", "input_button") }
        if (title != null || cfg["icon"].str != null) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 8.dp)) {
                cfg["icon"].str?.let { MdiIcon(Look.mdi(it), size = 22.dp, tint = CtrlColors.Muted); Spacer(Modifier.width(8.dp)) }
                Text(title.orEmpty(), style = MaterialTheme.typography.titleMedium, color = CtrlColors.Text, modifier = Modifier.weight(1f))
                if (cfg["show_header_toggle"].bool != false && ids.size > 1) {
                    val allOn = ids.all { id -> ents[id]?.let { Model.isOn(it) } == true }
                    CtrlSwitch(allOn, { on -> ids.forEach { id -> conn?.entity(id)?.let { e -> act(context, e, "homeassistant", if (on) "turn_on" else "turn_off") } } })
                }
            }
        }
        if (cfg["entities"].list.isEmpty()) Text(stringResource(R.string.no_entities_card), style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted)
        for (row in cfg["entities"].list) EntityRow(row, cfg)
        cfg["footer"].takeUnless { it.isNull }?.let { f ->
            if (f["type"].str == "buttons") Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { for (b in f["entities"].list) ButtonsRowItem(b) }
        }
    }
}

@Composable
private fun ButtonsRowItem(b: JsonElement) {
    val id = Grid.ent(b)
    val e = rememberEntity(id)
    Column(Modifier.clip(RoundedCornerShape(12.dp)).haTap(b.let { if (it is JsonPrimitive) jo() else it }, id, Default.TOGGLE_OR_INFO).padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        MdiIcon(iconOf(e, b), size = 24.dp, tint = entityColour(e))
        b["name"].str?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = CtrlColors.Text) }
    }
}

/** One row of an entities card. */
@Composable
fun EntityRow(entry: JsonElement, card: JsonElement) {
    val context = LocalContext.current
    val conn = LocalConn.current
    val nav = LocalDashNav.current
    val cfg = if (entry is JsonPrimitive) jo("entity" to entry.content) else entry
    if (!visible(cfg["visibility"])) return
    when (cfg["type"].str) {
        "section" -> {
            Spacer(Modifier.size(8.dp))
            cfg["label"].str?.let { Text(it, style = MaterialTheme.typography.titleSmall, color = CtrlColors.Text, modifier = Modifier.padding(vertical = 6.dp)) }
            return
        }
        "divider" -> {
            Box(Modifier.fillMaxWidth().padding(vertical = 6.dp).height(1.dp).background(CtrlColors.Divider))
            return
        }
        "weblink" -> {
            Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).clickable { cfg["url"].str?.let { openLink(context, it) } }, verticalAlignment = Alignment.CenterVertically) {
                MdiIcon(Look.mdi(cfg["icon"].str) ?: "mdi:link", size = 22.dp, tint = CtrlColors.Muted)
                Spacer(Modifier.width(14.dp))
                Text(cfg["name"].str ?: cfg["url"].str.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = CtrlColors.Text)
            }
            return
        }
        "text" -> {
            Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
                MdiIcon(Look.mdi(cfg["icon"].str) ?: "mdi:text-box-outline", size = 22.dp, tint = CtrlColors.Muted)
                Spacer(Modifier.width(14.dp))
                Text(cfg["name"].str.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = CtrlColors.Text, modifier = Modifier.weight(1f))
                Text(cfg["text"].str.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = CtrlColors.Muted)
            }
            return
        }
        "buttons" -> {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { for (b in cfg["entities"].list) ButtonsRowItem(b) }
            return
        }
        "button" -> {
            Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
                val id = Grid.ent(cfg)
                val e = rememberEntity(id)
                MdiIcon(iconOf(e, cfg), size = 22.dp, tint = entityColour(e))
                Spacer(Modifier.width(14.dp))
                Text(cfg["name"].str ?: id?.let { conn?.name(it) }.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = CtrlColors.Text, modifier = Modifier.weight(1f))
                TextButton(onClick = { Actions.run(context, nav, Actions.configured(cfg, "tap_action", Default.TOGGLE_OR_INFO, id), id) }) {
                    Text(cfg["action_name"].str ?: stringResource(R.string.run), color = CtrlColors.AccentText)
                }
            }
            return
        }
        "conditional" -> {
            if (visible(cfg["conditions"])) EntityRow(cfg["row"], card)
            return
        }
        "cast" -> {
            Text(stringResource(R.string.cant_cast), style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted)
            return
        }
    }
    val id = Grid.ent(cfg) ?: return
    val e = rememberEntity(id)
    val name = nameOf(cfg, id, conn)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(10.dp)).haTap(cfg, id, Default.MORE_INFO),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (cfg["show_icon"].bool != false && card["show_icon"].bool != false) {
            MdiIcon(iconOf(e, cfg), size = 24.dp, tint = entityColour(e, cfg["color"].str ?: card["state_color"].bool?.let { if (it) "state" else null }))
            Spacer(Modifier.width(14.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.bodyMedium, color = CtrlColors.Text, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val secondary = cfg["secondary_info"].str
            if (e != null && secondary != null) {
                val s = when (secondary) {
                    "last-changed" -> Fmt.relative(e.lastChanged)
                    "last-updated" -> Fmt.relative(e.lastUpdated)
                    "entity-id" -> e.id
                    "brightness" -> e.attrNum("brightness")?.let { Model.percent((it / 2.55).roundToInt().toString()) }
                    "position" -> e.attrNum("current_position")?.let { Model.percent(it.roundToInt().toString()) }
                    else -> null
                }
                if (s != null) Text(s, style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted)
            }
        }
        if (e == null) {
            Text(stringResource(R.string.not_found), style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted)
        } else if (cfg["type"].str != "attribute" && Actions.canToggle(id) && e.domain in setOf("light", "switch", "fan", "input_boolean", "automation", "siren", "humidifier") && !e.unavailable) {
            CtrlSwitch(e.state == "on", { act(context, e, e.domain, if (it) "turn_on" else "turn_off") })
        } else if (e.domain in setOf("scene", "script", "button", "input_button") && cfg["type"].str != "attribute") {
            TextButton(onClick = { quick(context, e) }) { Text(stringResource(if (e.domain == "scene") R.string.activate else if (e.domain == "script") R.string.run else R.string.press), color = CtrlColors.AccentText) }
        } else if (e.domain == "lock") {
            TextButton(onClick = { quick(context, e) }) { Text(stringResource(if (e.state == "locked") R.string.unlock else R.string.lock), color = CtrlColors.AccentText) }
        } else {
            Text(stateOf(e, cfg), style = MaterialTheme.typography.bodyMedium, color = CtrlColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.End, modifier = Modifier.padding(start = 8.dp))
        }
    }
}

@Composable
fun EntityFilterCard(cfg: JsonElement, modifier: Modifier = Modifier) {
    val ents = LocalEntities.current.value
    val filters = cfg["state_filter"].list
    val shown = cfg["entities"].list.filter { row ->
        val id = Grid.ent(row) ?: return@filter false
        val e = ents[id] ?: return@filter false
        val own = row["state_filter"].list.ifEmpty { filters }
        own.isEmpty() || own.any { f -> f.text == e.state || (f.obj != null && f["value"].text == e.state) }
    }
    if (shown.isEmpty() && cfg["show_empty"].bool != true) return
    val card = cfg["card"].obj ?: jo("type" to "entities")
    HaCard(JsonObject(card + ("entities" to JsonArray(shown))), modifier)
}

// ---------------------------------------------------------------- button, glance, heading, entity

@Composable
fun ButtonCard(cfg: JsonElement, modifier: Modifier = Modifier) {
    val conn = LocalConn.current
    val id = Grid.ent(cfg)
    val e = rememberEntity(id)
    CardBox(modifier.haTap(cfg, id, if (id != null) Default.TOGGLE_OR_INFO else Default.NONE), padding = 12) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            if (cfg["show_icon"].bool != false) MdiIcon(cfg["icon"].str?.let { Look.mdi(it) } ?: iconOf(e, cfg), size = 40.dp, tint = if (cfg["state_color"].bool == false || e == null) CtrlColors.Text else entityColour(e, cfg["color"].str))
            if (cfg["show_name"].bool != false) Text(cfg["name"].str ?: id?.let { conn?.name(it) }.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = CtrlColors.Text, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (cfg["show_state"].bool == true && e != null) Text(Model.stateText(e), style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted)
        }
    }
}

@Composable
fun GlanceCard(cfg: JsonElement, modifier: Modifier = Modifier) {
    val conn = LocalConn.current
    CardBox(modifier, padding = 12) {
        cfg["title"].str?.let { Text(it, style = MaterialTheme.typography.titleMedium, color = CtrlColors.Text, modifier = Modifier.padding(bottom = 8.dp)) }
        val cols = (cfg["columns"].long ?: 5L).toInt().coerceIn(1, 8)
        cfg["entities"].list.chunked(cols).forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                for (item in row) {
                    val c = if (item is JsonPrimitive) jo("entity" to item.content) else item
                    val id = Grid.ent(c)
                    val e = rememberEntity(id)
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).haTap(c, id, Default.MORE_INFO).padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        if (cfg["show_name"].bool != false) Text(c["name"].str ?: id?.let { conn?.name(it) }.orEmpty(), style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (cfg["show_icon"].bool != false) MdiIcon(iconOf(e, c), size = 26.dp, tint = entityColour(e, cfg["state_color"].bool?.let { if (it) "state" else null }))
                        if (cfg["show_state"].bool != false && c["show_state"].bool != false) Text(e?.let { stateOf(it, c) } ?: "–", style = MaterialTheme.typography.bodySmall, color = CtrlColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
fun HeadingCard(cfg: JsonElement, modifier: Modifier = Modifier) {
    val subtitle = cfg["heading_style"].str == "subtitle"
    Row(
        modifier.fillMaxWidth().padding(top = if (subtitle) 2.dp else 8.dp, bottom = 2.dp).heightIn(min = 32.dp).clip(RoundedCornerShape(10.dp)).haTap(cfg, null, Default.NONE, Default.NONE),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        cfg["icon"].str?.let {
            MdiIcon(Look.mdi(it), size = if (subtitle) 18.dp else 22.dp, tint = CtrlColors.Muted)
            Spacer(Modifier.width(8.dp))
        }
        Text(
            cfg["heading"].str.orEmpty(),
            style = if (subtitle) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = if (subtitle) CtrlColors.Muted else CtrlColors.Text,
            modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        if (Actions.kind(Actions.configured(cfg, "tap_action", Default.NONE, null)) == "navigate") MdiIcon("mdi:chevron-right", size = 18.dp, tint = CtrlColors.Muted)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { for (b in cfg["badges"].list) Badge(b, small = true) }
    }
}

/** A badge: an entity's icon and state in a pill (or a heading's button). */
@Composable
fun Badge(b0: JsonElement, small: Boolean = false) {
    val b = if (b0 is JsonPrimitive) jo("type" to "entity", "entity" to b0.content, "show_name" to true) else b0
    if (!visible(b["visibility"])) return
    val conn = LocalConn.current
    if (b["type"].str == "button") {
        val c = haColour(Look.named(b["color"].str)) ?: CtrlColors.Text
        Row(Modifier.clip(RoundedCornerShape(16.dp)).background(c.copy(alpha = 0.14f)).haTap(b, null, Default.NONE, Default.NONE).padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            b["icon"].str?.let { MdiIcon(Look.mdi(it), size = 16.dp, tint = c) }
            b["text"].str?.let { Spacer(Modifier.width(4.dp)); Text(it, style = MaterialTheme.typography.labelMedium, color = c) }
        }
        return
    }
    val id = Grid.ent(b) ?: return
    val e = rememberEntity(id)
    val fixed = b["color"].str?.takeIf { it.isNotEmpty() && it != "state" }?.let { haColour(Look.named(it)) }
    Row(
        Modifier.clip(RoundedCornerShape(20.dp)).then(if (small) Modifier else Modifier.glass(RoundedCornerShape(20.dp))).haTap(b, id, Default.MORE_INFO, Default.MORE_INFO).padding(horizontal = 12.dp, vertical = if (small) 4.dp else 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (b["show_icon"].bool != false) {
            MdiIcon(iconOf(e, b), size = 18.dp, tint = fixed ?: entityColour(e))
            Spacer(Modifier.width(6.dp))
        }
        Column {
            val showName = b["show_name"].bool == true
            val showState = b["show_state"].bool != false
            if (showName && showState) Text(nameOf(b, id, conn), style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(if (showState && e != null) stateContent(e, b, conn?.temperatureUnit ?: "°C") else nameOf(b, id, conn), style = MaterialTheme.typography.labelMedium, color = CtrlColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun Badges(list: JsonElement) {
    val ents = LocalEntities.current.value
    FlowRow(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (b in list.list) {
            if (b["type"].str == "entity-filter") {
                val filt = b["state_filter"].list
                for (x in b["entities"].list) {
                    val id = Grid.ent(x) ?: continue
                    val e = ents[id] ?: continue
                    if (filt.isEmpty() || filt.any { it.text == e.state }) Badge(jo("type" to "entity", "entity" to id))
                }
            } else Badge(b)
        }
    }
}

@Composable
fun EntityCard(cfg: JsonElement, modifier: Modifier = Modifier, sensor: Boolean) {
    val conn = LocalConn.current
    val id = Grid.ent(cfg) ?: return
    val e = rememberEntity(id)
    CardBox(modifier.haTap(cfg, id, Default.MORE_INFO), padding = 14) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(nameOf(cfg, id, conn), style = MaterialTheme.typography.bodyMedium, color = CtrlColors.Muted, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            MdiIcon(iconOf(e, cfg), size = 22.dp, tint = entityColour(e, cfg["color"].str))
        }
        Spacer(Modifier.size(6.dp))
        Text(e?.let { stateOf(it, cfg) } ?: stringResource(R.string.not_found), style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold), color = CtrlColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (sensor && e != null && cfg["graph"].str != "none") {
            Spacer(Modifier.size(6.dp))
            HistoryChart(e, (cfg["hours_to_show"].num ?: 24.0), Modifier.fillMaxWidth(), height = 56.dp)
        }
    }
}

// ---------------------------------------------------------------- gauge and graphs

fun gaugeColour(v: Double, severity: JsonElement, segments: JsonElement): String? {
    val seg = segments.list.mapNotNull { s -> s["from"].num?.let { it to (s["color"].str ?: "") } }.sortedBy { it.first }
    if (seg.isNotEmpty()) return seg.lastOrNull { v >= it.first }?.second?.let { Look.named(it) }
    val sev = severity.obj ?: return null
    val steps = listOf("green", "yellow", "red").mapNotNull { k -> sev[k].num?.let { it to k } }.sortedBy { it.first }
    return steps.lastOrNull { v >= it.first }?.second
}

@Composable
fun GaugeCard(cfg: JsonElement, modifier: Modifier = Modifier) {
    val conn = LocalConn.current
    val id = Grid.ent(cfg) ?: return
    val e = rememberEntity(id)
    val min = cfg["min"].num ?: 0.0
    val max = cfg["max"].num ?: 100.0
    val v = e?.let { cfg["attribute"].str?.let { a -> it.attrNum(a) } ?: it.state.toDoubleOrNull() }
    val colour = v?.let { haColour(gaugeColour(it, cfg["severity"], cfg["segments"])) } ?: CtrlColors.AccentText
    val track = CtrlColors.Raised
    CardBox(modifier.haTap(cfg, id, Default.MORE_INFO), padding = 14) {
        Box(Modifier.fillMaxWidth().aspectRatio(2f), contentAlignment = Alignment.BottomCenter) {
            Canvas(Modifier.fillMaxSize()) {
                val stroke = size.height * 0.16f
                val r = minOf(size.width / 2, size.height) - stroke
                val tl = Offset(size.width / 2 - r, size.height - r - stroke / 2)
                drawArc(track, 180f, 180f, false, tl, Size(r * 2, r * 2), style = Stroke(stroke, cap = StrokeCap.Butt))
                val f = (((v ?: min) - min) / (max - min)).toFloat().coerceIn(0f, 1f)
                drawArc(colour, 180f, 180f * f, false, tl, Size(r * 2, r * 2), style = Stroke(stroke, cap = StrokeCap.Butt))
            }
            Text(v?.let { Model.trimNum(it) + " " + (cfg["unit"].str ?: e.attrStr("unit_of_measurement").orEmpty()) } ?: "–", style = MaterialTheme.typography.titleLarge, color = CtrlColors.Text)
        }
        Text(nameOf(cfg, id, conn), style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
fun HistoryGraphCard(cfg: JsonElement, modifier: Modifier = Modifier) {
    val conn = LocalConn.current
    CardBox(modifier, padding = 14) {
        cfg["title"].str?.let { Text(it, style = MaterialTheme.typography.titleMedium, color = CtrlColors.Text) }
        for (x in cfg["entities"].list) {
            val id = Grid.ent(x) ?: continue
            val e = rememberEntity(id) ?: continue
            Text(x["name"].str ?: conn?.name(id) ?: id, style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted, modifier = Modifier.padding(top = 8.dp).clickable { UiState.detail.value = id })
            HistoryChart(e, cfg["hours_to_show"].num ?: 24.0, Modifier.fillMaxWidth(), height = 90.dp)
        }
    }
}

@Composable
fun StatisticsGraphCard(cfg: JsonElement, modifier: Modifier = Modifier) {
    val conn = LocalConn.current
    val days = cfg["days_to_show"].num ?: 30.0
    val period = cfg["period"].str ?: "day"
    val stat = cfg["stat_types"].strings.firstOrNull() ?: "mean"
    CardBox(modifier, padding = 14) {
        cfg["title"].str?.let { Text(it, style = MaterialTheme.typography.titleMedium, color = CtrlColors.Text) }
        for (x in cfg["entities"].list) {
            val id = Grid.ent(x) ?: continue
            val end = System.currentTimeMillis() / 1000.0
            val start = end - days * 86400
            val points by produceState<List<Pair<Double, Double>>?>(null, id, days, period) {
                val c = conn ?: return@produceState
                value = runCatching {
                    val r = c.call(jo("type" to "recorder/statistics_during_period", "start_time" to Rest.iso(start.toLong()), "statistic_ids" to listOf(id), "period" to period, "types" to listOf("mean", "min", "max", "sum", "state", "change")))
                    r[id].list.mapNotNull { p ->
                        val t = p["start"].num?.let { it / 1000.0 } ?: p["start"].str?.let { Rest.parseTime(it) } ?: return@mapNotNull null
                        val v = p[stat].num ?: p["mean"].num ?: p["state"].num ?: p["change"].num ?: return@mapNotNull null
                        t to v
                    }
                }.getOrDefault(emptyList())
            }
            Text(x["name"].str ?: conn?.name(id) ?: id, style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted, modifier = Modifier.padding(top = 8.dp))
            val p = points
            if (p == null) Box(Modifier.height(90.dp)) else if (p.isEmpty()) Text(stringResource(R.string.no_statistics), style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted)
            else LineChart(p, start, end, Modifier.fillMaxWidth(), 90.dp, unit = conn?.entity(id)?.attrStr("unit_of_measurement").orEmpty())
        }
    }
}

// ---------------------------------------------------------------- climate, light, media, weather, alarm

@Composable
fun ThermostatCard(cfg: JsonElement, modifier: Modifier = Modifier) {
    val conn = LocalConn.current
    val id = Grid.ent(cfg) ?: return
    val e = rememberEntity(id)
    CardBox(modifier, padding = 14) {
        Text(nameOf(cfg, id, conn), style = MaterialTheme.typography.titleMedium, color = CtrlColors.Text, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().clickable { UiState.detail.value = id })
        if (e == null) Text(stringResource(R.string.not_found), color = CtrlColors.Muted) else {
            ThermostatDial(e, Modifier.fillMaxWidth(), maxDial = 200.dp)
            for (f in cfg["features"].list) Feature(e, f)
        }
    }
}

@Composable
fun LightCard(cfg: JsonElement, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val conn = LocalConn.current
    val id = Grid.ent(cfg) ?: return
    val e = rememberEntity(id)
    CardBox(modifier, padding = 14) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(84.dp).clip(CircleShape).background(entityColour(e).copy(alpha = 0.15f)).haTap(cfg, id, Default.TOGGLE), contentAlignment = Alignment.Center) {
                MdiIcon(iconOf(e, cfg), size = 40.dp, tint = entityColour(e))
            }
            Text(nameOf(cfg, id, conn), style = MaterialTheme.typography.titleMedium, color = CtrlColors.Text)
            if (e != null) {
                Text(Model.stateText(e), style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted)
                if (Model.dimmable(e)) ValueSlider(null, if (e.state == "on") ((e.attrNum("brightness") ?: 0.0) / 2.55).toFloat() else 0f, 0f..100f, 1f, { Model.percent(it.roundToInt().toString()) }) {
                    if (it < 1f) act(context, e, "light", "turn_off") else act(context, e, "light", "turn_on", jo("brightness_pct" to it.roundToInt()))
                }
            }
        }
    }
}

@Composable
fun MediaCard(cfg: JsonElement, modifier: Modifier = Modifier) {
    val conn = LocalConn.current
    val id = Grid.ent(cfg) ?: return
    val e = rememberEntity(id)
    val art = rememberPicture(e?.attrStr("entity_picture"))
    CardBox(modifier, padding = 0) {
        Box(Modifier.fillMaxWidth()) {
            if (art != null) Image(art.asImageBitmap(), null, Modifier.matchParentSizeCompat(), contentScale = ContentScale.Crop, alpha = 0.25f)
            Column(Modifier.fillMaxWidth().padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { UiState.detail.value = id }) {
                    MdiIcon(iconOf(e, cfg), size = 22.dp, tint = entityColour(e))
                    Spacer(Modifier.width(10.dp))
                    Text(nameOf(cfg, id, conn), style = MaterialTheme.typography.titleSmall, color = CtrlColors.Text, modifier = Modifier.weight(1f))
                    e?.let { Text(Model.mediaState(it), style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted) }
                }
                Spacer(Modifier.size(8.dp))
                if (e != null && e.state != "off" && !e.unavailable) MediaControls(e, big = false)
            }
        }
    }
}

private fun Modifier.matchParentSizeCompat(): Modifier = this.then(Modifier.fillMaxWidth().height(180.dp))

@Composable
fun WeatherCard(cfg: JsonElement, modifier: Modifier = Modifier) {
    val conn = LocalConn.current
    val id = Grid.ent(cfg) ?: return
    val e = rememberEntity(id)
    CardBox(modifier.haTap(cfg, id, Default.MORE_INFO), padding = 14) {
        if (e == null) {
            Text(stringResource(R.string.not_found), color = CtrlColors.Muted)
            return@CardBox
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            MdiIcon("mdi:" + Look.weatherIcon(e.state), size = 48.dp, tint = CtrlColors.AccentText)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(Model.weatherText(e.state), style = MaterialTheme.typography.titleMedium, color = CtrlColors.Text)
                Text(cfg["name"].str ?: conn?.name(id).orEmpty(), style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted)
            }
            e.attrNum("temperature")?.let { Text(Model.trimNum(it) + (e.attrStr("temperature_unit") ?: "°"), style = MaterialTheme.typography.headlineSmall, color = CtrlColors.Text) }
        }
        if (cfg["show_forecast"].bool != false) {
            val kind = cfg["forecast_type"].str ?: "daily"
            val list by produceState<List<JsonElement>?>(null, id, kind) {
                value = runCatching { conn?.serviceResponse("weather", "get_forecasts", id, jo("type" to kind)) }.getOrNull()?.get(id)?.get("forecast")?.list ?: e.attr("forecast").list
            }
            Spacer(Modifier.size(10.dp))
            Row(Modifier.fillMaxWidth()) {
                for (f in list.orEmpty().take(5)) {
                    val t = f["datetime"].str?.let { Rest.parseTime(it) }
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(t?.let { if (kind == "hourly") Fmt.clock(it) else weekday(it) } ?: "", style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted)
                        f["condition"].str?.let { MdiIcon("mdi:" + Look.weatherIcon(it), size = 22.dp, tint = CtrlColors.Text) }
                        f["temperature"].num?.let { Text(Model.trimNum(it) + "°", style = MaterialTheme.typography.labelMedium, color = CtrlColors.Text) }
                        f["templow"].num?.let { Text(Model.trimNum(it) + "°", style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted) }
                    }
                }
            }
        }
    }
}

private fun weekday(ts: Double): String = java.time.Instant.ofEpochMilli((ts * 1000).toLong()).atZone(Fmt.zone()).dayOfWeek
    .getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.getDefault())

@Composable
fun AlarmCard(cfg: JsonElement, modifier: Modifier = Modifier) {
    val conn = LocalConn.current
    val id = Grid.ent(cfg) ?: return
    val e = rememberEntity(id)
    CardBox(modifier, padding = 14) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { UiState.detail.value = id }) {
            MdiIcon(iconOf(e, cfg), size = 28.dp, tint = entityColour(e))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(nameOf(cfg, id, conn), style = MaterialTheme.typography.titleMedium, color = CtrlColors.Text)
                e?.let { Text(Model.alarmText(it.state), style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted) }
            }
        }
        Spacer(Modifier.size(10.dp))
        if (e != null) AlarmPad(e, cfg["states"].strings.takeIf { it.isNotEmpty() })
    }
}

// ---------------------------------------------------------------- area and pictures

@Composable
fun AreaCard(cfg: JsonElement, modifier: Modifier = Modifier) {
    val conn = LocalConn.current
    val areaId = cfg["area"].str ?: return
    val area = conn?.meta?.value?.areas?.firstOrNull { it.id == areaId }
    val ents = LocalEntities.current.value
    val compact = cfg["display_type"].str == "compact" || cfg["display_type"].str == "icon"
    val pic = if (!compact) rememberPicture(area?.picture) else null
    val temp = area?.temperature?.let { ents[it] }
    val hum = area?.humidity?.let { ents[it] }
    val classes = cfg["sensor_classes"].strings
    val sensorText = listOfNotNull(
        if (classes.isEmpty() || "temperature" in classes) temp?.let { Model.stateText(it) } else null,
        if ("humidity" in classes) hum?.let { Model.stateText(it) } else null,
    ).joinToString(" · ")
    val vertical = cfg["vertical"].bool == true
    CardBox(modifier.haTap(cfg, null, Default.NONE), padding = if (pic != null) 0 else 12) {
        if (pic != null) {
            Box(Modifier.fillMaxWidth().height(110.dp)) {
                Image(pic.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.6f)))))
                Column(Modifier.align(Alignment.BottomStart).padding(12.dp)) {
                    Text(area?.name ?: areaId, style = MaterialTheme.typography.titleMedium, color = Color.White)
                    if (sensorText.isNotEmpty()) Text(sensorText, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.85f))
                }
            }
        } else if (vertical) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(CtrlColors.AccentText.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                    MdiIcon(Look.mdi(area?.icon) ?: "mdi:texture-box", size = 22.dp, tint = CtrlColors.AccentText)
                }
                Text(area?.name ?: areaId, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium), color = CtrlColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (sensorText.isNotEmpty()) Text(sensorText, style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MdiIcon(Look.mdi(area?.icon) ?: "mdi:texture-box", size = 26.dp, tint = CtrlColors.AccentText)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(area?.name ?: areaId, style = MaterialTheme.typography.titleMedium, color = CtrlColors.Text)
                    if (sensorText.isNotEmpty()) Text(sensorText, style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted)
                }
            }
        }
    }
}

@Composable
private fun PictureBox(path: String?, modifier: Modifier, refreshMs: Long = 0, aspect: Float = 16f / 9f, overlay: @Composable () -> Unit = {}) {
    val conn = LocalConn.current
    val pic = rememberPicture(path, refreshMs)
    Box(modifier.fillMaxWidth().aspectRatio(aspect).clip(CardShape).background(CtrlColors.Raised), contentAlignment = Alignment.Center) {
        if (pic != null) Image(pic.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else if (path != null && conn != null) MdiIcon("mdi:image", size = 32.dp, tint = CtrlColors.Muted)
        overlay()
    }
}

private fun aspectOf(cfg: JsonElement): Float {
    val r = cfg["aspect_ratio"].str ?: return 16f / 9f
    if (r.endsWith("%")) return r.removeSuffix("%").toFloatOrNull()?.let { 100f / it } ?: (16f / 9f)
    val p = r.split(':', 'x', '/')
    if (p.size == 2) return (p[0].toFloatOrNull() ?: 16f) / (p[1].toFloatOrNull() ?: 9f)
    return r.toFloatOrNull() ?: (16f / 9f)
}

@Composable
fun PictureCard(cfg: JsonElement, modifier: Modifier = Modifier) {
    PictureBox(cfg["image"].str, modifier.haTap(cfg, null, Default.NONE), aspect = aspectOf(cfg))
}

@Composable
fun PictureEntityCard(cfg: JsonElement, modifier: Modifier = Modifier) {
    val conn = LocalConn.current
    val id = Grid.ent(cfg) ?: return
    val e = rememberEntity(id)
    val path = if (id.startsWith("camera.")) "api/camera_proxy/$id" else cfg["image"].str ?: e?.attrStr("entity_picture")
    PictureBox(path, modifier.haTap(cfg, id, Default.MORE_INFO), refreshMs = if (id.startsWith("camera.")) 10_000 else 0, aspect = aspectOf(cfg)) {
        if (cfg["show_name"].bool != false || cfg["show_state"].bool != false) {
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.Bottom) {
                Row(Modifier.fillMaxWidth().background(Color.Black.copy(alpha = 0.45f)).padding(horizontal = 12.dp, vertical = 8.dp)) {
                    if (cfg["show_name"].bool != false) Text(nameOf(cfg, id, conn), style = MaterialTheme.typography.bodyMedium, color = Color.White, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (cfg["show_state"].bool != false && e != null) Text(Model.stateText(e), style = MaterialTheme.typography.bodyMedium, color = Color.White)
                }
            }
        }
    }
}

@Composable
fun PictureGlanceCard(cfg: JsonElement, modifier: Modifier = Modifier) {
    val camera = cfg["camera_image"].str
    val path = camera?.let { "api/camera_proxy/$it" } ?: cfg["image"].str ?: Grid.ent(cfg)?.let { if (it.startsWith("camera.")) "api/camera_proxy/$it" else null }
    PictureBox(path, modifier.haTap(cfg, Grid.ent(cfg) ?: camera, Default.MORE_INFO), refreshMs = if (camera != null) 10_000 else 0, aspect = aspectOf(cfg)) {
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.Bottom) {
            Row(Modifier.fillMaxWidth().background(Color.Black.copy(alpha = 0.45f)).padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(cfg["title"].str.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = Color.White, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                for (x in cfg["entities"].list) {
                    val c = if (x is JsonPrimitive) jo("entity" to x.content) else x
                    val id = Grid.ent(c) ?: continue
                    val e = rememberEntity(id)
                    Box(Modifier.size(36.dp).clip(CircleShape).haTap(c, id, Default.TOGGLE_OR_INFO), contentAlignment = Alignment.Center) {
                        MdiIcon(iconOf(e, c), size = 22.dp, tint = if (e != null && Model.isOn(e)) Color(0xFFFFC107) else Color.White)
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- markdown, map, web, summary, empty

@Composable
fun MarkdownCard(cfg: JsonElement, modifier: Modifier = Modifier) {
    val conn = LocalConn.current
    val content = cfg["content"].str.orEmpty()
    var rendered by remember(content) { mutableStateOf(if (content.contains("{{") || content.contains("{%")) "" else content) }
    if (content.contains("{{") || content.contains("{%")) {
        DisposableEffect(content, conn, conn?.status?.value) {
            // Rendered and followed live by Home Assistant.
            val sub = conn?.subscribe(jo("type" to "render_template", "template" to content, "strict" to false, "report_errors" to false)) { ev -> ev["result"].text?.let { rendered = it } }
            onDispose { sub?.let { conn.unsubscribe(it) } }
        }
    }
    val textOnly = cfg["text_only"].bool == true
    val body = @Composable {
        cfg["title"].str?.let { Text(it, style = MaterialTheme.typography.titleMedium, color = CtrlColors.Text, modifier = Modifier.padding(bottom = 6.dp)) }
        Markdown(rendered)
    }
    if (textOnly) Column(modifier.fillMaxWidth().padding(horizontal = 4.dp)) { body() } else CardBox(modifier, padding = 16) { body() }
}

@Composable
fun MapCard(cfg: JsonElement, modifier: Modifier = Modifier) {
    val conn = LocalConn.current
    val ents = LocalEntities.current.value
    CardBox(modifier, padding = 14) {
        cfg["title"].str?.let { Text(it, style = MaterialTheme.typography.titleMedium, color = CtrlColors.Text) }
        Text(stringResource(R.string.no_maps), style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted, modifier = Modifier.padding(vertical = 6.dp))
        val ids = cfg["entities"].list.mapNotNull { Grid.ent(it) }.ifEmpty { ents.keys.filter { it.startsWith("person.") || it.startsWith("device_tracker.") } }
        for (id in ids) {
            val e = ents[id] ?: continue
            Row(Modifier.fillMaxWidth().heightIn(min = 40.dp).clickable { UiState.detail.value = id }, verticalAlignment = Alignment.CenterVertically) {
                MdiIcon(Look.entityIcon(conn, e), size = 20.dp, tint = entityColour(e))
                Spacer(Modifier.width(12.dp))
                Text(conn?.name(id) ?: id, style = MaterialTheme.typography.bodyMedium, color = CtrlColors.Text, modifier = Modifier.weight(1f))
                Text(Model.stateText(e), style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted)
            }
        }
    }
}

@Composable
fun WebCard(cfg: JsonElement, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    CardBox(modifier, padding = 14) {
        cfg["title"].str?.let { Text(it, style = MaterialTheme.typography.titleMedium, color = CtrlColors.Text) }
        Text(stringResource(R.string.no_web_pages), style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted, modifier = Modifier.padding(vertical = 6.dp))
        cfg["url"].str?.let { u -> Pill(stringResource(R.string.open_in_browser), "mdi:open-in-new") { openLink(context, u) } }
    }
}

@Composable
fun SummaryCard(cfg: JsonElement, modifier: Modifier = Modifier) {
    val conn = LocalConn.current ?: return
    val ents = LocalEntities.current.value
    val kind = if (cfg["type"].str == "home-summary") cfg["summary"].str.orEmpty() else cfg["type"].str.orEmpty()
    @Suppress("UNUSED_EXPRESSION") ents
    val (icon, colour, title) = when (kind) {
        "light" -> Triple("mdi:lamps", "amber", Tr.t(R.string.d_lights))
        "climate" -> Triple("mdi:home-thermometer", "deep-orange", Tr.t(R.string.d_climate))
        "security" -> Triple("mdi:security", "blue-grey", Tr.t(R.string.security))
        "media_players" -> Triple("mdi:multimedia", "indigo", Tr.t(R.string.d_media_players))
        "maintenance" -> Triple("mdi:wrench", "grey", Tr.t(R.string.maintenance))
        "energy" -> Triple("mdi:lightning-bolt", "amber", Tr.t(R.string.energy))
        "persons" -> Triple("mdi:account-multiple", "green", Tr.t(R.string.d_people))
        "repairs" -> Triple("mdi:wrench", "orange", Tr.t(R.string.repairs))
        "updates" -> Triple("mdi:package-up", "blue", Tr.t(R.string.d_updates))
        else -> Triple("mdi:information-outline", "grey", Model.capitalise(kind))
    }
    val repairs = RepairsCount.count
    val state = when (kind) {
        "repairs" -> if (repairs > 0) Tr.f(if (repairs == 1) R.string.n_issue else R.string.n_issues, repairs) else ""
        else -> HomeStrategy.summaryState(conn, kind)
    }
    if (cfg["hide_empty"].bool == true && state.isEmpty()) return
    if (kind == "repairs" && (!conn.isAdmin || repairs == 0)) return
    if (kind == "updates" && (!conn.isAdmin || state.isEmpty())) return
    val c = haColour(colour) ?: CtrlColors.AccentText
    CardBox(modifier.haTap(cfg, null, Default.NONE), padding = 10) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = 40.dp)) {
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(c.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) { MdiIcon(icon, size = 22.dp, tint = c) }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium), color = CtrlColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (state.isNotEmpty()) Text(state, style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** Home Assistant's open repairs (admins), fetched with the dashboards. */
object RepairsCount {
    var count by mutableIntStateOf(0)
}

@Composable
fun EmptyStateCard(cfg: JsonElement, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        MdiIcon(Look.mdi(cfg["icon"].str) ?: "mdi:home-assistant", size = 48.dp, tint = CtrlColors.Muted)
        cfg["title"].str?.let { Text(it, style = MaterialTheme.typography.titleLarge, color = CtrlColors.Text, textAlign = TextAlign.Center) }
        cfg["content"].str?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = CtrlColors.Muted, textAlign = TextAlign.Center) }
    }
}

/** Cards HomeCtrl can't draw (custom cards, newer ones): a tidy card with the entities they use. */
@Composable
fun UnknownCard(cfg: JsonElement, modifier: Modifier = Modifier) {
    val type = cfg["type"].str.orEmpty()
    val ids = Grid.mentioned(cfg)
    CardBox(modifier, padding = 14) {
        Text(
            if (type.startsWith("custom:")) Tr.f(R.string.custom_card_note, type.removePrefix("custom:")) else Tr.f(R.string.cant_show_card, type),
            style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted,
        )
        for (id in ids.take(12)) EntityRow(JsonPrimitive(id), jo())
    }
}

// ---------------------------------------------------------------- lists, calendar, logbook

@Composable
fun TodoCard(cfg: JsonElement, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val conn = LocalConn.current
    val id = cfg["entity"].str ?: return
    val e = rememberEntity(id)
    var reload by remember { mutableIntStateOf(0) }
    val items by produceState<List<JsonElement>?>(null, id, e?.state, reload) {
        value = runCatching { conn?.call(jo("type" to "todo/item/list", "entity_id" to id))?.get("items")?.list }.getOrNull() ?: emptyList()
    }
    var adding by remember { mutableStateOf("") }
    CardBox(modifier, padding = 14) {
        Text(cfg["title"].str ?: conn?.name(id) ?: id, style = MaterialTheme.typography.titleMedium, color = CtrlColors.Text)
        val list = items.orEmpty()
        val open = list.filter { it["status"].str != "completed" }
        val done = list.filter { it["status"].str == "completed" }
        for (item in open + done) {
            val completed = item["status"].str == "completed"
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Checkbox(completed, onCheckedChange = { on ->
                    call(context, jo("type" to "call_service", "domain" to "todo", "service" to "update_item", "target" to mapOf("entity_id" to id), "service_data" to mapOf("item" to (item["uid"].str ?: item["summary"].str), "status" to if (on) "completed" else "needs_action"))) { reload++ }
                }, colors = CheckboxDefaults.colors(checkedColor = CtrlColors.AccentText, checkmarkColor = CtrlColors.OnAccent, uncheckedColor = CtrlColors.Muted))
                Column(Modifier.weight(1f)) {
                    Text(item["summary"].str.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = if (completed) CtrlColors.Muted else CtrlColors.Text)
                    item["due"].str?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted) }
                }
                if (completed) TextButton(onClick = {
                    call(context, jo("type" to "call_service", "domain" to "todo", "service" to "remove_item", "target" to mapOf("entity_id" to id), "service_data" to mapOf("item" to (item["uid"].str ?: item["summary"].str)))) { reload++ }
                }) { Text(stringResource(R.string.delete), color = CtrlColors.Error) }
            }
        }
        if (items != null && list.isEmpty()) Text(stringResource(R.string.nothing_to_do), style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted, modifier = Modifier.padding(vertical = 6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            CtrlTextField(value = adding, onValueChange = { adding = it.take(255) }, singleLine = true, placeholder = { Text(stringResource(R.string.add_item)) }, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            RoundButton("mdi:plus", stringResource(R.string.add), size = 44.dp, enabled = adding.isNotBlank()) {
                val text = adding.trim()
                adding = ""
                call(context, jo("type" to "call_service", "domain" to "todo", "service" to "add_item", "target" to mapOf("entity_id" to id), "service_data" to mapOf("item" to text))) { reload++ }
            }
        }
    }
}

@Composable
fun CalendarCard(cfg: JsonElement, modifier: Modifier = Modifier) {
    val conn = LocalConn.current
    val cals = cfg["entities"].list.mapNotNull { Grid.ent(it) }
    val events by produceState<List<Pair<String, JsonElement>>?>(null, cals) {
        val s = conn?.session ?: return@produceState
        val now = System.currentTimeMillis() / 1000
        value = cals.flatMap { id -> runCatching { Rest.calendarEvents(s, id, now - 3600, now + 7 * 86400) }.getOrDefault(JsonArray(emptyList())).map { id to it } }
            .sortedBy { (_, e) -> e["start"]["dateTime"].str ?: e["start"]["date"].str ?: "" }
    }
    CardBox(modifier, padding = 14) {
        cfg["title"].str?.let { Text(it, style = MaterialTheme.typography.titleMedium, color = CtrlColors.Text, modifier = Modifier.padding(bottom = 6.dp)) }
        val list = events
        if (list != null && list.isEmpty()) Text(stringResource(R.string.no_events_week), style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted)
        var lastDay = ""
        for ((cal, ev) in list.orEmpty()) {
            val allDay = ev["start"]["date"].str != null
            val start = ev["start"]["dateTime"].str?.let { Rest.parseTime(it) } ?: ev["start"]["date"].str?.let { java.time.LocalDate.parse(it).atStartOfDay(Fmt.zone()).toEpochSecond().toDouble() }
            val day = start?.let { Fmt.day(it) }.orEmpty()
            if (day != lastDay) {
                Text(day, style = CtrlType.Label, color = CtrlColors.Muted, modifier = Modifier.padding(top = 8.dp, bottom = 2.dp))
                lastDay = day
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Text(if (allDay) stringResource(R.string.all_day) else start?.let { Fmt.clock(it) }.orEmpty(), style = CtrlType.Data, color = CtrlColors.Muted, modifier = Modifier.width(64.dp))
                Column(Modifier.weight(1f)) {
                    Text(ev["summary"].str.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = CtrlColors.Text)
                    if (cals.size > 1) Text(conn?.name(cal) ?: cal, style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted)
                }
            }
        }
    }
}

@Composable
fun LogbookCard(cfg: JsonElement, modifier: Modifier = Modifier) {
    val conn = LocalConn.current
    val ids = cfg["target"]["entity_id"].strings.ifEmpty { cfg["entities"].list.mapNotNull { Grid.ent(it) } }
    val hours = cfg["hours_to_show"].num ?: 24.0
    val entries by produceState<List<JsonElement>?>(null, ids, hours) {
        val s = conn?.session ?: return@produceState
        val now = System.currentTimeMillis() / 1000
        value = runCatching { if (ids.isEmpty()) Rest.logbook(s, now - (hours * 3600).toLong(), now) else ids.flatMap { Rest.logbook(s, now - (hours * 3600).toLong(), now, it) } }
            .getOrDefault(emptyList()).sortedByDescending { it["when"].str?.let { w -> Rest.parseTime(w) } ?: 0.0 }.take(40)
    }
    CardBox(modifier, padding = 14) {
        cfg["title"].str?.let { Text(it, style = MaterialTheme.typography.titleMedium, color = CtrlColors.Text) }
        val list = entries
        if (list != null && list.isEmpty()) Text(stringResource(R.string.nothing_logged), style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted)
        for (x in list.orEmpty()) LogbookRow(x)
    }
}

/** One logbook entry: what, what happened to it, and when. */
@Composable
fun LogbookRow(x: JsonElement) {
    val conn = LocalConn.current
    val id = x["entity_id"].str
    val name = x["name"].str ?: id?.let { conn?.name(it) } ?: ""
    val what = x["message"].str ?: x["state"].str?.let { s ->
        val ent = id?.let { conn?.entity(it) }
        if (ent != null) Tr.f(R.string.changed_to, Model.stateText(ent.copy(state = s)).lowercase()) else Tr.f(R.string.changed_to, s)
    } ?: ""
    val t = x["when"].str?.let { Rest.parseTime(it) } ?: x["when"].num
    Row(Modifier.fillMaxWidth().clickable(enabled = id != null) { UiState.detail.value = id }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        val e = id?.let { conn?.entity(it) }
        MdiIcon(e?.let { Look.entityIcon(conn, it) } ?: "mdi:information-outline", size = 20.dp, tint = CtrlColors.Muted)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("$name $what".trim(), style = MaterialTheme.typography.bodyMedium, color = CtrlColors.Text, maxLines = 3, overflow = TextOverflow.Ellipsis)
            x["context_user_id"].str?.let { }
        }
        Spacer(Modifier.width(8.dp))
        Text(t?.let { Fmt.clock(it) }.orEmpty(), style = CtrlType.Data, color = CtrlColors.Muted)
    }
}

// ---------------------------------------------------------------- layout cards

@Composable
fun GridCard(cfg: JsonElement, modifier: Modifier = Modifier) {
    val cols = (cfg["columns"].long ?: 3L).toInt().coerceIn(1, 6)
    val square = cfg["square"].bool != false
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        cfg["title"].str?.let { Text(it, style = MaterialTheme.typography.titleMedium, color = CtrlColors.Text) }
        cfg["cards"].list.chunked(cols).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (c in row) Box(Modifier.weight(1f).then(if (square) Modifier.aspectRatio(1f) else Modifier)) { HaCard(c, Modifier.fillMaxSize(), fill = square) }
                repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
fun StackCard(cfg: JsonElement, modifier: Modifier = Modifier, horizontal: Boolean) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        cfg["title"].str?.let { Text(it, style = MaterialTheme.typography.titleMedium, color = CtrlColors.Text) }
        if (horizontal) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (c in cfg["cards"].list) Box(Modifier.weight(1f)) { HaCard(c) }
        } else for (c in cfg["cards"].list) HaCard(c)
    }
}

@Suppress("unused")
private fun keep(c: android.content.Context) = c.container
