package com.rollinkxx.allhands.ui.conversation

import com.rollinkxx.allhands.data.api.model.ConversationEvent
import com.rollinkxx.allhands.data.api.model.LlmMessage
import com.rollinkxx.allhands.data.api.model.MessageContentPart
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ConversationEventPayloadGateTest {

    private fun event(id: String, kind: String, key: String? = null) = ConversationEvent(
        id = id,
        kind = kind,
        key = key,
        source = "agent",
        timestamp = "2026-12-26T10:00:00Z",
    )

    @Test
    fun `internal event kinds never enter state`() {
        val dropped = listOf(
            event("1", "SystemPromptEvent"),
            event("2", "LLMCompletionLogEvent"),
            event("3", "TokenEvent"),
            event("4", "StreamingDeltaEvent"),
        )

        assertTrue(ConversationEventPayloadGate.sanitize(dropped).isEmpty())
    }

    @Test
    fun `state updates keep only execution status and stats`() {
        val events = listOf(
            event("agent", "ConversationStateUpdateEvent", key = "agent"),
            event("last", "ConversationStateUpdateEvent", key = "last_user_message_id"),
            event("exec", "ConversationStateUpdateEvent", key = "execution_status"),
            event("stats", "ConversationStateUpdateEvent", key = "stats"),
        )

        assertEquals(
            listOf("exec", "stats"),
            ConversationEventPayloadGate.sanitize(events).map { it.id },
        )
    }

    @Test
    fun `the huge agent state event is dropped without keeping its value`() {
        val huge = event("agent", "ConversationStateUpdateEvent", key = "agent").copy(
            value = JsonObject(mapOf("content" to JsonPrimitive("x".repeat(1_348_646)))),
        )

        assertNull(ConversationEventPayloadGate.sanitizeOne(huge))
    }

    @Test
    fun `oversized message keeps metadata and an eight kilobyte preview`() {
        val body = "a".repeat(300 * 1024)
        val large = ConversationEvent(
            id = "large",
            kind = "MessageEvent",
            source = "agent",
            timestamp = "2026-12-26T10:00:00Z",
            llmMessage = LlmMessage(
                role = "assistant",
                content = listOf(MessageContentPart("text", body)),
            ),
        )

        val sanitized = ConversationEventPayloadGate.sanitizeOne(large)!!

        assertTrue(sanitized.oversized)
        assertTrue(sanitized.payloadBytes > ConversationEventPayloadGate.MAX_EVENT_BYTES)
        assertNull(sanitized.llmMessage)
        assertEquals(ConversationEventPayloadGate.PREVIEW_CHARS, sanitized.preview!!.length)
        assertEquals(ChatEntryKind.ASSISTANT, sanitized.toChatEntry().kind)
        assertTrue(sanitized.toChatEntry().body!!.startsWith("aaaa"))
    }

    @Test
    fun `oversized action preview never includes the full command`() {
        val large = ConversationEvent(
            id = "large-action",
            kind = "ActionEvent",
            source = "agent",
            timestamp = "2026-12-26T10:00:00Z",
            toolName = "terminal",
            action = JsonObject(
                mapOf(
                    "kind" to JsonPrimitive("TerminalAction"),
                    "command" to JsonPrimitive("secret ".repeat(50_000)),
                    "path" to JsonPrimitive("/workspace/project/allhands"),
                ),
            ),
        )

        val sanitized = ConversationEventPayloadGate.sanitizeOne(large)!!

        assertTrue(sanitized.oversized)
        assertEquals("terminal · TerminalAction · /workspace/project/allhands", sanitized.preview)
        assertNull(sanitized.action)
    }
}
