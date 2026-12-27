# AGENTS.md

Repository memory for agents working on this project.

## Project

Native Android client for the OpenHands Cloud API V1. Kotlin, Jetpack Compose Material 3, no WebView.
Package `com.rollinkxx.allhands`, minSdk 26, targetSdk 36, compileSdk 36.

## Build and test

```bash
./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease
./gradlew compileDebugAndroidTestKotlin
```

Instrumented tests run in GitHub Actions on emulator API 26 and API 36 (`.github/workflows/android-ci.yml`).
There is no `/dev/kvm` in the agent sandbox, so device tests are CI-only.

## Release

Push a tag matching `vMAJOR.MINOR.PATCH` to publish a signed APK. `.github/workflows/release-on-tag.yml`
derives `versionName` from the tag and `versionCode` as `major*10000 + minor*100 + patch`, verifies the
signature and the version metadata, then attaches `allhands-<version>.apk` and `SHA256SUMS.txt` to a
GitHub release. Tags with a suffix such as `-rc1` publish a prerelease. Signing secrets:
`ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`.

## Working agreement: discuss before coding

The orchestrator does not hand down instructions that are implemented blindly. Every non-trivial change
follows this loop:

1. Orchestrator writes a spec with the problem, the evidence, and the constraints.
2. The implementing agent replies with a critique: what is wrong, risky, or contradicts the existing code,
   and what it would do differently. No code is written in this step.
3. Orchestrator answers the critique, accepts or rejects each point with a reason, and only then writes
   "lanjut coding".
4. Implementation, tests, and a report with evidence follow.

Rules that keep the loop honest:

- An agent that disagrees must say so instead of silently implementing its own version.
- The orchestrator must change its mind when the evidence says so, and must say so explicitly.
- Claims of success need evidence from a command that actually ran: a run URL, a log line, a hash.
- Tests are never weakened to make a build pass. If an old test encodes wrong behaviour, show it and
  explain the replacement.

## Release authority and no-idle rule

- When every agreed item is finished and verified, the orchestrator releases the new APK version
  immediately. No confirmation from the user is required or wanted.
- The orchestrator must not idle while a release is still pending. Polling intervals stay short
  (about 30-60 seconds), and any waiting time is spent on verification work that can be done now.
- OpenHands Cloud quota is not a constraint. Do not defer work to save sandbox time.
- Discussion rounds stay short: one critique, one answer, then code. Do not stretch a discussion
  into long polling loops.

## Known API behaviour

- `GET /api/v1/conversation/{id}/events/search` returns the oldest events first unless
  `sort_order=TIMESTAMP_DESC` is sent. `TIMESTAMP_ASC` is rejected with 422.
- `POST /api/v1/app-conversations/{id}/send-message` accepts long text; a 1561-character message
  round-trips intact.
- `DELETE /api/v1/app-conversations/{id}` exists and removes the conversation.
- Agent server upload: `POST {agent_server}/api/file/upload?path=<absolute>` with `X-Session-API-Key`
  and a multipart field named `file`. A 200 response alone does not prove the file landed; verify with
  `GET /api/file/download?path=<absolute>` and compare sizes.
- Uploading a file does not notify the agent. A follow-up message that names the path is required.
