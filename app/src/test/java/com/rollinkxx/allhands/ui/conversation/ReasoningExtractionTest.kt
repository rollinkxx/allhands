package com.rollinkxx.allhands.ui.conversation

import com.rollinkxx.allhands.data.api.model.MessageContentPart
import com.rollinkxx.allhands.data.api.model.ResponsesReasoningItem
import com.rollinkxx.allhands.data.api.model.ThinkingBlock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReasoningExtractionTest {
    @Test
    fun `reasoning content wins over thought and blocks`() {
        val info = ReasoningExtractor.extract(
            actionEvent(
                "a1",
                reasoningContent = "reasoning",
                thought = listOf(MessageContentPart("text", "thought")),
                thinkingBlocks = listOf(ThinkingBlock(thinking = "block")),
            ),
        )
        assertEquals("reasoning", info.text)
        assertFalse(info.empty)
    }

    @Test
    fun `thought text is used when reasoning content is empty`() {
        val info = ReasoningExtractor.extract(
            actionEvent(
                "a1",
                reasoningContent = " ",
                thought = listOf(MessageContentPart("text", "thought")),
            ),
        )
        assertEquals("thought", info.text)
    }

    @Test
    fun `redacted thinking blocks are skipped and empty is explicit`() {
        val redacted = ReasoningExtractor.extract(
            actionEvent(
                "a1",
                thinkingBlocks = listOf(
                    ThinkingBlock(type = "redacted_thinking", thinking = "secret", redacted = true),
                    ThinkingBlock(thinking = "secret", data = "ciphertext"),
                    ThinkingBlock(thinking = "secret", signature = "sig"),
                ),
            ),
        )
        assertTrue(redacted.empty)
        assertEquals(null, redacted.text)

        val safe = ReasoningExtractor.extract(
            actionEvent(
                "a2",
                thinkingBlocks = listOf(
                    ThinkingBlock(thinking = "secret", redacted = true),
                    ThinkingBlock(thinking = "safe"),
                ),
            ),
        )
        assertEquals("safe", safe.text)
    }

    @Test
    fun `responses reasoning item uses summary or content text`() {
        val info = ReasoningExtractor.extract(
            actionEvent(
                "a1",
                responsesReasoningItem = ResponsesReasoningItem(
                    summary = listOf(MessageContentPart("text", "summary")),
                    content = listOf(MessageContentPart("text", "content")),
                ),
            ),
        )
        assertEquals("summary\ncontent", info.text)
    }

    @Test
    fun `all empty fields produce the empty marker state`() {
        val info = ReasoningExtractor.extract(actionEvent("a1"))
        assertTrue(info.empty)
        assertEquals(null, info.text)
    }
}
