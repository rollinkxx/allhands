package com.rollinkxx.allhands.ui.conversation

import com.rollinkxx.allhands.data.api.ApiResult
import com.rollinkxx.allhands.data.api.model.ConversationEventPage
import com.rollinkxx.allhands.testing.FakeConversationFilesRepository
import com.rollinkxx.allhands.testing.FakeConversationRepository
import com.rollinkxx.allhands.testing.MainDispatcherRule
import com.rollinkxx.allhands.testing.messageEvent
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ViewportFillTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `viewport fill fetches one page per call and stops at eight pages`() = runTest(mainDispatcherRule.dispatcher) {
        var call = 0
        val repository = FakeConversationRepository().apply {
            eventsHandler = { _, _ ->
                call++
                val items = if (call == 1) {
                    (1..3).map { index ->
                        messageEvent(
                            id = "m$index",
                            role = "user",
                            text = "message $index",
                            timestamp = "2026-12-26T10:00:0${index}Z",
                        )
                    }
                } else {
                    listOf(
                        messageEvent(
                            id = "m${call + 2}",
                            role = "user",
                            text = "message ${call + 2}",
                            timestamp = "2026-12-26T10:00:${(call + 2).toString().padStart(2, '0')}Z",
                        ),
                    )
                }
                ApiResult.Success(ConversationEventPage(items = items, nextPageId = "next-$call"))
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
        assertEquals(1, repository.eventCalls.size)

        repeat(10) {
            viewModel.loadMoreForViewport()
            runCurrent()
        }

        assertEquals(8, repository.eventCalls.size)
        viewModel.stopPolling()
    }
}
