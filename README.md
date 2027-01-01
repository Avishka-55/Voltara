# ⚡ Voltara

**Live charging meter for Android** — see exactly how fast your phone is charging, in real time.

Voltara shows live charging current (mA), power (W), voltage, temperature and battery health, with a circular gauge and a rolling two-minute graph. While the charger is connected, an optional notification keeps the live mA reading in your notification bar.

Built to be tiny and honest: ~440 KB, no ads, no accounts, no Google Play services, no tracking, and it works on phones without Google services.

## Features

- **Live current gauge** — charging current in mA, updated every second
- **Charging notification** — live mA / W / V / °C in the notification bar, only while plugged in, with an on/off toggle in the app menu
- **Two-minute graph** — watch the current curve as charging ramps up and tapers off
- **Session stats** — average, min and max current, session time and battery gained
- **Battery details** — voltage, temperature (with overheat warning colour), health and remaining charge in mAh
- **Time-to-full estimate** — based on your session average current
- **Very low resource use** — the background service runs only while charging and updates every 2 seconds

## Broad device support

Android phones report charging current very differently, so Voltara normalises it:

- Handles both milli-amp and micro-amp reporting (some OEMs, e.g. Huawei, report mA directly)
- Corrects OEM sign conventions using the battery status
- Falls back to estimating current from the charge-counter change on devices where the direct current properties are missing or return zero
- Filters single-sample sensor glitches with a median filter and jump guard, so the graph doesn't dip on noise
- Guides Xiaomi/Huawei users to battery settings if the OEM battery manager kills the notification service

> Note: mA accuracy ultimately depends on your phone's battery hardware. Some devices report approximate values, and a few report none at all — on those, Voltara estimates from the charge counter.

## Requirements

- Android 6.0 (API 23) or newer
- Notification permission on Android 13+ (only for the charging notification)

## Permissions

| Permission | Why |
|---|---|
| `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_SPECIAL_USE` | Live charging notification while plugged in |
| `POST_NOTIFICATIONS` | Show that notification (Android 13+) |
| `RECEIVE_BOOT_COMPLETED` | Restart plug-in detection after reboot |

Voltara has **no internet permission** and collects no data.

## Building

Voltara is plain Java with no dependencies and no Gradle — it builds with the Android SDK command-line tools (`aapt2`, `javac`, `d8`, `zipalign`, `apksigner`):

```bash
export ANDROID_JAR=/path/to/android.jar   # API 34 platform
export KEYSTORE=/path/to/your.keystore
export KEY_ALIAS=your-alias
export KEY_PASS=your-keystore-password
./build.sh
```

This produces a signed `Voltara.apk`.

## Project layout

```
AndroidManifest.xml
res/                                   launcher icons + colours
src/dev/avishka/voltara/
  MainActivity.java                    gauge, graph, stats, menu
  ChargeService.java                   charging-only foreground service
  PowerReceiver.java                   plug / unplug / boot detection
  CurrentReader.java                   shared current reading + device quirks
```

## Author

**Avishka Piyumantha** — [GitHub](https://github.com/Avishka-55) · [Portfolio](https://avishka.is-a.dev/)
