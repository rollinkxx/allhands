package com.rollinkxx.allhands.ui.conversation

import java.time.Instant
import java.time.ZoneId

/** Rows the chat LazyColumn renders. Ids are stable and never depend on scroll position. */
sealed interface ChatRow {
    val id: String

    data class Day(override val id: String, val epochDay: Long) : ChatRow

    data class Message(
        override val id: String,
        val entry: ChatEntry,
        val showHeader: Boolean,
        val isLastOfGroup: Boolean,
    ) : ChatRow

    data class Step(
        override val id: String,
        val entry: ChatEntry,
        val expanded: Boolean,
    ) : ChatRow

    data class ActivityBubble(
        override val id: String,
        val steps: List<ChatEntry>,
        val expanded: Boolean,
        val live: Boolean,
    ) : ChatRow

    data class UnknownGroup(override val id: String, val entry: ChatEntry) : ChatRow

    data class Notice(override val id: String, val entry: ChatEntry) : ChatRow

    data class Attachment(override val id: String, val entry: ChatEntry) : ChatRow
}

object ChatRows {
    /** Two messages from the same sender within this window share one header. */
    const val GROUP_WINDOW_MILLIS = 5 * 60 * 1000L

    const val DAY_PREFIX = "day-"
    const val ACTIVITY_PREFIX = "activity-"
    const val ACTIVITY_GROUP_WINDOW_MILLIS = 5 * 60 * 1000L

    fun activityId(firstStepId: String): String = ACTIVITY_PREFIX + firstStepId

    fun dayId(epochDay: Long): String = DAY_PREFIX + epochDay

    /**
     * Builds render rows. The newest step is open unless the user explicitly collapsed it.
     * Expansion is keyed by stable step id, so polling never moves a row.
     */
    fun build(
        entries: List<ChatEntry>,
        expandedStepIds: Set<String> = emptySet(),
        collapsedStepIds: Set<String> = emptySet(),
        expandedActivityIds: Set<String> = emptySet(),
        collapsedActivityIds: Set<String> = emptySet(),
        agentWorking: Boolean = false,
        zone: ZoneId = ZoneId.systemDefault(),
    ): List<ChatRow> {
        val rows = ArrayList<ChatRow>(entries.size + 4)
        var lastSender: ChatSender? = null
        var lastMessageMillis: Long? = null
        var lastDay: Long? = null
        var activityRun = ArrayList<ChatEntry>()
        var lastActivityMillis: Long? = null
        val latestStepId = entries.lastOrNull { it.kind == ChatEntryKind.STEP }?.id

        fun emitDay(instant: Instant?) {
            val day = instant?.atZone(zone)?.toLocalDate()?.toEpochDay() ?: return
            if (day != lastDay) {
                lastDay = day
                rows += ChatRow.Day(dayId(day), day)
            }
        }

        fun flushActivity() {
            if (activityRun.isEmpty()) return
            val first = activityRun.first()
            val id = activityId(first.id)
            val isLast = activityRun.last().id == latestStepId
            val live = isLast && agentWorking
            val expanded = id in expandedActivityIds ||
                (live && id !in collapsedActivityIds)
            rows += ChatRow.ActivityBubble(id, activityRun.toList(), expanded, live)
            activityRun = ArrayList()
            lastActivityMillis = null
        }

        for (entry in entries) {
            val instant = parseEventInstant(entry.timestamp)
            when (entry.kind) {
                ChatEntryKind.STEP -> {
                    emitDay(instant)
                    val millis = instant?.toEpochMilli()
                    val previous = lastActivityMillis
                    if (previous != null && millis != null &&
                        millis - previous > ACTIVITY_GROUP_WINDOW_MILLIS
                    ) {
                        flushActivity()
                    }
                    activityRun += entry
                    lastActivityMillis = millis
                    lastSender = null
                    lastMessageMillis = null
                }

                ChatEntryKind.ACTION, ChatEntryKind.OBSERVATION -> {
                    emitDay(instant)
                    val stepEntry = entry.asLegacyStep()
                    val millis = instant?.toEpochMilli()
                    val previous = lastActivityMillis
                    if (previous != null && millis != null &&
                        millis - previous > ACTIVITY_GROUP_WINDOW_MILLIS
                    ) {
                        flushActivity()
                    }
                    activityRun += stepEntry
                    lastActivityMillis = millis
                    lastSender = null
                    lastMessageMillis = null
                }

                ChatEntryKind.UNKNOWN_GROUP -> {
                    flushActivity()
                    emitDay(instant)
                    rows += ChatRow.UnknownGroup(entry.id, entry)
                    lastSender = null
                    lastMessageMillis = null
                }

                ChatEntryKind.UNKNOWN -> {
                    flushActivity()
                    emitDay(instant)
                    rows += ChatRow.UnknownGroup(
                        entry.id,
                        entry.copy(
                            kind = ChatEntryKind.UNKNOWN_GROUP,
                            unknownGroup = UnknownGroupInfo(
                                count = 1,
                                kinds = listOf(entry.label),
                                ids = listOf(entry.id),
                            ),
                        ),
                    )
                    lastSender = null
                    lastMessageMillis = null
                }

                ChatEntryKind.NOTICE -> {
                    flushActivity()
                    emitDay(instant)
                    rows += ChatRow.Notice(entry.id, entry)
                    lastSender = null
                    lastMessageMillis = null
                }

                ChatEntryKind.USER, ChatEntryKind.ASSISTANT -> {
                    flushActivity()
                    emitDay(instant)
                    if (entry.body.isNullOrBlank()) {
                        rows += ChatRow.Notice(
                            id = "blank-${entry.id}",
                            entry = entry.copy(
                                kind = ChatEntryKind.NOTICE,
                                label = "pesan tanpa teks",
                                body = null,
                                sender = ChatSender.SYSTEM,
                            ),
                        )
                        lastSender = null
                        lastMessageMillis = null
                    } else {
                        val millis = instant?.toEpochMilli()
                        val previousMillis = lastMessageMillis
                        val sameSender = entry.sender != null && entry.sender == lastSender
                        val withinWindow = millis != null && previousMillis != null &&
                            millis - previousMillis <= GROUP_WINDOW_MILLIS
                        rows += ChatRow.Message(
                            id = entry.id,
                            entry = entry,
                            showHeader = !(sameSender && withinWindow),
                            isLastOfGroup = true,
                        )
                        lastSender = entry.sender
                        lastMessageMillis = millis
                    }
                }

                ChatEntryKind.ATTACHMENT -> {
                    flushActivity()
                    emitDay(instant)
                    rows += ChatRow.Attachment(entry.id, entry)
                    lastSender = null
                    lastMessageMillis = null
                }
            }
        }

        flushActivity()

        return rows.mapIndexed { index, row ->
            if (row is ChatRow.Message) {
                val next = rows.getOrNull(index + 1)
                val continues = next is ChatRow.Message && !next.showHeader
                row.copy(isLastOfGroup = !continues)
            } else {
                row
            }
        }
    }

    private fun ChatEntry.asLegacyStep(): ChatEntry {
        val isObservation = kind == ChatEntryKind.OBSERVATION
        return copy(
            kind = ChatEntryKind.STEP,
            step = StepInfo(
                actionId = id,
                title = label,
                reasoning = ReasoningInfo(text = null, empty = true),
                actionBody = if (isObservation) null else body,
                observationBody = if (isObservation) body else null,
                status = StepStatus.DONE,
                actionTimestamp = timestamp,
            ),
        )
    }
}
