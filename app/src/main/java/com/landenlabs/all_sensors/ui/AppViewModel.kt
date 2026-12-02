package com.landenlabs.all_sensors.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.landenlabs.all_sensors.collect.Availability
import com.landenlabs.all_sensors.collect.RecState
import com.landenlabs.all_sensors.collect.RecordingService
import com.landenlabs.all_sensors.collect.Sampler
import com.landenlabs.all_sensors.data.DemoData
import com.landenlabs.all_sensors.data.Db
import com.landenlabs.all_sensors.data.Prefs
import com.landenlabs.all_sensors.data.Reading
import com.landenlabs.all_sensors.data.Session
import com.landenlabs.all_sensors.data.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Range(val label: String, val ms: Long) {
    H1("1h", 3_600_000L), H6("6h", 6 * 3_600_000L), H24("24h", 24 * 3_600_000L), D3("3d", 3 * 86_400_000L), D7("7d", 7 * 86_400_000L), D30("30d", 30 * 86_400_000L)
}

/** Readings for a window, thinned to what a phone screen can show. */
class Window(val t0: Long, val t1: Long, val rows: List<Reading>) {
    val times: LongArray = LongArray(rows.size) { rows[it].ts }
}

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val db = Db.get(app)
    private val prefs = Prefs.get(app)
    private val sampler = Sampler(app)

    val settings: StateFlow<Settings> = prefs.settings
    val rec: StateFlow<RecState> = RecordingService.state
    fun update(f: (Settings) -> Settings) = prefs.update(f)

    private val _avail = MutableStateFlow(sampler.availability())
    val availability: StateFlow<Availability> = _avail.asStateFlow()
    fun refreshAvailability() { _avail.value = sampler.availability() }

    // ---------------- charts ----------------
    val range = MutableStateFlow(Range.H24)
    /** Shared cursor for every strip on the Charts screen (epoch ms), null = follow latest. */
    val chartCursor = MutableStateFlow<Long?>(null)
    private val clock = MutableStateFlow(System.currentTimeMillis())

    val chart: StateFlow<Window> = combine(range, db.version.debounce(300), clock) { r, _, now -> r to now }
        .map { (r, now) -> val t0 = now - r.ms; Window(t0, now, thin(db.readings(t0, now), 1500)) }
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), Window(0, 1, emptyList()))

    /** Last 24 h for dashboard sparklines and the 3 h tendency. */
    val day: StateFlow<Window> = combine(db.version.debounce(500), clock) { _, now -> now }
        .map { now -> Window(now - 86_400_000L, now, thin(db.readings(now - 86_400_000L, now), 300)) }
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), Window(0, 1, emptyList()))

    // ---------------- sessions / map ----------------
    val sessions: StateFlow<List<Session>> = db.version.debounce(300).map { db.sessions() }.flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val mapSessionId = MutableStateFlow<Long?>(null)
    val mapCursor = MutableStateFlow<Long?>(null)
    val mapRows: StateFlow<List<Reading>> = combine(mapSessionId, sessions, db.version.debounce(500)) { id, list, _ -> id ?: defaultMapSession(list) }
        .map { id -> if (id == null) emptyList() else db.sessionReadings(id).filter { it.hasFix } }
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun defaultMapSession(list: List<Session>): Long? =
        rec.value.takeIf { it.active }?.sessionId ?: list.firstOrNull { it.fixes > 1 && it.mode == "session" }?.id ?: list.firstOrNull { it.fixes > 1 }?.id

    // ---------------- live ----------------
    private val _live = MutableStateFlow<Reading?>(null)
    val live: StateFlow<Reading?> = _live.asStateFlow()
    private var poll: Job? = null

    /** Light polling while the Live screen is visible and nothing is recording. Nothing is saved. */
    fun startLive() {
        if (poll?.isActive == true) return
        poll = viewModelScope.launch {
            while (isActive) {
                val r = rec.value
                if (r.active && r.last != null) _live.value = r.last
                else _live.value = withContext(Dispatchers.Default) { sampler.quick(settings.value.enabled, sampler.lastKnownLocation()) }
                clock.value = System.currentTimeMillis()
                delay(if (r.active) 2_000 else 3_000)
            }
        }
    }
    fun stopLive() { poll?.cancel(); poll = null }

    /** Station-pressure change over the last 3 h (hPa), from the database. */
    suspend fun tendency3h(): Float? = withContext(Dispatchers.IO) {
        val last = db.latestPressure()?.takeIf { it.pressureHpa != null && System.currentTimeMillis() - it.ts < 3_600_000L } ?: return@withContext null
        val before = db.pressureNear(last.ts - 3 * 3_600_000L, 20 * 60_000L) ?: return@withContext null
        last.pressureHpa!! - before
    }

    fun tickClock() { clock.value = System.currentTimeMillis() }

    // ---------------- actions ----------------
    fun startRecording(mode: String) = RecordingService.start(getApplication(), mode)
    fun stopRecording() = RecordingService.stop(getApplication())

    fun loadDemo(done: () -> Unit) = viewModelScope.launch(Dispatchers.IO) {
        val loc = sampler.lastKnownLocation()
        DemoData.generate(db, loc?.latitude ?: 33.749, loc?.longitude ?: -84.388)
        withContext(Dispatchers.Main) { mapSessionId.value = null; clock.value = System.currentTimeMillis(); done() }
    }
    fun deleteAll() = viewModelScope.launch(Dispatchers.IO) { db.deleteAll() }
    fun deleteSession(id: Long) = viewModelScope.launch(Dispatchers.IO) { db.deleteSession(id) }
    fun renameSession(id: Long, name: String) = viewModelScope.launch(Dispatchers.IO) { db.renameSession(id, name) }
    suspend fun sessionRows(id: Long) = withContext(Dispatchers.IO) { db.sessionReadings(id) }
    suspend fun rangeRows(from: Long, to: Long) = withContext(Dispatchers.IO) { db.readings(from, to) }
    suspend fun dbStats() = withContext(Dispatchers.IO) { db.stats() }

    companion object {
        /** Keep at most [max] rows, spread evenly in time order. */
        fun thin(rows: List<Reading>, max: Int): List<Reading> {
            if (rows.size <= max) return rows
            val step = rows.size.toDouble() / max
            return List(max) { rows[(it * step).toInt()] } + rows.last()
        }
    }
}
