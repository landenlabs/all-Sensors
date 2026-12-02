package com.landenlabs.all_sensors.data

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/**
 * Synthetic history for testing charts and the map on devices without a barometer or GPS:
 * 3 days of 5-minute background logging with a passing front, plus a geotagged 50-minute bike
 * ride around [lat],[lon] where station pressure follows the hills.
 */
object DemoData {
    fun generate(db: Db, lat: Double, lon: Double) {
        val rnd = Random(7)
        fun g() = (rnd.nextFloat() + rnd.nextFloat() + rnd.nextFloat() - 1.5f) / 1.5f
        val now = System.currentTimeMillis()
        val altM = 210f

        // ---- background log, 3 days @ 5 min ----
        val n = 3 * 288
        val t0 = now - n * 300_000L
        val logId = db.startSession("Demo · background log", t0, 300, "log")
        val list = ArrayList<Reading>(n)
        var pct = 70f
        for (i in 0 until n) {
            val ts = t0 + i * 300_000L
            val hr = ((ts / 3_600_000.0 + tzHours()) % 24).toFloat()
            val d = i / 288f
            // sea-level hPa: a high on day 1, a front arriving late on day 3
            val slp = 1016f + 5f * exp(-((d - 0.9f) * (d - 0.9f)) / 0.3f) - 12f / (1 + exp(-(i - (n - 50)) / 18f)) + 0.6f * sin(2 * PI * (hr - 4) / 12).toFloat() + g() * 0.1f
            val station = (slp * (1 - altM / 44330.8f).toDouble().pow(5.255)).toFloat()
            val charging = hr < 6.5f || (hr > 17.5f && hr < 18.6f)
            pct = if (charging) minOf(100f, pct + 1.6f) else pct - if (hr > 7 && hr < 22) 0.42f else 0.12f
            val sun = if (hr > 6.8f && hr < 17.6f) sin(PI * (hr - 6.8f) / 10.8f).toFloat() else 0f
            val lux = if (sun > 0) maxOf(15f, 22000f * sun * sun * (0.6f + 0.4f * rnd.nextFloat())) else if (hr > 18 && hr < 23) 280f + 40f * g() else 0.5f + rnd.nextFloat()
            val busy = if (hr > 7 && hr < 22) 1f else 0f
            list += Reading(
                ts = ts, sessionId = logId, pressureHpa = station,
                battTempC = 24f + (if (hr > 8 && hr < 20) 4f * sin(PI * (hr - 8) / 12).toFloat() else 0f) + (if (charging && pct < 99) 6f else 0f) + g() * 0.5f,
                battPct = pct, lux = lux,
                db = if (hr > 0.5f && hr < 6f) null else 34f + 16f * busy + g() * 5f,
                lat = lat + g() * 0.00003, lon = lon + g() * 0.00003, altM = altM + g() * 3, accM = 12f,
            )
        }
        db.insertAll(list)
        db.endSession(logId, t0 + n * 300_000L)

        // ---- bike ride, 20 s samples, ~14 km loop ----
        val way = listOf(.08 to .86, .18 to .78, .22 to .62, .34 to .55, .42 to .40, .38 to .26, .50 to .14, .66 to .18, .78 to .30, .86 to .46, .80 to .62, .66 to .70, .56 to .82, .40 to .88, .24 to .92, .10 to .88)
        val pts = ArrayList<Pair<Double, Double>>()
        for (k in 0 until way.size - 1) {
            val p0 = way[maxOf(0, k - 1)]; val p1 = way[k]; val p2 = way[k + 1]; val p3 = way[minOf(way.size - 1, k + 2)]
            var s = 0.0
            while (s < 1) {
                fun cr(a: Double, b: Double, c: Double, d: Double) = 0.5 * (2 * b + (-a + c) * s + (2 * a - 5 * b + 4 * c - d) * s * s + (-a + 3 * b - 3 * c + d) * s * s * s)
                pts += cr(p0.first, p1.first, p2.first, p3.first) to cr(p0.second, p1.second, p2.second, p3.second); s += 0.05
            }
        }
        pts += way.last()
        val cum = DoubleArray(pts.size); for (k in 1 until pts.size) cum[k] = cum[k - 1] + hypot(pts[k].first - pts[k - 1].first, pts[k].second - pts[k - 1].second)
        val boxM = 4200.0 // the unit square is ~4.2 km on a side
        val mPerDegLat = 111_320.0; val mPerDegLon = 111_320.0 * cos(lat * PI / 180)
        val total = cum.last() * boxM
        fun elevAt(s: Double) = 190 + 48 * sin(2 * PI * s / total * 1.4 - .6) + 18 * sin(2 * PI * s / total * 4.1)
        val rideStart = now - 26 * 3_600_000L
        val rideId = db.startSession("Demo · Mill Creek ride", rideStart, 20, "session")
        val ride = ArrayList<Reading>()
        var s = 0.0; var prevAlt: Double? = null; var prevS = 0.0
        for (i in 0..150) {
            val slope = (elevAt(s + 5) - elevAt(s - 5)) / 10 * 100
            var v = (19 - slope * 1.1 + g() * 1.2).coerceIn(6.0, 34.0)
            if (i in 39..41 || i in 105..106) v = 0.0
            val u = (s / total).coerceIn(0.0, 1.0) * cum.last()
            var k = 1; while (k < cum.size - 1 && cum[k] < u) k++
            val f = (u - cum[k - 1]) / (cum[k] - cum[k - 1]).coerceAtLeast(1e-9)
            val x = pts[k - 1].first + (pts[k].first - pts[k - 1].first) * f
            val y = pts[k - 1].second + (pts[k].second - pts[k - 1].second) * f
            val h = elevAt(s) + g() * 0.6
            val slpH = 1012.5f - 1.0f * i / 150
            val ts = rideStart + i * 20_000L
            val sl = prevAlt?.let { pa -> if (s - prevS > 8) ((h - pa) / (s - prevS) * 100).toFloat() else null }
            ride += Reading(
                ts = ts, sessionId = rideId,
                pressureHpa = (slpH * (1 - h / 44330.8).pow(5.255)).toFloat() + g() * 0.05f,
                battTempC = 31f + g() * 0.4f, battPct = 64f - i * 0.04f, lux = 9000f + 6000f * rnd.nextFloat(), db = 62f + g() * 6,
                lat = lat + (0.5 - y) * boxM / mPerDegLat, lon = lon + (x - 0.5) * boxM / mPerDegLon,
                altM = h.toFloat(), accM = 4f, speedMps = (v / 3.6).toFloat(), slopePct = sl,
            )
            prevAlt = h; prevS = s
            s += v / 3.6 * 20
        }
        db.insertAll(ride)
        db.endSession(rideId, rideStart + 150 * 20_000L)
    }

    private fun tzHours(): Double = java.util.TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 3_600_000.0
}
