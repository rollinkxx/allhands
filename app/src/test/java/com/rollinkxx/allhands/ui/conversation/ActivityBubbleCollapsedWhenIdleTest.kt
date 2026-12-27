package com.rollinkxx.allhands.ui.conversation

import java.time.ZoneId
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ActivityBubbleCollapsedWhenIdleTest {
    @Test
    fun `activity bubble is open only while the agent is working`() {
        val entries = TimelineBuilder.build(
            (1..10).map { index ->
                actionEvent(
                    id = "a$index",
                    actionId = "call-$index",
                    summary = "step $index",
                    timestamp = "2026-12-26T10:00:${index.toString().padStart(2, '0')}Z",
                )
            },
        )

        val working = ChatRows.build(entries, agentWorking = true, zone = ZoneId.of("UTC"))
            .filterIsInstance<ChatRow.ActivityBubble>().single()
        val idle = ChatRows.build(entries, agentWorking = false, zone = ZoneId.of("UTC"))
            .filterIsInstance<ChatRow.ActivityBubble>().single()

        assertTrue(working.expanded)
        assertFalse(idle.expanded)
    }
}
