package com.rollinkxx.allhands.ui.conversation

import org.junit.Assert.assertEquals
import org.junit.Test

class StepDecorationTest {
    @Test
    fun `security risk and critic attach to the right action`() {
        val entries = TimelineBuilder.build(
            listOf(
                actionEvent("a1", actionId = "call-1", securityRisk = "HIGH", criticResult = "needs review"),
                actionEvent("a2", actionId = "call-2", securityRisk = "LOW"),
                observationEvent("o1", actionId = "call-1"),
                observationEvent("o2", actionId = "call-2"),
            ),
        )
        val first = entries.first { it.step?.actionId == "call-1" }.step!!
        val second = entries.first { it.step?.actionId == "call-2" }.step!!
        assertEquals("HIGH", first.securityRisk)
        assertEquals("needs review", first.critic)
        assertEquals("LOW", second.securityRisk)
        assertEquals(null, second.critic)
    }

    @Test
    fun `security analysis event decorates without becoming a row`() {
        val entries = TimelineBuilder.build(
            listOf(
                actionEvent("a1", actionId = "call-1"),
                securityEvent("s1", "call-1", "CRITICAL"),
                observationEvent("o1", actionId = "call-1"),
            ),
        )
        assertEquals(1, entries.size)
        assertEquals("CRITICAL", entries.single().step?.securityRisk)
    }

    @Test
    fun `reject and cancel statuses come from explicit events`() {
        val rejected = TimelineBuilder.build(
            listOf(actionEvent("a1", actionId = "call-1"), rejectEvent("r1", "call-1")),
        ).single().step!!
        assertEquals(StepStatus.REJECTED, rejected.status)

        val cancelled = TimelineBuilder.build(
            listOf(actionEvent("a2", actionId = "call-2"), agentErrorEvent("e1", "call-2", cancelled = true)),
        ).single().step!!
        assertEquals(StepStatus.CANCELLED, cancelled.status)

        val failed = TimelineBuilder.build(
            listOf(actionEvent("a3", actionId = "call-3"), agentErrorEvent("e2", "call-3", cancelled = false)),
        ).single().step!!
        assertEquals(StepStatus.FAILED, failed.status)
    }

    @Test
    fun `failed observation marks the step failed`() {
        val entries = TimelineBuilder.build(
            listOf(
                actionEvent("a1", actionId = "call-1"),
                observationEvent("o1", actionId = "call-1", success = false, exitCode = 1),
            ),
        )
        assertEquals(StepStatus.FAILED, entries.single().step?.status)
    }
}
