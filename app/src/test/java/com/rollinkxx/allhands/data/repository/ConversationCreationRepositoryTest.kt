package com.rollinkxx.allhands.data.repository

import com.rollinkxx.allhands.data.api.ApiError
import com.rollinkxx.allhands.data.api.ApiResult
import com.rollinkxx.allhands.data.api.LocalFailure
import com.rollinkxx.allhands.data.api.model.AppConversationStartTask
import com.rollinkxx.allhands.testing.FakeAuthRepository
import com.rollinkxx.allhands.testing.FakeOpenHandsApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ConversationCreationRepositoryTest {

    private val api = FakeOpenHandsApi()

    @Test
    fun `missing key yields unauthorized without calling the api`() = runTest {
        var factoryCalls = 0
        val repository = DefaultConversationCreationRepository(FakeAuthRepository(apiKey = null)) {
            factoryCalls++
            api
        }

        val result = repository.startConversation(StartConversationInput(instruction = "do it"))

        assertEquals(ApiResult.Failure(ApiError.Unauthorized), result)
        assertEquals(0, factoryCalls)
    }

    @Test
    fun `blank instruction is rejected locally`() = runTest {
        var factoryCalls = 0
        val repository = DefaultConversationCreationRepository(FakeAuthRepository(apiKey = "key")) {
            factoryCalls++
            api
        }

        val result = repository.startConversation(StartConversationInput(instruction = "   "))

        assertEquals(ApiResult.Failure(ApiError.Local(LocalFailure.EmptyInstruction)), result)
        assertEquals(0, factoryCalls)
        assertTrue(api.startCalls.isEmpty())
    }

    @Test
    fun `start trims fields and omits blanks`() = runTest {
        val repository = DefaultConversationCreationRepository(FakeAuthRepository(apiKey = "key")) { api }

        repository.startConversation(
            StartConversationInput(
                instruction = "  build the thing  ",
                repository = "  owner/repo  ",
                branch = "   ",
                title = "  My task  ",
            ),
        )

        val request = api.startCalls.single()
        assertEquals("build the thing", request.initialMessage.content.single().text)
        assertEquals("text", request.initialMessage.content.single().type)
        assertEquals("owner/repo", request.selectedRepository)
        assertNull(request.selectedBranch)
        assertEquals("My task", request.title)
    }

    @Test
    fun `start task lookup returns the matching task`() = runTest {
        val repository = DefaultConversationCreationRepository(FakeAuthRepository(apiKey = "key")) { api }
        api.startTasksHandler = {
            ApiResult.Success(
                listOf(
                    AppConversationStartTask(id = "other", status = "WORKING"),
                    AppConversationStartTask(id = "task_1", status = "READY", appConversationId = "conv_1"),
                ),
            )
        }

        val result = repository.startTask("task_1")

        assertEquals("conv_1", (result as ApiResult.Success).value?.appConversationId)
        assertEquals(listOf(listOf("task_1")), api.startTaskCalls)
    }

    @Test
    fun `empty start task id is not requested`() = runTest {
        var factoryCalls = 0
        val repository = DefaultConversationCreationRepository(FakeAuthRepository(apiKey = "key")) {
            factoryCalls++
            api
        }

        assertEquals(ApiResult.Success(null), repository.startTask("  "))
        assertEquals(0, factoryCalls)
    }
}
