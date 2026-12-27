package com.rollinkxx.allhands.ui.conversation

import com.rollinkxx.allhands.data.api.ApiError
import com.rollinkxx.allhands.data.api.ApiResult
import com.rollinkxx.allhands.data.api.UploadStage
import com.rollinkxx.allhands.data.api.model.ConversationEventPage
import com.rollinkxx.allhands.data.upload.UploadOutcome
import com.rollinkxx.allhands.data.upload.UploadSource
import com.rollinkxx.allhands.testing.FakeConversationFilesRepository
import com.rollinkxx.allhands.testing.FakeConversationRepository
import com.rollinkxx.allhands.testing.MainDispatcherRule
import com.rollinkxx.allhands.testing.messageEvent
import com.rollinkxx.allhands.testing.observationEvent
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ConversationDetailChatTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val filesRepository = FakeConversationFilesRepository()

    private fun events(count: Int, startIndex: Int = 1) = (startIndex until startIndex + count).map { index ->
        messageEvent(
            id = "e$index",
            role = if (index % 2 == 0) "assistant" else "user",
            text = "message $index",
            timestamp = java.time.Instant.parse("2026-12-26T10:00:00Z")
                .plusSeconds(index.toLong())
                .toString(),
        )
    }

    private fun viewModel(
        repository: FakeConversationRepository,
        clock: () -> Long = { 1_700_000_000_000L },
    ) = ConversationDetailViewModel(
        conversationId = "conv_1",
        repository = repository,
        filesRepository = filesRepository,
        pollIntervalMillis = 2_000,
        nowMillis = clock,
    )

    @Test
    fun `first load renders the newest two hundred rows of a descending page`() =
        runTest(mainDispatcherRule.dispatcher) {
            val repository = FakeConversationRepository().apply {
                eventsHandler = { _, _ ->
                    ApiResult.Success(ConversationEventPage(events(300).asReversed()))
                }
            }
            val model = viewModel(repository)

            model.startPolling()
            runCurrent()
            model.stopPolling()

            assertEquals(200, model.uiState.value.entries.size)
            assertEquals(300, model.uiState.value.totalEntries)
            assertTrue(model.uiState.value.hasEarlier)
            assertEquals("e300", model.uiState.value.entries.last().id)
            assertEquals("e101", model.uiState.value.entries.first().id)
        }

    @Test
    fun `first load keeps the newest fifty rows when the window is smaller than the page`() =
        runTest(mainDispatcherRule.dispatcher) {
            val repository = FakeConversationRepository().apply {
                eventsHandler = { _, _ ->
                    ApiResult.Success(ConversationEventPage(events(250).asReversed()))
                }
            }
            val model = ConversationDetailViewModel(
                conversationId = "conv_1",
                repository = repository,
                filesRepository = filesRepository,
                pollIntervalMillis = 2_000,
                windowStep = 50,
            )

            model.startPolling()
            runCurrent()
            model.stopPolling()

            val ids = model.uiState.value.entries.map { it.id }
            assertEquals(50, ids.size)
            assertEquals("e201", ids.first())
            assertEquals("e250", ids.last())
            assertFalse("the oldest page must not fill the window", ids.contains("e1"))
            assertEquals(250, model.uiState.value.totalEntries)
        }

    @Test
    fun `load earlier prepends older rows without duplicates`() =
        runTest(mainDispatcherRule.dispatcher) {
            val newestPage = events(250).asReversed().take(50)
            val olderPage = events(250).asReversed().drop(50).take(50)
            var page = 0
            val repository = FakeConversationRepository().apply {
                eventsHandler = { _, _ ->
                    page++
                    if (page == 1) {
                        ApiResult.Success(
                            ConversationEventPage(items = newestPage, nextPageId = "cursor-1"),
                        )
                    } else {
                        ApiResult.Success(
                            ConversationEventPage(
                                // Overlap with the first page must be ignored.
                                items = olderPage + listOf(newestPage.last()),
                                nextPageId = null,
                            ),
                        )
                    }
                }
            }
            val model = ConversationDetailViewModel(
                conversationId = "conv_1",
                repository = repository,
                filesRepository = filesRepository,
                pollIntervalMillis = 2_000,
                windowStep = 50,
            )
            model.startPolling()
            runCurrent()
            model.stopPolling()
            assertEquals("e201", model.uiState.value.entries.first().id)

            model.loadEarlier()
            runCurrent()

            val ids = model.uiState.value.entries.map { it.id }
            assertEquals(100, ids.size)
            assertEquals("duplicates must be dropped", ids.distinct(), ids)
            assertEquals("e151", ids.first())
            assertEquals("e250", ids.last())
            assertEquals("the old first row moves down by the prepended rows", 50, ids.indexOf("e201"))
            assertFalse(model.uiState.value.hasEarlier)
        }

    @Test
    fun `new messages request a bottom scroll only while the user is at the bottom`() =
        runTest(mainDispatcherRule.dispatcher) {
            var page = 0
            val repository = FakeConversationRepository().apply {
                eventsHandler = { _, _ ->
                    page++
                    ApiResult.Success(ConversationEventPage(events(page + 1).asReversed()))
                }
            }
            val model = viewModel(repository)
            model.startPolling()
            runCurrent()
            assertEquals(0, model.uiState.value.scrollToBottomRequests)

            model.onAtBottomChanged(false)
            advanceTimeBy(2_000)
            runCurrent()
            assertEquals("reading history must not be interrupted", 0, model.uiState.value.scrollToBottomRequests)

            model.onAtBottomChanged(true)
            advanceTimeBy(2_000)
            runCurrent()
            model.stopPolling()
            assertEquals(1, model.uiState.value.scrollToBottomRequests)
        }

    @Test
    fun `load earlier stops when the cursor returns nothing new`() =
        runTest(mainDispatcherRule.dispatcher) {
            var page = 0
            val repository = FakeConversationRepository().apply {
                eventsHandler = { _, _ ->
                    page++
                    ApiResult.Success(
                        ConversationEventPage(
                            items = events(10),
                            nextPageId = if (page == 1) "cursor-1" else null,
                        ),
                    )
                }
            }
            val model = viewModel(repository)
            model.startPolling()
            runCurrent()
            model.stopPolling()

            model.loadEarlier()
            runCurrent()

            assertFalse(model.uiState.value.hasEarlier)
            assertTrue(repository.eventPageCalls.contains("cursor-1"))
        }

    @Test
    fun `optimistic send shows pending immediately and sent after the request`() =
        runTest(mainDispatcherRule.dispatcher) {
            val repository = FakeConversationRepository()
            val model = viewModel(repository)

            model.sendMessage("hello agent")
            val pending = model.uiState.value.entries.last()
            assertEquals(ChatEntryKind.USER, pending.kind)
            assertEquals(EntryState.PENDING, pending.state)
            assertEquals("hello agent", pending.body)

            runCurrent()
            assertEquals(EntryState.SENT, model.uiState.value.entries.last().state)
            assertEquals(listOf("conv_1" to "hello agent"), repository.sendCalls)
            assertFalse(model.uiState.value.isSending)
        }

    @Test
    fun `server echo replaces the local row instead of duplicating it`() =
        runTest(mainDispatcherRule.dispatcher) {
            val repository = FakeConversationRepository().apply {
                eventsHandler = { _, _ ->
                    ApiResult.Success(
                        ConversationEventPage(
                            items = listOf(
                                messageEvent("server-1", "user", "hello agent", "2026-12-26T10:00:00Z"),
                            ),
                        ),
                    )
                }
            }
            val model = viewModel(repository)
            model.sendMessage("hello agent")
            runCurrent()
            model.retry()
            runCurrent()

            val bodies = model.uiState.value.entries.map { it.body }
            assertEquals(1, bodies.count { it == "hello agent" })
            assertTrue(model.uiState.value.entries.any { it.id == "server-1" })
        }

    @Test
    fun `failed send keeps the text, shows a retry and never retries alone`() =
        runTest(mainDispatcherRule.dispatcher) {
            val repository = FakeConversationRepository().apply {
                sendHandler = { _, _ -> ApiResult.Failure(ApiError.Conflict) }
            }
            val model = viewModel(repository)

            model.sendMessage("please build")
            runCurrent()

            val failed = model.uiState.value.entries.last()
            assertEquals(EntryState.FAILED, failed.state)
            assertEquals("please build", failed.body)
            assertNotNull(failed.failureMessage)
            assertNotNull(model.uiState.value.sendErrorMessage)
            assertEquals(1, repository.sendCalls.size)

            advanceTimeBy(30_000)
            runCurrent()
            assertEquals("no automatic retry", 1, repository.sendCalls.size)

            model.retrySend(failed.id)
            runCurrent()
            assertEquals(2, repository.sendCalls.size)
            assertEquals(EntryState.FAILED, model.uiState.value.entries.last().state)
        }

    @Test
    fun `retry after a transport failure marks the row sent`() =
        runTest(mainDispatcherRule.dispatcher) {
            val repository = FakeConversationRepository().apply {
                sendHandler = { _, _ -> ApiResult.Failure(ApiError.Server(503)) }
            }
            val model = viewModel(repository)
            model.sendMessage("second try")
            runCurrent()
            val failedId = model.uiState.value.entries.last().id

            repository.sendHandler = { _, _ -> ApiResult.Success(Unit) }
            model.retrySend(failedId)
            runCurrent()

            assertEquals(EntryState.SENT, model.uiState.value.entries.last().state)
            assertEquals(2, repository.sendCalls.size)
        }

    @Test
    fun `attachment goes uploading then uploaded to workspace then sent to agent`() =
        runTest(mainDispatcherRule.dispatcher) {
            val repository = FakeConversationRepository()
            val model = viewModel(repository)

            model.uploadFile(UploadSource.fromBytes("notes.txt", "hi".toByteArray()))
            val uploading = model.uiState.value.entries.last()
            assertEquals(ChatEntryKind.ATTACHMENT, uploading.kind)
            assertEquals(EntryState.UPLOADING, uploading.state)
            assertEquals("notes.txt", uploading.attachment?.fileName)

            runCurrent()
            val attachment = model.uiState.value.entries.single { it.kind == ChatEntryKind.ATTACHMENT }
            assertEquals(EntryState.SENT, attachment.state)
            assertEquals(1, filesRepository.uploadCalls.size)
            assertEquals(1, repository.sendCalls.size)
            assertTrue(
                "the transport announcement must not become a second bubble",
                model.uiState.value.entries.none {
                    it.kind == ChatEntryKind.USER && it.body?.contains("uploads/notes.txt") == true
                },
            )
        }

    @Test
    fun `successful upload announces the relative path without a transport bubble`() =
        runTest(mainDispatcherRule.dispatcher) {
            val repository = FakeConversationRepository()
            val model = viewModel(repository)

            model.uploadFile(UploadSource.fromBytes("  report.txt  ", "hello".toByteArray()))
            runCurrent()

            assertEquals(1, filesRepository.uploadCalls.size)
            assertEquals(
                listOf("conv_1" to "I attached a file: uploads/report.txt"),
                repository.sendCalls,
            )
            val attachment = model.uiState.value.entries.single { it.kind == ChatEntryKind.ATTACHMENT }
            assertEquals(EntryState.SENT, attachment.state)
            assertEquals("uploads/report.txt", attachment.attachment?.relativePath)
            assertTrue(
                model.uiState.value.entries.none {
                    it.kind == ChatEntryKind.USER && it.body?.contains("uploads/report.txt") == true
                },
            )
        }

    @Test
    fun `failed upload verification sends no announcement and shows diagnostics`() =
        runTest(mainDispatcherRule.dispatcher) {
            val repository = FakeConversationRepository()
            filesRepository.uploadHandler = { _, _ ->
                ApiResult.Failure(
                    ApiError.UploadFailed(
                        stage = UploadStage.VERIFY_FILE,
                        host = "sandbox.example.test",
                        path = "/workspace/project/allhands/uploads/report.txt",
                        httpStatus = 404,
                        responseBody = """{"detail":"file not found"}""",
                        reason = "verification download failed",
                    ),
                )
            }
            val model = viewModel(repository)

            model.uploadFile(UploadSource.fromBytes("report.txt", "hello".toByteArray()))
            runCurrent()

            assertTrue("verification failure must not announce", repository.sendCalls.isEmpty())
            val attachment = model.uiState.value.entries.single { it.kind == ChatEntryKind.ATTACHMENT }
            assertEquals(EntryState.FAILED, attachment.state)
            val message = attachment.failureMessage.orEmpty()
            assertNull(model.uiState.value.uploadErrorMessage)
            assertTrue("host missing: $message", message.contains("sandbox.example.test"))
            assertTrue("path missing: $message", message.contains("uploads/report.txt"))
            assertTrue("status missing: $message", message.contains("404"))
            assertTrue("body missing: $message", message.contains("file not found"))
            assertTrue("session key leaked: $message", !message.contains("session-key"))
        }

    @Test
    fun `uploading the same path twice announces it once`() = runTest(mainDispatcherRule.dispatcher) {
        val repository = FakeConversationRepository()
        val model = viewModel(repository)
        val source = UploadSource.fromBytes("report.txt", "hello".toByteArray())

        model.uploadFile(source)
        runCurrent()
        model.uploadFile(source)
        runCurrent()

        assertEquals(2, filesRepository.uploadCalls.size)
        assertEquals(1, repository.sendCalls.size)
    }

    @Test
    fun `failed announcement keeps the upload and retries only the message`() =
        runTest(mainDispatcherRule.dispatcher) {
            val repository = FakeConversationRepository().apply {
                sendHandler = { _, _ -> ApiResult.Failure(ApiError.Server(503)) }
            }
            val model = viewModel(repository)

            model.uploadFile(UploadSource.fromBytes("report.txt", "hello".toByteArray()))
            runCurrent()

            assertEquals(1, filesRepository.uploadCalls.size)
            assertEquals(1, repository.sendCalls.size)
            val attachment = model.uiState.value.entries.single { it.kind == ChatEntryKind.ATTACHMENT }
            assertEquals(EntryState.UPLOADED, attachment.state)
            assertNotNull(attachment.failureMessage)
            assertNull(model.uiState.value.uploadErrorMessage)
            assertTrue(
                "the failed announcement must not become a user bubble",
                model.uiState.value.entries.none { it.kind == ChatEntryKind.USER },
            )

            repository.sendHandler = { _, _ -> ApiResult.Success(Unit) }
            model.retryAttachment(attachment.id)
            runCurrent()

            assertEquals("retry must not upload again", 1, filesRepository.uploadCalls.size)
            assertEquals(2, repository.sendCalls.size)
            assertEquals(
                EntryState.SENT,
                model.uiState.value.entries.single { it.kind == ChatEntryKind.ATTACHMENT }.state,
            )
        }

    @Test
    fun `short server echo keeps the full sent text and marks truncation`() =
        runTest(mainDispatcherRule.dispatcher) {
            val full = "a".repeat(5_000)
            val short = "a".repeat(496)
            val repository = FakeConversationRepository().apply {
                eventsHandler = { _, _ ->
                    ApiResult.Success(
                        ConversationEventPage(
                            items = listOf(
                                messageEvent("server-1", "user", short, "2026-12-26T10:00:00Z"),
                            ),
                        ),
                    )
                }
            }
            val model = viewModel(repository)

            model.sendMessage(full)
            runCurrent()

            val entry = model.uiState.value.entries.single { it.id == "server-1" }
            assertEquals(full.length, entry.body?.length)
            assertNotNull(entry.truncation)
            assertEquals(496, entry.truncation?.storedChars)
            assertEquals(5_000, entry.truncation?.fullChars)
            assertNotNull(model.uiState.value.truncationWarning)
            assertEquals(1, model.uiState.value.entries.count { it.kind == ChatEntryKind.USER })
        }

    @Test
    fun `same length echo shows no truncation warning`() = runTest(mainDispatcherRule.dispatcher) {
        val full = "a".repeat(5_000)
        val repository = FakeConversationRepository().apply {
            eventsHandler = { _, _ ->
                ApiResult.Success(
                    ConversationEventPage(
                        items = listOf(
                            messageEvent("server-1", "user", full, "2026-12-26T10:00:00Z"),
                        ),
                    ),
                )
            }
        }
        val model = viewModel(repository)

        model.sendMessage(full)
        runCurrent()

        val entry = model.uiState.value.entries.single { it.id == "server-1" }
        assertEquals(full.length, entry.body?.length)
        assertNull(entry.truncation)
        assertNull(model.uiState.value.truncationWarning)
    }

    @Test
    fun `failed attachment keeps the row and retries only on demand`() =
        runTest(mainDispatcherRule.dispatcher) {
            filesRepository.uploadHandler = { _, _ -> ApiResult.Failure(ApiError.Server(500)) }
            val model = viewModel(FakeConversationRepository())

            model.uploadFile(UploadSource.fromBytes("big.bin", "x".toByteArray()))
            runCurrent()

            val failed = model.uiState.value.entries.last()
            assertEquals(EntryState.FAILED, failed.state)
            assertNotNull(failed.failureMessage)
            assertEquals(1, filesRepository.uploadCalls.size)

            filesRepository.uploadHandler = { _, _ -> ApiResult.Success(UploadOutcome(verified = true)) }
            model.retryUpload(failed.id)
            runCurrent()

            val attachment = model.uiState.value.entries.single { it.kind == ChatEntryKind.ATTACHMENT }
            assertEquals(EntryState.SENT, attachment.state)
            assertEquals(2, filesRepository.uploadCalls.size)
        }

    @Test
    fun `new rows while scrolled up are counted and cleared when seen`() =
        runTest(mainDispatcherRule.dispatcher) {
            var page = 0
            val repository = FakeConversationRepository().apply {
                eventsHandler = { _, _ ->
                    page++
                    ApiResult.Success(ConversationEventPage(events(if (page == 1) 3 else 5)))
                }
            }
            val model = viewModel(repository)
            model.startPolling()
            runCurrent()
            assertEquals(0, model.uiState.value.newMessageCount)

            model.onAtBottomChanged(false)
            advanceTimeBy(2_000)
            runCurrent()
            model.stopPolling()

            assertEquals(2, model.uiState.value.newMessageCount)

            model.onNewMessagesSeen()
            assertEquals(0, model.uiState.value.newMessageCount)
        }

    @Test
    fun `activity is working only while the status is active and events are fresh`() =
        runTest(mainDispatcherRule.dispatcher) {
            var clock = 1_700_000_000_000L
            val repository = FakeConversationRepository().apply {
                conversationHandler = { id ->
                    ApiResult.Success(
                        com.rollinkxx.allhands.testing.conversation(id).copy(executionStatus = "running"),
                    )
                }
                eventsHandler = { _, _ ->
                    ApiResult.Success(
                        ConversationEventPage(
                            items = listOf(
                                observationEvent("o1", "ok", "2026-12-26T10:00:00Z"),
                            ),
                        ),
                    )
                }
            }
            val eventMillis = java.time.Instant.parse("2026-12-26T10:00:00Z").toEpochMilli()
            clock = eventMillis + 5_000
            val model = viewModel(repository) { clock }
            model.startPolling()
            runCurrent()
            val first = model.uiState.value.activity

            clock = eventMillis + 21_000
            advanceTimeBy(2_000)
            runCurrent()
            val second = model.uiState.value.activity
            model.stopPolling()

            assertEquals(AgentActivity.Working, first)
            assertEquals(AgentActivity.Waiting, second)
        }

    @Test
    fun `terminal execution status shows waiting even with a fresh event`() =
        runTest(mainDispatcherRule.dispatcher) {
            val repository = FakeConversationRepository().apply {
                conversationHandler = { id ->
                    ApiResult.Success(
                        com.rollinkxx.allhands.testing.conversation(id).copy(executionStatus = "finished"),
                    )
                }
                eventsHandler = { _, _ ->
                    ApiResult.Success(
                        ConversationEventPage(
                            items = listOf(
                                observationEvent("o1", "done", "2026-12-26T10:00:00Z"),
                            ),
                        ),
                    )
                }
            }
            val eventMillis = java.time.Instant.parse("2026-12-26T10:00:00Z").toEpochMilli()
            val model = viewModel(repository) { eventMillis + 1_000 }
            model.startPolling()
            runCurrent()
            model.stopPolling()

            assertEquals(AgentActivity.Waiting, model.uiState.value.activity)
            assertEquals("finished", model.uiState.value.executionStatus)
        }

    @Test
    fun `tool expand state survives a new poll`() = runTest(mainDispatcherRule.dispatcher) {
        val repository = FakeConversationRepository().apply {
            eventsHandler = { _, _ ->
                ApiResult.Success(
                    ConversationEventPage(
                        items = listOf(
                            observationEvent("t1", "a", "2026-12-26T10:00:00Z"),
                            observationEvent("t2", "b", "2026-12-26T10:00:01Z"),
                            observationEvent("t3", "c", "2026-12-26T10:00:02Z"),
                        ),
                    ),
                )
            }
        }
        val model = viewModel(repository)
        model.startPolling()
        runCurrent()
        val activityId = model.uiState.value.rows.filterIsInstance<ChatRow.ActivityBubble>().first().id

        model.toggleActivity(activityId)
        advanceTimeBy(2_000)
        runCurrent()
        model.stopPolling()

        assertTrue(model.uiState.value.expandedActivityIds.contains(activityId))
        assertTrue(
            model.uiState.value.rows.filterIsInstance<ChatRow.ActivityBubble>()
                .single { it.id == activityId }
                .expanded,
        )
    }

    @Test
    fun `a second send while one is in flight is ignored`() =
        runTest(mainDispatcherRule.dispatcher) {
            val repository = FakeConversationRepository().apply {
                sendHandler = { _, _ ->
                    kotlinx.coroutines.delay(1_000)
                    ApiResult.Success(Unit)
                }
            }
            val model = viewModel(repository)

            model.sendMessage("first")
            runCurrent()
            model.sendMessage("second")
            runCurrent()

            assertEquals("only one request may be in flight", 1, repository.sendCalls.size)
            assertEquals("first", repository.sendCalls.single().second)

            advanceTimeBy(1_000)
            runCurrent()
            assertEquals(EntryState.SENT, model.uiState.value.entries.last().state)
        }

    @Test
    fun `message over the limit is refused and never sent`() =
        runTest(mainDispatcherRule.dispatcher) {
            val repository = FakeConversationRepository()
            val model = viewModel(repository)
            val tooLong = "x".repeat(ConversationDetailViewModel.MAX_MESSAGE_LENGTH + 1)

            model.sendMessage(tooLong)
            runCurrent()

            assertTrue(repository.sendCalls.isEmpty())
            assertTrue(model.uiState.value.entries.isEmpty())
            val message = model.uiState.value.sendErrorMessage
            assertTrue("unexpected: $message", message != null && message.contains("limit"))
        }

    @Test
    fun `message exactly at the limit is sent`() = runTest(mainDispatcherRule.dispatcher) {
        val repository = FakeConversationRepository()
        val model = viewModel(repository)
        val atLimit = "y".repeat(ConversationDetailViewModel.MAX_MESSAGE_LENGTH)

        model.sendMessage(atLimit)
        runCurrent()

        assertEquals(atLimit.length, repository.sendCalls.single().second.length)
    }

    @Test
    fun `successful send reports confirmation so the composer can clear`() =
        runTest(mainDispatcherRule.dispatcher) {
            val model = viewModel(FakeConversationRepository())

            model.sendMessage("confirmed text")
            runCurrent()

            assertTrue(model.uiState.value.lastSendSucceeded)
            assertEquals("confirmed text", model.uiState.value.lastSentText)
            assertEquals(1, model.uiState.value.sendSequence)
        }

    @Test
    fun `failed send does not report confirmation`() = runTest(mainDispatcherRule.dispatcher) {
        val repository = FakeConversationRepository().apply {
            sendHandler = { _, _ -> ApiResult.Failure(ApiError.Server(503)) }
        }
        val model = viewModel(repository)

        model.sendMessage("keep this text")
        runCurrent()

        assertFalse(model.uiState.value.lastSendSucceeded)
        assertEquals("keep this text", model.uiState.value.lastSentText)
        assertEquals("keep this text", model.uiState.value.entries.last().body)
    }

    @Test
    fun `server echo shorter than the sent text raises a truncation warning`() =
        runTest(mainDispatcherRule.dispatcher) {
            val sent = "abcdefghij" + "k".repeat(40)
            val repository = FakeConversationRepository().apply {
                eventsHandler = { _, _ ->
                    ApiResult.Success(
                        ConversationEventPage(
                            items = listOf(
                                messageEvent("server-1", "user", "abcdefghij", "2026-12-26T10:00:00Z"),
                            ),
                        ),
                    )
                }
            }
            val model = viewModel(repository)

            model.sendMessage(sent)
            runCurrent()
            model.retry()
            runCurrent()

            val warning = model.uiState.value.truncationWarning
            assertTrue("unexpected: $warning", warning != null && warning.contains("10 of 50"))
        }

    @Test
    fun `a full echo does not raise a truncation warning`() =
        runTest(mainDispatcherRule.dispatcher) {
            val sent = "abcdefghij" + "k".repeat(40)
            val repository = FakeConversationRepository().apply {
                eventsHandler = { _, _ ->
                    ApiResult.Success(
                        ConversationEventPage(
                            items = listOf(
                                messageEvent("server-1", "user", sent, "2026-12-26T10:00:00Z"),
                            ),
                        ),
                    )
                }
            }
            val model = viewModel(repository)

            model.sendMessage(sent)
            runCurrent()
            model.retry()
            runCurrent()

            assertNull(model.uiState.value.truncationWarning)
        }
}
