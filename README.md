# GhubHuck 2.0.0

Android hardware and connectivity toolkit built with Kotlin and Jetpack Compose.

## Working in 2.0
- BLE advertisement scan with Android runtime permissions, 12-second timeout, results and stop control.
- NFC reader mode while the app is open; reads available NDEF records on compatible tags.
- Network connection diagnostics: active transport and Android's validated-internet status.
- Infrared hardware detection through Android ConsumerIrManager.
- Capability/status dashboard for TVs, air conditioners, electric scooters and interactive classroom boards.

## Compatibility limits
There is no universal command that can power on/off every TV, air conditioner, scooter or classroom board. IR control requires a phone with an IR emitter and verified device-specific codes. Scooter and classroom-board control requires the manufacturer's supported API/protocol and explicit owner or school authorization. These integrations are not presented as implemented in this release.

NFC requires NFC hardware and works while this app is in the foreground. BLE scanning requires Bluetooth and runtime permission. Network status uses Android ConnectivityManager and does not guarantee that a remote service is reachable.

## Build
Use Android Studio with JDK 17, then run `./gradlew assembleDebug`. GitHub Actions builds a debug APK.

## Safety and privacy
No root access, hidden device control, lock bypass, or arbitrary BLE command injection. Nearby BLE identifiers are shown locally for the active scan.
