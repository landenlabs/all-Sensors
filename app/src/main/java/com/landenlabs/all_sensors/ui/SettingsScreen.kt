package com.landenlabs.all_sensors.ui

import android.app.AlarmManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings as AndroidSettings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.landenlabs.all_sensors.collect.RecordingService
import com.landenlabs.all_sensors.data.AltitudeSource
import com.landenlabs.all_sensors.data.Contrast
import com.landenlabs.all_sensors.data.PressureUnit
import com.landenlabs.all_sensors.data.PressureView
import com.landenlabs.all_sensors.data.SensorKind
import com.landenlabs.all_sensors.data.ThemeMode
import com.landenlabs.all_sensors.data.Units

@Composable
fun SettingsScreen(vm: AppViewModel) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val av by vm.availability.collectAsStateWithLifecycle()
    val rec by vm.rec.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    var stats by remember { mutableStateOf<Pair<Int, Long?>?>(null) }
    var busy by remember { mutableStateOf(false) }
    var confirmWipe by remember { mutableStateOf(false) }
    val sessions by vm.sessions.collectAsStateWithLifecycle()
    LaunchedEffect(sessions) { stats = vm.dbStats() }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp).widthIn(max = 720.dp)) {
        Text("Settings", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(top = 10.dp))

        SectionLabel("Appearance")
        SCard(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Segmented(ThemeMode.entries, s.theme, { it.label }, { v -> vm.update { it.copy(theme = v) } })
            Segmented(Contrast.entries, s.contrast, { it.label }, { v -> vm.update { it.copy(contrast = v) } })
            if (Build.VERSION.SDK_INT >= 31 && s.contrast == Contrast.STANDARD) Toggle("Wallpaper colours (dynamic)", s.dynamicColor) { v -> vm.update { it.copy(dynamicColor = v) } }
            Text("Text size ${(s.textScale * 100).toInt()}%  ·  with system: ${(s.textScale * ctx.resources.configuration.fontScale * 100).toInt()}%", style = MaterialTheme.typography.bodyMedium)
            Slider(s.textScale, { v -> vm.update { it.copy(textScale = (v * 20).toInt() / 20f) } }, valueRange = 0.85f..2f, steps = 22)
            Toggle("Thick chart lines", s.thickLines) { v -> vm.update { it.copy(thickLines = v) } }
            Toggle("Dashed second series", s.dashedSeries, "So paired lines read without colour") { v -> vm.update { it.copy(dashedSeries = v) } }
        } }

        SectionLabel("Units")
        SCard(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Pressure", style = MaterialTheme.typography.labelLarge)
            Segmented(PressureUnit.entries, s.pressureUnit, { Units.pressureLabel(it) }, { v -> vm.update { it.copy(pressureUnit = v) } })
            Segmented(PressureView.entries, s.pressureView, { it.label }, { v -> vm.update { it.copy(pressureView = v) } })
            Toggle("Metric (°C, km, m)", s.metric, "Off: °F, mi, ft") { v -> vm.update { it.copy(metric = v) } }
        } }

        SectionLabel("Pressure calibration")
        SCard(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Altitude for sea-level pressure", style = MaterialTheme.typography.labelLarge)
            Segmented(AltitudeSource.entries, s.altitudeSource, { it.label.substringBefore(" (") }, { v -> vm.update { it.copy(altitudeSource = v) } })
            if (s.altitudeSource != AltitudeSource.NONE) {
                Text("Manual / fallback altitude: ${Units.fmt(Units.len(s.manualAltitudeM, s.metric), 0)} ${Units.lenLabel(s.metric)}", style = MaterialTheme.typography.bodyMedium)
                Slider(s.manualAltitudeM, { v -> vm.update { it.copy(manualAltitudeM = (v / 5).toInt() * 5f) } }, valueRange = 0f..3000f)
            }
            Text("Offset ${"%+.1f".format(s.pressureOffsetHpa)} hPa (${"%+.3f".format(s.pressureOffsetHpa * 0.02953f)} inHg). Match a nearby airport report.", style = MaterialTheme.typography.bodyMedium)
            Slider(s.pressureOffsetHpa, { v -> vm.update { it.copy(pressureOffsetHpa = (v * 10).toInt() / 10f) } }, valueRange = -10f..10f)
            Text("Sound offset ${"%+.0f".format(s.soundOffsetDb)} dB", style = MaterialTheme.typography.bodyMedium)
            Slider(s.soundOffsetDb, { v -> vm.update { it.copy(soundOffsetDb = v.toInt().toFloat()) } }, valueRange = -20f..20f)
        } }

        SectionLabel("Collection")
        SCard(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Background log interval", style = MaterialTheme.typography.labelLarge)
            ChipRow(listOf(60, 300, 600, 900, 1800, 3600), s.logIntervalSec, { RecordingService.intervalText(it) }, { v -> vm.update { it.copy(logIntervalSec = v) } })
            Toggle("Log faster while moving", s.logSpeedBoost, "With GPS: every 2 min above 20 mph, every 1 min above 60 mph") { v -> vm.update { it.copy(logSpeedBoost = v) } }
            Text("Session interval", style = MaterialTheme.typography.labelLarge)
            ChipRow(listOf(1, 5, 10, 20, 30, 60), s.sessionIntervalSec, { RecordingService.intervalText(it) }, { v -> vm.update { it.copy(sessionIntervalSec = v) } })
            Text("Rolling log (${RecordingService.rollingName(s.rollingHours)}) keeps", style = MaterialTheme.typography.labelLarge)
            ChipRow(listOf(6, 12, 24, 48, 72, 168), s.rollingHours, { if (it < 48) "$it h" else "${it / 24} d" }, { v -> vm.update { it.copy(rollingHours = v) } })
            Text("Rolling log interval (approximate)", style = MaterialTheme.typography.labelLarge)
            ChipRow(listOf(60, 300, 600, 900, 1800), s.rollingIntervalSec, { RecordingService.intervalText(it) }, { v -> vm.update { it.copy(rollingIntervalSec = v) } })
            val n = s.rollingHours * 3600 / s.rollingIntervalSec
            Text("Up to $n samples, about ${maxOf(1, n * 120 / 1024)} KB. Uses the inexact scheduler, so the screen-off spacing can stretch to 10–15 min. Location is passive only (fixes other apps request).",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Toggle("Rolling log: save battery", s.rollingSaveBattery, "×2 interval below 30 % or in Battery Saver; ×4 and no mic below 15 %; full speed while charging") { v -> vm.update { it.copy(rollingSaveBattery = v) } }
            if (rec.active) Text("Interval changes apply to the next recording.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            SensorKind.entries.forEach { k ->
                val has = av.has(k)
                Toggle(k.label, k in s.enabled && has, when {
                    !has -> "Not on this device"
                    k == SensorKind.GPS && !av.locationPermission -> "Location permission not granted"
                    k == SensorKind.SOUND && !av.micPermission -> "Microphone permission not granted"
                    k == SensorKind.PRESSURE -> "Median of a 1.5 s burst"
                    k == SensorKind.SOUND -> "1 s RMS level, uncalibrated; no audio kept"
                    else -> null
                }, enabled = has) { v -> vm.update { it.copy(enabled = if (v) it.enabled + k else it.enabled - k) } }
            }
            Toggle("Quiet hours (mic off 11 PM – 6 AM)", s.quietHours) { v -> vm.update { it.copy(quietHours = v) } }
            if (Build.VERSION.SDK_INT >= 31 && !ctx.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Exact alarms are off, so long-interval samples may drift several minutes while the screen is off.", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                    FilledTonalButton(onClick = { ctx.startActivity(Intent(AndroidSettings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + ctx.packageName))) }) { Text("Allow") }
                }
            }
            OutlinedButton(onClick = { ctx.startActivity(Intent(AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + ctx.packageName))) }) {
                Text("App permissions & battery (set Unrestricted)")
            }
        } }

        SectionLabel("Data")
        SCard(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            stats?.let { (n, first) -> Text("$n samples stored" + (first?.let { " since ${Units.day(it)}" } ?: ""), style = MaterialTheme.typography.bodyMedium) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(enabled = !busy, onClick = { busy = true; vm.loadDemo { busy = false } }) { Text(if (busy) "Generating…" else "Load demo data") }
                OutlinedButton(onClick = { confirmWipe = true }, enabled = !rec.active) { Text("Delete all") }
            }
            Text("Demo data: 3 days of 5-minute logging with a passing front, plus a geotagged 50-minute bike ride near your last known location.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Google Drive upload and remote phones are planned. For now, History › Share exports CSV or GPX.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } }
        Spacer(Modifier.height(24.dp))
    }
    if (confirmWipe) AlertDialog(onDismissRequest = { confirmWipe = false }, title = { Text("Delete all data?") },
        text = { Text("Every recording and sample on this device will be removed.") },
        confirmButton = { TextButton(onClick = { vm.deleteAll(); confirmWipe = false }) { Text("Delete") } },
        dismissButton = { TextButton(onClick = { confirmWipe = false }) { Text("Cancel") } })
}

@Composable
private fun Toggle(label: String, on: Boolean, sub: String? = null, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge, color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
            sub?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        Switch(on, onChange, enabled = enabled)
    }
}
