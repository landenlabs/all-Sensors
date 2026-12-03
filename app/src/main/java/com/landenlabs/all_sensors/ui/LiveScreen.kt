package com.landenlabs.all_sensors.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.landenlabs.all_sensors.collect.MODE_LOG
import com.landenlabs.all_sensors.collect.MODE_ROLLING
import com.landenlabs.all_sensors.collect.MODE_SESSION
import com.landenlabs.all_sensors.collect.RecordingService
import com.landenlabs.all_sensors.data.Metric
import com.landenlabs.all_sensors.data.PressureView
import com.landenlabs.all_sensors.data.Reading
import com.landenlabs.all_sensors.data.SensorKind
import com.landenlabs.all_sensors.data.Settings
import com.landenlabs.all_sensors.data.Tendency
import com.landenlabs.all_sensors.data.Units
import com.landenlabs.all_sensors.ui.theme.LocalSensorColors
import com.landenlabs.all_sensors.ui.theme.Mono
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private data class Tile(val metric: Metric, val title: String, val value: String, val unit: String, val sub: String, val spark: FloatArray, val valueColor: Color? = null)

@Composable
fun LiveScreen(vm: AppViewModel, onGlance: () -> Unit) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val rec by vm.rec.collectAsStateWithLifecycle()
    val live by vm.live.collectAsStateWithLifecycle()
    val day by vm.day.collectAsStateWithLifecycle()
    val av by vm.availability.collectAsStateWithLifecycle()
    val sc = LocalSensorColors.current
    var tendency by remember { mutableStateOf<Float?>(null) }

    DisposableEffect(Unit) { vm.startLive(); onDispose { vm.stopLive() } }
    LaunchedEffect(day) { tendency = vm.tendency3h() }

    val perms = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { vm.refreshAvailability() }
    fun askPerms() = perms.launch(buildList {
        add(Manifest.permission.ACCESS_FINE_LOCATION); add(Manifest.permission.ACCESS_COARSE_LOCATION); add(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
    }.toTypedArray())

    // Latest pressure: live sample, else most recent stored one in the last hour.
    val lastStored = day.rows.lastOrNull { it.pressureHpa != null }?.takeIf { System.currentTimeMillis() - it.ts < 3_600_000L }
    val pr: Reading? = live?.takeIf { it.pressureHpa != null } ?: lastStored
    val r = live

    val tiles = buildList {
        if (pr != null || av.pressure) {
            val v = pr?.let { Metric.PRESSURE.value(it, s) }
            add(Tile(Metric.PRESSURE, "Pressure · ${s.pressureView.label.lowercase()}", Metric.PRESSURE.format(v, s), Metric.PRESSURE.unit(s),
                pr?.pressureHpa?.let { st -> "Station ${Units.fmt(Units.pressureIn(st + s.pressureOffsetHpa, s.pressureUnit), Units.pressureDecimals(s.pressureUnit))}" +
                    (Metric.altitudeFor(pr.altM, s)?.let { a -> " · alt ${Units.fmt(Units.len(a, s.metric), 0)} ${Units.lenLabel(s.metric)}" } ?: "") } ?: "Waiting for a reading…",
                day.rows.values(Metric.PRESSURE, s)))
        }
        if (SensorKind.BATTERY in s.enabled) add(Tile(Metric.BATT_PCT, "Battery", Units.fmt(r?.battPct, 0), "%",
            "temp ${Metric.BATT_TEMP.format(r?.let { Metric.BATT_TEMP.value(it, s) }, s)} ${Units.tempLabel(s.metric)}", day.rows.values(Metric.BATT_TEMP, s),
            r?.battPct?.let { p -> when { p < 40f -> sc.battLow; p <= 60f -> sc.battMid; else -> null } }))
        if (av.light && SensorKind.LIGHT in s.enabled) add(Tile(Metric.LIGHT, "Light", Units.fmt(r?.lux, 0), "lux", luxWords(r?.lux), day.rows.values(Metric.LIGHT, s)))
        if (av.mic && SensorKind.SOUND in s.enabled) add(Tile(Metric.SOUND, "Sound", Metric.SOUND.format(r?.let { Metric.SOUND.value(it, s) }, s), "dB",
            if (!av.micPermission) "microphone not allowed" else dbWords(r?.db?.plus(s.soundOffsetDb)), day.rows.values(Metric.SOUND, s)))
        if (av.gps && SensorKind.GPS in s.enabled) add(Tile(Metric.SPEED, "GPS", Metric.SPEED.format(r?.let { Metric.SPEED.value(it, s) }, s), Units.speedLabel(s.metric),
            if (!av.locationPermission) "location not allowed" else if (r?.hasFix != true) "no fix yet" else
                "${Metric.ELEVATION.format(Metric.ELEVATION.value(r, s), s)} ${Units.lenLabel(s.metric)} · ±${Units.fmt(r.accM, 0)} m", day.rows.values(Metric.ELEVATION, s)))
    }

    val big = sc.textScale >= 1.5f
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Sensors", style = MaterialTheme.typography.headlineMedium)
                Text("${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}" + if (rec.active) " · every ${RecordingService.intervalText(rec.everySec.takeIf { it > 0 } ?: rec.intervalSec)}" else " · not recording",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (rec.active) {
                var now by remember { mutableStateOf(System.currentTimeMillis()) }
                LaunchedEffect(Unit) { while (true) { delay(30_000); now = System.currentTimeMillis() } }
                RecChip("REC " + Units.duration(now - rec.started))
            }
        }

        RecordCard(rec.active, rec.mode, rec.samples, rec.slow, s, onStart = { mode ->
            if (!av.locationPermission && SensorKind.GPS in s.enabled) askPerms()
            vm.startRecording(mode)
        }, onStop = vm::stopRecording)

        if (!av.locationPermission || (av.mic && !av.micPermission)) {
            Spacer(Modifier.height(8.dp))
            SCard(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Location tags samples for the map and gives speed, elevation and slope. The microphone gives a loudness number only; no audio is kept.",
                        Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.width(8.dp)); FilledTonalButton(onClick = ::askPerms) { Text("Allow") }
                }
            }
        }

        if (!av.pressure) {
            Spacer(Modifier.height(8.dp))
            SCard(Modifier.fillMaxWidth()) {
                Text("This device has no barometer, so pressure can't be measured here. Settings › Data › Load demo data adds sample history to try the charts and map.",
                    Modifier.padding(12.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        tendency?.let { d -> Tendency.of(d).takeIf { it == Tendency.FALLING_FAST || it == Tendency.FALLING || it == Tendency.RISING_FAST }?.let { t ->
            Spacer(Modifier.height(8.dp))
            Box(Modifier.fillMaxWidth().background(sc.warnBg, RoundedCornerShape(14.dp)).padding(12.dp)) {
                Text("⚠  Pressure ${t.words}: ${deltaText(d, s)} in 3 h. ${t.outlook()}", color = sc.onWarn, fontWeight = FontWeight.Medium)
            }
        } }

        Spacer(Modifier.height(10.dp))
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val cols = when { big -> 1; maxWidth > 900.dp -> 4; maxWidth > 560.dp -> 3; else -> 2 }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val first = tiles.firstOrNull()?.takeIf { it.metric == Metric.PRESSURE }
                if (first != null && !big) PressureTile(first, tendency, s, onGlance)
                val rest = if (first != null && !big) tiles.drop(1) else tiles
                rest.chunked(cols).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { t -> Box(Modifier.weight(1f)) { if (big) BigRow(t, if (t.metric == Metric.PRESSURE) onGlance else null) else SmallTile(t) } }
                        repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

private fun deltaText(dHpa: Float, s: Settings): String {
    val v = Units.pressureIn(kotlin.math.abs(dHpa), if (s.pressureView == PressureView.ALTITUDE) com.landenlabs.all_sensors.data.PressureUnit.HPA else s.pressureUnit)
    return (if (dHpa < 0) "−" else "+") + Units.fmt(v, Units.pressureDecimals(s.pressureUnit)) + " " + Units.pressureLabel(s.pressureUnit)
}

private fun luxWords(l: Float?) = when { l == null -> "—"; l < 10 -> "dark"; l < 200 -> "dim"; l < 1000 -> "indoor"; l < 10000 -> "overcast / shade"; else -> "daylight" }
private fun dbWords(d: Float?) = when { d == null -> "—"; d < 40 -> "quiet"; d < 60 -> "normal room"; d < 75 -> "busy"; d < 85 -> "loud"; else -> "very loud" }

@Composable
private fun RecordCard(active: Boolean, mode: String, samples: Int, slow: Int, s: Settings, onStart: (String) -> Unit, onStop: () -> Unit) {
    SCard(Modifier.fillMaxWidth()) {
        if (active) Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(when (mode) { MODE_SESSION -> "Session recording"; MODE_ROLLING -> "${RecordingService.rollingName(s.rollingHours)} · rolling log"; else -> "Background log" },
                    style = MaterialTheme.typography.titleSmall)
                Text(if (mode == MODE_ROLLING) "$samples samples kept · older ones are dropped" + (if (slow > 1) " · slowed ×$slow for battery" else "")
                    else "$samples samples saved · sampling keeps running with the screen off",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Button(onClick = onStop) { Icon(Icons.Default.Stop, null); Spacer(Modifier.width(4.dp)); Text("Stop") }
        } else Column(Modifier.padding(12.dp)) {
            Text("Start recording", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { onStart(MODE_LOG) }, Modifier.weight(1f)) { Text("Log · every ${RecordingService.intervalText(s.logIntervalSec)}", maxLines = 1) }
                OutlinedButton(onClick = { onStart(MODE_SESSION) }, Modifier.weight(1f)) { Text("Session · ${RecordingService.intervalText(s.sessionIntervalSec)}", maxLines = 1) }
            }
            Spacer(Modifier.height(6.dp))
            FilledTonalButton(onClick = { onStart(MODE_ROLLING) }, Modifier.fillMaxWidth()) {
                Text("${RecordingService.rollingName(s.rollingHours)} · rolling, every ~${RecordingService.intervalText(s.rollingIntervalSec)}", maxLines = 1)
            }
        }
    }
}

@Composable
private fun PressureTile(t: Tile, tendency: Float?, s: Settings, onClick: () -> Unit) {
    val sc = LocalSensorColors.current
    SCard(Modifier.fillMaxWidth().clickable(onClick = onClick), color = sc.tiles.getValue(t.metric)) {
        Column(Modifier.padding(14.dp)) {
            Text("⏲  " + t.title, color = sc.of(t.metric), style = MaterialTheme.typography.labelLarge)
            Row(verticalAlignment = Alignment.Bottom) {
                Text(t.value, style = MaterialTheme.typography.displaySmall, fontFamily = Mono)
                Spacer(Modifier.width(6.dp)); Text(t.unit, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 6.dp))
                Spacer(Modifier.weight(1f))
                tendency?.let { d ->
                    val tt = Tendency.of(d)
                    Text("${tt.arrow} ${deltaText(d, s)} / 3 h", Modifier.background(sc.warnBg, RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 3.dp),
                        color = sc.onWarn, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelLarge)
                }
            }
            Sparkline(t.spark, sc.of(t.metric), Modifier.fillMaxWidth().height(52.dp).padding(vertical = 4.dp))
            Row { Text(t.sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                Text("24 h · tap for dial", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

@Composable
private fun SmallTile(t: Tile) {
    val sc = LocalSensorColors.current
    SCard(Modifier.fillMaxWidth(), color = sc.tiles.getValue(t.metric)) {
        Column(Modifier.padding(12.dp)) {
            Text(t.title, color = sc.of(t.metric), style = MaterialTheme.typography.labelLarge)
            Row(verticalAlignment = Alignment.Bottom) {
                Text(t.value, style = MaterialTheme.typography.headlineMedium, fontFamily = Mono, color = t.valueColor ?: Color.Unspecified)
                Spacer(Modifier.width(4.dp)); Text(t.unit, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 4.dp))
            }
            Text(t.sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Sparkline(t.spark, sc.of(t.metric), Modifier.fillMaxWidth().height(30.dp).padding(top = 4.dp), log = t.metric == Metric.LIGHT)
        }
    }
}

/** Large-text layout: one full-width row per sensor, words + big number, no sparkline. */
@Composable
private fun BigRow(t: Tile, onClick: (() -> Unit)?) {
    SCard(Modifier.fillMaxWidth().let { if (onClick != null) it.clickable(onClick = onClick) else it }) {
        Row(Modifier.padding(14.dp).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(t.title.substringBefore(" ·"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(t.sub, style = MaterialTheme.typography.bodyLarge)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(t.value, style = MaterialTheme.typography.headlineLarge, fontFamily = Mono, fontWeight = FontWeight.Bold, color = t.valueColor ?: Color.Unspecified)
                Text(t.unit, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

// ---------------- Glance: wall-barometer dial ----------------
@Composable
fun GlanceScreen(vm: AppViewModel, onBack: () -> Unit) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val live by vm.live.collectAsStateWithLifecycle()
    val day by vm.day.collectAsStateWithLifecycle()
    var tendency by remember { mutableStateOf<Float?>(null) }
    DisposableEffect(Unit) { vm.startLive(); onDispose { vm.stopLive() } }
    LaunchedEffect(day) { tendency = vm.tendency3h() }
    val r = live?.takeIf { it.pressureHpa != null } ?: day.rows.lastOrNull { it.pressureHpa != null }
    val slp = r?.pressureHpa?.let { Metric.seaLevelHpa(it + s.pressureOffsetHpa, r.altM, s) }
    val t = tendency?.let { Tendency.of(it) }
    val unitS = s.copy(pressureView = PressureView.SEA_LEVEL)
    val words = if (slp == null) "No pressure reading yet." else
        "Pressure ${Units.fmt(Units.pressureIn(slp, s.pressureUnit), Units.pressureDecimals(s.pressureUnit))} ${Units.pressureLabel(s.pressureUnit)}" +
            (t?.let { ", ${it.words}. ${it.outlook()}" } ?: ".")

    val dialC: @Composable (Modifier) -> Unit = { m ->
        Dial(slp, tendency?.let { d -> slp?.minus(d) }, s.pressureUnit, m.widthIn(max = 520.dp).fillMaxWidth().aspectRatio(1.05f).padding(horizontal = 12.dp).semantics { contentDescription = words })
    }
    val textC: @Composable () -> Unit = {
        Text(if (slp == null) "—" else Units.fmt(Units.pressureIn(slp, s.pressureUnit), Units.pressureDecimals(s.pressureUnit)),
            style = MaterialTheme.typography.displayLarge, fontFamily = Mono, fontWeight = FontWeight.Bold)
        Text(Metric.PRESSURE.unit(unitS) + " · sea level", style = MaterialTheme.typography.titleLarge)
        t?.let {
            Spacer(Modifier.height(10.dp))
            val sc = LocalSensorColors.current
            Text("${it.arrow} ${it.words.uppercase()}", Modifier.background(sc.warnBg, RoundedCornerShape(12.dp)).padding(horizontal = 14.dp, vertical = 6.dp),
                color = sc.onWarn, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            Text("${deltaText(tendency!!, s)} in 3 hours.\nDashed hand = 3 hours ago.\n${it.outlook()}", style = MaterialTheme.typography.titleLarge,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(horizontal = 20.dp))
        }
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
            Text("Barometer", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            if (maxWidth > maxHeight * 1.2f) Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { dialC(Modifier) }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) { textC() }
            } else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                dialC(Modifier); textC(); Spacer(Modifier.height(20.dp))
            }
        }
    }
}

@Composable
private fun Dial(valueHpa: Float?, refHpa: Float?, unit: com.landenlabs.all_sensors.data.PressureUnit, modifier: Modifier) {
    val cs = MaterialTheme.colorScheme
    val sc = LocalSensorColors.current
    val tm = rememberTextMeasurer()
    val lo = 970f; val hi = 1050f
    Canvas(modifier) {
        val cx = size.width / 2; val cy = size.height * 0.55f; val r = size.width * 0.36f
        val a0 = 140f; val sweep = 260f   // degrees, Compose 0° = 3 o'clock, clockwise
        fun ang(v: Float) = a0 + sweep * ((v - lo) / (hi - lo)).coerceIn(0f, 1f)
        fun pt(v: Float, rr: Float): Offset { val a = ang(v) * PI / 180; return Offset(cx + rr * cos(a).toFloat(), cy + rr * sin(a).toFloat()) }
        val w = 14.dp.toPx()
        val tl = Offset(cx - r, cy - r); val sz = androidx.compose.ui.geometry.Size(2 * r, 2 * r)
        drawArc(cs.surfaceContainerHighest, a0, sweep, false, tl, sz, style = Stroke(w))
        drawArc(sc.of(Metric.BATT_TEMP), a0, ang(1000f) - a0, false, tl, sz, style = Stroke(w))
        drawArc(sc.of(Metric.BATT_PCT), ang(1000f), ang(1022f) - ang(1000f), false, tl, sz, style = Stroke(w))
        drawArc(sc.of(Metric.SPEED), ang(1022f), a0 + sweep - ang(1022f), false, tl, sz, style = Stroke(w))
        // Ticks in the user's unit: major step, minor ticks per major, label decimals.
        val (major, minors, dec) = when (unit) {
            com.landenlabs.all_sensors.data.PressureUnit.INHG -> Triple(0.5f, 5, 1)
            com.landenlabs.all_sensors.data.PressureUnit.HPA -> Triple(10f, 5, 0)
            com.landenlabs.all_sensors.data.PressureUnit.MMHG -> Triple(10f, 5, 0)
            com.landenlabs.all_sensors.data.PressureUnit.KPA -> Triple(1f, 5, 0)
        }
        val uLo = Units.pressureIn(lo, unit); val uHi = Units.pressureIn(hi, unit); val toHpa = (hi - lo) / (uHi - uLo)
        val step = major / minors
        var k = kotlin.math.ceil(uLo / step).toInt()
        while (k * step <= uHi + 1e-4f) {
            val uv = k * step; val v = lo + (uv - uLo) * toHpa
            val isMajor = k % minors == 0
            drawLine(cs.onSurface, pt(v, r - w), pt(v, r - w - if (isMajor) 14.dp.toPx() else 7.dp.toPx()), if (isMajor) 3f else 1.5f)
            if (isMajor) {
                val lay = tm.measure("%.${dec}f".format(uv), TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = cs.onSurface))
                val p = pt(v, r - w - 30.dp.toPx())
                drawText(lay, topLeft = Offset(p.x - lay.size.width / 2, p.y - lay.size.height / 2))
            }
            k++
        }
        listOf("STORMY" to 978f, "RAIN" to 993f, "CHANGE" to 1009f, "FAIR" to 1025f, "DRY" to 1041f).forEach { (word, wv) ->
            val lay = tm.measure(word, TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Bold, color = cs.onSurfaceVariant))
            val p = pt(wv, r + w + 10.dp.toPx())
            drawText(lay, topLeft = Offset((p.x - lay.size.width / 2).coerceIn(0f, size.width - lay.size.width), p.y - lay.size.height / 2))
        }
        refHpa?.let { drawLine(cs.onSurfaceVariant, Offset(cx, cy), pt(it, r - w - 6.dp.toPx()), 4.dp.toPx() / 1.5f, StrokeCap.Round, PathEffect.dashPathEffect(floatArrayOf(16f, 12f))) }
        valueHpa?.let { drawLine(cs.primary, Offset(cx, cy), pt(it, r - w - 2.dp.toPx()), 6.dp.toPx(), StrokeCap.Round) }
        drawCircle(cs.primary, 11.dp.toPx(), Offset(cx, cy))
    }
}

