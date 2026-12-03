package com.landenlabs.all_sensors.collect

import org.junit.Assert.assertEquals
import org.junit.Test

class IntervalRulesTest {
    private val mph = 0.44704f

    @Test fun speedBoost() {
        assertEquals(300, RecordingService.speedInterval(300, null))
        assertEquals(300, RecordingService.speedInterval(300, 19f * mph))
        assertEquals(120, RecordingService.speedInterval(300, 21f * mph))
        assertEquals(120, RecordingService.speedInterval(300, 59f * mph))
        assertEquals(60, RecordingService.speedInterval(300, 61f * mph))
        // Never slower than the user's own interval.
        assertEquals(60, RecordingService.speedInterval(60, 30f * mph))
    }

    @Test fun batteryBackOff() {
        assertEquals(1, RecordingService.slowFactor(80f, charging = false, powerSave = false))
        assertEquals(2, RecordingService.slowFactor(80f, charging = false, powerSave = true))
        assertEquals(2, RecordingService.slowFactor(25f, charging = false, powerSave = false))
        assertEquals(4, RecordingService.slowFactor(10f, charging = false, powerSave = false))
        assertEquals(1, RecordingService.slowFactor(10f, charging = true, powerSave = true))
    }
}
