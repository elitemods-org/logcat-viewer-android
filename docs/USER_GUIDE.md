# Logcat Viewer — User Guide

**Version 1.0.4 · Android 8.0+**

Logcat Viewer shows the live Android logcat stream on your phone, detects Java/native crashes and ANRs, and lets you record or export filtered logs.

<img src="screenshot.png" width="340" alt="Logcat Viewer main screen">

## About

Made by [EliteMods](https://elitemods.org). Open **⋮ menu → About** in the app for the version, links and privacy note.

<img src="about.png" width="340" alt="About screen">

## 1. Install

1. Download the APK from the repository Releases page and copy it to the phone.
2. Tap the APK and allow **Install unknown apps** for the file manager/browser when asked.
3. Open **Logcat Viewer**.

## 2. Grant log access

Android does not allow a normal app to read other applications' logs. Choose **one** of the options below.

| Option | Needs | Recommended when |
|---|---|---|
| **Root** | KernelSU / Magisk | The phone is rooted |
| **Shizuku** | Shizuku app | No root, but you can start Shizuku |
| **ADB** | A PC with ADB, once | No root and no Shizuku |
| **App-only** | Nothing | You only need this app's own logs |

### Root (recommended if the phone is rooted)

1. Open the app. When KernelSU/Magisk asks for root, tap **Allow** (choose “remember”/“forever” if offered).
2. The badge at the bottom-right shows **ROOT**. The app detects root automatically on later launches — you do **not** need to set it up again.
3. If it still shows **APP ONLY**: open **Settings → LOG ACCESS → Re-detect** and allow the root prompt. Check that your root manager granted Logcat Viewer.

> Only grant root to apps you trust. Logs can contain passwords, tokens and personal data.

### Shizuku (no root)

1. Install **Shizuku**: <https://shizuku.rikka.app/>
2. Start Shizuku using its official guide: <https://shizuku.rikka.app/guide/setup/> (Android 11+ wireless debugging, or a PC with ADB).
3. Open Logcat Viewer and tap **Grant** in the yellow banner.
4. Allow **Logcat Viewer** in the Shizuku dialog. The badge shows **SHIZUKU**.

<img src="shizuku-grant.png" width="340" alt="Shizuku permission banner">

> On non-rooted phones Shizuku must be started again after a reboot.

### ADB / READ_LOGS (no root, needs a PC once)

1. Install **Android platform-tools** on the PC: <https://developer.android.com/tools/releases/platform-tools>
2. On the phone: **Settings → About phone → tap Build number 7 times**. Then enable **Developer options → USB debugging**.
3. Connect the phone by USB, accept the debugging prompt, then run:

   ```bash
   adb shell pm grant org.elitemods.logcatviewer android.permission.READ_LOGS
   ```

4. Start a stream. On Android 13+ the phone asks **“Allow … to access all device logs?”** — choose **Allow one-time access**.
5. The badge shows **ADB**. The prompt may appear again after the app restarts; root or Shizuku avoids it.

> Some Android 13+ devices reject this grant. Use root or Shizuku if READ_LOGS does not work.

### App-only

Without any of the above, only Logcat Viewer's own log records are shown. The yellow banner reminds you. Tap **Set up** to open Settings and retry an access method.

## 3. Basic use

<img src="settings.png" width="340" alt="Log access settings">

- **Start / Stop** — the buttons in the top bar.
- **Search** — matches tag and message; type `pid:5455` to follow one PID.
- **V D I W E F A** — level filters. All levels, including Verbose (V), are on by default.
- **APP** — pick one or more applications, or **All apps**.
- **Filter icon** — tag include/exclude, crashes-only, application and PID filters.
- **Pause** — freezes the view while logs keep buffering. **Jump to live** returns to the newest line.
- **Long-press a row** — copy it, filter by PID/package/tag, exclude its tag, or open/copy its crash report.
- **Bug icon** — crash inspector. Tap a crash to read the full report.
- **Settings** — auto-start, buffer size, initial tail, crash-buffer preload, font size and log access.
- **About** — ⋮ menu → About: elitemods.org description, version and links.

## 4. Crash inspector

<img src="crash-inspector.png" width="340" alt="Crash inspector">
<img src="crash-report.png" width="340" alt="Crash report">

The app detects Java exceptions (`FATAL EXCEPTION`), native signals/tombstones (including vendor `CRASH` dumps and `crash_dump64` lines) and ANRs.

Tap a crash to open the report. It includes the device model, Android version, build fingerprint, application version, PID, stack trace/tombstone and the log lines leading to the crash. Use the copy button to share it with the app developer.

## 5. Record and export

- **Record filtered log** — menu → Record filtered log. Pick a file; the file picker usually opens **Downloads** (Internal storage → Download) and suggests `record_<device>_<date>_<time>.log`. The app writes the current visible log, then every new matching line; filter changes are added as comments. Stop from the red **REC** banner or the notification. The file is flushed every second.
- **Export visible log** — saves the current filtered view as `logcat_<device>_<date>_<time>.txt` in the folder you pick.
- **Export full buffer** — saves everything currently buffered as `..._full.txt`.
- **Copy visible log** — copies the current view.

The file is saved in the folder you choose in the Android file picker; the app does not hide it in private storage. Check **My Files → Internal storage → Download** first if you tapped Save without changing the folder.

## 6. Troubleshooting

- **Badge says APP ONLY** — no log access; see section 2.
- **No logs** — check **All apps**, the level chips, search text and whether the target app is running.
- **Root not detected** — confirm your root manager granted Logcat Viewer; **Settings → Re-detect**. For diagnostics, run `adb logcat -s LogCatViewer`.
- **Shizuku not detected** — start Shizuku and check its permission for Logcat Viewer.
- **READ_LOGS not granted** — run the adb command again and accept the one-time dialog.
- **Can't find a recording** — check the folder you selected in the file picker; usually **Download**. Look for a name starting with `record_`.
- **High battery/CPU** — stop the stream when not needed; reduce the buffer size in Settings.
- **Privacy** — logs can contain passwords, tokens and personal data. Only share the lines you need, and only with people you trust.

## Links

- elitemods.org: <https://elitemods.org>
- Shizuku: <https://shizuku.rikka.app/>
- Shizuku setup: <https://shizuku.rikka.app/guide/setup/>
- Android platform-tools: <https://developer.android.com/tools/releases/platform-tools>
- Android ADB: <https://developer.android.com/tools/adb>
