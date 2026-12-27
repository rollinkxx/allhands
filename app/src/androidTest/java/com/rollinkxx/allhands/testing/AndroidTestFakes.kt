package com.rollinkxx.allhands.testing

import com.rollinkxx.allhands.data.api.ApiResult
import com.rollinkxx.allhands.data.api.model.AppConversation
import com.rollinkxx.allhands.data.api.model.AppConversationPage
import com.rollinkxx.allhands.data.api.model.AppConversationStartTask
import com.rollinkxx.allhands.data.api.model.ConversationEvent
import com.rollinkxx.allhands.data.api.model.ConversationEventPage
import com.rollinkxx.allhands.data.api.model.LlmMessage
import com.rollinkxx.allhands.data.api.model.MessageContentPart
import com.rollinkxx.allhands.data.api.model.Observation
import com.rollinkxx.allhands.data.repository.ConversationCreationRepository
import com.rollinkxx.allhands.data.repository.ConversationFilesRepository
import com.rollinkxx.allhands.data.repository.ConversationRepository
import com.rollinkxx.allhands.data.repository.StartConversationInput
import com.rollinkxx.allhands.data.upload.UploadOutcome
import com.rollinkxx.allhands.data.upload.UploadProgress
import com.rollinkxx.allhands.data.upload.UploadSource
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

class FakeConversationRepository : ConversationRepository {
    var searchResult: ApiResult<AppConversationPage> = ApiResult.Success(AppConversationPage())
    var eventsResult: ApiResult<ConversationEventPage> = ApiResult.Success(ConversationEventPage())
    var eventsHandler: suspend (String, Int) -> ApiResult<ConversationEventPage> = { _, _ -> eventsResult }
    var sendResult: ApiResult<Unit> = ApiResult.Success(Unit)

    val sendCalls = mutableListOf<Pair<String, String>>()

    override suspend fun searchConversations(
        titleQuery: String?,
        pageId: String?,
        limit: Int,
        updatedAfter: String?,
    ): ApiResult<AppConversationPage> = searchResult

    override suspend fun loadEvents(
        conversationId: String,
        limit: Int,
        pageId: String?,
    ): ApiResult<ConversationEventPage> = eventsHandler(conversationId, limit)

    override suspend fun getConversation(conversationId: String): ApiResult<AppConversation> =
        ApiResult.Success(conversation(conversationId, "Build the Android app"))

    override suspend fun sendMessage(conversationId: String, text: String): ApiResult<Unit> {
        sendCalls += conversationId to text
        return sendResult
    }

    override suspend fun deleteConversation(conversationId: String): ApiResult<Unit> =
        ApiResult.Success(Unit)

    override suspend fun renameConversation(conversationId: String, title: String): ApiResult<Unit> =
        ApiResult.Success(Unit)
}

fun conversation(id: String, title: String) = AppConversation(
    id = id,
    title = title,
    selectedRepository = "rollinkxx/allhands",
    selectedBranch = "feat/android-greenfield",
    sandboxStatus = "RUNNING",
    executionStatus = "idle",
    updatedAt = "2026-12-26T10:00:00Z",
)

fun userMessage(id: String, text: String) = ConversationEvent(
    id = id,
    kind = "MessageEvent",
    source = "user",
    timestamp = "2026-12-26T10:00:00Z",
    llmMessage = LlmMessage("user", listOf(MessageContentPart("text", text))),
)

fun assistantMessage(id: String, text: String) = ConversationEvent(
    id = id,
    kind = "MessageEvent",
    source = "agent",
    timestamp = "2026-12-26T10:00:05Z",
    llmMessage = LlmMessage("assistant", listOf(MessageContentPart("text", text))),
)

fun actionEvent(id: String, command: String) = ConversationEvent(
    id = id,
    kind = "ActionEvent",
    source = "agent",
    timestamp = "2026-12-26T10:00:10Z",
    toolName = "terminal",
    action = JsonObject(
        mapOf("kind" to JsonPrimitive("TerminalAction"), "command" to JsonPrimitive(command)),
    ),
)

fun observationEvent(id: String, text: String) = ConversationEvent(
    id = id,
    kind = "ObservationEvent",
    source = "environment",
    timestamp = "2026-12-26T10:00:11Z",
    toolName = "terminal",
    observation = Observation(listOf(MessageContentPart("text", text))),
)

fun unknownEvent(id: String) = ConversationEvent(
    id = id,
    kind = "FutureUnknownEvent",
    source = "environment",
    timestamp = "2026-12-26T10:00:12Z",
    value = JsonObject(mapOf("api_key" to JsonPrimitive("never-rendered"))),
)

class FakeConversationFilesRepository : ConversationFilesRepository {
    var uploadResult: ApiResult<UploadOutcome> = ApiResult.Success(UploadOutcome(verified = true))
    val uploadCalls = mutableListOf<Pair<String, UploadSource>>()

    override suspend fun uploadFile(
        conversationId: String,
        source: UploadSource,
        onProgress: (UploadProgress) -> Unit,
    ): ApiResult<UploadOutcome> {
        uploadCalls += conversationId to source
        return uploadResult
    }

    override suspend fun downloadFile(conversationId: String, relativePath: String): ApiResult<ByteArray> =
        ApiResult.Success(ByteArray(0))
}

class FakeConversationCreationRepository : ConversationCreationRepository {
    var startResult: ApiResult<AppConversationStartTask> =
        ApiResult.Success(AppConversationStartTask(id = "task_1", status = "WORKING"))
    var pollResult: ApiResult<AppConversationStartTask?> = ApiResult.Success(null)

    val startCalls = mutableListOf<StartConversationInput>()
    val startTaskCalls = mutableListOf<String>()

    override suspend fun startConversation(
        input: StartConversationInput,
    ): ApiResult<AppConversationStartTask> {
        startCalls += input
        return startResult
    }

    override suspend fun startTask(startTaskId: String): ApiResult<AppConversationStartTask?> {
        startTaskCalls += startTaskId
        return pollResult
    }
}
