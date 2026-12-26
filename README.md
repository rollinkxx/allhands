# All Hands (Android)

Native Android client for OpenHands Cloud API V1. Kotlin + Jetpack Compose Material 3, no WebView.

Current scope: phase 1 (buildable skeleton) and phase 2 (minimal data layer + unit tests).
Conversation UI, API key storage in the Android Keystore, and real screens are later phases.

## Requirements

- JDK 21
- Android SDK with platform 36 and build-tools 36.0.0 (or `ANDROID_HOME` pointing at a local install)

## Build and test

```bash
./gradlew testDebugUnitTest          # unit tests (MockWebServer, DTO parsing, error mapping)
./gradlew lintDebug                  # Android lint
./gradlew assembleDebug              # debug APK
./gradlew assembleRelease            # release APK, unsigned unless signing env vars are set
./gradlew connectedDebugAndroidTest  # Compose smoke tests, needs a running emulator/device
```

## Configuration

| Key | Value |
| --- | --- |
| applicationId | `com.rollinkxx.allhands` |
| minSdk / targetSdk / compileSdk | 26 / 36 / 36 |
| versionName / versionCode | 0.1.0 / 1 |
| API base URL | `https://app.all-hands.dev` |

The API key is supplied by the user at runtime and sent as `Authorization: Bearer <key>`.
No key is bundled in the APK or committed to the repository.

## Data layer

`com.rollinkxx.allhands.data.api` wraps four OpenHands Cloud V1 endpoints with OkHttp:

- `GET /api/v1/users/me`
- `GET /api/v1/app-conversations/search?limit=N`
- `GET /api/v1/app-conversations?ids=<id>[,<id>]`
- `GET /api/v1/conversation/<id>/events/search?limit=N`

DTOs use kotlinx.serialization with `ignoreUnknownKeys = true` and `explicitNulls = false`.
Event `value` and conversation `metrics` are kept as `JsonElement`, so payload shapes that differ per
event kind cannot break parsing. Failures are mapped to the sealed `ApiError` type: 401, 403, 404, 409,
429 (with `Retry-After`), 5xx, other status codes, `IOException`, and serialization failures.

## CI

- `.github/workflows/android-ci.yml`: `quality` job (JDK 21, unit tests, lint, debug and release
  assemble) plus an `emulator` job on API 26 and API 36 that runs `connectedDebugAndroidTest`.
- `.github/workflows/signed-release.yml`: manual run that decodes `ANDROID_KEYSTORE_BASE64`, builds a
  signed release APK using `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS` and `ANDROID_KEY_PASSWORD`,
  verifies the signature with `apksigner`, and uploads the artifact.

## Project layout

```
app/src/main/java/com/rollinkxx/allhands/
  MainActivity.kt
  data/api/            OpenHandsApi, OpenHandsApiClient, ApiError, ApiResult, JSON config
  data/api/model/      User, AppConversation, ConversationEvent DTOs
  ui/onboarding/       OnboardingScreen (API key entry, phase 1-2 placeholder)
  ui/theme/            Material 3 theme
app/src/test/          unit tests (DTO parsing, error mapping)
app/src/androidTest/   Compose smoke test for the onboarding screen
```
