package com.rollinkxx.allhands.data.api.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Text payload shared by follow-up messages and the initial message of a new conversation. */
@Serializable
data class ConversationMessageRequest(val content: List<MessageTextPart>)

@Serializable
data class MessageTextPart(
    val type: String,
    val text: String,
)

@Serializable
data class StartConversationRequest(
    @SerialName("initial_message") val initialMessage: ConversationMessageRequest,
    @SerialName("selected_repository") val selectedRepository: String? = null,
    @SerialName("selected_branch") val selectedBranch: String? = null,
    val title: String? = null,
)
