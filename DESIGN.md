# all-Sensors — design

A scheduled sensor logger for Android, built around **barometric pressure**: collect it on a
schedule, geotag it, graph it on strip charts, and show where each value was captured on a map.
It also logs battery temperature and level, light, sound level, and GPS speed, elevation and slope.

Look and feel: the all-DevPages shell (teal Material 3, rounded cards, bottom bar on phones and a
nav rail on tablets) with all-HomeWx-style strip charts (one shared time axis and one cursor across
every strip). Reference app for features: *Barometer Reborn*.

Mockups: `design/mockups/*.html` (interactive: hover a chart or the map) and `*.png` renders
(`design/mockups/render.sh`).

---

## 1. Screens

| Tab | What it does |
|---|---|
| **Live** | Start/stop recording (Log or Session). One tile per sensor present on the device. The pressure tile shows the sea-level value, the 3 h tendency, station pressure and the altitude used, and a 24 h sparkline. A warning banner appears when pressure is falling fast. Tap pressure to open **Glance**. |
| **Glance** | Senior-friendly wall-barometer dial (STORMY…DRY). The dashed hand shows the reading 3 h ago (it plays the part of the old "set" hand), and the trend is written out in words. Ticks follow the selected unit. Dial and text sit side by side in landscape. |
| **Charts** | Range chips (1h … 30d) and a Sea level / Station / Altitude toggle, then stacked strips: pressure, battery temp + level (dual axis), light (log), sound, speed + elevation. Tap or drag any strip to move the shared cursor, and ◎ goes back to following the latest value. |
| **Map** | Pick a geotagged session. The OSM track is coloured by the chosen value with a colour-blind-safe viridis ramp. Strips below the map (phone) or beside it (tablet/landscape) are linked to the map marker: scrub the chart and the marker moves; tap the track and the cursor jumps there. Defaults to **station** pressure, because on a moving track it follows the hills. A Sea level toggle is provided. |
| **History** | Recordings with sample and geotag counts. Show on map, export CSV (all columns) or GPX (track with pressure / sound / lux extensions), delete. |
| **About** | Animated LanDen Labs logo, Privacy policy (the bundled `docs/privacy.html` in a WebView themed to the app), GitHub source and issues, landenlabs.com, which sensors this device has, and build info. |
| **Settings** | Theme (System/Light/Dark), Standard/High contrast, dynamic colour, text size 85–200% (on top of the system font scale), thick lines, dashed second series, units (inHg/hPa/mmHg/kPa, imperial/metric), altitude source for sea-level pressure (GPS/manual/none), pressure and sound calibration offsets, log/session intervals, per-sensor toggles, quiet hours, exact-alarm permission, demo data, delete all. |

## 2. Collection

Three modes, all run as a **foreground service** (`RecordingService`) with an ongoing notification
(live values, *Sample now*, *Stop*):

| Mode | Default | How it waits between samples |
|---|---|---|
| **Log** (background) | every 5 min (1 min – 1 h) | CPU sleeps. An exact alarm (`setExactAndAllowWhileIdle`, or inexact if the user hasn't allowed exact alarms) wakes `SampleAlarmReceiver`, which signals the loop. A 20 s wake lock is held only while sampling. With GPS on, it speeds up while moving (*Log faster while moving*): every 2 min above 20 mph and every 1 min above 60 mph, never slower than the chosen interval. Each GPS fix checks whether a sample is due, so the change takes effect within seconds. |
| **Session** | every 10 s (1 – 60 s) | Holds a partial wake lock and delays between samples. GPS updates stream continuously. |
| **Rolling** ("Last 24 h") | every ~5 min (1 – 30 min), keeps 24 h (6 h – 7 d) | Like Log, but always the **inexact** alarm (`setAndAllowWhileIdle`; Doze may batch it to ~10–15 min). One session is reused across restarts; samples older than the window are deleted after each insert, and the session start moves up. Location is passive only. On battery it backs off ×2 below 30 % or in Battery Saver, and ×4 with no mic below 15 %. |

- **FGS type** is built from what's granted: `location` (GPS on and permitted), `microphone` (sound
  on and permitted), and `specialUse` on Android 14+ (pressure/light/battery). The manifest's
  special-use subtype text is what Play review will read.
- **Per sample:** pressure is the median of a 1.5 s burst (rejects wake-up spikes); light is a short
  burst median; battery comes from the sticky broadcast; sound is 1 s of RMS → dBFS + 90 (approximate
  dB SPL, uncalibrated, with an offset in Settings; no audio is kept); location is the freshest
  GPS/network fix (MSL altitude on API 34+).
- **Slope** = Δaltitude / distance between consecutive fixes, only when both fixes are accurate
  (≤ 25 m) and the distance is ≥ 3× the accuracy. Wi-Fi fixes otherwise produce nonsense like 40%.
- **Pressure physics:** samples store **station** pressure (hPa). Sea level uses the
  international barometric formula with GPS (or manual) altitude, and altitude view uses
  barometric altitude against 1013.25 hPa. The 3 h tendency uses WMO-style buckets
  (steady < 0.5 hPa, slowly < 1.5, normal < 3.5, fast ≥ 3.5).

## 3. Storage

Plain SQLite (`Db.kt`, WAL). There's no Room/KSP, which keeps the toolchain on the same AGP/Kotlin
versions as DevPages.

- `reading`: one wide row per tick, in SI units: `ts, session_id, device, pressure_hpa, batt_temp_c,
  batt_pct, lux, db, lat, lon, alt_m, acc_m, speed_mps, slope_pct`. Null = missing.
- `session`: `id, name, start, end_ts, interval_sec, mode`.
- `device` is `"local"` today. Remote phones (future) write their own id into the same table.
- Charts thin each window to ~1500 points. Line gaps appear where samples are > 4× the median
  spacing apart.

## 4. Accessibility

- Four theme modes, reusing the DevPages palettes (WCAG AAA 7:1 high-contrast schemes), plus
  per-theme series colours.
- In-app text size multiplies the system font scale. At ≥ 150%, Live switches from 2–4 column
  tiles to one column of full-width rows (name, plain-words status, big number, no sparkline).
  Chart label gutters grow with text size, and nav labels are capped at 130% so the rail and bar
  never overflow.
- High contrast: 2 dp outlines on cards, 3.5 dp lines, and the second series always dashed, so
  charts read without colour.
- Every strip has a TalkBack summary (now / low / high per series). Glance reads one sentence.

## 5. Deferred (designed, not built yet)

| Item | Plan |
|---|---|
| **Google Drive upload** | Port the all-HomeWx daily CSV upload: `My Drive/all-Sensors/<device>/<date>/reading_<date>.csv` + `manifest.json` + one GPX per session. Needs an OAuth client for `com.landenlabs.all_sensors` + its SHA-1. |
| **Remote phones** | Same `reading` table keyed by `device`. Option A: Firestore + FCM like all-AnyNoise (`devices/{id}` registry, phones push readings). Option B: no backend; every phone uploads to the shared Drive folder and viewers read the others' CSVs. Map view: one pin per phone with latest pressure. |
| Calibration from METAR | Fetch a nearby airport altimeter setting and set the offset automatically. |
| Home-screen widget, Wear OS tile, quick-settings tile | Glance dial as a widget, plus a start/stop tile. |
| Pinch-zoom on charts | Chips cover ranges for now. |
| Retention / downsampling | Setting exists (365 d) but isn't enforced yet. |
| Restart after reboot | A recording stops on reboot. Needs `BOOT_COMPLETED` plus FGS-from-boot rules. |
