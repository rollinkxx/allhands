package com.rollinkxx.allhands.ui.conversation

import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NoBlankMessageRowTest {
    private fun entry(id: String, kind: ChatEntryKind, body: String?) = ChatEntry(
        id = id,
        kind = kind,
        label = if (kind == ChatEntryKind.USER) "You" else "Assistant",
        body = body,
        timestamp = "2026-12-26T10:00:00Z",
        sender = if (kind == ChatEntryKind.USER) ChatSender.USER else ChatSender.AGENT,
    )

    @Test
    fun `blank messages become notices instead of empty bubbles`() {
        val rows = ChatRows.build(
            listOf(
                entry("u1", ChatEntryKind.USER, null),
                entry("a1", ChatEntryKind.ASSISTANT, ""),
                entry("u2", ChatEntryKind.USER, "real text"),
            ),
            zone = ZoneId.of("UTC"),
        )

        val messages = rows.filterIsInstance<ChatRow.Message>()
        assertTrue("no message row may have a blank body", messages.none { it.entry.body.isNullOrBlank() })
        assertEquals(listOf("u2"), messages.map { it.entry.id })

        val notices = rows.filterIsInstance<ChatRow.Notice>()
        assertEquals(listOf("blank-u1", "blank-a1"), notices.map { it.id })
        assertTrue(notices.all { it.entry.label == "pesan tanpa teks" })
    }
}
