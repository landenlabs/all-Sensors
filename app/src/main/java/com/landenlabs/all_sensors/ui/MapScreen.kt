package com.landenlabs.all_sensors.ui

import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.landenlabs.all_sensors.data.Metric
import com.landenlabs.all_sensors.data.Reading
import com.landenlabs.all_sensors.data.Units
import com.landenlabs.all_sensors.ui.theme.LocalSensorColors
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import org.osmdroid.views.overlay.TilesOverlay

private val colorBy = listOf(Metric.PRESSURE, Metric.ELEVATION, Metric.SPEED, Metric.SLOPE, Metric.SOUND, Metric.LIGHT)

@Composable
fun MapScreen(vm: AppViewModel) {
    val appS by vm.settings.collectAsStateWithLifecycle()
    var seaLevel by rememberSaveable { mutableStateOf(false) }
    // On a moving track, station pressure is the interesting one: it follows the hills.
    val s = appS.copy(pressureView = if (seaLevel) com.landenlabs.all_sensors.data.PressureView.SEA_LEVEL else com.landenlabs.all_sensors.data.PressureView.STATION)
    val rows by vm.mapRows.collectAsStateWithLifecycle()
    val sessions by vm.sessions.collectAsStateWithLifecycle()
    val selId by vm.mapSessionId.collectAsStateWithLifecycle()
    val cursor by vm.mapCursor.collectAsStateWithLifecycle()
    var by by rememberSaveable { mutableStateOf(Metric.PRESSURE) }
    var menu by remember { mutableStateOf(false) }

    val geo = sessions.filter { it.fixes > 1 }
    val cur = geo.firstOrNull { it.id == (selId ?: vm.defaultMapSession(sessions)) }
    val times = remember(rows) { LongArray(rows.size) { rows[it].ts } }
    val idx = if (rows.isEmpty()) -1 else cursor?.let { nearestIndex(times, it) } ?: (rows.size - 1)
    val avail = colorBy.filter { rows.has(it, s) }
    val metric = if (by in avail) by else avail.firstOrNull() ?: Metric.PRESSURE
    val vals = remember(rows, metric, s) { rows.values(metric, s) }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(cur?.name ?: "Map", style = MaterialTheme.typography.headlineSmall, maxLines = 1)
                Text(cur?.let { "${Units.dayTime(it.start)} · every ${com.landenlabs.all_sensors.collect.RecordingService.intervalText(it.intervalSec)} · ${it.fixes} geotagged" + trackLen(rows, s.metric) } ?: "No geotagged sessions yet",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
            Box {
                TextButton(onClick = { menu = true }, enabled = geo.isNotEmpty()) { Text("Session"); Icon(Icons.Default.ArrowDropDown, null) }
                DropdownMenu(menu, { menu = false }) {
                    geo.forEach { g -> DropdownMenuItem(text = { Text("${g.name} · ${Units.day(g.start)}") }, onClick = { vm.mapSessionId.value = g.id; vm.mapCursor.value = null; menu = false }) }
                }
            }
        }
        if (rows.isEmpty()) {
            Text("Record a session with location allowed (Live › Session), or load demo data in Settings. Each sample is geotagged, and the track is coloured by the value you pick.",
                Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@Column
        }
        Row(Modifier.padding(horizontal = 14.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            ChipRow(avail, metric, { if (it == Metric.PRESSURE) (if (seaLevel) "Sea-level pressure" else "Station pressure") else it.label }, { by = it }, Modifier.weight(1f))
            if (rows.has(Metric.PRESSURE, s)) androidx.compose.material3.FilterChip(seaLevel, { seaLevel = !seaLevel }, { Text("Sea level") }, Modifier.padding(start = 6.dp))
        }

        BoxWithConstraints(Modifier.fillMaxSize()) {
            val mw = maxWidth; val mh = maxHeight
            val wide = mw > 840.dp || mw > mh * 1.3f
            val t0 = rows.first().ts; val t1 = rows.last().ts
            val charts: @Composable (Modifier) -> Unit = { m ->
                Column(m.verticalScroll(rememberScrollState()).padding(horizontal = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Readout(rows.getOrNull(idx), s)
                    val h = if (wide) 150.dp else 100.dp
                    if (rows.has(Metric.PRESSURE, s)) StripChart(times, listOf(Series(Metric.PRESSURE, rows.values(Metric.PRESSURE, s), label = if (seaLevel) "Sea level" else "Station"),
                        Series(Metric.ELEVATION, rows.values(Metric.ELEVATION, s), axisRight = true, dashed = true, label = "elev")), t0, t1, cursor, { vm.mapCursor.value = it }, s, height = h * 1.3f, showXAxis = true)
                    if (rows.has(Metric.SPEED, s)) StripChart(times, listOf(Series(Metric.SPEED, rows.values(Metric.SPEED, s)),
                        Series(Metric.SLOPE, rows.values(Metric.SLOPE, s), axisRight = true, dashed = true, fixed = -12f..12f)), t0, t1, cursor, { vm.mapCursor.value = it }, s, height = h, showXAxis = true)
                    if (metric !in listOf(Metric.PRESSURE, Metric.SPEED, Metric.SLOPE, Metric.ELEVATION))
                        StripChart(times, listOf(Series(metric, vals)), t0, t1, cursor, { vm.mapCursor.value = it }, s, height = h, showXAxis = true)
                }
            }
            val map: @Composable (Modifier) -> Unit = { m ->
                Box(m.clipToBounds()) {
                    TrackMap(rows, vals, idx, { vm.mapCursor.value = rows[it].ts }, Modifier.fillMaxSize())
                    val good = vals.filter { !it.isNaN() }
                    if (good.isNotEmpty()) RampLegend(metric.label + " " + metric.unit(s), metric.format(good.min(), s), metric.format(good.max(), s),
                        Modifier.align(Alignment.BottomStart).padding(8.dp))
                }
            }
            if (wide) Row(Modifier.fillMaxSize()) { charts(Modifier.width(mw * 0.42f).fillMaxHeight()); map(Modifier.weight(1f).fillMaxHeight()) }
            else Column(Modifier.fillMaxSize()) { map(Modifier.fillMaxWidth().height(mh * 0.45f)); charts(Modifier.weight(1f)) }
        }
    }
}

private fun trackLen(rows: List<Reading>, metric: Boolean): String {
    var d = 0.0; val tmp = FloatArray(1)
    for (i in 1 until rows.size) { android.location.Location.distanceBetween(rows[i - 1].lat!!, rows[i - 1].lon!!, rows[i].lat!!, rows[i].lon!!, tmp); d += tmp[0] }
    return if (d < 50) "" else " · ${Units.fmt(Units.dist(d, metric).toFloat(), 1)} ${Units.distLabel(metric)}"
}

@Composable
private fun Readout(r: Reading?, s: com.landenlabs.all_sensors.data.Settings) {
    if (r == null) return
    val sc = LocalSensorColors.current
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        KV("Time", Units.time(r.ts), modifier = Modifier.weight(1f))
        KV(Metric.PRESSURE.unit(s), Metric.PRESSURE.format(Metric.PRESSURE.value(r, s), s), sc.of(Metric.PRESSURE), Modifier.weight(1f))
        KV("Elev " + Units.lenLabel(s.metric), Metric.ELEVATION.format(Metric.ELEVATION.value(r, s), s), sc.of(Metric.ELEVATION), Modifier.weight(1f))
        KV(Units.speedLabel(s.metric) + " · slope", Metric.SPEED.format(Metric.SPEED.value(r, s), s) + " · " + (r.slopePct?.let { "%+.1f%%".format(it) } ?: "—"), sc.of(Metric.SPEED), Modifier.weight(1.3f))
    }
}

/**
 * OpenStreetMap (osmdroid) with the track drawn in runs of the same colour bucket, a dark casing
 * underneath, and a marker at the cursor. Tapping the map picks the nearest sample.
 */
@Composable
fun TrackMap(rows: List<Reading>, values: FloatArray, cursor: Int, onPick: (Int) -> Unit, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val sc = LocalSensorColors.current
    val primary = MaterialTheme.colorScheme.primary.toArgb()
    val surface = MaterialTheme.colorScheme.surface.toArgb()
    val px = LocalDensity.current.density
    val pick by rememberUpdatedState(onPick)
    val map = remember {
        MapView(ctx).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            minZoomLevel = 3.0; maxZoomLevel = 19.0
            isTilesScaledToDpi = true
        }
    }
    val marker = remember {
        Marker(map).apply {
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
            setInfoWindow(null)
            setOnMarkerClickListener { _, _ -> false }
        }
    }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) map.onResume() else if (e == Lifecycle.Event.ON_PAUSE) map.onPause() }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs); map.onDetach() }
    }
    LaunchedEffect(sc.dark) { map.overlayManager.tilesOverlay.setColorFilter(if (sc.dark) TilesOverlay.INVERT_COLORS else null); map.invalidate() }
    marker.icon = remember(primary, surface) {
        GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(primary); setStroke((3 * px).toInt(), surface); setSize((18 * px).toInt(), (18 * px).toInt()) }
    }

    var fitted by remember { mutableStateOf<List<Reading>?>(null) }
    LaunchedEffect(rows, values) {
        map.overlays.clear()
        val pts = rows.map { GeoPoint(it.lat!!, it.lon!!) }
        if (pts.isEmpty()) { map.invalidate(); return@LaunchedEffect }
        map.overlays += Polyline(map).apply {
            setPoints(pts); outlinePaint.color = 0x99000000.toInt(); outlinePaint.strokeWidth = 9 * px; outlinePaint.strokeCap = Paint.Cap.ROUND
            setOnClickListener { _, _, _ -> false }
        }
        val good = values.filter { !it.isNaN() }
        val lo = good.minOrNull() ?: 0f; val hi = (good.maxOrNull() ?: 1f).let { if (it - lo < 1e-6f) lo + 1 else it }
        fun bucket(i: Int) = if (values[i].isNaN()) -1 else (((values[i] - lo) / (hi - lo)) * 15).toInt().coerceIn(0, 15)
        var start = 0
        for (i in 1..pts.size) {
            if (i == pts.size || bucket(i) != bucket(start)) {
                val b = bucket(start)
                val seg = pts.subList(start, minOf(i + 1, pts.size))
                if (seg.size >= 2) map.overlays += Polyline(map).apply {
                    setPoints(seg)
                    outlinePaint.color = if (b < 0) 0xFF9E9E9E.toInt() else ramp(b / 15f).toArgb()
                    outlinePaint.strokeWidth = 5.5f * px; outlinePaint.strokeCap = Paint.Cap.ROUND
                    setOnClickListener { _, _, _ -> false }
                }
                start = i
            }
        }
        map.overlays += marker
        map.overlays += MapEventsOverlay(object : MapEventsReceiver {
            override fun singleTapConfirmedHelper(p: GeoPoint): Boolean {
                var best = 0; var bd = Double.MAX_VALUE
                pts.forEachIndexed { k, g -> val d = (g.latitude - p.latitude).let { it * it } + (g.longitude - p.longitude).let { it * it }; if (d < bd) { bd = d; best = k } }
                pick(best); return true
            }
            override fun longPressHelper(p: GeoPoint) = false
        })
        if (fitted !== rows) {
            fitted = rows
            val box = BoundingBox.fromGeoPointsSafe(pts)
            map.addOnFirstLayoutListener { _, _, _, _, _ -> map.zoomToBoundingBox(box.increaseByScale(1.25f), false) }
            if (map.width > 0) map.zoomToBoundingBox(box.increaseByScale(1.25f), false)
        }
        map.invalidate()
    }
    LaunchedEffect(cursor, rows) {
        rows.getOrNull(cursor)?.let { r ->
            marker.position = GeoPoint(r.lat!!, r.lon!!)
            if (map.width > 0 && !map.boundingBox.contains(marker.position)) map.controller.animateTo(marker.position)
            map.invalidate()
        }
    }
    AndroidView({ map }, modifier)
}

