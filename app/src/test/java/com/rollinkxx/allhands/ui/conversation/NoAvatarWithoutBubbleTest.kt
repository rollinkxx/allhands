package com.rollinkxx.allhands.ui.conversation

import java.time.ZoneId
import org.junit.Assert.assertTrue
import org.junit.Test

class NoAvatarWithoutBubbleTest {
    private fun entry(id: String, kind: ChatEntryKind, body: String?) = ChatEntry(
        id = id,
        kind = kind,
        label = if (kind == ChatEntryKind.USER) "You" else "Assistant",
        body = body,
        timestamp = "2026-12-26T10:00:00Z",
        sender = if (kind == ChatEntryKind.USER) ChatSender.USER else ChatSender.AGENT,
    )

    @Test
    fun `blank agent rows never become message rows with an avatar`() {
        val rows = ChatRows.build(
            listOf(
                entry("a1", ChatEntryKind.ASSISTANT, null),
                entry("a2", ChatEntryKind.ASSISTANT, "   "),
                entry("u1", ChatEntryKind.USER, "real text"),
            ),
            zone = ZoneId.of("UTC"),
        )

        val messages = rows.filterIsInstance<ChatRow.Message>()
        assertTrue(messages.none { it.entry.body.isNullOrBlank() })
        assertTrue(messages.none { it.entry.kind == ChatEntryKind.ASSISTANT })
        assertTrue(rows.filterIsInstance<ChatRow.Notice>().any { it.id == "blank-a1" })
        assertTrue(rows.filterIsInstance<ChatRow.Notice>().any { it.id == "blank-a2" })
    }
}
