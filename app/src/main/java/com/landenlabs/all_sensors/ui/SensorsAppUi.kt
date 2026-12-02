package com.landenlabs.all_sensors.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.landenlabs.all_sensors.ui.theme.SensorsTheme

enum class Tab(val label: String, val icon: ImageVector) {
    LIVE("Live", Icons.Default.Sensors), CHARTS("Charts", Icons.AutoMirrored.Filled.ShowChart), MAP("Map", Icons.Default.Map),
    HISTORY("History", Icons.Default.History), SETTINGS("Settings", Icons.Default.Settings), ABOUT("About", Icons.Default.Info)
}

@Composable
fun SensorsAppUi(vm: AppViewModel) {
    val s by vm.settings.collectAsStateWithLifecycle()
    SensorsTheme(s) {
        var tab by rememberSaveable { mutableStateOf(Tab.LIVE) }
        var glance by rememberSaveable { mutableStateOf(false) }
        BackHandler(glance || tab != Tab.LIVE) { if (glance) glance = false else tab = Tab.LIVE }
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            NavigationSuiteScaffold(
                navigationSuiteItems = {
                    Tab.entries.forEach { t ->
                        item(selected = t == tab && !glance, onClick = { tab = t; glance = false }, icon = { Icon(t.icon, null) }, label = { NavLabel(t.label) })
                    }
                },
                modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing),
            ) {
                Box(Modifier.fillMaxSize()) {
                    if (glance) GlanceScreen(vm) { glance = false }
                    else when (tab) {
                        Tab.LIVE -> LiveScreen(vm) { glance = true }
                        Tab.CHARTS -> ChartsScreen(vm)
                        Tab.MAP -> MapScreen(vm)
                        Tab.HISTORY -> HistoryScreen(vm) { tab = Tab.MAP }
                        Tab.SETTINGS -> SettingsScreen(vm)
                        Tab.ABOUT -> AboutScreen(vm)
                    }
                }
            }
        }
    }
}

/** Nav labels grow with text size only up to 130%, so the rail / bar never overflows. */
@Composable
private fun NavLabel(text: String) {
    val fs = androidx.compose.ui.platform.LocalDensity.current.fontScale
    val base = MaterialTheme.typography.labelMedium
    Text(text, maxLines = 1, softWrap = false, style = base.copy(fontSize = base.fontSize * kotlin.math.min(1f, 1.3f / fs)))
}
