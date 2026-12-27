package com.rollinkxx.allhands.ui.conversation

import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ActivityBubbleLiveTest {
    @Test
    fun `new step updates the same bubble and label`() {
        val first = TimelineBuilder.build(
            (1..4).map { index ->
                actionEvent("a$index", actionId = "call-$index", summary = "step $index", timestamp = "2026-12-26T10:00:0${index}Z")
            },
        )
        val before = ChatRows.build(first, agentWorking = true, zone = ZoneId.of("UTC"))
            .filterIsInstance<ChatRow.ActivityBubble>().single()
        assertEquals(4, before.steps.size)

        val second = TimelineBuilder.build(
            (1..5).map { index ->
                actionEvent("a$index", actionId = "call-$index", summary = "step $index", timestamp = "2026-12-26T10:00:0${index}Z")
            },
        )
        val after = ChatRows.build(second, agentWorking = true, zone = ZoneId.of("UTC"))
            .filterIsInstance<ChatRow.ActivityBubble>().single()
        assertEquals(5, after.steps.size)
        assertEquals(before.id, after.id)
        assertTrue(after.expanded)
    }
}
