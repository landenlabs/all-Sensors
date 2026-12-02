# all-Sensors — to do

Items not built yet, in suggested order. **🙋 You** marks steps only you can do (accounts,
consoles, keys, hardware). Everything else I can build once those are in place.
Design background for each item is in [DESIGN.md](DESIGN.md) §5.

Commands for you to run are written for tcsh.

---

## 1. Google Drive upload

Daily upload of CSV + GPX to `My Drive/all-Sensors/<device>/<date>/`, the same layout as all-HomeWx.

### Choose an auth approach (🙋 decide)

| | A. Reuse the HomeWx method (recommended first) | B. In-app Google sign-in |
|---|---|---|
| How | Web OAuth client. You mint a refresh token once in a browser, then paste client ID / secret / token into the app | Android OAuth client + `AuthorizationClient` (Play Services). The user taps "Connect Drive" |
| Code | Port `DriveApiClient.kt`, `GoogleAccessToken.kt` and `CredentialStore.kt` from all-HomeWx | New code, adds the `play-services-auth` dependency |
| Works for | You and your own devices | Anyone, once published on Play |
| Needs SHA-1 | No | Yes, one per signing key (debug and release) |

### 🙋 Steps for A (reuse HomeWx's Cloud project)

You can reuse the **same Cloud project and Web client** you made for HomeWx / Nest. Full
screenshots-level steps are in `../all-HomeWx/docs/setup-drive.md`. In short:

1. Cloud Console › APIs & Services › Library › **Google Drive API** is enabled (already done
   if HomeWx Drive upload works).
2. Google Auth Platform › Data Access: the **`.../auth/drive.file`** scope is on the consent
   screen. The consent screen must be **In production**, because Testing expires tokens after
   7 days.
3. Mint a refresh token for all-Sensors. Open this URL in a browser (replace `CLIENT_ID`),
   approve, and copy the `code=` value from the redirect:
   ```
   https://accounts.google.com/o/oauth2/v2/auth?client_id=CLIENT_ID&redirect_uri=https://www.google.com&response_type=code&scope=https://www.googleapis.com/auth/drive.file&access_type=offline&prompt=consent
   ```
   Then exchange it:
   ```
   curl -X POST https://oauth2.googleapis.com/token -d client_id=CLIENT_ID -d client_secret=CLIENT_SECRET -d code=AUTH_CODE -d grant_type=authorization_code -d redirect_uri=https://www.google.com
   ```
   Keep the `refresh_token` from the response somewhere private.
   **Note:** `drive.file` only lets an app see files it created. A separate token for
   all-Sensors keeps its files apart from HomeWx's.
4. Tell me when you have it. I'll add a "Google Drive" dialog in Settings (client ID, secret,
   refresh token, device folder name) like HomeWx's.

### 🙋 Extra steps for B (in-app sign-in)

1. Cloud Console › Google Auth Platform › Clients › **Create client** › type **Android**:
   - Package name: `com.landenlabs.all_sensors`
   - SHA-1 (debug key on this Mac): `68:9F:80:02:6A:10:2E:C3:C8:A2:12:8C:1F:59:CF:B4:B8:9C:5E:82`
2. Make a second Android client for the **release** key once it exists (see §7). If you publish
   through Play App Signing, add the **Play app-signing** SHA-1 from Play Console › Test and
   release › App integrity as well.
3. No secret is needed for Android clients. Just tell me the clients exist.

### Build work (me)

- [ ] Drive client + token refresh (port from HomeWx)
- [ ] Settings › Google Drive: connect, folder name (defaults to device name), "Upload now", last-upload status
- [ ] Daily WorkManager job: per-day CSV, one GPX per session, `manifest.json`. Skips days already uploaded and retries on failure
- [ ] Upload status icons in History

---

## 2. Remote phones (other phones as sensors)

Phones register and share readings, like all-AnyNoise. The database already has a `device` column.

### 🙋 Decide the transport

- **A. Shared Drive folder (no backend).** Every phone uploads to the same Drive account (§1).
  The viewer reads the other device folders. Simple, but data is only as fresh as the upload
  interval (e.g. hourly).
- **B. Firebase (near-live).** Firestore `devices/{id}` registry + `readings` docs, FCM for
  "new data" pushes, the same pattern as all-AnyNoise.

### 🙋 Steps for B

1. Firebase console › add an Android app `com.landenlabs.all_sensors` to a project (a new one,
   or the AnyNoise project). Add the debug and release SHA-1s.
2. Enable **Firestore** (and **Cloud Messaging** if you want pushes).
3. Download `google-services.json` into `app/`. As in DevPages, the build stays Firebase-free
   when the file is missing.
4. Decide on auth: AnyNoise has none (trusted group). **Anonymous Auth** is recommended so
   Firestore rules can restrict each phone to its own docs.

### Build work (me)

- [ ] Device registry + "Share this phone as a sensor" toggle, pairing code / QR
- [ ] Remote tab: list of phones (last seen, latest pressure), map with one pin per phone
- [ ] Charts: choose a device, overlay two phones' pressure
- [ ] Firestore rules + index files (if B)

---

## 3. Test on a phone with a barometer (🙋)

The Galaxy Tab S9 FE has no pressure sensor, and it gets location from Wi-Fi. Please plug in a
phone that has a **barometer** and **GPS**. Most Pixels and Galaxy S phones have both. Then I can
check:

- [ ] Real pressure burst/median, calibration offset, 3 h tendency
- [ ] A walk or drive Session: GPS speed, MSL elevation, slope, and the map coloured by station pressure
- [ ] Screen off for 1 h on a 5-minute Log: samples stay on schedule with exact alarms; without them they drift
- [ ] Battery cost per day for Log and Session

---

## 4. Smaller features (me, no setup needed)

- [ ] Calibrate pressure from a nearby airport METAR (aviationweather.gov, no key)
- [ ] Home-screen widget (Glance dial + trend) and a quick-settings tile to start/stop
- [ ] Wear OS tile with the dial
- [ ] Pinch-zoom and pan on charts, beyond the range chips
- [ ] Retention: enforce the 365-day setting and downsample old data to hourly
- [ ] Resume recording after reboot (`BOOT_COMPLETED`; the FGS-from-boot rules limit which types are allowed)
- [ ] Pressure alerts: notify on "falling fast", with a user threshold
- [ ] Rename a session from History
- [ ] Unit tests for `Units` (sea-level formula, tendency buckets) and `Export`
- [ ] Mockup page 4 (collection settings, notification, remote phones), if you still want it

---

## 5. Play Store readiness

### 🙋 Accounts and listings

- [ ] Create the app in Play Console (`com.landenlabs.all_sensors`)
- [ ] **Foreground service declaration** (Play Console › App content):
  - `specialUse`: justify it as user-started, continuous barometric logging. The manifest already
    has this text in `PROPERTY_SPECIAL_USE_FGS_SUBTYPE`.
  - `location` and `microphone`: a short video of starting a Session from the app.
- [ ] **Data safety form:** location, an audio-derived loudness number (audio is never stored),
      and device sensors. All of it stays on the device unless the user turns on Drive upload.
- [x] `docs/privacy.html` written (2-Dec-2026). 🙋 Publish it with GitHub Pages from `/docs` and put the URL in Play Console. Update it before shipping Drive upload or remote phones.

### Build work (me)

- [ ] App icon polish, feature graphic, Play screenshots (phone / 7" / 10")
- [ ] Optional Firebase Crashlytics, enabled only when `google-services.json` is present (as in DevPages)

---

## 6. Repository (🙋 decide)

- [ ] `git init` here and create a GitHub repo (e.g. `landenlabs/all-sensors`)? This folder isn't a repo yet.

---

## 7. Release signing (🙋)

There's no all-Sensors keystore yet (`../keystore` has DevPages, AnyNoise and others). Create one:

```
keytool -genkeypair -v -keystore ../keystore/all-sensors.jks -alias all-sensors -keyalg RSA -keysize 4096 -validity 10000
```

Then create `release.properties` in the project root (keep it out of git), the same format as
DevPages:

```
keyStore=../keystore/all-sensors.jks
keyStorePassword=...
keyAlias=all-sensors
keyAliasPassword=...
```

Get its SHA-1 for the OAuth / Firebase clients:

```
keytool -list -v -keystore ../keystore/all-sensors.jks -alias all-sensors | grep SHA1
```

I'll wire `release.properties` into `app/build.gradle.kts` the way DevPages does.
