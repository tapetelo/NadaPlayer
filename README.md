# Nada Player

A warm retro vinyl music player for your local library — spinning records, amber glow, and your songs front and center.

![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84) ![Kotlin](https://img.shields.io/badge/Kotlin-Compose-7F52FF) ![License](https://img.shields.io/badge/License-MIT-blue)

## Features

- **Local library** via MediaStore: Songs, Albums, Artists, Folders, Playlists — with search and sorting (title, artist, recently added, duration) and album art. **Folders** (in the sidebar) groups songs by their storage folder, with Play all and Shuffle per folder.
- **Sidebar navigation**: a slide-in menu (hamburger button or edge swipe) with Home, Songs, Albums, Artists, Folders, Playlists, Favorites, Equalizer, and Settings. The bottom bar shows Home, Songs, Albums, Artists, and Playlists.
- **Settings**: theme **Dark** (warm retro), **Light** (warm cream retro), or **System** (follows your device) — the status and navigation bars match the theme; show or hide the bottom bar; default Now Playing artwork style (Vinyl or Cover). All choices are saved and apply instantly.
- **Background playback** with Media3: notification controls, lockscreen controls, headset buttons, audio focus, and auto-pause when headphones are unplugged.
- **Now Playing**: a spinning vinyl record with your album art as the center label, warm gradient background tinted from your cover, animated visualizer bars, seekbar, shuffle, repeat (off / all / one), queue, swipe cover for next/previous, persistent mini-player.
- **Favorites & playlists**: mark favorites, build your own playlists, plus **Recently played** and **Most played** sections (stored with Room).
- **Equalizer**: system equalizer presets and band sliders, Bass Boost, and Virtualizer — reachable from Now Playing and from the sidebar.
- **Lyrics**: synced local `.lrc` files next to your music, with the active line highlighted.
- **Sleep timer** and **playback speed** from 0.5x to 2x.
- **3 built-in demo tracks** so the app works right away, even with an empty library.
- **Warm retro vinyl** design in the dark theme: deep brown, cream, and amber. Typography uses your device system font. UI language: English.

## Download & install

1. Open the [Releases](../../releases) page and download `NadaPlayer-v1.1.2.apk`.
2. On Android 13, allow installs from your browser or file manager: **Settings → Apps → Special app access → Install unknown apps** → enable it for that app.
3. Open the APK and tap **Install**. Grant the music permission when asked.
4. (Optional) Verify the download with `NadaPlayer-v1.1.2.apk.sha256`.

Requires Android 8.0 (API 26) or newer. Updates install in place and keep your playlists, favorites, and settings.

## Build it yourself

Requirements: JDK 17 and the Android SDK (compile SDK 35).

```bash
./gradlew assembleRelease
```

For a signed release build, provide your keystore via environment variables:

```bash
export KEYSTORE_PATH=/path/to/keystore.jks
export KEYSTORE_PASSWORD=<redacted>
export KEY_ALIAS=...
export KEY_PASSWORD=<redacted>
./gradlew assembleRelease
```

Without those variables the release build falls back to the debug signing key, which is fine for local testing.

Tech stack: Kotlin, Jetpack Compose (Material 3), Media3 (ExoPlayer + MediaSessionService), Room, DataStore, Coil, Palette.

## License

MIT — see [LICENSE](LICENSE).
