package com.rollinkxx.allhands.data.repository

import com.rollinkxx.allhands.data.api.ApiError
import com.rollinkxx.allhands.data.api.ApiResult
import com.rollinkxx.allhands.data.api.LocalFailure
import com.rollinkxx.allhands.data.api.OpenHandsApi
import com.rollinkxx.allhands.data.api.OpenHandsApiClient
import com.rollinkxx.allhands.data.upload.AgentServerApi
import com.rollinkxx.allhands.data.upload.AgentServerUrlPolicy
import com.rollinkxx.allhands.data.upload.EndpointResolution
import com.rollinkxx.allhands.data.upload.OkHttpAgentServerApi
import com.rollinkxx.allhands.data.upload.UploadSource
import com.rollinkxx.allhands.data.upload.UploadValidation
import com.rollinkxx.allhands.data.upload.toLocalFailure

/** Uploads a local file into the workspace of a running conversation. */
interface ConversationFilesRepository {
    suspend fun uploadFile(conversationId: String, source: UploadSource): ApiResult<Unit>
}

/**
 * Resolves the sandbox agent server from the Cloud conversation record, then uploads over the
 * agent-server route with that conversation's session key. The session key lives only in this
 * call stack: it is never persisted, logged, or sent to any host other than the validated
 * agent-server endpoint.
 */
class DefaultConversationFilesRepository(
    private val authRepository: AuthRepository,
    private val clientFactory: (String) -> OpenHandsApi = { OpenHandsApiClient(apiKey = it) },
    private val agentServerApi: AgentServerApi = OkHttpAgentServerApi(),
) : ConversationFilesRepository {

    override suspend fun uploadFile(conversationId: String, source: UploadSource): ApiResult<Unit> {
        UploadValidation.checkSize(source.lengthBytes)?.let { rejection ->
            return ApiResult.Failure(ApiError.Local(rejection.toLocalFailure()))
        }
        val fileName = UploadValidation.sanitizeFileName(source.fileName)
            ?: return ApiResult.Failure(ApiError.Local(LocalFailure.InvalidFileName))
        val relativePath = UploadValidation.destinationPath(fileName)
            ?: return ApiResult.Failure(ApiError.Local(LocalFailure.InvalidUploadPath))

        val apiKey = authRepository.storedApiKey()
            ?: return ApiResult.Failure(ApiError.Unauthorized)

        val conversation = when (val result = clientFactory(apiKey).getAppConversations(listOf(conversationId))) {
            is ApiResult.Failure -> return result
            is ApiResult.Success -> result.value.firstOrNull { it.id == conversationId }
                ?: return ApiResult.Failure(ApiError.NotFound)
        }

        val sessionApiKey = conversation.sessionApiKey?.takeIf { it.isNotBlank() }
            ?: return ApiResult.Failure(ApiError.Local(LocalFailure.MissingSessionKey))

        val endpoint = when (val resolution = AgentServerUrlPolicy.resolve(conversation.conversationUrl, conversationId)) {
            is EndpointResolution.Resolved -> resolution.endpoint
            else -> return ApiResult.Failure(ApiError.Local(LocalFailure.UntrustedAgentServer))
        }

        val workingDirectory = when (val result = agentServerApi.workspaceDirectory(endpoint, sessionApiKey)) {
            is ApiResult.Failure -> return result
            is ApiResult.Success -> result.value
        }
        val safeDirectory = UploadValidation.sanitizeWorkspaceDirectory(workingDirectory)
            ?: return ApiResult.Failure(ApiError.Local(LocalFailure.InvalidUploadPath))
        val absolutePath = "${safeDirectory.trimEnd('/')}/$relativePath"

        val safeSource = UploadSource(fileName, source.lengthBytes, source.contentType) { source.openStream() }
        return agentServerApi.uploadFile(endpoint, sessionApiKey, absolutePath, safeSource)
    }
}
