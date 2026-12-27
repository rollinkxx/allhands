# All Hands (Android)

Native Android client for the OpenHands Cloud API V1 and the sandbox agent-server API.
Kotlin + Jetpack Compose Material 3, no WebView.

Current scope: phases 1-8.

- Phase 1: buildable Gradle skeleton and Material 3 onboarding screen.
- Phase 2: OkHttp data layer, kotlinx.serialization DTOs, typed errors, unit tests.
- Phase 3: encrypted API key storage, conversation list, conversation detail with polling and follow-up sending.
- Phase 4: read-only live API smoke test that runs in CI on the emulator.
- Phase 5: start a new conversation from the app, including start-task polling.
- Phase 6: upload files from the app through the sandbox agent-server API.
- Phase 7: security hardening (no cleartext, no backups, no secrets in logs or UI).
- Phase 8: signed release workflow and API notes.

## Features

- Onboarding validates the API key against `GET /api/v1/users/me` before saving it.
- The API key and identity are encrypted with a non-exportable Android Keystore key.
- Conversation list: server-side title search, paging with `next_page_id`, pull to refresh.
- Conversation detail: 2 second event polling while the screen is visible, follow-up messages.
- New conversation: instruction, optional repository, branch and title. The POST is sent once and an
  asynchronous start task is polled until `READY`, `ERROR`, or the 3 minute timeout.
- File upload: Storage Access Framework picker, 25 MiB limit, empty files rejected, uploads land in
  `uploads/` inside the conversation workspace. A visible user message then names the relative
  path so the agent knows about the file; a failed message keeps the upload and offers retry.
- Signed release APK built by a manual GitHub Actions workflow.

## Requirements

- JDK 21
- Android SDK with platform 36 and build-tools 36.0.0 (or `ANDROID_HOME` pointing at a local install)

## Build and test

```bash
./gradlew testDebugUnitTest          # unit tests (MockWebServer, DTOs, storage, repositories, view models)
./gradlew lintDebug                  # Android lint
./gradlew assembleDebug              # debug APK
./gradlew assembleRelease            # release APK, unsigned unless signing env vars are set
./gradlew connectedDebugAndroidTest  # Compose, Keystore and security config tests, needs an emulator/device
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
- The app sets `android:allowBackup="false"`, excludes every backup domain, and also disables
  cleartext traffic in the manifest and in `res/xml/network_security_config.xml`.
- Undecryptable ciphertext (for example after a Keystore reset) is dropped instead of crashing.

The storage logic depends on `KeyValueStore` and `SecretCipher`, so it is unit tested on the JVM with
an in-memory store and a JVM AES-GCM cipher. The real Keystore round trip is covered by an
instrumented test.

## Data layer

`com.rollinkxx.allhands.data.api` wraps the OpenHands Cloud V1 endpoints with OkHttp:

- `GET /api/v1/users/me`
- `GET /api/v1/app-conversations/search?limit=N&page_id=<next_page_id>&title__contains=<query>`
- `GET /api/v1/app-conversations?ids=<id>[,<id>]`
- `POST /api/v1/app-conversations` with `initial_message`, `selected_repository`, `selected_branch`, `title`
- `GET /api/v1/app-conversations/start-tasks?ids=<start_task_id>`
- `GET /api/v1/conversation/<id>/events/search?limit=N&sort_order=TIMESTAMP_DESC` (newest page first; `page_id` reads older pages)
- `POST /api/v1/app-conversations/<id>/send-message` with `{"content":[{"type":"text","text":"..."}]}`

DTOs use `ignoreUnknownKeys = true` and `explicitNulls = false`. Failures map to the sealed
`ApiError` type: 401, 403, 404, 409, 410, 429 (with `Retry-After`), 5xx, other status codes,
`IOException`, serialization failures, and local validation failures.

### Starting a conversation

`POST /api/v1/app-conversations` is not idempotent. The app therefore sends it at most once per
submit and never retries it automatically. If the response already contains a `READY` task with an
`app_conversation_id`, the detail screen opens immediately. Otherwise the read-only
`GET /api/v1/app-conversations/start-tasks` lookup is polled every 2 seconds until:

- `READY` with an `app_conversation_id`: open the new conversation.
- `ERROR`: show the server `detail` and stop.
- 3 minutes elapse: stop and warn the user to check the conversation list before starting another
  conversation, because the task may still complete.

Transient polling failures are retried because the lookup is read-only. A 401 on polling stops the
flow and returns to onboarding.

### File upload

Uploads use the sandbox agent server, not the Cloud API:

1. Read the conversation record (`GET /api/v1/app-conversations?ids=<id>`) and use its
   `conversation_url` and `session_api_key`.
2. Derive `agent_server_url` from `conversation_url` only. The URL must be HTTPS on port 443, the
   host must be under an OpenHands runtime domain (`*.all-hands.dev`, `*.openhands.dev`, or the bare
   domains), and the path must be exactly `/api/conversations/<conversation id>`. User input is never
   used to build this URL.
3. Read the workspace root with `GET {agent_server_url}/api/conversations/<id>`.
4. Upload with `POST {agent_server_url}/api/file/upload?path=<absolute path>` using the header
   `X-Session-API-Key: <session_api_key>` and multipart field `file`.
5. Treat a 200 as success only when the JSON body has `success: true` and a `file_size` equal to
   the local byte count. Then download the same absolute path from `/api/file/download` and compare
   the byte count. A missing file or size mismatch is a failure, never success.
6. Only after verification, post one visible follow-up message naming `uploads/<file name>`.
   If that send fails the file stays uploaded, the message shows a failure with retry, and retry
   sends only the message. One message is sent per relative path. Verification failures show the
   endpoint host, absolute path, HTTP status, and response body, with no session or API key.

File names are sanitized (no `/`, `\`, control characters, `.` or `..`) and the destination is
always `uploads/<file name>` relative to the workspace root, so a crafted name cannot escape the
workspace. The session key is kept only in memory for the duration of the request; it is never
stored, logged, or shown in the UI.

## Screens

- Onboarding: validates the key with `GET /users/me` before saving it, then shows the validated identity.
- Conversation list: paging, pull to refresh, server-side title search, a New action, and empty,
  loading and error states with retry. 401 signs the user out and returns to onboarding.
- New conversation: instruction, repository, branch and title fields, progress text per start-task
  status, and a clear error state. A failed start is never retried automatically.
- Conversation detail: polls events, renders user and assistant messages, tool actions,
  observations and a safe fallback for unknown kinds, sends text follow-ups, and attaches files up
  to 25 MiB. 409, 410, 429 and 503 are shown as clear messages and are never retried automatically.

## Security notes

- The API key is stored only as Keystore-encrypted ciphertext.
- The sandbox session key is used only in the `X-Session-API-Key` header and is redacted from
  `AppConversation.toString()` so it cannot leak through crash reports or debug logging.
- There is no logging in production code. The only `Log` calls are in the opt-in instrumented live
  test and they never include keys or message bodies.
- Cleartext HTTP is disabled globally; the network security config only trusts system CAs.
- Android backup and device transfer are disabled for every data domain.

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

## Signed release

The signing keystore is managed by the repository owner; do not create or commit a new one.

GitHub only exposes `workflow_dispatch` for a workflow file that exists on the default branch
(`main`). If this workflow is not on `main` yet, `gh workflow run` returns HTTP 404 even when the
file is present on the feature branch. In that case the repository owner has to add the workflow to
`main` first, or run it from the Actions UI after it lands on the default branch.

```bash
# 1. Trigger the workflow on the working branch
gh workflow run signed-release.yml --ref feat/android-greenfield -f notes="local verification"

# 2. Watch it and download the artifact
gh run list --workflow signed-release.yml --limit 1
gh run watch <run-id>
gh run download <run-id> -n allhands-release-signed

# 3. Verify the APK signature locally
$ANDROID_HOME/build-tools/36.0.0/apksigner verify --verbose --print-certs app-release.apk
```

The workflow itself runs `apksigner verify --verbose --print-certs` and prints the certificate
subject and SHA-256 digests in its log. `apksigner` does not print the validity window, and the APK
is v2 signed, so `keytool -printcert -jarfile` does not apply. Read the validity from the signing
certificate (for example with `openssl x509 -inform DER -noout -subject -dates` on the extracted
certificate) or from the keystore with `keytool -list -v`.

### Required repository secrets

| Secret | Used by | Purpose |
| --- | --- | --- |
| `OPENHANDS_TEST_API_KEY` | Android CI emulator job | Read-only live API smoke test |
| `ANDROID_KEYSTORE_BASE64` | Signed release | Base64 encoded PKCS#12/JKS keystore |
| `ANDROID_KEYSTORE_PASSWORD` | Signed release | Keystore password |
| `ANDROID_KEY_ALIAS` | Signed release | Key alias inside the keystore |
| `ANDROID_KEY_PASSWORD` | Signed release | Key password |

No secret is ever written to the repository, the Gradle files, or the logs.

## Known limitations

- Events are polled over HTTP; the WebSocket event stream is not used.
- The repository list is typed by hand (`owner/name`). Repository discovery through the API is not
  implemented.
- Account preferences, git provider selection, and agent/profile switching are not implemented.
- Uploads are one file at a time, are not resumable, and always go to `uploads/` in the workspace.
  There is no download or delete action yet.
- The UI does not stream intermediate start-task progress from `stream-start`; it polls.
- Starting a conversation takes as long as the sandbox takes. The 3 minute timeout is a UI guard,
  not a server cancellation.
- The release APK is distributed as a workflow artifact, not through a store.
- Live start-task and upload behavior was verified manually on 2026-12-26; see
  `docs/openhands-api-notes.md`.

## Project layout

```
app/src/main/java/com/rollinkxx/allhands/
  MainActivity.kt
  di/                  AppContainer (shared clients, encrypted key store, repositories)
  data/api/            OpenHandsApi, OpenHandsApiClient, ApiError, ApiResult, JSON config
  data/api/model/      User, AppConversation, AppConversationStartTask, ConversationEvent, request DTOs
  data/secure/         ApiKeyStore, EncryptedApiKeyStore, SecretCipher, AndroidKeystoreSecretCipher
  data/repository/     Auth, Conversation, ConversationCreation, ConversationFiles repositories
  data/upload/         URL policy, validation, SAF reader, agent-server client
  ui/                  AllHandsApp navigation, error text mapper
  ui/onboarding/       API key entry and validation
  ui/conversation/     List, detail, new conversation screens, view models, event mapper
  ui/theme/            Material 3 theme
app/src/test/          unit tests (DTOs, errors, storage, repositories, view models, upload rules)
app/src/androidTest/   Compose screen tests, Keystore tests, security config test, read-only live smoke test
docs/                  API notes
```
