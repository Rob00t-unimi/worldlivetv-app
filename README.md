# WorldLiveTV App (Standalone TV UI + TIF / Live Channels)

A standalone **Android TV** IPTV application built with **Jetpack Compose for TV**, **Media3 ExoPlayer**, **Chaquopy (Python)**, and **TV Input Framework (TIF)** support — forked from [`Rob00t-unimi/worldlivetv-tif`](https://github.com/Rob00t-unimi/worldlivetv-tif).

## Download & Install (Prebuilt APK)

Download the latest ready-to-install APK from [**GitHub Releases**](https://github.com/Rob00t-unimi/worldlivetv-app/releases/latest) (no compilation needed):

- **On Android TV / Firestick**: sideload the downloaded `.apk` via Downloader, Send Files to TV, or USB.
- **Via ADB**:
  ```bash
  adb install -r worldlivetv-app-v*.apk
  ```

---

## Credits & Upstream Sources

- **Original Kodi Add-on**: [WorldLiveTV / WorldLiveTV.github.io](https://github.com/WorldLiveTV/WorldLiveTV.github.io) (`plugin.video.wltvhelper`, GPL-3.0-or-later)
- **Base TIF Project**: [Rob00t-unimi/worldlivetv-tif](https://github.com/Rob00t-unimi/worldlivetv-tif)

All credit for the broadcaster scrapers, channel lists, and EPG goes to the **WorldLiveTV** team.

---

## Features

- **Modern Jetpack Compose for TV UI**:
  - Left navigation sidebar with **Favorites**, **Search**, and all official **WorldLiveTV** lists (`DTT`, `Regionali`, `Pluto TV`, `Samsung TV`, `Rakuten TV`, `Vari`, `Radio`, etc.).
  - Channel cards with **channel logos**, LCN numbers, category tags, **Now & Next EPG** (`wltv.xz`), and persistent **Favorites**.
- **Fullscreen TV Player (`PlayerActivity`)**:
  - **D-pad Up/Down** (`CHANNEL_UP`/`CHANNEL_DOWN`) for direct channel zapping.
  - **OK / Info** to toggle the EPG & channel OSD overlay.
  - **D-pad Right** to toggle Favorites while watching.
  - Media3 ExoPlayer with fast-start `DefaultLoadControl` (500ms) and **Widevine L3** support for unlocked-bootloader devices (e.g. Firestick LineageOS).
- **Live Channels / TIF Included**:
  - Keeps `WltvTvInputService`, `SetupActivity`, and `ChannelSyncWorker` (with 12h automatic sync, dynamic 1000-block numbering, and offline channel pre-filtering) accessible via the **Sync Live Channels** button in the sidebar.
- **Self-Updating Python Engine (`python-core/`)**:
  - Automatically checks `addons.xml` and `hotfix.json` from WorldLiveTV's GitHub repository without rebuilding the APK.

---

## Build & Install

```bash
cd android-tv-app
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```
