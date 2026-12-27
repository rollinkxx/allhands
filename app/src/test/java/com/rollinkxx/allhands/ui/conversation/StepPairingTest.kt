package com.rollinkxx.allhands.ui.conversation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StepPairingTest {
    @Test
    fun `action and observation with the same action id become one card`() {
        val entries = TimelineBuilder.build(
            listOf(
                actionEvent("a1", actionId = "call-1", summary = "List files"),
                observationEvent("o1", actionId = "call-1", text = "README.md"),
            ),
        )
        val step = entries.single().step!!
        assertEquals("ls", step.title)
        assertEquals("terminal", step.toolName)
        assertEquals("ls", step.actionBody)
        assertEquals("README.md", step.observationBody)
        assertEquals(StepStatus.DONE, step.status)
    }

    @Test
    fun `tool call id is the fallback pairing key`() {
        val action = actionEvent("a1", actionId = null).copy(toolCallId = "tool-1")
        val observation = observationEvent("o1", actionId = null).copy(toolCallId = "tool-1")
        val entries = TimelineBuilder.build(listOf(action, observation))
        assertEquals(1, entries.size)
        assertEquals(StepStatus.DONE, entries.single().step?.status)
    }

    @Test
    fun `observation without action is its own card with result not found`() {
        val entries = TimelineBuilder.build(
            listOf(observationEvent("o1", actionId = "missing", text = "orphan")),
        )
        val step = entries.single().step!!
        assertEquals(StepStatus.RESULT_NOT_FOUND, step.status)
        assertEquals("orphan", step.observationBody)
    }

    @Test
    fun `action without observation waits for a result`() {
        val entries = TimelineBuilder.build(listOf(actionEvent("a1", actionId = "call-1")))
        assertEquals(StepStatus.WAITING, entries.single().step?.status)
    }

    @Test
    fun `multiple observations append to the same card`() {
        val entries = TimelineBuilder.build(
            listOf(
                actionEvent("a1", actionId = "call-1"),
                observationEvent("o1", actionId = "call-1", text = "first"),
                observationEvent("o2", actionId = "call-1", text = "second"),
            ),
        )
        assertEquals(1, entries.size)
        assertTrue(entries.single().step!!.observationBody!!.contains("second"))
    }
}
