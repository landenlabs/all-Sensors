package com.landenlabs.all_sensors.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * One sample tick. Values are stored in SI units (hPa, °C, %, lux, dB, m, m/s) and converted
 * only for display. Null = sensor missing, disabled, or no fix at that moment.
 * [device] is "local" for this phone; remote phones (future) write their own id.
 */
data class Reading(
    val ts: Long,
    val sessionId: Long = 0,
    val pressureHpa: Float? = null,
    val battTempC: Float? = null,
    val battPct: Float? = null,
    val lux: Float? = null,
    val db: Float? = null,
    val lat: Double? = null,
    val lon: Double? = null,
    val altM: Float? = null,
    val accM: Float? = null,
    val speedMps: Float? = null,
    val slopePct: Float? = null,
    val device: String = LOCAL,
) {
    val hasFix get() = lat != null && lon != null
    companion object { const val LOCAL = "local" }
}

/**
 * A recording run: [mode] is "log" (slow background schedule), "session" (fast, usually geotagged)
 * or "rolling" (one long-lived run whose oldest samples are trimmed to a fixed window).
 */
data class Session(
    val id: Long,
    val name: String,
    val start: Long,
    val end: Long?,
    val intervalSec: Int,
    val mode: String,
    val count: Int = 0,
    val fixes: Int = 0,
)

class Db private constructor(ctx: Context) : SQLiteOpenHelper(ctx, "sensors.db", null, 1) {

    private val _version = MutableStateFlow(0L)
    /** Bumped on every write so screens can re-query. */
    val version: StateFlow<Long> = _version.asStateFlow()
    private fun changed() { _version.value = _version.value + 1 }

    override fun onConfigure(db: SQLiteDatabase) { db.enableWriteAheadLogging() }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE reading (
                id INTEGER PRIMARY KEY AUTOINCREMENT, ts INTEGER NOT NULL, session_id INTEGER NOT NULL DEFAULT 0,
                device TEXT NOT NULL DEFAULT 'local',
                pressure_hpa REAL, batt_temp_c REAL, batt_pct REAL, lux REAL, db REAL,
                lat REAL, lon REAL, alt_m REAL, acc_m REAL, speed_mps REAL, slope_pct REAL)"""
        )
        db.execSQL("CREATE INDEX reading_ts ON reading(ts)")
        db.execSQL("CREATE INDEX reading_session ON reading(session_id, ts)")
        db.execSQL(
            """CREATE TABLE session (
                id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, start INTEGER NOT NULL, end_ts INTEGER,
                interval_sec INTEGER NOT NULL, mode TEXT NOT NULL)"""
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}

    // ---------------- writes ----------------
    fun insert(r: Reading): Long = writableDatabase.insert("reading", null, r.values()).also { changed() }

    fun insertAll(list: List<Reading>) {
        val db = writableDatabase
        db.beginTransaction()
        try { list.forEach { db.insert("reading", null, it.values()) }; db.setTransactionSuccessful() } finally { db.endTransaction() }
        changed()
    }

    fun startSession(name: String, start: Long, intervalSec: Int, mode: String): Long =
        writableDatabase.insert("session", null, ContentValues().apply {
            put("name", name); put("start", start); put("interval_sec", intervalSec); put("mode", mode)
        }).also { changed() }

    fun endSession(id: Long, end: Long) {
        writableDatabase.update("session", ContentValues().apply { put("end_ts", end) }, "id=?", arrayOf("$id")); changed()
    }

    fun renameSession(id: Long, name: String) {
        writableDatabase.update("session", ContentValues().apply { put("name", name) }, "id=?", arrayOf("$id")); changed()
    }

    fun deleteSession(id: Long) {
        writableDatabase.delete("reading", "session_id=?", arrayOf("$id"))
        writableDatabase.delete("session", "id=?", arrayOf("$id")); changed()
    }

    /** Reuse a stopped run (the rolling log keeps one session across restarts). */
    fun reopenSession(id: Long, name: String, intervalSec: Int) {
        writableDatabase.update("session", ContentValues().apply { putNull("end_ts"); put("name", name); put("interval_sec", intervalSec) }, "id=?", arrayOf("$id")); changed()
    }

    /**
     * Drop a session's samples older than [before] and move its start to the oldest one kept.
     * Returns the number of samples removed.
     */
    fun pruneSession(id: Long, before: Long): Int {
        val db = writableDatabase
        val n = db.delete("reading", "session_id=? AND ts<?", arrayOf("$id", "$before"))
        if (n > 0) {
            db.execSQL("UPDATE session SET start=COALESCE((SELECT MIN(ts) FROM reading WHERE session_id=?), start) WHERE id=?", arrayOf(id, id))
            changed()
        }
        return n
    }

    fun deleteAll() { writableDatabase.delete("reading", null, null); writableDatabase.delete("session", null, null); changed() }

    fun deleteOlderThan(ts: Long) { writableDatabase.delete("reading", "ts<?", arrayOf("$ts")); changed() }

    // ---------------- reads ----------------
    fun readings(from: Long, to: Long, device: String = Reading.LOCAL): List<Reading> =
        readableDatabase.rawQuery("SELECT * FROM reading WHERE device=? AND ts BETWEEN ? AND ? ORDER BY ts", arrayOf(device, "$from", "$to")).use { it.toReadings() }

    fun sessionReadings(sessionId: Long): List<Reading> =
        readableDatabase.rawQuery("SELECT * FROM reading WHERE session_id=? ORDER BY ts", arrayOf("$sessionId")).use { it.toReadings() }

    fun latest(): Reading? =
        readableDatabase.rawQuery("SELECT * FROM reading WHERE device='local' ORDER BY ts DESC LIMIT 1", null).use { it.toReadings().firstOrNull() }

    fun latestPressure(): Reading? =
        readableDatabase.rawQuery("SELECT * FROM reading WHERE device='local' AND pressure_hpa IS NOT NULL ORDER BY ts DESC LIMIT 1", null).use { it.toReadings().firstOrNull() }

    /** Most recent reading in a session that has a GPS fix (used to compute slope). */
    fun lastFix(sessionId: Long): Reading? =
        readableDatabase.rawQuery("SELECT * FROM reading WHERE session_id=? AND lat IS NOT NULL ORDER BY ts DESC LIMIT 1", arrayOf("$sessionId")).use { it.toReadings().firstOrNull() }

    /** Pressure nearest to [ts] (within ±[slackMs]) — for the 3 h tendency. */
    fun pressureNear(ts: Long, slackMs: Long): Float? =
        readableDatabase.rawQuery(
            "SELECT pressure_hpa FROM reading WHERE device='local' AND pressure_hpa IS NOT NULL AND ts BETWEEN ? AND ? ORDER BY ABS(ts-?) LIMIT 1",
            arrayOf("${ts - slackMs}", "${ts + slackMs}", "$ts")
        ).use { if (it.moveToFirst()) it.getFloat(0) else null }

    fun latestSessionId(mode: String): Long? =
        readableDatabase.rawQuery("SELECT id FROM session WHERE mode=? ORDER BY start DESC LIMIT 1", arrayOf(mode)).use { if (it.moveToFirst()) it.getLong(0) else null }

    fun sessionCount(id: Long): Int =
        readableDatabase.rawQuery("SELECT COUNT(*) FROM reading WHERE session_id=?", arrayOf("$id")).use { it.moveToFirst(); it.getInt(0) }

    fun sessions(): List<Session> = readableDatabase.rawQuery(
        """SELECT s.id, s.name, s.start, s.end_ts, s.interval_sec, s.mode,
           (SELECT COUNT(*) FROM reading r WHERE r.session_id=s.id),
           (SELECT COUNT(*) FROM reading r WHERE r.session_id=s.id AND r.lat IS NOT NULL)
           FROM session s ORDER BY s.start DESC""", null
    ).use { c ->
        buildList {
            while (c.moveToNext()) add(Session(c.getLong(0), c.getString(1), c.getLong(2), if (c.isNull(3)) null else c.getLong(3), c.getInt(4), c.getString(5), c.getInt(6), c.getInt(7)))
        }
    }

    fun stats(): Pair<Int, Long?> = readableDatabase.rawQuery("SELECT COUNT(*), MIN(ts) FROM reading", null).use {
        it.moveToFirst(); it.getInt(0) to (if (it.isNull(1)) null else it.getLong(1))
    }

    private fun Reading.values() = ContentValues().apply {
        put("ts", ts); put("session_id", sessionId); put("device", device)
        put("pressure_hpa", pressureHpa); put("batt_temp_c", battTempC); put("batt_pct", battPct); put("lux", lux); put("db", db)
        put("lat", lat); put("lon", lon); put("alt_m", altM); put("acc_m", accM); put("speed_mps", speedMps); put("slope_pct", slopePct)
    }

    private fun Cursor.toReadings(): List<Reading> {
        val i = { n: String -> getColumnIndexOrThrow(n) }
        val cTs = i("ts"); val cS = i("session_id"); val cDev = i("device"); val cP = i("pressure_hpa"); val cBt = i("batt_temp_c")
        val cBp = i("batt_pct"); val cL = i("lux"); val cDb = i("db"); val cLa = i("lat"); val cLo = i("lon"); val cA = i("alt_m")
        val cAc = i("acc_m"); val cSp = i("speed_mps"); val cSl = i("slope_pct")
        fun f(c: Int) = if (isNull(c)) null else getFloat(c)
        fun d(c: Int) = if (isNull(c)) null else getDouble(c)
        return buildList(count) {
            while (moveToNext()) add(Reading(getLong(cTs), getLong(cS), f(cP), f(cBt), f(cBp), f(cL), f(cDb), d(cLa), d(cLo), f(cA), f(cAc), f(cSp), f(cSl), getString(cDev)))
        }
    }

    companion object {
        @Volatile private var inst: Db? = null
        fun get(ctx: Context): Db = inst ?: synchronized(this) { inst ?: Db(ctx.applicationContext).also { inst = it } }
    }
}
