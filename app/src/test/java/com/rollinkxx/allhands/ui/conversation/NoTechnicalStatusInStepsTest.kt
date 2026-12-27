package com.rollinkxx.allhands.ui.conversation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NoTechnicalStatusInStepsTest {
    @Test
    fun `technical statuses have no display label`() {
        assertNull(StepStatus.OUTSIDE_WINDOW.displayLabel)
        assertNull(StepStatus.RESULT_WITHOUT_STEP.displayLabel)
        assertNull(StepStatus.WAITING.displayLabel)
        assertNull(StepStatus.RESULT_NOT_FOUND.displayLabel)
    }

    @Test
    fun `user facing statuses keep their labels`() {
        assertEquals("selesai", StepStatus.DONE.displayLabel)
        assertEquals("gagal", StepStatus.FAILED.displayLabel)
        assertEquals("ditolak", StepStatus.REJECTED.displayLabel)
        assertEquals("dibatalkan", StepStatus.CANCELLED.displayLabel)
    }
}
