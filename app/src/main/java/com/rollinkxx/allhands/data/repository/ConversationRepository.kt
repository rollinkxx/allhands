package com.rollinkxx.allhands.data.repository

import com.rollinkxx.allhands.data.api.ApiError
import com.rollinkxx.allhands.data.api.ApiResult
import com.rollinkxx.allhands.data.api.OpenHandsApi
import com.rollinkxx.allhands.data.api.OpenHandsApiClient
import com.rollinkxx.allhands.data.api.model.AppConversationPage
import com.rollinkxx.allhands.data.api.model.ConversationEventPage

/** Conversation reads and follow-up delivery. A missing key and a 401 both surface as unauthorized. */
interface ConversationRepository {
    suspend fun searchConversations(
        titleQuery: String?,
        pageId: String?,
        limit: Int = OpenHandsApi.DEFAULT_LIMIT,
    ): ApiResult<AppConversationPage>

    suspend fun loadEvents(
        conversationId: String,
        limit: Int = OpenHandsApi.DEFAULT_LIMIT,
    ): ApiResult<ConversationEventPage>

    suspend fun sendMessage(conversationId: String, text: String): ApiResult<Unit>
}

class DefaultConversationRepository(
    private val authRepository: AuthRepository,
    private val clientFactory: (String) -> OpenHandsApi = { OpenHandsApiClient(apiKey = it) },
) : ConversationRepository {

    override suspend fun searchConversations(
        titleQuery: String?,
        pageId: String?,
        limit: Int,
    ): ApiResult<AppConversationPage> = withClient { client ->
        client.searchAppConversations(limit = limit, pageId = pageId, titleQuery = titleQuery)
    }

    override suspend fun loadEvents(
        conversationId: String,
        limit: Int,
    ): ApiResult<ConversationEventPage> = withClient { client ->
        client.searchConversationEvents(conversationId = conversationId, limit = limit)
    }

    override suspend fun sendMessage(conversationId: String, text: String): ApiResult<Unit> =
        withClient { client -> client.sendMessage(conversationId = conversationId, text = text) }

    private suspend fun <T> withClient(block: suspend (OpenHandsApi) -> ApiResult<T>): ApiResult<T> {
        val apiKey = authRepository.storedApiKey()
            ?: return ApiResult.Failure(ApiError.Unauthorized)
        return block(clientFactory(apiKey))
    }
}
