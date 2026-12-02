# all-Sensors

Android app that logs device sensors on a schedule, geotags each sample, and shows them on linked
strip charts and a map. Pressure comes first: sea-level / station / altitude views, a 3-hour
tendency, and a wall-barometer **Glance** dial. It also logs battery temperature and level, light
(lux), sound level (dB), and GPS speed, elevation and slope.

Source: <https://github.com/landenlabs/all-Sensors>. Privacy policy: [docs/privacy.html](docs/privacy.html)
(published with GitHub Pages and bundled in the app's About tab).

See [DESIGN.md](DESIGN.md) for screens, collection, storage, accessibility and the roadmap, and
`design/mockups/` for the original HTML/PNG mockups.

## Build

Same toolchain as all-DevPages: AGP 9.3, Kotlin 2.4, Compose BOM 2026.11, compileSdk 37,
target 36, min 26. Maps use osmdroid (OpenStreetMap, no API key).

```
./gradlew :app:assembleDebug
adb install -r -g app/build/outputs/apk/debug/sensors-v6.12.01-debug.apk
```

## Try it without a barometer

Many tablets (including the Galaxy Tab S9 FE) have no pressure sensor. **Settings › Data › Load
demo data** adds 3 days of 5-minute history with a passing front, plus a geotagged 50-minute bike
ride near your last known location, so the charts, tendency, Glance and Map all have data.

## Dev helpers

`scripts/devtest.sh` (bash): `build_install`, `restart`, `tap_text "<label>"`, `shot <name>`,
`crashes`. Screenshots go to `screens/dev/`.

```
bash -c 'source scripts/devtest.sh; build_install; restart; tap_text Map; shot map'
```

## Layout

```
app/src/main/java/com/landenlabs/all_sensors/
  SensorsApp.kt, MainActivity.kt
  collect/  Sampler.kt (one-shot sensor reads, LocationTracker), RecordingService.kt (FGS + alarms)
  data/     Db.kt (SQLite), Prefs.kt (settings), Metric.kt, Units.kt (pressure physics, tendency),
            Export.kt (CSV/GPX share), DemoData.kt
  ui/       SensorsAppUi.kt (adaptive nav), Live/Charts/Map/History/Settings screens,
            Charts.kt (StripChart, Sparkline, ramp), Common.kt, theme/
```
