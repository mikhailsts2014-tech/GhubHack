# GhubHack 2.2.0

Android hardware companion built with Kotlin and Jetpack Compose.

## What's included

- Refreshed dark dashboard with clearer status hierarchy, compact capability indicators and four-tab bottom navigation.
- Tool catalog, recent NFC/BLE activity view and app information/settings screen.
- BLE scan with Android runtime permissions, 12-second timeout, stop control, device count and local search filter.
- NFC reader mode while the app is open, with recent NDEF reads shown in a history section (session-only).
- Network diagnostics showing active transport and Android's validated-internet status, with a refresh action.
- Infrared hardware detection through Android ConsumerIrManager.
- Compatibility guidance for TVs, air conditioners, electric scooters and interactive classroom boards.

## Compatibility limits

There is no universal command that can power on/off every TV, air conditioner, scooter or classroom board. IR control requires a phone with an IR emitter and verified device-specific codes. Scooter and classroom-board control requires the manufacturer's supported API/protocol and explicit owner or school authorization. These integrations are not presented as implemented in this release.

NFC requires NFC hardware and works while the app is in the foreground. BLE scanning requires Bluetooth and runtime permission. Network status uses Android ConnectivityManager and does not guarantee that a remote service is reachable.

## Build

Use Android Studio with JDK 17, then run `gradle assembleDebug`. GitHub Actions builds a debug APK on pushes to main and pull requests targeting main.

## Safety and privacy

No root access, hidden device control, lock bypass, or arbitrary BLE command injection. Nearby BLE identifiers are shown locally for the active scan. NFC tag contents are displayed locally and are not uploaded.
