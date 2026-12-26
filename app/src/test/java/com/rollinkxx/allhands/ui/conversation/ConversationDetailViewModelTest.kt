package com.rollinkxx.allhands.ui.conversation

import com.rollinkxx.allhands.data.api.ApiError
import com.rollinkxx.allhands.data.api.ApiResult
import com.rollinkxx.allhands.data.api.model.ConversationEventPage
import com.rollinkxx.allhands.testing.FakeConversationRepository
import com.rollinkxx.allhands.testing.MainDispatcherRule
import com.rollinkxx.allhands.testing.messageEvent
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ConversationDetailViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `polling refreshes every interval and deduplicates events`() = runTest(mainDispatcherRule.dispatcher) {
        val repository = FakeConversationRepository().apply {
            eventsHandler = { _, _ ->
                ApiResult.Success(
                    ConversationEventPage(
                        items = listOf(messageEvent("e1", "user", "hello", "2026-12-26T10:00:00Z")),
                    ),
                )
            }
        }
        val viewModel = ConversationDetailViewModel("conv_1", repository, pollIntervalMillis = 2_000)

        viewModel.startPolling()
        runCurrent()
        assertEquals(1, repository.eventCalls.size)
        assertEquals(1, viewModel.uiState.value.entries.size)

        advanceTimeBy(2_000)
        runCurrent()
        assertEquals(2, repository.eventCalls.size)
        assertEquals("dedup should keep a single entry", 1, viewModel.uiState.value.entries.size)

        viewModel.stopPolling()
        advanceTimeBy(10_000)
        runCurrent()
        assertEquals("no more polls after stopPolling", 2, repository.eventCalls.size)
    }

    @Test
    fun `events render in chronological order`() = runTest(mainDispatcherRule.dispatcher) {
        val repository = FakeConversationRepository().apply {
            eventsHandler = { _, _ ->
                ApiResult.Success(
                    ConversationEventPage(
                        items = listOf(
                            messageEvent("e2", "assistant", "later", "2026-12-26T10:00:10Z"),
                            messageEvent("e1", "user", "earlier", "2026-12-26T10:00:00Z"),
                        ),
                    ),
                )
            }
        }
        val viewModel = ConversationDetailViewModel("conv_1", repository, pollIntervalMillis = 60_000)

        viewModel.startPolling()
        runCurrent()

        assertEquals(listOf("e1", "e2"), viewModel.uiState.value.entries.map { it.id })
        assertEquals(listOf(ChatEntryKind.USER, ChatEntryKind.ASSISTANT), viewModel.uiState.value.entries.map { it.kind })

        viewModel.stopPolling()
    }

    @Test
    fun `sending a message posts once and refreshes events`() = runTest(mainDispatcherRule.dispatcher) {
        val repository = FakeConversationRepository().apply {
            eventsHandler = { _, _ ->
                ApiResult.Success(
                    ConversationEventPage(items = listOf(messageEvent("e1", "user", "hello", "2026-12-26T10:00:00Z"))),
                )
            }
        }
        val viewModel = ConversationDetailViewModel("conv_1", repository)

        viewModel.sendMessage("  hello  ")
        advanceUntilIdle()

        assertEquals(listOf("conv_1" to "hello"), repository.sendCalls)
        assertEquals("events should refresh after send", 1, repository.eventCalls.size)
        assertEquals(1, viewModel.uiState.value.entries.size)
    }

    @Test
    fun `conflict on send shows a clear message without automatic retry`() = runTest(mainDispatcherRule.dispatcher) {
        val repository = FakeConversationRepository().apply {
            sendHandler = { _, _ -> ApiResult.Failure(ApiError.Conflict) }
        }
        val viewModel = ConversationDetailViewModel("conv_1", repository)

        viewModel.sendMessage("hello")
        advanceUntilIdle()

        assertEquals("non-idempotent send must not be retried", 1, repository.sendCalls.size)
        assertEquals(0, repository.eventCalls.size)
        val message = viewModel.uiState.value.sendErrorMessage
        assertTrue("unexpected: $message", message!!.contains("cannot accept"))
    }

    @Test
    fun `service unavailable and rate limit produce clear messages`() = runTest(mainDispatcherRule.dispatcher) {
        val repository = FakeConversationRepository()
        val viewModel = ConversationDetailViewModel("conv_1", repository)

        repository.sendHandler = { _, _ -> ApiResult.Failure(ApiError.Server(503)) }
        viewModel.sendMessage("first")
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.sendErrorMessage!!.contains("503"))

        repository.sendHandler = { _, _ -> ApiResult.Failure(ApiError.RateLimited(retryAfterSeconds = 30)) }
        viewModel.sendMessage("second")
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.sendErrorMessage!!.contains("30"))
        assertEquals(2, repository.sendCalls.size)
    }

    @Test
    fun `unauthorized on send marks the session as expired`() = runTest(mainDispatcherRule.dispatcher) {
        val repository = FakeConversationRepository().apply {
            sendHandler = { _, _ -> ApiResult.Failure(ApiError.Unauthorized) }
        }
        val viewModel = ConversationDetailViewModel("conv_1", repository)

        viewModel.sendMessage("hello")
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.sessionExpired)
    }

    @Test
    fun `blank message is ignored`() = runTest(mainDispatcherRule.dispatcher) {
        val repository = FakeConversationRepository()
        val viewModel = ConversationDetailViewModel("conv_1", repository)

        viewModel.sendMessage("   ")
        advanceUntilIdle()

        assertTrue(repository.sendCalls.isEmpty())
    }
}
