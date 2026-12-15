# GhubHuck

Android hardware and connectivity toolkit, inspired by a compact utility-dashboard approach.

## Current MVP
- BLE advertisement discovery with runtime permission handling.
- NFC hardware availability indicator.
- Basic network diagnostics entry point.
- Dark Jetpack Compose interface.

## Build
Open in Android Studio with JDK 17, sync Gradle, then run the app on an Android 8.0+ device. Build from the command line with `./gradlew assembleDebug`.

## Roadmap
GATT explorer, NFC NDEF read/write, infrared support on compatible devices, network tools, BLE messaging, localization, and expanded diagnostics.

## Notes
Early source scaffold. Hardware features depend on device capabilities and Android permissions. BLE scanning is time-limited and requires permission. No root access is used.
