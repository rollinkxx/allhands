package com.rollinkxx.allhands.ui.conversation

import com.rollinkxx.allhands.data.api.ApiResult
import com.rollinkxx.allhands.data.api.model.ConversationEventPage
import com.rollinkxx.allhands.testing.FakeConversationFilesRepository
import com.rollinkxx.allhands.testing.FakeConversationRepository
import com.rollinkxx.allhands.testing.MainDispatcherRule
import com.rollinkxx.allhands.testing.observationEvent
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class InitialLoadStopsAtPageCapTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `conversation without messages stops after five pages`() = runTest(mainDispatcherRule.dispatcher) {
        var call = 0
        val repository = FakeConversationRepository().apply {
            eventsHandler = { _, _ ->
                call++
                ApiResult.Success(
                    ConversationEventPage(
                        items = listOf(
                            observationEvent(
                                id = "o$call",
                                text = "tool output $call",
                                timestamp = "2026-12-26T10:00:0${call}Z",
                            ),
                        ),
                        nextPageId = "next-$call",
                    ),
                )
            }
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
        assertEquals(5, call)

        viewModel.stopPolling()
    }
}
