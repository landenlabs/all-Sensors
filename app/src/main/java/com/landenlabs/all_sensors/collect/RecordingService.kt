package com.landenlabs.all_sensors.collect

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.location.Location
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.landenlabs.all_sensors.MainActivity
import com.landenlabs.all_sensors.R
import com.landenlabs.all_sensors.data.Db
import com.landenlabs.all_sensors.data.Metric
import com.landenlabs.all_sensors.data.Prefs
import com.landenlabs.all_sensors.data.Reading
import com.landenlabs.all_sensors.data.SensorKind
import com.landenlabs.all_sensors.data.Units
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Calendar

/** Recording state the UI observes. */
data class RecState(
    val active: Boolean = false,
    val sessionId: Long = 0,
    val mode: String = MODE_LOG,
    val intervalSec: Int = 0,
    val started: Long = 0,
    val samples: Int = 0,
    val last: Reading? = null,
)

const val MODE_LOG = "log"
const val MODE_SESSION = "session"

/**
 * Foreground service that samples on a schedule.
 *
 * - Intervals under a minute ("session") hold a partial wake lock and just delay between samples.
 * - Longer intervals ("log") let the CPU sleep: an exact alarm (or inexact if the user hasn't
 *   allowed exact alarms) wakes [SampleAlarmReceiver], which nudges the loop here. The loop also
 *   has its own timer, so whichever fires first takes the sample.
 *
 * The FGS type is built from what's granted: location (GPS), microphone (sound), and special use
 * (pressure / light / battery only). Android 14+ requires the matching permission at start.
 */
class RecordingService : LifecycleService() {

    private val tick = Channel<Unit>(Channel.CONFLATED)
    private var loop: Job? = null
    private var wake: PowerManager.WakeLock? = null
    private var tracker: LocationTracker? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        when (intent?.action) {
            ACTION_START -> begin(intent.getStringExtra(EXTRA_MODE) ?: MODE_LOG, intent.getStringExtra(EXTRA_NAME))
            ACTION_STOP -> { finish(); return START_NOT_STICKY }
            ACTION_TICK -> tick.trySend(Unit)
            null -> if (!_state.value.active) { stopSelf(); return START_NOT_STICKY }  // restarted by the system without state
        }
        return START_NOT_STICKY
    }

    private fun begin(mode: String, name: String?) {
        if (_state.value.active) return
        val prefs = Prefs.get(this).settings.value
        val sampler = Sampler(this)
        val av = sampler.availability()
        val interval = if (mode == MODE_SESSION) prefs.sessionIntervalSec else prefs.logIntervalSec
        val useGps = SensorKind.GPS in prefs.enabled && av.locationPermission
        val useMic = SensorKind.SOUND in prefs.enabled && av.micPermission && av.mic

        var type = 0
        if (useGps) type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
        if (useMic && Build.VERSION.SDK_INT >= 30) type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        if (Build.VERSION.SDK_INT >= 34) type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        ensureChannel(this)
        val now = System.currentTimeMillis()
        try {
            ServiceCompat.startForeground(this, NOTIF_ID, notification("Starting…", ""), type)
        } catch (e: Exception) {
            _state.value = RecState(); stopSelf(); return
        }

        val db = Db.get(this)
        val label = name ?: if (mode == MODE_SESSION) "Session ${Units.dayTime(now)}" else "Log ${Units.day(now)}"
        val sid = db.startSession(label, now, interval, mode)
        _state.value = RecState(true, sid, mode, interval, now)

        if (useGps) tracker = LocationTracker(this).also { it.start(minOf(interval * 1000L, 5_000L)) }
        if (interval < 60) wakeLock(0)

        loop = lifecycleScope.launch {
            var prevFix: Reading? = db.lastFix(sid)
            while (isActive) {
                val t0 = SystemClock.elapsedRealtime()
                if (interval >= 60) wakeLock(20_000)
                val s = Prefs.get(this@RecordingService).settings.value
                val quiet = s.quietHours && Calendar.getInstance().get(Calendar.HOUR_OF_DAY).let { it >= 23 || it < 6 }
                val loc: Location? = tracker?.latest?.takeIf { System.currentTimeMillis() - it.time < maxOf(interval * 2_000L, 30_000L) }
                val (pct, temp) = if (SensorKind.BATTERY in s.enabled) sampler.battery() else null to null
                var r = Reading(
                    ts = System.currentTimeMillis(), sessionId = sid,
                    pressureHpa = if (SensorKind.PRESSURE in s.enabled) sampler.pressureHpa() else null,
                    battTempC = temp, battPct = pct,
                    lux = if (SensorKind.LIGHT in s.enabled) sampler.lux() else null,
                    db = if (useMic && !quiet && SensorKind.SOUND in s.enabled) sampler.soundDb() else null,
                    lat = loc?.latitude, lon = loc?.longitude, altM = loc?.altitudeMsl(), accM = loc?.accuracy,
                    speedMps = loc?.takeIf { it.hasSpeed() }?.speed,
                )
                r = r.copy(slopePct = slope(prevFix, r))
                if (r.hasFix) prevFix = r
                db.insert(r)
                _state.value = _state.value.copy(samples = _state.value.samples + 1, last = r)
                notify(r)
                if (interval >= 60) { releaseWake(); scheduleAlarm(interval) }
                val wait = interval * 1000L - (SystemClock.elapsedRealtime() - t0)
                withTimeoutOrNull(maxOf(wait, 500L)) { tick.receive() }
            }
        }
    }

    /** Grade between this fix and the previous one, only when we moved far enough for it to mean something. */
    private fun slope(prev: Reading?, cur: Reading): Float? {
        if (prev == null || !cur.hasFix || prev.altM == null || cur.altM == null) return null
        val d = FloatArray(1)
        Location.distanceBetween(prev.lat!!, prev.lon!!, cur.lat!!, cur.lon!!, d)
        // Wi-Fi / cell fixes wander tens of metres: only trust accurate fixes, over a distance well past their error.
        val acc = maxOf(prev.accM ?: 99f, cur.accM ?: 99f)
        if (acc > 25f || d[0] < maxOf(8f, 3 * acc)) return null
        return ((cur.altM - prev.altM) / d[0] * 100f).coerceIn(-40f, 40f)
    }

    private fun finish() {
        loop?.cancel(); loop = null
        tracker?.stop(); tracker = null
        cancelAlarm(); releaseWake()
        val st = _state.value
        if (st.active) Db.get(this).endSession(st.sessionId, System.currentTimeMillis())
        _state.value = RecState()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        if (_state.value.active) finish()
        super.onDestroy()
    }

    // ---------------- wake + alarm ----------------
    private fun wakeLock(timeoutMs: Long) {
        if (wake?.isHeld == true) return
        wake = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "sensors:sample").apply {
            setReferenceCounted(false)
            if (timeoutMs > 0) acquire(timeoutMs) else acquire(12 * 60 * 60 * 1000L)
        }
    }
    private fun releaseWake() { wake?.let { if (it.isHeld) it.release() }; wake = null }

    private fun alarmIntent() = PendingIntent.getBroadcast(this, 1, Intent(this, SampleAlarmReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    private fun scheduleAlarm(intervalSec: Int) {
        val am = getSystemService(AlarmManager::class.java)
        val at = SystemClock.elapsedRealtime() + intervalSec * 1000L
        val exact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
        if (exact) am.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, alarmIntent())
        else am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, alarmIntent())
    }
    private fun cancelAlarm() = getSystemService(AlarmManager::class.java).cancel(alarmIntent())

    // ---------------- notification ----------------
    private fun notify(r: Reading) {
        val s = Prefs.get(this).settings.value
        val parts = buildList {
            r.pressureHpa?.let { add(Metric.PRESSURE.format(Metric.PRESSURE.value(r, s), s) + " " + Metric.PRESSURE.unit(s)) }
            r.db?.let { add("%.0f dB".format(it + s.soundOffsetDb)) }
            r.lux?.let { add("%.0f lux".format(it)) }
            r.speedMps?.let { add(Metric.SPEED.format(Metric.SPEED.value(r, s), s) + " " + Metric.SPEED.unit(s)) }
            r.battPct?.let { add("%.0f%%".format(it)) }
        }
        val st = _state.value
        val title = "Recording · every ${intervalText(st.intervalSec)} · ${st.samples} samples"
        getSystemService(NotificationManager::class.java).notify(NOTIF_ID, notification(title, parts.joinToString(" · ")))
    }

    private fun notification(title: String, text: String): Notification {
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 2, Intent(this, RecordingService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE)
        val now = PendingIntent.getService(this, 3, Intent(this, RecordingService::class.java).setAction(ACTION_TICK), PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title).setContentText(text)
            .setOngoing(true).setOnlyAlertOnce(true).setSilent(true)
            .setContentIntent(open)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(0, "Sample now", now)
            .addAction(0, "Stop", stop)
            .build()
    }

    companion object {
        const val ACTION_START = "start"; const val ACTION_STOP = "stop"; const val ACTION_TICK = "tick"
        const val EXTRA_MODE = "mode"; const val EXTRA_NAME = "name"
        private const val NOTIF_ID = 7; private const val CHANNEL = "recording"

        private val _state = MutableStateFlow(RecState())
        val state: StateFlow<RecState> = _state.asStateFlow()

        fun start(ctx: Context, mode: String, name: String? = null) =
            ContextCompat.startForegroundService(ctx, Intent(ctx, RecordingService::class.java).setAction(ACTION_START).putExtra(EXTRA_MODE, mode).putExtra(EXTRA_NAME, name))

        fun stop(ctx: Context) = ctx.startService(Intent(ctx, RecordingService::class.java).setAction(ACTION_STOP))

        internal fun tick(ctx: Context) {
            if (_state.value.active) runCatching { ctx.startService(Intent(ctx, RecordingService::class.java).setAction(ACTION_TICK)) }
        }

        fun ensureChannel(ctx: Context) {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            if (nm.getNotificationChannel(CHANNEL) == null)
                nm.createNotificationChannel(NotificationChannel(CHANNEL, "Recording", NotificationManager.IMPORTANCE_LOW).apply { description = "Shown while sensors are being logged" })
        }

        fun intervalText(sec: Int) = when {
            sec < 60 -> "$sec s"
            sec < 3600 -> "${sec / 60} min"
            else -> "${sec / 3600} h"
        }
    }
}

/** Wakes the recording loop for the next scheduled sample (long intervals only). */
class SampleAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = RecordingService.tick(context)
}
