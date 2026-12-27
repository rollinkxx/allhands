package com.rollinkxx.allhands.ui.conversation

import com.rollinkxx.allhands.data.api.model.ConversationEvent
import com.rollinkxx.allhands.data.api.model.MessageContentPart
import com.rollinkxx.allhands.data.api.model.Observation
import com.rollinkxx.allhands.data.api.model.ResponsesReasoningItem
import com.rollinkxx.allhands.data.api.model.ThinkingBlock
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

fun actionEvent(
    id: String,
    actionId: String? = "a-$id",
    toolName: String? = "terminal",
    summary: String? = null,
    timestamp: String = "2026-12-26T10:00:00Z",
    command: String = "ls",
    reasoningContent: String? = null,
    thought: List<MessageContentPart> = emptyList(),
    thinkingBlocks: List<ThinkingBlock> = emptyList(),
    responsesReasoningItem: ResponsesReasoningItem? = null,
    securityRisk: String? = null,
    criticResult: String? = null,
): ConversationEvent = ConversationEvent(
    id = id,
    kind = "ActionEvent",
    source = "agent",
    timestamp = timestamp,
    actionId = actionId,
    toolName = toolName,
    summary = summary,
    action = JsonObject(
        mapOf(
            "kind" to JsonPrimitive("ExecuteBash"),
            "command" to JsonPrimitive(command),
        ),
    ),
    reasoningContent = reasoningContent,
    thought = thought,
    thinkingBlocks = thinkingBlocks,
    responsesReasoningItem = responsesReasoningItem,
    securityRisk = securityRisk?.let(::JsonPrimitive),
    criticResult = criticResult?.let(::JsonPrimitive),
)

fun observationEvent(
    id: String,
    actionId: String? = "a-$id",
    text: String = "ok",
    timestamp: String = "2026-12-26T10:00:01Z",
    success: Boolean? = true,
    exitCode: Int? = 0,
): ConversationEvent = ConversationEvent(
    id = id,
    kind = "ObservationEvent",
    source = "environment",
    timestamp = timestamp,
    actionId = actionId,
    toolName = "terminal",
    observation = Observation(
        content = listOf(MessageContentPart("text", text)),
        success = success,
        exitCode = exitCode,
    ),
)

fun securityEvent(id: String, actionId: String, risk: String): ConversationEvent = ConversationEvent(
    id = id,
    kind = "SecurityAnalysisEvent",
    source = "environment",
    timestamp = "2026-12-26T10:00:00Z",
    value = JsonObject(
        mapOf(
            "risks" to JsonObject(mapOf(actionId to JsonPrimitive(risk))),
        ),
    ),
)

fun rejectEvent(id: String, actionId: String): ConversationEvent = ConversationEvent(
    id = id,
    kind = "UserRejectObservation",
    source = "user",
    timestamp = "2026-12-26T10:00:02Z",
    actionId = actionId,
)

fun agentErrorEvent(id: String, actionId: String, cancelled: Boolean): ConversationEvent = ConversationEvent(
    id = id,
    kind = "AgentErrorEvent",
    source = "agent",
    timestamp = "2026-12-26T10:00:02Z",
    actionId = actionId,
    cancelled = cancelled,
    error = JsonPrimitive("boom"),
)

fun hiddenEvent(id: String, kind: String): ConversationEvent = ConversationEvent(
    id = id,
    kind = kind,
    source = "environment",
    timestamp = "2026-12-26T10:00:00Z",
    value = JsonObject(mapOf("secret" to JsonPrimitive("never-rendered"))),
)
