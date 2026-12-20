<p align="center">
  <img src="docs/readme/bliss.svg" width="100%" alt="Bliss — Your music, in full color.">
</p>

<p align="center">
  <strong>A native Android music player for the DrivePlayer library.</strong><br>
  Pick an album, follow the lyrics and save songs for the ride home.
</p>

<p align="center">
  <a href="https://github.com/x9code/Bliss/releases/latest/download/Bliss.apk"><img src="docs/readme/download.svg" width="211" alt="Download Bliss APK"></a>
  &nbsp;
  <a href="https://x9code.github.io/Bliss/"><img src="docs/readme/website.svg" width="184" alt="Visit the Bliss website"></a>
</p>

<p align="center">
  Android 8.0+ &nbsp; · &nbsp; Guest listening &nbsp; · &nbsp; GPL v3<br>
  <a href="https://github.com/x9code/Bliss/releases/latest">Release notes and SHA-256</a> &nbsp; · &nbsp;
  <a href="#installation">Installation</a> &nbsp; · &nbsp;
  <a href="docs/PRIVACY.md">Privacy</a> &nbsp; · &nbsp;
  <a href="#build-from-source">Build from source</a>
</p>

## Inside Bliss

<p align="center">
  <img src="docs/home.png" width="30%" alt="Speed dial with album covers and the floating mini-player">
  &nbsp;
  <img src="docs/player.png" width="30%" alt="Now playing with full-screen artwork, lyric preview and playback controls">
  &nbsp;
  <img src="docs/settings.png" width="30%" alt="Bliss display and playback settings">
</p>

| Feature | How to use it |
| --- | --- |
| Speed dial | Swipe through four pages with up to nine covers each. Filter by folder or revisit **Recently played** at the bottom of Home. |
| Player | Tap the mini-player or swipe up. Drag the artwork down to collapse it. Swipe sideways to skip songs. |
| Synced lyrics | Tap the cover to open lyrics. Tap a timed line to seek, or adjust timing in 100 ms steps. Word and line timing depend on the track. |
| Queue and timer | Long-press a cover to play it next. Open **Up next** from the player or tap the moon to set a sleep timer. |
| Offline playback | Choose **Download** in a song’s menu. Keep Bliss open until the transfer finishes. Find saved songs in **Library → Downloads**. |
| Personalization | Choose Rose, Ocean or Mint, or let **Dynamic theme** follow the artwork. Set a preferred refresh rate up to 120 Hz on compatible devices. |

[Explore the settings tour and screenshot gallery](https://x9code.github.io/Bliss/#personalize)

## Installation

1. On an Android 8.0 or newer device, download [Bliss.apk](https://github.com/x9code/Bliss/releases/latest/download/Bliss.apk) from GitHub Releases.
2. Open the APK. If prompted, allow installation from the browser or file manager you used. You can turn this permission off afterward.
3. Connect to the internet for the first catalog sync. Play as a guest, or use **Settings → Profile** to sync playlists, favorites and recent plays with your DrivePlayer account.

For updates, install the new APK over the previous version. Version 1.4.2 uses the same local development signing certificate as the earlier Bliss APKs. Android requires a matching certificate for in-place updates. Uninstalling removes guest data and downloads.

## What changed in 1.4.2

Since the first GitHub release, the mini-player and navigation float over the library with a blurred backdrop on Android 12+ and a tinted fallback on older devices. Drag across the tabs to switch sections. The player controls sit higher, lists fade as they scroll under the header, and the active album can set the theme. The current build uses Inter for lyric text.

## Music and privacy

Bliss streams from the hosted [DrivePlayer catalog](https://www.driveplayer.online/). The [web app and API](https://github.com/x9code/DrivePlayer) are separate. No music, service account credentials or private Drive files ship in the APK.

LyricsPlus and LRCLIB receive track metadata when lyric lookup is enabled. Turn it off in **Settings → Synced lyrics**. Downloads are available to all profiles on the same installation. [Read how data is handled](docs/PRIVACY.md).

## Build from source

Use Android Studio with Android SDK 36.1 and JDK 17 or newer compatible with the included Gradle 9.2.1 wrapper. The Android package is `online.driveplayer`.

```sh
./gradlew assemblePreview testDebugUnitTest lintDebug
```

On Windows, use `gradlew.bat` instead of `./gradlew`. The installable APK is at `app/build/outputs/apk/preview/app-preview.apk`. The preview variant uses release runtime settings and your machine’s local debug key. A locally built APK will usually have a different signature from the GitHub download. Use `assembleDebug` for debugging.

**Architecture** — Kotlin, Jetpack Compose and Material 3 render the UI. Media3 ExoPlayer runs in a playback service. Coil loads artwork, AndroidX Palette extracts theme colors, and Ktor and OkHttp connect to DrivePlayer.

The [website](docs/index.html) is static HTML, CSS and JavaScript served from `main/docs` by GitHub Pages.

## Credits and license

Bliss builds on [BitChord](https://github.com/kushagrasinghx/BitChord) for lyric rendering, player motion and the floating navigation. See [third-party credits](THIRD_PARTY.md) and the [GNU GPL v3 license](LICENSE). Inter, Vazirmatn and Source Serif 4 have their own font licenses.

[Report a bug or request a feature](https://github.com/x9code/Bliss/issues)
