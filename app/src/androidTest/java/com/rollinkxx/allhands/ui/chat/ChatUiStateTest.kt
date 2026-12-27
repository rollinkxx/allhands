package com.rollinkxx.allhands.ui.chat

import android.content.ClipboardManager
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.rollinkxx.allhands.data.api.ApiError
import com.rollinkxx.allhands.data.api.ApiResult
import com.rollinkxx.allhands.data.api.model.ConversationEventPage
import com.rollinkxx.allhands.testing.FakeConversationFilesRepository
import com.rollinkxx.allhands.testing.FakeConversationRepository
import com.rollinkxx.allhands.testing.actionEvent
import com.rollinkxx.allhands.testing.observationEvent
import com.rollinkxx.allhands.testing.userMessage
import com.rollinkxx.allhands.ui.conversation.ChatEntry
import com.rollinkxx.allhands.ui.conversation.ChatEntryKind
import com.rollinkxx.allhands.ui.conversation.ChatRows
import com.rollinkxx.allhands.ui.conversation.ChatSender
import com.rollinkxx.allhands.ui.conversation.ConversationDetailRoute
import com.rollinkxx.allhands.ui.conversation.ConversationDetailScreen
import com.rollinkxx.allhands.ui.conversation.ConversationDetailTestTags
import com.rollinkxx.allhands.ui.conversation.ConversationDetailUiState
import com.rollinkxx.allhands.ui.conversation.ConversationDetailViewModel
import com.rollinkxx.allhands.ui.conversation.EntryState
import com.rollinkxx.allhands.ui.theme.AllHandsTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Device tests for the chat surface. Every assertion is about a final state, never a frame: a row
 * exists, a count changed, a status text is shown.
 */
@RunWith(AndroidJUnit4::class)
class ChatUiStateTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun waitForTag(tag: String) {
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun waitForBottomSentinel() {
        composeRule.waitUntil(10_000) {
            runCatching {
                composeRule.onNodeWithTag(ConversationDetailTestTags.BottomSentinel)
                    .assertIsDisplayed()
                true
            }.getOrDefault(false)
        }
    }

    private fun showScreen(
        state: ConversationDetailUiState,
        darkTheme: Boolean = false,
        fontScale: Float = 1f,
        rtl: Boolean = false,
        onNewMessagesSeen: () -> Unit = {},
    ) {
        composeRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density.density, fontScale),
                LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
            ) {
                AllHandsTheme(darkTheme = darkTheme, animationsEnabled = false) {
                    ConversationDetailScreen(
                        state = state,
                        onSend = {},
                        onRetry = {},
                        onBack = {},
                        onAttachFile = {},
                        onNewMessagesSeen = onNewMessagesSeen,
                    )
                }
            }
        }
    }

    private fun stateWith(vararg entries: ChatEntry) = ConversationDetailUiState(
        conversationId = "conv_1",
        title = "Build the Android app",
        sandboxStatus = "RUNNING",
        executionStatus = "running",
        isLoading = false,
        entries = entries.toList(),
        rows = ChatRows.build(entries.toList()),
        totalEntries = entries.size,
    )

    private fun manyUserEntries(count: Int = 60): Array<ChatEntry> =
        Array(count) { index -> userEntry("s$index", "message $index") }

    private fun showDynamicScreen(
        state: MutableState<ConversationDetailUiState>,
        onNewMessagesSeen: () -> Unit = {},
    ) {
        composeRule.setContent {
            AllHandsTheme(animationsEnabled = false) {
                ConversationDetailScreen(
                    state = state.value,
                    onSend = {},
                    onRetry = {},
                    onBack = {},
                    onAttachFile = {},
                    onNewMessagesSeen = onNewMessagesSeen,
                )
            }
        }
    }

    private fun userEntry(id: String, text: String, state: EntryState = EntryState.SENT) = ChatEntry(
        id = id,
        kind = ChatEntryKind.USER,
        label = "You",
        body = text,
        timestamp = "2026-12-26T10:00:00Z",
        sender = ChatSender.USER,
        state = state,
    )

    private fun assistantEntry(id: String, text: String) = ChatEntry(
        id = id,
        kind = ChatEntryKind.ASSISTANT,
        label = "Assistant",
        body = text,
        timestamp = "2026-12-26T10:00:05Z",
        sender = ChatSender.AGENT,
    )

    private fun plainEntry(id: String, kind: ChatEntryKind, body: String) = ChatEntry(
        id = id,
        kind = kind,
        label = "terminal",
        body = body,
        timestamp = "2026-12-26T10:00:10Z",
    )

    @Test
    fun darkThemeRendersAssistantCardAndUserBubble() {
        showScreen(
            stateWith(userEntry("u1", "Build the list screen"), assistantEntry("a1", "On it.")),
            darkTheme = true,
        )
        waitForTag(ConversationDetailTestTags.entry("u1"))
        composeRule.onNodeWithTag(ConversationDetailTestTags.entry("u1")).assertIsDisplayed()
        composeRule.onNodeWithTag(ConversationDetailTestTags.entry("a1")).assertIsDisplayed()
    }

    @Test
    fun lightThemeShowsTheSameContent() {
        showScreen(stateWith(userEntry("u1", "hello light")), darkTheme = false)
        waitForTag(ConversationDetailTestTags.entry("u1"))
        composeRule.onNodeWithText("hello light").assertIsDisplayed()
    }

    @Test
    fun fontScaleTwoKeepsInputAndSendVisible() {
        showScreen(stateWith(userEntry("u1", "scaled text")), fontScale = 2f)
        waitForTag(ConversationDetailTestTags.Send)
        composeRule.onNodeWithTag(ConversationDetailTestTags.Send).assertIsDisplayed()
        composeRule.onNodeWithTag(ConversationDetailTestTags.Input).assertIsDisplayed()
        composeRule.onNodeWithTag(ConversationDetailTestTags.entry("u1")).assertIsDisplayed()
    }

    @Test
    fun fontScaleOnePointThreeKeepsListAndComposerUsable() {
        showScreen(stateWith(userEntry("u1", "scaled text")), fontScale = 1.3f)
        waitForTag(ConversationDetailTestTags.EventList)
        composeRule.onNodeWithTag(ConversationDetailTestTags.EventList).assertIsDisplayed()
        composeRule.onNodeWithTag(ConversationDetailTestTags.Attach).assertIsDisplayed()
    }

    @Test
    fun rightToLeftStillRendersMessagesAndComposer() {
        showScreen(stateWith(userEntry("u1", "rtl message")), rtl = true)
        waitForTag(ConversationDetailTestTags.entry("u1"))
        composeRule.onNodeWithTag(ConversationDetailTestTags.entry("u1")).assertIsDisplayed()
        composeRule.onNodeWithTag(ConversationDetailTestTags.Send).assertIsDisplayed()
    }

    @Test
    fun emptyConversationShowsItsOwnState() {
        showScreen(
            ConversationDetailUiState(
                conversationId = "conv_1",
                isLoading = false,
                rows = emptyList(),
                entries = emptyList(),
            ),
        )
        waitForTag(ConversationDetailTestTags.Empty)
        composeRule.onNodeWithTag(ConversationDetailTestTags.Empty).assertIsDisplayed()
    }

    @Test
    fun unauthorizedShowsErrorAndSessionCallback() {
        var expired = false
        val repository = FakeConversationRepository().apply {
            eventsResult = ApiResult.Failure(ApiError.Unauthorized)
        }
        composeRule.setContent {
            AllHandsTheme(animationsEnabled = false) {
                ConversationDetailRoute(
                    conversationId = "conv_1",
                    repository = repository,
                    filesRepository = FakeConversationFilesRepository(),
                    onBack = {},
                    onSessionExpired = { expired = true },
                    pollIntervalMillis = 60_000,
                )
            }
        }
        waitForTag(ConversationDetailTestTags.Error)
        composeRule.onNodeWithTag(ConversationDetailTestTags.Error).assertIsDisplayed()
        composeRule.waitUntil(5_000) { expired }
        assertTrue(expired)
    }

    @Test
    fun rateLimitShowsTheRetryAfterMessage() {
        val repository = FakeConversationRepository().apply {
            eventsResult = ApiResult.Failure(ApiError.RateLimited(retryAfterSeconds = 7))
        }
        composeRule.setContent {
            AllHandsTheme(animationsEnabled = false) {
                ConversationDetailRoute(
                    conversationId = "conv_1",
                    repository = repository,
                    filesRepository = FakeConversationFilesRepository(),
                    onBack = {},
                    onSessionExpired = {},
                    pollIntervalMillis = 60_000,
                )
            }
        }
        waitForTag(ConversationDetailTestTags.Error)
        composeRule.onNodeWithText("Too many requests. Try again in 7s.").assertIsDisplayed()
    }

    @Test
    fun twentyThousandCharacterObservationIsCut() {
        val entries = arrayOf(plainEntry("t1", ChatEntryKind.OBSERVATION, "x".repeat(20_000)))
        showScreen(
            stateWith(*entries).copy(
                expandedActivityIds = setOf("activity-t1"),
                expandedStepIds = setOf("t1"),
                rows = ChatRows.build(
                    entries.toList(),
                    expandedActivityIds = setOf("activity-t1"),
                    expandedStepIds = setOf("t1"),
                ),
            ),
        )
        waitForTag(ConversationDetailTestTags.activityBubble("activity-t1"))
        val node = composeRule.onNodeWithTag(
            ConversationDetailTestTags.activityStepObservation("t1"),
            useUnmergedTree = true,
        )
        node.assertExists()
        val text = node.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Text)
            ?.joinToString("") { it.text }
            .orEmpty()
        assertTrue("expected a cut body, got ${text.length} chars", text.length in 1..8_001)
    }

    @Test
    fun threeHundredEventsShowTheNewestWindowAndLoadEarlierRevealsOlder() {
        val repository = FakeConversationRepository().apply {
            // Newest page first, matching the live events/search contract.
            eventsResult = ApiResult.Success(
                ConversationEventPage(
                    items = (1..300)
                        .map { index -> userMessage("u$index", "message $index") }
                        .asReversed(),
                ),
            )
        }
        composeRule.setContent {
            AllHandsTheme(animationsEnabled = false) {
                ConversationDetailRoute(
                    conversationId = "conv_1",
                    repository = repository,
                    filesRepository = FakeConversationFilesRepository(),
                    onBack = {},
                    onSessionExpired = {},
                    pollIntervalMillis = 60_000,
                )
            }
        }
        waitForTag(ConversationDetailTestTags.EventList)
        composeRule.onNodeWithTag(ConversationDetailTestTags.EventList)
            .performScrollToNode(hasTestTag(ConversationDetailTestTags.entry("u300")))
        composeRule.onNodeWithTag(ConversationDetailTestTags.entry("u300")).assertIsDisplayed()
        composeRule.onNodeWithTag(ConversationDetailTestTags.EventList)
            .performScrollToNode(hasTestTag(ConversationDetailTestTags.LoadEarlier))
        composeRule.onNodeWithTag(ConversationDetailTestTags.LoadEarlier).assertIsDisplayed()
        composeRule.onNodeWithTag(ConversationDetailTestTags.LoadEarlier).performClick()
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodesWithTag(ConversationDetailTestTags.LoadEarlier)
                .fetchSemanticsNodes().isEmpty()
        }
        composeRule.onNodeWithTag(ConversationDetailTestTags.EventList)
            .performScrollToNode(hasTestTag(ConversationDetailTestTags.entry("u1")))
        composeRule.onNodeWithTag(ConversationDetailTestTags.entry("u1")).assertIsDisplayed()
    }

    @Test
    fun scrollToBottomFabShowsBadgeAndTapReturnsToLastItem() {
        val state = mutableStateOf(stateWith(*manyUserEntries()).copy(newMessageCount = 3))
        showDynamicScreen(state) {
            state.value = state.value.copy(newMessageCount = 0)
        }
        waitForBottomSentinel()

        composeRule.onNodeWithTag(ConversationDetailTestTags.EventList)
            .performScrollToNode(hasTestTag(ConversationDetailTestTags.entry("s0")))
        waitForTag(ConversationDetailTestTags.NewMessages)
        composeRule.onNodeWithTag(ConversationDetailTestTags.NewMessagesCount, useUnmergedTree = true)
            .assertTextEquals("3 new")

        composeRule.onNodeWithTag(ConversationDetailTestTags.NewMessages).performClick()
        waitForBottomSentinel()
        composeRule.onNodeWithTag(ConversationDetailTestTags.entry("s59")).assertIsDisplayed()
        composeRule.onNodeWithTag(ConversationDetailTestTags.NewMessagesCount, useUnmergedTree = true)
            .assertDoesNotExist()
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodesWithTag(ConversationDetailTestTags.NewMessages)
                .fetchSemanticsNodes().isEmpty()
        }
    }

    @Test
    fun scrollToBottomButtonIsHiddenAtBottom() {
        showScreen(stateWith(*manyUserEntries()))
        waitForBottomSentinel()

        composeRule.onNodeWithTag(ConversationDetailTestTags.entry("s59")).assertIsDisplayed()
        composeRule.onNodeWithTag(ConversationDetailTestTags.NewMessages).assertDoesNotExist()
    }

    @Test
    fun scrollToBottomButtonShowsWhenScrolledUpWithoutNewMessages() {
        showScreen(stateWith(*manyUserEntries()))
        waitForBottomSentinel()

        composeRule.onNodeWithTag(ConversationDetailTestTags.EventList)
            .performScrollToNode(hasTestTag(ConversationDetailTestTags.entry("s0")))
        waitForTag(ConversationDetailTestTags.NewMessages)

        composeRule.onNodeWithTag(ConversationDetailTestTags.NewMessages).assertIsDisplayed()
        composeRule.onNodeWithTag(ConversationDetailTestTags.NewMessages)
            .assertContentDescriptionEquals("Scroll to bottom")
        composeRule.onNodeWithTag(ConversationDetailTestTags.NewMessagesCount, useUnmergedTree = true)
            .assertDoesNotExist()
    }

    @Test
    fun scrolledUpNewMessagesShowTheBadgeCount() {
        val state = mutableStateOf(stateWith(*manyUserEntries()))
        showDynamicScreen(state)
        waitForBottomSentinel()

        composeRule.onNodeWithTag(ConversationDetailTestTags.EventList)
            .performScrollToNode(hasTestTag(ConversationDetailTestTags.entry("s0")))
        waitForTag(ConversationDetailTestTags.NewMessages)
        composeRule.runOnIdle { state.value = state.value.copy(newMessageCount = 3) }

        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithTag(
                ConversationDetailTestTags.NewMessagesCount,
                useUnmergedTree = true,
            ).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag(ConversationDetailTestTags.NewMessagesCount, useUnmergedTree = true)
            .assertTextEquals("3 new")
        composeRule.onNodeWithTag(ConversationDetailTestTags.NewMessages)
            .assertContentDescriptionEquals("Scroll to bottom, 3 new messages")
    }

    @Test
    fun firstLoadStartsAtTheBottom() {
        showScreen(stateWith(*manyUserEntries()))
        waitForBottomSentinel()

        composeRule.onNodeWithTag(ConversationDetailTestTags.entry("s59")).assertIsDisplayed()
        composeRule.onNodeWithTag(ConversationDetailTestTags.NewMessages).assertDoesNotExist()
    }

    @Test
    fun longPressCopiesTheMessageText() {
        showScreen(stateWith(userEntry("u1", "copy this text")))
        waitForTag(ConversationDetailTestTags.entry("u1"))
        composeRule.onNodeWithTag(ConversationDetailTestTags.entry("u1"))
            .performTouchInput { longClick() }
        composeRule.waitUntil(5_000) { clipboardText() == "copy this text" }
        assertEquals("copy this text", clipboardText())
    }

    /** Clipboard services need a Looper, so read them from the main thread. */
    private fun clipboardText(): String? {
        var value: String? = null
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            value = clipboard.primaryClip?.getItemAt(0)?.text?.toString()
        }
        return value
    }

    @Test
    fun pendingAndFailedRowsHaveVisibleStatus() {
        showScreen(
            stateWith(
                userEntry("u1", "still sending", EntryState.PENDING),
                userEntry("u2", "failed text", EntryState.FAILED).copy(failureMessage = "Network error."),
            ),
        )
        waitForTag(ConversationDetailTestTags.entry("u1"))
        composeRule.onNodeWithText("Sending…", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Network error.", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag(ConversationDetailTestTags.retrySend("u2")).assertIsDisplayed()
    }

    @Test
    fun draftSurvivesASavedInstanceStateRestore() {
        val restorationTester = StateRestorationTester(composeRule)
        restorationTester.setContent {
            AllHandsTheme(animationsEnabled = false) {
                Box(Modifier.testTag("host")) {
                    ConversationDetailScreen(
                        state = stateWith(userEntry("u1", "hello")),
                        onSend = {},
                        onRetry = {},
                        onBack = {},
                        onAttachFile = {},
                    )
                }
            }
        }
        composeRule.onNodeWithTag(ConversationDetailTestTags.Input).performTextInput("half typed")
        composeRule.onNodeWithText("half typed").assertIsDisplayed()

        restorationTester.emulateSavedInstanceStateRestore()

        waitForTag(ConversationDetailTestTags.Input)
        composeRule.onNodeWithText("half typed").assertIsDisplayed()
    }

    @Test
    fun toolGroupShowsCompactLinesAndAnExplicitToggle() {
        showScreen(
            stateWith(
                plainEntry("t1", ChatEntryKind.ACTION, "echo one"),
                plainEntry("t2", ChatEntryKind.OBSERVATION, "one"),
                plainEntry("t3", ChatEntryKind.ACTION, "echo three"),
            ),
        )
        waitForTag(ConversationDetailTestTags.activityBubble("activity-t1"))
        composeRule.onNodeWithTag(
            ConversationDetailTestTags.activityCount("activity-t1"),
            useUnmergedTree = true,
        ).assertTextEquals("3 langkah")
        composeRule.onNodeWithTag(ConversationDetailTestTags.activityBubble("activity-t1")).assertIsDisplayed()
    }

    @Test
    fun actionAndObservationEventsFromTheRepositoryRenderAsRails() {
        val repository = FakeConversationRepository().apply {
            eventsResult = ApiResult.Success(
                ConversationEventPage(
                    items = listOf(
                        userMessage("e1", "run the tests"),
                        actionEvent("e2", "./gradlew test"),
                        observationEvent("e3", "BUILD SUCCESSFUL"),
                    ),
                ),
            )
        }
        composeRule.setContent {
            AllHandsTheme(animationsEnabled = false) {
                ConversationDetailRoute(
                    conversationId = "conv_1",
                    repository = repository,
                    filesRepository = FakeConversationFilesRepository(),
                    onBack = {},
                    onSessionExpired = {},
                    pollIntervalMillis = 60_000,
                )
            }
        }
        val activityId = ChatRows.activityId("step-e2")
        waitForTag(ConversationDetailTestTags.activityBubble(activityId))
        composeRule.onNodeWithTag(ConversationDetailTestTags.activityToggle(activityId)).performClick()
        composeRule.onNodeWithTag(ConversationDetailTestTags.activityStepToggle("step-e2")).performClick()
        composeRule.onNodeWithTag(
            ConversationDetailTestTags.activityStepAction("step-e2"),
            useUnmergedTree = true,
        ).assertExists()
        composeRule.onNodeWithTag(ConversationDetailTestTags.activityStepToggle("step-orphan-e3")).performClick()
        composeRule.onNodeWithTag(
            ConversationDetailTestTags.activityStepObservation("step-orphan-e3"),
            useUnmergedTree = true,
        ).assertExists()
    }

    @Test
    fun longDraftSurvivesPollingRecomposition() {
        var poll = 0
        val repository = FakeConversationRepository().apply {
            eventsHandler = { _, _ ->
                poll++
                ApiResult.Success(
                    ConversationEventPage(
                        items = (1..minOf(poll, 2)).map { index ->
                            userMessage("e$index", "polled message $index")
                        }.asReversed(),
                    ),
                )
            }
        }
        composeRule.setContent {
            AllHandsTheme(animationsEnabled = false) {
                ConversationDetailRoute(
                    conversationId = "conv_1",
                    repository = repository,
                    filesRepository = FakeConversationFilesRepository(),
                    onBack = {},
                    onSessionExpired = {},
                    pollIntervalMillis = 300,
                )
            }
        }
        waitForTag(ConversationDetailTestTags.Input)
        val longText = "x".repeat(16_000)
        composeRule.onNodeWithTag(ConversationDetailTestTags.Input).performTextInput(longText)
        composeRule.onNodeWithTag(ConversationDetailTestTags.Input).assertTextContains(longText)

        // A poll that adds a row must not touch the composer.
        composeRule.waitUntil(10_000) { poll >= 2 }
        composeRule.onNodeWithTag(ConversationDetailTestTags.EventList)
            .performScrollToNode(hasTestTag(ConversationDetailTestTags.entry("e2")))
        composeRule.onNodeWithTag(ConversationDetailTestTags.entry("e2")).assertExists()
        composeRule.onNodeWithTag(ConversationDetailTestTags.Input).assertTextContains(longText)
        composeRule.onNodeWithTag(ConversationDetailTestTags.DraftCounter, useUnmergedTree = true)
            .assertTextEquals("${longText.length} / ${ConversationDetailViewModel.MAX_MESSAGE_LENGTH}")
    }

    @Test
    fun draftIsKeptWhenTheSendFails() {
        val repository = FakeConversationRepository().apply {
            sendResult = ApiResult.Failure(ApiError.Server(503))
        }
        composeRule.setContent {
            AllHandsTheme(animationsEnabled = false) {
                ConversationDetailRoute(
                    conversationId = "conv_1",
                    repository = repository,
                    filesRepository = FakeConversationFilesRepository(),
                    onBack = {},
                    onSessionExpired = {},
                    pollIntervalMillis = 60_000,
                )
            }
        }
        waitForTag(ConversationDetailTestTags.Input)
        composeRule.onNodeWithTag(ConversationDetailTestTags.Input).performTextInput("keep this text")
        composeRule.onNodeWithTag(ConversationDetailTestTags.Send).performClick()

        waitForTag(ConversationDetailTestTags.SendError)
        composeRule.onNodeWithTag(ConversationDetailTestTags.Input).assertTextContains("keep this text")
        composeRule.onNodeWithText("Try again").assertIsDisplayed()
        assertEquals(1, repository.sendCalls.size)
    }

    @Test
    fun draftIsClearedOnlyAfterTheServerConfirms() {
        val repository = FakeConversationRepository()
        composeRule.setContent {
            AllHandsTheme(animationsEnabled = false) {
                ConversationDetailRoute(
                    conversationId = "conv_1",
                    repository = repository,
                    filesRepository = FakeConversationFilesRepository(),
                    onBack = {},
                    onSessionExpired = {},
                    pollIntervalMillis = 60_000,
                )
            }
        }
        waitForTag(ConversationDetailTestTags.Input)
        composeRule.onNodeWithTag(ConversationDetailTestTags.Input).performTextInput("send me")
        composeRule.onNodeWithTag(ConversationDetailTestTags.Send).performClick()

        composeRule.waitUntil(10_000) {
            val node = composeRule.onNodeWithTag(ConversationDetailTestTags.Input)
                .fetchSemanticsNode()
            val text = node.config.getOrNull(SemanticsProperties.EditableText)?.text.orEmpty()
            text.isEmpty()
        }
        assertEquals(1, repository.sendCalls.size)
    }
}
