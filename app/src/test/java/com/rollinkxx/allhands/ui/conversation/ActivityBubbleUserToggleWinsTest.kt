package com.rollinkxx.allhands.ui.conversation

import java.time.ZoneId
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ActivityBubbleUserToggleWinsTest {
    private val entries = TimelineBuilder.build(
        listOf(actionEvent("a1", actionId = "call-1", summary = "step 1")),
    )
    private val id = ChatRows.activityId(entries.single().id)

    @Test
    fun `user expansion survives an idle poll`() {
        val bubble = ChatRows.build(
            entries,
            expandedActivityIds = setOf(id),
            agentWorking = false,
            zone = ZoneId.of("UTC"),
        ).filterIsInstance<ChatRow.ActivityBubble>().single()

        assertTrue(bubble.expanded)
    }

    @Test
    fun `user collapse survives a working poll`() {
        val bubble = ChatRows.build(
            entries,
            collapsedActivityIds = setOf(id),
            agentWorking = true,
            zone = ZoneId.of("UTC"),
        ).filterIsInstance<ChatRow.ActivityBubble>().single()

        assertFalse(bubble.expanded)
    }
}
