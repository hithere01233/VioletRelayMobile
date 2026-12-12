# Violet Relay Mobile (Android preview)

A Liquid Glass-inspired native Android prototype.

## Automatic APK builds

Every push to `main` starts the **Build Violet Relay Mobile APK** workflow. You can also start it manually from the repository's Actions tab.

When the run succeeds:
1. Open the workflow run.
2. Scroll to **Artifacts**.
3. Download `violet-relay-mobile-debug-apk`.
4. Extract the artifact ZIP and install `app-debug.apk` on your Android phone.

## Current prototype features

- Native Jetpack Compose interface.
- Select a local video using Android's system file picker.
- Discover advertised `_airplay._tcp.` services on the local network.
- Display discovered receiver names, addresses and ports.
- Select a discovered receiver in the UI.

## Important limitation

**This preview does not yet transmit video over AirPlay.** Device discovery is not the AirPlay sender protocol. Pairing/authentication, session setup, media transport, playback controls, subtitle handling and video/audio compatibility still need to be implemented and tested against a real receiver.

## Build configuration

- Android Gradle Plugin 8.7.3
- Gradle 8.9
- Kotlin 2.0.21
- JDK 17
- Android compile SDK 35
- Minimum Android SDK 26
