# OpenHands Cloud API / Feature Parity Matrix

**Audit date:** 2026-12-26
**Evidence basis:** Public OpenHands documentation pages linked below. This is an API/documentation audit, not a live test against a user's account. No personal API key was used.

## Verified Cloud API surface

| User journey / operation | Documented API contract | Auth evidence | Status / implementation constraint |
|---|---|---|---|
| Bring-your-own API key | User creates a key in OpenHands Cloud Settings > API Keys; the key is shown once. | Overview examples use `Authorization: Bearer`. | **Supported, with contract conflict:** store only locally using Keystore-backed encryption; never log or embed. Validate endpoint auth with contract tests and report the overview/OpenAPI discrepancy. |
| List/search conversations | `GET /api/v1/app-conversations/search`; supports `title__contains`, time filters, `sandbox_id__eq`, `page_id`, `limit` (max 100), and `include_sub_conversations`. Response has `items` and `next_page_id`. | Generated OpenAPI says `X-Access-Token`. | **Supported.** The DTO also documents sensitive `session_api_key` and `conversation_url`; keep session credentials in memory only and validate the conversation host before any direct agent-server call. |
| Start a conversation | `POST /api/v1/app-conversations`; request includes optional `initial_message`, selected repository/branch, git provider, agent profile/model, etc.; returns start task. | Overview cURL example says `Authorization: Bearer`; generated OpenAPI schema says `X-Access-Token`. | **Supported with auth discrepancy.** Use only documented body fields and surface start-task status/errors. Do not claim repository discovery/branch enumeration until its API is verified. |
| Start status / execution status | Overview documents polling `GET /api/v1/app-conversations/start-tasks?ids=...` and `GET /api/v1/app-conversations?ids=...`; conversation search also returns sandbox/execution states. | Overview examples use Bearer; generated endpoint details should be rechecked before production calls. | **Supported with header verification required.** Use bounded backoff and stop on terminal states. |
| Send follow-up text | `POST /api/v1/app-conversations/{conversation_id}/send-message`; body `content[]` accepts text and/or image URL blocks, plus `run`; sandbox must be RUNNING. | Generated OpenAPI says `X-Access-Token`. | **Supported.** Map 409/410/503 states to useful UI messages; don't silently retry a non-idempotent send. Image URL input is not the same as binary attachment upload. |
| Queue message before ready | `POST /api/v1/conversations/{conversation_id}/pending-messages`; returns message id and 1-based queue position; documented cap is 10. | Generated OpenAPI says `X-Access-Token`. | **Supported.** Use only when conversation is not ready; show queue position and 429. |
| Conversation history / activity | `GET /api/v1/conversation/{conversation_id}/events/search`; supports kind/time filters, sort order, page cursor, and limit (max 100). | Generated OpenAPI says `X-Access-Token`. | **Supported.** Render supported event kinds with unknown-kind fallback; deduplicate/order events by documented timestamps/IDs. A live WebSocket is not required for the first version. |
| Read workspace file | `GET /api/v1/app-conversations/{conversation_id}/file?file_path=...`; response is a string; docs say missing files return an empty string. | Generated OpenAPI says `X-Access-Token`. | **Supported for text read only.** Validate relative paths and distinguish empty content from transport/API errors. |
| Upload file | OpenHands' official `upload-skills` cookbook documents `POST {agent}/api/file/upload?path=...` with multipart field `file`. Official Cloud conversation docs expose `conversation_url` and a per-conversation `session_api_key`; cookbook resolves an Agent Server URL from Cloud sandbox data. | Official cookbook sends the Cloud key to Cloud routes and the per-conversation `session_api_key` to Agent Server using `X-Session-API-Key`. These credentials must never be interchanged. | **Supported through documented Agent Server route.** Use only a server-returned conversation URL, HTTPS, validated OpenHands runtime host suffix, conversation-scoped key held in memory, a sanitized relative workspace destination, size cap, and Storage Access Framework. |
| Repository / branch selection | Start body accepts `selected_repository`, `selected_branch`, and `git_provider`. Cloud docs cover GitHub, GitLab, and Bitbucket connections. | Start endpoint header conflict applies. | **Partial.** Manual repository/branch entry is possible; a list/picker needs a documented discovery endpoint or supported integration API not established by this audit. |
| Preferences | Cloud UI docs list language, sound notifications, sandbox grouping, repository history, and Git identity settings. The settings page describes account-level settings but no API routes were found in the reviewed settings page. | No supported settings API established. | **Partial.** Local language/theme/notification preferences can be native-only; account settings must not be represented as synchronized unless an API contract is verified. |
| Provider login / account management / integrations | Cloud getting-started docs describe GitHub/GitLab/Bitbucket login and Slack installation; these are website account/integration flows. | Not covered by the personal Cloud API key API references reviewed here. | **Not implemented by API-key-only client without additional documented endpoints.** Do not embed WebView or automate credential/OAuth flows. |
| Agent-server direct WebSocket / workspace API | Official Cloud conversation records expose `conversation_url` and `session_api_key`; Agent Server docs require `X-Session-API-Key` for authenticated `/api/*` routes. Conversation Tags cookbook demonstrates using the Cloud-issued session key against the server URL. | Cloud API key authenticates Cloud routes; session key authenticates only its Agent Server conversation. | **Supported for explicitly documented file upload/read flows.** Keep the key memory-only and validate the API-issued HTTPS URL before adding the session header. WebSocket parity remains a separate unverified item; first release can poll Cloud events. |

## Authentication contract discrepancy

The Cloud API overview shows `Authorization: Bearer <API_KEY>` in its conversation examples. Generated OpenAPI references for conversation operations declare `X-Access-Token`, while OpenHands' official cookbook uses `X-Session-API-Key` for Cloud app-server calls. These first-party sources conflict. The native client should probe only these documented header forms against the fixed official Cloud host, remember the first successful form alongside the encrypted key, and use that same form for Cloud endpoints. Agent Server requests are a distinct trust boundary and must always use the per-conversation `session_api_key` with `X-Session-API-Key`.

## Release parity statement

This implementation can provide a useful native client for the documented Cloud REST routes above, including a documented Agent Server file upload flow. It cannot truthfully claim full OpenHands website parity while repository discovery, synchronized account preferences, provider/account management, and full WebSocket/live-activity parity remain unverified. The Agent Server upload flow is documented in an official OpenHands cookbook, but applying it to arbitrary user-selected conversation files still requires strict URL/session/path/size validation and tests.

## Primary sources

- [OpenHands Cloud API overview](https://docs.openhands.dev/openhands/usage/cloud/cloud-api)
- [Cloud UI / getting started](https://docs.openhands.dev/openhands/usage/cloud/cloud-ui)
- [Application settings](https://docs.openhands.dev/openhands/usage/cloud/application-settings)
- [Start app conversation](https://docs.openhands.dev/openhands/usage/cloud/api-reference/conversations/start-app-conversation)
- [Search app conversations](https://docs.openhands.dev/openhands/usage/cloud/api-reference/conversations/search-app-conversations)
- [Send message to conversation](https://docs.openhands.dev/openhands/usage/cloud/api-reference/conversations/send-message-to-conversation)
- [Queue pending message](https://docs.openhands.dev/openhands/usage/cloud/api-reference/pending-messages/queue-pending-message)
- [Search events](https://docs.openhands.dev/openhands/usage/cloud/api-reference/events/search-events)
- [Read conversation file](https://docs.openhands.dev/openhands/usage/cloud/api-reference/conversations/read-conversation-file)
- [Agent Server overview](https://docs.openhands.dev/sdk/guides/agent-server/overview)
- [Agent Server authentication and API architecture](https://docs.openhands.dev/sdk/arch/agent-server)
- [Official file upload cookbook](https://docs.openhands.dev/cookbook/upload-skills)
- [Conversation URL and session-key cookbook](https://docs.openhands.dev/cookbook/conversation-tags)
- [Official upload example source](https://github.com/OpenHands/enterprise-cookbook/blob/main/upload-skills/upload_skills.py)
