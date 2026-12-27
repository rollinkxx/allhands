package com.rollinkxx.allhands.ui.conversation

import com.rollinkxx.allhands.data.api.model.ConversationEvent
import com.rollinkxx.allhands.data.api.model.MessageContentPart
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ConversationEventMapperTest {

    @Test
    fun `user and assistant messages map to chat entries`() {
        val user = com.rollinkxx.allhands.testing.messageEvent(
            id = "e1",
            role = "user",
            text = "Build the list screen",
            timestamp = "2026-12-26T10:00:00Z",
        ).toChatEntry()
        val assistant = com.rollinkxx.allhands.testing.messageEvent(
            id = "e2",
            role = "assistant",
            text = "On it.",
            timestamp = "2026-12-26T10:00:05Z",
        ).toChatEntry()

        assertEquals(ChatEntryKind.USER, user.kind)
        assertEquals("You", user.label)
        assertEquals("Build the list screen", user.body)
        assertEquals(ChatEntryKind.ASSISTANT, assistant.kind)
        assertEquals("Assistant", assistant.label)
        assertEquals("On it.", assistant.body)
    }

    @Test
    fun `action event maps tool name and command`() {
        val event = ConversationEvent(
            id = "e3",
            kind = "ActionEvent",
            source = "agent",
            timestamp = "2026-12-26T10:00:10Z",
            toolName = "terminal",
            action = JsonObject(mapOf("kind" to JsonPrimitive("TerminalAction"), "command" to JsonPrimitive("ls -la"))),
            thought = listOf(MessageContentPart("text", "List the files")),
        )

        val entry = event.toChatEntry()

        assertEquals(ChatEntryKind.ACTION, entry.kind)
        assertEquals("terminal", entry.label)
        assertEquals("ls -la\nList the files", entry.body)
    }

    @Test
    fun `observation event maps joined content`() {
        val entry = com.rollinkxx.allhands.testing.observationEvent(
            id = "e4",
            text = "README.md",
            timestamp = "2026-12-26T10:00:11Z",
        ).toChatEntry()

        assertEquals(ChatEntryKind.OBSERVATION, entry.kind)
        assertEquals("terminal", entry.label)
        assertEquals("README.md", entry.body)
    }

    @Test
    fun `unknown kind is safe and never exposes its value payload`() {
        val event = ConversationEvent(
            id = "e5",
            kind = "ConversationStateUpdateEvent",
            timestamp = "2026-12-26T10:00:12Z",
            value = JsonObject(mapOf("api_key" to JsonPrimitive("should-not-be-rendered"))),
        )

        val entry = event.toChatEntry()

        assertEquals(ChatEntryKind.UNKNOWN, entry.kind)
        assertEquals("ConversationStateUpdateEvent", entry.label)
        assertNull(entry.body)
    }

    @Test
    fun `merge deduplicates by id and keeps the latest payload`() {
        val original = com.rollinkxx.allhands.testing.messageEvent("e1", "assistant", "first", "2026-12-26T10:00:00Z")
        val updated = original.copy(
            llmMessage = com.rollinkxx.allhands.data.api.model.LlmMessage(
                role = "assistant",
                content = listOf(MessageContentPart("text", "final")),
            ),
        )
        val second = com.rollinkxx.allhands.testing.messageEvent("e2", "user", "next", "2026-12-26T10:00:05Z")

        val merged = mergeConversationEvents(listOf(original), listOf(updated, second))

        assertEquals(listOf("e1", "e2"), merged.map { it.id })
        assertEquals("final", merged.first().llmMessage?.content?.single()?.text)
    }

    @Test
    fun `merge never replaces a longer message with a shorter echo for the same id`() {
        val full = com.rollinkxx.allhands.testing.messageEvent(
            "e1",
            "user",
            "a".repeat(5_000),
            "2026-12-26T10:00:00Z",
        )
        val short = com.rollinkxx.allhands.testing.messageEvent(
            "e1",
            "user",
            "a".repeat(496),
            "2026-12-26T10:00:00Z",
        )

        val merged = mergeConversationEvents(listOf(full), listOf(short))

        assertEquals(5_000, merged.single().toChatEntry().body?.length)
    }

    @Test
    fun `merge sorts events chronologically even when the api returns them out of order`() {
        val later = com.rollinkxx.allhands.testing.messageEvent("e2", "user", "later", "2026-12-26T10:00:10Z")
        val earlier = com.rollinkxx.allhands.testing.messageEvent("e1", "assistant", "earlier", "2026-12-26T10:00:00Z")

        val merged = mergeConversationEvents(emptyList(), listOf(later, earlier))

        assertEquals(listOf("e1", "e2"), merged.map { it.id })
    }
}
