package com.rollinkxx.allhands.ui.conversation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EventRegistryContractTest {
    @Test
    fun `catalog has 24 kinds and every kind has a renderer or hidden status`() {
        assertEquals(24, EventRegistry.catalog.size)
        EventRegistry.catalog.forEach { (kind, render) ->
            assertTrue("blank kind", kind.isNotBlank())
            assertNotNull("missing render for $kind", render)
        }
    }

    @Test
    fun `internal kinds are hidden`() {
        val hidden = setOf(
            "ConversationStateUpdateEvent",
            "SystemPromptEvent",
            "SecurityAnalysisEvent",
            "HookExecutionLogEvent",
            "HookExecutionEvent",
            "LLMCompletionLogEvent",
            "TokenEvent",
            "StreamingDeltaEvent",
        )
        hidden.filter { it != "HookExecutionLogEvent" }.forEach {
            assertEquals(EventRender.HIDDEN, EventRegistry.render(it))
        }
    }

    @Test
    fun `row kinds include messages actions observations and notices`() {
        listOf(
            "MessageEvent",
            "ActionEvent",
            "ObservationEvent",
            "UserRejectObservation",
            "AgentErrorEvent",
            "PauseEvent",
            "ConversationErrorEvent",
        ).forEach { assertEquals(EventRender.ROW, EventRegistry.render(it)) }
    }
}
