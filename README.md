# Violet Relay Mobile (Android preview)

A Liquid Glass-inspired Android prototype.

## Build an APK
The GitHub Actions workflow runs automatically when code is pushed to `main`, and can also be started manually from the Actions tab. It builds a debug APK and uploads it as an artifact named `violet-relay-mobile-debug-apk`.

## Current prototype features
- Native Jetpack Compose interface.
- Select a local video using Android's system file picker.
- Discover advertised `_airplay._tcp.` services on the local network.
- Display discovered receiver names, addresses and ports.

## Important limitation
This preview does **not** yet send media over AirPlay. Device discovery is not the AirPlay sender protocol. Pairing/authentication, media session setup, media transport, playback controls, subtitle handling and video/audio compatibility still need to be implemented and tested against a real receiver.

## Build settings
- Android Gradle Plugin 8.7.3
- Gradle 8.9
- Kotlin 2.0.21
- JDK 17
- Android compile SDK 35
- Minimum Android SDK 26
