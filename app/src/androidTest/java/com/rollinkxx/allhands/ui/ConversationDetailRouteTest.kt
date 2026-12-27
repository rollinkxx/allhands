package com.rollinkxx.allhands.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onFirst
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
import com.rollinkxx.allhands.ui.conversation.AttachmentInfo
import com.rollinkxx.allhands.ui.conversation.ChatEntry
import com.rollinkxx.allhands.ui.conversation.ChatEntryKind
import com.rollinkxx.allhands.ui.conversation.ChatRows
import com.rollinkxx.allhands.ui.conversation.ChatSender
import com.rollinkxx.allhands.ui.conversation.ConversationDetailRoute
import com.rollinkxx.allhands.ui.conversation.ConversationDetailScreen
import com.rollinkxx.allhands.ui.conversation.ConversationDetailTestTags
import com.rollinkxx.allhands.ui.conversation.ConversationDetailUiState
import com.rollinkxx.allhands.ui.conversation.EntryState
import com.rollinkxx.allhands.ui.conversation.ServerTruncation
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
        composeRule.onNodeWithTag(
            ConversationDetailTestTags.activityToggle(ChatRows.activityId("step-e3")),
        ).performClick()
        composeRule.onNodeWithTag(
            ConversationDetailTestTags.activityStepToggle("step-e3"),
        ).performClick()
        composeRule.onNodeWithTag(
            ConversationDetailTestTags.activityStepAction("step-e3"),
            useUnmergedTree = true,
        ).assertIsDisplayed()
        composeRule.onNodeWithTag(
            ConversationDetailTestTags.activityToggle(ChatRows.activityId("step-orphan-e4")),
        ).performClick()
        composeRule.onNodeWithTag(
            ConversationDetailTestTags.activityStepToggle("step-orphan-e4"),
        ).performClick()
        composeRule.onNodeWithTag(
            ConversationDetailTestTags.activityStepObservation("step-orphan-e4"),
            useUnmergedTree = true,
        ).assertIsDisplayed()
        composeRule.onNodeWithText("FutureUnknownEvent").assertIsDisplayed()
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

    @Test
    fun composerSendsExactlyTheTypedText() {
        val repository = eventsRepository()
        val text = "x".repeat(5_000)

        show(repository)
        composeRule.waitForTag(ConversationDetailTestTags.Input)

        composeRule.onNodeWithTag(ConversationDetailTestTags.Input).performTextInput(text)
        composeRule.onNodeWithTag(ConversationDetailTestTags.Send).performClick()

        composeRule.waitUntil(5_000) { repository.sendCalls.isNotEmpty() }
        assertEquals(text, repository.sendCalls.single().second)
        assertEquals(text.length, repository.sendCalls.single().second.length)
    }

    @Test
    fun attachmentRowShowsSentToAgent() {
        val entry = ChatEntry(
            id = "upload-1",
            kind = ChatEntryKind.ATTACHMENT,
            label = "Attachment",
            body = null,
            timestamp = "2026-12-26T10:00:00Z",
            sender = ChatSender.USER,
            state = EntryState.SENT,
            attachment = AttachmentInfo("report.txt", 5, "uploads/report.txt"),
        )
        composeRule.setContent {
            AllHandsTheme {
                ConversationDetailScreen(
                    state = ConversationDetailUiState(
                        conversationId = "conv_1",
                        isLoading = false,
                        entries = listOf(entry),
                        rows = ChatRows.build(listOf(entry)),
                        totalEntries = 1,
                    ),
                    onSend = {},
                    onRetry = {},
                    onBack = {},
                    onAttachFile = {},
                )
            }
        }

        composeRule.onNodeWithText("Sent to agent").assertIsDisplayed()
        composeRule.onNodeWithTag(ConversationDetailTestTags.attachmentSize("upload-1"))
            .assertTextEquals("5 B")
        composeRule.onNodeWithTag(ConversationDetailTestTags.attachmentPath("upload-1"))
            .assertTextEquals("uploads/report.txt")
        composeRule.onNodeWithTag(ConversationDetailTestTags.attachmentIcon("upload-1"))
            .assertIsDisplayed()
        composeRule.onNodeWithTag(ConversationDetailTestTags.status("upload-1"))
            .assertIsDisplayed()
    }

    @Test
    fun attachmentRowShowsUnverifiedAndKeepsRetry() {
        val entry = ChatEntry(
            id = "upload-2",
            kind = ChatEntryKind.ATTACHMENT,
            label = "Attachment",
            body = null,
            timestamp = "2026-12-26T10:00:00Z",
            sender = ChatSender.USER,
            state = EntryState.UPLOADED_UNVERIFIED,
            attachment = AttachmentInfo("report.txt", 2_048, "uploads/report.txt"),
        )
        composeRule.setContent {
            AllHandsTheme {
                ConversationDetailScreen(
                    state = ConversationDetailUiState(
                        conversationId = "conv_1",
                        isLoading = false,
                        entries = listOf(entry),
                        rows = ChatRows.build(listOf(entry)),
                        totalEntries = 1,
                    ),
                    onSend = {},
                    onRetry = {},
                    onBack = {},
                    onAttachFile = {},
                )
            }
        }

        composeRule.onNodeWithText("Uploaded to workspace, not verified").assertIsDisplayed()
        composeRule.onNodeWithTag(ConversationDetailTestTags.retryUpload("upload-2"))
            .assertIsDisplayed()
    }

    @Test
    fun restoredAttachmentAsksToPickAgainAndHidesRetry() {
        val entry = ChatEntry(
            id = "upload-3",
            kind = ChatEntryKind.ATTACHMENT,
            label = "Attachment",
            body = null,
            timestamp = "2026-12-26T10:00:00Z",
            sender = ChatSender.USER,
            state = EntryState.CANCELLED,
            attachment = AttachmentInfo(
                fileName = "report.txt",
                sizeBytes = 5,
                relativePath = "uploads/report.txt",
                sourceAvailable = false,
            ),
            failureMessage = "Pick the file again after the app restarts",
        )
        composeRule.setContent {
            AllHandsTheme {
                ConversationDetailScreen(
                    state = ConversationDetailUiState(
                        conversationId = "conv_1",
                        isLoading = false,
                        entries = listOf(entry),
                        rows = ChatRows.build(listOf(entry)),
                        totalEntries = 1,
                    ),
                    onSend = {},
                    onRetry = {},
                    onBack = {},
                    onAttachFile = {},
                )
            }
        }

        composeRule.onNodeWithText("Pick the file again after the app restarts").assertIsDisplayed()
        composeRule.onNodeWithTag(ConversationDetailTestTags.retryUpload("upload-3"))
            .assertDoesNotExist()
    }

    @Test
    fun uploadBarShowsPhaseProgressAndCancel() {
        var cancelled = 0
        composeRule.setContent {
            AllHandsTheme {
                ConversationDetailScreen(
                    state = ConversationDetailUiState(
                        conversationId = "conv_1",
                        isLoading = false,
                        isUploading = true,
                        uploadPhase = com.rollinkxx.allhands.data.upload.UploadPhase.UPLOADING,
                        uploadBytesSent = 50,
                        uploadTotalBytes = 100,
                        uploadEntryId = "upload-4",
                    ),
                    onSend = {},
                    onRetry = {},
                    onBack = {},
                    onAttachFile = {},
                    onCancelUpload = { cancelled++ },
                )
            }
        }

        composeRule.onNodeWithTag(ConversationDetailTestTags.UploadProgress)
            .assertTextContains("Uploading… 50%")
        composeRule.onNodeWithTag(ConversationDetailTestTags.UploadCancel).performClick()
        composeRule.waitUntil(5_000) { cancelled == 1 }
    }

    @Test
    fun truncatedBubbleKeepsFullTextAndShowsWarning() {
        val full = "a".repeat(5_000)
        val entry = ChatEntry(
            id = "server-1",
            kind = ChatEntryKind.USER,
            label = "You",
            body = full,
            timestamp = "2026-12-26T10:00:00Z",
            sender = ChatSender.USER,
            truncation = ServerTruncation(storedChars = 496, fullChars = 5_000),
        )
        composeRule.setContent {
            AllHandsTheme(animationsEnabled = false) {
                ConversationDetailScreen(
                    state = ConversationDetailUiState(
                        conversationId = "conv_1",
                        isLoading = false,
                        entries = listOf(entry),
                        rows = ChatRows.build(listOf(entry)),
                        totalEntries = 1,
                    ),
                    onSend = {},
                    onRetry = {},
                    onBack = {},
                    onAttachFile = {},
                )
            }
        }

        composeRule.onNodeWithTag(ConversationDetailTestTags.entryBody("server-1"), useUnmergedTree = true)
            .assertTextEquals(full)
        composeRule.onNodeWithTag(ConversationDetailTestTags.truncation("server-1"), useUnmergedTree = true)
            .assertIsDisplayed()
        composeRule.onNodeWithTag(ConversationDetailTestTags.copyFullText("server-1"), useUnmergedTree = true)
            .assertIsDisplayed()
    }
}
