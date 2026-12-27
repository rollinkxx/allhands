package com.rollinkxx.allhands.ui.conversation

import com.rollinkxx.allhands.ui.format.shouldShowDraftCounter
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DraftCounterTest {
    @Test
    fun `counter is hidden below eighty percent`() {
        assertFalse(shouldShowDraftCounter(0, 20_000))
        assertFalse(shouldShowDraftCounter(15_999, 20_000))
    }

    @Test
    fun `counter appears at eighty percent and above`() {
        assertTrue(shouldShowDraftCounter(16_000, 20_000))
        assertTrue(shouldShowDraftCounter(20_001, 20_000))
    }
}
