# Pasin

A minimal, bilingual Android alarm clock. Kotlin, Jetpack Compose and Room; alarm operation is offline. Android 8.0 (API 26) and later.

## Build and test

Use JDK 17 and Android SDK 35. Keep the local SDK location in an untracked local.properties file.

```sh
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintRelease
```

Release builds require the publisher's existing signing credentials, stored outside Git. See app/build.gradle.kts and tools/UPDATE_RELEASES.md. Never commit signing keys or passwords.

The signed APK is the installation file; the AAB is a store distribution artifact. Release files belong in GitHub Releases, not the source tree.

## QA

Unit tests cover scheduling, device profiles, update routing and task models. Android instrumentation covers alarm playback, notification actions, schedule restoration and update checks. Use an emulator for automated ringing and visual checks. Pixel 10 emulator testing is not a substitute for validating HyperOS on a physical device.

Bazaar update checks use the included official SDK. Myket and direct update availability require configuration of the publisher HTTPS feed.
