package com.landenlabs.all_sensors.data

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** CSV (all columns, SI units) and GPX (track with pressure / sound extensions) export via the share sheet. */
object Export {
    private fun iso() = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }

    fun csv(rows: List<Reading>): String = buildString {
        appendLine("timestamp_millis,time_utc,session_id,pressure_hpa,batt_temp_c,batt_pct,lux,sound_db,lat,lon,alt_m,acc_m,speed_mps,slope_pct,device")
        val f = iso()
        rows.forEach { r ->
            listOf(r.ts, f.format(Date(r.ts)), r.sessionId, r.pressureHpa, r.battTempC, r.battPct, r.lux, r.db, r.lat, r.lon, r.altM, r.accM, r.speedMps, r.slopePct, r.device)
                .joinTo(this, ",") { it?.toString() ?: "" }
            appendLine()
        }
    }

    fun gpx(name: String, rows: List<Reading>): String = buildString {
        val f = iso()
        appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
        appendLine("""<gpx version="1.1" creator="all-Sensors" xmlns="http://www.topografix.com/GPX/1/1" xmlns:sx="https://landenlabs.com/sensors/1">""")
        appendLine("<trk><name>${name.replace("&", "&amp;").replace("<", "&lt;")}</name><trkseg>")
        rows.filter { it.hasFix }.forEach { r ->
            append("""<trkpt lat="${r.lat}" lon="${r.lon}">""")
            r.altM?.let { append("<ele>$it</ele>") }
            append("<time>${f.format(Date(r.ts))}</time><extensions>")
            r.pressureHpa?.let { append("<sx:pressure_hpa>$it</sx:pressure_hpa>") }
            r.db?.let { append("<sx:sound_db>$it</sx:sound_db>") }
            r.lux?.let { append("<sx:lux>$it</sx:lux>") }
            r.speedMps?.let { append("<sx:speed_mps>$it</sx:speed_mps>") }
            appendLine("</extensions></trkpt>")
        }
        appendLine("</trkseg></trk></gpx>")
    }

    fun share(ctx: Context, fileName: String, mime: String, body: String) {
        val dir = File(ctx.cacheDir, "export").apply { mkdirs() }
        val file = File(dir, fileName.replace(Regex("[^A-Za-z0-9._-]"), "_")).apply { writeText(body) }
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", file)
        val send = Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(Intent.createChooser(send, "Export $fileName").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
