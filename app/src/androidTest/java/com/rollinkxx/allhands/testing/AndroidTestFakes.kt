package com.rollinkxx.allhands.testing

import com.rollinkxx.allhands.data.api.ApiResult
import com.rollinkxx.allhands.data.api.model.AppConversation
import com.rollinkxx.allhands.data.api.model.AppConversationPage
import com.rollinkxx.allhands.data.api.model.ConversationEvent
import com.rollinkxx.allhands.data.api.model.ConversationEventPage
import com.rollinkxx.allhands.data.api.model.LlmMessage
import com.rollinkxx.allhands.data.api.model.MessageContentPart
import com.rollinkxx.allhands.data.api.model.Observation
import com.rollinkxx.allhands.data.repository.ConversationRepository
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

class FakeConversationRepository : ConversationRepository {
    var searchResult: ApiResult<AppConversationPage> = ApiResult.Success(AppConversationPage())
    var eventsResult: ApiResult<ConversationEventPage> = ApiResult.Success(ConversationEventPage())
    var sendResult: ApiResult<Unit> = ApiResult.Success(Unit)

    val sendCalls = mutableListOf<Pair<String, String>>()

    override suspend fun searchConversations(
        titleQuery: String?,
        pageId: String?,
        limit: Int,
    ): ApiResult<AppConversationPage> = searchResult

    override suspend fun loadEvents(
        conversationId: String,
        limit: Int,
    ): ApiResult<ConversationEventPage> = eventsResult

    override suspend fun sendMessage(conversationId: String, text: String): ApiResult<Unit> {
        sendCalls += conversationId to text
        return sendResult
    }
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
    kind = "ConversationStateUpdateEvent",
    source = "environment",
    timestamp = "2026-12-26T10:00:12Z",
    value = JsonObject(mapOf("api_key" to JsonPrimitive("never-rendered"))),
)
