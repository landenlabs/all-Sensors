package com.landenlabs.all_sensors

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.landenlabs.all_sensors.ui.AppViewModel
import com.landenlabs.all_sensors.ui.SensorsAppUi

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent { SensorsAppUi(vm) }
    }

    override fun onResume() {
        super.onResume()
        vm.refreshAvailability()
        vm.tickClock()
    }
}
