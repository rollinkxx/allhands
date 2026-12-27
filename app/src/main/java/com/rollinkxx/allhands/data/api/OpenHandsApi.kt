package com.rollinkxx.allhands.data.api

import com.rollinkxx.allhands.data.api.model.AppConversation
import com.rollinkxx.allhands.data.api.model.AppConversationPage
import com.rollinkxx.allhands.data.api.model.AppConversationStartTask
import com.rollinkxx.allhands.data.api.model.ConversationEventPage
import com.rollinkxx.allhands.data.api.model.StartConversationRequest
import com.rollinkxx.allhands.data.api.model.User

interface OpenHandsApi {
    suspend fun currentUser(): ApiResult<User>

    suspend fun searchAppConversations(
        limit: Int = DEFAULT_LIMIT,
        pageId: String? = null,
        titleQuery: String? = null,
        updatedAfter: String? = null,
    ): ApiResult<AppConversationPage>

    suspend fun getAppConversations(ids: List<String>): ApiResult<List<AppConversation>>

    suspend fun searchConversationEvents(
        conversationId: String,
        limit: Int = DEFAULT_LIMIT,
        pageId: String? = null,
    ): ApiResult<ConversationEventPage>

    suspend fun sendMessage(
        conversationId: String,
        text: String,
    ): ApiResult<Unit>

    /** Non-idempotent: a failed call must never be retried automatically. */
    suspend fun startAppConversation(request: StartConversationRequest): ApiResult<AppConversationStartTask>

    suspend fun getStartTasks(ids: List<String>): ApiResult<List<AppConversationStartTask>>

    suspend fun deleteAppConversation(conversationId: String): ApiResult<Unit>

    suspend fun renameAppConversation(conversationId: String, title: String): ApiResult<Unit>

    companion object {
        const val DEFAULT_LIMIT = 20

        /** Event search returns the newest page first; follow `next_page_id` to read older pages. */
        const val EVENT_SORT_ORDER_NEWEST_FIRST = "TIMESTAMP_DESC"
    }
}
