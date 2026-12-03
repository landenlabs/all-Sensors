package com.landenlabs.all_sensors.collect

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.BatteryManager
import android.os.Build
import android.os.Looper
import androidx.core.content.ContextCompat
import com.landenlabs.all_sensors.data.Reading
import com.landenlabs.all_sensors.data.SensorKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sqrt

/** What this device can measure. Sensors that aren't present are hidden in the UI. */
data class Availability(
    val pressure: Boolean, val light: Boolean, val mic: Boolean, val gps: Boolean,
    val micPermission: Boolean, val locationPermission: Boolean,
) {
    fun has(k: SensorKind) = when (k) {
        SensorKind.PRESSURE -> pressure; SensorKind.LIGHT -> light; SensorKind.SOUND -> mic
        SensorKind.GPS -> gps; SensorKind.BATTERY -> true
    }
}

/**
 * One-shot readers for each sensor. Each call registers, takes a short burst, and unregisters,
 * so nothing stays powered between scheduled samples.
 */
class Sampler(private val ctx: Context) {
    private val sm = ctx.getSystemService(SensorManager::class.java)
    private val lm = ctx.getSystemService(LocationManager::class.java)

    fun availability(): Availability {
        val pm = ctx.packageManager
        return Availability(
            pressure = sm.getDefaultSensor(Sensor.TYPE_PRESSURE) != null,
            light = sm.getDefaultSensor(Sensor.TYPE_LIGHT) != null,
            mic = pm.hasSystemFeature(PackageManager.FEATURE_MICROPHONE),
            gps = pm.hasSystemFeature(PackageManager.FEATURE_LOCATION),
            micPermission = granted(Manifest.permission.RECORD_AUDIO),
            locationPermission = granted(Manifest.permission.ACCESS_FINE_LOCATION) || granted(Manifest.permission.ACCESS_COARSE_LOCATION),
        )
    }

    private fun granted(p: String) = ContextCompat.checkSelfPermission(ctx, p) == PackageManager.PERMISSION_GRANTED

    /** Median of a ~1.5 s burst: rejects the odd spike some barometers produce on wake. */
    suspend fun pressureHpa(): Float? = burst(Sensor.TYPE_PRESSURE, 1500, 12)?.let { v -> v.sorted()[v.size / 2] }

    suspend fun lux(): Float? = burst(Sensor.TYPE_LIGHT, 1200, 3)?.let { v -> v.sorted()[v.size / 2] }

    private suspend fun burst(type: Int, ms: Long, maxN: Int): List<Float>? {
        val s = sm.getDefaultSensor(type) ?: return null
        val got = ArrayList<Float>()
        withTimeoutOrNull(ms) {
            suspendCancellableCoroutine { cont ->
                val l = object : SensorEventListener {
                    override fun onSensorChanged(e: SensorEvent) {
                        got.add(e.values[0])
                        if (got.size >= maxN && cont.isActive) { sm.unregisterListener(this); cont.resume(Unit) }
                    }
                    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
                }
                sm.registerListener(l, s, SensorManager.SENSOR_DELAY_UI)
                cont.invokeOnCancellation { sm.unregisterListener(l) }
            }
        }
        return got.ifEmpty { null }
    }

    /** Battery level (%) and temperature (°C) from the sticky broadcast — no receiver kept. */
    fun battery(): Pair<Float?, Float?> {
        val i: Intent = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return null to null
        val lvl = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1); val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        val t = i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
        return (if (lvl >= 0) lvl * 100f / scale else null) to (if (t != Int.MIN_VALUE) t / 10f else null)
    }

    /** Plugged in (or full on the charger). */
    fun charging(): Boolean {
        val i = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return false
        val st = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        return st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL
    }

    /**
     * Sound level over [ms]: RMS of the samples as dBFS, shifted by +90 to approximate dB SPL
     * on a typical phone mic. Uncalibrated; Settings has an offset. Only the number is kept.
     */
    @SuppressLint("MissingPermission")
    suspend fun soundDb(ms: Int = 1000): Float? = withContext(Dispatchers.IO) {
        if (!granted(Manifest.permission.RECORD_AUDIO)) return@withContext null
        val rate = 44100
        val minBuf = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (minBuf <= 0) return@withContext null
        val rec = try {
            AudioRecord(MediaRecorder.AudioSource.MIC, rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, max(minBuf, rate / 5))
        } catch (_: Exception) { return@withContext null }
        try {
            if (rec.state != AudioRecord.STATE_INITIALIZED) return@withContext null
            rec.startRecording()
            val buf = ShortArray(rate / 10)
            var total = 0; var sumSq = 0.0; var skip = 2 // drop the first 200 ms (AGC / click)
            while (total < rate * ms / 1000) {
                val n = rec.read(buf, 0, buf.size)
                if (n <= 0) break
                if (skip-- > 0) continue
                for (k in 0 until n) { val v = buf[k] / 32768.0; sumSq += v * v }
                total += n
            }
            if (total == 0) null else {
                val rms = sqrt(sumSq / total)
                (20 * log10(max(rms, 1e-6)) + 90).toFloat()
            }
        } finally {
            runCatching { rec.stop() }; rec.release()
        }
    }

    @SuppressLint("MissingPermission")
    fun lastKnownLocation(): Location? {
        if (!availability().locationPermission) return null
        return listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, "fused")
            .mapNotNull { p -> runCatching { lm.getLastKnownLocation(p) }.getOrNull() }
            .maxByOrNull { it.time }
    }

    /** A quick sample of everything enabled (no GPS fix wait). Used by Live when not recording. */
    suspend fun quick(enabled: Set<SensorKind>, loc: Location?): Reading {
        val (pct, temp) = if (SensorKind.BATTERY in enabled) battery() else null to null
        return Reading(
            ts = System.currentTimeMillis(),
            pressureHpa = if (SensorKind.PRESSURE in enabled) pressureHpa() else null,
            battTempC = temp, battPct = pct,
            lux = if (SensorKind.LIGHT in enabled) lux() else null,
            db = if (SensorKind.SOUND in enabled) soundDb(600) else null,
            lat = loc?.latitude, lon = loc?.longitude, altM = loc?.altitudeMsl(), accM = loc?.accuracy,
            speedMps = loc?.takeIf { it.hasSpeed() }?.speed,
        )
    }
}

/** Mean-sea-level altitude when the platform provides it (API 34+), else WGS84 ellipsoid altitude. */
fun Location.altitudeMsl(): Float? = when {
    Build.VERSION.SDK_INT >= 34 && hasMslAltitude() -> mslAltitudeMeters.toFloat()
    hasAltitude() -> altitude.toFloat()
    else -> null
}

/**
 * Keeps the freshest fix from GPS and network while a recording runs. With [passive] it never
 * powers a radio itself, and only picks up fixes that other apps request (the rolling log).
 */
class LocationTracker(private val ctx: Context) : LocationListener {
    private val lm = ctx.getSystemService(LocationManager::class.java)
    @Volatile var latest: Location? = null; private set
    /** Called on the main thread for every fix kept (the Log speed boost uses it as a clock while moving). */
    var onFix: ((Location) -> Unit)? = null

    @SuppressLint("MissingPermission")
    fun start(minTimeMs: Long, passive: Boolean = false) {
        latest = Sampler(ctx).lastKnownLocation()
        val providers = if (passive) listOf(LocationManager.PASSIVE_PROVIDER)
            else lm.getProviders(true).filter { it == LocationManager.GPS_PROVIDER || it == LocationManager.NETWORK_PROVIDER }
        providers.forEach { p -> runCatching { lm.requestLocationUpdates(p, minTimeMs, 0f, this, Looper.getMainLooper()) } }
    }

    fun stop() { runCatching { lm.removeUpdates(this) } }

    override fun onLocationChanged(l: Location) {
        val cur = latest
        // Prefer GPS; accept network only when GPS is stale (> 30 s) or much less accurate.
        if (cur == null || l.provider == LocationManager.GPS_PROVIDER || l.time - cur.time > 30_000 || l.accuracy < cur.accuracy) {
            latest = l; onFix?.invoke(l)
        }
    }
    override fun onProviderEnabled(provider: String) {}
    override fun onProviderDisabled(provider: String) {}
    @Deprecated("Deprecated in Java") override fun onStatusChanged(provider: String?, status: Int, extras: android.os.Bundle?) {}
}
