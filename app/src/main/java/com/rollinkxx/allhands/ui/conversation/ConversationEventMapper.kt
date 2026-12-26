package com.rollinkxx.allhands.ui.conversation

import com.rollinkxx.allhands.data.api.model.ConversationEvent
import com.rollinkxx.allhands.data.api.model.MessageContentPart
import java.time.OffsetDateTime
import java.time.Instant
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

enum class ChatEntryKind { USER, ASSISTANT, ACTION, OBSERVATION, UNKNOWN }

data class ChatEntry(
    val id: String,
    val kind: ChatEntryKind,
    val label: String,
    val body: String?,
    val timestamp: String?,
)

/**
 * Merges events from consecutive polls: deduplicates by id (last content wins), keeps a stable
 * chronological order, and drops nothing else. Sorting is stable so equal or missing timestamps
 * retain insertion order.
 */
fun mergeConversationEvents(
    existing: List<ConversationEvent>,
    incoming: List<ConversationEvent>,
): List<ConversationEvent> {
    val byId = LinkedHashMap<String, ConversationEvent>()
    for (event in existing) byId[event.id] = event
    for (event in incoming) byId[event.id] = event

    val chronological = Comparator<ConversationEvent> { left, right ->
        val leftTime = parseInstant(left.timestamp)
        val rightTime = parseInstant(right.timestamp)
        when {
            leftTime == null && rightTime == null -> 0
            leftTime == null -> 1
            rightTime == null -> -1
            else -> leftTime.compareTo(rightTime)
        }
    }
    return byId.values.sortedWith(chronological)
}

fun List<ConversationEvent>.toChatEntries(): List<ChatEntry> = map { it.toChatEntry() }

fun ConversationEvent.toChatEntry(): ChatEntry = when (kind) {
    "MessageEvent" -> messageEntry()
    "ActionEvent" -> actionEntry()
    "ObservationEvent" -> observationEntry()
    else -> ChatEntry(
        id = id,
        kind = ChatEntryKind.UNKNOWN,
        label = kind?.takeIf { it.isNotBlank() } ?: "Event",
        // Unknown kinds can carry opaque state payloads; do not surface their values.
        body = null,
        timestamp = timestamp,
    )
}

private fun ConversationEvent.messageEntry(): ChatEntry {
    val role = llmMessage?.role
    val text = llmMessage?.content?.joinedText()
    return when (role) {
        "user" -> ChatEntry(id, ChatEntryKind.USER, "You", text, timestamp)
        "assistant" -> ChatEntry(id, ChatEntryKind.ASSISTANT, "Assistant", text, timestamp)
        else -> ChatEntry(
            id,
            ChatEntryKind.ASSISTANT,
            role?.replaceFirstChar { it.uppercase() }?.takeIf { it.isNotBlank() } ?: "Message",
            text,
            timestamp,
        )
    }
}

private fun ConversationEvent.actionEntry(): ChatEntry {
    val actionKind = action?.string("kind")
    val command = action?.string("command")
    val path = action?.string("path")
    val detail = command ?: path?.let { "path: $it" }
    val thought = thought.joinedText()
    val body = listOfNotNull(
        detail?.takeIf { it.isNotBlank() },
        thought?.takeIf { it.isNotBlank() },
    ).joinToString("\n").ifBlank { null }
    return ChatEntry(
        id = id,
        kind = ChatEntryKind.ACTION,
        label = toolName?.takeIf { it.isNotBlank() } ?: actionKind ?: "Action",
        body = body,
        timestamp = timestamp,
    )
}

private fun ConversationEvent.observationEntry(): ChatEntry = ChatEntry(
    id = id,
    kind = ChatEntryKind.OBSERVATION,
    label = toolName?.takeIf { it.isNotBlank() } ?: "Observation",
    body = observation?.content?.joinedText(),
    timestamp = timestamp,
)

private fun List<MessageContentPart>.joinedText(): String? =
    mapNotNull { it.text?.takeIf { text -> text.isNotBlank() } }
        .joinToString("\n")
        .ifBlank { null }

private fun kotlinx.serialization.json.JsonObject.string(key: String): String? =
    (this[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }

private fun parseInstant(timestamp: String?): Instant? = timestamp?.let {
    runCatching { OffsetDateTime.parse(it).toInstant() }.getOrNull()
}
