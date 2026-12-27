# OpenHands API notes

Notes for the All Hands Android client. Live checks were done on 2026-12-26 against
`https://app.all-hands.dev` (OpenAPI version reported as 1.116.2) and one sandbox.

## Authentication

| API | Header |
| --- | --- |
| Cloud app server (`/api/v1/...`) | `Authorization: Bearer <cloud API key>` |
| Sandbox agent server (`/api/...` on the runtime host) | `X-Session-API-Key: <session_api_key>` |

The Cloud key and the sandbox session key are different credentials. Never send the Cloud key to a
sandbox, and never store, log, or display the session key.

## Endpoints used by the app

| Method | Path | Auth | Notes |
| --- | --- | --- | --- |
| GET | `/api/v1/users/me` | Bearer | Validates the key and returns identity fields |
| GET | `/api/v1/app-conversations/search` | Bearer | `limit`, `page_id`, `title__contains`; returns `{items, next_page_id}` |
| GET | `/api/v1/app-conversations` | Bearer | `ids=<id>[,<id>]`; returns a bare JSON array, entries may be `null` |
| POST | `/api/v1/app-conversations` | Bearer | Starts an async start task; returns an `AppConversationStartTask` object |
| GET | `/api/v1/app-conversations/start-tasks` | Bearer | `ids=<start_task_id>`; returns a bare JSON array, entries may be `null` |
| GET | `/api/v1/conversation/<app_conversation_id>/events/search` | Bearer | `limit`, `sort_order=TIMESTAMP_DESC`, `page_id`; returns `{items, next_page_id}`. Pages are newest first; `page_id` goes older |
| POST | `/api/v1/app-conversations/<app_conversation_id>/send-message` | Bearer | Body `{"content":[{"type":"text","text":"..."}]}`; not idempotent |
| GET | `{agent_server_url}/api/conversations/<app_conversation_id>` | Session | Returns conversation info, including `workspace.working_dir` |
| POST | `{agent_server_url}/api/file/upload?path=<absolute path>` | Session | Multipart field `file`; returns `{"success":true,"file_size":N}` |

### Start conversation request

Fields the app sends:

```json
{
  "initial_message": {"content": [{"type": "text", "text": "..."}]},
  "selected_repository": "owner/repo",
  "selected_branch": "main",
  "title": "Optional title"
}
```

`selected_repository`, `selected_branch`, and `title` are omitted when blank. The full schema also
accepts `sandbox_id`, `sandbox_spec_id`, `git_provider`, `llm_model`, `max_budget_per_run`, and other
fields that the app does not use.

### Start task response and statuses

The response is the start task, not the conversation:

```json
{
  "id": "<start_task_id>",
  "status": "WORKING",
  "detail": null,
  "app_conversation_id": null,
  "sandbox_id": null,
  "created_at": "...",
  "updated_at": "..."
}
```

Status enum from the live OpenAPI schema:

`WORKING`, `WAITING_FOR_SANDBOX`, `PREPARING_REPOSITORY`, `RUNNING_SETUP_SCRIPT`,
`SETTING_UP_GIT_HOOKS`, `SETTING_UP_SKILLS`, `STARTING_CONVERSATION`, `READY`, `ERROR`.

`READY` carries `app_conversation_id`. `ERROR` carries a human-readable `detail`. Observed live
sequence for one conversation: `WORKING` on the POST response, then `SETTING_UP_SKILLS` for about
28 seconds, then `STARTING_CONVERSATION`, then `READY` roughly 30 seconds after the POST.

`POST /app-conversations` returned HTTP 200 (not 202) in this deployment. The app does not depend on
the response code beyond success and still handles both an immediate `READY` task and an async one.

### Conversation record fields used for upload

`GET /api/v1/app-conversations?ids=<id>` returns records with `conversation_url`,
`conversation_ui_url`, and, while the sandbox is running, `session_api_key`.

Observed `conversation_url` shape:

```
https://<sandbox-host>.prod-runtime.all-hands.dev/api/conversations/<app_conversation_id>
```

The app derives the agent-server base URL from this value only: HTTPS, port 443, host under
`.all-hands.dev` or `.openhands.dev`, path exactly `/api/conversations/<id>`. It never accepts a URL
from user input.

### Agent-server file upload

`POST {agent_server_url}/api/file/upload?path=<absolute path>` with a multipart `file` part and the
session key header. The path must be absolute; relative paths are rejected with HTTP 400 by the
agent server. The Android client resolves the workspace root through
`GET /api/conversations/<id>` (`workspace.working_dir`, for example `/workspace/project/<repo>`),
then uploads to `<working_dir>/uploads/<sanitized file name>`.

Live result: HTTP 200 with `{"success": true, "file_size": 29}` for a 29 byte text file.

## Verified live on 2026-12-26

- `GET /api/v1/users/me` -> 200 with an identity.
- `GET /api/v1/app-conversations/search?limit=5` -> 200, `{items, next_page_id}`.
- `POST /api/v1/app-conversations` -> 200 with a start task, `app_conversation_id` initially null.
- `GET /api/v1/app-conversations/start-tasks?ids=<id>` -> 200, bare array, reached `READY` with an
  `app_conversation_id`.
- `GET /api/v1/app-conversations?ids=<id>` -> 200, session key present while `RUNNING`.
- `GET {agent_server_url}/api/conversations/<id>` with `X-Session-API-Key` -> 200, absolute
  `workspace.working_dir`.
- `POST {agent_server_url}/api/file/upload?path=<absolute>` -> 200, `success=true`, correct
  `file_size`.

## Not proven yet

- Event streaming over WebSocket. The app polls `events/search`; no socket endpoint was exercised.
- `POST /api/v1/app-conversations/stream-start` incremental progress. The app polls start-tasks
  instead.
- Repository discovery. There is no verified endpoint in the client for listing the account's
  repositories; the repository field is typed by hand.
- Account preferences, LLM profile switching, and git provider selection. The app does not call
  those endpoints.
- The lifetime and rotation rules of `session_api_key`, and whether it is present for every sandbox
  state. Only the `RUNNING` state was observed.
- Server-side upload size limits and resumability. The app enforces a 25 MiB client limit and streams
  the body, but the server limit was not probed.
- Exact rate limits and backoff policy. 429 is mapped to a typed error with `Retry-After`, but no
  live 429 was produced.
- Behaviour for an `ERROR` start task. The mapping is implemented from the schema, but the live run
  reached `READY`.
- Relative upload paths. HTTP 400 is documented in the agent-server source and tests, not reproduced
  live by this client because it only sends absolute paths.
