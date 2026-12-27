package com.rollinkxx.allhands.ui.conversation

import com.rollinkxx.allhands.data.api.model.ConversationEvent
import com.rollinkxx.allhands.data.api.model.MessageContentPart
import com.rollinkxx.allhands.data.api.model.Observation
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test

class TruncatedWindowStatusTest {
    private fun action(id: String) = ConversationEvent(
        id = id,
        kind = "ActionEvent",
        source = "agent",
        timestamp = "2026-12-26T10:00:00Z",
        toolName = "terminal",
        action = JsonObject(mapOf("kind" to JsonPrimitive("TerminalAction"), "command" to JsonPrimitive("ls"))),
    )

    private fun observation(id: String) = ConversationEvent(
        id = id,
        kind = "ObservationEvent",
        source = "environment",
        timestamp = "2026-12-26T10:00:01Z",
        toolName = "terminal",
        actionId = id,
        observation = Observation(content = listOf(MessageContentPart("text", "ok"))),
    )

    @Test
    fun `truncated window marks missing counterparts as outside the loaded window`() {
        val actionOnly = TimelineBuilder.build(listOf(action("a1")), windowTruncated = true)
            .single().step!!.status
        val observationOnly = TimelineBuilder.build(listOf(observation("o1")), windowTruncated = true)
            .single().step!!.status

        assertEquals(StepStatus.OUTSIDE_WINDOW, actionOnly)
        assertEquals(StepStatus.RESULT_WITHOUT_STEP, observationOnly)
    }

    @Test
    fun `complete window keeps the old waiting and missing-result statuses`() {
        val actionOnly = TimelineBuilder.build(listOf(action("a1")), windowTruncated = false)
            .single().step!!.status
        val observationOnly = TimelineBuilder.build(listOf(observation("o1")), windowTruncated = false)
            .single().step!!.status

        assertEquals(StepStatus.WAITING, actionOnly)
        assertEquals(StepStatus.RESULT_NOT_FOUND, observationOnly)
    }

    @Test
    fun `paired action and observation stay done in a truncated window`() {
        val paired = TimelineBuilder.build(
            listOf(action("a1"), observation("a1")),
            windowTruncated = true,
        ).single().step!!.status

        assertEquals(StepStatus.DONE, paired)
    }
}
