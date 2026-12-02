package com.landenlabs.all_sensors.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.landenlabs.all_sensors.data.Export
import com.landenlabs.all_sensors.data.Session
import com.landenlabs.all_sensors.data.Units
import kotlinx.coroutines.launch

@Composable
fun HistoryScreen(vm: AppViewModel, onShowMap: () -> Unit) {
    val sessions by vm.sessions.collectAsStateWithLifecycle()
    val rec by vm.rec.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var confirm by remember { mutableStateOf<Session?>(null) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Text("History", style = MaterialTheme.typography.headlineMedium)
            Text("${sessions.size} recordings · ${sessions.sumOf { it.count }} samples", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { scope.launch { val now = System.currentTimeMillis()
                    Export.share(ctx, "sensors_last30d.csv", "text/csv", Export.csv(vm.rangeRows(now - 30 * 86_400_000L, now))) } }) { Text("Export last 30 days (CSV)") }
            }
        }
        items(sessions, key = { it.id }) { s ->
            var menu by remember { mutableStateOf(false) }
            SCard(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(s.name + if (rec.active && rec.sessionId == s.id) "  ● recording" else "", style = MaterialTheme.typography.titleSmall)
                        Text("${Units.dayTime(s.start)} · ${Units.duration((s.end ?: System.currentTimeMillis()) - s.start)} · every ${com.landenlabs.all_sensors.collect.RecordingService.intervalText(s.intervalSec)}",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("${s.count} samples · ${s.fixes} geotagged", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (s.fixes > 1) IconButton(onClick = { vm.mapSessionId.value = s.id; vm.mapCursor.value = null; onShowMap() }) { Icon(Icons.Default.Map, "Show on map") }
                    IconButton(onClick = { menu = true }) { Icon(Icons.Default.Share, "Export") }
                    DropdownMenu(menu, { menu = false }) {
                        DropdownMenuItem(text = { Text("CSV (all columns)") }, onClick = { menu = false
                            scope.launch { Export.share(ctx, "${s.name}.csv", "text/csv", Export.csv(vm.sessionRows(s.id))) } })
                        if (s.fixes > 0) DropdownMenuItem(text = { Text("GPX track (with pressure)") }, onClick = { menu = false
                            scope.launch { Export.share(ctx, "${s.name}.gpx", "application/gpx+xml", Export.gpx(s.name, vm.sessionRows(s.id))) } })
                    }
                    if (!(rec.active && rec.sessionId == s.id)) IconButton(onClick = { confirm = s }) { Icon(Icons.Default.Delete, "Delete") }
                }
            }
        }
    }
    confirm?.let { s ->
        AlertDialog(onDismissRequest = { confirm = null }, title = { Text("Delete recording?") }, text = { Text("${s.name} and its ${s.count} samples will be removed.") },
            confirmButton = { TextButton(onClick = { vm.deleteSession(s.id); confirm = null }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Cancel") } })
    }
}
