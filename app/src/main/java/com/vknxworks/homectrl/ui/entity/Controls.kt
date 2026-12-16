package com.vknxworks.homectrl.ui.entity

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vknxworks.homectrl.R
import com.vknxworks.homectrl.data.get
import com.vknxworks.homectrl.data.ha.Entity
import com.vknxworks.homectrl.data.ha.Model
import com.vknxworks.homectrl.data.ha.Tr
import com.vknxworks.homectrl.data.jo
import com.vknxworks.homectrl.data.list
import com.vknxworks.homectrl.data.long
import com.vknxworks.homectrl.data.num
import com.vknxworks.homectrl.data.str
import com.vknxworks.homectrl.data.strings
import com.vknxworks.homectrl.ui.act
import com.vknxworks.homectrl.ui.components.ChoiceSheet
import com.vknxworks.homectrl.ui.components.CtrlTextField
import com.vknxworks.homectrl.ui.icons.MdiIcon
import com.vknxworks.homectrl.ui.rememberPicture
import com.vknxworks.homectrl.ui.theme.CtrlColors
import com.vknxworks.homectrl.ui.theme.CtrlType
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** A value the person is dragging: kept for a moment after they let go, so the old state doesn't flash back. */
@Composable
fun rememberHeld(value: Float): Pair<Float, (Float?) -> Unit> {
    var held by remember { mutableStateOf<Float?>(null) }
    var at by remember { mutableLongStateOf(0L) }
    LaunchedEffect(value) { if (System.currentTimeMillis() - at > 1500) held = null }
    return (held ?: value) to { v: Float? -> held = v; at = System.currentTimeMillis() }
}

@Composable
fun ctrlSliderColors() = SliderDefaults.colors(
    thumbColor = CtrlColors.AccentText,
    activeTrackColor = CtrlColors.AccentText,
    inactiveTrackColor = CtrlColors.ProgressTrack,
    activeTickColor = Color.Transparent,
    inactiveTickColor = Color.Transparent,
)

/** A labelled slider that sends its value when let go. */
@Composable
fun ValueSlider(label: String?, value: Float, range: ClosedFloatingPointRange<Float>, step: Float = 0f, show: (Float) -> String, enabled: Boolean = true, onSet: (Float) -> Unit) {
    val (v, hold) = rememberHeld(value.coerceIn(range.start, range.endInclusive))
    var dragging by remember { mutableStateOf<Float?>(null) }
    val shown = dragging ?: v
    Column(Modifier.fillMaxWidth()) {
        if (label != null) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(label, style = MaterialTheme.typography.bodyMedium, color = CtrlColors.Text, modifier = Modifier.weight(1f))
                Text(show(shown), style = CtrlType.Data, color = CtrlColors.Muted)
            }
        }
        val steps = if (step > 0) (((range.endInclusive - range.start) / step).roundToInt() - 1).coerceIn(0, 200) else 0
        Slider(
            value = shown,
            onValueChange = { dragging = it },
            onValueChangeFinished = {
                dragging?.let { x ->
                    val s = if (step > 0) (Math.round((x - range.start) / step) * step + range.start) else x
                    hold(s)
                    onSet(s)
                }
                dragging = null
            },
            valueRange = range,
            steps = if (steps in 1..100) steps else 0,
            enabled = enabled,
            colors = ctrlSliderColors(),
        )
    }
}

/** The tall slider of a light's brightness or a cover's position (Home Assistant's more-info control). */
@Composable
fun TallSlider(fraction: Float, colour: Color, label: String, enabled: Boolean = true, onSet: (Float) -> Unit, onTap: (() -> Unit)? = null) {
    val (v, hold) = rememberHeld(fraction.coerceIn(0f, 1f))
    var drag by remember { mutableStateOf<Float?>(null) }
    val shown = drag ?: v
    Box(
        Modifier
            .width(110.dp)
            .height(300.dp)
            .clip(RoundedCornerShape(32.dp))
            .background(CtrlColors.Raised)
            .semantics { contentDescription = label }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectVerticalDragGestures(
                    onDragStart = { o -> drag = (1f - o.y / size.height).coerceIn(0f, 1f) },
                    onDragEnd = { drag?.let { hold(it); onSet(it) }; drag = null },
                    onDragCancel = { drag = null },
                ) { change, _ -> drag = (1f - change.position.y / size.height).coerceIn(0f, 1f) }
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures { o -> if (onTap != null) onTap() else { val f = (1f - o.y / size.height).coerceIn(0f, 1f); hold(f); onSet(f) } }
            },
        contentAlignment = Alignment.BottomCenter,
    ) {
        Box(Modifier.fillMaxWidth().fillMaxHeight(shown).background(colour))
        Box(Modifier.align(Alignment.TopCenter).padding(top = 14.dp).width(36.dp).height(5.dp).clip(RoundedCornerShape(3.dp)).background(CtrlColors.Text.copy(alpha = 0.25f)))
    }
}

/** The tall switch of a switch, input boolean or siren. */
@Composable
fun TallSwitch(on: Boolean, colour: Color, label: String, enabled: Boolean = true, onToggle: () -> Unit) {
    Box(
        Modifier
            .width(110.dp)
            .height(240.dp)
            .clip(RoundedCornerShape(32.dp))
            .background(CtrlColors.Raised)
            .clickable(enabled = enabled, onClick = onToggle)
            .semantics { contentDescription = label }
            .padding(8.dp),
        contentAlignment = if (on) Alignment.TopCenter else Alignment.BottomCenter,
    ) {
        Box(Modifier.fillMaxWidth().fillMaxHeight(0.5f).clip(RoundedCornerShape(26.dp)).background(if (on) colour else CtrlColors.Surface), contentAlignment = Alignment.Center) {
            MdiIcon(if (on) "mdi:power-on" else "mdi:power-off", size = 28.dp, tint = if (on) Color.White else CtrlColors.Muted)
        }
    }
}

/** A round button with an MDI icon. */
@Composable
fun RoundButton(icon: String, label: String, modifier: Modifier = Modifier, size: Dp = 52.dp, active: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(if (active) CtrlColors.Accent else CtrlColors.Raised)
            .clickable(enabled = enabled, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        MdiIcon(icon, size = size * 0.45f, tint = if (!enabled) CtrlColors.Inactive else if (active) CtrlColors.OnAccent else CtrlColors.Text)
    }
}

/** A pill button with an optional icon. */
@Composable
fun Pill(text: String, icon: String? = null, active: Boolean = false, enabled: Boolean = true, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        modifier
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(if (active) CtrlColors.Accent else CtrlColors.Raised)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        val tint = if (!enabled) CtrlColors.Inactive else if (active) CtrlColors.OnAccent else CtrlColors.Text
        if (icon != null) {
            MdiIcon(icon, size = 18.dp, tint = tint)
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = MaterialTheme.typography.labelLarge, color = tint, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** A row that shows a choice and opens a sheet with the options (modes, presets, sources). */
@Composable
fun ChoiceRow(label: String, icon: String, current: String?, options: List<String>, text: (String) -> String = { Model.capitalise(it) }, onPick: (String) -> Unit) {
    if (options.isEmpty()) return
    var open by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(16.dp)).background(CtrlColors.Raised).clickable { open = true }.padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MdiIcon(icon, size = 20.dp, tint = CtrlColors.Muted)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted)
            Text(current?.let(text) ?: "–", style = MaterialTheme.typography.bodyLarge, color = CtrlColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        MdiIcon("mdi:chevron-down", size = 20.dp, tint = CtrlColors.Muted)
    }
    if (open) ChoiceSheet(label, options.map { it to text(it) }, current, onDismiss = { open = false }) { open = false; onPick(it) }
}

/**
 * The circular thermostat (Home Assistant's dial): the target along a 270° arc, dragged, with − and + below; one
 * target, or low and high.
 */
@Composable
fun ThermostatDial(e: Entity, modifier: Modifier = Modifier, maxDial: Dp = 280.dp) {
    val context = LocalContext.current
    val min = e.attrNum("min_temp")?.toFloat() ?: if (e.domain == "humidifier") 0f else 7f
    val max = e.attrNum("max_temp")?.toFloat() ?: if (e.domain == "humidifier") 100f else 35f
    val step = e.attrNum("target_temp_step")?.toFloat() ?: if (e.domain == "humidifier") 1f else if ((max - min) > 50) 1f else 0.5f
    val dual = e.attrNum("target_temp_low") != null && e.attrNum("target_temp_high") != null && e.attrNum("temperature") == null
    val attr = if (e.domain == "humidifier") "humidity" else "temperature"
    var editHigh by remember(e.id) { mutableStateOf(false) }
    val currentTarget = when {
        dual && editHigh -> e.attrNum("target_temp_high")
        dual -> e.attrNum("target_temp_low")
        else -> e.attrNum(attr)
    }?.toFloat()
    val (held, hold) = rememberHeld(currentTarget ?: min)
    var drag by remember { mutableStateOf<Float?>(null) }
    val target = drag ?: held
    val unit = if (e.domain == "humidifier") "%" else (e.attrStr("temperature_unit") ?: "°")
    val accent = when (e.state) { "heat" -> Color(0xFFFF6F22); "cool" -> Color(0xFF2196F3); "dry" -> Color(0xFFFF9800); "fan_only" -> Color(0xFF00BCD4); "off" -> CtrlColors.Inactive; else -> CtrlColors.AccentText }
    val track = CtrlColors.Raised
    fun send(v: Float) {
        val r = (Math.round(v / step) * step).coerceIn(min, max)
        hold(r)
        val data = when {
            e.domain == "humidifier" -> jo("humidity" to r.roundToInt())
            dual && editHigh -> jo("target_temp_low" to e.attrNum("target_temp_low"), "target_temp_high" to r)
            dual -> jo("target_temp_low" to r, "target_temp_high" to e.attrNum("target_temp_high"))
            else -> jo("temperature" to r)
        }
        act(context, e, e.domain, if (e.domain == "humidifier") "set_humidity" else "set_temperature", data)
    }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.widthIn(max = maxDial).fillMaxWidth().aspectRatio(1f), contentAlignment = Alignment.Center) {
            Canvas(
                Modifier.fillMaxSize().pointerInput(e.id, min, max) {
                    fun valueAt(o: Offset): Float {
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        var a = Math.toDegrees(atan2((o.y - cy).toDouble(), (o.x - cx).toDouble())).toFloat()
                        // 135° (bottom left) to 405° (bottom right), clockwise.
                        a = (a - 135f + 360f) % 360f
                        if (a > 270f) a = if (a > 315f) 0f else 270f
                        return min + (max - min) * a / 270f
                    }
                    detectDragGestures(
                        onDragStart = { drag = valueAt(it) },
                        onDragEnd = { drag?.let { send(it) }; drag = null },
                        onDragCancel = { drag = null },
                    ) { ch, _ -> drag = valueAt(ch.position) }
                },
            ) {
                val stroke = 22.dp.toPx()
                val r = size.minDimension / 2f - stroke
                val tl = Offset(size.width / 2f - r, size.height / 2f - r)
                drawArc(track, 135f, 270f, false, tl, Size(r * 2, r * 2), style = Stroke(stroke, cap = StrokeCap.Round))
                val f = ((target - min) / (max - min)).coerceIn(0f, 1f)
                drawArc(accent, 135f, 270f * f, false, tl, Size(r * 2, r * 2), style = Stroke(stroke, cap = StrokeCap.Round))
                val a = Math.toRadians((135f + 270f * f).toDouble())
                drawCircle(Color.White, stroke * 0.42f, Offset(size.width / 2f + r * cos(a).toFloat(), size.height / 2f + r * sin(a).toFloat()))
                e.attrNum(if (e.domain == "humidifier") "current_humidity" else "current_temperature")?.toFloat()?.let { cur ->
                    val ca = Math.toRadians((135f + 270f * ((cur - min) / (max - min)).coerceIn(0f, 1f)).toDouble())
                    drawCircle(Color.White.copy(alpha = 0.7f), stroke * 0.18f, Offset(size.width / 2f + r * cos(ca).toFloat(), size.height / 2f + r * sin(ca).toFloat()))
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(Model.hvacTextOr(e), style = MaterialTheme.typography.bodyMedium, color = CtrlColors.Muted)
                Text(
                    if (currentTarget == null && drag == null) "–" else Model.trimNum(target.toDouble()) + unit,
                    style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.SemiBold, fontSize = 52.sp),
                    color = CtrlColors.Text,
                )
                e.attrNum(if (e.domain == "humidifier") "current_humidity" else "current_temperature")?.let {
                    Text(Tr.f(R.string.now_value, Model.trimNum(it) + unit), style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted)
                }
                if (dual) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 6.dp)) {
                        Pill(Model.trimNum(e.attrNum("target_temp_low") ?: 0.0) + unit, active = !editHigh) { editHigh = false }
                        Pill(Model.trimNum(e.attrNum("target_temp_high") ?: 0.0) + unit, active = editHigh) { editHigh = true }
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundButton("mdi:minus", stringResource(R.string.decrease), enabled = currentTarget != null) { send(target - step) }
            RoundButton("mdi:plus", stringResource(R.string.increase), enabled = currentTarget != null) { send(target + step) }
        }
    }
}

/** A light's colour: hue slider and swatches. */
@Composable
fun ColourPicker(e: Entity) {
    val context = LocalContext.current
    val hs = e.attr("hs_color").list.mapNotNull { it.num }
    val hue = hs.getOrNull(0)?.toFloat() ?: 0f
    val (v, hold) = rememberHeld(hue)
    var drag by remember { mutableStateOf<Float?>(null) }
    val shown = drag ?: v
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(
            Modifier.fillMaxWidth().height(40.dp).clip(RoundedCornerShape(20.dp))
                .pointerInput(e.id) {
                    detectDragGestures(
                        onDragStart = { drag = (it.x / size.width * 360f).coerceIn(0f, 360f) },
                        onDragEnd = { drag?.let { h -> hold(h); act(context, e, "light", "turn_on", jo("hs_color" to listOf(h, 100))) }; drag = null },
                        onDragCancel = { drag = null },
                    ) { ch, _ -> drag = (ch.position.x / size.width * 360f).coerceIn(0f, 360f) }
                }
                .pointerInput(e.id) { detectTapGestures { o -> val h = (o.x / size.width * 360f).coerceIn(0f, 360f); hold(h); act(context, e, "light", "turn_on", jo("hs_color" to listOf(h, 100))) } },
        ) {
            Canvas(Modifier.fillMaxSize()) {
                // The hue strip as narrow bands (plain fills draw the same on every GPU).
                val n = 72
                val w = size.width / n
                for (i in 0 until n) drawRect(Color.hsv(i * 360f / n, 1f, 1f), Offset(i * w, 0f), Size(w + 1f, size.height))
                if (size.width > size.height) {
                    val x = (shown / 360f * size.width).coerceIn(size.height / 2, size.width - size.height / 2)
                    drawCircle(Color.White, size.height * 0.36f, Offset(x, size.height / 2))
                    drawCircle(Color.hsv(shown.coerceIn(0f, 359.9f), 1f, 1f), size.height * 0.27f, Offset(x, size.height / 2))
                }
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            for ((h, s) in listOf(0 to 100, 30 to 100, 55 to 100, 120 to 100, 180 to 100, 220 to 100, 270 to 100, 320 to 100, 30 to 30)) {
                Box(Modifier.size(36.dp).clip(CircleShape).background(Color.hsv(h.toFloat(), s / 100f, 1f)).border(1.dp, CtrlColors.Outline, CircleShape).clickable { act(context, e, "light", "turn_on", jo("hs_color" to listOf(h, s))) })
            }
        }
    }
}

/** An alarm panel's keypad: the code, the arm modes it supports, disarm and trigger. */
@Composable
fun AlarmPad(e: Entity, modes: List<String>? = null) {
    val context = LocalContext.current
    var code by remember(e.id) { mutableStateOf("") }
    val needsCode = e.attrStr("code_format") != null
    val sup = e.supported
    val all = listOf("arm_home" to 1L, "arm_away" to 2L, "arm_night" to 4L, "trigger" to 8L, "arm_custom_bypass" to 16L, "arm_vacation" to 32L)
    val shown = modes?.map { m -> m.removePrefix("armed_").let { if (it == "disarmed") "disarm" else "arm_$it" } } ?: all.filter { (_, bit) -> sup and bit != 0L }.map { it.first }
    fun data() = if (needsCode && code.isNotEmpty()) jo("code" to code) else jo()
    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        if (needsCode) {
            CtrlTextField(
                value = code, onValueChange = { code = it.take(32) }, singleLine = true,
                label = { Text(stringResource(R.string.code)) },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = if (e.attrStr("code_format") == "number") KeyboardType.NumberPassword else KeyboardType.Password, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (e.state != "disarmed") Pill(stringResource(R.string.disarm), "mdi:shield-off") { act(context, e, "alarm_control_panel", "alarm_disarm", data()) }
            for (m in shown.filter { it != "disarm" }) {
                val (label, icon) = when (m) {
                    "arm_home" -> R.string.arm_home to "mdi:shield-home"
                    "arm_away" -> R.string.arm_away to "mdi:shield-lock"
                    "arm_night" -> R.string.arm_night to "mdi:shield-moon"
                    "arm_vacation" -> R.string.arm_vacation to "mdi:shield-airplane"
                    "arm_custom_bypass" -> R.string.custom_bypass to "mdi:security"
                    "trigger" -> R.string.trigger to "mdi:bell-ring"
                    else -> R.string.arm to "mdi:shield"
                }
                Pill(stringResource(label), icon, active = e.state == "armed_" + m.removePrefix("arm_")) {
                    act(context, e, "alarm_control_panel", if (m == "trigger") "alarm_trigger" else "alarm_$m", data())
                }
            }
        }
    }
}

/** A media player's picture, what's playing and its buttons. */
@Composable
fun MediaControls(e: Entity, big: Boolean) {
    val context = LocalContext.current
    val sup = e.supported
    val art = rememberPicture(e.attrStr("entity_picture"))
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        if (big) {
            Box(Modifier.size(220.dp).clip(RoundedCornerShape(24.dp)).background(CtrlColors.Raised), contentAlignment = Alignment.Center) {
                if (art != null) androidx.compose.foundation.Image(art.asImageBitmapSafe(), null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                else MdiIcon("mdi:music-note", size = 64.dp, tint = CtrlColors.Muted)
            }
        }
        val title = e.attrStr("media_title")
        val artist = e.attrStr("media_artist") ?: e.attrStr("media_album_name") ?: e.attrStr("app_name")
        if (title != null) Text(title, style = MaterialTheme.typography.titleMedium, color = CtrlColors.Text, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (artist != null) Text(artist, style = MaterialTheme.typography.bodyMedium, color = CtrlColors.Muted, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            if (sup and 16L != 0L) RoundButton("mdi:skip-previous", stringResource(R.string.previous)) { act(context, e, "media_player", "media_previous_track") }
            val playing = e.state == "playing"
            if (sup and (1L or 16384L) != 0L) RoundButton(if (playing) "mdi:pause" else "mdi:play", stringResource(R.string.play_pause), size = 64.dp, active = true) { act(context, e, "media_player", "media_play_pause") }
            else if (sup and 4096L != 0L && playing) RoundButton("mdi:stop", stringResource(R.string.stop), size = 64.dp, active = true) { act(context, e, "media_player", "media_stop") }
            if (sup and 32L != 0L) RoundButton("mdi:skip-next", stringResource(R.string.next)) { act(context, e, "media_player", "media_next_track") }
        }
        if (sup and 4L != 0L) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                if (sup and 8L != 0L) {
                    val muted = e.attr("is_volume_muted").toString() == "true"
                    RoundButton(if (muted) "mdi:volume-off" else "mdi:volume-high", stringResource(R.string.mute), size = 40.dp, active = muted) { act(context, e, "media_player", "volume_mute", jo("is_volume_muted" to !muted)) }
                    Spacer(Modifier.width(8.dp))
                }
                Box(Modifier.weight(1f)) {
                    ValueSlider(null, ((e.attrNum("volume_level") ?: 0.0) * 100).toFloat(), 0f..100f, 1f, { Model.percent(it.roundToInt().toString()) }) {
                        act(context, e, "media_player", "volume_set", jo("volume_level" to it / 100f))
                    }
                }
            }
        } else if (sup and 1024L != 0L) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                RoundButton("mdi:volume-minus", stringResource(R.string.decrease), size = 40.dp) { act(context, e, "media_player", "volume_down") }
                RoundButton("mdi:volume-plus", stringResource(R.string.increase), size = 40.dp) { act(context, e, "media_player", "volume_up") }
            }
        }
    }
}

fun android.graphics.Bitmap.asImageBitmapSafe() = asImageBitmap()

@Suppress("unused")
private fun keepImports(e: Entity) = listOf(e.attr("x").long, e.attr("x").str, e.attr("x")["a"].strings)
