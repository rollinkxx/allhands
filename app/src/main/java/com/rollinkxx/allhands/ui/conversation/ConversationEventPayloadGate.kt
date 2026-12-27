package com.rollinkxx.allhands.ui.conversation

import com.rollinkxx.allhands.data.api.OpenHandsJson
import com.rollinkxx.allhands.data.api.model.ConversationEvent
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * Keeps internal payloads out of the timeline state. The huge agent-state event is dropped before
 * it is serialized for a size check; other internal kinds never reach the UI at all.
 */
object ConversationEventPayloadGate {
    const val MAX_EVENT_BYTES = 256L * 1024L
    const val PREVIEW_CHARS = 8 * 1024

    private val DROP_KINDS = setOf(
        "SystemPromptEvent",
        "LLMCompletionLogEvent",
        "TokenEvent",
        "StreamingDeltaEvent",
    )

    private val KEPT_STATE_KEYS = setOf("execution_status", "stats")

    fun sanitize(events: List<ConversationEvent>): List<ConversationEvent> =
        events.mapNotNull(::sanitizeOne)

    fun sanitizeOne(event: ConversationEvent): ConversationEvent? {
        if (event.kind in DROP_KINDS) return null
        if (event.kind == "ConversationStateUpdateEvent" && event.key !in KEPT_STATE_KEYS) {
            return null
        }
        val bytes = OpenHandsJson.encodeToString(ConversationEvent.serializer(), event).length.toLong()
        if (bytes <= MAX_EVENT_BYTES) return event
        return event.copy(
            value = null,
            llmMessage = null,
            action = null,
            observation = null,
            thought = emptyList(),
            payloadBytes = bytes,
            oversized = true,
            preview = buildPreview(event),
        )
    }

    private fun buildPreview(event: ConversationEvent): String {
        val text = when (event.kind) {
            "MessageEvent" -> event.llmMessage?.content
                ?.mapNotNull { it.text?.takeIf(String::isNotBlank) }
                ?.joinToString("\n")
            "ActionEvent" -> listOfNotNull(
                event.toolName,
                event.action?.string("kind"),
                event.action?.string("path"),
                event.action?.string("question"),
            ).joinToString(" · ")
            "ObservationEvent" -> event.observation?.content
                ?.mapNotNull { it.text?.takeIf(String::isNotBlank) }
                ?.joinToString("\n")
            else -> event.kind
        }.orEmpty().trim()
        return text.take(PREVIEW_CHARS)
    }

    private fun kotlinx.serialization.json.JsonObject.string(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
}
