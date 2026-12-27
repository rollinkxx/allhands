package com.rollinkxx.allhands.ui.conversation

import com.rollinkxx.allhands.data.api.model.ConversationEvent
import com.rollinkxx.allhands.data.api.model.MessageContentPart
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * Turns raw events into timeline entries. Hidden kinds never become rows. Unknown kinds are
 * aggregated per consecutive run, and actions pair with observations by action_id/tool_call_id.
 */
object TimelineBuilder {
    fun build(
        events: List<ConversationEvent>,
        windowTruncated: Boolean = false,
    ): List<ChatEntry> {
        val out = ArrayList<ChatEntry>(events.size)
        val steps = LinkedHashMap<String, StepBuilder>()
        val stepIndex = HashMap<String, Int>()
        val risks = HashMap<String, String>()
        var unknownRun = ArrayList<ConversationEvent>()

        fun flushUnknown() {
            if (unknownRun.isEmpty()) return
            val first = unknownRun.first()
            out += ChatEntry(
                id = "unknown-${first.id}",
                kind = ChatEntryKind.UNKNOWN_GROUP,
                label = "Unknown events",
                body = null,
                timestamp = first.timestamp,
                sender = ChatSender.SYSTEM,
                unknownGroup = UnknownGroupInfo(
                    count = unknownRun.size,
                    kinds = unknownRun.mapNotNull { it.kind }.distinct(),
                    ids = unknownRun.map { it.id },
                ),
            )
            unknownRun = ArrayList()
        }

        fun addStep(key: String, event: ConversationEvent): StepBuilder {
            val builder = StepBuilder(key, event)
            steps[key] = builder
            stepIndex[key] = out.size
            out += builder.toEntry()
            return builder
        }

        fun updateStep(builder: StepBuilder) {
            stepIndex[builder.key]?.let { out[it] = builder.toEntry() }
        }

        for (event in events) {
            when (event.kind) {
                "SecurityAnalysisEvent" -> {
                    flushUnknown()
                    risks.putAll(event.securityRisks())
                }

                "ConversationStateUpdateEvent",
                "SystemPromptEvent",
                "HookExecutionEvent",
                "LLMCompletionLogEvent",
                "TokenEvent",
                "StreamingDeltaEvent",
                -> flushUnknown()

                "MessageEvent" -> {
                    flushUnknown()
                    out += event.toChatEntry()
                }

                "ActionEvent" -> {
                    flushUnknown()
                    val key = event.actionKey() ?: event.id
                    val builder = steps[key] ?: addStep(key, event)
                    builder.action = event
                    builder.actionTimestamp = event.timestamp
                    builder.title = event.stepTitle()
                    builder.toolName = event.toolName?.takeIf { it.isNotBlank() }
                    builder.reasoning = ReasoningExtractor.extract(event)
                    builder.actionBody = event.actionBody()
                    builder.securityRisk = event.securityRiskText()
                    builder.critic = event.criticText()
                    if (builder.observation == null) {
                        builder.status = if (windowTruncated) {
                            StepStatus.OUTSIDE_WINDOW
                        } else {
                            StepStatus.WAITING
                        }
                    }
                    updateStep(builder)
                }

                "ObservationEvent" -> {
                    flushUnknown()
                    val key = event.actionKey()
                    val builder = key?.let { steps[it] }
                    if (builder != null) {
                        builder.observation = event
                        builder.observationTimestamp = event.timestamp
                        builder.observationBody = event.observationBody()
                        builder.status = event.observationStatus()
                        updateStep(builder)
                    } else {
                        val orphanKey = "orphan-${event.id}"
                        val orphan = addStep(orphanKey, event)
                        orphan.observation = event
                        orphan.observationTimestamp = event.timestamp
                        orphan.title = event.observationBody()
                            ?.lineSequence()
                            ?.firstOrNull()
                            ?.trim()
                            ?.takeIf { it.isNotBlank() }
                            ?: "Hasil"
                        orphan.observationBody = event.observationBody()
                        orphan.status = if (windowTruncated) {
                            StepStatus.RESULT_WITHOUT_STEP
                        } else {
                            StepStatus.RESULT_NOT_FOUND
                        }
                        updateStep(orphan)
                    }
                }

                "UserRejectObservation" -> {
                    flushUnknown()
                    val key = event.actionKey()
                    val builder = key?.let { steps[it] }
                    if (builder != null) {
                        builder.status = StepStatus.REJECTED
                        builder.observationBody = event.observationBody() ?: builder.observationBody
                        updateStep(builder)
                    } else {
                        out += event.noticeEntry("ditolak")
                    }
                }

                "AgentErrorEvent" -> {
                    flushUnknown()
                    val status = if (event.cancelled == true) StepStatus.CANCELLED else StepStatus.FAILED
                    val key = event.actionKey()
                    val builder = key?.let { steps[it] }
                    if (builder != null) {
                        builder.status = status
                        builder.observationBody = event.errorText() ?: builder.observationBody
                        updateStep(builder)
                    } else {
                        out += event.noticeEntry(status.label)
                    }
                }

                "PauseEvent",
                "ConversationErrorEvent",
                "Condensation",
                "CondensationRequest",
                "CondensationSummaryEvent",
                -> {
                    flushUnknown()
                    out += event.noticeEntry(event.kind.orEmpty())
                }

                else -> {
                    if (EventRegistry.render(event.kind) == EventRender.HIDDEN) {
                        flushUnknown()
                    } else {
                        unknownRun += event
                    }
                }
            }
        }
        flushUnknown()

        for ((key, risk) in risks) {
            steps[key]?.let { builder ->
                if (builder.securityRisk == null) {
                    builder.securityRisk = risk
                    updateStep(builder)
                }
            }
        }
        return out
    }

    private class StepBuilder(val key: String, first: ConversationEvent) {
        var action: ConversationEvent? = null
        var observation: ConversationEvent? = null
        var title: String = first.toolName?.takeIf { it.isNotBlank() } ?: "Aksi"
        var toolName: String? = first.toolName?.takeIf { it.isNotBlank() }
        var reasoning: ReasoningInfo = ReasoningInfo(text = null, empty = true)
        var actionBody: String? = null
        var observationBody: String? = null
        var status: StepStatus = StepStatus.WAITING
        var securityRisk: String? = null
        var critic: String? = null
        var actionTimestamp: String? = first.timestamp
        var observationTimestamp: String? = null

        fun toEntry(): ChatEntry = ChatEntry(
            id = "step-$key",
            kind = ChatEntryKind.STEP,
            label = title,
            body = null,
            timestamp = actionTimestamp ?: observationTimestamp,
            sender = ChatSender.AGENT,
            step = StepInfo(
                actionId = key,
                title = title,
                reasoning = reasoning,
                actionBody = actionBody,
                observationBody = observationBody,
                status = status,
                toolName = toolName,
                securityRisk = securityRisk,
                critic = critic,
                actionTimestamp = actionTimestamp,
                observationTimestamp = observationTimestamp,
            ),
        )
    }

    private fun ConversationEvent.actionKey(): String? =
        actionId?.takeIf { it.isNotBlank() } ?: toolCallId?.takeIf { it.isNotBlank() }

    private fun ConversationEvent.stepTitle(): String {
        val command = action?.string("command")
        val path = action?.string("path")
        val question = action?.string("question")
        val tool = toolName?.trim()?.lowercase()
        return when {
            tool == "terminal" && !command.isNullOrBlank() -> command.lineSequence().first().trim()
            tool == "file_editor" && !path.isNullOrBlank() -> path
            tool == "ask" && !question.isNullOrBlank() -> question
            !summary.isNullOrBlank() -> summary.trim()
            !command.isNullOrBlank() -> command.lineSequence().first().trim()
            !path.isNullOrBlank() -> path
            !question.isNullOrBlank() -> question
            else -> action?.string("kind")?.takeIf { it.isNotBlank() } ?: "Aksi"
        }
    }

    private fun ConversationEvent.actionBody(): String? {
        val command = action?.string("command")
        val path = action?.string("path")
        val question = action?.string("question")
        return listOfNotNull(
            command,
            path?.let { "path: $it" },
            question,
        ).joinToString("\n").ifBlank { preview.orEmpty() }.ifBlank { null }
    }

    private fun ConversationEvent.observationBody(): String? =
        observation?.content?.joinedText() ?: preview?.takeIf { it.isNotBlank() }

    private fun ConversationEvent.observationStatus(): StepStatus {
        val observation = observation ?: return StepStatus.DONE
        return if (observation.success == false || observation.error == true ||
            (observation.exitCode != null && observation.exitCode != 0)
        ) {
            StepStatus.FAILED
        } else {
            StepStatus.DONE
        }
    }

    private fun ConversationEvent.errorText(): String? =
        error.asText() ?: value.asText() ?: preview?.takeIf { it.isNotBlank() }

    private fun ConversationEvent.noticeEntry(label: String): ChatEntry = ChatEntry(
        id = id,
        kind = ChatEntryKind.NOTICE,
        label = label,
        body = summary?.takeIf { it.isNotBlank() } ?: errorText(),
        timestamp = timestamp,
        sender = ChatSender.SYSTEM,
    )

    private fun ConversationEvent.securityRisks(): Map<String, String> {
        val root = value as? JsonObject ?: return emptyMap()
        val risks = root["risks"] as? JsonObject ?: return emptyMap()
        return risks.mapNotNull { (actionId, risk) ->
            risk.asText()?.let { actionId to it }
        }.toMap()
    }

    private fun ConversationEvent.securityRiskText(): String? = securityRisk.asText()

    private fun ConversationEvent.criticText(): String? = criticResult.asText()

    private fun JsonElement?.asText(): String? = when (this) {
        is JsonPrimitive -> contentOrNull?.takeIf { it.isNotBlank() }
        is JsonObject -> listOf("summary", "verdict", "result", "score", "risk", "level", "severity")
            .firstNotNullOfOrNull { key -> (this[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() } }
        else -> null
    }

    private fun List<MessageContentPart>.joinedText(): String? =
        mapNotNull { part -> part.text?.takeIf { it.isNotBlank() } }
            .joinToString("\n")
            .ifBlank { null }

    private fun JsonObject.string(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
}
