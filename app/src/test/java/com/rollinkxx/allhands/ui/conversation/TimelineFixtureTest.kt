package com.rollinkxx.allhands.ui.conversation

import com.rollinkxx.allhands.testing.messageEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TimelineFixtureTest {
    @Test
    fun `66 events produce 17 step cards and 1 message`() {
        val events = ArrayList<com.rollinkxx.allhands.data.api.model.ConversationEvent>()
        events += messageEvent("m1", "assistant", "working", "2026-12-26T10:00:00Z")
        repeat(17) { index ->
            val actionId = "call-$index"
            events += actionEvent(
                id = "a$index",
                actionId = actionId,
                summary = "step $index",
                timestamp = "2026-12-26T10:00:%02dZ".format(index),
            )
            events += observationEvent(
                id = "o$index",
                actionId = actionId,
                text = "result $index",
                timestamp = "2026-12-26T10:00:%02dZ".format(index),
            )
        }
        val hiddenKinds = listOf(
            "ConversationStateUpdateEvent",
            "SystemPromptEvent",
            "SecurityAnalysisEvent",
            "HookExecutionEvent",
            "LLMCompletionLogEvent",
            "TokenEvent",
            "StreamingDeltaEvent",
        )
        repeat(31) { index ->
            events += hiddenEvent("h$index", hiddenKinds[index % hiddenKinds.size])
        }
        assertEquals(66, events.size)

        val entries = TimelineBuilder.build(events)
        assertEquals(18, entries.size)
        assertEquals(17, entries.count { it.kind == ChatEntryKind.STEP })
        assertEquals(1, entries.count { it.kind == ChatEntryKind.ASSISTANT })
        assertTrue(entries.none { it.kind == ChatEntryKind.NOTICE })
        assertTrue(entries.none { it.kind == ChatEntryKind.UNKNOWN_GROUP })
    }
}
