package com.rollinkxx.allhands.data.api.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

@Serializable
data class ConversationEvent(
    val id: String,
    val key: String? = null,
    val kind: String? = null,
    val source: String? = null,
    val timestamp: String? = null,
    val value: JsonElement? = null,
)

@Serializable
data class ConversationEventPage(
    val items: List<ConversationEvent> = emptyList(),
    @SerialName("next_page_id") val nextPageId: String? = null,
)
