package com.rollinkxx.allhands.data.api.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Async start-task record returned by `POST /api/v1/app-conversations` and read back from
 * `GET /api/v1/app-conversations/start-tasks`. The id is the start-task id, not the
 * conversation id.
 */
@Serializable
data class AppConversationStartTask(
    val id: String,
    val status: String? = null,
    val detail: String? = null,
    @SerialName("app_conversation_id") val appConversationId: String? = null,
    @SerialName("sandbox_id") val sandboxId: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
) {
    val isReady: Boolean
        get() = status == STATUS_READY && !appConversationId.isNullOrBlank()

    val isFailed: Boolean
        get() = status == STATUS_ERROR

    companion object {
        const val STATUS_READY = "READY"
        const val STATUS_ERROR = "ERROR"
    }
}
