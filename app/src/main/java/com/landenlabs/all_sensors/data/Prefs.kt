package com.landenlabs.all_sensors.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode(val label: String) { SYSTEM("System"), LIGHT("Light"), DARK("Dark") }
enum class Contrast(val label: String) { STANDARD("Standard"), HIGH("High contrast") }
enum class PressureUnit(val label: String) { INHG("inHg"), HPA("hPa / mb"), MMHG("mmHg"), KPA("kPa") }
enum class PressureView(val label: String) { SEA_LEVEL("Sea level"), STATION("Station"), ALTITUDE("Altitude") }
enum class AltitudeSource(val label: String) { GPS("GPS"), MANUAL("Manual"), NONE("None (station only)") }

/** Sensors the app knows how to collect. */
enum class SensorKind(val label: String) { PRESSURE("Pressure"), BATTERY("Battery"), LIGHT("Light"), SOUND("Sound"), GPS("GPS") }

data class Settings(
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val contrast: Contrast = Contrast.STANDARD,
    val dynamicColor: Boolean = false,
    /** In-app text size, multiplied with the system font scale. */
    val textScale: Float = 1f,
    val thickLines: Boolean = false,
    val dashedSeries: Boolean = true,
    val metric: Boolean = false,            // false = °F, mi, ft
    val pressureUnit: PressureUnit = PressureUnit.INHG,
    val pressureView: PressureView = PressureView.SEA_LEVEL,
    val altitudeSource: AltitudeSource = AltitudeSource.GPS,
    val manualAltitudeM: Float = 0f,
    val pressureOffsetHpa: Float = 0f,      // calibration
    val soundOffsetDb: Float = 0f,          // calibration
    val logIntervalSec: Int = 300,          // background log schedule
    val sessionIntervalSec: Int = 10,       // session schedule
    val enabled: Set<SensorKind> = SensorKind.entries.toSet(),
    val quietHours: Boolean = false,        // mic off 11 PM – 6 AM
    val retentionDays: Int = 365,
    /** Rolling log ("Last 24 h"): keep this many hours, sampled on the inexact scheduler. */
    val rollingHours: Int = 24,
    val rollingIntervalSec: Int = 300,
    /** Stretch the rolling interval on low battery / Battery Saver. */
    val rollingSaveBattery: Boolean = true,
    /** Log mode: sample every 2 min above 20 mph and every 1 min above 60 mph (needs GPS). */
    val logSpeedBoost: Boolean = true,
)

class Prefs private constructor(ctx: Context) {
    private val sp = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val _s = MutableStateFlow(load())
    val settings: StateFlow<Settings> = _s.asStateFlow()

    fun update(f: (Settings) -> Settings) { val n = f(_s.value); _s.value = n; save(n) }

    private fun load(): Settings {
        val d = Settings()
        fun <E : Enum<E>> e(key: String, def: E, values: Array<E>): E = values.firstOrNull { it.name == sp.getString(key, null) } ?: def
        return Settings(
            theme = e("theme", d.theme, ThemeMode.entries.toTypedArray()),
            contrast = e("contrast", d.contrast, Contrast.entries.toTypedArray()),
            dynamicColor = sp.getBoolean("dynamic", d.dynamicColor),
            textScale = sp.getFloat("textScale", d.textScale),
            thickLines = sp.getBoolean("thick", d.thickLines),
            dashedSeries = sp.getBoolean("dashed", d.dashedSeries),
            metric = sp.getBoolean("metric", d.metric),
            pressureUnit = e("pUnit", d.pressureUnit, PressureUnit.entries.toTypedArray()),
            pressureView = e("pView", d.pressureView, PressureView.entries.toTypedArray()),
            altitudeSource = e("altSrc", d.altitudeSource, AltitudeSource.entries.toTypedArray()),
            manualAltitudeM = sp.getFloat("manualAlt", d.manualAltitudeM),
            pressureOffsetHpa = sp.getFloat("pOffset", d.pressureOffsetHpa),
            soundOffsetDb = sp.getFloat("dbOffset", d.soundOffsetDb),
            logIntervalSec = sp.getInt("logInt", d.logIntervalSec),
            sessionIntervalSec = sp.getInt("sesInt", d.sessionIntervalSec),
            enabled = sp.getStringSet("enabled", null)?.mapNotNull { n -> SensorKind.entries.firstOrNull { it.name == n } }?.toSet() ?: d.enabled,
            quietHours = sp.getBoolean("quiet", d.quietHours),
            retentionDays = sp.getInt("retention", d.retentionDays),
            rollingHours = sp.getInt("rollHrs", d.rollingHours),
            rollingIntervalSec = sp.getInt("rollInt", d.rollingIntervalSec),
            rollingSaveBattery = sp.getBoolean("rollSave", d.rollingSaveBattery),
            logSpeedBoost = sp.getBoolean("logFast", d.logSpeedBoost),
        )
    }

    private fun save(s: Settings) = sp.edit().apply {
        putString("theme", s.theme.name); putString("contrast", s.contrast.name); putBoolean("dynamic", s.dynamicColor)
        putFloat("textScale", s.textScale); putBoolean("thick", s.thickLines); putBoolean("dashed", s.dashedSeries)
        putBoolean("metric", s.metric); putString("pUnit", s.pressureUnit.name); putString("pView", s.pressureView.name)
        putString("altSrc", s.altitudeSource.name); putFloat("manualAlt", s.manualAltitudeM); putFloat("pOffset", s.pressureOffsetHpa)
        putFloat("dbOffset", s.soundOffsetDb); putInt("logInt", s.logIntervalSec); putInt("sesInt", s.sessionIntervalSec)
        putStringSet("enabled", s.enabled.map { it.name }.toSet()); putBoolean("quiet", s.quietHours); putInt("retention", s.retentionDays)
        putInt("rollHrs", s.rollingHours); putInt("rollInt", s.rollingIntervalSec); putBoolean("rollSave", s.rollingSaveBattery)
        putBoolean("logFast", s.logSpeedBoost)
    }.apply()

    companion object {
        @Volatile private var inst: Prefs? = null
        fun get(ctx: Context): Prefs = inst ?: synchronized(this) { inst ?: Prefs(ctx.applicationContext).also { inst = it } }
    }
}
