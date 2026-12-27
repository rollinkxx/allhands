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

    data class ToolGroup(
        override val id: String,
        val entries: List<ChatEntry>,
        val expanded: Boolean,
    ) : ChatRow

    data class Tool(
        override val id: String,
        val entry: ChatEntry,
        val expanded: Boolean,
    ) : ChatRow

    data class Attachment(override val id: String, val entry: ChatEntry) : ChatRow

    data class Meta(override val id: String, val entry: ChatEntry) : ChatRow
}

object ChatRows {
    /** Two messages from the same sender within this window share one header. */
    const val GROUP_WINDOW_MILLIS = 5 * 60 * 1000L

    /** Three consecutive tool entries or more collapse into one compact line each. */
    const val TOOL_GROUP_THRESHOLD = 3

    const val TOOL_GROUP_PREFIX = "toolgroup-"
    const val TOOL_PREFIX = "tool-"
    const val DAY_PREFIX = "day-"

    fun toolGroupId(firstEntryId: String): String = TOOL_GROUP_PREFIX + firstEntryId

    fun toolId(entryId: String): String = TOOL_PREFIX + entryId

    fun dayId(epochDay: Long): String = DAY_PREFIX + epochDay

    /**
     * Builds the render rows. Expansion comes from the ViewModel keyed by row id, so toggling a
     * group never changes row identity and never moves the list.
     */
    fun build(
        entries: List<ChatEntry>,
        expandedGroupIds: Set<String> = emptySet(),
        expandedToolIds: Set<String> = emptySet(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): List<ChatRow> {
        val rows = ArrayList<ChatRow>(entries.size + 4)
        var toolRun = ArrayList<ChatEntry>()
        var lastSender: ChatSender? = null
        var lastMessageMillis: Long? = null
        var lastDay: Long? = null

        fun emitDay(instant: Instant?) {
            val day = instant?.atZone(zone)?.toLocalDate()?.toEpochDay() ?: return
            if (day != lastDay) {
                lastDay = day
                rows += ChatRow.Day(dayId(day), day)
            }
        }

        fun flushTools() {
            if (toolRun.isEmpty()) return
            if (toolRun.size >= TOOL_GROUP_THRESHOLD) {
                val groupId = toolGroupId(toolRun.first().id)
                rows += ChatRow.ToolGroup(groupId, toolRun.toList(), groupId in expandedGroupIds)
            } else {
                toolRun.forEach { entry ->
                    rows += ChatRow.Tool(toolId(entry.id), entry, toolId(entry.id) in expandedToolIds)
                }
            }
            toolRun = ArrayList()
        }

        for (entry in entries) {
            val instant = parseEventInstant(entry.timestamp)
            when (entry.kind) {
                ChatEntryKind.UNKNOWN -> {
                    flushTools()
                    emitDay(instant)
                    rows += ChatRow.Meta(entry.id, entry)
                    lastSender = null
                    lastMessageMillis = null
                }

                ChatEntryKind.ACTION, ChatEntryKind.OBSERVATION -> {
                    emitDay(instant)
                    toolRun += entry
                    lastSender = null
                    lastMessageMillis = null
                }

                ChatEntryKind.USER, ChatEntryKind.ASSISTANT -> {
                    flushTools()
                    emitDay(instant)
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

                ChatEntryKind.ATTACHMENT -> {
                    flushTools()
                    emitDay(instant)
                    rows += ChatRow.Attachment(entry.id, entry)
                    lastSender = null
                    lastMessageMillis = null
                }
            }
        }
        flushTools()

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
}
