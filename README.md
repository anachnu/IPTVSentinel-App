<p align="center">
  <img src="docs/logo.jpg" alt="IPTVSentinel Player" width="820">
</p>

<h1 align="center">IPTVSentinel</h1>

<p align="center">
  An IPTV player for Android TV and Fire TV — own code, own UI, no third-party player inside.<br>
  Kotlin · Media3/ExoPlayer · Xtream Codes API · remote-first three-pane interface
</p>

<p align="center">
  <img alt="version" src="https://img.shields.io/badge/version-0.5.0-9C5CFF">
  <img alt="minSdk" src="https://img.shields.io/badge/minSdk-24-blue">
  <img alt="targetSdk" src="https://img.shields.io/badge/targetSdk-35-blue">
  <img alt="platform" src="https://img.shields.io/badge/platform-Android%20TV%20%7C%20Fire%20TV-black">
</p>

---

## What it is

IPTVSentinel talks to an **Xtream Codes** panel (`player_api.php`) and plays live channels, movies
and series. Built for a TV remote: every screen is a d-pad focus chain, no touch required.

<p align="center">
  <img src="docs/screenshot-browse.png" alt="Browse screen" width="640">
</p>

## Features

| | |
|---|---|
| **Three-pane browse** | Section rail · categories with live counts · preview + item list |
| **Live preview** | Focusing a channel starts a muted preview; it is released before full-screen playback so the panel's single connection is never doubled |
| **Live TV** | All panel categories, channel logos, `##### GROUP #####` separator rows filtered out |
| **Movies (VOD)** | Categories → films with posters → playback via `/movie/<id>.<ext>` |
| **Series** | Categories → shows → seasons/episodes → playback via `/series/<id>.<ext>` |
| **Favourites** | Hold **OK** on any channel, film or series to save it |
| **Downloads** | Hold **OK** on a film to store it on the device and play it offline |
| **Search** | Free-text search over the cached live catalogue |
| **Settings** | Playlist info, live panel check (status / expiry / connections), cache reset, change playlist |
| **Reload** | Drops the cached catalogues and refetches from the panel |
| **Splash** | 3-second frame animation with the app version underneath |

## Remote controls (Fire TV / Android TV)

| Key | Action |
|---|---|
| ↑ ↓ ← → | Move focus (rail → categories → items) |
| OK | Select / play / save (hold = favourite or download) |
| Back | Previous screen; leaves the player back to the channel list |
| Play/Pause | Media controls on the player screen |

The player also carries an on-screen **Back** button, so a mouse/touch device works too.

## Install (sideload)

Grab the APK from [Releases](../../releases) — debug-signed, so uninstall any older copy first if the signature clashes:

```bash
adb install -r IPTVSentinel-0.5.0.apk
```

Works on Android TV and Fire OS 8 (Android 11) or newer. No Play Store listing, no billing, no analytics.

## Build from source

```bash
# JDK 21 is required — AGP 8 fails in jlink under JDK 27
export JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home

# Android SDK (cmdline-tools) — put its path in local.properties
echo "sdk.dir=/path/to/android-sdk" > local.properties

./gradlew assembleDebug
# → app/build/outputs/apk/debug/app-debug.apk
```

> `gradle.properties` pins `org.gradle.java.home`; keep that pin or the build fails with a
> `JdkImageTransform` error that never mentions the JDK.

## How it works

```
MainActivity      splash → straight into BrowseActivity (form only when no playlist is saved)
BrowseActivity    three panes: rail · categories · preview + items; owns the muted preview player
PlayerActivity    one stream: media controls, on-screen Back, error mapping per panel code
SeriesDetailActivity  episodes of one show (get_series_info)
SearchActivity    text search over the cached live catalogue
FavoritesActivity / DownloadsActivity / SettingsActivity
Playlist.kt       Xtream Codes endpoints, catalogue parsers, URL builders, 302 resolver
Images.kt         46dp thumbnails: memory LRU + disk cache, four workers
```

**Panel-specific details worth knowing**

- Live/VOD/series URLs answer with a **302 to a tokenised edge host**. ExoPlayer following that
  redirect fails with `HTTP_PROXY_AUTH (407)`; the app resolves it itself, off the main thread,
  and hands the final URL to the player.
- Panel status codes are surfaced as plain messages: `407` = item not in the subscription.
- Catalogues are cached (`streams_json`, `vod_json`, `series_json`); Reload clears them.
- Lists cap at 150 rows per category because every row carries artwork — use Search beyond that.

## Privacy

The playlist (host, username, password) is stored only on the device, in the app's private
preferences. Nothing is sent anywhere but your own panel, and no credentials exist in this repo.

The screenshots in this README were taken against a **test panel** that is no longer reachable;
channel and category names are whatever that panel returned.

## License

MIT — see [LICENSE](LICENSE). The app name, logo and artwork are original to this project.
