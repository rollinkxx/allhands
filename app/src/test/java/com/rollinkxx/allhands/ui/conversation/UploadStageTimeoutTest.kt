package com.rollinkxx.allhands.ui.conversation

import com.rollinkxx.allhands.data.api.ApiResult
import com.rollinkxx.allhands.data.api.UploadStage
import com.rollinkxx.allhands.data.api.model.AppConversation
import com.rollinkxx.allhands.data.repository.DefaultConversationFilesRepository
import com.rollinkxx.allhands.data.upload.AgentServerApi
import com.rollinkxx.allhands.data.upload.AgentServerEndpoint
import com.rollinkxx.allhands.data.upload.UploadOutcome
import com.rollinkxx.allhands.data.upload.UploadProgress
import com.rollinkxx.allhands.data.upload.UploadSource
import com.rollinkxx.allhands.testing.FakeAuthRepository
import com.rollinkxx.allhands.testing.FakeOpenHandsApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UploadStageTimeoutTest {
    private val conversationId = "conv_1"
    private val api = FakeOpenHandsApi().apply {
        conversationsResult = ApiResult.Success(
            listOf(
                AppConversation(
                    id = conversationId,
                    conversationUrl = "https://sandbox.prod-runtime.all-hands.dev/api/conversations/$conversationId",
                    sessionApiKey = "session-key",
                ),
            ),
        )
    }

    @Test
    fun `workspace timeout is 60 seconds and retries once`() = runTest {
        var calls = 0
        val server = object : AgentServerApi {
            override suspend fun workspaceDirectory(
                endpoint: AgentServerEndpoint,
                sessionApiKey: String,
            ): ApiResult<String> {
                calls++
                delay(70_000)
                return ApiResult.Success("/workspace/project/allhands")
            }

            override suspend fun uploadFile(
                endpoint: AgentServerEndpoint,
                sessionApiKey: String,
                absolutePath: String,
                source: UploadSource,
                onProgress: (UploadProgress) -> Unit,
            ): ApiResult<UploadOutcome> = ApiResult.Success(UploadOutcome(verified = true))

            override suspend fun downloadFile(
                endpoint: AgentServerEndpoint,
                sessionApiKey: String,
                absolutePath: String,
            ): ApiResult<ByteArray> = ApiResult.Success(ByteArray(0))
        }
        val repository = DefaultConversationFilesRepository(
            authRepository = FakeAuthRepository("key"),
            clientFactory = { api },
            agentServerApi = server,
        )

        val result = repository.uploadFile(
            conversationId,
            UploadSource.fromBytes("report.txt", "hello".toByteArray()),
        )

        assertEquals(2, calls)
        assertTrue(result is ApiResult.Failure)
        val error = (result as ApiResult.Failure).error
        assertTrue(error is com.rollinkxx.allhands.data.api.ApiError.UploadFailed)
        val upload = error as com.rollinkxx.allhands.data.api.ApiError.UploadFailed
        assertEquals(UploadStage.WORKSPACE, upload.stage)
        assertTrue(upload.reason.contains("60"))
    }

    @Test
    fun `upload stage is never retried automatically`() = runTest {
        var uploads = 0
        val server = object : AgentServerApi {
            override suspend fun workspaceDirectory(
                endpoint: AgentServerEndpoint,
                sessionApiKey: String,
            ): ApiResult<String> = ApiResult.Success("/workspace/project/allhands")

            override suspend fun uploadFile(
                endpoint: AgentServerEndpoint,
                sessionApiKey: String,
                absolutePath: String,
                source: UploadSource,
                onProgress: (UploadProgress) -> Unit,
            ): ApiResult<UploadOutcome> {
                uploads++
                return ApiResult.Failure(com.rollinkxx.allhands.data.api.ApiError.Server(503))
            }

            override suspend fun downloadFile(
                endpoint: AgentServerEndpoint,
                sessionApiKey: String,
                absolutePath: String,
            ): ApiResult<ByteArray> = ApiResult.Success(ByteArray(0))
        }
        val repository = DefaultConversationFilesRepository(
            authRepository = FakeAuthRepository("key"),
            clientFactory = { api },
            agentServerApi = server,
        )

        repository.uploadFile(conversationId, UploadSource.fromBytes("report.txt", "hello".toByteArray()))

        assertEquals(1, uploads)
    }
}
