# Logcat Viewer for Android

A fast, native logcat viewer for your phone, with a built-in crash inspector.
Kotlin + Jetpack Compose, Android 8.0+. No ads, no tracking, no network access.

<img src="docs/screenshot.png" width="320" alt="Main screen"> <img src="docs/crash-inspector.png" width="320" alt="Crash inspector">

Made by [EliteMods](https://elitemods.org). Step-by-step guide:
[How to read Android logcat without root](https://elitemods.org/) <!-- TODO: replace with the tutorial thread URL -->.

## Features

- Live stream from the `main`, `system` and `crash` buffers
- Filter by app (multi-select, `:remote` processes), PID (`pid:5455`), level, text and tag
- **Crash inspector** for Java exceptions, native signals/tombstones and ANRs, with a
  shareable report (device, build and app version included)
- Loads the last 800 lines of the crash buffer on start, so earlier crashes are visible
- Record the filtered log to a file, or export the visible/full buffer
- Pause, jump to live, automatic reconnect, foreground service so the stream survives backgrounding
- Wide-screen layout with a permanent crash panel

## Getting log access

Android only lets a normal app read its own logs. The app uses the best backend available:

| Backend | Needs | Result |
|---|---|---|
| Root | working `su` | everything |
| [Shizuku](https://shizuku.rikka.app/) | Shizuku running and permission granted | everything, no repeated prompt |
| READ_LOGS | one-time `adb` grant | everything (Android 13+ asks for one-time consent) |
| App only | nothing | this app's own logs |

READ_LOGS grant:

```bash
adb shell pm grant org.elitemods.logcatviewer android.permission.READ_LOGS
```

Full setup, usage and troubleshooting: [docs/USER_GUIDE.md](docs/USER_GUIDE.md).

## Install

Download the APK from the [Releases](../../releases) page and install it.
You can check the signing certificate with `apksigner verify --print-certs`.

## Build

Requires JDK 17+ and Android SDK 36.

```bash
./gradlew testDebugUnitTest   # unit tests (parser, filters, crash detection)
./gradlew assembleDebug       # debug APK
./gradlew assembleRelease     # release APK (R8 minified); signed if a keystore is configured
```

To sign the release build, create `keystore.properties` in the project root (or point the
`LOGCAT_KEYSTORE_PROPERTIES` environment variable at it) with `storeFile`, `alias`,
`storePassword` and `keyPassword`. Use forward slashes in `storeFile`. No keys are included in this repository.

## Project layout

```
core/     pure Kotlin: parser, filters, crash detector/report, ring buffer
data/     preferences, root/Shizuku/local backends, package lookup, recording
service/  log session and foreground service
ui/       Compose screens, crash inspector, settings
```

## Privacy

The app does not request the internet permission and sends nothing anywhere.
Logs can still contain passwords, tokens and personal data, so only share the lines you need.

## License

[MIT](LICENSE) © 2026 EliteMods
