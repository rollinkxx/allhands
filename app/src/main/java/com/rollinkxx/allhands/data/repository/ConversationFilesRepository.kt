package com.rollinkxx.allhands.data.repository

import com.rollinkxx.allhands.data.api.ApiError
import com.rollinkxx.allhands.data.api.ApiResult
import com.rollinkxx.allhands.data.api.LocalFailure
import com.rollinkxx.allhands.data.api.OpenHandsApi
import com.rollinkxx.allhands.data.api.OpenHandsApiClient
import com.rollinkxx.allhands.data.api.UploadStage
import com.rollinkxx.allhands.data.upload.AgentServerApi
import com.rollinkxx.allhands.data.upload.AgentServerUrlPolicy
import com.rollinkxx.allhands.data.upload.EndpointResolution
import com.rollinkxx.allhands.data.upload.OkHttpAgentServerApi
import com.rollinkxx.allhands.data.upload.UploadOutcome
import com.rollinkxx.allhands.data.upload.UploadPhase
import com.rollinkxx.allhands.data.upload.UploadProgress
import com.rollinkxx.allhands.data.upload.UploadSource
import com.rollinkxx.allhands.data.upload.UploadValidation
import com.rollinkxx.allhands.data.upload.toLocalFailure
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

/** Uploads a local file into the workspace of a running conversation. */
interface ConversationFilesRepository {
    suspend fun uploadFile(
        conversationId: String,
        source: UploadSource,
        onProgress: (UploadProgress) -> Unit = {},
    ): ApiResult<UploadOutcome>

    suspend fun downloadFile(conversationId: String, relativePath: String): ApiResult<ByteArray>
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

    override suspend fun uploadFile(
        conversationId: String,
        source: UploadSource,
        onProgress: (UploadProgress) -> Unit,
    ): ApiResult<UploadOutcome> {
        UploadValidation.checkSize(source.lengthBytes)?.let { rejection ->
            return ApiResult.Failure(ApiError.Local(rejection.toLocalFailure()))
        }
        val fileName = UploadValidation.sanitizeFileName(source.fileName)
            ?: return ApiResult.Failure(ApiError.Local(LocalFailure.InvalidFileName))
        val relativePath = UploadValidation.destinationPath(fileName)
            ?: return ApiResult.Failure(ApiError.Local(LocalFailure.InvalidUploadPath))

        val apiKey = authRepository.storedApiKey()
            ?: return ApiResult.Failure(ApiError.Unauthorized)

        onProgress(UploadProgress(UploadPhase.RESOLVING))
        val conversationResult = withTimeoutRetry(RESOLVE_TIMEOUT_MILLIS) {
            clientFactory(apiKey).getAppConversations(listOf(conversationId))
        } ?: return ApiResult.Failure(
            timeoutFailure(UploadStage.RESOLVING, "cloud", "", RESOLVE_TIMEOUT_MILLIS),
        )
        val conversation = when (conversationResult) {
            is ApiResult.Failure -> return conversationResult
            is ApiResult.Success -> conversationResult.value.firstOrNull { it.id == conversationId }
                ?: return ApiResult.Failure(ApiError.NotFound)
        }

        val sessionApiKey = conversation.sessionApiKey?.takeIf { it.isNotBlank() }
            ?: return ApiResult.Failure(ApiError.Local(LocalFailure.MissingSessionKey))

        val endpoint = when (val resolution = AgentServerUrlPolicy.resolve(conversation.conversationUrl, conversationId)) {
            is EndpointResolution.Resolved -> resolution.endpoint
            else -> return ApiResult.Failure(ApiError.Local(LocalFailure.UntrustedAgentServer))
        }

        onProgress(UploadProgress(UploadPhase.WORKSPACE))
        val workspaceResult = withTimeoutRetry(WORKSPACE_TIMEOUT_MILLIS) {
            agentServerApi.workspaceDirectory(endpoint, sessionApiKey)
        } ?: return ApiResult.Failure(
            timeoutFailure(UploadStage.WORKSPACE, endpoint.baseUrl.host, relativePath, WORKSPACE_TIMEOUT_MILLIS),
        )
        val workingDirectory = when (workspaceResult) {
            is ApiResult.Failure -> return workspaceResult
            is ApiResult.Success -> workspaceResult.value
        }
        val safeDirectory = UploadValidation.sanitizeWorkspaceDirectory(workingDirectory)
            ?: return ApiResult.Failure(ApiError.Local(LocalFailure.InvalidUploadPath))
        val absolutePath = "${safeDirectory.trimEnd('/')}/$relativePath"

        val safeSource = UploadSource(fileName, source.lengthBytes, source.contentType) { source.openStream() }
        return agentServerApi.uploadFile(
            endpoint = endpoint,
            sessionApiKey = sessionApiKey,
            absolutePath = absolutePath,
            source = safeSource,
            onProgress = onProgress,
        )
    }

    override suspend fun downloadFile(
        conversationId: String,
        relativePath: String,
    ): ApiResult<ByteArray> {
        val apiKey = authRepository.storedApiKey()
            ?: return ApiResult.Failure(ApiError.Unauthorized)
        val conversationResult = clientFactory(apiKey).getAppConversations(listOf(conversationId))
        val conversation = when (conversationResult) {
            is ApiResult.Failure -> return conversationResult
            is ApiResult.Success -> conversationResult.value.firstOrNull { it.id == conversationId }
                ?: return ApiResult.Failure(ApiError.NotFound)
        }
        val sessionApiKey = conversation.sessionApiKey?.takeIf { it.isNotBlank() }
            ?: return ApiResult.Failure(ApiError.Local(LocalFailure.MissingSessionKey))
        val endpoint = when (val resolution = AgentServerUrlPolicy.resolve(conversation.conversationUrl, conversationId)) {
            is EndpointResolution.Resolved -> resolution.endpoint
            else -> return ApiResult.Failure(ApiError.Local(LocalFailure.UntrustedAgentServer))
        }
        val workspace = when (val result = agentServerApi.workspaceDirectory(endpoint, sessionApiKey)) {
            is ApiResult.Failure -> return result
            is ApiResult.Success -> result.value
        }
        val safeDirectory = UploadValidation.sanitizeWorkspaceDirectory(workspace)
            ?: return ApiResult.Failure(ApiError.Local(LocalFailure.InvalidUploadPath))
        val absolutePath = "${safeDirectory.trimEnd('/')}/$relativePath"
        return agentServerApi.downloadFile(endpoint, sessionApiKey, absolutePath)
    }

    private suspend fun <T> withTimeoutRetry(
        timeoutMillis: Long,
        block: suspend () -> T,
    ): T? {
        val first = withTimeoutOrNull(timeoutMillis) { block() }
        if (first != null) return first
        delay(RETRY_DELAY_MILLIS)
        return withTimeoutOrNull(timeoutMillis) { block() }
    }

    private fun timeoutFailure(
        stage: UploadStage,
        host: String,
        path: String,
        timeoutMillis: Long,
    ): ApiError.UploadFailed = ApiError.UploadFailed(
        stage = stage,
        host = host,
        path = path,
        httpStatus = null,
        responseBody = null,
        reason = "timed out after ${timeoutMillis / 1_000} seconds",
    )

    private companion object {
        const val RESOLVE_TIMEOUT_MILLIS = 30_000L
        const val WORKSPACE_TIMEOUT_MILLIS = 60_000L
        const val RETRY_DELAY_MILLIS = 1_000L
    }
}
