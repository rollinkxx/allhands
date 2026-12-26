package com.rollinkxx.allhands.data.api

import com.rollinkxx.allhands.data.api.model.AppConversation
import com.rollinkxx.allhands.data.api.model.AppConversationPage
import com.rollinkxx.allhands.data.api.model.ConversationEventPage
import com.rollinkxx.allhands.data.api.model.User

interface OpenHandsApi {
    suspend fun currentUser(): ApiResult<User>

    suspend fun searchAppConversations(
        limit: Int = DEFAULT_LIMIT,
        pageId: String? = null,
        titleQuery: String? = null,
    ): ApiResult<AppConversationPage>

    suspend fun getAppConversations(ids: List<String>): ApiResult<List<AppConversation>>

    suspend fun searchConversationEvents(
        conversationId: String,
        limit: Int = DEFAULT_LIMIT,
    ): ApiResult<ConversationEventPage>

    suspend fun sendMessage(
        conversationId: String,
        text: String,
    ): ApiResult<Unit>

    companion object {
        const val DEFAULT_LIMIT = 20
    }
}
