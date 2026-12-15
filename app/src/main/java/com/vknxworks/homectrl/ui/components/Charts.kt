package com.vknxworks.homectrl.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.vknxworks.homectrl.R
import com.vknxworks.homectrl.data.ha.Entity
import com.vknxworks.homectrl.data.ha.Fmt
import com.vknxworks.homectrl.data.ha.Look
import com.vknxworks.homectrl.data.ha.Model
import com.vknxworks.homectrl.data.ha.Rest
import com.vknxworks.homectrl.ui.LocalConn
import com.vknxworks.homectrl.ui.haColourOf
import com.vknxworks.homectrl.ui.theme.CtrlColors
import com.vknxworks.homectrl.ui.theme.CtrlType

/** A line of numbers over time ([start]..[end], Unix seconds). */
@Composable
fun LineChart(points: List<Pair<Double, Double>>, start: Double, end: Double, modifier: Modifier = Modifier, height: Dp = 140.dp, colour: Color = CtrlColors.AccentText, unit: String = "") {
    if (points.isEmpty()) {
        Text(stringResource(R.string.no_history), style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted, modifier = modifier.padding(vertical = 12.dp))
        return
    }
    val lo = points.minOf { it.second }
    val hi = points.maxOf { it.second }
    val span = if (hi - lo < 1e-9) 1.0 else hi - lo
    val grid = CtrlColors.Divider
    Column(modifier) {
        Row(Modifier.fillMaxWidth()) {
            Text("${Model.trimNum(hi)} $unit".trim(), style = CtrlType.Data, color = CtrlColors.Muted, modifier = Modifier.weight(1f))
        }
        Canvas(Modifier.fillMaxWidth().height(height).padding(vertical = 6.dp)) {
            val w = size.width
            val h = size.height
            fun x(t: Double) = ((t - start) / (end - start)).toFloat().coerceIn(0f, 1f) * w
            fun y(v: Double) = h - ((v - lo) / span).toFloat() * h
            for (i in 0..3) drawLine(grid, Offset(0f, h * i / 3f), Offset(w, h * i / 3f), 1f)
            val path = Path()
            val fill = Path()
            points.forEachIndexed { i, (t, v) ->
                val px = x(t)
                val py = y(v)
                if (i == 0) {
                    path.moveTo(px, py)
                    fill.moveTo(px, h)
                    fill.lineTo(px, py)
                } else {
                    // Steps: a state holds until the next one.
                    path.lineTo(px, y(points[i - 1].second))
                    path.lineTo(px, py)
                    fill.lineTo(px, y(points[i - 1].second))
                    fill.lineTo(px, py)
                }
            }
            val lastY = y(points.last().second)
            path.lineTo(w, lastY)
            fill.lineTo(w, lastY)
            fill.lineTo(w, h)
            fill.close()
            drawPath(fill, Brush.verticalGradient(listOf(colour.copy(alpha = 0.28f), colour.copy(alpha = 0.02f))))
            drawPath(path, colour, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        Row(Modifier.fillMaxWidth()) {
            Text("${Model.trimNum(lo)} $unit".trim(), style = CtrlType.Data, color = CtrlColors.Muted, modifier = Modifier.weight(1f))
            Text("${Fmt.day(start)} ${Fmt.clock(start)}", style = CtrlType.Data, color = CtrlColors.Muted)
        }
    }
}

/** States over time as coloured bands, with the state names under it. */
@Composable
fun Timeline(states: List<Pair<Double, String>>, start: Double, end: Double, text: (String) -> String, colourOf: (String) -> Color?, modifier: Modifier = Modifier) {
    if (states.isEmpty()) {
        Text(stringResource(R.string.no_history), style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted, modifier = modifier.padding(vertical = 12.dp))
        return
    }
    val muted = CtrlColors.Raised
    val accent = CtrlColors.AccentText
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Canvas(Modifier.fillMaxWidth().height(28.dp).clip(RoundedCornerShape(8.dp))) {
            val w = size.width
            states.forEachIndexed { i, (t, s) ->
                val x0 = ((t - start) / (end - start)).toFloat().coerceIn(0f, 1f) * w
                val x1 = if (i + 1 < states.size) ((states[i + 1].first - start) / (end - start)).toFloat().coerceIn(0f, 1f) * w else w
                drawRect(colourOf(s) ?: if (s == "on") accent else muted, Offset(x0, 0f), Size(maxOf(1f, x1 - x0), size.height))
            }
        }
        val last = states.takeLast(4).reversed()
        for ((t, s) in last) {
            Row(Modifier.fillMaxWidth()) {
                Text(text(s), style = MaterialTheme.typography.bodySmall, color = CtrlColors.Text, modifier = Modifier.weight(1f))
                Text(Fmt.relative(t), style = CtrlType.Data, color = CtrlColors.Muted)
            }
        }
    }
}

/** An entity's history over [hours], as a line (numbers) or a timeline (states). */
@Composable
fun HistoryChart(e: Entity, hours: Double, modifier: Modifier = Modifier, height: Dp = 140.dp) {
    val conn = LocalConn.current
    val end = System.currentTimeMillis() / 1000.0
    val start = end - hours * 3600
    val data by produceState<List<Pair<Double, String>>?>(null, e.id, hours, conn) {
        val s = conn?.session ?: return@produceState
        value = runCatching { Rest.history(s, e.id, start.toLong(), end.toLong()) }.getOrDefault(emptyList())
    }
    val d = data
    if (d == null) {
        Box(modifier.fillMaxWidth().height(height))
        return
    }
    if (Model.isNumeric(e)) {
        LineChart(d.mapNotNull { (t, s) -> s.toDoubleOrNull()?.let { t to it } }, start, end, modifier, height, unit = e.attrStr("unit_of_measurement").orEmpty())
    } else {
        Timeline(d, start, end, { s -> Model.stateText(e.copy(state = s)) }, { s -> haColourOf(Look.stateColour(e.copy(state = s))) }, modifier)
    }
}
