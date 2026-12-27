package com.rollinkxx.allhands.ui.conversation

import java.time.ZoneId
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ActivityBubbleCollapseTest {
    @Test
    fun `last bubble is open while working and closes after done`() {
        val entries = TimelineBuilder.build(
            listOf(actionEvent("a1", actionId = "call-1", timestamp = "2026-12-26T10:00:00Z")),
        )
        val working = ChatRows.build(entries, agentWorking = true, zone = ZoneId.of("UTC"))
            .filterIsInstance<ChatRow.ActivityBubble>().single()
        assertTrue(working.expanded)

        val done = ChatRows.build(entries, agentWorking = false, zone = ZoneId.of("UTC"))
            .filterIsInstance<ChatRow.ActivityBubble>().single()
        assertFalse(done.expanded)
    }
}
