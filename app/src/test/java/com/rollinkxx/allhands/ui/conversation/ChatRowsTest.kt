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

    private fun step(id: String, timestamp: String): ChatEntry = ChatEntry(
        id = id,
        kind = ChatEntryKind.STEP,
        label = "terminal",
        body = null,
        timestamp = timestamp,
        step = StepInfo(
            actionId = id,
            title = "terminal",
            reasoning = ReasoningInfo(text = null, empty = true),
            actionBody = "cmd-$id",
            observationBody = "out-$id",
            status = StepStatus.DONE,
            actionTimestamp = timestamp,
        ),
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
        assertEquals(ChatRows.dayId(days.first().epochDay), days.first().id)
    }

    @Test
    fun `latest activity bubble is open while the agent works`() {
        val rows = ChatRows.build(
            listOf(
                step("s1", "2026-12-26T10:00:00Z"),
                step("s2", "2026-12-26T10:00:01Z"),
            ),
            agentWorking = true,
            zone = zone,
        )
        val bubble = rows.filterIsInstance<ChatRow.ActivityBubble>().single()
        assertEquals(2, bubble.steps.size)
        assertTrue(bubble.expanded)
    }

    @Test
    fun `explicit collapse keeps the latest activity bubble closed`() {
        val rows = ChatRows.build(
            listOf(step("s1", "2026-12-26T10:00:00Z")),
            collapsedActivityIds = setOf(ChatRows.activityId("s1")),
            agentWorking = true,
            zone = zone,
        )
        assertFalse(rows.filterIsInstance<ChatRow.ActivityBubble>().single().expanded)
    }

    @Test
    fun `explicit expansion survives a new step`() {
        val before = listOf(step("s1", "2026-12-26T10:00:00Z"))
        val activityId = ChatRows.activityId("s1")
        val expanded = ChatRows.build(
            before,
            expandedActivityIds = setOf(activityId),
            zone = zone,
        )
        assertTrue(expanded.filterIsInstance<ChatRow.ActivityBubble>().single().expanded)

        val after = before + step("s2", "2026-12-26T10:00:01Z")
        val stillExpanded = ChatRows.build(
            after,
            expandedActivityIds = setOf(activityId),
            zone = zone,
        )
        val bubble = stillExpanded.filterIsInstance<ChatRow.ActivityBubble>().single()
        assertEquals(2, bubble.steps.size)
        assertTrue(bubble.expanded)
    }

    @Test
    fun `unknown group renders count kinds and ids without payload`() {
        val rows = ChatRows.build(
            listOf(
                ChatEntry(
                    id = "unknown-u1",
                    kind = ChatEntryKind.UNKNOWN_GROUP,
                    label = "Unknown events",
                    body = null,
                    timestamp = "2026-12-26T10:00:00Z",
                    unknownGroup = UnknownGroupInfo(
                        count = 2,
                        kinds = listOf("FutureEvent", "AnotherFutureEvent"),
                        ids = listOf("u1", "u2"),
                    ),
                ),
            ),
            zone = zone,
        )
        val group = rows.filterIsInstance<ChatRow.UnknownGroup>().single()
        assertEquals(2, group.entry.unknownGroup?.count)
        assertEquals(listOf("FutureEvent", "AnotherFutureEvent"), group.entry.unknownGroup?.kinds)
        assertEquals(listOf("u1", "u2"), group.entry.unknownGroup?.ids)
        assertEquals(null, group.entry.body)
    }

    @Test
    fun `three hundred events keep every row id unique`() {
        val entries = (1..300).map { index ->
            if (index % 4 == 0) {
                step("s$index", "2026-12-26T10:%02d:%02dZ".format(index / 60 % 60, index % 60))
            } else {
                message(
                    "m$index",
                    if (index % 2 == 0) ChatSender.USER else ChatSender.AGENT,
                    "2026-12-26T10:%02d:%02dZ".format(index / 60 % 60, index % 60),
                )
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
