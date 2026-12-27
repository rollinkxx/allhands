package com.rollinkxx.allhands.ui.conversation

import com.rollinkxx.allhands.data.api.OpenHandsJson
import com.rollinkxx.allhands.data.api.model.ConversationEventPage
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RealConversationFixtureTest {
    private fun page(name: String): ConversationEventPage {
        val stream = javaClass.getResourceAsStream("/fixtures/$name")
            ?: error("missing fixture $name")
        return stream.use { OpenHandsJson.decodeFromString(ConversationEventPage.serializer(), it.readBytes().decodeToString()) }
    }

    @Test
    fun `real conversation produces user and assistant bubbles with text`() {
        val events = page("events_slice100.json").items.asReversed()
        val entries = TimelineBuilder.build(events)
        val rows = ChatRows.build(entries, zone = ZoneId.of("UTC"))
        val messages = rows.filterIsInstance<ChatRow.Message>()
        val users = messages.filter { it.entry.kind == ChatEntryKind.USER }
        val assistants = messages.filter { it.entry.kind == ChatEntryKind.ASSISTANT }
        assertTrue("expected a user bubble, got ${messages.map { it.entry.kind }}", users.isNotEmpty())
        assertTrue("expected an assistant bubble", assistants.isNotEmpty())
        assertTrue("user body must not be blank", users.any { !it.entry.body.isNullOrBlank() })
        assertTrue("assistant body must not be blank", assistants.any { !it.entry.body.isNullOrBlank() })
        assertEquals(3, messages.size)
    }
}
