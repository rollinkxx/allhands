package com.rollinkxx.allhands.ui.conversation

import com.rollinkxx.allhands.ui.format.ChatTextLimits
import com.rollinkxx.allhands.ui.format.hardCut
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatTextTest {
    @Test
    fun `closed step text is cut at 2000 with a marker`() {
        val text = "x".repeat(2_500)
        val cut = hardCut(text, ChatTextLimits.STEP_BODY_CLOSED_CHARS)
        assertTrue(cut.truncated)
        assertTrue(cut.text.endsWith("…"))
        assertEquals(ChatTextLimits.STEP_BODY_CLOSED_CHARS + 1, cut.text.length)
    }

    @Test
    fun `open step text is cut at 8000 with a marker`() {
        val text = "y".repeat(9_000)
        val cut = hardCut(text, ChatTextLimits.STEP_BODY_OPEN_CHARS)
        assertTrue(cut.truncated)
        assertTrue(cut.text.endsWith("…"))
        assertEquals(ChatTextLimits.STEP_BODY_OPEN_CHARS + 1, cut.text.length)
    }

    @Test
    fun `short text is not marked as truncated`() {
        val cut = hardCut("short", ChatTextLimits.STEP_BODY_CLOSED_CHARS)
        assertFalse(cut.truncated)
        assertEquals("short", cut.text)
    }

    @Test
    fun `surrogate pairs are not split`() {
        val text = "a" + "😀".repeat(2_000)
        val cut = hardCut(text, ChatTextLimits.STEP_BODY_CLOSED_CHARS)
        assertTrue(cut.truncated)
        assertFalse(cut.text.dropLast(1).last().isHighSurrogate())
    }
}
