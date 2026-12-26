package com.rollinkxx.allhands.ui.conversation

import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatRowsTest {

    private val zone: ZoneId = ZoneId.of("UTC")

    private fun message(id: String, sender: ChatSender, timestamp: String): ChatEntry = ChatEntry(
        id = id,
        kind = if (sender == ChatSender.USER) ChatEntryKind.USER else ChatEntryKind.ASSISTANT,
        label = if (sender == ChatSender.USER) "You" else "Assistant",
        body = "body-$id",
        timestamp = timestamp,
        sender = sender,
    )

    private fun tool(id: String, timestamp: String): ChatEntry = ChatEntry(
        id = id,
        kind = ChatEntryKind.ACTION,
        label = "terminal",
        body = "cmd-$id",
        timestamp = timestamp,
    )

    @Test
    fun `same sender within five minutes shares one header`() {
        val rows = ChatRows.build(
            listOf(
                message("m1", ChatSender.USER, "2026-12-26T10:00:00Z"),
                message("m2", ChatSender.USER, "2026-12-26T10:02:00Z"),
                message("m3", ChatSender.USER, "2026-12-26T10:04:59Z"),
            ),
            zone = zone,
        )
        val messages = rows.filterIsInstance<ChatRow.Message>()
        assertEquals(3, messages.size)
        assertEquals(listOf(true, false, false), messages.map { it.showHeader })
        assertEquals(listOf(false, false, true), messages.map { it.isLastOfGroup })
    }

    @Test
    fun `same sender more than five minutes apart starts a new header`() {
        val rows = ChatRows.build(
            listOf(
                message("m1", ChatSender.USER, "2026-12-26T10:00:00Z"),
                message("m2", ChatSender.USER, "2026-12-26T10:05:01Z"),
            ),
            zone = zone,
        )
        val messages = rows.filterIsInstance<ChatRow.Message>()
        assertEquals(listOf(true, true), messages.map { it.showHeader })
        assertEquals(listOf(true, true), messages.map { it.isLastOfGroup })
    }

    @Test
    fun `different sender always starts a new header`() {
        val rows = ChatRows.build(
            listOf(
                message("m1", ChatSender.USER, "2026-12-26T10:00:00Z"),
                message("m2", ChatSender.AGENT, "2026-12-26T10:00:10Z"),
            ),
            zone = zone,
        )
        val messages = rows.filterIsInstance<ChatRow.Message>()
        assertEquals(listOf(true, true), messages.map { it.showHeader })
    }

    @Test
    fun `day separator appears when the calendar day changes`() {
        val rows = ChatRows.build(
            listOf(
                message("m1", ChatSender.USER, "2026-12-25T23:59:00Z"),
                message("m2", ChatSender.AGENT, "2026-12-26T00:01:00Z"),
            ),
            zone = zone,
        )
        val days = rows.filterIsInstance<ChatRow.Day>()
        assertEquals(2, days.size)
        assertEquals(ChatRows.dayId(rows.filterIsInstance<ChatRow.Day>().first().epochDay), days.first().id)
    }

    @Test
    fun `three consecutive tools collapse into one group`() {
        val entries = listOf(
            tool("t1", "2026-12-26T10:00:00Z"),
            tool("t2", "2026-12-26T10:00:01Z"),
            tool("t3", "2026-12-26T10:00:02Z"),
        )
        val rows = ChatRows.build(entries, zone = zone)
        val group = rows.filterIsInstance<ChatRow.ToolGroup>().single()
        assertEquals(ChatRows.toolGroupId("t1"), group.id)
        assertEquals(listOf("t1", "t2", "t3"), group.entries.map { it.id })
        assertFalse(group.expanded)
        assertTrue(rows.filterIsInstance<ChatRow.Tool>().isEmpty())
    }

    @Test
    fun `two consecutive tools stay individual rails`() {
        val rows = ChatRows.build(
            listOf(
                tool("t1", "2026-12-26T10:00:00Z"),
                tool("t2", "2026-12-26T10:00:01Z"),
            ),
            zone = zone,
        )
        assertTrue(rows.filterIsInstance<ChatRow.ToolGroup>().isEmpty())
        assertEquals(listOf("t1", "t2"), rows.filterIsInstance<ChatRow.Tool>().map { it.entry.id })
    }

    @Test
    fun `group expansion is keyed by id not by position`() {
        val before = listOf(
            tool("t1", "2026-12-26T10:00:00Z"),
            tool("t2", "2026-12-26T10:00:01Z"),
            tool("t3", "2026-12-26T10:00:02Z"),
        )
        val expandedId = ChatRows.toolGroupId("t1")
        val expanded = ChatRows.build(before, expandedGroupIds = setOf(expandedId), zone = zone)
        assertTrue(expanded.filterIsInstance<ChatRow.ToolGroup>().single().expanded)

        // A new event prepended must not steal the expansion from the same group.
        val after = listOf(message("m0", ChatSender.USER, "2026-12-26T09:59:00Z")) + before
        val stillExpanded = ChatRows.build(after, expandedGroupIds = setOf(expandedId), zone = zone)
        val group = stillExpanded.filterIsInstance<ChatRow.ToolGroup>().single()
        assertEquals(expandedId, group.id)
        assertTrue(group.expanded)
    }

    @Test
    fun `tool run is broken by a message`() {
        val rows = ChatRows.build(
            listOf(
                tool("t1", "2026-12-26T10:00:00Z"),
                tool("t2", "2026-12-26T10:00:01Z"),
                tool("t3", "2026-12-26T10:00:02Z"),
                message("m1", ChatSender.AGENT, "2026-12-26T10:00:03Z"),
                tool("t4", "2026-12-26T10:00:04Z"),
            ),
            zone = zone,
        )
        assertEquals(1, rows.filterIsInstance<ChatRow.ToolGroup>().size)
        assertEquals(listOf("t4"), rows.filterIsInstance<ChatRow.Tool>().map { it.entry.id })
    }

    @Test
    fun `unknown kinds render as meta rows and keep their label`() {
        val rows = ChatRows.build(
            listOf(
                ChatEntry(
                    id = "u1",
                    kind = ChatEntryKind.UNKNOWN,
                    label = "ConversationStateUpdateEvent",
                    body = null,
                    timestamp = "2026-12-26T10:00:00Z",
                ),
            ),
            zone = zone,
        )
        val meta = rows.filterIsInstance<ChatRow.Meta>().single()
        assertEquals("ConversationStateUpdateEvent", meta.entry.label)
    }

    @Test
    fun `three hundred events keep every row id unique`() {
        val entries = (1..300).map { index ->
            if (index % 4 == 0) {
                tool("t$index", "2026-12-26T10:%02d:%02dZ".format(index / 60 % 60, index % 60))
            } else {
                message("m$index", if (index % 2 == 0) ChatSender.USER else ChatSender.AGENT, "2026-12-26T10:%02d:%02dZ".format(index / 60 % 60, index % 60))
            }
        }
        val rows = ChatRows.build(entries, zone = zone)
        val ids = rows.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        assertEquals(300, rows.count { it !is ChatRow.Day })
    }

    @Test
    fun `entries without timestamps do not invent a day separator`() {
        val rows = ChatRows.build(
            listOf(
                ChatEntry("m1", ChatEntryKind.USER, "You", "hi", null, ChatSender.USER),
            ),
            zone = zone,
        )
        assertTrue(rows.filterIsInstance<ChatRow.Day>().isEmpty())
    }
}
