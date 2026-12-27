package com.rollinkxx.allhands.ui.format

import org.junit.Assert.assertEquals
import org.junit.Test

class FileSizeTest {

    @Test
    fun `bytes render without a decimal`() {
        assertEquals("0 B", formatFileSize(0))
        assertEquals("999 B", formatFileSize(999))
    }

    @Test
    fun `kibibytes use one decimal`() {
        assertEquals("1.0 KiB", formatFileSize(1_024))
        assertEquals("1.5 KiB", formatFileSize(1_536))
    }

    @Test
    fun `mebibytes use one decimal and never a locale comma`() {
        assertEquals("25.0 MiB", formatFileSize(25L * 1_024L * 1_024L))
    }

    @Test
    fun `negative sizes are unknown`() {
        assertEquals("unknown", formatFileSize(-1))
    }
}
