package com.rollinkxx.allhands.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.rollinkxx.allhands.data.api.ApiResult
import com.rollinkxx.allhands.data.api.model.ConversationEvent
import com.rollinkxx.allhands.data.api.model.ConversationEventPage
import com.rollinkxx.allhands.data.api.model.LlmMessage
import com.rollinkxx.allhands.data.api.model.MessageContentPart
import com.rollinkxx.allhands.testing.FakeConversationFilesRepository
import com.rollinkxx.allhands.testing.FakeConversationRepository
import com.rollinkxx.allhands.testing.actionEvent
import com.rollinkxx.allhands.testing.assistantMessage
import com.rollinkxx.allhands.testing.observationEvent
import com.rollinkxx.allhands.testing.unknownEvent
import com.rollinkxx.allhands.testing.userMessage
import com.rollinkxx.allhands.ui.conversation.ConversationDetailRoute
import com.rollinkxx.allhands.ui.conversation.ConversationDetailTestTags
import com.rollinkxx.allhands.ui.theme.AllHandsTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ConversationDetailRouteTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun ComposeTestRule.waitForTag(tag: String) {
        waitUntil(5_000) { onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun eventsRepository(): FakeConversationRepository = FakeConversationRepository().apply {
        eventsResult = ApiResult.Success(
            ConversationEventPage(
                items = listOf(
                    userMessage("e1", "Build the list screen"),
                    assistantMessage("e2", "On it."),
                    actionEvent("e3", "ls -la"),
                    observationEvent("e4", "README.md"),
                    unknownEvent("e5"),
                ),
            ),
        )
    }

    /** Newest first, matching the live events/search contract. */
    private fun newestEvents(count: Int): List<ConversationEvent> =
        (count downTo 1).map { index ->
            ConversationEvent(
                id = "n$index",
                kind = "MessageEvent",
                source = "user",
                timestamp = java.time.Instant.parse("2026-12-26T10:00:00Z")
                    .plusSeconds(index.toLong())
                    .toString(),
                llmMessage = LlmMessage(
                    role = "user",
                    content = listOf(MessageContentPart("text", "message $index")),
                ),
            )
        }

    private fun show(repository: FakeConversationRepository) {
        composeRule.setContent {
            AllHandsTheme {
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
    }

    @Test
    fun rendersUserAssistantActionObservationAndUnknownKinds() {
        show(eventsRepository())
        composeRule.waitForTag(ConversationDetailTestTags.entry("e1"))

        composeRule.onNodeWithText("Build the list screen").assertIsDisplayed()
        composeRule.onNodeWithText("On it.").assertIsDisplayed()
        composeRule.onNodeWithText("ls -la").assertIsDisplayed()
        composeRule.onNodeWithText("README.md").assertIsDisplayed()
        composeRule.onNodeWithText("ConversationStateUpdateEvent").assertIsDisplayed()
        composeRule.onNodeWithText("never-rendered").assertDoesNotExist()
    }

    @Test
    fun rendersTheNewestMessageOnFirstLoad() {
        val repository = FakeConversationRepository().apply {
            eventsResult = ApiResult.Success(ConversationEventPage(items = newestEvents(300)))
        }

        show(repository)
        composeRule.waitForTag(ConversationDetailTestTags.entry("n300"))

        composeRule.onNodeWithText("message 300").assertIsDisplayed()
        composeRule.onNodeWithText("message 1").assertDoesNotExist()
    }

    @Test
    fun sendingAFollowUpCallsTheRepositoryOnce() {
        val repository = eventsRepository()

        show(repository)
        composeRule.waitForTag(ConversationDetailTestTags.Input)

        composeRule.onNodeWithTag(ConversationDetailTestTags.Input).performTextInput("follow up please")
        composeRule.onNodeWithTag(ConversationDetailTestTags.Send).performClick()

        composeRule.waitUntil(5_000) { repository.sendCalls.isNotEmpty() }
        assertEquals("conv_1" to "follow up please", repository.sendCalls.single())
    }
}
