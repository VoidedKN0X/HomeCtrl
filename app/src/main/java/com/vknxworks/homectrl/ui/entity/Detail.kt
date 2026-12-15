package com.vknxworks.homectrl.ui.entity

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vknxworks.homectrl.R
import com.vknxworks.homectrl.container
import com.vknxworks.homectrl.data.bool
import com.vknxworks.homectrl.data.get
import com.vknxworks.homectrl.data.ha.Entity
import com.vknxworks.homectrl.data.ha.Fmt
import com.vknxworks.homectrl.data.ha.Look
import com.vknxworks.homectrl.data.ha.Model
import com.vknxworks.homectrl.data.ha.Rest
import com.vknxworks.homectrl.data.ha.Tr
import com.vknxworks.homectrl.data.jo
import com.vknxworks.homectrl.data.list
import com.vknxworks.homectrl.data.num
import com.vknxworks.homectrl.data.str
import com.vknxworks.homectrl.data.strings
import com.vknxworks.homectrl.ui.LocalConn
import com.vknxworks.homectrl.ui.UiState
import com.vknxworks.homectrl.ui.act
import com.vknxworks.homectrl.ui.components.CtrlBottomSheet
import com.vknxworks.homectrl.ui.components.CtrlSquareButton
import com.vknxworks.homectrl.ui.components.CtrlTextField
import com.vknxworks.homectrl.ui.components.GroupRow
import com.vknxworks.homectrl.ui.components.HistoryChart
import com.vknxworks.homectrl.ui.components.SectionLabel
import com.vknxworks.homectrl.ui.entityColour
import com.vknxworks.homectrl.ui.icons.MdiIcon
import com.vknxworks.homectrl.ui.nav.EntityLogbookRoute
import com.vknxworks.homectrl.ui.nav.LocalNavigator
import com.vknxworks.homectrl.ui.rememberEntity
import com.vknxworks.homectrl.ui.rememberPicture
import com.vknxworks.homectrl.ui.theme.CtrlColors
import com.vknxworks.homectrl.ui.theme.CtrlType
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.math.roundToInt

/** The details of the entity in [UiState.detail], as a bottom sheet laid out like Home Assistant's more-info. */
@Composable
fun DetailHost() {
    val id by UiState.detail.collectAsState()
    val current = id ?: return
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    CtrlBottomSheet(onDismissRequest = { UiState.detail.value = null }, sheetState = state) {
        DetailContent(current)
    }
}

@Composable
private fun DetailContent(id: String) {
    val context = LocalContext.current
    val c = context.container
    val conn = LocalConn.current
    val nav = LocalNavigator.current
    val e = rememberEntity(id)
    val meta by (conn?.meta ?: remember { kotlinx.coroutines.flow.MutableStateFlow(com.vknxworks.homectrl.data.ha.Meta()) }).collectAsState()
    val servers by c.servers.servers.collectAsState()
    val server = servers.firstOrNull { it.id == conn?.serverId }
    var menu by remember { mutableStateOf(false) }
    var hours by remember { mutableIntStateOf(24) }
    var showAttrs by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CtrlSquareButton(Icons.Outlined.Close, stringResource(R.string.close), onClick = { UiState.detail.value = null })
            Spacer(Modifier.weight(1f))
            CtrlSquareButton(Icons.Outlined.History, stringResource(R.string.logbook), onClick = { UiState.detail.value = null; nav.navigate(EntityLogbookRoute(id)) })
            Spacer(Modifier.width(8.dp))
            CtrlSquareButton(Icons.Outlined.MoreVert, stringResource(R.string.more), onClick = { menu = true })
        }
        Spacer(Modifier.size(12.dp))
        val area = conn?.areaOf(id)?.let { conn.areaName(it) }
        val device = conn?.deviceOf(id)?.second?.takeIf { it.isNotEmpty() }
        val crumbs = listOfNotNull(area, device).joinToString(" › ")
        if (crumbs.isNotEmpty()) Text(crumbs, style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted)
        Text(conn?.name(id) ?: id, style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold), color = CtrlColors.Text, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (e == null) {
            Spacer(Modifier.size(24.dp))
            Text(Tr.f(R.string.not_in_ha, id), style = MaterialTheme.typography.bodyMedium, color = CtrlColors.Muted)
            return@Column
        }
        Spacer(Modifier.size(16.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(Model.stateText(e), style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.SemiBold), color = entityColour(e).takeIf { Model.isOn(e) } ?: CtrlColors.Text, modifier = Modifier.weight(1f))
        }
        Text(Fmt.relative(e.lastChanged), style = CtrlType.Data, color = CtrlColors.Muted)
        Spacer(Modifier.size(20.dp))
        BigControl(e)
        Spacer(Modifier.size(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            SectionLabel(stringResource(R.string.history), Modifier.weight(1f))
            for ((h, label) in listOf(6 to "6 h", 24 to "24 h", 168 to "7 d")) Pill(label, active = hours == h) { hours = h }
        }
        Spacer(Modifier.size(8.dp))
        HistoryChart(e, hours.toDouble(), Modifier.fillMaxWidth())
        Spacer(Modifier.size(16.dp))
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { showAttrs = !showAttrs }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            SectionLabel(stringResource(R.string.attributes), Modifier.weight(1f))
            MdiIcon(if (showAttrs) "mdi:chevron-up" else "mdi:chevron-down", size = 20.dp, tint = CtrlColors.Muted)
        }
        AnimatedVisibility(showAttrs) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                AttrRow(stringResource(R.string.entity_id), e.id)
                AttrRow(stringResource(R.string.last_changed), "${Fmt.day(e.lastChanged)} ${Fmt.clock(e.lastChanged)}")
                AttrRow(stringResource(R.string.last_updated), "${Fmt.day(e.lastUpdated)} ${Fmt.clock(e.lastUpdated)}")
                for ((k, v) in e.attrs) {
                    if (k in setOf("friendly_name", "icon", "entity_picture", "supported_features", "display_precision")) continue
                    val text = when (v) {
                        is JsonPrimitive -> v.content
                        is JsonArray -> v.joinToString(", ") { (it as? JsonPrimitive)?.content ?: it.toString() }
                        else -> v.toString()
                    }
                    AttrRow(Model.capitalise(k), text)
                }
            }
        }
    }
    if (menu) {
        val fav = server?.favourites?.contains(id) == true
        CtrlBottomSheet(onDismissRequest = { menu = false }) {
            Column(Modifier.navigationBarsPadding().padding(bottom = 16.dp)) {
                GroupRow(stringResource(R.string.favourite), icon = null, trailing = { MdiIcon(if (fav) "mdi:star" else "mdi:star-outline", tint = if (fav) CtrlColors.AccentText else CtrlColors.Muted) }, onClick = {
                    menu = false
                    server?.let { s -> c.appScope.launch { c.servers.update(s.id) { it.copy(favourites = if (fav) it.favourites - id else it.favourites + id) } } }
                })
                GroupRow(stringResource(R.string.logbook), onClick = { menu = false; UiState.detail.value = null; nav.navigate(EntityLogbookRoute(id)) })
                if (e?.domain == "camera") GroupRow(stringResource(R.string.live), onClick = { menu = false; UiState.detail.value = null; UiState.camera.value = id })
            }
        }
    }
    @Suppress("UNUSED_EXPRESSION") meta
}

@Composable
private fun AttrRow(k: String, v: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(k, style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(12.dp))
        Text(v, style = MaterialTheme.typography.bodySmall, color = CtrlColors.Text, modifier = Modifier.weight(1.4f))
    }
}

/** Every control of each kind of entity (detail.rs and controls.rs in HomeCtrl for Linux). */
@Composable
fun BigControl(e: Entity) {
    val context = LocalContext.current
    val colour = entityColour(e).let { if (Model.isOn(e)) it else CtrlColors.AccentText }
    val off = e.state == "unavailable"
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        when (e.domain) {
            "light" -> {
                val on = e.state == "on"
                if (Model.dimmable(e)) {
                    TallSlider(if (on) ((e.attrNum("brightness") ?: 255.0) / 255.0).toFloat() else 0f, colour, stringResource(R.string.brightness), !off, onSet = { f ->
                        if (f <= 0.005f) act(context, e, "light", "turn_off") else act(context, e, "light", "turn_on", jo("brightness_pct" to (f * 100).roundToInt().coerceIn(1, 100)))
                    })
                } else TallSwitch(on, colour, stringResource(R.string.power), !off) { act(context, e, "light", "toggle") }
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    RoundButton("mdi:power", stringResource(R.string.power), active = on, enabled = !off) { act(context, e, "light", "toggle") }
                }
                val modes = Model.colourModes(e)
                if (modes.any { it == "color_temp" }) {
                    val minK = e.attrNum("min_color_temp_kelvin") ?: 2000.0
                    val maxK = e.attrNum("max_color_temp_kelvin") ?: 6500.0
                    ValueSlider(stringResource(R.string.colour_temperature), (e.attrNum("color_temp_kelvin") ?: minK).toFloat(), minK.toFloat()..maxK.toFloat(), 50f, { "${it.roundToInt()} K" }, !off) {
                        act(context, e, "light", "turn_on", jo("color_temp_kelvin" to it.roundToInt()))
                    }
                }
                if (modes.any { it in setOf("hs", "rgb", "rgbw", "rgbww", "xy") }) {
                    SectionLabel(stringResource(R.string.colour), Modifier.fillMaxWidth())
                    ColourPicker(e)
                }
                ChoiceRow(stringResource(R.string.effect), "mdi:creation", e.attrStr("effect"), e.attr("effect_list").strings, { it }) { act(context, e, "light", "turn_on", jo("effect" to it)) }
            }
            "switch", "input_boolean", "siren" -> TallSwitch(e.state == "on", colour, stringResource(R.string.power), !off) { act(context, e, e.domain, "toggle") }
            "automation" -> {
                TallSwitch(e.state == "on", colour, stringResource(R.string.enabled), !off) { act(context, e, "automation", "toggle") }
                Pill(stringResource(R.string.run_actions), "mdi:play") { act(context, e, "automation", "trigger") }
            }
            "fan" -> {
                val sup = e.supported
                if (sup and 1L != 0L) {
                    TallSlider(if (e.state == "on") ((e.attrNum("percentage") ?: 0.0) / 100).toFloat() else 0f, colour, stringResource(R.string.speed), !off, onSet = { f ->
                        if (f <= 0.005f) act(context, e, "fan", "turn_off") else act(context, e, "fan", "set_percentage", jo("percentage" to (f * 100).roundToInt()))
                    })
                } else TallSwitch(e.state == "on", colour, stringResource(R.string.power), !off) { act(context, e, "fan", "toggle") }
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    RoundButton("mdi:power", stringResource(R.string.power), active = e.state == "on") { act(context, e, "fan", "toggle") }
                    if (sup and 2L != 0L) {
                        val osc = e.attr("oscillating").bool == true
                        RoundButton("mdi:arrow-oscillating", stringResource(R.string.oscillate), active = osc) { act(context, e, "fan", "oscillate", jo("oscillating" to !osc)) }
                    }
                    if (sup and 4L != 0L) RoundButton("mdi:swap-horizontal", stringResource(R.string.reverse_direction)) {
                        act(context, e, "fan", "set_direction", jo("direction" to if (e.attrStr("direction") == "forward") "reverse" else "forward"))
                    }
                }
                ChoiceRow(stringResource(R.string.preset), "mdi:fan-auto", e.attrStr("preset_mode"), e.attr("preset_modes").strings) { act(context, e, "fan", "set_preset_mode", jo("preset_mode" to it)) }
            }
            "cover", "valve" -> {
                val sup = e.supported
                val posAttr = "current_position"
                if (sup and 4L != 0L && e.attrNum(posAttr) != null) {
                    TallSlider(((e.attrNum(posAttr) ?: 0.0) / 100).toFloat(), colour, stringResource(R.string.position), !off, onSet = { f ->
                        act(context, e, e.domain, if (e.domain == "valve") "set_valve_position" else "set_cover_position", jo("position" to (f * 100).roundToInt()))
                    })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    val v = e.domain == "valve"
                    if (sup and 1L != 0L) RoundButton(if (v) "mdi:valve-open" else "mdi:arrow-up", stringResource(R.string.open)) { act(context, e, e.domain, if (v) "open_valve" else "open_cover") }
                    if (sup and 8L != 0L) RoundButton("mdi:stop", stringResource(R.string.stop)) { act(context, e, e.domain, if (v) "stop_valve" else "stop_cover") }
                    if (sup and 2L != 0L) RoundButton(if (v) "mdi:valve-closed" else "mdi:arrow-down", stringResource(R.string.close)) { act(context, e, e.domain, if (v) "close_valve" else "close_cover") }
                }
                if (sup and 128L != 0L) {
                    ValueSlider(stringResource(R.string.tilt), (e.attrNum("current_tilt_position") ?: 0.0).toFloat(), 0f..100f, 1f, { Model.percent(it.roundToInt().toString()) }, !off) {
                        act(context, e, "cover", "set_cover_tilt_position", jo("tilt_position" to it.roundToInt()))
                    }
                }
            }
            "climate" -> {
                ThermostatDial(e, Modifier.fillMaxWidth())
                ChoiceRow(stringResource(R.string.mode), "mdi:thermostat", e.state, e.attr("hvac_modes").strings, { Model.hvacText(it) }) { act(context, e, "climate", "set_hvac_mode", jo("hvac_mode" to it)) }
                ChoiceRow(stringResource(R.string.preset), "mdi:tune-variant", e.attrStr("preset_mode"), e.attr("preset_modes").strings) { act(context, e, "climate", "set_preset_mode", jo("preset_mode" to it)) }
                ChoiceRow(stringResource(R.string.fan_mode), "mdi:fan", e.attrStr("fan_mode"), e.attr("fan_modes").strings) { act(context, e, "climate", "set_fan_mode", jo("fan_mode" to it)) }
                ChoiceRow(stringResource(R.string.swing), "mdi:arrow-oscillating", e.attrStr("swing_mode"), e.attr("swing_modes").strings) { act(context, e, "climate", "set_swing_mode", jo("swing_mode" to it)) }
                e.attrNum("current_humidity")?.let { AttrRow(stringResource(R.string.humidity), Model.percent(Model.trimNum(it))) }
            }
            "water_heater" -> {
                ThermostatDial(e, Modifier.fillMaxWidth())
                ChoiceRow(stringResource(R.string.mode), "mdi:water-boiler", e.attrStr("operation_mode") ?: e.state, e.attr("operation_list").strings, { Model.modeText(it) }) { act(context, e, "water_heater", "set_operation_mode", jo("operation_mode" to it)) }
            }
            "humidifier" -> {
                ThermostatDial(e, Modifier.fillMaxWidth())
                RoundButton("mdi:power", stringResource(R.string.power), active = e.state == "on") { act(context, e, "humidifier", "toggle") }
                ChoiceRow(stringResource(R.string.mode), "mdi:air-humidifier", e.attrStr("mode"), e.attr("available_modes").strings) { act(context, e, "humidifier", "set_mode", jo("mode" to it)) }
            }
            "media_player" -> {
                MediaControls(e, big = true)
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    if (e.supported and (128L or 256L) != 0L) RoundButton("mdi:power", stringResource(R.string.power), active = e.state != "off") { act(context, e, "media_player", if (e.state == "off") "turn_on" else "turn_off") }
                }
                ChoiceRow(stringResource(R.string.source), "mdi:import", e.attrStr("source"), e.attr("source_list").strings, { it }) { act(context, e, "media_player", "select_source", jo("source" to it)) }
                ChoiceRow(stringResource(R.string.sound_mode), "mdi:surround-sound", e.attrStr("sound_mode"), e.attr("sound_mode_list").strings, { it }) { act(context, e, "media_player", "select_sound_mode", jo("sound_mode" to it)) }
            }
            "lock" -> {
                Box(Modifier.size(120.dp).clip(RoundedCornerShape(36.dp)).background(CtrlColors.Raised), contentAlignment = Alignment.Center) {
                    MdiIcon(Look.entityIcon(LocalConn.current, e), size = 56.dp, tint = entityColour(e))
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Pill(stringResource(R.string.lock), "mdi:lock", active = e.state == "locked", enabled = !off) { act(context, e, "lock", "lock") }
                    Pill(stringResource(R.string.unlock), "mdi:lock-open-variant", active = e.state == "unlocked", enabled = !off) { act(context, e, "lock", "unlock") }
                    if (e.supported and 1L != 0L) Pill(stringResource(R.string.open), "mdi:door-open", enabled = !off) { act(context, e, "lock", "open") }
                }
            }
            "alarm_control_panel" -> AlarmPad(e)
            "vacuum", "lawn_mower" -> {
                val v = e.domain == "vacuum"
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Pill(stringResource(R.string.start), "mdi:play") { act(context, e, e.domain, if (v) "start" else "start_mowing") }
                    Pill(stringResource(R.string.pause), "mdi:pause") { act(context, e, e.domain, "pause") }
                    if (v) Pill(stringResource(R.string.stop), "mdi:stop") { act(context, e, e.domain, "stop") }
                    Pill(stringResource(R.string.dock), "mdi:home-import-outline") { act(context, e, e.domain, if (v) "return_to_base" else "dock") }
                    if (v) Pill(stringResource(R.string.locate), "mdi:map-marker") { act(context, e, e.domain, "locate") }
                }
                if (v) ChoiceRow(stringResource(R.string.fan_speed), "mdi:fan", e.attrStr("fan_speed"), e.attr("fan_speed_list").strings) { act(context, e, "vacuum", "set_fan_speed", jo("fan_speed" to it)) }
                e.attrNum("battery_level")?.let { AttrRow(stringResource(R.string.battery), Model.percent(Model.trimNum(it))) }
            }
            "scene" -> Pill(stringResource(R.string.activate), "mdi:palette") { act(context, e, "scene", "turn_on") }
            "script" -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Pill(stringResource(R.string.run), "mdi:play") { act(context, e, "script", "turn_on") }
                if (e.state == "on") Pill(stringResource(R.string.stop), "mdi:stop") { act(context, e, "script", "turn_off") }
            }
            "button", "input_button" -> Pill(stringResource(R.string.press), "mdi:gesture-tap-button", enabled = !off) { act(context, e, e.domain, "press") }
            "counter" -> Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                RoundButton("mdi:minus", stringResource(R.string.decrease)) { act(context, e, "counter", "decrement") }
                RoundButton("mdi:plus", stringResource(R.string.increase)) { act(context, e, "counter", "increment") }
                RoundButton("mdi:restart", stringResource(R.string.reset)) { act(context, e, "counter", "reset") }
            }
            "timer" -> FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                e.attrStr("remaining")?.let { Text(it, style = MaterialTheme.typography.titleMedium, color = CtrlColors.Text) }
                Pill(stringResource(R.string.start), "mdi:play") { act(context, e, "timer", "start") }
                Pill(stringResource(R.string.pause), "mdi:pause") { act(context, e, "timer", "pause") }
                Pill(stringResource(R.string.cancel), "mdi:stop") { act(context, e, "timer", "cancel") }
                Pill(stringResource(R.string.finish), "mdi:check") { act(context, e, "timer", "finish") }
            }
            "update" -> {
                e.attrStr("installed_version")?.let { AttrRow(stringResource(R.string.version), it + (e.attrStr("latest_version")?.takeIf { l -> l != it }?.let { l -> " → $l" } ?: "")) }
                e.attrStr("release_summary")?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted) }
                if (e.state == "on" && e.supported and 1L != 0L) Pill(stringResource(R.string.install), "mdi:package-down") { act(context, e, "update", "install") }
            }
            "input_number", "number" -> {
                val min = (e.attrNum("min") ?: 0.0).toFloat()
                val max = (e.attrNum("max") ?: 100.0).toFloat()
                val step = (e.attrNum("step") ?: 1.0).toFloat()
                val unit = e.attrStr("unit_of_measurement").orEmpty()
                if (e.attrStr("mode") == "box") NumberBox(e, unit) else
                    ValueSlider(null, e.state.toFloatOrNull() ?: min, min..maxOf(max, min + step), step, { Model.trimNum(it.toDouble()) + if (unit.isEmpty()) "" else " $unit" }, !off) {
                        act(context, e, e.domain, "set_value", jo("value" to it))
                    }
            }
            "input_select", "select" -> ChoiceRow(stringResource(R.string.option), "mdi:format-list-bulleted", e.state, e.attr("options").strings, { it }) { act(context, e, e.domain, "select_option", jo("option" to it)) }
            "input_text", "text" -> TextBox(e)
            "input_datetime" -> DateTimeBox(e)
            "camera" -> {
                val pic = rememberPicture("api/camera_proxy/${e.id}", everyMs = 5000)
                Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(20.dp)).background(CtrlColors.Raised).clickable { UiState.detail.value = null; UiState.camera.value = e.id }, contentAlignment = Alignment.Center) {
                    if (pic != null) Image(pic.asImageBitmap(), null, Modifier.fillMaxWidth(), contentScale = ContentScale.Crop) else MdiIcon("mdi:cctv", size = 40.dp, tint = CtrlColors.Muted)
                }
                Pill(stringResource(R.string.live), "mdi:play") { UiState.detail.value = null; UiState.camera.value = e.id }
            }
            "weather" -> WeatherDetails(e)
            else -> {}
        }
    }
}

@Composable
private fun NumberBox(e: Entity, unit: String) {
    val context = LocalContext.current
    var text by remember(e.state) { mutableStateOf(e.state) }
    CtrlTextField(
        value = text, onValueChange = { text = it.take(20) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
        trailingIcon = { Text(unit, style = CtrlType.Data, color = CtrlColors.Muted, modifier = Modifier.padding(end = 12.dp)) },
        keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { text.replace(',', '.').toDoubleOrNull()?.let { act(context, e, e.domain, "set_value", jo("value" to it)) } }),
    )
}

@Composable
private fun TextBox(e: Entity) {
    val context = LocalContext.current
    var text by remember(e.state) { mutableStateOf(e.state) }
    CtrlTextField(
        value = text, onValueChange = { text = it.take((e.attrNum("max") ?: 255.0).toInt()) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
        visualTransformation = if (e.attrStr("mode") == "password") androidx.compose.ui.text.input.PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
        keyboardActions = KeyboardActions(onSend = { act(context, e, e.domain, "set_value", jo("value" to text)) }),
        trailingIcon = { androidx.compose.material3.TextButton(onClick = { act(context, e, e.domain, "set_value", jo("value" to text)) }) { Text(stringResource(R.string.set)) } },
    )
}

@Composable
private fun DateTimeBox(e: Entity) {
    val context = LocalContext.current
    val hasDate = e.attr("has_date").bool == true
    val hasTime = e.attr("has_time").bool == true
    var text by remember(e.state) { mutableStateOf(e.state) }
    CtrlTextField(
        value = text, onValueChange = { text = it.take(25) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.date_and_time)) },
        placeholder = { Text(listOfNotNull(if (hasDate) "2026-01-31" else null, if (hasTime) "12:00:00" else null).joinToString(" ")) },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = {
            val t = text.trim()
            val data = when {
                hasDate && hasTime -> jo("datetime" to t)
                hasDate -> jo("date" to t)
                else -> jo("time" to t)
            }
            act(context, e, "input_datetime", "set_datetime", data)
        }),
    )
}

/** A weather entity: its figures and the forecast (daily, twice daily or hourly). */
@Composable
fun WeatherDetails(e: Entity) {
    val conn = LocalConn.current
    val sup = e.supported
    val kinds = listOfNotNull(if (sup and 1L != 0L) "daily" else null, if (sup and 4L != 0L) "twice_daily" else null, if (sup and 2L != 0L) "hourly" else null)
    var kind by remember(e.id) { mutableStateOf(kinds.firstOrNull() ?: "daily") }
    val forecast by produceState<List<JsonObject>?>(null, e.id, kind, conn) {
        value = runCatching { conn?.serviceResponse("weather", "get_forecasts", e.id, jo("type" to kind)) }.getOrNull()?.get(e.id)?.get("forecast")?.list?.mapNotNull { it as? JsonObject }
            ?: e.attr("forecast").list.mapNotNull { it as? JsonObject }
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MdiIcon("mdi:" + Look.weatherIcon(e.state), size = 56.dp, tint = CtrlColors.AccentText)
            Spacer(Modifier.width(16.dp))
            Text(Model.weatherText(e.state), style = MaterialTheme.typography.titleLarge, color = CtrlColors.Text)
        }
        val tu = e.attrStr("temperature_unit") ?: "°"
        e.attrNum("temperature")?.let { AttrRow(Tr.t(R.string.current_temperature), Model.trimNum(it) + " " + tu) }
        e.attrNum("humidity")?.let { AttrRow(Tr.t(R.string.humidity), Model.percent(Model.trimNum(it))) }
        e.attrNum("pressure")?.let { AttrRow(Tr.t(R.string.pressure), Model.trimNum(it) + " " + (e.attrStr("pressure_unit") ?: "")) }
        e.attrNum("wind_speed")?.let { AttrRow(Tr.t(R.string.wind), Model.trimNum(it) + " " + (e.attrStr("wind_speed_unit") ?: "")) }
        e.attrNum("visibility")?.let { AttrRow(Tr.t(R.string.visibility), Model.trimNum(it) + " " + (e.attrStr("visibility_unit") ?: "")) }
        if (kinds.size > 1) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
            for (k in kinds) Pill(Model.capitalise(k), active = k == kind) { kind = k }
        }
        SectionLabel(Tr.t(R.string.forecast), Modifier.padding(top = 8.dp))
        val list = forecast
        if (list.isNullOrEmpty()) Text(stringResource(R.string.no_forecast), style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted)
        else for (f in list.take(if (kind == "hourly") 24 else 10)) {
            val t = f["datetime"].str?.let { Rest.parseTime(it) }
            Row(Modifier.fillMaxWidth().heightIn(min = 36.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(t?.let { if (kind == "hourly") Fmt.clock(it) else Fmt.day(it) + if (kind == "twice_daily") (if (f["is_daytime"].bool == false) " ☾" else "") else "" } ?: "", style = MaterialTheme.typography.bodyMedium, color = CtrlColors.Text, modifier = Modifier.weight(1f))
                f["condition"].str?.let { MdiIcon("mdi:" + Look.weatherIcon(it), size = 20.dp, tint = CtrlColors.Muted) }
                Spacer(Modifier.width(12.dp))
                Text(listOfNotNull(f["temperature"].num?.let { Model.trimNum(it) + "°" }, f["templow"].num?.let { Model.trimNum(it) + "°" }).joinToString(" / "), style = CtrlType.Data, color = CtrlColors.Text)
            }
        }
    }
}
