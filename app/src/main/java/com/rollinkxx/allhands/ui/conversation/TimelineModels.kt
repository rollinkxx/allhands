package com.rollinkxx.allhands.ui.conversation

enum class StepStatus(val label: String) {
    DONE("selesai"),
    FAILED("gagal"),
    REJECTED("ditolak"),
    CANCELLED("dibatalkan"),
    WAITING("menunggu hasil"),
    RESULT_NOT_FOUND("hasil tidak ditemukan"),
    OUTSIDE_WINDOW("di luar jendela"),
    RESULT_WITHOUT_STEP("hasil tanpa langkah"),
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
