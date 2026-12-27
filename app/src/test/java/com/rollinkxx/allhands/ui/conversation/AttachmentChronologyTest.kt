package com.rollinkxx.allhands.ui.conversation

import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class AttachmentChronologyTest {
    private fun message(id: String, body: String, timestamp: String) = ChatEntry(
        id = id,
        kind = ChatEntryKind.USER,
        label = "You",
        body = body,
        timestamp = timestamp,
        sender = ChatSender.USER,
    )

    private fun attachment(id: String, timestamp: String) = ChatEntry(
        id = id,
        kind = ChatEntryKind.ATTACHMENT,
        label = "Attachment",
        body = null,
        timestamp = timestamp,
        sender = ChatSender.USER,
        attachment = AttachmentInfo(
            fileName = "$id.jpg",
            sizeBytes = 1024,
            relativePath = "uploads/$id.jpg",
            contentType = "image/jpeg",
        ),
    )

    @Test
    fun `older attachment stays above newer messages`() {
        val ordered = orderTimelineEntries(
            listOf(
                message("m2", "newer", "2026-12-26T11:00:00Z"),
                message("m1", "older", "2026-12-26T10:00:00Z"),
                attachment("a1", "2026-12-26T09:00:00Z"),
            ),
        )

        assertEquals(listOf("a1", "m1", "m2"), ordered.map { it.id })
        val rows = ChatRows.build(ordered, zone = ZoneId.of("UTC"))
            .filter { it is ChatRow.Attachment || it is ChatRow.Message }
        assertEquals(listOf("a1", "m1", "m2"), rows.map { it.id })
    }

    @Test
    fun `newest attachment stays at the bottom`() {
        val ordered = orderTimelineEntries(
            listOf(
                attachment("a2", "2026-12-26T12:00:00Z"),
                message("m1", "older", "2026-12-26T10:00:00Z"),
            ),
        )

        assertEquals(listOf("m1", "a2"), ordered.map { it.id })
        val rows = ChatRows.build(ordered, zone = ZoneId.of("UTC"))
            .filter { it is ChatRow.Attachment || it is ChatRow.Message }
        assertEquals("a2", rows.last().id)
    }
}
