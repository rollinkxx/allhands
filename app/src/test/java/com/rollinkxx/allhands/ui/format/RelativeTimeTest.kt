package com.rollinkxx.allhands.ui.format

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RelativeTimeTest {

    private val zone: ZoneId = ZoneId.of("UTC")
    private val now: Instant = Instant.parse("2026-12-26T12:00:00Z")

    @Test
    fun `buckets are stable and ordered`() {
        assertEquals("now", RelativeTime.format(now.minusSeconds(10), now, zone))
        assertEquals("4m", RelativeTime.format(now.minusSeconds(4 * 60), now, zone))
        assertEquals("2h", RelativeTime.format(now.minusSeconds(2 * 3600), now, zone))
        assertEquals("3d", RelativeTime.format(now.minusSeconds(3 * 86_400), now, zone))
        assertEquals("Dec 1", RelativeTime.format(Instant.parse("2026-12-01T08:00:00Z"), now, zone))
        assertEquals("Mar 4, 2025", RelativeTime.format(Instant.parse("2025-03-04T08:00:00Z"), now, zone))
    }

    @Test
    fun `missing timestamp renders nothing instead of a fake time`() {
        assertEquals("", RelativeTime.format(null, now, zone))
    }

    @Test
    fun `future timestamps do not produce negative buckets`() {
        assertTrue(RelativeTime.format(now.plusSeconds(120), now, zone) == "now")
    }

    @Test
    fun `day labels follow the calendar day`() {
        val today = LocalDate.of(2026, 12, 26)
        assertEquals("Today", RelativeTime.dayLabel(today.toEpochDay(), today))
        assertEquals("Yesterday", RelativeTime.dayLabel(today.minusDays(1).toEpochDay(), today))
        assertEquals("Dec 20", RelativeTime.dayLabel(today.minusDays(6).toEpochDay(), today))
        assertEquals(
            "Mar 4, 2025",
            RelativeTime.dayLabel(LocalDate.of(2025, 3, 4).toEpochDay(), today),
        )
    }
}
