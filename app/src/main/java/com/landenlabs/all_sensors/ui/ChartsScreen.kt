package com.landenlabs.all_sensors.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.landenlabs.all_sensors.data.Metric
import com.landenlabs.all_sensors.data.PressureView
import com.landenlabs.all_sensors.data.Units
import kotlinx.coroutines.delay

@Composable
fun ChartsScreen(vm: AppViewModel) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val w by vm.chart.collectAsStateWithLifecycle()
    val range by vm.range.collectAsStateWithLifecycle()
    val cursor by vm.chartCursor.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { while (true) { delay(60_000); vm.tickClock() } }

    val rows = w.rows
    val t = w.times
    val idx = cursor?.let { nearestIndex(t, it) } ?: (t.size - 1)

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Charts", style = MaterialTheme.typography.headlineMedium)
                Text(if (idx in rows.indices) Units.dayTime(rows[idx].ts) + if (cursor == null) " · latest" else "" else "No data in this range",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (cursor != null) IconButton(onClick = { vm.chartCursor.value = null }) { Icon(Icons.Default.MyLocation, "Follow latest") }
        }
        ChipRow(Range.entries, range, { it.label }, { vm.range.value = it; vm.chartCursor.value = null }, Modifier.padding(horizontal = 14.dp, vertical = 4.dp))

        BoxWithConstraints(Modifier.fillMaxSize()) {
            val tall = maxHeight > 700.dp
            val h = if (tall) 170.dp else 120.dp
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (rows.isEmpty()) {
                    Text("Nothing recorded in the last ${range.label}. Start a log on the Live tab, or load demo data in Settings.",
                        Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    return@Column
                }
                val strips = buildList<List<Series>> {
                    if (rows.has(Metric.PRESSURE, s)) add(listOf(Series(Metric.PRESSURE, rows.values(Metric.PRESSURE, s), label = "Pressure · ${s.pressureView.label.lowercase()}")))
                    if (rows.has(Metric.BATT_TEMP, s)) add(listOf(Series(Metric.BATT_TEMP, rows.values(Metric.BATT_TEMP, s), label = "Batt temp"),
                        Series(Metric.BATT_PCT, rows.values(Metric.BATT_PCT, s), axisRight = true, dashed = true, fixed = 0f..100f, label = "level")))
                    if (rows.has(Metric.LIGHT, s)) add(listOf(Series(Metric.LIGHT, rows.values(Metric.LIGHT, s), fixed = 1f..50000f)))
                    if (rows.has(Metric.SOUND, s)) add(listOf(Series(Metric.SOUND, rows.values(Metric.SOUND, s))))
                    if (rows.has(Metric.SPEED, s)) add(listOf(Series(Metric.SPEED, rows.values(Metric.SPEED, s)),
                        Series(Metric.ELEVATION, rows.values(Metric.ELEVATION, s), axisRight = true, dashed = true)))
                }
                if (rows.has(Metric.PRESSURE, s)) Segmented(PressureView.entries, s.pressureView, { it.label }, { v -> vm.update { it.copy(pressureView = v) } }, Modifier.padding(horizontal = 4.dp))
                strips.forEachIndexed { k, series ->
                    StripChart(t, series, w.t0, w.t1, cursor, { vm.chartCursor.value = it }, s,
                        height = if (k == 0) h * 1.4f else h, showXAxis = true, title = series.first().metric.label + " chart")
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}
