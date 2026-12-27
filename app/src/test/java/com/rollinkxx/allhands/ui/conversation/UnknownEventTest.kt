package com.rollinkxx.allhands.ui.conversation

import com.rollinkxx.allhands.testing.messageEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UnknownEventTest {
    @Test
    fun `consecutive unknown kinds become one group without payload`() {
        val entries = TimelineBuilder.build(
            listOf(
                hiddenEvent("u1", "FutureEvent"),
                hiddenEvent("u2", "AnotherFutureEvent"),
            ),
        )
        val group = entries.single()
        assertEquals(ChatEntryKind.UNKNOWN_GROUP, group.kind)
        assertEquals(2, group.unknownGroup?.count)
        assertEquals(listOf("FutureEvent", "AnotherFutureEvent"), group.unknownGroup?.kinds)
        assertEquals(listOf("u1", "u2"), group.unknownGroup?.ids)
        assertEquals(null, group.body)
    }

    @Test
    fun `a known row breaks the unknown run`() {
        val entries = TimelineBuilder.build(
            listOf(
                hiddenEvent("u1", "FutureEvent"),
                messageEvent("m1", "assistant", "hello", "2026-12-26T10:00:01Z"),
                hiddenEvent("u2", "AnotherFutureEvent"),
            ),
        )
        assertEquals(3, entries.size)
        assertEquals(ChatEntryKind.UNKNOWN_GROUP, entries[0].kind)
        assertEquals(ChatEntryKind.ASSISTANT, entries[1].kind)
        assertEquals(ChatEntryKind.UNKNOWN_GROUP, entries[2].kind)
        assertTrue(entries.none { it.body?.contains("never-rendered") == true })
    }
}
