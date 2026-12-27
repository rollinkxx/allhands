package com.rollinkxx.allhands.ui.conversation

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

class InputBarPaddingTest {
    @Test
    fun `scaffold bottom wins when it already includes the input bar`() {
        val padding = inputBarPadding(
            scaffoldBottom = 80.dp,
            imeBottom = 300.dp,
            navigationBottom = 24.dp,
        )
        assertEquals(80.dp, padding.calculateBottomPadding())
    }

    @Test
    fun `ime is used only when scaffold has no bottom inset`() {
        val padding = inputBarPadding(
            scaffoldBottom = 0.dp,
            imeBottom = 300.dp,
            navigationBottom = 24.dp,
        )
        assertEquals(300.dp, padding.calculateBottomPadding())
    }

    @Test
    fun `navigation is the last fallback`() {
        val padding = inputBarPadding(
            scaffoldBottom = 0.dp,
            imeBottom = 0.dp,
            navigationBottom = 24.dp,
        )
        assertEquals(24.dp, padding.calculateBottomPadding())
    }

    @Test
    fun `insets are never summed`() {
        val padding = inputBarPadding(
            scaffoldBottom = 80.dp,
            imeBottom = 300.dp,
            navigationBottom = 24.dp,
        )
        assertEquals(80.dp, padding.calculateBottomPadding())
    }
}
