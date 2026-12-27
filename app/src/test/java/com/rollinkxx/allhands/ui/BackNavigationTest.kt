package com.rollinkxx.allhands.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class BackNavigationTest {

    @Test
    fun `an open overlay closes before navigation`() {
        assertEquals(BackDisposition.CLOSE_OVERLAY, backDisposition(overlayOpen = true))
    }

    @Test
    fun `no overlay navigates back`() {
        assertEquals(BackDisposition.NAVIGATE_BACK, backDisposition(overlayOpen = false))
    }
}
