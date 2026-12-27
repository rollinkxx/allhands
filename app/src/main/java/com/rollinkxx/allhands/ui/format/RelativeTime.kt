package com.rollinkxx.allhands.ui.format

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Short, locale-tolerant time strings used in the list and in chat meta. Pure functions so the
 * buckets are unit tested without a device clock.
 */
object RelativeTime {
    private val monthDay = DateTimeFormatter.ofPattern("MMM d", Locale.US)
    private val monthDayYear = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US)

    fun format(instant: Instant?, now: Instant, zone: ZoneId = ZoneId.systemDefault()): String {
        if (instant == null) return ""
        val seconds = now.epochSecond - instant.epochSecond
        return when {
            seconds < 60 -> "now"
            seconds < 3_600 -> "${seconds / 60}m"
            seconds < 86_400 -> "${seconds / 3_600}h"
            seconds < 7 * 86_400 -> "${seconds / 86_400}d"
            else -> {
                val date = instant.atZone(zone).toLocalDate()
                if (date.year == now.atZone(zone).year) date.format(monthDay) else date.format(monthDayYear)
            }
        }
    }

    fun clockLabel(
        instant: Instant?,
        zone: ZoneId = ZoneId.systemDefault(),
        locale: Locale = Locale.getDefault(),
    ): String {
        if (instant == null) return ""
        return DateTimeFormatter.ofPattern("HH:mm", locale).format(instant.atZone(zone))
    }

    fun dayLabel(epochDay: Long, today: LocalDate): String {
        val date = LocalDate.ofEpochDay(epochDay)
        return when (date) {
            today -> "Today"
            today.minusDays(1) -> "Yesterday"
            else -> if (date.year == today.year) date.format(monthDay) else date.format(monthDayYear)
        }
    }
}
