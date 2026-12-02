package com.landenlabs.all_sensors

import android.app.Application
import com.landenlabs.all_sensors.collect.RecordingService
import org.osmdroid.config.Configuration

class SensorsApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // osmdroid must know its user agent and cache location before the first MapView is made.
        Configuration.getInstance().apply {
            userAgentValue = packageName
            tileDownloadThreads = 4
            isDebugTileProviders = false
        }
        Configuration.getInstance().getOsmdroidTileCache(this)
        RecordingService.ensureChannel(this)
    }
}
