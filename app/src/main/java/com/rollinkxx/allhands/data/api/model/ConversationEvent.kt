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
    @Transient val payloadBytes: Long = 0L,
    @Transient val oversized: Boolean = false,
    @Transient val preview: String? = null,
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
)

@Serializable
data class ConversationEventPage(
    val items: List<ConversationEvent> = emptyList(),
    @SerialName("next_page_id") val nextPageId: String? = null,
)
