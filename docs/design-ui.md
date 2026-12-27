# All Hands UI spec v0.2.0 - "Sunyi" chat shell

Status: final for release v0.2.0. Owner: design + UI engineering.
Scope: conversation list, conversation detail (chat), shared tokens, motion, accessibility,
and the acceptance criteria that map to automated tests.

This document is the contract. Where the implementation differs, the difference is listed in
"Known deviations" with a reason. Numbers in tables are the values in code, and the contrast
values are computed from those tokens by `ColorContrastTest`, not typed by hand.

---

## 1. Concept

"Sunyi" is a quiet ledger: information dense, one accent, no decoration that carries no data.
It is a chat app where the other participant is an agent that runs tools. The two message
sides must be readable at a glance, so sides are expressed by shape, alignment, and type, not
only by color.

- User message: right aligned compact bubble, `userBubble`, radius 18dp with a 6dp bottom-right
  corner, maximum width 78%, sans-serif body.
- Assistant message: full width card, `assistantCard` (60% `surfaceVariant` over `background`),
  radius 18dp with a 6dp bottom-left corner, small `agent` label above the text, no border.
  The card is the difference between "a person/agent said this" and "a tool did this".
- Tool action/observation: full width rail, no rounded card, 2dp start border, monospace body,
  `toolRail` background. Action rail uses `toolRailAccent` for the border; observation uses
  `toolRailBorder`.
- Unknown event kinds: muted rail, label only, never the raw payload.

The rule that separates the two channels: message = sans-serif + card/bubble shape; tool =
monospace + rail + border. Shape and type, not color alone.

---

## 2. Color tokens

Every token below exists once per theme in `ui/theme/Color.kt` and is read by
`ColorContrastTest`. Alpha compositing is not used for tokens that carry text, so the value a
test reads is the value the user sees.

### 2.1 Light

| Token | Hex | Used for |
|---|---|---|
| background | `#FBFAF8` | window, list, chat canvas |
| surface | `#FFFFFF` | top bar, input bar |
| surfaceVariant | `#EDEBE5` | base for the assistant card, chips |
| assistantCard | `#F3F1ED` | assistant message card (60% surfaceVariant over background) |
| userBubble | `#E8EDFB` | user message bubble |
| onUserBubble | `#16161A` | user message text |
| textPrimary | `#16161A` | body, titles |
| textSecondary | `#5C5B57` | meta, labels, timestamps |
| primary | `#1F5AE0` | accent, send button, action rail border |
| onPrimary | `#FFFFFF` | text on primary |
| toolRail | `#F3F1EC` | action/observation background |
| toolRailAccent | `#1F5AE0` | action rail border |
| toolRailBorder | `#D8D4CC` | observation rail border |
| outline | `#D8D4CC` | hairlines, dividers (decorative) |
| outlineStrong | `#7A756C` | control boundaries, focused input, chip outline |
| error | `#B3261E` | error text and failed state |
| onError | `#FFFFFF` | text on error fill |
| statusRunningBg / statusRunningFg | `#E3F3EC` / `#12664F` | sandbox running, agent working |
| statusIdleBg / statusIdleFg | `#EFEDE8` / `#4A463F` | idle, waiting |
| statusErrorBg / statusErrorFg | `#FBE9E7` / `#8C1D18` | error, stopped, failed |
| statusPendingBg / statusPendingFg | `#FFF1D6` / `#6B4600` | pending send, uploading, starting |

### 2.2 Dark

| Token | Hex | Used for |
|---|---|---|
| background | `#101012` | window, list, chat canvas |
| surface | `#17171A` | top bar, input bar |
| surfaceVariant | `#202024` | base for the assistant card, chips |
| assistantCard | `#1A1A1D` | assistant message card (60% surfaceVariant over background) |
| userBubble | `#1E2A47` | user message bubble |
| onUserBubble | `#E8EDFB` | user message text |
| textPrimary | `#F2F1EE` | body, titles |
| textSecondary | `#A8A6A1` | meta, labels, timestamps |
| primary | `#8FB0FF` | accent, send button, action rail border |
| onPrimary | `#101012` | text on primary |
| toolRail | `#191A1D` | action/observation background |
| toolRailAccent | `#8FB0FF` | action rail border |
| toolRailBorder | `#33333A` | observation rail border |
| outline | `#33333A` | hairlines, dividers (decorative) |
| outlineStrong | `#6E6B73` | control boundaries, focused input, chip outline |
| error | `#F2B8B5` | error text and failed state |
| onError | `#601410` | text on error fill |
| statusRunningBg / statusRunningFg | `#12312A` / `#7FE0BE` | sandbox running, agent working |
| statusIdleBg / statusIdleFg | `#24242A` / `#C9C6C0` | idle, waiting |
| statusErrorBg / statusErrorFg | `#3A1B1A` / `#F2B8B5` | error, stopped, failed |
| statusPendingBg / statusPendingFg | `#33290F` / `#F2D79A` | pending send, uploading, starting |

### 2.3 Contrast contract

Measured with WCAG 2.x relative luminance. Minimum ratios enforced by test:

- text (body, titles, labels) on its own background: 4.5
- `outlineStrong` against `background` and `surface`: 3.0
- status foreground on its status background: 4.5
- avatar initials on avatar fill: 4.5
- decorative `outline` hairlines are exempt, they are not information boundaries

Measured now (same formula as the test): light text/background 17.30, dark 16.83; secondary
6.52 / 7.81; primary as text 5.60 / 8.89; onPrimary 5.84 / 8.89; user bubble 15.41 / 12.14;
assistant card 16.00 / 15.37; tool rail 15.99 / 15.41; outlineStrong 4.39 / 3.63; status pairs
6.02-8.02 light and 8.88-10.21 dark; avatar 7.59-9.14 light and 8.68-10.06 dark.

### 2.4 Avatar palette

Repository avatars are a circle with up to two initials. The tone is picked from a fixed list by
a stable hash of the repository name, so the same repository keeps its color across devices and
sessions. Light and dark have separate lists; both keep initials at 4.5 or better.

Light fills: `#DCE6FF`, `#E4F3E7`, `#FDE7DC`, `#F3E4FA`, `#FFF3D1`, `#DDF1F4`, `#F8E1E7`,
`#EAE6DE`. Dark fills: `#23335C`, `#1D3A28`, `#43241A`, `#3A2347`, `#3C2F13`, `#123038`,
`#3D1F28`, `#302C25`.

No repository selected: `surfaceVariant` fill with `textSecondary` initials "@".

---

## 3. Typography

Platform fonts only for v0.2.0. Body uses the system sans (`FontFamily.Default`, Roboto on
Android). Tool bodies use `FontFamily.Monospace`. No font file is bundled, so the APK does not
grow and no license file has to be reviewed. A custom typeface remains a v0.3 decision gated on
a license check and a measured APK delta under 400 KB.

Scale (sp / line height, weight):

| Role | Size | Use |
|---|---|---|
| displaySmall | 28 / 34 SemiBold | empty state headline |
| headlineSmall | 22 / 28 SemiBold | screen title in the top bar |
| titleMedium | 16 / 22 Medium | conversation list title, sheet titles |
| bodyLarge | 16 / 24 Normal | message body |
| bodyMedium | 14 / 20 Normal | secondary body, compact tool line |
| bodySmall | 13 / 18 Normal | helper text, snippets |
| labelLarge | 14 / 20 Medium | buttons |
| labelMedium | 12 / 16 Medium, tracking 0.3 | sender label, chips, day separators |
| labelSmall | 11 / 14 Normal, tracking 0.4 | timestamps, status meta |

Tool body: 13 / 20 monospace. Compact tool line: 13 / 18 monospace, 1 line.
No `lineHeight` is fixed by the container; every text grows with the user font scale.

---

## 4. Layout and components

### 4.1 Conversation list (messenger shape)

Row height minimum 72dp, whole row tappable, 48dp minimum touch target for every control.

- Avatar 44dp circle, initials from `selectedRepository` (last path segment, two characters
  upper case), tone from the hash palette. No repository: "@".
- Title, `titleMedium`, one line, ellipsis.
- Snippet, `bodySmall`, one line, ellipsis. Current data: `owner/name @ branch`, or
  "No repository selected". A real last-message preview needs an API field that the v1
  conversation record does not expose; see Known deviations.
- Right column: relative time (`now`, `4m`, `2h`, `3d`, `Mar 4`), `labelSmall`.
- Status chips under the snippet: sandbox and execution, `labelMedium`, colored by state
  (running / idle / error / pending). Chips are not interactive, so they stay inside the row
  label area.
- Unread marker: none, the API has no read state.
- Hierarki visual: avatar and title first, snippet second, chips third, time top-right.

### 4.2 Conversation detail (chat)

- Top bar: conversation title (fallback to id), `headlineSmall`, one line, ellipsis; back
  control 48dp; overline status chips for sandbox and execution.
- Day separator: centered `labelMedium` on `surfaceVariant`, shown when the calendar day of a
  row differs from the previous row. Format: `Today`, `Yesterday`, `Mar 4`, `Mar 4, 2025`.
- Message grouping: consecutive messages from the same sender within 5 minutes form a group.
  Only the first row of a group shows the sender label and avatar; later rows keep the bubble
  and add 2dp top spacing instead of 8dp.
- Assistant card: `assistantCard`, radius 18 with 6dp bottom-left, label `agent` in
  `labelMedium` + `textSecondary`, full width minus 8dp end inset (it never touches the other
  side, so sides stay readable).
- User bubble: max 78% width, aligned to the end.
- Message status: pending = clock glyph + `textSecondary`; sent = time only; failed = `error`
  text with a `try again` text button. Failed never retries on its own.
- Attachment entry: card with a paperclip glyph, file name (one line, ellipsis), size, and a
  status line: uploading (pending tint + spinner), uploaded (`textSecondary`), failed (`error`
  + `try again`).
- Tool group: when three or more consecutive tool entries appear, each renders as one compact
  monospace line (one line, ellipsis) and the group ends with an explicit
  `open N steps` / `hide N steps` button. Bodies are never hidden without the button.
  Expansion is stored in the ViewModel keyed by the group id (`toolgroup-<first entry id>`),
  never derived from scroll position.
- Tool group expanded: every entry shows its full body (hard capped, see 4.4) in the rail.
- Single or double tool entries: rail with a two-line preview and an `open` toggle per entry.
- Loading skeleton: three rail-shaped blocks, no spinner, only on the first load.
- Empty state: centered headline + hint, 48dp primary action that focuses the input.
- New message FAB: appears when the user is scrolled away from the bottom and new message rows
  arrived; shows the count (`3 new`), 48dp, bottom-end, above the input bar. Tapping scrolls to
  the newest row without animation.
- Long press on a message card copies the message text to the clipboard and shows a snackbar
  `Copied`.
- Date separators, sender labels, and status chips are text, never color-only.

### 4.3 Input bar

48dp minimum controls. Attach (48dp icon button), text field (max 6 lines, grows), send (48dp
minimum, grows with the font scale). Send is disabled when the draft is blank, when a send is in
flight, or when the draft is over the limit. Optimistic send: the message appears immediately as
pending.

Draft safety rules, added after the v0.1.0 text loss report:

- The composer never clears the draft on tap. It clears only after the repository call succeeds
  and the state reports `lastSendSucceeded` for that exact text. A failed send keeps the text,
  shows the error, and offers an explicit retry on the failed row.
- A second send while one is in flight is ignored by the ViewModel, so a double tap cannot post
  twice.
- A character counter (`N / 20000`) is always visible once the draft is not empty. Over the
  limit the counter turns to the error color, a visible error line appears, and send is disabled.
  The text is never cut.
- If the server echo is a strict prefix of what was sent, the bubble keeps the full sent text,
  a visible warning reports `Server stored N of M characters`, and a Copy full text action is
  available. The longest text is remembered per event id. This is a heuristic safety net, not
  proof of where a cut happened.

### 4.4 Text limits and the no-silent-truncation rule

No user text is ever shortened without telling the user. Limits are enforced by refusing the
action with a visible message, never by cutting the payload.

- Follow-up message: 20000 characters. Over the limit the send is refused with a visible error
  and the draft is kept.
- New conversation instruction: 4000 characters. Over the limit submit is refused with a visible
  error, the counter turns red, and the instruction is kept.
- Server error detail shown in the new conversation screen: display-only, shortened at 300
  characters with a visible ellipsis. This is the only shortening in the app and it never touches
  user input or a request body.

### 4.5 Text limits

- Tool body hard cap: 2000 characters. Longer bodies are cut at the boundary with `…` and a
  `open` toggle; opening shows the same 2000-character cap, so a 20k-character observation
  never enters layout as one text node.
- Compact tool line: 200 characters, single line, ellipsis.
- Message body: no character cap, but a single text node above 8000 characters is split into
  paragraphs at newline boundaries to keep paragraph measure small.
- Any single line longer than 200 characters (minified JS, base64) is broken with
  `LineBreak.Heading`-safe wrapping inside the rail and never expands the row horizontally.

---

## 5. Motion system

All motion is finite. No `rememberInfiniteTransition` anywhere in the module; loops use
`Animatable` + `repeatable(iterations = 3)` and end in a static frame. Two gates:

1. `LocalAnimationsEnabled` from `ValueAnimator.areAnimatorsEnabled()` (API 26+), so the system
   "remove animations" setting wins.
2. Compose motion duration scale, which already applies to finite animations.

When disabled: durations become 0, skeletons and indicators render their static frame, and no
information is lost, because every state also has text.

| # | Name | Trigger | Property | Duration | Easing | Reason |
|---|---|---|---|---|---|---|
| M1 | Screen enter | route becomes visible | alpha 0 to 1, translationY 8dp to 0 | 180 ms | `CubicBezierEasing(0.05, 0.7, 0.1, 1.0)` | direction without a shared element, cheap enough for 60 fps on API 26 |
| M2 | Screen exit | back pressed | alpha 1 to 0, translationY 0 to 8dp | 120 ms | `FastOutLinearInEasing` | leave fast, do not block navigation |
| M3 | Message enter | a new row is appended after first load | alpha 0 to 1, translationY 8dp to 0 | 160 ms | `spring(dampingRatio = 0.9, stiffness = 600)` | one short arrival cue, only for rows that are new in this frame |
| M4 | Send state | draft blank / filled / sending / failed | background lerp, glyph scale 0.9 to 1 | 150 ms | `FastOutSlowInEasing` | button state must be readable, not decorative |
| M5 | Press feedback | press on row/card/button | scale 1 to 0.98, then back | 90 ms down, 150 ms up | `LinearEasing` | tactile confirmation without relying on ripple only |
| M6 | Tool group expand | `open N steps` | content size, chevron 0 to 180deg | 180 ms size, 160 ms rotate | `FastOutSlowInEasing` | shows what changed; state is also text |
| M7 | Working indicator | `activity == Working` | dot alpha 0.45 to 1 to 0.45, staggered 120 ms | 3 cycles of 700 ms, then static | `LinearEasing` | liveness signal that stops on its own and is honest |
| M8 | Skeleton | first load with empty list | block alpha 0.6 to 1.0 | 3 cycles of 600 ms, then static 0.75 | `LinearEasing` | structure before data, no endless shimmer |
| M9 | Pull to refresh | drag and release | indicator arc (Material 3 component), chevron 0 to 180deg | drag-tracking, 300 ms release | `LinearEasing` during drag | uses the existing `PullToRefreshBox`; no custom driver |
| M10 | New message FAB | new rows while scrolled up | scale 0.88 to 1, alpha 0 to 1 | 150 ms | `spring(dampingRatio = 0.85, stiffness = 700)` | draws the eye to the count without moving content |
| M11 | Day separator | first appearance in viewport | none | - | - | separators are structure, not events |
| M12 | Status chip change | sandbox/execution status changes | crossfade text, tint lerp | 120 ms, debounced 300 ms | `LinearEasing` | prevents flicker when the API flaps |

Scroll anchoring: new rows never animate the list position. If the user is at the bottom, the
list is pinned by `requestScrollToItem` (no animation); if not, the FAB count increments and the
position is preserved.

---

## 6. Accessibility and input constraints

- Touch targets: 48x48dp minimum for back, attach, send, FAB, row retry, and expand toggles.
  Chips are static text, so they are exempt but keep 32dp height for legibility.
- Contrast: contract in 2.3, enforced by unit test that reads tokens.
- Dark theme: every token has a dark value; no elevation shadows (invisible on dark), separation
  comes from `assistantCard`, `toolRail`, and hairlines.
- Font scale: no fixed heights on rows, cards, or the input; `maxLines` only on titles and
  snippets; chips can wrap to two lines; the send control is a fixed 48dp circle so the bar does
  not jump; text at 2.0 scale may push the input to 6 lines and the list keeps 48dp of bottom
  padding.
- RTL: all padding uses `start`/`end`; bubble corners are mirrored through the layout
  direction; monospace command text is forced to `TextDirection.Ltr`; chevron and send glyphs
  use `autoMirror`.
- TalkBack: one node per message with `contentDescription` assembled from sender, time, body,
  and status; tool group announces `"N steps, collapsed"` and `stateDescription`; the last
  assistant message uses `liveRegion = Polite` only while the screen is resumed; day separators
  have `heading()`; the new message FAB announces its count.
- Keyboard: send on IME action `Send`; the input bar stays above the IME because the scaffold
  uses `imePadding`.
- Reduce motion: see section 5 gates. With animations off, the working indicator shows a static
  dot plus the text `working`, and the skeleton becomes a static block layout.

---

## 7. Data and state rules

1. Window: the detail renders at most the last 200 rows. `load earlier` grows the window by 200
   using rows already merged in memory, and falls back to the events page cursor when the
   in-memory list is exhausted. The button is only shown when earlier rows exist.
2. Polling stays at 2 s while the screen is started and stops in the background.
3. Optimistic send: the pending row exists only locally. It becomes sent when the repository
   call succeeds and the server echo with the same normalized text arrives; the local row is
   then removed so the message is never duplicated. On failure the row becomes failed and keeps
   the text; retry is explicit.
4. Attachments are chat rows: uploading, uploaded, failed with `try again`. The `UploadSource`
   is kept in memory only; a failed upload after a process death shows `failed` with a hint to
   pick the file again.
5. Agent activity: `Working` only when `execution_status` is active and the newest event is
   younger than 20 s. Otherwise `Waiting` with the text `waiting`. Terminal statuses
   (`finished`, `error`, `stopped`, `cancelled`) also land in `Waiting`, and the raw status is
   shown in the chip so the truth is visible.
6. Copy on long press uses the platform clipboard; no secret is ever copied because only
   rendered body text is offered.

---

## 8. Acceptance criteria (each maps to a test)

| ID | Criterion | Test |
|---|---|---|
| AC-01 | Every text token pair reaches 4.5 in both themes | `ColorContrastTest` |
| AC-02 | outlineStrong reaches 3.0 in both themes | `ColorContrastTest` |
| AC-03 | Avatar pairs reach 4.5 in both themes | `AvatarPaletteTest` |
| AC-04 | Avatar tone is stable for a repository name | `AvatarPaletteTest` |
| AC-05 | Assistant card is 60% surfaceVariant over background and readable | `ColorContrastTest` |
| AC-06 | Consecutive same-sender messages within 5 min share one header | `ChatRowsTest` |
| AC-07 | Same sender more than 5 min apart starts a new header | `ChatRowsTest` |
| AC-08 | Day separator appears when the calendar day changes | `ChatRowsTest` |
| AC-09 | 3+ consecutive tools collapse into one compact line each plus an explicit toggle | `ChatRowsTest` |
| AC-10 | 2 consecutive tools stay as two rails with per-entry toggles | `ChatRowsTest` |
| AC-11 | Expansion state is keyed by a stable group id, not by index | `ChatRowsTest` |
| AC-12 | Tool body is hard-cut at 2000 chars and compact line at 200 chars | `ChatTextTest` |
| AC-13 | Detail renders at most 200 rows on first load | `ConversationDetailWindowTest` |
| AC-14 | `load earlier` grows the window by 200 and hides when exhausted | `ConversationDetailWindowTest` |
| AC-15 | 300 events keep the window at 200 and the newest row visible | `ConversationDetailWindowTest` |
| AC-16 | Optimistic send shows pending immediately, then sent | `ConversationDetailViewModelTest` |
| AC-17 | Failed send stays failed with the text and no automatic retry | `ConversationDetailViewModelTest` |
| AC-18 | Retry sends exactly once more | `ConversationDetailViewModelTest` |
| AC-19 | Attachment adds a row: uploading, then uploaded | `ConversationDetailViewModelTest` |
| AC-20 | Failed attachment keeps the row and exposes retry | `ConversationDetailViewModelTest` |
| AC-21 | Activity is Working only when active and event younger than 20 s | `AgentActivityTest` |
| AC-22 | Terminal status and stale events render `waiting` and stop the pulse | `AgentActivityTest`, `ChatUiStateTest` |
| AC-23 | New rows while scrolled up increment the FAB count; tapping resets it | `ChatUiStateTest` |
| AC-24 | Long press copies message text | `ChatUiStateTest` |
| AC-25 | 20k-character observation renders, cut and expandable | `ChatUiStateTest` (device), `ChatTextTest` (pure) |
| AC-26 | Font scale 1.3 and 2.0 show send, input, and list without clipping | `ChatUiStateTest` |
| AC-27 | RTL mirrors bubbles and keeps command text LTR | `ChatUiStateTest` |
| AC-28 | Light and dark both render the same content with no missing color | `ChatUiStateTest` |
| AC-29 | Empty conversation, 401, and 429 render their states | `ChatUiStateTest`, `ConversationDetailRouteTest` |
| AC-30 | Draft survives a saved-instance-state restore (rotation) | `ChatUiStateTest` |
| AC-31 | Relative time buckets are correct and stable | `RelativeTimeTest` |
| AC-32 | Animations never run when animations are disabled or after 3 cycles | `MotionSpecTest` |
| AC-33 | Existing route test tags keep working | `ConversationDetailRouteTest`, `ConversationListRouteTest` |
| AC-34 | A 5000 character message reaches the wire intact | `OpenHandsApiClientTest`, `ConversationRepositoryTest` |
| AC-35 | A 1000 character instruction is sent intact | `NewConversationViewModelTest` |
| AC-36 | An instruction over 4000 characters is refused, kept, and reported | `NewConversationViewModelTest` |
| AC-37 | A message over 20000 characters is refused and never sent | `ConversationDetailChatTest` |
| AC-38 | A second send while one is in flight is ignored | `ConversationDetailChatTest` |
| AC-39 | The draft survives a failed send and is cleared only after confirmation | `ChatUiStateTest`, `ConversationDetailChatTest` |
| AC-40 | A long draft survives polling recomposition | `ChatUiStateTest` |
| AC-41 | A shorter server echo raises a visible truncation warning | `ConversationDetailChatTest` |

---

## 9. Known deviations from the review

1. Snippet in the list is `owner/name @ branch`, not the last message text. The v1 conversation
   record has no preview field, and fetching the last event per row would add one request per
   row. A preview needs an API field or a batched endpoint; that is a data change, not a UI one.
2. `load earlier` uses the events page cursor. The client sends `limit`, `page_id` and
   `sort_order=TIMESTAMP_DESC`, so the first page is the newest page and each cursor page is
   older. The view model reverses each page into chronological display order and guards
   against non-progress (no new ids means "no earlier events"). A live read-only check against
   conversation `1e1f208d978246e5a41259a5e12b937f` returned the newest event first and the
   view model placed it at the bottom.
3. Assistant messages use a card, so the phrase "tanpa bubble" in the earlier draft is replaced
   by the card shape requested in review.
4. The 300 character cap on the new conversation server error detail is kept, but it now ends
   with a visible ellipsis. It shortens server text for display only; it never touches the
   instruction or a request body.
5. A live test that creates a real conversation and then deletes it is not implemented. The
   documented v1 API has no delete endpoint (`docs/openhands-api-notes.md` lists search, get,
   start, start-tasks, events, send-message, and agent-server file routes only), so the cleanup
   step does not exist. Creating a sandbox per CI run without a cleanup path would spend the
   account's resources and leave state behind. The live smoke test stays read-only and must be
   EXECUTED in CI; the create path is covered by unit and instrumented tests with fakes.
