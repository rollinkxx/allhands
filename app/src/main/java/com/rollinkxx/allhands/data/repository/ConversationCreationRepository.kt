package com.rollinkxx.allhands.data.repository

import com.rollinkxx.allhands.data.api.ApiError
import com.rollinkxx.allhands.data.api.ApiResult
import com.rollinkxx.allhands.data.api.LocalFailure
import com.rollinkxx.allhands.data.api.OpenHandsApi
import com.rollinkxx.allhands.data.api.OpenHandsApiClient
import com.rollinkxx.allhands.data.api.map
import com.rollinkxx.allhands.data.api.model.AppConversationStartTask
import com.rollinkxx.allhands.data.api.model.ConversationMessageRequest
import com.rollinkxx.allhands.data.api.model.MessageTextPart
import com.rollinkxx.allhands.data.api.model.StartConversationRequest

data class StartConversationInput(
    val instruction: String,
    val repository: String? = null,
    val branch: String? = null,
    val title: String? = null,
)

interface ConversationCreationRepository {
    /** Non-idempotent. Callers must not retry a failed attempt automatically. */
    suspend fun startConversation(input: StartConversationInput): ApiResult<AppConversationStartTask>

    suspend fun startTask(startTaskId: String): ApiResult<AppConversationStartTask?>
}

class DefaultConversationCreationRepository(
    private val authRepository: AuthRepository,
    private val clientFactory: (String) -> OpenHandsApi = { OpenHandsApiClient(apiKey = it) },
) : ConversationCreationRepository {

    override suspend fun startConversation(
        input: StartConversationInput,
    ): ApiResult<AppConversationStartTask> {
        val instruction = input.instruction.trim()
        if (instruction.isEmpty()) {
            return ApiResult.Failure(ApiError.Local(LocalFailure.EmptyInstruction))
        }
        val request = StartConversationRequest(
            initialMessage = ConversationMessageRequest(
                content = listOf(MessageTextPart(type = "text", text = instruction)),
            ),
            selectedRepository = input.repository?.trim()?.takeIf { it.isNotEmpty() },
            selectedBranch = input.branch?.trim()?.takeIf { it.isNotEmpty() },
            title = input.title?.trim()?.takeIf { it.isNotEmpty() },
        )
        return withClient { client -> client.startAppConversation(request) }
    }

    override suspend fun startTask(startTaskId: String): ApiResult<AppConversationStartTask?> {
        val id = startTaskId.trim()
        if (id.isEmpty()) return ApiResult.Success(null)
        return withClient { client ->
            client.getStartTasks(listOf(id)).map { tasks -> tasks.firstOrNull { it.id == id } }
        }
    }

    private suspend fun <T> withClient(block: suspend (OpenHandsApi) -> ApiResult<T>): ApiResult<T> {
        val apiKey = authRepository.storedApiKey()
            ?: return ApiResult.Failure(ApiError.Unauthorized)
        return block(clientFactory(apiKey))
    }
}
