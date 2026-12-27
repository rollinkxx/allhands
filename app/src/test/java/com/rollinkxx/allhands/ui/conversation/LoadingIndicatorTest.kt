package com.rollinkxx.allhands.ui.conversation

import com.rollinkxx.allhands.data.api.ApiResult
import com.rollinkxx.allhands.data.api.model.ConversationEventPage
import com.rollinkxx.allhands.testing.FakeConversationFilesRepository
import com.rollinkxx.allhands.testing.FakeConversationRepository
import com.rollinkxx.allhands.testing.MainDispatcherRule
import com.rollinkxx.allhands.testing.messageEvent
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LoadingIndicatorTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `initial multi-page fetch exposes a loading state`() = runTest(mainDispatcherRule.dispatcher) {
        val gate = CompletableDeferred<Unit>()
        val repository = FakeConversationRepository().apply {
            eventsHandler = { _, _ ->
                gate.await()
                ApiResult.Success(
                    ConversationEventPage(
                        items = listOf(
                            messageEvent("m1", "user", "hello", "2026-12-26T10:00:00Z"),
                        ),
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
        assertTrue(viewModel.uiState.value.isLoadingInitial)

        gate.complete(Unit)
        runCurrent()
        assertFalse(viewModel.uiState.value.isLoadingInitial)

        viewModel.stopPolling()
    }
}
