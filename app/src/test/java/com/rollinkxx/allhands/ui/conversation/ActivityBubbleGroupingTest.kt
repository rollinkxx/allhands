package com.rollinkxx.allhands.ui.conversation

import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class ActivityBubbleGroupingTest {
    @Test
    fun `five consecutive steps become one bubble with count five`() {
        val entries = TimelineBuilder.build(
            (1..5).map { index ->
                actionEvent("a$index", actionId = "call-$index", timestamp = "2026-12-26T10:00:0${index}Z")
            },
        )
        val rows = ChatRows.build(entries, agentWorking = true, zone = ZoneId.of("UTC"))
        val bubble = rows.filterIsInstance<ChatRow.ActivityBubble>().single()
        assertEquals(5, bubble.steps.size)
    }
}
