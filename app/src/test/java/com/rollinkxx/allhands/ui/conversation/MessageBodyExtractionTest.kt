package com.rollinkxx.allhands.ui.conversation

import com.rollinkxx.allhands.data.api.model.ConversationEvent
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test

class MessageBodyExtractionTest {
    @Test
    fun `message text falls back to value content when llm message is absent`() {
        val event = ConversationEvent(
            id = "m1",
            kind = "MessageEvent",
            source = "user",
            timestamp = "2026-12-26T10:00:00Z",
            value = JsonObject(
                mapOf(
                    "content" to JsonArray(
                        listOf(JsonObject(mapOf("type" to JsonPrimitive("text"), "text" to JsonPrimitive("fallback text")))),
                    ),
                ),
            ),
        )

        assertEquals("fallback text", event.toChatEntry().body)
    }

    @Test
    fun `message text falls back to value text`() {
        val event = ConversationEvent(
            id = "m2",
            kind = "MessageEvent",
            source = "agent",
            timestamp = "2026-12-26T10:00:00Z",
            value = JsonObject(mapOf("text" to JsonPrimitive("plain text"))),
        )

        assertEquals("plain text", event.toChatEntry().body)
    }
}
