package com.rollinkxx.allhands.ui.conversation

import com.rollinkxx.allhands.testing.messageEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InternalEventNoRowTest {
    @Test
    fun `state system prompt security and hook never become rows`() {
        val entries = TimelineBuilder.build(
            listOf(
                hiddenEvent("s1", "ConversationStateUpdateEvent"),
                hiddenEvent("s2", "SystemPromptEvent"),
                hiddenEvent("s3", "SecurityAnalysisEvent"),
                hiddenEvent("s4", "HookExecutionEvent"),
                hiddenEvent("s5", "LLMCompletionLogEvent"),
                hiddenEvent("s6", "TokenEvent"),
                hiddenEvent("s7", "StreamingDeltaEvent"),
            ),
        )
        assertTrue(entries.isEmpty())
    }

    @Test
    fun `internal events between messages leave only the message`() {
        val entries = TimelineBuilder.build(
            listOf(
                hiddenEvent("s1", "ConversationStateUpdateEvent"),
                messageEvent("m1", "assistant", "visible", "2026-12-26T10:00:01Z"),
                hiddenEvent("s2", "SecurityAnalysisEvent"),
            ),
        )
        assertEquals(1, entries.size)
        assertEquals("visible", entries.single().body)
        assertTrue(entries.none { it.label.contains("Event") })
    }
}
