# How Bliss handles data

Bliss for Android connects to the hosted [DrivePlayer service](https://www.driveplayer.online/). You can browse and listen without signing in.

## When you listen

- The app requests the catalog, cover images and audio over the network. The service and image hosts receive those requests. Bliss caches the catalog in app storage.
- When synced lyrics are enabled, Bliss sends track metadata such as title, artist, album and duration to LyricsPlus and, if needed, LRCLIB. This can happen as soon as a track loads. Turn off **Settings → Synced lyrics** to stop future lookups.
- Dynamic theme extracts colors from cover art on the device.

## Your library

Guest favorites, playlists and recent plays stay on this device. Signing in sends your credentials to DrivePlayer over HTTPS. The app keeps an encrypted session token using Android Keystore. It syncs favorites, playlists, history and plays with your account. Sign out from **Settings → Profile** to clear the session. Cached profile data can remain on the device.

Downloads use app-private storage. All profiles in the same installation can use them. You can remove tracks from their song menu. Clearing app data or uninstalling removes local downloads, settings, guest collections and cached data. It does not delete your DrivePlayer account.

## Website

The showcase runs on GitHub Pages. Fonts and screenshots load from the site itself. The page uses no analytics scripts. Downloads come from GitHub Releases.

For problems with the app, [open an issue](https://github.com/x9code/Bliss/issues) without sharing passwords, session tokens or private account details.
