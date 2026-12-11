<p align="center">
  <img src="docs/icon.png" width="112" alt="Any Audio Video Remuxer app icon">
</p>

<h1 align="center">Any Audio Video Remuxer</h1>

<p align="center">
  <b>Lossless remux, trim, cut, split and join of audio and video files – offline and without re-encoding.</b><br>
  Stream copy · 11 languages · Batch queue · No internet
</p>

<p align="center">
  <a href="LICENSE"><img alt="License: Apache-2.0" src="https://img.shields.io/badge/License-Apache--2.0-blue"></a>
  <img alt="Android 8.0+" src="https://img.shields.io/badge/Android-8.0%2B-3DDC84">
  <a href="../../releases/latest"><img alt="Version 3.0" src="https://img.shields.io/badge/Version-3.0-success"></a>
  <img alt="No internet permission" src="https://img.shields.io/badge/Internet-not%20required-lightgrey">
</p>

<p align="center">
  <b>English</b> ·
  <a href="README.fr.md">Français</a> ·
  <a href="README.de.md">Deutsch</a> ·
  <a href="README.ru.md">Русский</a> ·
  <a href="README.zh.md">中文</a> ·
  <a href="README.hi.md">हिन्दी</a>
</p>

---

Any Audio Video Remuxer changes the container of audio and video files or cuts them without decoding and without re-encoding. Every output is written with FFmpeg stream copy (`-c copy`), so picture and sound stay exactly as in the source. Before anything is written, a **lossless check** shows the real keyframe and packet positions that will be used and refuses combinations that would not work without changes. On the phone the app is called **AV Remuxer**.

**Download:** the APK is on the [Releases page](../../releases/latest). Requires Android 8.0 or later.

## Screenshots

<table>
<tr>
<td><img src="docs/screenshots/en/main.png" width="200" alt="Edit screen"></td>
<td><img src="docs/screenshots/en/queue.png" width="200" alt="Queue with progress"></td>
<td><img src="docs/screenshots/en/settings.png" width="200" alt="Settings"></td>
<td><img src="docs/screenshots/en/first-start.png" width="200" alt="Language choice on first start"></td>
</tr>
</table>

## What it does

| Operation | What happens |
|---|---|
| Remux | Copies the selected streams into another container (MKV, MP4, MOV, WebM, TS, M2TS, OGG, …) |
| Trim | Keeps one range |
| Cut | Removes one or more ranges and joins the rest |
| Split | Splits at the given points |
| Interval | Splits into parts of equal length |
| Join | Joins files whose stream parameters are identical |

Compressed video cannot be cut at any frame without re-encoding. Cut points are therefore moved to the next keyframe, and the check shows the exact deviation before you start.

## Features

- Batch processing of many files or whole folders (optionally with subfolders)
- Queue that keeps working in the background (Android foreground service of type `mediaProcessing`)
- Progress bar with percentage, elapsed time and estimated remaining time – per file and for the whole queue
- Debug log as a .txt file: active for 24 hours after installation, afterwards for one minute after every start; can be switched on immediately or set from a number of minutes up to permanent; can be viewed, copied, shared and exported
- 11 interface languages: English, German, Mandarin Chinese, Hindi, Spanish, French, Arabic, Bengali, Portuguese, Russian and Urdu – chosen on the first start, changeable at any time in the settings
- Button to reset all inputs and button to exit the app
- No internet permission, no tracking, no ads

## Background limit

Android 15 and newer allow about six hours of background media processing within 24 hours. When this limit is reached, the running file is stopped cleanly, its partial output is deleted and the job waits in the queue again. Open the app and tap **Resume**.

## Building

Open the project in Android Studio (JDK 17 or newer, Android SDK 35) and build the variant `githubRelease`, or run:

```
./gradlew assembleGithubRelease
./gradlew testGithubDebugUnitTest
```

Without your own `github-signing.properties` the APK is signed with your local debug key.

## License

Apache License 2.0 – see [LICENSE](LICENSE). The app uses FFmpegKit (`dev.ffmpegkit-maintained:ffmpeg-kit-full` 8.1.9) with the FFmpeg 8.1 libraries; both are licensed under the LGPL.
