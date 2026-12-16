package com.vknxworks.homectrl.ui.dash

import android.content.Context
import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.vknxworks.homectrl.R
import com.vknxworks.homectrl.data.bool
import com.vknxworks.homectrl.data.get
import com.vknxworks.homectrl.data.ha.Bambu
import com.vknxworks.homectrl.data.ha.Calibration
import com.vknxworks.homectrl.data.ha.Call
import com.vknxworks.homectrl.data.ha.Custom
import com.vknxworks.homectrl.data.ha.Entity
import com.vknxworks.homectrl.data.ha.Look
import com.vknxworks.homectrl.data.ha.MapSelection
import com.vknxworks.homectrl.data.ha.Model
import com.vknxworks.homectrl.data.ha.Remotes
import com.vknxworks.homectrl.data.ha.Tr
import com.vknxworks.homectrl.data.ha.Tray
import com.vknxworks.homectrl.data.ha.VacuumMap
import com.vknxworks.homectrl.data.isNull
import com.vknxworks.homectrl.data.jo
import com.vknxworks.homectrl.data.list
import com.vknxworks.homectrl.data.long
import com.vknxworks.homectrl.data.num
import com.vknxworks.homectrl.data.obj
import com.vknxworks.homectrl.data.parseJson
import com.vknxworks.homectrl.data.str
import com.vknxworks.homectrl.data.strings
import com.vknxworks.homectrl.data.text
import com.vknxworks.homectrl.ui.LocalConn
import com.vknxworks.homectrl.ui.LocalEntities
import com.vknxworks.homectrl.ui.UiState
import com.vknxworks.homectrl.ui.components.ChoiceSheet
import com.vknxworks.homectrl.ui.components.CtrlAlertDialog
import com.vknxworks.homectrl.ui.components.CtrlTextField
import com.vknxworks.homectrl.ui.entity.Pill
import com.vknxworks.homectrl.ui.entity.RoundButton
import com.vknxworks.homectrl.ui.entity.ctrlSliderColors
import com.vknxworks.homectrl.ui.errorText
import com.vknxworks.homectrl.ui.icons.MdiIcon
import com.vknxworks.homectrl.ui.openLink
import com.vknxworks.homectrl.ui.rememberPicture
import com.vknxworks.homectrl.ui.theme.CtrlColors
import com.vknxworks.homectrl.ui.theme.CtrlType
import com.vknxworks.homectrl.ui.theme.LocalCtrlColors
import com.vknxworks.homectrl.ui.toast
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.time.OffsetDateTime
import kotlin.math.abs
import kotlin.math.roundToInt

/** The custom cards HomeCtrl draws itself (the same ones as HomeCtrl for Linux). */
@Composable
fun CustomCard(cfg: JsonElement, modifier: Modifier = Modifier) {
    when (val k = Custom.kind(cfg)) {
        "ccwgtv-remote-card" -> CcwRemoteCard(cfg, modifier)
        "android-tv-card", "universal-remote-card" -> UniversalRemoteCard(cfg, modifier)
        "xiaomi-vacuum-map-card", "dreame-vacuum-card" -> VacuumMapCard(cfg, modifier)
        else -> if (k != null && k.startsWith("ha-bambulab-")) BambuCard(cfg, k.removePrefix("ha-bambulab-"), modifier) else UnknownCard(cfg, modifier)
    }
}

/** Calls a service the way a card's perform-action does (errors shown). */
fun perform(context: Context, nav: DashNav, call: Call?) {
    call ?: return
    Actions.run(context, nav, jo("action" to "perform-action", "perform_action" to call.service, "data" to call.data), null)
}

fun Color.Companion.hex(s: String?, fallback: Color = Color.Gray): Color = Custom.rgba(s)?.let { Color(it[0], it[1], it[2], it[3]) } ?: fallback

private fun DrawScope.rounded(c: Color, x: Float, y: Float, w: Float, h: Float, r: Float) =
    drawRoundRect(c, Offset(x, y), Size(w, h), CornerRadius(minOf(r, w / 2, h / 2)))

// ---------------------------------------------------------------- Chromecast with Google TV remote

@Composable
fun CcwRemoteCard(cfg: JsonElement, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val nav = LocalDashNav.current
    val dark = LocalCtrlColors.current.isDark
    val haptics = LocalHapticFeedback.current
    val scale = (cfg["scale"].num ?: 0.87).coerceIn(0.5, 1.5)
    val bw = 216.0 * scale
    val (bh, spots) = remember(bw) { Remotes.ccwSpots(bw) }
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        cfg["title"].str?.takeIf { it.isNotEmpty() }?.let { Text(it, style = MaterialTheme.typography.titleMedium, color = CtrlColors.Text) }
        Box(Modifier.size(bw.dp, bh.dp)) {
            Canvas(Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val body = if (dark) Color(0xFF292A2E) else Color(0xFFEEEEEE)
                val line = if (dark) Color(0xFF4D4F54) else Color(0xFFCCCCCC)
                rounded(body, 0f, 0f, w, h, w * 11f / 24f)
                val cx = w / 2
                val dy = h / 2 - h * 7f / 20f
                val dr = w * 9f / 20f
                drawCircle(line, dr, Offset(cx, dy), style = Stroke(2.dp.toPx()))
                drawCircle(line, dr / 3, Offset(cx, dy), style = Stroke(2.dp.toPx()))
                val yo = h / 2 + h * 11f / 50f
                drawRoundRect(line, Offset(cx - w * 43f / 120f, yo), Size(w * 43f / 60f, h * 13f / 200f), CornerRadius(w / 6), style = Stroke(2.dp.toPx()))
            }
            for (s in spots) {
                val a = cfg[s.name]
                val mapped = a is JsonObject
                val shape = if (s.kind.startsWith("vol")) RoundedCornerShape(50) else CircleShape
                val bg = when {
                    s.kind == "dpad" -> Color.Transparent
                    s.kind == "assistant" -> if (dark) Color(0xFF3C4043) else Color.White
                    else -> if (dark) Color(0xFF3C4043) else Color.White
                }
                Box(
                    Modifier.offset((s.x - s.w / 2).dp, (s.y - s.h / 2).dp).size(s.w.dp, s.h.dp).clip(shape).background(bg)
                        .clickable(enabled = mapped) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            perform(context, nav, Remotes.ccwCall(a))
                        }
                        .semantics { contentDescription = s.name.replace('_', ' ') },
                    contentAlignment = Alignment.Center,
                ) {
                    MdiIcon(s.icon, size = (minOf(s.h, s.w) * if (s.kind == "dpad") 0.75 else 0.5).dp, tint = if (!mapped) CtrlColors.Inactive else if (s.kind == "assistant") Color(0xFF4285F4) else CtrlColors.Text)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- universal remote

private class RemoteCtx(val r: Remotes.Config, val context: Context, val nav: DashNav, val ask: (String) -> Unit, val tick: () -> Unit) {
    fun run(a: JsonElement, held: Boolean) {
        when (val kind = a["action"].str ?: "none") {
            "key" -> perform(context, nav, r.key(a["key"].str.orEmpty(), held))
            "source" -> perform(context, nav, r.source(a["source"].str.orEmpty()))
            "keyboard", "textbox", "search" -> ask(kind)
            "repeat", "none" -> {}
            else -> Actions.run(context, nav, r.withTarget(a), r.remoteId)
        }
    }
}

@Composable
fun UniversalRemoteCard(cfg: JsonElement, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val nav = LocalDashNav.current
    val haptics = LocalHapticFeedback.current
    val r = remember(cfg) { Remotes.Config.of(cfg) }
    var asking by remember { mutableStateOf<String?>(null) }
    val rc = RemoteCtx(r, context, nav, { asking = it }, { if (r.haptics) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove) })
    CardBox(modifier, padding = 12) {
        cfg["title"].str?.takeIf { it.isNotEmpty() }?.let { Text(it, style = MaterialTheme.typography.titleMedium, color = CtrlColors.Text, modifier = Modifier.padding(bottom = 8.dp)) }
        val rows = cfg["rows"].list.ifEmpty { Remotes.DEFAULT_ROWS }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { for (row in rows) RemoteGroup(rc, row, column = false) }
    }
    asking?.let { kind ->
        var text by remember { mutableStateOf("") }
        CtrlAlertDialog(
            onDismissRequest = { asking = null },
            title = { Text(stringResource(if (kind == "search") R.string.search else R.string.type_on_tv), style = MaterialTheme.typography.titleLarge) },
            text = { CtrlTextField(text, { text = it }, singleLine = true, modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send), keyboardActions = KeyboardActions(onSend = { asking = null; r.type(kind, text).forEach { perform(context, nav, it) } })) },
            confirmButton = { TextButton(onClick = { asking = null; if (text.isNotEmpty()) r.type(kind, text).forEach { perform(context, nav, it) } }) { Text(stringResource(if (kind == "search") R.string.search else R.string.send)) } },
            dismissButton = { TextButton(onClick = { asking = null }) { Text(stringResource(R.string.cancel), color = CtrlColors.Text) } },
        )
    }
}

@Composable
private fun RemoteGroup(rc: RemoteCtx, row: JsonElement, column: Boolean) {
    val items: List<JsonElement> = when (row) {
        is JsonPrimitive -> listOf(row)
        is JsonArray -> row
        else -> emptyList()
    }
    val content: @Composable (Modifier) -> Unit = { m ->
        for (it in items) {
            Box(m, contentAlignment = Alignment.Center) {
                when (it) {
                    is JsonArray -> RemoteGroup(rc, it, !column)
                    is JsonPrimitive -> {
                        val name = it.content
                        val ws = remoteElements(name)
                        val list = if (column && name == "volume_buttons") ws.reversed() else ws
                        if (list.size == 1) RemoteElement(rc, list[0]) else {
                            if (column) Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) { for (n in list) RemoteElement(rc, n) }
                            else Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { for (n in list) RemoteElement(rc, n) }
                        }
                    }
                    else -> {}
                }
            }
        }
    }
    if (column) Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.CenterHorizontally) { content(Modifier.fillMaxWidth()) }
    else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) { content(Modifier.weight(1f)) }
}

/** The pieces one element name stands for (volume_buttons is three buttons, a pad is its 3 × 3). */
private fun remoteElements(name: String): List<String> = when (name) {
    "volume_buttons" -> listOf("volume_down", "volume_mute", "volume_up")
    else -> listOf(name)
}

private val PADS = mapOf(
    "navigation_buttons" to listOf("", "up", "", "left", "center", "right", "", "down", ""),
    "dpad" to listOf("", "up", "", "left", "center", "right", "", "down", ""),
    "numpad" to listOf("n1", "n2", "n3", "n4", "n5", "n6", "n7", "n8", "n9"),
    "dialpad" to listOf("n7", "n8", "n9", "n4", "n5", "n6", "n1", "n2", "n3"),
    "xpad" to listOf("", "y", "", "x", "", "b", "", "a", ""),
    "npad" to listOf("", "x", "", "y", "", "a", "", "b", ""),
)

@Composable
private fun RemoteElement(rc: RemoteCtx, name: String) {
    PADS[name]?.let { names ->
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for (row in names.chunked(3)) Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (n in row) Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { if (n.isNotEmpty()) RemoteButton(rc, rc.r.element(n), n) }
            }
        }
        return
    }
    val el = rc.r.element(name)
    when (el["type"].str ?: "button") {
        "slider" -> RemoteSlider(rc, el)
        "touchpad", "dragpad" -> RemoteTouchpad(rc, el)
        "circlepad" -> RemoteCirclepad(rc, el)
        else -> RemoteButton(rc, el, name)
    }
}

/** Tap, hold (repeating or held) and double tap of a remote element. */
@Composable
private fun Modifier.remoteGestures(rc: RemoteCtx, el: JsonElement): Modifier {
    val scope = rememberCoroutineScope()
    val tap = el["tap_action"]
    val hold = el["hold_action"]
    val double = el["double_tap_action"]
    return this.pointerInput(el) {
        var held = false
        detectTapGestures(
            onPress = {
                held = false
                val job: Job = scope.launch {
                    delay(rc.r.holdTime)
                    held = true
                    rc.tick()
                    when {
                        hold["action"].str == "repeat" -> while (true) {
                            rc.run(tap, false)
                            delay(maxOf(50L, rc.r.repeatDelay))
                        }
                        hold is JsonObject -> rc.run(hold, true)
                        tap["action"].str == "key" -> rc.run(tap, true)
                    }
                }
                tryAwaitRelease()
                job.cancel()
            },
            onTap = { if (!held) { rc.tick(); rc.run(tap, false) } },
            onDoubleTap = if (double is JsonObject) ({ rc.tick(); rc.run(double, false) }) else null,
        )
    }
}

@Composable
private fun RemoteButton(rc: RemoteCtx, el: JsonElement, name: String) {
    val icon = el["icon"].str?.takeIf { it.isNotEmpty() }?.let { Look.mdi(it) }
    val colour = mapOf("red" to Color(0xFFF44336), "green" to Color(0xFF4CAF50), "yellow" to Color(0xFFFFEB3B), "blue" to Color(0xFF2196F3))[name]
    val tip = (el["label"].str ?: name).replace('_', ' ')
    Box(
        Modifier.size(48.dp).clip(CircleShape).background(colour ?: CtrlColors.Raised).remoteGestures(rc, el).semantics { contentDescription = tip },
        contentAlignment = Alignment.Center,
    ) {
        when {
            icon != null -> MdiIcon(icon, size = 24.dp, tint = CtrlColors.Text)
            colour == null -> Text(el["label"].str ?: name, style = MaterialTheme.typography.labelLarge, color = CtrlColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun RemoteTouchpad(rc: RemoteCtx, el: JsonElement) {
    fun dirAction(dir: String): JsonElement = el[dir]["tap_action"].takeIf { it is JsonObject } ?: rc.r.element(dir)["tap_action"] ?: JsonNull
    Box(
        Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(24.dp)).background(CtrlColors.Raised)
            .pointerInput(el) {
                var moved = false
                var total = Offset.Zero
                detectDragGestures(onDragStart = { moved = false; total = Offset.Zero }) { ch, d ->
                    ch.consume()
                    total += d
                    if (!moved && maxOf(abs(total.x), abs(total.y)) >= 16.dp.toPx()) {
                        moved = true
                        val dir = if (abs(total.x) > abs(total.y)) (if (total.x > 0) "right" else "left") else (if (total.y > 0) "down" else "up")
                        rc.tick()
                        rc.run(dirAction(dir), false)
                    }
                }
            }
            .remoteGestures(rc, el),
        contentAlignment = Alignment.Center,
    ) { Text(stringResource(R.string.touchpad_hint), style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted) }
}

@Composable
private fun RemoteCirclepad(rc: RemoteCtx, el: JsonElement) {
    Box(Modifier.size(192.dp).clip(CircleShape).background(CtrlColors.Raised)) {
        for ((dir, align, icon) in listOf(Triple("up", Alignment.TopCenter, "mdi:chevron-up"), Triple("left", Alignment.CenterStart, "mdi:chevron-left"), Triple("right", Alignment.CenterEnd, "mdi:chevron-right"), Triple("down", Alignment.BottomCenter, "mdi:chevron-down"))) {
            val d = el[dir].takeIf { it is JsonObject } ?: rc.r.element(dir)
            Box(Modifier.align(align).size(64.dp).clip(CircleShape).remoteGestures(rc, d).semantics { contentDescription = dir }, contentAlignment = Alignment.Center) {
                MdiIcon(Look.mdi(d["icon"].str ?: icon) ?: icon, size = 28.dp, tint = CtrlColors.Text)
            }
        }
        val c = if (el["tap_action"] is JsonObject) el else JsonObject(el.obj.orEmpty() + ("tap_action" to jo("action" to "key", "key" to "DPAD_CENTER")))
        Box(Modifier.align(Alignment.Center).size(64.dp).clip(CircleShape).background(CtrlColors.Surface).remoteGestures(rc, c).semantics { contentDescription = "center" })
    }
}

@Composable
private fun RemoteSlider(rc: RemoteCtx, el: JsonElement) {
    val id = el["entity_id"].str ?: rc.r.mediaPlayerId
    val e = com.vknxworks.homectrl.ui.rememberEntity(id)
    val lo = el["range"][0].num ?: 0.0
    val hi = el["range"][1].num ?: 1.0
    val attr = el["value_attribute"].str ?: "volume_level"
    val v = e?.let { if (attr == "state") it.state.toDoubleOrNull() else it.attrNum(attr) } ?: lo
    var drag by remember { mutableStateOf<Float?>(null) }
    Slider(
        value = drag ?: v.toFloat(), onValueChange = { drag = it },
        onValueChangeFinished = {
            val x = drag?.toDouble() ?: return@Slider
            drag = null
            val a = el["tap_action"]
            if (a is JsonObject && a["action"].str != "none" && a["perform_action"].str != "media_player.volume_set") Remotes.sliderAction(a, x)?.let { rc.run(it, false) }
            else perform(rc.context, rc.nav, Call("media_player.volume_set", jo("entity_id" to id, "volume_level" to Math.round(x * 100) / 100.0)))
        },
        valueRange = lo.toFloat()..hi.toFloat(), colors = ctrlSliderColors(), modifier = Modifier.fillMaxWidth(),
    )
}

// ---------------------------------------------------------------- vacuum map

object VacuumPlatforms {
    @Volatile private var all: JsonElement? = null
    fun get(context: Context): JsonElement = all ?: (runCatching { parseJson(context.assets.open("vacuum-platforms.json").bufferedReader().readText()) }.getOrNull() ?: JsonNull).also { all = it }
}

@Composable
fun VacuumMapCard(cfg: JsonElement, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val nav = LocalDashNav.current
    val conn = LocalConn.current
    val haptics = LocalHapticFeedback.current
    val ents = LocalEntities.current.value
    val vac = cfg["entity"].str
    if (vac == null) {
        CardBox(modifier) { Text(stringResource(R.string.vac_needs_entity), style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted) }
        return
    }
    val plat = remember(cfg) { VacuumMap.platform(VacuumPlatforms.get(context), cfg["vacuum_platform"].str) }
    val camId = cfg["map_source"]["camera"].str
    val cam = camId?.let { ents[it] }
    val calib = remember(cfg, cam?.attrs?.get("calibration_points"), cfg["calibration_source"]["entity"].str?.let { ents[it] }) {
        val cs = cfg["calibration_source"]
        val pts = when {
            cs["calibration_points"] is JsonArray -> cs["calibration_points"]
            cs["entity"].str != null && cs["attribute"].str != null -> conn?.entity(cs["entity"].str!!)?.attr(cs["attribute"].str!!) ?: JsonNull
            cs["entity"].str != null -> conn?.entity(cs["entity"].str!!)?.state?.let { parseJson(it) } ?: JsonNull
            else -> cam?.attr("calibration_points")?.takeIf { it is JsonArray } ?: plat["calibration_points"]
        }
        Calibration.of(pts)
    }
    val modes = remember(cfg, plat, cam?.attrs?.get("rooms")) { VacuumMap.modes(cfg, plat, cam) }
    var mode by remember { mutableStateOf(0) }
    var repeats by remember { mutableStateOf(1) }
    var sel by remember { mutableStateOf(MapSelection()) }
    var drawing by remember { mutableStateOf<Pair<Offset, Offset>?>(null) }
    var picking by remember { mutableStateOf(false) }
    val pic = rememberPicture(camId?.let { "api/camera_proxy/$it" } ?: cfg["map_source"]["image"].str, everyMs = if (camId != null) maxOf(1L, cfg["map_refresh"].long ?: 5) * 1000 else 0)
    val m = modes.getOrNull(mode)
    val accent = Color(0xFF4DCCE6)
    val labelPaint = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER } }
    val textColour = CtrlColors.Text
    val density = LocalDensity.current
    CardBox(modifier, padding = 12) {
        cfg["title"].str?.takeIf { it.isNotEmpty() }?.let { Text(it, style = MaterialTheme.typography.titleMedium, color = CtrlColors.Text, modifier = Modifier.padding(bottom = 8.dp)) }
        val ratio = pic?.let { it.width.toFloat() / it.height } ?: (4f / 3f)
        Box(Modifier.fillMaxWidth().aspectRatio(ratio).clip(RoundedCornerShape(14.dp)).background(CtrlColors.Raised)) {
            if (pic != null) Image(pic.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
            if (pic != null && calib != null && m != null) {
                val iw = pic.width.toDouble()
                val ih = pic.height.toDouble()
                Canvas(
                    Modifier.fillMaxSize()
                        .pointerInput(m, calib, iw, ih) {
                            fun toVac(o: Offset) = calib.vac(o.x * iw / size.width, o.y * ih / size.height)
                            detectTapGestures { o ->
                                val (vx, vy) = toVac(o)
                                sel = when (m.selection) {
                                    "ROOM", "PREDEFINED_RECTANGLE", "PREDEFINED_POINT" -> {
                                        val hit = m.predefined.indexOfFirst { p ->
                                            p["position"].list.takeIf { it.size >= 2 }?.let { pos -> return@indexOfFirst Math.hypot((pos[0].num ?: Double.MAX_VALUE) - vx, (pos[1].num ?: Double.MAX_VALUE) - vy) < 500 }
                                            p["zones"][0].list.mapNotNull { it.num }.takeIf { it.size >= 4 }?.let { v -> return@indexOfFirst vx in minOf(v[0], v[2])..maxOf(v[0], v[2]) && vy in minOf(v[1], v[3])..maxOf(v[1], v[3]) }
                                            VacuumMap.pointIn(VacuumMap.outline(p), vx, vy)
                                        }
                                        if (hit < 0) sel else {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            if (hit in sel.picked) sel.copy(picked = sel.picked - hit) else if (sel.picked.size < m.maxSelections) sel.copy(picked = sel.picked + hit) else sel
                                        }
                                    }
                                    "MANUAL_RECTANGLE" -> sel.copy(zones = sel.zones.filterNot { z -> vx in minOf(z[0], z[2])..maxOf(z[0], z[2]) && vy in minOf(z[1], z[3])..maxOf(z[1], z[3]) })
                                    "MANUAL_POINT" -> sel.copy(points = listOf(vx to vy))
                                    "MANUAL_PATH" -> if (sel.points.size < m.maxSelections) sel.copy(points = sel.points + (vx to vy)) else sel
                                    else -> sel
                                }
                            }
                        }
                        .pointerInput(m, calib, iw, ih) {
                            if (m.selection != "MANUAL_RECTANGLE") return@pointerInput
                            fun toVac(o: Offset) = calib.vac(o.x * iw / size.width, o.y * ih / size.height)
                            detectDragGestures(
                                onDragStart = { drawing = it to it },
                                onDragEnd = {
                                    drawing?.let { (a, b) ->
                                        if (sel.zones.size < m.maxSelections) {
                                            val p = toVac(a)
                                            val q = toVac(b)
                                            sel = sel.copy(zones = sel.zones + doubleArrayOf(p.first, p.second, q.first, q.second))
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                    }
                                    drawing = null
                                },
                                onDragCancel = { drawing = null },
                            ) { ch, d -> ch.consume(); drawing = drawing?.let { it.first to (it.second + d) } }
                        },
                ) {
                    fun px(x: Double, y: Double): Offset {
                        val (mx, my) = calib.map(x, y)
                        return Offset((mx * size.width / iw).toFloat(), (my * size.height / ih).toFloat())
                    }
                    labelPaint.textSize = with(density) { 11.dp.toPx() }
                    for ((i, p) in m.predefined.withIndex()) {
                        val picked = i in sel.picked
                        val poly = if (m.selection == "PREDEFINED_RECTANGLE") p["zones"][0].list.mapNotNull { it.num }.takeIf { it.size >= 4 }?.let { v -> listOf(v[0] to v[1], v[2] to v[1], v[2] to v[3], v[0] to v[3]) }.orEmpty() else VacuumMap.outline(p)
                        val pts = poly.map { (x, y) -> px(x, y) }
                        if (pts.size >= 3) {
                            val path = Path().apply { moveTo(pts[0].x, pts[0].y); pts.drop(1).forEach { lineTo(it.x, it.y) }; close() }
                            if (picked) drawPath(path, accent.copy(alpha = 0.45f))
                            drawPath(path, accent.copy(alpha = if (picked) 1f else 0.5f), style = Stroke(2.dp.toPx(), pathEffect = if (picked) null else PathEffect.dashPathEffect(floatArrayOf(8f, 6f))))
                        }
                        val pos = p["position"].list
                        if (pos.size >= 2 && pos[0].num != null && pos[1].num != null) drawCircle(accent.copy(alpha = if (picked) 1f else 0.5f), 7.dp.toPx(), px(pos[0].num!!, pos[1].num!!))
                        val lx = p["label"]["x"].num ?: p["icon"]["x"].num
                        val ly = p["label"]["y"].num ?: p["icon"]["y"].num
                        val text = p["label"]["text"].str
                        if (lx != null && ly != null && text != null) {
                            val at = px(lx, ly)
                            val tw = labelPaint.measureText(text) + 12.dp.toPx()
                            val th = 18.dp.toPx()
                            rounded(if (picked) accent else Color.Black.copy(alpha = 0.55f), at.x - tw / 2, at.y - th / 2, tw, th, th / 2)
                            labelPaint.color = (if (picked) Color.Black else Color.White).toArgb()
                            drawContext.canvas.nativeCanvas.drawText(text, at.x, at.y + labelPaint.textSize / 3, labelPaint)
                        }
                    }
                    for (z in sel.zones) {
                        val a = px(z[0], z[1])
                        val b = px(z[2], z[3])
                        val tl = Offset(minOf(a.x, b.x), minOf(a.y, b.y))
                        val sz = Size(abs(b.x - a.x), abs(b.y - a.y))
                        drawRect(accent.copy(alpha = 0.3f), tl, sz)
                        drawRect(accent, tl, sz, style = Stroke(2.dp.toPx()))
                    }
                    drawing?.let { (a, b) ->
                        val tl = Offset(minOf(a.x, b.x), minOf(a.y, b.y))
                        val sz = Size(abs(b.x - a.x), abs(b.y - a.y))
                        drawRect(accent.copy(alpha = 0.3f), tl, sz)
                        drawRect(accent, tl, sz, style = Stroke(2.dp.toPx()))
                    }
                    val pts = sel.points.map { (x, y) -> px(x, y) }
                    if (m.selection == "MANUAL_PATH" && pts.size > 1) for (i in 1 until pts.size) drawLine(accent, pts[i - 1], pts[i], 2.dp.toPx())
                    for (p in pts) {
                        drawCircle(Color.White, 8.dp.toPx(), p)
                        drawCircle(accent, 5.dp.toPx(), p)
                    }
                }
            }
        }
        if (calib == null) Text(stringResource(R.string.vac_not_calibrated), style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted, modifier = Modifier.padding(top = 6.dp))
        if (modes.isNotEmpty() && calib != null && m != null) {
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Pill(m.name, m.icon, enabled = modes.size > 1, modifier = Modifier.weight(1f)) { picking = true }
                if (m.repeatsType != "NONE" && m.maxRepeats > 1) Pill("×$repeats") { repeats = if (repeats >= m.maxRepeats) 1 else repeats + 1 }
                RoundButton("mdi:play", stringResource(R.string.start), size = 44.dp, active = true) {
                    val selection = VacuumMap.selectionValue(m, sel, repeats)
                    if (selection.isEmpty()) toast(context, Tr.t(when (m.selection) { "ROOM" -> R.string.vac_tap_rooms; "MANUAL_RECTANGLE" -> R.string.vac_draw_zone; else -> R.string.vac_tap_map }))
                    else perform(context, nav, VacuumMap.serviceCall(m, vac, selection, repeats))
                }
            }
        }
        val e = ents[vac]
        if (e != null) {
            Spacer(Modifier.size(8.dp))
            VacuumIcons(cfg, plat, e)
            Spacer(Modifier.size(8.dp))
            VacuumTiles(cfg, plat, e)
        }
    }
    if (picking) ChoiceSheet(stringResource(R.string.vac_map_mode), modes.mapIndexed { i, x -> i to x.name }, mode, onDismiss = { picking = false }) { i ->
        picking = false
        mode = i
        sel = MapSelection()
    }
    @Suppress("UNUSED_EXPRESSION") textColour
}

@Composable
private fun VacuumIcons(cfg: JsonElement, plat: JsonElement, e: Entity) {
    val context = LocalContext.current
    val nav = LocalDashNav.current
    val conn = LocalConn.current
    val ents = LocalEntities.current.value
    var choose by remember { mutableStateOf<Triple<String, List<String>, (String) -> Unit>?>(null) }
    val buttons = mutableListOf<Triple<String, String, () -> Unit>>()
    val own = cfg["icons"].list.takeIf { it.isNotEmpty() && cfg["append_icons"].bool != true }
    if (own != null) {
        for (ic in own) if (ic["type"].str != "menu") buttons += Triple(ic["icon"].str ?: "mdi:help", ic["tooltip"].str.orEmpty()) { Actions.run(context, nav, ic["tap_action"], e.id) }
    } else {
        val sup = e.supported
        fun svc(s: String) = { perform(context, nav, Call(s, jo("entity_id" to e.id))) }
        val cleaning = e.state == "cleaning" || e.state == "returning"
        if (sup and 8192L != 0L && !cleaning) buttons += Triple("mdi:play", Tr.t(R.string.start), svc("vacuum.start"))
        if (sup and 4L != 0L && cleaning) buttons += Triple("mdi:pause", Tr.t(R.string.pause), svc("vacuum.pause"))
        if (sup and 8L != 0L && cleaning) buttons += Triple("mdi:stop", Tr.t(R.string.stop), svc("vacuum.stop"))
        if (sup and 1024L != 0L) buttons += Triple("mdi:target-variant", Tr.t(R.string.vac_clean_spot), svc("vacuum.clean_spot"))
        if (sup and 512L != 0L) buttons += Triple("mdi:map-marker", Tr.t(R.string.locate), svc("vacuum.locate"))
        if (sup and 16L != 0L && e.state != "docked") buttons += Triple("mdi:home-map-marker", Tr.t(R.string.return_to_base), svc("vacuum.return_to_base"))
        val speeds = e.attr("fan_speed_list").strings
        if (sup and 32L != 0L && speeds.isNotEmpty()) buttons += Triple("mdi:fan", Tr.t(R.string.fan_speed)) {
            choose = Triple(Tr.t(R.string.fan_speed), speeds) { v -> perform(context, nav, Call("vacuum.set_fan_speed", jo("entity_id" to e.id, "fan_speed" to v))) }
        }
        val dev = conn?.meta?.value?.registry?.get(e.id)?.deviceId
        val device = if (dev == null) emptyList() else conn.meta.value.registry.filter { it.value.deviceId == dev }.keys.filter { it.startsWith("select.") }
        for (ic in plat["icons"].list.filter { it["type"].str == "menu" }) {
            val re = ic["unique_id_regex"].str.orEmpty().trimStart('^').trimEnd('$')
            val sel = device.firstOrNull { re.isNotEmpty() && it.contains(re.trimStart('_')) } ?: continue
            val se = ents[sel] ?: continue
            val name = conn?.name(sel) ?: sel
            buttons += Triple(ic["icon_mapping"][se.state].str ?: ic["icon"].str ?: "mdi:menu", name) {
                choose = Triple(name, se.attr("options").strings) { v -> perform(context, nav, Call("select.select_option", jo("entity_id" to sel, "option" to v))) }
            }
        }
    }
    if (buttons.isNotEmpty()) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        for ((icon, tip, f) in buttons) Box(Modifier.size(44.dp).clip(CircleShape).clickable(onClick = f).semantics { contentDescription = tip }, contentAlignment = Alignment.Center) {
            MdiIcon(Look.mdi(icon) ?: "mdi:help-circle-outline", size = 24.dp, tint = CtrlColors.Text)
        }
    }
    choose?.let { (title, opts, f) -> ChoiceSheet(title, opts.map { it to Model.capitalise(it.replace('_', ' ')) }, null, onDismiss = { choose = null }) { choose = null; f(it) } }
}

@Composable
private fun VacuumTiles(cfg: JsonElement, plat: JsonElement, e: Entity) {
    val conn = LocalConn.current
    val ents = LocalEntities.current.value
    val tiles = mutableListOf<Triple<String, String, Pair<String, String>>>()
    fun label(id: String) = when (id) {
        "status" -> Tr.t(R.string.status)
        "battery_level" -> Tr.t(R.string.battery)
        "fan_speed" -> Tr.t(R.string.fan_speed)
        "water_volume" -> Tr.t(R.string.vac_water_volume)
        "mop_pad_humidity" -> Tr.t(R.string.vac_mop_pad)
        "cleaned_area" -> Tr.t(R.string.vac_cleaned_area)
        "cleaning_time" -> Tr.t(R.string.vac_cleaning_time)
        "cleaning_count" -> Tr.t(R.string.vac_cleaning_count)
        "total_cleaned_area" -> Tr.t(R.string.vac_total_area)
        "cleaning_mode" -> Tr.t(R.string.vac_cleaning_mode)
        else -> Model.capitalise(id.replace('_', ' '))
    }
    val custom = cfg["tiles"].list
    if (custom.isEmpty() || cfg["append_tiles"].bool == true) {
        e.attrStr("status")?.let { tiles += Triple(label("status"), "mdi:robot-vacuum", it.replace('_', ' ') to e.id) }
        (e.attrNum("battery_level") ?: e.attrNum("battery"))?.let { tiles += Triple(label("battery_level"), e.attrStr("battery_icon") ?: "mdi:battery", "${Model.trimNum(it)}%" to e.id) }
        e.attrStr("fan_speed")?.let { tiles += Triple(label("fan_speed"), "mdi:fan", it.replace('_', ' ') to e.id) }
        for (t in plat["tiles"]["from_attributes"].list) {
            val a = t["attribute"].str ?: continue
            val v = e.attr(a)
            if (v.isNull) continue
            val unit = t["unit"].str?.let { VacuumMap.unitText(it) }.orEmpty()
            tiles += Triple(label(t["tile_id"].str ?: a), t["icon"].str ?: "mdi:information-outline", (VacuumMap.attrText(v) + if (unit.isEmpty()) "" else " $unit") to e.id)
        }
    }
    for (c in custom) {
        val src = c["entity"].str ?: e.id
        val x = ents[src] ?: continue
        val raw: JsonElement = c["attribute"].str?.let { x.attr(it) } ?: JsonPrimitive(x.state)
        val p = c["precision"].long
        val n = raw.num ?: raw.str?.toDoubleOrNull()
        var text = if (p != null && n != null) "%.${p}f".format(java.util.Locale.ROOT, n * (c["multiplier"].num ?: 1.0)) else VacuumMap.attrText(raw)
        c["unit"].str?.let { text += " " + VacuumMap.unitText(it) }
        tiles += Triple(c["label"].str ?: conn?.name(src) ?: src, c["icon"].str ?: "mdi:information-outline", text to src)
    }
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((l, icon, v) in tiles) {
            Column(Modifier.clip(RoundedCornerShape(12.dp)).background(CtrlColors.Raised).clickable { UiState.detail.value = v.second }.padding(horizontal = 12.dp, vertical = 8.dp)) {
                Text(l, style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MdiIcon(Look.mdi(icon) ?: "mdi:information-outline", size = 18.dp, tint = CtrlColors.Text)
                    Spacer(Modifier.width(6.dp))
                    Text(v.first, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium), color = CtrlColors.Text)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Bambu Lab

@Composable
fun BambuCard(cfg: JsonElement, kind: String, modifier: Modifier = Modifier) {
    when (kind) {
        "print_status-card" -> BambuStatus(cfg, modifier)
        "print_control-card" -> BambuControl(cfg, modifier)
        "ams-card" -> BambuAms(cfg, 0, modifier)
        "ams-graphic-card" -> BambuAms(cfg, 1, modifier)
        "ams-gauge-card" -> BambuAms(cfg, 2, modifier)
        "spool-card" -> BambuSpool(cfg, modifier)
        "error-card" -> BambuErrors(cfg, modifier)
        "skip_objects-card" -> BambuSkipCard(cfg, modifier)
        "filament-inventory-card" -> BambuInventory(cfg, modifier)
        else -> UnknownCard(cfg, modifier)
    }
}

@Composable
private fun Unavailable(text: Int, modifier: Modifier) {
    CardBox(modifier) { Text(stringResource(text), style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted) }
}

/** The printer's (or AMS's) entities, as the card finds them by device. */
@Composable
private fun rememberBambu(id: String?, printer: Boolean, keys: List<String>): Pair<String, Map<String, String>>? {
    val conn = LocalConn.current ?: return null
    val meta by conn.meta.collectAsState()
    val ents = LocalEntities.current.value
    val dev = Bambu.device(meta, id, printer) ?: return null
    return dev to remember(meta, ents.size, dev) { Bambu.entities(meta, ents, dev, keys) }
}

@Composable
private fun av(ents: Map<String, String>, key: String): Entity? = ents[key]?.let { LocalEntities.current.value[it] }?.takeIf { !it.unavailable }

@Composable
private fun Chip(text: String, icon: String? = null, tint: Color = CtrlColors.Text, bg: Color = Color.Black.copy(alpha = 0.55f), onClick: (() -> Unit)? = null) {
    Row(
        Modifier.clip(RoundedCornerShape(10.dp)).background(bg).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(horizontal = 6.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) MdiIcon(Look.mdi(icon) ?: icon, size = 16.dp, tint = tint)
        if (text.isNotEmpty()) {
            if (icon != null) Spacer(Modifier.width(3.dp))
            Text(text, style = MaterialTheme.typography.labelMedium, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

private fun words(e: Entity) = Model.capitalise(Model.stateText(e).replace('_', ' '))

private fun endTime(status: Entity?, end: Entity?): String? {
    if (status?.state != "running" || end == null) return null
    return runCatching { OffsetDateTime.parse(end.state).atZoneSameInstant(com.vknxworks.homectrl.data.ha.Fmt.zone()).let { "%02d:%02d".format(it.hour, it.minute) } }.getOrNull()
}

@Composable
fun BambuStatus(cfg: JsonElement, modifier: Modifier = Modifier) {
    val conn = LocalConn.current
    val found = rememberBambu(cfg["printer"].str, true, Bambu.PRINTER_KEYS)
    if (found == null) {
        Unavailable(R.string.bambu_printer_na, modifier)
        return
    }
    val (dev, base) = found
    val ents = base.toMutableMap()
    for ((key, opt) in listOf("chamber_temp" to "custom_temperature", "humidity" to "custom_humidity", "chamber_light" to "custom_light", "power" to "custom_power", "camera" to "custom_camera", "second_light" to "custom_light_2", "power_usage" to "custom_power_usage")) {
        cfg[opt].str?.takeIf { it.isNotEmpty() && conn?.entity(it) != null }?.let { ents[key] = it }
    }
    when (cfg["style"].str ?: "graphic") {
        "simple" -> BambuSimple(cfg, dev, ents, modifier)
        "minimal" -> BambuMinimal(cfg, ents, modifier)
        else -> BambuGraphic(cfg, conn?.meta?.value?.let { Bambu.modelOf(it, dev) }.orEmpty(), ents, modifier)
    }
}

@Composable
private fun BambuGraphic(cfg: JsonElement, model: String, ents: Map<String, String>, modifier: Modifier) {
    val context = LocalContext.current
    val nav = LocalDashNav.current
    val dark = LocalCtrlColors.current.isDark
    val open = Bambu.openFrame(model)
    CardBox(modifier, padding = 8) {
        BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(if (open) 1f else 1f / 1.12f)) {
            val w = maxWidth
            val h = maxHeight
            Canvas(Modifier.fillMaxSize()) { drawPrinter(open, dark) }
            for ((key, pos) in Bambu.layout(model)) {
                val e = av(ents, key) ?: continue
                if (!partShown(key, e, cfg, av(ents, "print_status"), av(ents, "end_time"))) continue
                val (x, y, hp) = Triple(pos[0], pos[1], pos[2])
                if (hp > 0) {
                    val side = h * (hp / 100).toFloat()
                    Box(Modifier.offset(w * (x / 100).toFloat() - side / 2, h * (y / 100).toFloat() - side / 2).size(side)) { PrinterPart(key, e, ents) }
                } else {
                    // Centred on its spot, kept inside the picture.
                    Box(Modifier.fillMaxSize()) {
                        Box(Modifier.align(BiasAlignment(((x / 100) * 2 - 1).toFloat(), ((y / 100) * 2 - 1).toFloat()))) { PrinterPart(key, e, ents) }
                    }
                }
            }
        }
    }
    @Suppress("UNUSED_EXPRESSION") context
    @Suppress("UNUSED_EXPRESSION") nav
}

private fun partShown(key: String, e: Entity, cfg: JsonElement, status: Entity?, end: Entity?): Boolean = when (key) {
    "print_progress" -> e.state.toDoubleOrNull() != null
    "remaining_time" -> Bambu.asMinutes(e) != null
    "end_time" -> cfg["show_end_time"].bool != false && endTime(status, end) != null
    "chamber_fan_speed", "aux_fan_speed", "nozzle_temp", "bed_temp", "chamber_temp", "chamber_light", "second_light", "humidity", "power", "power_usage", "door_open", "cover_image", "stage" -> true
    else -> false
}

/** One thing on the printer picture: a temperature, the progress, a light, the print's cover image, … */
@Composable
private fun PrinterPart(key: String, e: Entity, ents: Map<String, String>) {
    val context = LocalContext.current
    when (key) {
        "print_progress" -> Chip("${e.state.toDoubleOrNull()?.roundToInt() ?: 0}%")
        "remaining_time" -> Chip(Bambu.minutesText(Bambu.asMinutes(e) ?: 0.0))
        "end_time" -> Chip(endTime(av(ents, "print_status"), e).orEmpty())
        "chamber_fan_speed", "aux_fan_speed" -> Chip("${e.state}%", "mdi:fan", tint = if (e.state != "0") Color(0xFF4DCCE6) else Color.White) { UiState.detail.value = ents[key.removeSuffix("_speed")] ?: e.id }
        "nozzle_temp", "bed_temp", "chamber_temp" -> {
            val target = when (key) { "nozzle_temp" -> av(ents, "target_nozzle_temp"); "bed_temp" -> av(ents, "target_bed_temp"); else -> null }
            val hot = (target?.state?.toDoubleOrNull() ?: 0.0) != 0.0
            val click = when (key) { "nozzle_temp" -> ents["target_nozzle_temperature"]; "bed_temp" -> ents["target_bed_temperature"]; else -> null } ?: e.id
            Chip(e.state.toDoubleOrNull()?.let { "${it.roundToInt()}°" }.orEmpty(), bg = if (hot) Color(0xCCFF6F22) else Color.Black.copy(alpha = 0.55f)) { UiState.detail.value = click }
        }
        "chamber_light", "second_light" -> Chip("", if (key == "chamber_light") "mdi:lightbulb-outline" else "mdi:lamp", tint = if (e.state == "on") Color(0xFFFFC107) else Color.White) { Actions.toggle(context, e.id) }
        "humidity" -> Chip(Model.stateText(e), "mdi:water-percent") { UiState.detail.value = e.id }
        "power" -> Chip("", "mdi:power", tint = if (e.state == "on") Color(0xFF4CAF50) else Color(0xFFF44336)) { UiState.detail.value = e.id }
        "power_usage" -> Chip(Model.stateText(e), "mdi:flash") { UiState.detail.value = e.id }
        "door_open" -> Chip("", if (e.state == "on" || e.state == "open") "mdi:door-open" else "mdi:door-closed") { UiState.detail.value = e.id }
        "cover_image" -> {
            val pic = rememberPicture(e.attrStr("entity_picture"))
            if (pic != null) Image(pic.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        }
        "stage" -> Chip(words(e))
    }
}

private fun BiasAlignment(h: Float, v: Float) = androidx.compose.ui.BiasAlignment(h.coerceIn(-1f, 1f), v.coerceIn(-1f, 1f))

private fun DrawScope.drawPrinter(open: Boolean, dark: Boolean) {
    val body = if (dark) Color(0xFF33363B) else Color(0xFFD4D6DB)
    val inner = if (dark) Color(0xFF0F0F12) else Color(0xFFEDEFF2)
    val line = if (dark) Color(0xFF6B6E75) else Color(0xFF8C8F94)
    val w = size.width
    val h = size.height
    val s = minOf(w, h)
    if (open) {
        rounded(body, w * 0.08f, h * 0.86f, w * 0.84f, h * 0.1f, s * 0.03f)
        rounded(body, w * 0.1f, h * 0.14f, w * 0.06f, h * 0.74f, s * 0.02f)
        rounded(body, w * 0.1f, h * 0.14f, w * 0.8f, h * 0.05f, s * 0.02f)
    } else {
        rounded(body, w * 0.04f, h * 0.02f, w * 0.92f, h * 0.94f, s * 0.05f)
        rounded(inner, w * 0.1f, h * 0.18f, w * 0.8f, h * 0.72f, s * 0.025f)
        rounded(Color(0xFF050508), w * 0.16f, h * 0.03f, w * 0.26f, h * 0.12f, s * 0.02f)
    }
    val lw = maxOf(1f, s * 0.008f)
    for (x in listOf(0.2f, 0.8f)) drawLine(line, Offset(w * x, h * 0.2f), Offset(w * x, h * 0.86f), lw)
    drawLine(line, Offset(w * 0.14f, h * 0.27f), Offset(w * 0.86f, h * 0.27f), lw)
    rounded(line, w * 0.44f, h * 0.235f, w * 0.12f, h * 0.08f, s * 0.015f)
    rounded(line, w * 0.16f, h * 0.83f, w * 0.68f, h * 0.025f, s * 0.01f)
}

@Composable
private fun progressTexts(cfg: JsonElement, ents: Map<String, String>): Triple<Float, String, String> {
    val pct = av(ents, "print_progress")?.state?.toDoubleOrNull() ?: 0.0
    var left = "${pct.roundToInt()}%"
    val a = av(ents, "current_layer")
    val b = av(ents, "total_layers")
    if (a != null && b != null) left += " · ${a.state}/${b.state}"
    var right = av(ents, "remaining_time")?.let { Bambu.asMinutes(it) }?.let { "-${Bambu.minutesText(it)}" }.orEmpty()
    if (cfg["show_end_time"].bool != false) endTime(av(ents, "print_status"), av(ents, "end_time"))?.let { right = "$right ($it)" }
    return Triple((pct / 100).toFloat(), left, right)
}

@Composable
private fun BambuProgress(frac: Float) = LinearProgressIndicator(progress = { frac.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)), color = CtrlColors.AccentText, trackColor = CtrlColors.ProgressTrack, drawStopIndicator = {})

@Composable
private fun BambuSimple(cfg: JsonElement, dev: String, ents: Map<String, String>, modifier: Modifier) {
    CardBox(modifier, padding = 12) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val cover = av(ents, "cover_image")
                val camId = (ents["camera"] ?: ents["p1p_camera"])?.takeIf { av(ents, if (ents["camera"] != null) "camera" else "p1p_camera") != null }
                val pic = if (cover != null) rememberPicture(cover.attrStr("entity_picture")) else rememberPicture(camId?.let { "api/camera_proxy/$it" }, everyMs = 5000)
                Box(Modifier.fillMaxWidth().aspectRatio(1.25f).clip(RoundedCornerShape(12.dp)).background(CtrlColors.Raised)) {
                    if (pic != null) Image(pic.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                }
                val (frac, l, r) = progressTexts(cfg, ents)
                BambuProgress(frac)
                Row { Text(l, style = CtrlType.Data, color = CtrlColors.Muted, modifier = Modifier.weight(1f)); Text(r, style = CtrlType.Data, color = CtrlColors.Muted) }
            }
            Column(Modifier.width(86.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                @Composable
                fun temp(k: String) = av(ents, k)?.state?.toDoubleOrNull()?.let { "${it.roundToInt()}°C" }
                SideRow("mdi:printer-3d-nozzle", temp("target_nozzle_temp"), temp("nozzle_temp") ?: "—", ents["target_nozzle_temperature"] ?: ents["nozzle_temp"])
                SideRow("mdi:radiator", temp("target_bed_temp"), temp("bed_temp") ?: "—", ents["target_bed_temperature"] ?: ents["bed_temp"])
                SideRow("mdi:speedometer", null, (av(ents, "printing_speed") ?: av(ents, "speed_profile"))?.let { words(it) }.orEmpty(), ents["printing_speed"])
                SideRow("mdi:fan", null, av(ents, "cooling_fan_speed")?.let { "${it.state}%" } ?: "—", ents["cooling_fan"])
            }
        }
        if (cfg["hide_controls"].bool != true) {
            Spacer(Modifier.size(10.dp))
            BambuButtons(dev, ents, light = true)
        }
    }
}

@Composable
private fun SideRow(icon: String, target: String?, value: String, click: String?) {
    Column(Modifier.clip(RoundedCornerShape(8.dp)).clickable(enabled = click != null) { UiState.detail.value = click }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MdiIcon(icon, size = 14.dp, tint = CtrlColors.Muted)
            if (target != null) { Spacer(Modifier.width(4.dp)); Text(target, style = CtrlType.Data, color = CtrlColors.Muted) }
        }
        Text(value, style = MaterialTheme.typography.titleSmall, color = CtrlColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun BambuMinimal(cfg: JsonElement, ents: Map<String, String>, modifier: Modifier) {
    CardBox(modifier.clickable(enabled = ents["print_progress"] != null) { UiState.detail.value = ents["print_progress"] }, padding = 12) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val cover = if (cfg["show_cover"].bool != false) av(ents, "cover_image") else null
            val coverPic = rememberPicture(cover?.attrStr("entity_picture"))
            val camId = if (cfg["show_camera_feed"].bool == true) ents["camera"] ?: ents["p1p_camera"] else null
            val camPic = rememberPicture(camId?.let { "api/camera_proxy/$it" }, everyMs = 5000)
            val coverBox = @Composable { if (cfg["show_cover"].bool != false) Box(Modifier.size(56.dp).clip(RoundedCornerShape(10.dp)).background(CtrlColors.Raised)) { if (coverPic != null) Image(coverPic.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) } }
            val camBox = @Composable { if (camId != null) Box(Modifier.size(96.dp, 56.dp).clip(RoundedCornerShape(10.dp)).background(CtrlColors.Raised)) { if (camPic != null) Image(camPic.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) } }
            val coverRight = cfg["cover_position"].str == "right"
            val camLeft = cfg["camera_position"].str == "left"
            if (!coverRight) coverBox()
            if (camLeft) camBox()
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (cfg["show_printer_name"].bool != false) av(ents, "printer_name")?.state?.takeIf { it.isNotEmpty() }?.let { Text(it, style = MaterialTheme.typography.titleSmall, color = CtrlColors.Text) }
                val (frac, _, _) = progressTexts(cfg, ents)
                BambuProgress(frac)
                val parts = mutableListOf<String>()
                if (cfg["show_percentage"].bool == true) parts += "${(frac * 100).roundToInt()}%"
                av(ents, "stage")?.let { parts += words(it) }
                av(ents, "remaining_time")?.let { Bambu.asMinutes(it) }?.takeIf { it > 0 }?.let { parts += Tr.f(R.string.time_left, Bambu.minutesText(it)) }
                if (cfg["show_end_time"].bool == true) endTime(av(ents, "print_status"), av(ents, "end_time"))?.let { parts += it }
                Text(parts.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted)
            }
            if (coverRight) coverBox()
            if (!camLeft) camBox()
        }
    }
}

@Composable
private fun BambuButtons(dev: String, ents: Map<String, String>, light: Boolean) {
    val context = LocalContext.current
    val nav = LocalDashNav.current
    val all = LocalEntities.current.value
    var confirm by remember { mutableStateOf<String?>(null) }
    var skipping by remember { mutableStateOf(false) }
    fun pressable(k: String) = ents[k]?.let { all[it] }?.let { it.state != "unavailable" } == true
    fun press(k: String) = ents[k]?.let { perform(context, nav, Call("button.press", jo("entity_id" to it))) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (light) av(ents, "chamber_light")?.let { e ->
            RoundButton("mdi:lightbulb", stringResource(R.string.bambu_chamber_light), active = e.state == "on", modifier = Modifier.weight(1f)) { Actions.toggle(context, e.id) }
        }
        if (Bambu.skipPossible(all, ents)) RoundButton("mdi:debug-step-over", stringResource(R.string.bambu_skip_objects), modifier = Modifier.weight(1f)) { skipping = true }
        RoundButton("mdi:pause", stringResource(R.string.pause), active = true, enabled = pressable("pause"), modifier = Modifier.weight(1f)) { confirm = "pause" }
        RoundButton("mdi:play", stringResource(R.string.bambu_resume), active = true, enabled = pressable("resume"), modifier = Modifier.weight(1f)) { press("resume") }
        RoundButton("mdi:stop", stringResource(R.string.stop), active = !light, enabled = pressable("stop"), modifier = Modifier.weight(1f)) { confirm = "stop" }
    }
    when (confirm) {
        "pause" -> com.vknxworks.homectrl.ui.components.ConfirmDialog(stringResource(R.string.bambu_pause_q), stringResource(R.string.bambu_pause_body), stringResource(R.string.pause), onDismiss = { confirm = null }) { confirm = null; press("pause") }
        "stop" -> com.vknxworks.homectrl.ui.components.ConfirmDialog(stringResource(R.string.bambu_stop_q), stringResource(R.string.bambu_stop_body), stringResource(R.string.stop), onDismiss = { confirm = null }) { confirm = null; press("stop") }
    }
    if (skipping) SkipDialog(dev, ents) { skipping = false }
}

@Composable
private fun SkipDialog(dev: String, ents: Map<String, String>, onDone: () -> Unit) {
    val context = LocalContext.current
    val nav = LocalDashNav.current
    val objects = av(ents, "printable_objects")?.attr("objects")?.obj.orEmpty()
    val skipped = av(ents, "skipped_objects")?.attr("objects")?.list?.mapNotNull { it.text }.orEmpty()
    val chosen = remember { mutableStateListOf<String>() }
    val items = objects.map { (k, v) -> k to (v.str ?: k) }.sortedBy { it.first }
    CtrlAlertDialog(
        onDismissRequest = onDone,
        title = { Text(stringResource(R.string.bambu_skip_objects), style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.bambu_skip_body), style = MaterialTheme.typography.bodyMedium)
                for ((id, name) in items) {
                    val done = id in skipped
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(done || id in chosen, onCheckedChange = { on -> if (on) chosen += id else chosen -= id }, enabled = !done, colors = CheckboxDefaults.colors(checkedColor = CtrlColors.AccentText, checkmarkColor = CtrlColors.OnAccent))
                        Text(if (done) "$name (${stringResource(R.string.bambu_skipped)})" else name, style = MaterialTheme.typography.bodyMedium, color = if (done) CtrlColors.Muted else CtrlColors.Text)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onDone(); if (chosen.isNotEmpty()) perform(context, nav, Call("bambu_lab.skip_objects", jo("device_id" to dev, "objects" to chosen.joinToString(",")))) }) { Text(stringResource(R.string.bambu_skip), color = CtrlColors.Error) } },
        dismissButton = { TextButton(onClick = onDone) { Text(stringResource(R.string.cancel), color = CtrlColors.Text) } },
        guard = true,
    )
}

@Composable
fun BambuControl(cfg: JsonElement, modifier: Modifier = Modifier) {
    val found = rememberBambu(cfg["printer"].str, true, Bambu.PRINTER_KEYS)
    if (found == null) {
        Unavailable(R.string.bambu_printer_na, modifier)
        return
    }
    val (dev, ents) = found
    CardBox(modifier, padding = 12) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.clip(RoundedCornerShape(10.dp)).clickable(enabled = ents["printing_speed"] != null) { UiState.detail.value = ents["printing_speed"] }, verticalAlignment = Alignment.CenterVertically) {
                MdiIcon("mdi:speedometer", size = 22.dp, tint = CtrlColors.Text)
                Spacer(Modifier.width(8.dp))
                Text((av(ents, "printing_speed") ?: av(ents, "speed_profile"))?.let { words(it) }.orEmpty(), style = MaterialTheme.typography.titleSmall, color = CtrlColors.Text)
            }
            Box(Modifier.weight(1f)) { BambuButtons(dev, ents, light = false) }
        }
    }
}

@Composable
fun BambuSkipCard(cfg: JsonElement, modifier: Modifier = Modifier) {
    val found = rememberBambu(cfg["printer"].str, true, Bambu.PRINTER_KEYS)
    if (found == null) {
        Unavailable(R.string.bambu_printer_na, modifier)
        return
    }
    val (dev, ents) = found
    val ok = Bambu.skipPossible(LocalEntities.current.value, ents)
    var skipping by remember { mutableStateOf(false) }
    CardBox(modifier.clickable(enabled = ok) { skipping = true }, padding = 12) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            MdiIcon(Look.mdi(cfg["icon"].str ?: "mdi:debug-step-over") ?: "mdi:debug-step-over", size = 28.dp, tint = if (ok) CtrlColors.Text else CtrlColors.Inactive)
            if (cfg["show_name"].bool != false) Text(cfg["name"].str ?: stringResource(R.string.bambu_skip_objects), style = MaterialTheme.typography.bodyMedium, color = if (ok) CtrlColors.Text else CtrlColors.Inactive, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
    if (skipping) SkipDialog(dev, ents) { skipping = false }
}

@Composable
private fun InfoBar(title: String?, temp: Entity?, hum: Entity?, humIndex: Entity?, percent: Boolean) {
    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title.orEmpty(), style = MaterialTheme.typography.titleSmall, color = CtrlColors.Text, modifier = Modifier.weight(1f))
        temp?.let { e ->
            Row(Modifier.clickable { UiState.detail.value = e.id }, verticalAlignment = Alignment.CenterVertically) {
                MdiIcon("mdi:thermometer", size = 16.dp, tint = Color(0xFFF44336))
                Text(e.state.toDoubleOrNull()?.let { "${it.roundToInt()}°C" } ?: e.state, style = MaterialTheme.typography.bodySmall, color = CtrlColors.Text)
            }
        }
        (if (percent) hum ?: humIndex else humIndex ?: hum)?.let { e ->
            val idx = e.attrStr("unit_of_measurement") != "%"
            Row(Modifier.clickable { UiState.detail.value = e.id }, verticalAlignment = Alignment.CenterVertically) {
                MdiIcon("mdi:water", size = 16.dp, tint = Color(0xFF2196F3))
                Text(if (idx) e.state else "${e.state.toDoubleOrNull()?.roundToInt() ?: e.state}%", style = MaterialTheme.typography.bodySmall, color = CtrlColors.Text)
            }
        }
    }
}

@Composable
fun BambuAms(cfg: JsonElement, style: Int, modifier: Modifier = Modifier) {
    val conn = LocalConn.current
    val all = LocalEntities.current.value
    val found = rememberBambu(cfg["ams"].str, false, Bambu.AMS_KEYS)
    if (found == null) {
        Unavailable(R.string.bambu_ams_na, modifier)
        return
    }
    val (dev, base) = found
    val ents = base.toMutableMap()
    cfg["custom_temperature"].str?.takeIf { it.isNotEmpty() }?.let { ents["ams_temp"] = it }
    cfg["custom_humidity"].str?.takeIf { it.isNotEmpty() }?.let { ents["humidity"] = it; ents["humidity_index"] = it }
    if (conn?.meta?.value?.let { Bambu.modelOf(it, dev) } == "AMS LITE") listOf("humidity", "humidity_index", "ams_temp").forEach { ents.remove(it) }
    val trays = (1..9).mapNotNull { n -> ents["tray_$n"]?.let { id -> all[id]?.let { Bambu.tray(it, cfg["custom_remaining_$n"].str?.let { c -> all[c] }) } } }
    CardBox(modifier, padding = 12) {
        if (cfg["show_info_bar"].bool != false) InfoBar(cfg["subtitle"].str?.takeIf { it.isNotEmpty() }, av(ents, "ams_temp"), av(ents, "humidity"), av(ents, "humidity_index"), cfg["show_humidity_percentage"].bool != false)
        if (trays.isEmpty()) Text(stringResource(R.string.bambu_no_trays), style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted)
        else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (t in trays) Box(Modifier.weight(1f)) {
                when (style) {
                    2 -> GaugeTray(t, cfg["show_labels"].bool != false, cfg["label_mode"].str ?: "type", cfg["show_empty_label"].bool == true)
                    1 -> SpoolTray(t, cfg["show_labels"].bool != false && (!t.empty || cfg["show_empty_label"].bool == true), cfg["label_mode"].str ?: "type", true)
                    else -> SpoolTray(t, cfg["show_type"].bool ?: true, if (cfg["filament_label"].str == "type") "type" else "name", cfg["show_remaining"].bool != false)
                }
            }
            if (trays.size == 1) repeat(3) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun SpoolTray(t: Tray, showLabel: Boolean, labelMode: String, showRemaining: Boolean) {
    val dark = LocalCtrlColors.current.isDark
    val text = if (t.empty) stringResource(R.string.bambu_empty) else if (labelMode == "type") t.kind else t.name
    Column(Modifier.clip(RoundedCornerShape(10.dp)).clickable { UiState.detail.value = t.id }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f / 1.55f).then(if (t.active) Modifier.border(2.dp, CtrlColors.AccentText, RoundedCornerShape(10.dp)) else Modifier), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) { drawSpool(t, dark) }
            if (showRemaining && !t.empty) t.remain?.let { Chip("${it.roundToInt()}%") }
        }
        if (showLabel) Text(text, style = MaterialTheme.typography.bodySmall, color = CtrlColors.Text, textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis)
    }
}

private fun DrawScope.drawSpool(t: Tray, dark: Boolean) {
    val w = size.width
    val h = size.height
    val frame = if (dark) Color(0xFF4D4F54) else Color(0xFF9EA1A6)
    rounded(frame, 0f, 0f, w, h, 8.dp.toPx())
    val x = w * 0.14f
    val y = h * 0.06f
    val iw = w * 0.72f
    val ih = h * 0.88f
    val side = frame.copy(red = frame.red * 0.7f, green = frame.green * 0.7f, blue = frame.blue * 0.7f)
    rounded(side, x - w * 0.06f, y, w * 0.06f, ih, 2f)
    rounded(side, x + iw, y, w * 0.06f, ih, 2f)
    if (t.empty) {
        rounded(if (dark) Color(0xFF383838) else Color(0xFFCCCCCC), x, y, iw, ih, 3f)
        var k = -ih
        while (k < iw) {
            drawLine(Color.Gray.copy(alpha = 0.5f), Offset(x + maxOf(k, 0f), y + (maxOf(k, 0f) - k)), Offset(minOf(x + k + ih, x + iw), y + (minOf(k + ih, iw) - k)), 2f)
            k += 10.dp.toPx()
        }
        return
    }
    val c = Custom.rgba(t.colour) ?: floatArrayOf(0.5f, 0.5f, 0.5f, 1f)
    rounded(Color(c[0], c[1], c[2], if (c[3] < 0.05f) 1f else c[3]), x, y, iw, ih, 3f)
    val darkStrand = 0.2126 * c[0] + 0.7152 * c[1] + 0.0722 * c[2] > 0.5
    val strand = (if (darkStrand) Color.Black else Color.White).copy(alpha = 0.18f)
    var sx = x + 3f
    while (sx < x + iw - 2f) {
        drawLine(strand, Offset(sx, y + 2f), Offset(sx, y + ih - 2f), 1.5f)
        sx += 5.dp.toPx() / 2
    }
}

@Composable
private fun GaugeTray(t: Tray, showLabel: Boolean, labelMode: String, showEmpty: Boolean) {
    val fg = CtrlColors.Text
    Column(Modifier.clip(RoundedCornerShape(10.dp)).clickable { UiState.detail.value = t.id }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).then(if (t.active) Modifier.border(2.dp, CtrlColors.AccentText, CircleShape) else Modifier), contentAlignment = Alignment.BottomCenter) {
            Canvas(Modifier.fillMaxSize()) {
                val r = minOf(size.width, size.height) / 2 - 4.dp.toPx()
                val c = center
                if (t.empty) {
                    drawCircle(fg.copy(alpha = 0.4f), r, c, style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f))))
                    drawLine(fg.copy(alpha = 0.4f), Offset(c.x + r * 0.2f, c.y - r * 0.25f), Offset(c.x - r * 0.2f, c.y + r * 0.25f), 2.dp.toPx())
                    return@Canvas
                }
                val col = Custom.rgba(t.colour) ?: floatArrayOf(0.5f, 0.5f, 0.5f, 1f)
                drawCircle(fg.copy(alpha = 0.15f), r, c)
                val share = ((t.remain ?: 100.0) / 100).coerceIn(0.0, 1.0).toFloat()
                drawArc(Color(col[0], col[1], col[2]), -90f, 360f * share, true, Offset(c.x - r, c.y - r), Size(r * 2, r * 2))
                drawCircle(Color(0xFF141417), r * 0.42f, c)
            }
            if (!t.empty) Box(Modifier.padding(bottom = 6.dp)) { Chip(t.remain?.let { "${it.roundToInt()}%" } ?: "?") }
        }
        if (showLabel && (!t.empty || showEmpty)) Text(if (t.empty) stringResource(R.string.bambu_empty) else if (labelMode == "name") t.name else t.kind, style = MaterialTheme.typography.bodySmall, color = CtrlColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun BambuSpool(cfg: JsonElement, modifier: Modifier = Modifier) {
    val all = LocalEntities.current.value
    val found = rememberBambu(cfg["spool"].str, false, Bambu.AMS_KEYS)
    val n = cfg["tray"].long ?: cfg["tray"].str?.toLongOrNull() ?: 1
    val id = found?.second?.let { it["external_spool"] ?: it["tray_$n"] }
    val e = id?.let { all[it] }
    if (found == null || e == null) {
        Unavailable(R.string.bambu_spool_na, modifier)
        return
    }
    val ents = found.second
    CardBox(modifier, padding = 12) {
        if (cfg["show_info_bar"].bool == true) InfoBar(cfg["subtitle"].str?.takeIf { it.isNotEmpty() }, av(ents, "ams_temp"), av(ents, "humidity"), av(ents, "humidity_index"), true)
        val mode = cfg["label_mode"].str ?: cfg["filament_label"].str ?: "name"
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box(Modifier.width(92.dp)) { SpoolTray(Bambu.tray(e, null), cfg["show_type"].bool != false, if (mode == "type") "type" else "name", true) }
        }
    }
}

@Composable
fun BambuErrors(cfg: JsonElement, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val conn = LocalConn.current
    val all = LocalEntities.current.value
    val meta = conn?.meta?.value
    if (meta == null) {
        Unavailable(R.string.bambu_printer_na, modifier)
        return
    }
    val printers = cfg["printers"].strings.ifEmpty { listOfNotNull(cfg["printer"].str) }
    val devs = printers.mapNotNull { Bambu.device(meta, it, true) }.map { d -> d to Bambu.entities(meta, all, d, listOf("hms_errors", "print_error", "printer_name")) }
    val list = devs.map { (d, e) ->
        val name = e["printer_name"]?.let { all[it] }?.takeIf { !it.unavailable }?.state ?: meta.devices[d]?.name.orEmpty()
        name to Bambu.errors(e["print_error"]?.let { all[it] }?.takeIf { !it.unavailable }, e["hms_errors"]?.let { all[it] }?.takeIf { !it.unavailable })
    }
    val total = list.sumOf { it.second.size }
    if (total == 0 && cfg["show_when_clear"].bool == false) return
    CardBox(modifier, padding = 14) {
        cfg["title"].str?.takeIf { it.isNotEmpty() }?.let { Text(it, style = MaterialTheme.typography.titleMedium, color = CtrlColors.Text, modifier = Modifier.padding(bottom = 6.dp)) }
        if (total == 0) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MdiIcon("mdi:check-circle-outline", size = 22.dp, tint = Color(0xFF4CAF50))
                Spacer(Modifier.width(10.dp))
                Text(stringResource(R.string.bambu_no_errors), style = MaterialTheme.typography.bodyMedium, color = CtrlColors.Text)
            }
            return@CardBox
        }
        for ((name, errs) in list) {
            if (errs.isEmpty()) continue
            if (list.size > 1) Text(name, style = MaterialTheme.typography.titleSmall, color = CtrlColors.Text, modifier = Modifier.padding(top = 6.dp))
            for (er in errs) {
                val colour = when (er.severity) { "fatal", "print_error" -> CtrlColors.Error; "serious", "unknown" -> CtrlColors.Warning; else -> CtrlColors.AccentText }
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(12.dp)).background(colour.copy(alpha = 0.12f)).clickable(enabled = er.url != null) { er.url?.let { openLink(context, it) } }.padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    MdiIcon(if (er.severity == "fatal") "mdi:alert-octagon" else "mdi:alert", size = 20.dp, tint = colour)
                    Column(Modifier.weight(1f)) {
                        Text(er.message, style = MaterialTheme.typography.bodyMedium, color = CtrlColors.Text)
                        if (cfg["show_codes"].bool != false) er.code?.let { Text(it, style = CtrlType.Data, color = CtrlColors.Muted) }
                    }
                }
            }
        }
    }
}

@Composable
fun BambuInventory(cfg: JsonElement, modifier: Modifier = Modifier) {
    val conn = LocalConn.current
    val result by produceState<Result<List<JsonElement>>?>(null, conn) {
        val c = conn ?: return@produceState
        val dev = cfg["inventory"].str ?: c.meta.value.registry.values.firstOrNull { it.platform == "bambu_lab" && it.translationKey == "filament_inventory" }?.deviceId
        var data: JsonElement = jo()
        if (dev != null) data = jo("device_id" to dev)
        value = runCatching { c.call(jo("type" to "call_service", "domain" to "bambu_lab", "service" to "get_filament_inventory", "service_data" to data, "return_response" to true))["response"]["hits"].let { if (it is JsonArray) it.toList() else throw IllegalStateException() } }
    }
    CardBox(modifier, padding = 14) {
        Text(cfg["title"].str ?: stringResource(R.string.bambu_inventory), style = MaterialTheme.typography.titleMedium, color = CtrlColors.Text, modifier = Modifier.padding(bottom = 6.dp))
        val r = result
        when {
            r == null -> Text(stringResource(R.string.loading), style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted)
            r.isFailure -> Text((r.exceptionOrNull() as? com.vknxworks.homectrl.data.ha.ApiError)?.let { errorText(it) } ?: stringResource(R.string.bambu_inventory_failed), style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted)
            r.getOrThrow().isEmpty() -> Text(stringResource(R.string.bambu_inventory_empty), style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted)
            else -> for (h in r.getOrThrow().filter { it is JsonObject }) {
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(22.dp).clip(CircleShape).background(Color.hex(h["color"].str ?: "#888888")))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(h["displayName"].str ?: h["filamentName"].str ?: "?", style = MaterialTheme.typography.bodyMedium, color = CtrlColors.Text)
                        Text(listOfNotNull(h["filamentVendor"].str, h["filamentType"].str, h["deviceName"].str).joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted)
                    }
                    (h["netWeight"].num ?: h["netWeight"].str?.toDoubleOrNull())?.let { Text("${it.roundToInt()} g", style = MaterialTheme.typography.bodyMedium, color = CtrlColors.Text) }
                }
            }
        }
    }
}

@Suppress("unused")
private fun keep(d: Dp) = Modifier.widthIn(max = d)
