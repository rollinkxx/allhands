package com.rollinkxx.allhands.ui.conversation

import com.rollinkxx.allhands.ui.theme.DarkPalette
import com.rollinkxx.allhands.ui.theme.LightPalette
import java.time.ZoneId
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MessageAlwaysInBubbleTest {
    private fun message(id: String, kind: ChatEntryKind, body: String) = ChatEntry(
        id = id,
        kind = kind,
        label = if (kind == ChatEntryKind.USER) "You" else "Assistant",
        body = body,
        timestamp = "2026-12-26T10:00:00Z",
        sender = if (kind == ChatEntryKind.USER) ChatSender.USER else ChatSender.AGENT,
    )

    @Test
    fun `message bubbles use a background different from the screen`() {
        assertNotEquals(LightPalette.background, LightPalette.userBubble)
        assertNotEquals(LightPalette.background, LightPalette.assistantCard)
        assertNotEquals(DarkPalette.background, DarkPalette.userBubble)
        assertNotEquals(DarkPalette.background, DarkPalette.assistantCard)
    }

    @Test
    fun `user and assistant messages become message rows with text`() {
        val rows = ChatRows.build(
            listOf(
                message("u1", ChatEntryKind.USER, "hello"),
                message("a1", ChatEntryKind.ASSISTANT, "hi"),
            ),
            zone = ZoneId.of("UTC"),
        )

        val messages = rows.filterIsInstance<ChatRow.Message>()
        assertTrue(messages.any { it.entry.id == "u1" && it.entry.body == "hello" })
        assertTrue(messages.any { it.entry.id == "a1" && it.entry.body == "hi" })
    }
}
