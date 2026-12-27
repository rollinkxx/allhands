package com.rollinkxx.allhands.ui.conversation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentActivityTest {

    private val now = 1_700_000_000_000L

    @Test
    fun `active status with a fresh event means working`() {
        assertEquals(
            AgentActivity.Working,
            AgentActivityRules.resolve("running", now - 2_000, now),
        )
        assertEquals(
            AgentActivity.Working,
            AgentActivityRules.resolve("WORKING", now - 19_999, now),
        )
    }

    @Test
    fun `no event for twenty seconds means waiting`() {
        assertEquals(
            AgentActivity.Waiting,
            AgentActivityRules.resolve("running", now - 20_001, now),
        )
    }

    @Test
    fun `terminal statuses never look like work`() {
        listOf("finished", "error", "stopped", "cancelled", "idle", null).forEach { status ->
            assertEquals(
                "status=$status must not be working",
                AgentActivity.Waiting,
                AgentActivityRules.resolve(status, now - 1_000, now),
            )
        }
    }

    @Test
    fun `an active status without any event is not proof of work`() {
        assertEquals(AgentActivity.Waiting, AgentActivityRules.resolve("running", null, now))
    }

    @Test
    fun `stale window is the documented twenty seconds`() {
        assertEquals(20_000L, AgentActivityRules.STALE_AFTER_MILLIS)
        assertTrue(AgentActivityRules.isActive("starting"))
        assertFalse(AgentActivityRules.isActive("finished"))
    }

    @Test
    fun `future event timestamp is not proof of current work`() {
        assertEquals(
            AgentActivity.Waiting,
            AgentActivityRules.resolve("running", now + 60_000, now),
        )
    }
}
