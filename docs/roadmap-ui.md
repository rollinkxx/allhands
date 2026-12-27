# All Hands UI roadmap M0-M3

This document is the agreed plan for replacing one-by-one chat patches with a single event
pipeline. It is the reference for M0 through M3. Work outside the active milestone is not mixed
into it.

## Principles

1. A timeline row is a message, a step, or a notice. It is never a raw event dump.
2. Every event kind has a renderer. An unknown kind becomes one aggregated row, not one row per
   event.
3. `ActionEvent` and `ObservationEvent` pair by `action_id`, with `tool_call_id` as fallback.
   Reasoning belongs to the same step card.
4. Internal events become status, chips, or step decorations. They do not become timeline rows.
5. Large internal events are removed before they enter view state, not merely hidden at render time.
6. Real time uses measured polling. No WebSocket or SSE path is present in the documented API.
7. User text is never shortened silently. Tool and reasoning text is capped with an explicit open
   action.

## M0. Trust fixes

Status: implemented on `feat/m0-trust-fixes`.

### Goal

Restore trust in navigation, uploading, attachment rows, list order, and memory safety without
changing the timeline architecture.

### Changes

- System back closes an overlay first, then navigates. Detail and new conversation install one
  route-level handler. The list does not intercept back, so back from the list leaves the app.
- Upload is a four-phase state machine: `RESOLVING`, `WORKSPACE`, `UPLOADING`, `VERIFYING`.
  Timeouts are 30 s, 60 s, 120 s, and 20 s. Resolve and workspace timeouts retry once after one
  second; upload and verify never retry automatically. The user can cancel, and byte progress is
  throttled to four updates per second.
- Verification uses one `Range: bytes=0-0` request. The client never sends `HEAD` and never falls
  back to a full GET. A server that ignores Range produces `uploaded to workspace, not verified`.
- Attachment rows show a paperclip, name, size, relative `uploads/...` path, state, and retry.
- The announcement message that tells the agent about a file is hidden from the transcript. The
  attachment row is the single visible record. A failed announcement keeps the uploaded bytes and
  retries only the announcement.
- Pending attachment metadata is stored in `SavedStateHandle`. After process death the row returns
  as cancelled with `pick the file again after the app restarts`, without a retry that cannot work.
- The conversation list merges a 30-day `updated_at__gte` window (limit 100) with the normal
  created-at history page, deduplicates by id, and sorts by `updated_at` descending, then
  `created_at` descending, then id.
- Returning from a detail refreshes the list without pull-to-refresh.
- A payload gate drops `SystemPromptEvent`, `LLMCompletionLogEvent`, `TokenEvent`, and
  `StreamingDeltaEvent`. `ConversationStateUpdateEvent` survives only for `execution_status` and
  `stats`. Events above 256 KiB become metadata plus an 8 KiB safe preview.

### Acceptance

| Criterion | Test |
|---|---|
| System back from detail and new conversation reaches the route callback | `BackNavigationTest` (instrumented and pure) |
| An open overlay closes before navigation | `BackNavigationTest` |
| The list installs no back callback | `BackNavigationTest` |
| Upload reports all four phases | `ConversationFilesRepositoryTest` |
| Cancel marks the row cancelled and stops the job | `ConversationDetailViewModelTest` |
| Byte progress becomes a fraction | `ConversationDetailViewModelTest` |
| Unverified upload keeps its state and reports announcement failure | `ConversationDetailViewModelTest` |
| A pending attachment survives process death as pick-again | `ConversationDetailViewModelTest` |
| Range 206 proves the size; 200 or 405 is unverified; 404 is failure | `OkHttpAgentServerApiTest` |
| No HEAD and no full GET verification | `OkHttpAgentServerApiTest` |
| Attachment shows size, path, icon, unverified state, and restore state | `ConversationDetailRouteTest` |
| Upload bar shows phase, percentage, and cancel | `ConversationDetailRouteTest` |
| File size formatting is stable and locale-independent | `FileSizeTest` |
| List sorts by updated activity with created-at and id tie-breaks | `ConversationListViewModelTest` |
| The recent request sends `updated_at__gte` and limit 100 | `ConversationListViewModelTest`, `OpenHandsApiClientTest`, `ConversationRepositoryTest` |
| Refresh key reloads the list without pull | `ConversationListRouteTest` |
| Huge agent state never reaches the timeline | `ConversationDetailViewModelTest` |
| Internal kinds are dropped and oversized events keep metadata plus preview | `ConversationEventPayloadGateTest` |

### Risks

- Predictive back can double-navigate if a future overlay installs a second enabled handler.
- SAF streams can stall before OkHttp sees a byte. The phase timeout bounds the user-visible wait,
  but the provider call itself may outlive the coroutine.
- A recent-activity window can miss an active conversation older than 30 days until its history
  page loads. The API has no server-side sort.
- The payload gate must never drop small state updates needed for the status bar.

### Endpoints

- `GET /api/v1/app-conversations/search` with `updated_at__gte`
- `GET /api/v1/app-conversations?ids=`
- `GET /api/v1/conversation/{conversation_id}/events/search`
- `POST /api/v1/app-conversations/{conversation_id}/send-message`
- `POST /api/file/upload`
- `GET /api/file/download` with a one-byte Range request
- `GET /api/conversations/{conversation_id}`
- `GET /api/v1/users/me`

## M1. Interactive timeline

Status: implemented on `feat/m1-interactive-timeline`.

### Goal

Turn the event stream into readable steps with reasoning, tool results, risks, critics, and
notices, while making new event kinds cheap to add.

### Changes

- Extend the event model with `reasoning_content`, `thinking_blocks`,
  `responses_reasoning_item`, `summary`, `security_risk`, `critic_result`, `tool_call_id`,
  `action_id`, `llm_response_id`, `sender`, `key`, and `value`.
- Add a renderer registry. The screen switches only on row type.
- Remove the per-event Meta concept. Unknown kinds aggregate into one expandable row.
- Render step cards from `ActionEvent` plus its `ObservationEvent`.
- Reasoning sources, in order: `reasoning_content`, non-empty `thought[].text`,
  `thinking_blocks[].thinking`, `responses_reasoning_item.summary/content`.
- Show `berpikir` with an estimated `+/-` duration and character count. Show `berpikir - kosong`
  when all sources are empty.
- Merge `SecurityAnalysisEvent.risks[actionId]` into a risk chip, and `critic_result` into a badge.
- Render notices for interrupt, pause, errors, condensation, and blocked hooks.
- Hide `SystemPromptEvent`, `LLMCompletionLogEvent`, `TokenEvent`, and `StreamingDeltaEvent`.
- Group consecutive steps into one activity bubble. The bubble shows the latest tool label, step
  count, and last status. It stays open while the agent works and closes when the agent stops.
- Show local `HH:mm` on every message bubble. Day separators stay unchanged.
- Show image attachments as image bubbles with local preview, upload progress, sent/failed state,
  retry, and a full-screen zoom viewer. Non-image files keep the file row.
- Long-press a conversation for open, rename, and delete. Delete asks for confirmation and removes
  the row only after success. Rename validates non-empty text up to 120 characters.
- Compact the composer: the draft counter appears only at 80 percent of the limit, the attach
  action shares the input row, and upload errors appear only on the attachment row.
- Use one IME inset source: `adjustResize` plus Scaffold insets, without `imePadding` on the input
  bar.

### Acceptance

- The 24 Cloud event kinds have a renderer or an explicit hidden status.
- A 66-event fixture produces 17 step cards and one message, with no internal rows.
- Pairing succeeds for 16 of 16 live observations and has explicit missing/orphan states.
- Reasoning, empty reasoning, and absent fields each have a test.
- Redacted thinking and encrypted reasoning are never rendered.
- New unknown kinds produce one aggregate row, not one row per event.
- Five consecutive steps produce one activity bubble with count five.
- A new step updates the same bubble without adding a bubble.
- The last activity bubble closes after the agent stops.
- Image bubbles show progress, sent, failed, retry, restore, and viewer states.
- Long-press actions open, rename, and delete with confirmation.
- The composer height does not change for a short draft.
- The list shrinks with a simulated IME inset and leaves no gap above the input bar.

### Risks

- Reasoning is model-dependent.
- Action and observation can be split by the 200-row window.
- Registry drift when the API adds a kind. A contract test must fail when a known kind is missing.

### Endpoints

- `GET /api/v1/conversation/{conversation_id}/events/search`
- `GET /api/v1/app-conversations?ids=`

## M1.1. Timeline trust fixes

Status: implemented on `feat/m1.1-timeline-fixes`.

### Goal

Make the timeline show real messages, never render an empty message bubble, and stop reporting
false tool statuses when the loaded page cuts a pair.

### Changes

- Initial load walks older pages until a `MessageEvent` is found, up to five pages. A newest page
  that contains only tool activity no longer opens as an activity-only screen.
- Message body extraction falls back from `llm_message.content` to `preview` and then to
  `value.content`, `value.text`, or `value.message`.
- A message with a blank body becomes a compact `pesan tanpa teks` notice. `ChatRow.Message` is
  never emitted with a blank body.
- `TimelineBuilder` receives `windowTruncated`. An action without an observation shows
  `di luar jendela`; an observation without an action shows `hasil tanpa langkah`. The old
  `menunggu hasil` and `hasil tidak ditemukan` statuses remain for a complete window.
- The initial scroll flag is keyed by conversation, so reopening a conversation does not restore a
  stale "already scrolled" flag.
- The list uses the Scaffold inner padding for its bottom content padding. The last item stays
  above the input bar. `inputBarPadding` picks one inset source so Scaffold, IME, and navigation
  padding are never summed.
- Image decoding has three limits: 256 px for the 56 dp thumbnail, at least 1080 px or the screen
  width for the bubble, and 2048 px for the full viewer. Files below 2 MB may decode at original
  size.
- Attachments are ordered by timestamp with server and optimistic rows. An attachment uses the
  announcement timestamp, so it appears at the announcement position instead of always at the
  bottom.

### Acceptance

- `RealConversationFixtureTest` builds the real 100-event fixture and finds user and assistant
  bubbles with non-empty text.
- `NoBlankMessageRowTest` proves no blank message row is rendered and blank bodies become notices.
- `TruncatedWindowStatusTest` covers both truncated statuses and the complete-window statuses.
- `OpensAtNewestTest` opens a pre-filled list at the bottom and shows the newest message.
- `LastItemAboveInputBarTest` keeps the last item above the input bar.
- `InputBarPaddingTest` proves the inset sources are never summed.
- `ImeLayoutTest` checks the input bar stays visible and the list still scrolls with a simulated
  IME inset; geometry coverage lives in the JVM padding test.
- `ImageDecodeSizeTest` covers thumbnail, bubble, and full-view limits.
- `AttachmentChronologyTest` keeps an older attachment above newer messages and the newest
  attachment at the bottom.
- `InitialBackfillTest` walks page 1 to page 4 until a message is found.

### Risks

- Backfill adds up to four extra event requests on a conversation whose newest pages are all tool
  activity.
- Truncated statuses depend on the page boundary. A pair split across pages is labelled as outside
  the window until the older page is loaded.
- Full-size image decoding can use more memory; the 2 MB original-size exception is bounded by the
  attachment size reported by the upload.

## M1.2. Initial load depth

Status: implemented on `feat/m1.2-initial-load`.

### Goal

A conversation whose newest page is all tool activity must still open with real messages, without
turning the first screen into a coding log.

### Changes

- Initial load fetches older pages until at least three `MessageEvent` rows are loaded, five pages
  are fetched, or the server has no next page.
- If the loaded rows still do not fill the viewport, the screen asks for one more page per call.
  The hard cap for the whole initial load is eight pages.
- `isLoadingInitial` drives a visible loading indicator while the multi-page fetch runs.
- A blank agent row never becomes a message row. `ChatRows` turns it into a notice, and
  `MessageRow` refuses to render a blank body, so no avatar appears without a bubble.
- `Load earlier messages` remains the explicit path for pages beyond the initial load.

### Acceptance

- `InitialLoadFetchesUntilMessagesTest` uses the real page fixtures and stops at five pages with at
  least three messages.
- `InitialLoadStopsAtPageCapTest` proves a conversation without messages stops at five pages.
- `ViewportFillTest` proves one extra page per call and a hard stop at eight pages.
- `NoAvatarWithoutBubbleTest` proves blank agent rows never become message rows.
- `LoadingIndicatorTest` proves the loading state is exposed during the initial fetch.
- `LoadingIndicatorUiTest` proves the indicator is visible.

### Risks

- A conversation with many tool events can cost up to eight event requests on first open.
- Viewport fill is driven by the list's scroll state. A list that exactly fills the screen may still
  request one extra page.
- The three-message rule is a product choice, not a server guarantee. A conversation with fewer
  than three messages stops when the server runs out of pages.

## M1.3. Chat polish

Status: implemented on `feat/m1.3-chat-polish`.

### Goal

Make the timeline read like a conversation, not a debug log.

### Changes

- Every user and assistant message renders inside a bubble with a background different from the
  screen, rounded corners, padding, and a clock. Notices also use a bubble surface instead of naked
  text.
- The message enter animation now targets visible state, so the bubble cannot stay hidden while its
  avatar is shown.
- Activity bubbles auto-open only while the agent is working. A user expansion or collapse is
  stored separately and wins over later polls.
- Step rows show only `selesai`, `gagal`, `ditolak`, and `dibatalkan`. Technical statuses such as
  `di luar jendela` and `hasil tanpa langkah` have no display label.
- Step titles use the action summary: first command line for terminal, path for file_editor,
  question for ask, then summary, command, path, question, or action kind. The tool name is a small
  label above the title.
- Blank agent rows never become message rows, and `MessageRow` refuses to render a blank body.

### Acceptance

- `MessageAlwaysInBubbleTest` and `MessageAlwaysInBubbleUiTest` prove message bubbles exist and use
  a different background from the screen.
- `ActivityBubbleCollapsedWhenIdleTest` proves the bubble closes when the agent is idle.
- `ActivityBubbleUserToggleWinsTest` proves user expansion and collapse survive later polls.
- `NoTechnicalStatusInStepsTest` proves technical statuses have no display label.
- `StepTitleIsSummaryTest` proves terminal, file_editor, and ask titles use action summaries.
- `NoAvatarWithoutBubbleTest` proves blank agent rows never become message rows.

### Risks

- A notice with a long body now takes more vertical space because it is a bubble.
- Tool-specific title rules are a product choice; unknown tools fall back to summary or action kind.

## M2. Real time and live controls

### Goal

Make new events appear without manual refresh, expose connection state, and let the user stop or
message a running agent.

### Changes

- Adaptive polling with an incremental `timestamp__gte` cursor.
- A cheap `events/count` probe while idle or paused.
- Connection indicator: `live`, `tertunda`, `gagal`.
- Payload budget per request and per stored event.
- Stop uses the agent-server interrupt endpoint.
- Pause, resume, confirmation, and `ask_user` use the agent-server endpoints.
- Sending while the agent works is allowed. 409 keeps the draft; 502 is safe to retry; 504 may have
  been saved and is never retried automatically.
- Sandbox pause and resume use the Cloud endpoints.
- The list refreshes on resume and after a detail closes.

### Acceptance

- Intervals follow the table in the polling section.
- One IOException does not end the loop. Three failures show `gagal`.
- A count probe that does not change avoids the events request.
- Responses above the budget are cut with a visible partial state.
- Stop changes the status to paused within two seconds on a fake agent server.
- Confirmation and `ask_user` call the correct endpoints.
- 409, 502, and 504 produce distinct user messages.

### Risks

- The count probe can race with a new event. Deduplication by id and the next cycle handle it.
- Direct agent-server calls require the session key. Hide the action when it is absent.
- Polling at two seconds still costs quota. Background polling must stop.

### Endpoints

- `GET /api/v1/conversation/{conversation_id}/events/search`
- `GET /api/v1/conversation/{conversation_id}/events/count`
- `POST /api/v1/app-conversations/{conversation_id}/send-message`
- `POST /api/conversations/{conversation_id}/interrupt`
- `POST /api/conversations/{conversation_id}/pause`
- `POST /api/conversations/{conversation_id}/run`
- `POST /api/conversations/{conversation_id}/events/respond_to_confirmation`
- `POST /api/conversations/{conversation_id}/ask_user/answer`
- `POST /api/v1/sandboxes/{sandbox_id}/pause`
- `POST /api/v1/sandboxes/{sandbox_id}/resume`

## M3. Workspace and management

### Goal

Show the work behind the conversation and manage conversations without a WebView.

### Changes

- Plan tab from the plan artifact.
- Files tab from the file list and text-file reader.
- Changes tab from git changes and per-file diff.
- Details tab with model, sandbox, metrics, tokens, cost, and pull requests.
- Start task stepper with all nine statuses and recovery from start-task search.
- Export to SAF.
- Optional: repository and branch picker.
- Optional: per-conversation LLM profile switch.

### Acceptance

- Every tab has loading, empty, error, and success states.
- Binary files show metadata only.
- Diff rendering is capped with an explicit open action.
- Start task `ERROR` shows detail and never retries automatically.

### Risks

- Cloud file and git proxies can return 502 when the sandbox is paused or starting.
- Large diffs and files can stall layout.
- Delete is destructive and must stay behind a confirmation.

### Endpoints

- `GET /api/v1/app-conversations/{id}/plan`
- `GET /api/v1/app-conversations/{id}/files`
- `GET /api/v1/app-conversations/{id}/file`
- `GET /api/v1/app-conversations/{id}/git/changes`
- `GET /api/v1/app-conversations/{id}/git/diff`
- `GET /api/v1/app-conversations/{id}/download`
- `PATCH /api/v1/app-conversations/{id}`
- `DELETE /api/v1/app-conversations/{id}`
- `GET /api/v1/app-conversations/start-tasks/search`
- Optional: `GET /api/v1/git/repositories/search`, `GET /api/v1/git/branches/search`
- Optional: `GET /api/v1/settings/profiles`, `POST /api/v1/app-conversations/{id}/switch_profile`

## Renderer registry

The registry maps an event kind to one of four effects:

1. `Row`: message, step, notice, or unknown aggregate.
2. `Patch`: status, stats, risk, hook note, edit, reaction, or ask answer.
3. `Hidden`: counted in debug only.
4. `Unknown`: joins the aggregate row.

The screen renders only `Message`, `Step`, `Notice`, `UnknownGroup`, and `Day`. It never branches
on event kind. Adding a kind requires one registry entry and one test; the screen does not change.
If the entry is forgotten, the kind lands in the aggregate row; it cannot spam the timeline.

Ingest order:

1. Payload gate.
2. Dedupe by id.
3. Sort by timestamp, tie-break id.
4. Index actions, observations, risks, errors, ask answers, edits, and reactions.
5. Render registry effects.
6. Apply patches to step cards.
7. Emit rows.

## Smart polling

### Intervals

| State | Interval | Strategy |
|---|---|---|
| Running and event younger than 20 s | 2 s | incremental events |
| Running but stale | 4 s | incremental events |
| Idle | 5 s | count probe first |
| Paused | 10 s | count probe first |
| Finished, error, stuck | 15 s | count probe first |
| Background | stopped | lifecycle `STARTED` |
| After send, stop, confirm, ask, resume | immediate | one fetch |

Jitter is 15 percent. The client never exceeds 30 requests per minute while active.

### Incremental fetch

- Initial page: 30 newest events.
- Cursor: maximum timestamp already stored.
- Next page: `timestamp__gte=<cursor>&limit=20&sort_order=TIMESTAMP_DESC`.
- Dedupe by id. Fetch at most three pages per cycle.
- `page_id` is for older history only.

### Budget

| Item | Limit |
|---|---|
| Initial response | 512 KiB |
| Incremental response | 128 KiB |
| Count probe | 2 KiB |
| Stored event | 64 KiB, otherwise 8 KiB preview |
| Stored timeline events | 1,000 |
| Rendered rows | 200 |

### Backoff

- Network or 5xx: 2, 4, 8, 16, 30 seconds with 20 percent jitter.
- 429: honor `Retry-After`, maximum 60 seconds.
- 401 or 403: stop and mark session expired.
- 404 or 410: stop and mark the conversation gone.
- Every loop iteration catches its own error and continues.

### Connection indicator

- `live`: no failures and last success within two intervals.
- `tertunda`: last success older than two intervals, or one to two failures.
- `gagal`: three failures or no success for 30 seconds.

## Deferred endpoints

- `POST /api/v1/conversations/{id}/pending-messages`: request body is not declared in OpenAPI and
  there is no queue read-back. It stays deferred until a consented probe.
- `POST /api/v1/app-conversations/stream-start`: start-task stream, not an event stream.
- `POST /api/conversations/{id}/events`: the Cloud send-message wrapper already handles sandbox
  state.
- `POST /api/conversations/{id}/reactions`, `/goal*`, `/fork`, `/children`, `/navigate`,
  `/condense`: not core chat.
- `POST /api/conversations/{id}/switch_llm`, `/switch_profile`, `/switch_reasoning_effort`:
  model mutations wait for M3 stability.
- `POST /api/v1/app-conversations/{id}/switch_acp_model`, `/switch_acp_effort`: ACP only.
- `POST /api/v1/app-conversations/{id}/secrets`, `/mcp`: settings, not chat.
- `POST /api/v1/sandboxes`, `/start-with-agent-profile`, `DELETE /api/v1/sandboxes/{id}`: paid or
  destructive.
- `GET /api/v1/secrets*`, `GET /api/v1/sandboxes/{id}/settings/secrets*`: secret surfaces.
- `GET /api/v1/shared-*`, organizations, billing, webhooks, admin, canvas, plugins,
  marketplaces, agent bash routes: outside the chat client.

## Verification

Local gates:

```bash
./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease
./gradlew compileDebugAndroidTestKotlin
```

CI runs the same quality job plus emulator API 26 and API 36, and reports whether
`LiveApiSmokeTest` is `EXECUTED`.


## Release notes

### v0.3.3 (M1.3)

- Messages always render inside bubbles; notices use a bubble surface too.
- Activity bubbles auto-open only while the agent works, and user toggles win.
- Technical step statuses are hidden from the timeline.
- Step titles use action summaries; tool names are small labels.
- Blank agent rows never render an avatar without a bubble.

### v0.3.2 (M1.2)

- Initial load fetches until three messages, five pages, or the end of the conversation.
- Viewport fill fetches one more page per call, capped at eight pages.
- A loading indicator is visible during the multi-page fetch.
- Blank agent rows never render an avatar without a bubble.

### v0.3.1 (M1.1)

- Initial load backfills older pages until a message is visible.
- Message bodies fall back across API shapes; blank messages become a compact notice.
- Truncated windows use `di luar jendela` and `hasil tanpa langkah` instead of false waiting or
  missing-result statuses.
- The list opens at the newest row and keeps the last item above the input bar.
- Image bubbles decode at screen width; the full viewer decodes up to 2048 px.
- Attachments follow chronological order and share the announcement timestamp.

### v0.2.3 (M1)

- Interactive timeline: activity bubbles, step pairing, reasoning, risk and critic decorations,
  unknown-event groups, and no raw internal event rows.
- Message bubbles show local `HH:mm`.
- Image attachments render as image bubbles with progress, sent/failed state, retry, restore, and a
  zoom viewer.
- Conversation long-press actions: open, rename, and delete with confirmation.
- Upload resolve and workspace timeouts are 30 s and 60 s with one retry on timeout.
- Upload errors appear only on the attachment row.
- Composer is compact and uses a single IME inset source.
- Moved from M3: rename and delete with confirmation.
