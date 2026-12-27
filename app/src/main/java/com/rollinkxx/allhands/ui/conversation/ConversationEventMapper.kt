package com.rollinkxx.allhands.ui.conversation

import com.rollinkxx.allhands.data.api.model.ConversationEvent
import com.rollinkxx.allhands.data.api.model.MessageContentPart
import java.time.Instant
import java.time.OffsetDateTime
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

enum class ChatEntryKind {
    USER,
    ASSISTANT,
    STEP,
    ATTACHMENT,
    NOTICE,
    UNKNOWN_GROUP,
    ACTION,
    OBSERVATION,
    UNKNOWN,
}

/** Who produced an entry. Only messages group; tools and meta rows never do. */
enum class ChatSender { USER, AGENT, SYSTEM }

enum class EntryState {
    PENDING,
    SENT,
    UPLOADING,
    UPLOADED,
    UPLOADED_UNVERIFIED,
    CANCELLED,
    FAILED,
}

data class AttachmentInfo(
    val fileName: String,
    val sizeBytes: Long,
    val relativePath: String? = null,
    val sourceAvailable: Boolean = true,
    val contentType: String? = null,
    val localUri: String? = null,
)

/** A server echo that is shorter than the text the user sent. [body] keeps the full text. */
data class ServerTruncation(
    val storedChars: Int,
    val fullChars: Int,
)

/**
 * One rendered chat entry. [body] is the raw text; presentation limits (2000 chars for tool
 * bodies, 200 for compact lines) live in [ChatTextLimits] and are applied by the UI.
 */
data class ChatEntry(
    val id: String,
    val kind: ChatEntryKind,
    val label: String,
    val body: String?,
    val timestamp: String?,
    val sender: ChatSender? = null,
    val state: EntryState = EntryState.SENT,
    val attachment: AttachmentInfo? = null,
    val failureMessage: String? = null,
    val truncation: ServerTruncation? = null,
    val step: StepInfo? = null,
    val unknownGroup: UnknownGroupInfo? = null,
)

/**
 * Merges events from consecutive polls: deduplicates by id, keeps a stable chronological order,
 * and drops nothing else. For message ids the longer text wins, so a short echo never replaces
 * text the user already saw. Sorting is stable so equal or missing timestamps retain insertion
 * order.
 */
fun mergeConversationEvents(
    existing: List<ConversationEvent>,
    incoming: List<ConversationEvent>,
): List<ConversationEvent> {
    val byId = LinkedHashMap<String, ConversationEvent>()
    for (event in existing) byId[event.id] = event
    for (event in incoming) {
        byId[event.id] = keepLongerMessageText(byId[event.id], event)
    }

    val chronological = Comparator<ConversationEvent> { left, right ->
        val leftTime = parseEventInstant(left.timestamp)
        val rightTime = parseEventInstant(right.timestamp)
        when {
            leftTime == null && rightTime == null -> 0
            leftTime == null -> 1
            rightTime == null -> -1
            else -> leftTime.compareTo(rightTime)
        }
    }
    return byId.values.sortedWith(chronological)
}

private fun keepLongerMessageText(
    existing: ConversationEvent?,
    incoming: ConversationEvent,
): ConversationEvent {
    if (existing == null) return incoming
    val existingEntry = existing.toChatEntry()
    val incomingEntry = incoming.toChatEntry()
    val messageKinds = setOf(ChatEntryKind.USER, ChatEntryKind.ASSISTANT)
    if (existingEntry.kind !in messageKinds || incomingEntry.kind !in messageKinds) return incoming
    val existingLength = existingEntry.body?.length ?: 0
    val incomingLength = incomingEntry.body?.length ?: 0
    return if (incomingLength < existingLength) existing else incoming
}

fun List<ConversationEvent>.toChatEntries(): List<ChatEntry> = map { it.toChatEntry() }

/** Stable chronological order for server rows, optimistic rows, and local attachments. */
internal fun orderTimelineEntries(entries: List<ChatEntry>): List<ChatEntry> =
    entries.sortedBy { parseEventInstant(it.timestamp)?.toEpochMilli() ?: Long.MAX_VALUE }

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
        sender = ChatSender.SYSTEM,
    )
}

private fun ConversationEvent.messageEntry(): ChatEntry {
    val role = llmMessage?.role
    val text = messageText()
    return when (role) {
        "user" -> ChatEntry(
            id = id,
            kind = ChatEntryKind.USER,
            label = "You",
            body = text,
            timestamp = timestamp,
            sender = ChatSender.USER,
        )

        "assistant" -> ChatEntry(
            id = id,
            kind = ChatEntryKind.ASSISTANT,
            label = "Assistant",
            body = text,
            timestamp = timestamp,
            sender = ChatSender.AGENT,
        )

        else -> ChatEntry(
            id = id,
            kind = ChatEntryKind.ASSISTANT,
            label = role?.replaceFirstChar { it.uppercase() }?.takeIf { it.isNotBlank() } ?: "Message",
            body = text,
            timestamp = timestamp,
            sender = ChatSender.AGENT,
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
    ).joinToString("\n").ifBlank { preview.orEmpty() }.ifBlank { null }
    return ChatEntry(
        id = id,
        kind = ChatEntryKind.ACTION,
        label = toolName?.takeIf { it.isNotBlank() } ?: actionKind ?: "Action",
        body = body,
        timestamp = timestamp,
        sender = ChatSender.AGENT,
    )
}

private fun ConversationEvent.observationEntry(): ChatEntry = ChatEntry(
    id = id,
    kind = ChatEntryKind.OBSERVATION,
    label = toolName?.takeIf { it.isNotBlank() } ?: "Observation",
    body = observation?.content?.joinedText() ?: preview?.takeIf { it.isNotBlank() },
    timestamp = timestamp,
    sender = ChatSender.SYSTEM,
)

private fun ConversationEvent.messageText(): String? {
    llmMessage?.content?.joinedText()?.let { return it }
    preview?.takeIf { it.isNotBlank() }?.let { return it }
    val root = value as? JsonObject ?: return null
    val content = root["content"]
    if (content is JsonArray) {
        val text = content.mapNotNull { part ->
            ((part as? JsonObject)?.get("text") as? JsonPrimitive)?.contentOrNull
        }.filter { it.isNotBlank() }.joinToString("\n")
        if (text.isNotBlank()) return text
    }
    return (root["text"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
        ?: (root["message"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
}

private fun List<MessageContentPart>.joinedText(): String? =
    mapNotNull { part -> part.text?.takeIf { it.isNotBlank() } }
        .joinToString("\n")
        .ifBlank { null }

private fun kotlinx.serialization.json.JsonObject.string(key: String): String? =
    (this[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }

fun parseEventInstant(timestamp: String?): Instant? = timestamp?.let {
    runCatching { OffsetDateTime.parse(it).toInstant() }.getOrNull()
}
