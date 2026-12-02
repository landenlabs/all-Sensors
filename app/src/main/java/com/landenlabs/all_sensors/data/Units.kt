package com.landenlabs.all_sensors.data

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.pow

/** Pressure physics and unit conversion. Everything stored is SI; these turn it into display values. */
object Units {
    const val STD_HPA = 1013.25f

    /** Station pressure -> sea-level pressure using the international barometric formula. */
    fun seaLevel(stationHpa: Float, altM: Float): Float = (stationHpa / (1 - altM / 44330.8f).toDouble().pow(5.255).toFloat())

    /** Barometric altitude from station pressure and a sea-level reference. */
    fun baroAltitudeM(stationHpa: Float, seaLevelHpa: Float = STD_HPA): Float =
        (44330.8 * (1 - (stationHpa / seaLevelHpa).toDouble().pow(1 / 5.255))).toFloat()

    fun pressureIn(hpa: Float, u: PressureUnit): Float = when (u) {
        PressureUnit.INHG -> hpa * 0.0295300f
        PressureUnit.HPA -> hpa
        PressureUnit.MMHG -> hpa * 0.750062f
        PressureUnit.KPA -> hpa / 10f
    }
    fun pressureDecimals(u: PressureUnit) = when (u) { PressureUnit.INHG -> 2; PressureUnit.HPA -> 1; PressureUnit.MMHG -> 1; PressureUnit.KPA -> 2 }
    fun pressureLabel(u: PressureUnit) = when (u) { PressureUnit.INHG -> "inHg"; PressureUnit.HPA -> "hPa"; PressureUnit.MMHG -> "mmHg"; PressureUnit.KPA -> "kPa" }

    fun temp(c: Float, metric: Boolean) = if (metric) c else c * 9 / 5 + 32
    fun tempLabel(metric: Boolean) = if (metric) "°C" else "°F"
    fun len(m: Float, metric: Boolean) = if (metric) m else m * 3.28084f
    fun lenLabel(metric: Boolean) = if (metric) "m" else "ft"
    fun speed(mps: Float, metric: Boolean) = if (metric) mps * 3.6f else mps * 2.23694f
    fun speedLabel(metric: Boolean) = if (metric) "km/h" else "mph"
    fun dist(m: Double, metric: Boolean) = if (metric) m / 1000 else m / 1609.344
    fun distLabel(metric: Boolean) = if (metric) "km" else "mi"

    fun fmt(v: Float?, decimals: Int): String = if (v == null || v.isNaN()) "—" else "%,.${decimals}f".format(v)

    private val hm = SimpleDateFormat("h:mm a", Locale.getDefault())
    private val dhm = SimpleDateFormat("EEE MMM d, h:mm a", Locale.getDefault())
    private val day = SimpleDateFormat("EEE MMM d", Locale.getDefault())
    fun time(ts: Long): String = hm.format(Date(ts))
    fun dayTime(ts: Long): String = dhm.format(Date(ts))
    fun day(ts: Long): String = day.format(Date(ts))
    fun duration(ms: Long): String {
        val m = ms / 60000; val h = m / 60
        return if (h > 0) "${h}h ${m % 60}m" else "${m}m"
    }
}

/** 3-hour pressure tendency, WMO-style buckets (hPa per 3 h). */
enum class Tendency(val words: String, val arrow: String) {
    RISING_FAST("rising fast", "▲▲"), RISING("rising", "▲"), RISING_SLOW("rising slowly", "↗"), STEADY("steady", "▶"),
    FALLING_SLOW("falling slowly", "↘"), FALLING("falling", "▼"), FALLING_FAST("falling fast", "▼▼");

    /** A plain-language hint, read aloud by TalkBack too. */
    fun outlook(): String = when (this) {
        RISING_FAST -> "Clearing, possibly windy."
        RISING, RISING_SLOW -> "Improving weather likely."
        STEADY -> "No change expected."
        FALLING_SLOW -> "Weather may change in a day or two."
        FALLING -> "Clouds or rain likely within a day."
        FALLING_FAST -> "Expect wind and rain within 12 hours."
    }

    companion object {
        fun of(deltaHpa3h: Float): Tendency {
            val a = abs(deltaHpa3h)
            return when {
                a < 0.5f -> STEADY
                a < 1.5f -> if (deltaHpa3h > 0) RISING_SLOW else FALLING_SLOW
                a < 3.5f -> if (deltaHpa3h > 0) RISING else FALLING
                else -> if (deltaHpa3h > 0) RISING_FAST else FALLING_FAST
            }
        }
    }
}
