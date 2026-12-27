package com.rollinkxx.allhands.ui.conversation

enum class StepStatus(val label: String, val displayLabel: String?) {
    DONE("selesai", "selesai"),
    FAILED("gagal", "gagal"),
    REJECTED("ditolak", "ditolak"),
    CANCELLED("dibatalkan", "dibatalkan"),
    WAITING("menunggu hasil", null),
    RESULT_NOT_FOUND("hasil tidak ditemukan", null),
    OUTSIDE_WINDOW("di luar jendela", null),
    RESULT_WITHOUT_STEP("hasil tanpa langkah", null),
}

data class ReasoningInfo(
    val text: String?,
    val empty: Boolean,
)

data class StepInfo(
    val actionId: String,
    val title: String,
    val reasoning: ReasoningInfo,
    val actionBody: String?,
    val observationBody: String?,
    val status: StepStatus,
    val toolName: String? = null,
    val securityRisk: String? = null,
    val critic: String? = null,
    val actionTimestamp: String? = null,
    val observationTimestamp: String? = null,
)

data class UnknownGroupInfo(
    val count: Int,
    val kinds: List<String>,
    val ids: List<String>,
)
