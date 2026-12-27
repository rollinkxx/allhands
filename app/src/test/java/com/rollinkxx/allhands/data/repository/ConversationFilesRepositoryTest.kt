package com.rollinkxx.allhands.data.repository

import com.rollinkxx.allhands.data.api.ApiError
import com.rollinkxx.allhands.data.api.ApiResult
import com.rollinkxx.allhands.data.api.LocalFailure
import com.rollinkxx.allhands.data.api.UploadStage
import com.rollinkxx.allhands.data.api.model.AppConversation
import com.rollinkxx.allhands.data.upload.AgentServerApi
import com.rollinkxx.allhands.data.upload.AgentServerEndpoint
import com.rollinkxx.allhands.data.upload.UploadOutcome
import com.rollinkxx.allhands.data.upload.UploadPhase
import com.rollinkxx.allhands.data.upload.UploadRules
import com.rollinkxx.allhands.data.upload.UploadSource
import com.rollinkxx.allhands.testing.FakeAgentServerApi
import com.rollinkxx.allhands.testing.FakeAuthRepository
import com.rollinkxx.allhands.testing.FakeOpenHandsApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ConversationFilesRepositoryTest {

    private val conversationId = "conv_1"
    private val api = FakeOpenHandsApi()
    private val agentServer = FakeAgentServerApi()

    private fun conversation(
        conversationUrl: String? = "https://sandbox.prod-runtime.all-hands.dev/api/conversations/$conversationId",
        sessionApiKey: String? = "session-key-123",
    ) = AppConversation(
        id = conversationId,
        conversationUrl = conversationUrl,
        sessionApiKey = sessionApiKey,
    )

    private fun repository(
        apiKey: String? = "cloud-key",
        factoryCalls: (() -> Unit)? = null,
    ) = DefaultConversationFilesRepository(
        authRepository = FakeAuthRepository(apiKey = apiKey),
        clientFactory = {
            factoryCalls?.invoke()
            api
        },
        agentServerApi = agentServer,
    )

    @Test
    fun `missing cloud key yields unauthorized before any request`() = runTest {
        var factoryCalls = 0
        val repository = repository(apiKey = null) { factoryCalls++ }

        val result = repository.uploadFile(conversationId, UploadSource.fromBytes("report.txt", byteArrayOf(1)))

        assertEquals(ApiResult.Failure(ApiError.Unauthorized), result)
        assertEquals(0, factoryCalls)
    }

    @Test
    fun `empty and oversized files are rejected before the network`() = runTest {
        val repository = repository()

        assertEquals(
            ApiResult.Failure(ApiError.Local(LocalFailure.EmptyFile)),
            repository.uploadFile(conversationId, UploadSource.fromBytes("empty.txt", ByteArray(0))),
        )
        val oversized = UploadSource("big.bin", UploadRules.MAX_UPLOAD_BYTES + 1, "application/octet-stream") {
            error("stream must not be opened")
        }
        assertEquals(
            ApiResult.Failure(ApiError.Local(LocalFailure.FileTooLarge)),
            repository.uploadFile(conversationId, oversized),
        )
        assertTrue(agentServer.workspaceCalls.isEmpty())
        assertTrue(agentServer.uploadCalls.isEmpty())
    }

    @Test
    fun `traversal in the file name is rejected`() = runTest {
        val repository = repository()

        assertEquals(
            ApiResult.Failure(ApiError.Local(LocalFailure.InvalidFileName)),
            repository.uploadFile(conversationId, UploadSource.fromBytes("../escape.txt", byteArrayOf(1))),
        )
        assertTrue(agentServer.uploadCalls.isEmpty())
    }

    @Test
    fun `unknown conversation maps to not found`() = runTest {
        api.conversationsResult = ApiResult.Success(emptyList())

        val result = repository().uploadFile(conversationId, UploadSource.fromBytes("report.txt", byteArrayOf(1)))

        assertEquals(ApiResult.Failure(ApiError.NotFound), result)
        assertTrue(agentServer.workspaceCalls.isEmpty())
    }

    @Test
    fun `untrusted or insecure conversation urls never reach the agent server`() = runTest {
        val repository = repository()

        api.conversationsResult = ApiResult.Success(
            listOf(conversation(conversationUrl = "https://evil.example.com/api/conversations/$conversationId")),
        )
        assertEquals(
            ApiResult.Failure(ApiError.Local(LocalFailure.UntrustedAgentServer)),
            repository.uploadFile(conversationId, UploadSource.fromBytes("report.txt", byteArrayOf(1))),
        )

        api.conversationsResult = ApiResult.Success(
            listOf(
                conversation(
                    conversationUrl = "http://sandbox.prod-runtime.all-hands.dev/api/conversations/$conversationId",
                ),
            ),
        )
        assertEquals(
            ApiResult.Failure(ApiError.Local(LocalFailure.UntrustedAgentServer)),
            repository.uploadFile(conversationId, UploadSource.fromBytes("report.txt", byteArrayOf(1))),
        )
        assertTrue(agentServer.workspaceCalls.isEmpty())
    }

    @Test
    fun `missing session key is reported before the agent server call`() = runTest {
        api.conversationsResult = ApiResult.Success(listOf(conversation(sessionApiKey = null)))

        val result = repository().uploadFile(conversationId, UploadSource.fromBytes("report.txt", byteArrayOf(1)))

        assertEquals(ApiResult.Failure(ApiError.Local(LocalFailure.MissingSessionKey)), result)
        assertTrue(agentServer.workspaceCalls.isEmpty())
    }

    @Test
    fun `invalid workspace directory is rejected`() = runTest {
        api.conversationsResult = ApiResult.Success(listOf(conversation()))
        agentServer.workspaceResult = ApiResult.Success("relative/dir")

        val result = repository().uploadFile(conversationId, UploadSource.fromBytes("report.txt", byteArrayOf(1)))

        assertEquals(ApiResult.Failure(ApiError.Local(LocalFailure.InvalidUploadPath)), result)
        assertTrue(agentServer.uploadCalls.isEmpty())
    }

    @Test
    fun `uploads into the sanitized workspace path with the session key`() = runTest {
        api.conversationsResult = ApiResult.Success(listOf(conversation()))
        agentServer.workspaceResult = ApiResult.Success("/workspace/project/allhands/")
        val source = UploadSource.fromBytes("  report.txt  ", "hello".encodeToByteArray(), "text/plain")

        val result = repository().uploadFile(conversationId, source)

        assertEquals(ApiResult.Success(UploadOutcome(verified = true)), result)
        assertEquals(1, agentServer.workspaceCalls.size)
        val (endpoint, sessionKey) = agentServer.workspaceCalls.single()
        assertEquals("https://sandbox.prod-runtime.all-hands.dev/", endpoint.baseUrl.toString())
        assertEquals("session-key-123", sessionKey)

        val upload = agentServer.uploadCalls.single()
        assertEquals("/workspace/project/allhands/uploads/report.txt", upload.workspaceAbsolutePath)
        assertEquals("report.txt", upload.source.fileName)
        assertEquals(5L, upload.source.lengthBytes)
        assertEquals("text/plain", upload.source.contentType)
        assertEquals("hello", upload.source.openStream().bufferedReader().use { it.readText() })
    }

    @Test
    fun `upload reports every stage in order`() = runTest {
        api.conversationsResult = ApiResult.Success(listOf(conversation()))
        val phases = mutableListOf<UploadPhase>()

        repository().uploadFile(
            conversationId,
            UploadSource.fromBytes("report.txt", "hello".encodeToByteArray()),
        ) { progress -> phases += progress.phase }

        assertEquals(
            listOf(
                UploadPhase.RESOLVING,
                UploadPhase.WORKSPACE,
                UploadPhase.UPLOADING,
                UploadPhase.VERIFYING,
            ),
            phases,
        )
    }

    @Test
    fun `workspace stage times out with a phase-specific failure`() = runTest {
        api.conversationsResult = ApiResult.Success(listOf(conversation()))
        val slowServer = object : AgentServerApi {
            override suspend fun workspaceDirectory(
                endpoint: AgentServerEndpoint,
                sessionApiKey: String,
            ): ApiResult<String> {
                delay(70_000)
                return ApiResult.Success("/workspace/project/allhands")
            }

            override suspend fun uploadFile(
                endpoint: AgentServerEndpoint,
                sessionApiKey: String,
                absolutePath: String,
                source: UploadSource,
                onProgress: (com.rollinkxx.allhands.data.upload.UploadProgress) -> Unit,
            ): ApiResult<UploadOutcome> =
                ApiResult.Success(UploadOutcome(verified = true))

            override suspend fun downloadFile(
                endpoint: AgentServerEndpoint,
                sessionApiKey: String,
                absolutePath: String,
            ): ApiResult<ByteArray> = ApiResult.Success(ByteArray(0))
        }
        val repository = DefaultConversationFilesRepository(
            authRepository = FakeAuthRepository(apiKey = "cloud-key"),
            clientFactory = { api },
            agentServerApi = slowServer,
        )

        val result = repository.uploadFile(
            conversationId,
            UploadSource.fromBytes("report.txt", "hello".toByteArray()),
        )

        assertTrue(result is ApiResult.Failure)
        val error = (result as ApiResult.Failure).error
        assertTrue(error is ApiError.UploadFailed)
        val upload = error as ApiError.UploadFailed
        assertEquals(UploadStage.WORKSPACE, upload.stage)
        assertTrue(upload.reason.contains("60"))
    }

    @Test
    fun `agent server failures are propagated`() = runTest {
        api.conversationsResult = ApiResult.Success(listOf(conversation()))
        agentServer.uploadResult = ApiResult.Failure(ApiError.Server(500))

        val result = repository().uploadFile(conversationId, UploadSource.fromBytes("report.txt", byteArrayOf(1)))

        assertEquals(ApiResult.Failure(ApiError.Server(500)), result)
    }

    @Test
    fun `workspace lookup failure stops before upload`() = runTest {
        api.conversationsResult = ApiResult.Success(listOf(conversation()))
        agentServer.workspaceResult = ApiResult.Failure(ApiError.Unauthorized)

        val result = repository().uploadFile(conversationId, UploadSource.fromBytes("report.txt", byteArrayOf(1)))

        assertEquals(ApiResult.Failure(ApiError.Unauthorized), result)
        assertTrue(agentServer.uploadCalls.isEmpty())
    }
}
