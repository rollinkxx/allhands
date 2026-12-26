# All Hands (Android)

Native Android client for OpenHands Cloud API V1. Kotlin + Jetpack Compose Material 3, no WebView.

Current scope: phases 1-4.

- Phase 1: buildable Gradle skeleton and Material 3 onboarding screen.
- Phase 2: OkHttp data layer, kotlinx.serialization DTOs, typed errors, unit tests.
- Phase 3: encrypted API key storage, conversation list, conversation detail with polling and follow-up sending.
- Phase 4: read-only live API smoke test that runs in CI on the emulator.

## Requirements

- JDK 21
- Android SDK with platform 36 and build-tools 36.0.0 (or `ANDROID_HOME` pointing at a local install)

## Build and test

```bash
./gradlew testDebugUnitTest          # unit tests (MockWebServer, DTOs, storage, repositories, view models)
./gradlew lintDebug                  # Android lint
./gradlew assembleDebug              # debug APK
./gradlew assembleRelease            # release APK, unsigned unless signing env vars are set
./gradlew connectedDebugAndroidTest  # Compose + Keystore tests, needs a running emulator/device
```

The instrumented live API smoke test is read-only and opt-in. It runs only when the API key is
passed as an instrumentation argument; otherwise it is skipped with a logged reason:

```bash
./gradlew connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.openhandsTestApiKey="$OPENHANDS_TEST_API_KEY"
```

## Configuration

| Key | Value |
| --- | --- |
| applicationId | `com.rollinkxx.allhands` |
| minSdk / targetSdk / compileSdk | 26 / 36 / 36 |
| versionName / versionCode | 0.1.0 / 1 |
| API base URL | `https://app.all-hands.dev` |

## Secure API key storage

`com.rollinkxx.allhands.data.secure` stores the API key and the identity returned by
`GET /api/v1/users/me` as one AES-GCM encrypted JSON blob:

- The AES key is generated in the Android Keystore and is non-exportable.
- The payload is versioned, uses a random IV per encryption, and keeps only
  `[version][iv length][iv][ciphertext]` in `SharedPreferences`.
- Nothing is written in plaintext and nothing is logged.
- Sign out removes the ciphertext and deletes the Keystore key.
- The app sets `android:allowBackup="false"` and excludes every backup domain, so the ciphertext is
  never included in Android backups or device transfer.
- Undecryptable ciphertext (for example after a Keystore reset) is dropped instead of crashing.

The storage logic depends on `KeyValueStore` and `SecretCipher`, so it is unit tested on the JVM with
an in-memory store and a JVM AES-GCM cipher. The real Keystore round trip is covered by an
instrumented test.

## Data layer

`com.rollinkxx.allhands.data.api` wraps the OpenHands Cloud V1 endpoints with OkHttp:

- `GET /api/v1/users/me`
- `GET /api/v1/app-conversations/search?limit=N&page_id=<next_page_id>&title__contains=<query>`
- `GET /api/v1/app-conversations?ids=<id>[,<id>]`
- `GET /api/v1/conversation/<id>/events/search?limit=N`
- `POST /api/v1/app-conversations/<id>/send-message` with `{"content":[{"type":"text","text":"..."}]}`

Live probing confirmed the search endpoint honours `title__contains`, so title search is server-side
and paging uses the returned `next_page_id` as `page_id`. DTOs use `ignoreUnknownKeys = true` and
`explicitNulls = false`. Event content is read from `llm_message`, `action`, `observation`, `thought`
and `tool_name`. Event `value` payloads are kept opaque and are never rendered for unknown kinds,
because state-update events can contain sensitive fields. Failures map to the sealed `ApiError` type:
401, 403, 404, 409, 410, 429 (with `Retry-After`), 5xx, other status codes, `IOException`, and
serialization failures.

## Screens

- Onboarding: validates the key with `GET /users/me` before saving it, then shows the validated identity.
- Conversation list: paging with `next_page_id`, pull to refresh, server-side title search, empty,
  loading and error states with retry. 401 signs the user out and returns to onboarding.
- Conversation detail: polls `events/search` every 2 seconds only while the screen is started (stops
  when the app goes to the background), renders user and assistant messages, tool actions,
  observations and a safe fallback for unknown kinds, and sends text follow-ups. 409, 410, 429 and
  503 are shown as clear messages and are never retried automatically because the request is not
  idempotent. Events refresh after a successful send.

## CI

- `.github/workflows/android-ci.yml`: a `quality` job (JDK 21, unit tests, lint, debug and release
  assemble) plus an `emulator` job on API 26 and API 36 that runs `connectedDebugAndroidTest` with
  KVM. The emulator job passes `secrets.OPENHANDS_TEST_API_KEY` as the `openhandsTestApiKey`
  instrumentation argument and prints whether `LiveApiSmokeTest` executed or skipped.
- `.github/workflows/signed-release.yml`: manual run that decodes `ANDROID_KEYSTORE_BASE64`, builds a
  signed release APK using `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS` and `ANDROID_KEY_PASSWORD`,
  verifies the signature with `apksigner`, and uploads the artifact.

The live API test is read-only: `GET /users/me`, `GET /app-conversations/search?limit=5`, then
`GET /conversation/<id>/events/search?limit=10` for the first returned conversation. It never creates
a conversation and never sends a message.

## Project layout

```
app/src/main/java/com/rollinkxx/allhands/
  MainActivity.kt
  di/                  AppContainer (shared OkHttp client, encrypted key store, repositories)
  data/api/            OpenHandsApi, OpenHandsApiClient, ApiError, ApiResult, JSON config
  data/api/model/      User, AppConversation, ConversationEvent DTOs
  data/secure/         ApiKeyStore, EncryptedApiKeyStore, SecretCipher, AndroidKeystoreSecretCipher
  data/repository/     AuthRepository, ConversationRepository
  ui/                  AllHandsApp navigation, error text mapper
  ui/onboarding/       API key entry and validation
  ui/conversation/     List and detail screens, view models, event mapper
  ui/theme/            Material 3 theme
app/src/test/          unit tests (DTOs, errors, storage, repositories, view models, event mapping)
app/src/androidTest/   Compose screen tests, Keystore tests, read-only live API smoke test
```
