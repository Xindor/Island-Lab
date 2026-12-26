<div align="center">

<picture><source media="(prefers-color-scheme: dark)" srcset="docs/art/island-lab-dark.svg"><img width="100%" src="docs/art/island-lab.svg" alt="Island Lab by EVK Studio · Dynamic Island for Xiaomi HyperOS"></picture>

<p>
  <a href="https://github.com/Xindor/Island-Lab/releases/download/v1.0.1/IslandLab-1.0.1.apk"><img src="docs/art/download.svg" alt="Download signed APK" height="34"></a>
  <a href="#get-started"><img src="docs/art/android.svg" alt="Android 14 or later" height="34"></a>
  <a href="#get-started"><img src="docs/art/language.svg" alt="English, Russian and Ukrainian" height="34"></a>
  <a href="LICENSE"><img src="docs/art/license.svg" alt="Apache License 2.0" height="34"></a>
</p>

**[Release 1.0.1](https://github.com/Xindor/Island-Lab/releases/tag/v1.0.1)** · [Setup](#get-started) · [Screenshots](#screenshots) · [Report a bug](https://github.com/Xindor/Island-Lab/issues/new?template=bug.yml)

Pull down on the island to check a widget or launch an app in a floating window.<br>
Follow a call, a download or a screen recording while you keep working.

<p>
  <a href="#live-events"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/art/events-dark.svg"><img width="32%" src="docs/art/events.svg" alt="Live events"></picture></a>
  <a href="#widgets"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/art/widgets-dark.svg"><img width="32%" src="docs/art/widgets.svg" alt="Widgets"></picture></a>
  <a href="#window-sizes"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/art/windows-dark.svg"><img width="32%" src="docs/art/windows.svg" alt="Window sizes"></picture></a>
</p>

</div>

## Screenshots

**Open the panel, hold an app icon and pick a window size.** Tap any screenshot for the full image.

<p align="center">
  <a href="docs/screenshots/panel.jpg"><img src="docs/screenshots/panel.jpg" width="32%" alt="Expanded island with search, apps, battery and a photo"></a>
  <a href="docs/screenshots/presets.jpg"><img src="docs/screenshots/presets.jpg" width="32%" alt="Long-press menu with five Chrome window sizes"></a>
  <a href="docs/screenshots/windows.jpg"><img src="docs/screenshots/windows.jpg" width="32%" alt="Two floating Chrome windows on HyperOS"></a>
</p>

<details>
<summary><strong>Panel setup, layout editor and appearance</strong></summary>

<p align="center">
  <a href="docs/screenshots/home.jpg"><img src="docs/screenshots/home.jpg" width="32%" alt="Island Lab home screen with the island enabled"></a>
  <a href="docs/screenshots/editor.jpg"><img src="docs/screenshots/editor.jpg" width="32%" alt="Resizing a photo in the panel grid"></a>
  <a href="docs/screenshots/appearance.jpg"><img src="docs/screenshots/appearance.jpg" width="32%" alt="Adjusting icon size, tint and panel blur"></a>
</p>

</details>

<details>
<summary><strong>Widget catalog, built-in widgets and Android providers</strong></summary>

<p align="center">
  <a href="docs/screenshots/catalog.jpg"><img src="docs/screenshots/catalog.jpg" width="32%" alt="Island Lab, Xiaomi and Android widget sources"></a>
  <a href="docs/screenshots/builtin.jpg"><img src="docs/screenshots/builtin.jpg" width="32%" alt="Built-in clock, weather and photo widgets"></a>
  <a href="docs/screenshots/android.jpg"><img src="docs/screenshots/android.jpg" width="32%" alt="Android widget search and providers"></a>
</p>

</details>

## Get started

1. [Download the signed APK](https://github.com/Xindor/Island-Lab/releases/download/v1.0.1/IslandLab-1.0.1.apk) and install it on a phone running Android 14 or later. You can check its SHA-256 hash in the [release notes](https://github.com/Xindor/Island-Lab/releases/tag/v1.0.1).
2. Open Island Lab, enable its accessibility service in **System permissions** and turn on **Show island**.
3. Allow notification access for event cards and media detection. Grant **Nearby devices** if you want Bluetooth headphone events.
4. Pull down on the island. Swipe between pages and tap outside the panel to close it.

Island Lab follows your phone's language and falls back to English. You can also select English, Russian or Ukrainian in the app. Replay setup from **About** at any time.

**Updating from 1.0.0?** Install the signed APK over the existing app to keep your layout. Version 1.0.1 launches floating windows directly. You no longer need Taskbar.

### Live events

In **Events & animations**, choose which cards appear and adjust their width, timing and position. Incoming calls and ongoing calls have separate switches. You can also show charging, headphone connections, downloads and screen recording, or hide the island during media playback.

If automatic charging detection picks the wrong animation, choose a charging profile manually. The available power readings vary by phone and charger.

### Widgets

Open **Island panel** to arrange apps and widgets on a 5 × 4 grid. Drag an item to the edge of the editor to change pages. Leave neighboring cells free to resize it. Adjust icon size, labels, tint and blur under **Panel appearance**.

- **Island Lab** includes clocks, calendar, battery, storage, photos, a dashboard, search, a weather shortcut, rotation controls and an app drawer.
- **Xiaomi** and **Android** show widgets that installed apps share through Android's AppWidget API. Some launcher-exclusive widgets are unavailable. Each provider controls its own settings.

Pull up on the catalog handle to expand it. Scrolling the list keeps the sheet at its current height.

### Window sizes

Hold an app icon in the panel to choose a preset. Island Lab asks Android for the following bounds within the usable screen area.

| Preset | Requested size and position |
| --- | --- |
| Large | Centered, 320 × 480 dp, rotated for landscape apps and limited to the screen |
| Tall | Centered, half the available width and height |
| Large vertical | Centered, three quarters of the available width and height |
| Max | Entire available area |
| Square | Lower half in portrait or right half in landscape |
| Open as app | Normal launch with no size request |

HyperOS and the target app can override the size, reuse a window or open full screen. **Square** follows the screen proportions, so its sides can differ in length.

### HyperOS compatibility

Animations were tuned on a Xiaomi 14T Pro running HyperOS 4. If the island disappears after a restart, check **System permissions**, autostart and battery restrictions. Blur and Always On Display support depend on the firmware. On the lock screen, Island Lab requests a plain black island without controls.

## Privacy and backups

The accessibility service draws the island. Its configuration disables window content retrieval and gesture injection. Island Lab uses notifications and media session state to detect events. The app does not request Android's Internet permission. Searches open in an external browser or search app.

> [!IMPORTANT]
> **About → Backup & restore** saves settings and app shortcuts. Applying a backup replaces your layout, removes hosted widgets and deletes Island Lab's local photo copies. Your gallery originals stay intact. Add those widgets and photos again after restoring. Keep backup files private because they include app identifiers.

## Build from source

Use JDK 21 and Android SDK Platform 37.1 (`platforms;android-37.1`). Set `ANDROID_HOME` or specify `sdk.dir` in `local.properties`.

```sh
./gradlew :app:testDebugUnitTest :app:lintRelease :app:assembleRelease
```

On Windows, use `.\gradlew.bat` instead of `./gradlew`. Sign `app/build/outputs/apk/release/app-release-unsigned.apk` separately or use `:app:assembleDebug` for local development. A build signed with another key cannot update an official release in place.

## Credits and license

Created by [Xindor](https://github.com/Xindor) at [EVK Studio](https://evkstudio.com). Built with Kotlin, Jetpack Compose, Miuix and Android Views. Island Lab is an independent project for Xiaomi HyperOS.

Copyright 2026 Xindor (EVK Studio). Island Lab source code is licensed under the [Apache License 2.0](LICENSE). See [third-party notices](THIRD_PARTY_NOTICES.md) for dependencies, references and artwork, or open **About → Licenses** in the app.
