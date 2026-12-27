package com.rollinkxx.allhands.ui.conversation

import com.rollinkxx.allhands.data.api.model.ConversationEvent
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test

class StepTitleIsSummaryTest {
    private fun action(
        id: String,
        tool: String,
        action: JsonObject,
        summary: String? = null,
    ) = ConversationEvent(
        id = id,
        kind = "ActionEvent",
        source = "agent",
        timestamp = "2026-12-26T10:00:00Z",
        actionId = "call-$id",
        toolName = tool,
        summary = summary,
        action = action,
    )

    private fun title(event: ConversationEvent): String =
        TimelineBuilder.build(listOf(event)).single().step!!.title

    @Test
    fun `terminal title is the first command line`() {
        val event = action(
            "a1",
            "terminal",
            JsonObject(
                mapOf(
                    "kind" to JsonPrimitive("ExecuteBash"),
                    "command" to JsonPrimitive("ls -la\npwd"),
                ),
            ),
        )

        assertEquals("ls -la", title(event))
        assertEquals("terminal", TimelineBuilder.build(listOf(event)).single().step!!.toolName)
    }

    @Test
    fun `file editor title is the path`() {
        val event = action(
            "a2",
            "file_editor",
            JsonObject(
                mapOf(
                    "kind" to JsonPrimitive("FileEditorAction"),
                    "path" to JsonPrimitive("/tmp/Main.kt"),
                ),
            ),
        )

        assertEquals("/tmp/Main.kt", title(event))
    }

    @Test
    fun `ask title is the question`() {
        val event = action(
            "a3",
            "ask",
            JsonObject(
                mapOf(
                    "kind" to JsonPrimitive("AskAction"),
                    "question" to JsonPrimitive("Lanjut?"),
                ),
            ),
        )

        assertEquals("Lanjut?", title(event))
    }
}
