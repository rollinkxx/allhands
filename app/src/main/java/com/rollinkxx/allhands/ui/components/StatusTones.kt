package com.rollinkxx.allhands.ui.components

/** Which state tint a chip or dot uses. */
enum class StatusTone { Running, Idle, Error, Pending }

object StatusTones {
    private val running = setOf("running", "ready", "healthy", "active")
    private val error = setOf("error", "failed", "stopped", "cancelled", "canceled", "timeout", "unhealthy")
    private val pending = setOf("starting", "pending", "initializing", "working", "busy", "in_progress", "queued")

    /** Maps a raw API status string to a tint. Unknown and null stay neutral, never green. */
    fun toneFor(status: String?): StatusTone {
        val normalized = status?.trim()?.lowercase() ?: return StatusTone.Idle
        return when {
            normalized in running -> StatusTone.Running
            normalized in error -> StatusTone.Error
            normalized in pending -> StatusTone.Pending
            else -> StatusTone.Idle
        }
    }
}
