package com.rollinkxx.allhands.ui.conversation

import org.junit.Assert.assertEquals
import org.junit.Test

class ImageDecodeSizeTest {
    @Test
    fun `thumbnail bubble and full view use separate decode limits`() {
        assertEquals(256, ImageDecodeSizes.THUMBNAIL_PX)
        assertEquals(1080, ImageDecodeSizes.bubblePx(720))
        assertEquals(1440, ImageDecodeSizes.bubblePx(1440))
        assertEquals(2048, ImageDecodeSizes.FULL_MAX_PX)
    }

    @Test
    fun `sample size stays a power of two and respects the requested limit`() {
        assertEquals(1, ImageDecodeSizes.sampleSize(256, 256, 256))
        assertEquals(4, ImageDecodeSizes.sampleSize(1024, 1024, 256))
        assertEquals(1, ImageDecodeSizes.sampleSize(1080, 1080, 1080))
        assertEquals(2, ImageDecodeSizes.sampleSize(4096, 4096, 2048))
    }
}
