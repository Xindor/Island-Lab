# Island Lab

A customizable Dynamic Island for Xiaomi HyperOS. Pull down from the island to open apps, use widgets, or launch a floating window without leaving the current screen.

**[Download the latest APK](https://github.com/Xindor/Island-Lab/releases/latest)** · Android 14 or later · English, Russian and Ukrainian

## Get started

1. Install the signed APK from [Releases](https://github.com/Xindor/Island-Lab/releases) and open Island Lab.
2. Follow the setup guide to enable the Island Lab accessibility service and turn on the island.
3. Allow notification access for event cards and media detection. Grant Nearby Devices access for Bluetooth headphones.
4. If the island disappears in the background, check autostart and battery restrictions for Island Lab in HyperOS.

You can replay setup from **About**. To update, install a newer APK signed with the same certificate. If you used a debug build, export your settings before uninstalling it.

## Using the panel

| Gesture | Action |
| --- | --- |
| Pull down on the island | Open the panel |
| Swipe left or right | Switch pages |
| Hold an app icon | Choose how to open the app |
| Drag an item to the edge in the layout editor | Move it to another page |
| Pull up on the widget catalog handle | Expand the catalog |
| Tap outside the panel | Collapse the island |

Arrange apps and widgets on a 5 × 4 grid. Leave adjacent cells free when enlarging a widget. Adjust icon size, labels, tint, blur and opening speed in panel settings.

Built-in widgets include digital and analog clocks, calendar, battery, storage, a dashboard, photos, search, weather, rotation controls and an app drawer. Xiaomi and third-party widgets appear when their providers expose them through Android AppWidget. Each provider determines which settings are available.

## Events and compatibility

Island Lab displays calls, headphones, downloads and screen recording. It can hide during media playback to leave room for the system player. If automatic charging detection does not match your phone, select a charging profile manually.

Animations were tuned on a Xiaomi 14T Pro running HyperOS 4. Floating window size and placement, background blur and Always On Display visibility depend on the firmware. On the lock screen, Island Lab requests a plain black island without controls.

## Privacy and backups

The accessibility service draws the panel. Its configuration disables window content retrieval and gesture injection. Event detection uses notifications and media session state. Search queries go to the selected browser or search app.

Export or restore settings from **About**. Keep backups private because they include app identifiers from your layout. After reinstalling, grant permissions again, reconnect system widgets and reselect photos.

## Build from source

Use JDK 21 and Android SDK Platform 37.1 (`platforms;android-37.1`). Set `ANDROID_HOME` or specify the SDK path in `local.properties`.

```sh
./gradlew :app:testDebugUnitTest :app:lintRelease :app:assembleRelease
```

On Windows, use `.\gradlew.bat` instead of `./gradlew`. The unsigned APK is written to `app/build/outputs/apk/release/app-release-unsigned.apk`. Sign it separately or use `:app:assembleDebug` for local development.

## Credits

Created by [Xindor](https://github.com/Xindor) at [EVK Studio](https://evkstudio.com). Built with Kotlin, Jetpack Compose, Miuix and Android Views. See **About → Licenses** for third-party notices and details about Dynamic Motion 2.5 as a design reference.

## License

Copyright 2026 Xindor (EVK Studio). Island Lab is licensed under the [Apache License 2.0](LICENSE).

Dependencies retain their own licenses. See [third-party notices](THIRD_PARTY_NOTICES.md) for the libraries included in the Android build.
