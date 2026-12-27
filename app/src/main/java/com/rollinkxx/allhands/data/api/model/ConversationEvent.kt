package com.rollinkxx.allhands.data.api.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

@Serializable
data class ConversationEvent(
    val id: String,
    val key: String? = null,
    val kind: String? = null,
    val source: String? = null,
    val timestamp: String? = null,
    val value: JsonElement? = null,
    @SerialName("llm_message") val llmMessage: LlmMessage? = null,
    val action: JsonObject? = null,
    val observation: Observation? = null,
    val thought: List<MessageContentPart> = emptyList(),
    @SerialName("tool_name") val toolName: String? = null,
    @SerialName("reasoning_content") val reasoningContent: String? = null,
    @SerialName("thinking_blocks") val thinkingBlocks: List<ThinkingBlock> = emptyList(),
    @SerialName("responses_reasoning_item") val responsesReasoningItem: ResponsesReasoningItem? = null,
    val summary: String? = null,
    @SerialName("security_risk") val securityRisk: JsonElement? = null,
    @SerialName("critic_result") val criticResult: JsonElement? = null,
    @SerialName("action_id") val actionId: String? = null,
    @SerialName("tool_call_id") val toolCallId: String? = null,
    val cancelled: Boolean? = null,
    val error: JsonElement? = null,
    @Transient val payloadBytes: Long = 0L,
    @Transient val oversized: Boolean = false,
    @Transient val preview: String? = null,
)

@Serializable
data class ThinkingBlock(
    val type: String? = null,
    val thinking: String? = null,
    val redacted: Boolean? = null,
    val data: String? = null,
    val signature: String? = null,
    val encrypted: Boolean? = null,
    @SerialName("encrypted_content") val encryptedContent: String? = null,
)

@Serializable
data class ResponsesReasoningItem(
    val summary: List<MessageContentPart> = emptyList(),
    val content: List<MessageContentPart> = emptyList(),
    @SerialName("encrypted_content") val encryptedContent: String? = null,
)

@Serializable
data class LlmMessage(
    val role: String? = null,
    val content: List<MessageContentPart> = emptyList(),
)

@Serializable
data class MessageContentPart(
    val type: String? = null,
    val text: String? = null,
)

@Serializable
data class Observation(
    val content: List<MessageContentPart> = emptyList(),
    val success: Boolean? = null,
    @SerialName("exit_code") val exitCode: Int? = null,
    val error: Boolean? = null,
)

@Serializable
data class ConversationEventPage(
    val items: List<ConversationEvent> = emptyList(),
    @SerialName("next_page_id") val nextPageId: String? = null,
)
