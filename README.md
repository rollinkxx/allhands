# OpenHands Mobile

Native Android client foundation for OpenHands Cloud. The app uses Kotlin and Jetpack Compose; it does not embed the website in a WebView.

## Requirements

- Android 10 or newer (API 29+).
- JDK 21 for the pinned Android Gradle Plugin build.

## Build and test

```bash
./gradlew testDebugUnitTest lintDebug assembleDebug
./gradlew connectedDebugAndroidTest
```

The GitHub Actions workflow runs unit tests, lint, a debug APK build, and instrumented smoke tests on Android emulator API 29 and API 36.

Release builds enable R8 code minification and resource shrinking. The manual `Signed APK release` workflow reads signing material only from repository Actions secrets and uploads the verified APK as a workflow artifact. Never commit a keystore, signing password, or API key.

## Current scope

This commit establishes the Android project structure, Compose entry point, release optimization, emulator CI, and signed-release workflow. OpenHands Cloud API integration and the feature/API parity audit are subsequent implementation tasks. File upload must use a verified documented API route before it is enabled.
