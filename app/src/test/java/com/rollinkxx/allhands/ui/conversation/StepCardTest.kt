package com.rollinkxx.allhands.ui.conversation

import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StepCardTest {
    @Test
    fun `title uses the action summary instead of the tool name`() {
        val terminal = TimelineBuilder.build(listOf(actionEvent("a1", summary = "Summary"))).single()
        assertEquals("ls", terminal.step?.title)
        assertEquals("terminal", terminal.step?.toolName)

        val summary = TimelineBuilder.build(
            listOf(actionEvent("a2", summary = "Summary", toolName = "other")),
        ).single()
        assertEquals("Summary", summary.step?.title)

        val kind = TimelineBuilder.build(listOf(actionEvent("a3", summary = null, toolName = null))).single()
        assertEquals("ls", kind.step?.title)
    }

    @Test
    fun `row identity is the action id and survives polling`() {
        val first = TimelineBuilder.build(listOf(actionEvent("a1", actionId = "call-1"))).single()
        val second = TimelineBuilder.build(
            listOf(actionEvent("a1", actionId = "call-1"), observationEvent("o1", actionId = "call-1")),
        ).single()
        assertEquals(first.id, second.id)
        assertEquals("step-call-1", first.id)
    }

    @Test
    fun `latest step opens and explicit collapse wins`() {
        val entries = TimelineBuilder.build(
            listOf(
                actionEvent("a1", actionId = "call-1"),
                actionEvent("a2", actionId = "call-2"),
            ),
        )
        val rows = ChatRows.build(entries, agentWorking = true, zone = ZoneId.of("UTC"))
        val bubble = rows.filterIsInstance<ChatRow.ActivityBubble>().single()
        assertEquals(2, bubble.steps.size)
        assertTrue(bubble.expanded)

        val collapsed = ChatRows.build(
            entries,
            collapsedActivityIds = setOf(bubble.id),
            agentWorking = true,
            zone = ZoneId.of("UTC"),
        )
        assertFalse(collapsed.filterIsInstance<ChatRow.ActivityBubble>().single().expanded)
    }
}
