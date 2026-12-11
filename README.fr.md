<p align="center">
  <img src="docs/icon.png" width="112" alt="Icône de l’application Any Audio Video Remuxer">
</p>

<h1 align="center">Any Audio Video Remuxer</h1>

<p align="center">
  <b>Remux, découpe, suppression de plages, division et assemblage sans perte de fichiers audio et vidéo – hors ligne et sans réencodage.</b><br>
  Copie de flux · 11 langues · File de traitement par lots · Sans Internet
</p>

<p align="center">
  <a href="LICENSE"><img alt="License: Apache-2.0" src="https://img.shields.io/badge/License-Apache--2.0-blue"></a>
  <img alt="Android 8.0+" src="https://img.shields.io/badge/Android-8.0%2B-3DDC84">
  <a href="../../releases/latest"><img alt="Version 3.0" src="https://img.shields.io/badge/Version-3.0-success"></a>
  <img alt="No internet permission" src="https://img.shields.io/badge/Internet-not%20required-lightgrey">
</p>

<p align="center">
  <a href="README.md">English</a> ·
  <b>Français</b> ·
  <a href="README.de.md">Deutsch</a> ·
  <a href="README.ru.md">Русский</a> ·
  <a href="README.zh.md">中文</a> ·
  <a href="README.hi.md">हिन्दी</a>
</p>

---

Any Audio Video Remuxer change le conteneur de fichiers audio et vidéo ou les découpe sans décodage ni réencodage. Chaque sortie est écrite par copie de flux FFmpeg (`-c copy`) : l’image et le son restent exactement identiques à la source. Avant toute écriture, une **vérification sans perte** affiche les positions réelles des images clés et des paquets utilisées et refuse les combinaisons qui ne fonctionneraient pas sans modification. Sur le téléphone, l’application s’appelle **AV Remuxer**.

**Téléchargement :** l’APK se trouve sur la [page Releases](../../releases/latest). Android 8.0 ou plus récent requis.

## Captures d’écran

<table>
<tr>
<td><img src="docs/screenshots/fr/main.png" width="200" alt="Écran de modification"></td>
<td><img src="docs/screenshots/fr/queue.png" width="200" alt="File d’attente avec progression"></td>
<td><img src="docs/screenshots/fr/settings.png" width="200" alt="Paramètres"></td>
</tr>
</table>

## Ce que fait l’application

| Opération | Ce qui se passe |
|---|---|
| Remux | Copie les flux sélectionnés dans un autre conteneur (MKV, MP4, MOV, WebM, TS, M2TS, OGG, …) |
| Trim | Garde une plage |
| Cut | Supprime une ou plusieurs plages et assemble le reste |
| Split | Découpe aux points indiqués |
| Interval | Découpe en parties de même longueur |
| Join | Assemble des fichiers aux paramètres de flux identiques |

Une vidéo compressée ne peut pas être coupée à n’importe quelle image sans réencodage. Les points de coupe sont donc déplacés vers l’image clé suivante, et la vérification indique l’écart exact avant le démarrage.

## Fonctions

- Traitement par lots de nombreux fichiers ou de dossiers entiers (sous-dossiers en option)
- File d’attente qui continue en arrière-plan (service de premier plan Android de type `mediaProcessing`)
- Barre de progression avec pourcentage, temps écoulé et temps restant estimé – par fichier et pour toute la file
- Journal de débogage au format .txt : actif 24 heures après l’installation, puis une minute après chaque démarrage ; activable immédiatement ou réglable de quelques minutes à permanent ; consultable, copiable, partageable et exportable
- 11 langues d’interface : anglais, allemand, chinois mandarin, hindi, espagnol, français, arabe, bengali, portugais, russe et ourdou – choix au premier démarrage, modifiable à tout moment dans les paramètres
- Bouton pour réinitialiser toutes les saisies et bouton pour quitter l’application
- Aucune autorisation Internet, aucun pistage, aucune publicité

## Limite en arrière-plan

À partir d’Android 15, environ six heures de traitement multimédia en arrière-plan sont autorisées par période de 24 heures. Lorsque cette limite est atteinte, le fichier en cours est arrêté proprement, sa sortie partielle est supprimée et la tâche attend de nouveau dans la file. Ouvrez l’application et touchez **Reprendre**.

## Compilation

Ouvrez le projet dans Android Studio (JDK 17 ou plus récent, Android SDK 35) et compilez la variante `githubRelease`, ou exécutez :

```
./gradlew assembleGithubRelease
./gradlew testGithubDebugUnitTest
```

Sans votre propre `github-signing.properties`, l’APK est signé avec votre clé de débogage locale.

## Licence

Apache License 2.0 – voir [LICENSE](LICENSE). L’application utilise FFmpegKit (`dev.ffmpegkit-maintained:ffmpeg-kit-full` 8.1.9) avec les bibliothèques FFmpeg 8.1 ; tous deux sont sous licence LGPL.
