package com.rollinkxx.allhands.ui.conversation

import com.rollinkxx.allhands.data.api.ApiError
import com.rollinkxx.allhands.data.api.ApiResult
import com.rollinkxx.allhands.data.api.model.AppConversationStartTask
import com.rollinkxx.allhands.testing.FakeConversationCreationRepository
import com.rollinkxx.allhands.testing.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NewConversationViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private fun viewModel(repository: FakeConversationCreationRepository) =
        NewConversationViewModel(
            repository = repository,
            pollIntervalMillis = 100,
            startTimeoutMillis = 500,
        )

    private fun task(
        status: String,
        appConversationId: String? = null,
        detail: String? = null,
    ) = AppConversationStartTask(
        id = "task_1",
        status = status,
        detail = detail,
        appConversationId = appConversationId,
    )

    @Test
    fun `blank instruction cannot be submitted`() = runTest(mainDispatcherRule.dispatcher) {
        val repository = FakeConversationCreationRepository()
        val viewModel = viewModel(repository)

        assertFalse(viewModel.uiState.value.canSubmit)
        viewModel.submit()
        advanceUntilIdle()

        assertTrue(repository.startCalls.isEmpty())
        assertEquals(StartPhase.Idle, viewModel.uiState.value.phase)
    }

    @Test
    fun `immediately ready task opens the conversation without polling`() = runTest(mainDispatcherRule.dispatcher) {
        val repository = FakeConversationCreationRepository().apply {
            startHandler = { ApiResult.Success(task("READY", appConversationId = "conv_9")) }
        }
        val viewModel = viewModel(repository)

        viewModel.onInstructionChange("build it")
        viewModel.submit()
        advanceUntilIdle()

        assertEquals(StartPhase.Ready, viewModel.uiState.value.phase)
        assertEquals("conv_9", viewModel.uiState.value.conversationId)
        assertEquals(1, repository.startCalls.size)
        assertTrue(repository.startTaskCalls.isEmpty())
        assertNull(viewModel.uiState.value.errorMessage)
        assertFalse(viewModel.uiState.value.canSubmit)
    }

    @Test
    fun `polls the start task until ready`() = runTest(mainDispatcherRule.dispatcher) {
        val repository = FakeConversationCreationRepository().apply {
            startHandler = { ApiResult.Success(task("WAITING_FOR_SANDBOX")) }
            startTaskHandler = { 
                when {
                    startTaskCalls.size == 1 -> ApiResult.Success(task("PREPARING_REPOSITORY"))
                    startTaskCalls.size == 2 -> ApiResult.Success(task("STARTING_CONVERSATION"))
                    else -> ApiResult.Success(task("READY", appConversationId = "conv_9"))
                }
            }
        }
        val viewModel = viewModel(repository)

        viewModel.onInstructionChange("build it")
        viewModel.submit()
        runCurrent()
        assertEquals(StartPhase.Waiting, viewModel.uiState.value.phase)

        advanceUntilIdle()

        assertEquals(StartPhase.Ready, viewModel.uiState.value.phase)
        assertEquals("conv_9", viewModel.uiState.value.conversationId)
        assertEquals(3, repository.startTaskCalls.size)
        assertEquals(1, repository.startCalls.size)
    }

    @Test
    fun `error status fails without retrying the post`() = runTest(mainDispatcherRule.dispatcher) {
        val repository = FakeConversationCreationRepository().apply {
            startHandler = {
                ApiResult.Success(task("ERROR", detail = "Repository not found"))
            }
        }
        val viewModel = viewModel(repository)

        viewModel.onInstructionChange("build it")
        viewModel.submit()
        advanceUntilIdle()

        assertEquals(StartPhase.Failed, viewModel.uiState.value.phase)
        assertTrue(viewModel.uiState.value.errorMessage!!.contains("Repository not found"))
        assertEquals(1, repository.startCalls.size)
        assertTrue(repository.startTaskCalls.isEmpty())
    }

    @Test
    fun `error status discovered while polling fails`() = runTest(mainDispatcherRule.dispatcher) {
        val repository = FakeConversationCreationRepository().apply {
            startHandler = { ApiResult.Success(task("WORKING")) }
            startTaskHandler = { ApiResult.Success(task("ERROR", detail = "Sandbox limit reached")) }
        }
        val viewModel = viewModel(repository)

        viewModel.onInstructionChange("build it")
        viewModel.submit()
        advanceUntilIdle()

        assertEquals(StartPhase.Failed, viewModel.uiState.value.phase)
        assertTrue(viewModel.uiState.value.errorMessage!!.contains("Sandbox limit reached"))
        assertEquals(1, repository.startCalls.size)
    }

    @Test
    fun `timeout stops polling and warns about duplicates`() = runTest(mainDispatcherRule.dispatcher) {
        val repository = FakeConversationCreationRepository().apply {
            startHandler = { ApiResult.Success(task("WORKING")) }
            startTaskHandler = { ApiResult.Success(task("PREPARING_REPOSITORY")) }
        }
        val viewModel = viewModel(repository)

        viewModel.onInstructionChange("build it")
        viewModel.submit()
        advanceUntilIdle()

        assertEquals(StartPhase.TimedOut, viewModel.uiState.value.phase)
        assertTrue(viewModel.uiState.value.errorMessage!!.contains("did not become ready"))
        assertEquals("5 polls for a 500ms timeout at 100ms", 5, repository.startTaskCalls.size)
        assertEquals(1, repository.startCalls.size)
    }

    @Test
    fun `post failure is not retried`() = runTest(mainDispatcherRule.dispatcher) {
        val repository = FakeConversationCreationRepository().apply {
            startHandler = { ApiResult.Failure(ApiError.Server(503)) }
        }
        val viewModel = viewModel(repository)

        viewModel.onInstructionChange("build it")
        viewModel.submit()
        advanceUntilIdle()

        assertEquals(StartPhase.Failed, viewModel.uiState.value.phase)
        assertTrue(viewModel.uiState.value.errorMessage!!.contains("503"))
        assertEquals(1, repository.startCalls.size)
        assertTrue(repository.startTaskCalls.isEmpty())
    }

    @Test
    fun `transient poll failure is retried because polling is read only`() = runTest(mainDispatcherRule.dispatcher) {
        val repository = FakeConversationCreationRepository().apply {
            startHandler = { ApiResult.Success(task("WORKING")) }
            startTaskHandler = {
                if (startTaskCalls.size == 1) {
                    ApiResult.Failure(ApiError.Network(java.io.IOException("offline")))
                } else {
                    ApiResult.Success(task("READY", appConversationId = "conv_9"))
                }
            }
        }
        val viewModel = viewModel(repository)

        viewModel.onInstructionChange("build it")
        viewModel.submit()
        advanceUntilIdle()

        assertEquals(StartPhase.Ready, viewModel.uiState.value.phase)
        assertEquals(2, repository.startTaskCalls.size)
        assertEquals(1, repository.startCalls.size)
    }

    @Test
    fun `unauthorized poll marks the session as expired`() = runTest(mainDispatcherRule.dispatcher) {
        val repository = FakeConversationCreationRepository().apply {
            startHandler = { ApiResult.Success(task("WORKING")) }
            startTaskHandler = { ApiResult.Failure(ApiError.Unauthorized) }
        }
        val viewModel = viewModel(repository)

        viewModel.onInstructionChange("build it")
        viewModel.submit()
        advanceUntilIdle()

        assertEquals(StartPhase.Failed, viewModel.uiState.value.phase)
        assertTrue(viewModel.uiState.value.sessionExpired)
        assertEquals(1, repository.startCalls.size)
    }

    @Test
    fun `double submit while busy posts once`() = runTest(mainDispatcherRule.dispatcher) {
        val repository = FakeConversationCreationRepository().apply {
            startHandler = { ApiResult.Success(task("WORKING")) }
            startTaskHandler = { ApiResult.Success(task("READY", appConversationId = "conv_9")) }
        }
        val viewModel = viewModel(repository)

        viewModel.onInstructionChange("build it")
        viewModel.submit()
        runCurrent()
        viewModel.submit()
        advanceTimeBy(150)
        runCurrent()

        assertEquals(1, repository.startCalls.size)
    }

    @Test
    fun `a thousand character instruction is sent without truncation`() =
        runTest(mainDispatcherRule.dispatcher) {
            val repository = FakeConversationCreationRepository().apply {
                startHandler = { ApiResult.Success(task("READY", appConversationId = "conv_9")) }
            }
            val viewModel = viewModel(repository)
            val instruction = "a".repeat(1_000)

            viewModel.onInstructionChange(instruction)
            viewModel.submit()
            advanceUntilIdle()

            val sent = repository.startCalls.single().instruction
            assertEquals(1_000, sent.length)
            assertEquals(instruction, sent)
        }

    @Test
    fun `instruction over the limit is refused with a visible error and kept`() =
        runTest(mainDispatcherRule.dispatcher) {
            val repository = FakeConversationCreationRepository()
            val viewModel = viewModel(repository)
            val instruction = "b".repeat(NewConversationViewModel.MAX_INSTRUCTION_LENGTH + 1)

            viewModel.onInstructionChange(instruction)

            assertTrue(viewModel.uiState.value.isInstructionTooLong)
            assertFalse(viewModel.uiState.value.canSubmit)

            viewModel.submit()
            advanceUntilIdle()

            assertTrue("nothing may be sent", repository.startCalls.isEmpty())
            assertEquals("the text must survive", instruction, viewModel.uiState.value.instruction)
            val message = viewModel.uiState.value.errorMessage
            assertTrue("unexpected: $message", message != null && message.contains("limit"))
        }

    @Test
    fun `instruction exactly at the limit is accepted`() = runTest(mainDispatcherRule.dispatcher) {
        val repository = FakeConversationCreationRepository().apply {
            startHandler = { ApiResult.Success(task("READY", appConversationId = "conv_9")) }
        }
        val viewModel = viewModel(repository)
        val instruction = "c".repeat(NewConversationViewModel.MAX_INSTRUCTION_LENGTH)

        viewModel.onInstructionChange(instruction)
        assertTrue(viewModel.uiState.value.canSubmit)
        viewModel.submit()
        advanceUntilIdle()

        assertEquals(instruction, repository.startCalls.single().instruction)
    }

    @Test
    fun `long server detail is shortened with a visible ellipsis`() =
        runTest(mainDispatcherRule.dispatcher) {
            val repository = FakeConversationCreationRepository().apply {
                startHandler = { ApiResult.Success(task("ERROR", detail = "d".repeat(400))) }
            }
            val viewModel = viewModel(repository)

            viewModel.onInstructionChange("do the thing")
            viewModel.submit()
            advanceUntilIdle()

            val message = viewModel.uiState.value.errorMessage.orEmpty()
            assertTrue("expected an ellipsis in: $message", message.endsWith("…"))
            assertTrue(message.length < 400)
        }
}
