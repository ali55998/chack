# Chack

Chack is a wireless phone diagnostic tool built with Kotlin and Jetpack Compose. It pairs with a target device over ADB, runs a full diagnostic sweep, and generates a shareable PDF report.

## Device Pairing

1. On the target device, enable Developer Options and turn on Wireless Debugging.
2. Tap "Pair device with pairing code" and note the IP address, pairing port, and pairing code.
3. In Chack, enter the IP address, pairing code, and pairing port, then tap Start Diagnostic.

If the connection fails, make sure the target device is already paired and that both devices are on the same Wi-Fi network. Some devices show a separate debugging port after pairing; if needed, use that port in the app's port field.

## Build

Run the build script from the repo root:

```bash
./build.sh
```

The debug APK is generated at:

```
app/build/outputs/apk/debug/app-debug.apk
```

## Dev Container

The dev container installs Java 17 and Android SDK (API 34, build tools 34.0.0), accepts SDK licenses, and pre-downloads Gradle dependencies on first run.
