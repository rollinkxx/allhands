package com.rollinkxx.allhands.ui.conversation

import com.rollinkxx.allhands.data.api.ApiResult
import com.rollinkxx.allhands.data.api.OpenHandsJson
import com.rollinkxx.allhands.data.api.model.ConversationEventPage
import com.rollinkxx.allhands.testing.FakeConversationFilesRepository
import com.rollinkxx.allhands.testing.FakeConversationRepository
import com.rollinkxx.allhands.testing.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class InitialLoadFetchesUntilMessagesTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private fun page(name: String): ConversationEventPage {
        val stream = javaClass.getResourceAsStream("/fixtures/$name") ?: error("missing $name")
        return stream.use {
            OpenHandsJson.decodeFromString(ConversationEventPage.serializer(), it.readBytes().decodeToString())
        }
    }

    @Test
    fun `initial load keeps fetching until three messages are loaded`() = runTest(mainDispatcherRule.dispatcher) {
        val pages = listOf(
            "events_page1.json",
            "events_page2.json",
            "events_page3.json",
            "events_page4.json",
            "events_page5.json",
        )
        var call = 0
        val repository = FakeConversationRepository().apply {
            eventsHandler = { _, _ -> ApiResult.Success(page(pages[call++])) }
        }
        val viewModel = ConversationDetailViewModel(
            conversationId = "conv_1",
            repository = repository,
            filesRepository = FakeConversationFilesRepository(),
            pollIntervalMillis = 60_000,
        )

        viewModel.startPolling()
        runCurrent()

        assertEquals(5, repository.eventCalls.size)
        val messages = viewModel.uiState.value.entries.filter {
            it.kind == ChatEntryKind.USER || it.kind == ChatEntryKind.ASSISTANT
        }
        assertTrue("expected at least three messages", messages.size >= 3)
        assertTrue(messages.all { !it.body.isNullOrBlank() })

        viewModel.stopPolling()
    }
}
