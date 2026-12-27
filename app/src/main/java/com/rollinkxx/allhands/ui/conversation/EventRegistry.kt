package com.rollinkxx.allhands.ui.conversation

enum class EventRender { ROW, HIDDEN }

/**
 * The contract for Cloud event kinds. A kind that is not in this map is unknown and must be
 * aggregated, never rendered as a raw row.
 */
object EventRegistry {
    val catalog: Map<String, EventRender> = linkedMapOf(
        "MessageEvent" to EventRender.ROW,
        "ActionEvent" to EventRender.ROW,
        "ObservationEvent" to EventRender.ROW,
        "UserRejectObservation" to EventRender.ROW,
        "AgentErrorEvent" to EventRender.ROW,
        "PauseEvent" to EventRender.ROW,
        "ConversationErrorEvent" to EventRender.ROW,
        "Condensation" to EventRender.ROW,
        "CondensationRequest" to EventRender.ROW,
        "CondensationSummaryEvent" to EventRender.ROW,
        "ConversationStateUpdateEvent" to EventRender.HIDDEN,
        "SystemPromptEvent" to EventRender.HIDDEN,
        "SecurityAnalysisEvent" to EventRender.HIDDEN,
        "HookExecutionEvent" to EventRender.HIDDEN,
        "LLMCompletionLogEvent" to EventRender.HIDDEN,
        "TokenEvent" to EventRender.HIDDEN,
        "StreamingDeltaEvent" to EventRender.HIDDEN,
        "RecallObservation" to EventRender.HIDDEN,
        "AgentStateChangedObservation" to EventRender.HIDDEN,
        "TaskTrackingObservation" to EventRender.HIDDEN,
        "BrowserObservation" to EventRender.HIDDEN,
        "FileEditObservation" to EventRender.HIDDEN,
        "MCPObservation" to EventRender.HIDDEN,
        "CmdOutputObservation" to EventRender.HIDDEN,
    )

    fun render(kind: String?): EventRender? = catalog[kind]
}
