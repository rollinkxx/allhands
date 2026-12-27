package com.rollinkxx.allhands.ui.conversation

import androidx.lifecycle.SavedStateHandle
import com.rollinkxx.allhands.data.api.ApiError
import com.rollinkxx.allhands.data.api.ApiResult
import com.rollinkxx.allhands.data.api.LocalFailure
import com.rollinkxx.allhands.data.api.model.ConversationEvent
import com.rollinkxx.allhands.data.api.model.ConversationEventPage
import com.rollinkxx.allhands.data.upload.UploadOutcome
import com.rollinkxx.allhands.data.upload.UploadPhase
import com.rollinkxx.allhands.data.upload.UploadProgress
import com.rollinkxx.allhands.data.upload.UploadRejection
import com.rollinkxx.allhands.data.upload.UploadSource
import com.rollinkxx.allhands.testing.FakeConversationFilesRepository
import com.rollinkxx.allhands.testing.FakeConversationRepository
import com.rollinkxx.allhands.testing.MainDispatcherRule
import com.rollinkxx.allhands.testing.messageEvent
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ConversationDetailViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val filesRepository = FakeConversationFilesRepository()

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
        val viewModel = ConversationDetailViewModel("conv_1", repository, filesRepository, pollIntervalMillis = 2_000)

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
        val viewModel = ConversationDetailViewModel("conv_1", repository, filesRepository, pollIntervalMillis = 60_000)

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
        val viewModel = ConversationDetailViewModel("conv_1", repository, filesRepository)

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
        val viewModel = ConversationDetailViewModel("conv_1", repository, filesRepository)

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
        val viewModel = ConversationDetailViewModel("conv_1", repository, filesRepository)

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
        val viewModel = ConversationDetailViewModel("conv_1", repository, filesRepository)

        viewModel.sendMessage("hello")
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.sessionExpired)
    }

    @Test
    fun `blank message is ignored`() = runTest(mainDispatcherRule.dispatcher) {
        val repository = FakeConversationRepository()
        val viewModel = ConversationDetailViewModel("conv_1", repository, filesRepository)

        viewModel.sendMessage("   ")
        advanceUntilIdle()

        assertTrue(repository.sendCalls.isEmpty())
    }

    @Test
    fun `upload sends the source once and announces it to the agent`() = runTest(mainDispatcherRule.dispatcher) {
        val source = UploadSource.fromBytes("report.txt", "hello".encodeToByteArray())
        val repository = FakeConversationRepository()

        val viewModel = ConversationDetailViewModel("conv_1", repository, filesRepository)
        viewModel.uploadFile(source)
        advanceUntilIdle()

        assertEquals(1, filesRepository.uploadCalls.size)
        assertEquals("conv_1", filesRepository.uploadCalls.single().first)
        assertEquals("report.txt", filesRepository.uploadCalls.single().second.fileName)
        assertEquals(
            listOf("conv_1" to "I attached a file: uploads/report.txt"),
            repository.sendCalls,
        )
        assertEquals("Sent to agent.", viewModel.uiState.value.uploadMessage)
        assertNull(viewModel.uiState.value.uploadErrorMessage)
        assertTrue(!viewModel.uiState.value.isUploading)
    }

    @Test
    fun `upload failure surfaces a clear message`() = runTest(mainDispatcherRule.dispatcher) {
        filesRepository.uploadHandler = { _, _ -> ApiResult.Failure(ApiError.Local(LocalFailure.FileTooLarge)) }

        val viewModel = ConversationDetailViewModel("conv_1", FakeConversationRepository(), filesRepository)
        viewModel.uploadFile(UploadSource.fromBytes("big.bin", ByteArray(4)))
        advanceUntilIdle()

        val attachment = viewModel.uiState.value.entries.single { it.kind == ChatEntryKind.ATTACHMENT }
        assertEquals("The file is larger than the 25 MiB upload limit.", attachment.failureMessage)
        assertNull(viewModel.uiState.value.uploadErrorMessage)
        assertNull(viewModel.uiState.value.uploadMessage)
        assertTrue(!viewModel.uiState.value.isUploading)
    }

    @Test
    fun `rejected file is reported without calling the repository`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = ConversationDetailViewModel("conv_1", FakeConversationRepository(), filesRepository)

        viewModel.reportUploadProblem(UploadRejection.EmptyFile)
        advanceUntilIdle()

        assertTrue(filesRepository.uploadCalls.isEmpty())
        assertEquals("That file is empty.", viewModel.uiState.value.uploadErrorMessage)
    }

    @Test
    fun `unverified upload keeps the unverified state and reports the announcement failure`() =
        runTest(mainDispatcherRule.dispatcher) {
            filesRepository.uploadHandler = { _, _ -> ApiResult.Success(UploadOutcome(verified = false)) }
            val repository = FakeConversationRepository().apply {
                sendHandler = { _, _ -> ApiResult.Failure(ApiError.Server(503)) }
            }
            val viewModel = ConversationDetailViewModel("conv_1", repository, filesRepository)

            viewModel.uploadFile(UploadSource.fromBytes("report.txt", "hello".toByteArray()))
            advanceUntilIdle()

            val attachment = viewModel.uiState.value.entries.single { it.kind == ChatEntryKind.ATTACHMENT }
            assertEquals(EntryState.UPLOADED_UNVERIFIED, attachment.state)
            assertTrue(attachment.failureMessage!!.contains("agent failed"))
            assertTrue(viewModel.uiState.value.uploadMessage!!.contains("not verified"))
            assertNull(viewModel.uiState.value.uploadErrorMessage)
            assertTrue(!viewModel.uiState.value.isUploading)
        }

    @Test
    fun `cancelUpload cancels the job and leaves an explicit cancelled row`() =
        runTest(mainDispatcherRule.dispatcher) {
            filesRepository.uploadHandler = { _, _ ->
                delay(10_000)
                ApiResult.Success(UploadOutcome(verified = true))
            }
            val viewModel = ConversationDetailViewModel("conv_1", FakeConversationRepository(), filesRepository)

            viewModel.uploadFile(UploadSource.fromBytes("report.txt", "hello".toByteArray()))
            runCurrent()
            assertEquals(EntryState.UPLOADING, viewModel.uiState.value.entries.single().state)

            viewModel.cancelUpload()
            runCurrent()

            val attachment = viewModel.uiState.value.entries.single { it.kind == ChatEntryKind.ATTACHMENT }
            assertEquals(EntryState.CANCELLED, attachment.state)
            assertNull(viewModel.uiState.value.uploadErrorMessage)
            assertTrue(!viewModel.uiState.value.isUploading)
            assertNull(viewModel.uiState.value.uploadPhase)
        }

    @Test
    fun `upload byte progress is exposed as a fraction`() =
        runTest(mainDispatcherRule.dispatcher) {
            filesRepository.progressDuringUpload = { report ->
                report(UploadProgress(UploadPhase.UPLOADING, bytesSent = 50, totalBytes = 100))
            }
            filesRepository.uploadHandler = { _, _ ->
                delay(10_000)
                ApiResult.Success(UploadOutcome(verified = true))
            }
            val viewModel = ConversationDetailViewModel("conv_1", FakeConversationRepository(), filesRepository)

            viewModel.uploadFile(UploadSource.fromBytes("report.txt", "hello".toByteArray()))
            runCurrent()

            assertEquals(UploadPhase.UPLOADING, viewModel.uiState.value.uploadPhase)
            assertEquals(0.5f, viewModel.uiState.value.uploadFraction!!, 0.001f)
            viewModel.cancelUpload()
        }

    @Test
    fun `pending attachment survives process death as a pick-again row`() =
        runTest(mainDispatcherRule.dispatcher) {
            val savedState = SavedStateHandle()
            filesRepository.uploadHandler = { _, _ ->
                delay(10_000)
                ApiResult.Success(UploadOutcome(verified = true))
            }
            val first = ConversationDetailViewModel(
                conversationId = "conv_1",
                repository = FakeConversationRepository(),
                filesRepository = filesRepository,
                savedStateHandle = savedState,
            )
            first.uploadFile(UploadSource.fromBytes("report.txt", "hello".toByteArray()))
            runCurrent()
            first.cancelUpload()
            runCurrent()

            val restored = ConversationDetailViewModel(
                conversationId = "conv_1",
                repository = FakeConversationRepository(),
                filesRepository = filesRepository,
                savedStateHandle = savedState,
            )

            val attachment = restored.uiState.value.entries.single { it.kind == ChatEntryKind.ATTACHMENT }
            assertEquals(EntryState.CANCELLED, attachment.state)
            assertEquals("report.txt", attachment.attachment?.fileName)
            assertEquals("uploads/report.txt", attachment.attachment?.relativePath)
            assertEquals(false, attachment.attachment?.sourceAvailable)
            assertTrue(attachment.failureMessage!!.contains("Pick the file again"))
        }

    @Test
    fun `huge agent state event never reaches the rendered timeline`() =
        runTest(mainDispatcherRule.dispatcher) {
            val state = ConversationEvent(
                id = "state-agent",
                key = "agent",
                kind = "ConversationStateUpdateEvent",
                timestamp = "2026-12-26T10:00:00Z",
                value = JsonObject(mapOf("skills" to JsonPrimitive("x".repeat(1_348_646)))),
            )
            val repository = FakeConversationRepository().apply {
                eventsHandler = { _, _ ->
                    ApiResult.Success(
                        ConversationEventPage(
                            items = listOf(
                                messageEvent("m1", "user", "hello", "2026-12-26T10:00:01Z"),
                                state,
                            ),
                        ),
                    )
                }
            }
            val viewModel = ConversationDetailViewModel("conv_1", repository, filesRepository)

            viewModel.startPolling()
            runCurrent()
            viewModel.stopPolling()

            assertEquals(listOf("m1"), viewModel.uiState.value.entries.map { it.id })
            assertTrue(viewModel.uiState.value.entries.none { it.body?.contains("xxxx") == true })
        }

    @Test
    fun `upload unauthorized marks the session as expired`() = runTest(mainDispatcherRule.dispatcher) {
        filesRepository.uploadHandler = { _, _ -> ApiResult.Failure(ApiError.Unauthorized) }

        val viewModel = ConversationDetailViewModel("conv_1", FakeConversationRepository(), filesRepository)
        viewModel.uploadFile(UploadSource.fromBytes("report.txt", "hello".encodeToByteArray()))
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.sessionExpired)
    }
}
