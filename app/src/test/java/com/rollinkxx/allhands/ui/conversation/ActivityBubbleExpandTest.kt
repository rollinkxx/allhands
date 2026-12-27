package com.rollinkxx.allhands.ui.conversation

import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ActivityBubbleExpandTest {
    @Test
    fun `expanded bubble exposes each step with arguments and results`() {
        val entries = TimelineBuilder.build(
            listOf(
                actionEvent("a1", actionId = "call-1", command = "ls"),
                observationEvent("o1", actionId = "call-1", text = "README.md"),
            ),
        )
        val bubble = ChatRows.build(
            entries,
            expandedActivityIds = setOf(ChatRows.activityId(entries.single().id)),
            zone = ZoneId.of("UTC"),
        ).filterIsInstance<ChatRow.ActivityBubble>().single()
        assertTrue(bubble.expanded)
        assertEquals("ls", bubble.steps.single().step?.actionBody)
        assertEquals("README.md", bubble.steps.single().step?.observationBody)
    }
}
