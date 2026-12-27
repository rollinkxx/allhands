package com.rollinkxx.allhands.ui.conversation

/**
 * Whether the agent is actually doing something right now. This is derived, never assumed: an
 * active execution status plus an event younger than [AgentActivityRules.STALE_AFTER_MILLIS].
 * Everything else is [Waiting], which is also the honest label for a terminal status.
 */
enum class AgentActivity { Working, Waiting }

object AgentActivityRules {
    const val STALE_AFTER_MILLIS = 20_000L

    private val activeStatuses = setOf(
        "running",
        "working",
        "starting",
        "initializing",
        "in_progress",
        "busy",
        "pending",
        "queued",
    )

    fun isActive(status: String?): Boolean =
        status?.trim()?.lowercase() in activeStatuses

    fun resolve(
        executionStatus: String?,
        lastEventAtMillis: Long?,
        nowMillis: Long,
    ): AgentActivity {
        val active = isActive(executionStatus)
        val oldestFreshMillis = nowMillis - STALE_AFTER_MILLIS
        val fresh = lastEventAtMillis != null &&
            lastEventAtMillis >= oldestFreshMillis &&
            lastEventAtMillis <= nowMillis
        return if (active && fresh) AgentActivity.Working else AgentActivity.Waiting
    }
}
