package com.landenlabs.all_sensors.data

/** A plottable value derived from a [Reading] and converted to the user's units. */
enum class Metric(val label: String, val kind: SensorKind, val log: Boolean = false) {
    PRESSURE("Pressure", SensorKind.PRESSURE),
    BATT_TEMP("Battery temp", SensorKind.BATTERY),
    BATT_PCT("Battery level", SensorKind.BATTERY),
    LIGHT("Light", SensorKind.LIGHT, log = true),
    SOUND("Sound", SensorKind.SOUND),
    SPEED("Speed", SensorKind.GPS),
    ELEVATION("Elevation", SensorKind.GPS),
    SLOPE("Slope", SensorKind.GPS);

    fun value(r: Reading, s: Settings): Float? = when (this) {
        PRESSURE -> r.pressureHpa?.let { pressureDisplay(it + s.pressureOffsetHpa, r.altM, s) }
        BATT_TEMP -> r.battTempC?.let { Units.temp(it, s.metric) }
        BATT_PCT -> r.battPct
        LIGHT -> r.lux
        SOUND -> r.db?.let { it + s.soundOffsetDb }
        SPEED -> r.speedMps?.let { Units.speed(it, s.metric) }
        ELEVATION -> r.altM?.let { Units.len(it, s.metric) }
        SLOPE -> r.slopePct
    }

    fun unit(s: Settings): String = when (this) {
        PRESSURE -> if (s.pressureView == PressureView.ALTITUDE) Units.lenLabel(s.metric) else Units.pressureLabel(s.pressureUnit)
        BATT_TEMP -> Units.tempLabel(s.metric)
        BATT_PCT -> "%"
        LIGHT -> "lux"
        SOUND -> "dB"
        SPEED -> Units.speedLabel(s.metric)
        ELEVATION -> Units.lenLabel(s.metric)
        SLOPE -> "%"
    }

    fun decimals(s: Settings): Int = when (this) {
        PRESSURE -> if (s.pressureView == PressureView.ALTITUDE) 0 else Units.pressureDecimals(s.pressureUnit)
        BATT_TEMP -> 1
        SLOPE -> 1
        else -> 0
    }

    fun format(v: Float?, s: Settings) = Units.fmt(v, decimals(s))

    companion object {
        /** Station hPa -> what the user asked to see (sea level / station / altitude), in their units. */
        fun pressureDisplay(stationHpa: Float, gpsAltM: Float?, s: Settings): Float = when (s.pressureView) {
            PressureView.STATION -> Units.pressureIn(stationHpa, s.pressureUnit)
            PressureView.SEA_LEVEL -> Units.pressureIn(seaLevelHpa(stationHpa, gpsAltM, s), s.pressureUnit)
            PressureView.ALTITUDE -> Units.len(Units.baroAltitudeM(stationHpa), s.metric)
        }

        fun altitudeFor(gpsAltM: Float?, s: Settings): Float? = when (s.altitudeSource) {
            AltitudeSource.GPS -> gpsAltM ?: s.manualAltitudeM.takeIf { it != 0f }
            AltitudeSource.MANUAL -> s.manualAltitudeM
            AltitudeSource.NONE -> null
        }

        fun seaLevelHpa(stationHpa: Float, gpsAltM: Float?, s: Settings): Float =
            altitudeFor(gpsAltM, s)?.let { Units.seaLevel(stationHpa, it) } ?: stationHpa
    }
}
