package com.rollinkxx.allhands.data.repository

import com.rollinkxx.allhands.data.api.ApiError
import com.rollinkxx.allhands.data.api.ApiResult
import com.rollinkxx.allhands.data.api.OpenHandsApi
import com.rollinkxx.allhands.data.api.OpenHandsApiClient
import com.rollinkxx.allhands.data.api.model.AppConversation
import com.rollinkxx.allhands.data.api.model.AppConversationPage
import com.rollinkxx.allhands.data.api.model.ConversationEventPage

/** Conversation reads and follow-up delivery. A missing key and a 401 both surface as unauthorized. */
interface ConversationRepository {
    suspend fun searchConversations(
        titleQuery: String?,
        pageId: String?,
        limit: Int = OpenHandsApi.DEFAULT_LIMIT,
        updatedAfter: String? = null,
    ): ApiResult<AppConversationPage>

    suspend fun loadEvents(
        conversationId: String,
        limit: Int = OpenHandsApi.DEFAULT_LIMIT,
        pageId: String? = null,
    ): ApiResult<ConversationEventPage>

    /** Conversation metadata (title, sandbox and execution status) for the detail header. */
    suspend fun getConversation(conversationId: String): ApiResult<AppConversation>

    suspend fun sendMessage(conversationId: String, text: String): ApiResult<Unit>

    suspend fun deleteConversation(conversationId: String): ApiResult<Unit>

    suspend fun renameConversation(conversationId: String, title: String): ApiResult<Unit>
}

class DefaultConversationRepository(
    private val authRepository: AuthRepository,
    private val clientFactory: (String) -> OpenHandsApi = { OpenHandsApiClient(apiKey = it) },
) : ConversationRepository {

    override suspend fun searchConversations(
        titleQuery: String?,
        pageId: String?,
        limit: Int,
        updatedAfter: String?,
    ): ApiResult<AppConversationPage> = withClient { client ->
        client.searchAppConversations(
            limit = limit,
            pageId = pageId,
            titleQuery = titleQuery,
            updatedAfter = updatedAfter,
        )
    }

    override suspend fun loadEvents(
        conversationId: String,
        limit: Int,
        pageId: String?,
    ): ApiResult<ConversationEventPage> = withClient { client ->
        client.searchConversationEvents(conversationId = conversationId, limit = limit, pageId = pageId)
    }

    override suspend fun getConversation(conversationId: String): ApiResult<AppConversation> =
        withClient { client ->
            when (val result = client.getAppConversations(listOf(conversationId))) {
                is ApiResult.Failure -> result
                is ApiResult.Success -> result.value.firstOrNull { it.id == conversationId }
                    ?.let { ApiResult.Success(it) }
                    ?: ApiResult.Failure(ApiError.NotFound)
            }
        }

    override suspend fun sendMessage(conversationId: String, text: String): ApiResult<Unit> =
        withClient { client -> client.sendMessage(conversationId = conversationId, text = text) }

    override suspend fun deleteConversation(conversationId: String): ApiResult<Unit> =
        withClient { client -> client.deleteAppConversation(conversationId) }

    override suspend fun renameConversation(conversationId: String, title: String): ApiResult<Unit> =
        withClient { client -> client.renameAppConversation(conversationId, title) }

    private suspend fun <T> withClient(block: suspend (OpenHandsApi) -> ApiResult<T>): ApiResult<T> {
        val apiKey = authRepository.storedApiKey()
            ?: return ApiResult.Failure(ApiError.Unauthorized)
        return block(clientFactory(apiKey))
    }
}
