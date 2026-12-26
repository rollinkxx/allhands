package com.rollinkxx.allhands.data.api.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

@Serializable
data class AppConversation(
    val id: String,
    val title: String? = null,
    @SerialName("sandbox_status") val sandboxStatus: String? = null,
    @SerialName("execution_status") val executionStatus: String? = null,
    @SerialName("selected_repository") val selectedRepository: String? = null,
    @SerialName("selected_branch") val selectedBranch: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
    @SerialName("conversation_url") val conversationUrl: String? = null,
    @SerialName("conversation_ui_url") val conversationUiUrl: String? = null,
    @SerialName("session_api_key") val sessionApiKey: String? = null,
    val metrics: JsonElement? = null,
) {
    /** Crash reports and logs must never contain the sandbox session key. */
    override fun toString(): String =
        "AppConversation(id=$id, title=$title, sandboxStatus=$sandboxStatus, " +
            "executionStatus=$executionStatus, selectedRepository=$selectedRepository, " +
            "selectedBranch=$selectedBranch, sessionApiKey=<redacted>)"
}

@Serializable
data class AppConversationPage(
    val items: List<AppConversation> = emptyList(),
    @SerialName("next_page_id") val nextPageId: String? = null,
)
