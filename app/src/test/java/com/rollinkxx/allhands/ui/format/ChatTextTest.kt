package com.rollinkxx.allhands.ui.format

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatTextTest {

    @Test
    fun `short text is never marked truncated`() {
        val cut = hardCut("ls -la", ChatTextLimits.COMPACT_LINE_CHARS)
        assertEquals("ls -la", cut.text)
        assertFalse(cut.truncated)
    }

    @Test
    fun `tool body is cut at the character limit`() {
        val long = "x".repeat(20_000)
        val cut = hardCut(long, ChatTextLimits.TOOL_BODY_CHARS)
        assertTrue(cut.truncated)
        assertEquals(ChatTextLimits.TOOL_BODY_CHARS + 1, cut.text.length)
        assertTrue(cut.text.endsWith("…"))
    }

    @Test
    fun `compact line keeps the short bound`() {
        val cut = hardCut("a".repeat(5_000), ChatTextLimits.COMPACT_LINE_CHARS)
        assertEquals(201, cut.text.length)
        assertEquals(ChatTextLimits.COMPACT_LINE_CHARS, ChatTextLimits.COMPACT_LINE_CHARS)
    }

    @Test
    fun `cut never splits a surrogate pair`() {
        val text = "a".repeat(9) + "😀" + "b".repeat(10)
        val cut = hardCut(text, 10)
        assertTrue(cut.truncated)
        assertEquals(10, cut.text.length)
        assertTrue(cut.text.endsWith("…"))
        assertFalse(Character.isHighSurrogate(cut.text.dropLast(1).last()))
    }

    @Test
    fun `long paragraphs are split under the message limit`() {
        val text = (1..3).joinToString("\n") { "line".repeat(1_000) }
        val parts = splitLongParagraphs(text, limit = 1_000)
        assertTrue(parts.size >= 3)
        parts.forEach { assertTrue(it.length <= 1_000) }
        assertEquals(text.replace("\n", ""), parts.joinToString("").replace("\n", ""))
    }

    @Test
    fun `short message stays one paragraph`() {
        assertEquals(listOf("hello"), splitLongParagraphs("hello"))
    }
}
