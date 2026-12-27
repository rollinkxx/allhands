package com.rollinkxx.allhands.data.repository

import com.rollinkxx.allhands.data.api.ApiError
import com.rollinkxx.allhands.data.api.ApiResult
import com.rollinkxx.allhands.testing.FakeAuthRepository
import com.rollinkxx.allhands.testing.FakeOpenHandsApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ConversationRepositoryTest {

    private val api = FakeOpenHandsApi()

    @Test
    fun `missing key yields unauthorized without calling the api`() = runTest {
        var factoryCalls = 0
        val repository = DefaultConversationRepository(FakeAuthRepository(apiKey = null)) {
            factoryCalls++
            api
        }

        val result = repository.searchConversations(titleQuery = null, pageId = null)

        assertEquals(ApiResult.Failure(ApiError.Unauthorized), result)
        assertEquals(0, factoryCalls)
    }

    @Test
    fun `search forwards title query and page id`() = runTest {
        val repository = DefaultConversationRepository(FakeAuthRepository(apiKey = "key")) { api }

        repository.searchConversations(
            titleQuery = "android",
            pageId = "20",
            limit = 5,
            updatedAfter = "2026-11-27T04:11:00Z",
        )

        val call = api.searchCalls.single()
        assertEquals("android", call.titleQuery)
        assertEquals("20", call.pageId)
        assertEquals(5, call.limit)
        assertEquals("2026-11-27T04:11:00Z", call.updatedAfter)
    }

    @Test
    fun `send message forwards the full text without truncation`() = runTest {
        val repository = DefaultConversationRepository(FakeAuthRepository(apiKey = "key")) { api }
        val text = "x".repeat(5_000)

        repository.sendMessage("conv_1", text)

        val call = api.sendCalls.single()
        assertEquals("conv_1", call.first)
        assertEquals(5_000, call.second.length)
        assertEquals(text, call.second)
    }

    @Test
    fun `events and send message reach the api`() = runTest {
        val repository = DefaultConversationRepository(FakeAuthRepository(apiKey = "key")) { api }

        repository.loadEvents("conv_1", limit = 7)
        repository.sendMessage("conv_1", "hello")

        assertEquals("conv_1" to "hello", api.sendCalls.single())
        assertTrue(api.searchCalls.isEmpty())
    }
}
