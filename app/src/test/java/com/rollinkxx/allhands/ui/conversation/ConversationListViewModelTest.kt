package com.rollinkxx.allhands.ui.conversation

import com.rollinkxx.allhands.data.api.ApiError
import com.rollinkxx.allhands.data.api.ApiResult
import com.rollinkxx.allhands.data.api.model.AppConversationPage
import com.rollinkxx.allhands.testing.FakeConversationRepository
import com.rollinkxx.allhands.testing.MainDispatcherRule
import com.rollinkxx.allhands.testing.conversation
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ConversationListViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `start loads the first page`() = runTest(mainDispatcherRule.dispatcher) {
        val repository = FakeConversationRepository().apply {
            searchHandler = { _, _, _, _ ->
                ApiResult.Success(AppConversationPage(items = listOf(conversation("a"), conversation("b"))))
            }
        }
        val viewModel = ConversationListViewModel(repository, searchDebounceMillis = 0)

        viewModel.start()
        advanceUntilIdle()

        assertEquals(listOf("a", "b"), viewModel.uiState.value.items.map { it.id })
        assertFalse(viewModel.uiState.value.isLoading)
        assertFalse(viewModel.uiState.value.hasMore)
    }

    @Test
    fun `loadMore appends the next page and deduplicates by id`() = runTest(mainDispatcherRule.dispatcher) {
        val repository = FakeConversationRepository().apply {
            searchHandler = { _, pageId, _, updatedAfter ->
                when (pageId) {
                    null -> ApiResult.Success(
                        AppConversationPage(
                            items = listOf(conversation("a"), conversation("b")),
                            nextPageId = if (updatedAfter != null) "2" else null,
                        ),
                    )

                    "2" -> ApiResult.Success(
                        AppConversationPage(items = listOf(conversation("c"), conversation("a")), nextPageId = null),
                    )

                    else -> ApiResult.Success(AppConversationPage())
                }
            }
        }
        val viewModel = ConversationListViewModel(repository, searchDebounceMillis = 0)

        viewModel.start()
        advanceUntilIdle()
        viewModel.loadMore()
        advanceUntilIdle()

        assertEquals(listOf("a", "b", "c"), viewModel.uiState.value.items.map { it.id })
        assertFalse(viewModel.uiState.value.hasMore)
        assertEquals(listOf(null, null, "2"), repository.searchCalls.map { it.pageId })
    }

    @Test
    fun `list sorts by updated activity then created_at then id`() = runTest(mainDispatcherRule.dispatcher) {
        val oldButActive = conversation("old-active").copy(
            createdAt = "2026-12-20T10:00:00Z",
            updatedAt = "2026-12-27T04:10:00Z",
        )
        val newerButIdle = conversation("new-idle").copy(
            createdAt = "2026-12-27T01:57:00Z",
            updatedAt = "2026-12-27T03:30:00Z",
        )
        val tieA = conversation("tie-a").copy(
            createdAt = "2026-12-26T10:00:00Z",
            updatedAt = "2026-12-27T03:30:00Z",
        )
        val tieB = conversation("tie-b").copy(
            createdAt = "2026-12-26T11:00:00Z",
            updatedAt = "2026-12-27T03:30:00Z",
        )
        val repository = FakeConversationRepository().apply {
            searchHandler = { _, pageId, _, updatedAfter ->
                if (pageId == null && updatedAfter != null) {
                    ApiResult.Success(AppConversationPage(items = listOf(oldButActive, newerButIdle, tieA, tieB)))
                } else {
                    ApiResult.Success(AppConversationPage())
                }
            }
        }
        val viewModel = ConversationListViewModel(
            repository = repository,
            searchDebounceMillis = 0,
            nowMillis = { java.time.Instant.parse("2026-12-27T04:11:00Z").toEpochMilli() },
        )

        viewModel.start()
        advanceUntilIdle()

        assertEquals(
            listOf("old-active", "new-idle", "tie-b", "tie-a"),
            viewModel.uiState.value.items.map { it.id },
        )
        val recentCall = repository.searchCalls.first()
        assertEquals("2026-11-27T04:11:00Z", recentCall.updatedAfter)
        assertEquals(100, recentCall.limit)
        assertEquals(null, repository.searchCalls.last().updatedAfter)
    }

    @Test
    fun `server error maps to a readable message`() = runTest(mainDispatcherRule.dispatcher) {
        val repository = FakeConversationRepository().apply {
            searchHandler = { _, _, _, _ -> ApiResult.Failure(ApiError.Server(500)) }
        }
        val viewModel = ConversationListViewModel(repository, searchDebounceMillis = 0)

        viewModel.start()
        advanceUntilIdle()

        val message = viewModel.uiState.value.errorMessage
        assertNotNull(message)
        assertTrue("expected HTTP 500 in: $message", message!!.contains("HTTP 500"))
        assertFalse(viewModel.uiState.value.sessionExpired)
    }

    @Test
    fun `unauthorized marks the session as expired`() = runTest(mainDispatcherRule.dispatcher) {
        val repository = FakeConversationRepository().apply {
            searchHandler = { _, _, _, _ -> ApiResult.Failure(ApiError.Unauthorized) }
        }
        val viewModel = ConversationListViewModel(repository, searchDebounceMillis = 0)

        viewModel.start()
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.sessionExpired)
    }

    @Test
    fun `query change triggers a search with the title filter`() = runTest(mainDispatcherRule.dispatcher) {
        val repository = FakeConversationRepository()
        val viewModel = ConversationListViewModel(repository, searchDebounceMillis = 0)

        viewModel.start()
        advanceUntilIdle()
        viewModel.onQueryChange("android")
        advanceUntilIdle()

        assertEquals("android", repository.searchCalls.last().titleQuery)
        assertEquals("android", viewModel.uiState.value.query)
    }
}
