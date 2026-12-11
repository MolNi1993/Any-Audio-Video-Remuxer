<p align="center">
  <img src="docs/icon.png" width="112" alt="App-Symbol von Any Audio Video Remuxer">
</p>

<h1 align="center">Any Audio Video Remuxer</h1>

<p align="center">
  <b>Verlustfreies Remuxen, Kürzen, Schneiden, Teilen und Verbinden von Audio- und Videodateien – offline und ohne Neukodierung.</b><br>
  Stream Copy · 11 Sprachen · Stapel-Warteschlange · Ohne Internet
</p>

<p align="center">
  <a href="LICENSE"><img alt="License: Apache-2.0" src="https://img.shields.io/badge/License-Apache--2.0-blue"></a>
  <img alt="Android 8.0+" src="https://img.shields.io/badge/Android-8.0%2B-3DDC84">
  <a href="../../releases/latest"><img alt="Version 3.0" src="https://img.shields.io/badge/Version-3.0-success"></a>
  <img alt="No internet permission" src="https://img.shields.io/badge/Internet-not%20required-lightgrey">
</p>

<p align="center">
  <a href="README.md">English</a> ·
  <a href="README.fr.md">Français</a> ·
  <b>Deutsch</b> ·
  <a href="README.ru.md">Русский</a> ·
  <a href="README.zh.md">中文</a> ·
  <a href="README.hi.md">हिन्दी</a>
</p>

---

Any Audio Video Remuxer wechselt den Container von Audio- und Videodateien oder schneidet sie, ohne zu decodieren und ohne neu zu kodieren. Jede Ausgabe entsteht per FFmpeg-Stream-Copy (`-c copy`), Bild und Ton bleiben also genau wie in der Quelle. Bevor etwas geschrieben wird, zeigt eine **Verlustfrei-Prüfung** die tatsächlichen Keyframe- und Paketpositionen und lehnt Kombinationen ab, die nur mit Änderungen gingen. Auf dem Handy heißt die App **AV Remuxer**.

**Download:** Die APK liegt auf der [Releases-Seite](../../releases/latest). Erfordert Android 8.0 oder neuer.

## Bildschirmfotos

<table>
<tr>
<td><img src="docs/screenshots/de/main.png" width="200" alt="Bearbeiten"></td>
<td><img src="docs/screenshots/de/queue.png" width="200" alt="Warteschlange mit Fortschritt"></td>
<td><img src="docs/screenshots/de/settings.png" width="200" alt="Einstellungen"></td>
</tr>
</table>

## Was die App macht

| Operation | Was passiert |
|---|---|
| Remux | Kopiert die gewählten Streams in einen anderen Container (MKV, MP4, MOV, WebM, TS, M2TS, OGG, …) |
| Trim | Behält einen Bereich |
| Cut | Entfernt einen oder mehrere Bereiche und fügt den Rest zusammen |
| Split | Teilt an den angegebenen Punkten |
| Interval | Teilt in gleich lange Stücke |
| Join | Verbindet Dateien mit identischen Stream-Parametern |

Komprimiertes Video lässt sich ohne Neukodierung nicht an jedem Bild schneiden. Schnittpunkte werden deshalb auf den nächsten Keyframe verschoben; die Prüfung zeigt die genaue Abweichung vor dem Start.

## Funktionen

- Stapelverarbeitung vieler Dateien oder ganzer Ordner (auf Wunsch mit Unterordnern)
- Warteschlange, die im Hintergrund weiterarbeitet (Android-Vordergrunddienst vom Typ `mediaProcessing`)
- Fortschrittsleiste mit Prozent, vergangener Zeit und voraussichtlicher Restzeit – je Datei und für die ganze Warteschlange
- Debug-Protokoll als .txt-Datei: nach der Installation 24 Stunden aktiv, danach eine Minute nach jedem Start; sofort einschaltbar oder von einigen Minuten bis dauerhaft einstellbar; lässt sich ansehen, kopieren, teilen und exportieren
- 11 Sprachen: Englisch, Deutsch, Mandarin-Chinesisch, Hindi, Spanisch, Französisch, Arabisch, Bengali, Portugiesisch, Russisch und Urdu – Auswahl beim ersten Start, jederzeit in den Einstellungen änderbar
- Knopf zum Zurücksetzen aller Eingaben und Knopf zum Beenden der App
- Keine Internetberechtigung, kein Tracking, keine Werbung

## Zeitlimit im Hintergrund

Ab Android 15 sind innerhalb von 24 Stunden etwa sechs Stunden Medienverarbeitung im Hintergrund erlaubt. Ist die Grenze erreicht, wird die laufende Datei sauber gestoppt, die angefangene Ausgabe gelöscht und der Job wartet wieder in der Warteschlange. App öffnen und **Fortsetzen** tippen.

## Selbst bauen

Projekt in Android Studio öffnen (JDK 17 oder neuer, Android SDK 35) und die Variante `githubRelease` bauen, oder:

```
./gradlew assembleGithubRelease
./gradlew testGithubDebugUnitTest
```

Ohne eigene `github-signing.properties` wird die APK mit dem lokalen Debug-Schlüssel signiert.

## Lizenz

Apache License 2.0 – siehe [LICENSE](LICENSE). Die App nutzt FFmpegKit (`dev.ffmpegkit-maintained:ffmpeg-kit-full` 8.1.9) mit den FFmpeg-8.1-Bibliotheken; beide stehen unter der LGPL.
