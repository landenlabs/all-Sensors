package com.landenlabs.all_sensors.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.landenlabs.all_sensors.data.Metric
import com.landenlabs.all_sensors.data.Settings
import com.landenlabs.all_sensors.ui.theme.LocalSensorColors
import com.landenlabs.all_sensors.ui.theme.Mono
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** One line on a strip. [values] are already in display units; NaN = missing. */
class Series(
    val metric: Metric,
    val values: FloatArray,
    val axisRight: Boolean = false,
    val dashed: Boolean = false,
    val fixed: ClosedFloatingPointRange<Float>? = null,
    val fill: Boolean = !axisRight,
    val label: String = metric.label,
)

private fun tf(m: Metric, v: Float) = if (m.log) log10(max(v, 1f)) else v
private fun untf(m: Metric, v: Float) = if (m.log) 10f.pow(v) else v

/** Index of the sample nearest [ts] (times sorted ascending). */
fun nearestIndex(times: LongArray, ts: Long): Int {
    if (times.isEmpty()) return -1
    var lo = 0; var hi = times.size - 1
    while (lo < hi) { val mid = (lo + hi) / 2; if (times[mid] < ts) lo = mid + 1 else hi = mid }
    return if (lo > 0 && abs(times[lo - 1] - ts) < abs(times[lo] - ts)) lo - 1 else lo
}

/**
 * Strip chart in the all-HomeWx style: shared time window [t0]..[t1], one dashed cursor that
 * every strip on the screen draws at the same time. Tap or drag horizontally to move it.
 */
@Composable
fun StripChart(
    times: LongArray,
    series: List<Series>,
    t0: Long,
    t1: Long,
    cursorTs: Long?,
    onCursor: (Long) -> Unit,
    settings: Settings,
    modifier: Modifier = Modifier,
    height: Dp = 120.dp,
    showXAxis: Boolean = false,
    title: String? = null,
) {
    val sc = LocalSensorColors.current
    val cs = MaterialTheme.colorScheme
    val measurer = rememberTextMeasurer()
    val idx = cursorTs?.let { nearestIndex(times, it) } ?: (times.size - 1)
    val cb by rememberUpdatedState(onCursor)
    // Axis label gutter grows with text size so labels never spill outside the chart.
    val padPx = with(androidx.compose.ui.platform.LocalDensity.current) { (10.sp.toPx() * 3.6f + 6.dp.toPx()) }
    val win by rememberUpdatedState(t0 to t1)

    // Header: swatch, name, unit, and the value at the cursor (or the latest value).
    Column(modifier) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            series.forEachIndexed { k, s ->
                if (k > 0) Spacer(Modifier.width(10.dp))
                Box(Modifier.size(10.dp).background(sc.of(s.metric), RoundedCornerShape(2.dp)))
                Spacer(Modifier.width(4.dp))
                Text(s.label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Medium)
                Spacer(Modifier.width(3.dp))
                Text(s.metric.unit(settings) + if (s.metric.log) " (log)" else "", style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
            }
            Spacer(Modifier.weight(1f))
            val txt = series.joinToString(" · ") { s ->
                // Last value at or before the cursor, so a sample missing one sensor doesn't blank the header.
                var k = idx; while (k >= 0 && k in s.values.indices && s.values[k].isNaN()) k--
                s.metric.format(if (k in s.values.indices) s.values[k] else null, settings)
            }
            Text(txt, fontFamily = Mono, style = MaterialTheme.typography.labelLarge)
        }
        val desc = remember(series, times.size) { describe(series, settings, title) }
        Canvas(
            Modifier.fillMaxWidth().height(height)
                .semantics { contentDescription = desc }
                .pointerInput(Unit) {
                    detectTapGestures { p -> cb(xToTs(p.x, size.width.toFloat(), win, padPx)) }
                }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures { ch, _ -> cb(xToTs(ch.position.x, size.width.toFloat(), win, padPx)); ch.consume() }
                }
        ) {
            drawStrip(times, series, t0, t1, idx, showXAxis, padPx, measurer, sc.lineWidth.toPx(), sc.dashed, sc.series, cs.outlineVariant, cs.onSurfaceVariant, cs.onSurface, cs.surface)
        }
    }
}

private fun xToTs(x: Float, w: Float, win: Pair<Long, Long>, pad: Float): Long {
    val (t0, t1) = win
    val f = ((x - pad) / (w - pad - pad)).coerceIn(0f, 1f)
    return t0 + ((t1 - t0) * f).toLong()
}

private fun DrawScope.drawStrip(
    times: LongArray, series: List<Series>, t0: Long, t1: Long, cursor: Int, showX: Boolean, pad: Float, tm: TextMeasurer,
    lw: Float, dashedOk: Boolean, colors: Map<Metric, Color>, grid: Color, axisText: Color, onSurface: Color, bg: Color,
) {
    val pl = pad; val pr = pad   // same plot width on every strip so cursors line up
    val pt = 6f; val pb = if (showX) 22.dp.toPx() * 0.9f else 4f
    val w = size.width - pl - pr; val h = size.height - pt - pb
    val span = (t1 - t0).coerceAtLeast(1)
    fun x(t: Long) = pl + w * (t - t0) / span
    val labelStyle = TextStyle(fontSize = 10.sp, fontFamily = Mono, color = axisText)

    val nGrid = 3
    for (k in 0..nGrid) { val y = pt + h * k / nGrid; drawLine(grid, Offset(pl, y), Offset(pl + w, y), 1f) }

    // Gaps: break the line when samples are much further apart than usual.
    val gap = run {
        if (times.size < 3) Long.MAX_VALUE else {
            val d = LongArray(times.size - 1) { times[it + 1] - times[it] }.sorted()
            max(d[d.size / 2] * 4, 60_000L)
        }
    }

    val dots = ArrayList<Pair<Offset, Color>>()
    series.forEach { s ->
        val col = colors.getValue(s.metric)
        var lo = Float.MAX_VALUE; var hi = -Float.MAX_VALUE
        if (s.fixed != null) { lo = tf(s.metric, s.fixed.start); hi = tf(s.metric, s.fixed.endInclusive) }
        else {
            for (i in times.indices) { val v = s.values[i]; if (!v.isNaN() && times[i] in t0..t1) { val t = tf(s.metric, v); lo = min(lo, t); hi = max(hi, t) } }
            if (lo > hi) return@forEach
            val p = ((hi - lo) * 0.08f).takeIf { it > 0 } ?: 0.5f
            lo -= p; hi += p
        }
        fun y(v: Float) = pt + h * (1 - (tf(s.metric, v) - lo) / (hi - lo))
        val path = Path(); var pen = false; var first = -1; var last = -1
        for (i in times.indices) {
            val v = s.values[i]
            if (v.isNaN() || times[i] < t0 || times[i] > t1) { pen = false; continue }
            if (pen && i > 0 && times[i] - times[i - 1] > gap) pen = false
            val px = x(times[i]); val py = y(v)
            if (pen) path.lineTo(px, py) else path.moveTo(px, py)
            pen = true; if (first < 0) first = i; last = i
        }
        if (s.fill && first >= 0) {
            val fp = Path().apply { addPath(path); lineTo(x(times[last]), pt + h); lineTo(x(times[first]), pt + h); close() }
            drawPath(fp, col.copy(alpha = 0.12f))
        }
        drawPath(path, col, style = Stroke(lw, cap = StrokeCap.Round, join = StrokeJoin.Round,
            pathEffect = if (s.dashed && dashedOk) PathEffect.dashPathEffect(floatArrayOf(lw * 3, lw * 2)) else null))
        // y labels
        for (k in 0..nGrid) {
            val vv = untf(s.metric, hi - (hi - lo) * k / nGrid)
            val txt = axisLabel(vv, s.metric, untf(s.metric, hi) - untf(s.metric, lo))
            val lay = tm.measure(txt, labelStyle.copy(color = col))
            val yy = (pt + h * k / nGrid - lay.size.height / 2f).coerceIn(0f, size.height - lay.size.height)
            drawText(lay, topLeft = Offset(if (s.axisRight) pl + w + 4f else pl - 4f - lay.size.width, yy))
        }
        if (cursor in times.indices && !s.values[cursor].isNaN()) dots += Offset(x(times[cursor]), y(s.values[cursor])) to col
    }

    if (showX) xTicks(t0, t1).forEach { (t, lab) ->
        val lay = tm.measure(lab, labelStyle)
        val cx = x(t) - lay.size.width / 2f
        if (cx >= pl - 10 && cx + lay.size.width <= size.width) drawText(lay, topLeft = Offset(cx, size.height - lay.size.height))
        drawLine(grid, Offset(x(t), pt), Offset(x(t), pt + h), 1f)
    }

    if (cursor in times.indices) {
        val cx = x(times[cursor])
        drawLine(onSurface.copy(alpha = 0.6f), Offset(cx, 0f), Offset(cx, pt + h), 1.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f)))
        dots.forEach { (o, c) -> drawCircle(bg, 6.dp.toPx(), o); drawCircle(c, 4.5.dp.toPx(), o) }
    }
}

private fun axisLabel(v: Float, m: Metric, span: Float): String = when {
    m.log -> if (v >= 1000) "${(v / 1000).toInt()}k" else "${v.toInt()}"
    span < 1.5f -> "%.2f".format(v)
    span < 15f -> "%.1f".format(v)
    else -> "%.0f".format(v)
}

/** Time-axis ticks at round local times, picked from the window length. */
fun xTicks(t0: Long, t1: Long): List<Pair<Long, String>> {
    val span = t1 - t0
    val hour = 3_600_000L
    val (step, fmt) = when {
        span <= 2 * hour -> 15 * 60_000L to "h:mm"
        span <= 8 * hour -> hour to "h a"
        span <= 30 * hour -> 4 * hour to "h a"
        span <= 8 * 24 * hour -> 24 * hour to "EEE"
        else -> 5 * 24 * hour to "MMM d"
    }
    val f = SimpleDateFormat(fmt, Locale.getDefault())
    val cal = Calendar.getInstance().apply { timeInMillis = t0; set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        if (step >= hour) set(Calendar.MINUTE, 0); if (step >= 24 * hour) set(Calendar.HOUR_OF_DAY, 0) }
    val out = ArrayList<Pair<Long, String>>()
    var t = cal.timeInMillis
    while (t <= t1) {
        if (t >= t0) {
            val c = Calendar.getInstance().apply { timeInMillis = t }
            val aligned = when {
                step == 4 * hour -> c.get(Calendar.HOUR_OF_DAY) % 4 == 0
                step == 15 * 60_000L -> c.get(Calendar.MINUTE) % 15 == 0
                else -> true
            }
            if (aligned) out += t to f.format(Date(t)).lowercase().replace(" am", "a").replace(" pm", "p")
        }
        t += if (step == 4 * hour || step == 15 * 60_000L) (if (step == 4 * hour) hour else 60_000L) else step
    }
    return if (step == 15 * 60_000L) out else out
}

private fun describe(series: List<Series>, s: Settings, title: String?): String = buildString {
    title?.let { append(it).append(". ") }
    series.forEach { se ->
        val v = se.values.filter { !it.isNaN() }
        if (v.isEmpty()) { append("${se.label}: no data. "); return@forEach }
        val u = se.metric.unit(s)
        append("${se.label}: now ${se.metric.format(v.last(), s)} $u, low ${se.metric.format(v.min(), s)}, high ${se.metric.format(v.max(), s)}. ")
    }
}

/** Small trend line for dashboard tiles. */
@Composable
fun Sparkline(values: FloatArray, color: Color, modifier: Modifier = Modifier, log: Boolean = false) {
    val sc = LocalSensorColors.current
    Canvas(modifier) {
        val v = values.map { if (it.isNaN()) it else if (log) log10(max(it, 1f)) else it }
        val good = v.filter { !it.isNaN() }
        if (good.size < 2) return@Canvas
        val lo = good.min(); val hi = good.max().let { if (it - lo < 1e-6f) lo + 1f else it }
        val path = Path(); var pen = false
        v.forEachIndexed { i, y ->
            if (y.isNaN()) { pen = false; return@forEachIndexed }
            val px = size.width * i / (v.size - 1); val py = size.height * (1 - (y - lo) / (hi - lo)) * 0.9f + size.height * 0.05f
            if (pen) path.lineTo(px, py) else path.moveTo(px, py); pen = true
        }
        drawPath(path, color, style = Stroke(sc.lineWidth.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** Colour-blind-safe ramp (viridis slice) used to colour the map track by value. */
private val RAMP = listOf(Color(0xFF3B528B), Color(0xFF21918C), Color(0xFF5EC962), Color(0xFFC2DF23), Color(0xFFFDE725))
fun ramp(f: Float): Color {
    val x = f.coerceIn(0f, 1f) * (RAMP.size - 1)
    val k = min(RAMP.size - 2, x.toInt()); val g = x - k
    val a = RAMP[k]; val b = RAMP[k + 1]
    return Color(a.red + (b.red - a.red) * g, a.green + (b.green - a.green) * g, a.blue + (b.blue - a.blue) * g)
}

@Composable
fun RampLegend(title: String, lo: String, hi: String, modifier: Modifier = Modifier) {
    Column(modifier.background(MaterialTheme.colorScheme.surface.copy(alpha = 0.9f), RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 4.dp)) {
        Text(title, style = MaterialTheme.typography.labelSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(0.dp)) { repeat(24) { Box(Modifier.size(5.dp, 7.dp).background(ramp(it / 23f))) } }
        Row(Modifier.width(120.dp)) {
            Text(lo, style = MaterialTheme.typography.labelSmall, fontFamily = Mono); Spacer(Modifier.weight(1f))
            Text(hi, style = MaterialTheme.typography.labelSmall, fontFamily = Mono)
        }
    }
}
