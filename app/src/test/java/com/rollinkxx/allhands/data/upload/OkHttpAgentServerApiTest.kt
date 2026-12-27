package com.rollinkxx.allhands.data.upload

import com.rollinkxx.allhands.data.api.ApiError
import com.rollinkxx.allhands.data.api.ApiResult
import com.rollinkxx.allhands.data.api.UploadStage
import kotlinx.coroutines.runBlocking
import okhttp3.Headers.Companion.headersOf
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class OkHttpAgentServerApiTest {

    private lateinit var server: MockWebServer
    private lateinit var endpoint: AgentServerEndpoint
    private val path = "/workspace/project/allhands/uploads/report.txt"
    private val sessionKey = "session-key-123"

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        endpoint = AgentServerEndpoint(baseUrl = server.url("/"), conversationId = "conv-1")
    }

    @After
    fun tearDown() {
        server.close()
    }

    private fun api() = OkHttpAgentServerApi()

    private fun source(text: String = "hello") =
        UploadSource.fromBytes("report.txt", text.encodeToByteArray(), "text/plain")

    private fun failure(result: ApiResult<UploadOutcome>): ApiError.UploadFailed {
        assertTrue("expected failure but was $result", result is ApiResult.Failure)
        val error = (result as ApiResult.Failure).error
        assertTrue("expected UploadFailed but was $error", error is ApiError.UploadFailed)
        return error as ApiError.UploadFailed
    }

    @Test
    fun `workspace directory does not follow redirects to another host`() = runBlocking {
        val redirectServer = MockWebServer()
        redirectServer.start()
        redirectServer.enqueue(
            MockResponse(code = 200, body = """{"workspace":{"working_dir":"/tmp"}}"""),
        )
        try {
            server.enqueue(
                MockResponse(
                    code = 302,
                    headers = headersOf("Location", redirectServer.url("/capture").toString()),
                ),
            )

            val result = api().workspaceDirectory(endpoint, sessionKey)

            assertTrue("redirect response must be rejected", result is ApiResult.Failure)
            assertEquals(0, redirectServer.requestCount)
            assertEquals(sessionKey, server.takeRequest().headers["X-Session-API-Key"])
        } finally {
            redirectServer.close()
        }
    }

    @Test
    fun `injected client cannot re-enable redirects for session credentials`() = runBlocking {
        val redirectServer = MockWebServer()
        redirectServer.start()
        redirectServer.enqueue(
            MockResponse(code = 200, body = """{"workspace":{"working_dir":"/tmp"}}"""),
        )
        try {
            server.enqueue(
                MockResponse(
                    code = 302,
                    headers = headersOf("Location", redirectServer.url("/capture").toString()),
                ),
            )
            val permissiveClient = okhttp3.OkHttpClient.Builder()
                .followRedirects(true)
                .build()
            val injectedApi = OkHttpAgentServerApi(httpClient = permissiveClient)

            val result = injectedApi.workspaceDirectory(endpoint, sessionKey)

            assertTrue("injected client's redirect setting must be overridden", result is ApiResult.Failure)
            assertEquals(0, redirectServer.requestCount)
            assertEquals(sessionKey, server.takeRequest().headers["X-Session-API-Key"])
        } finally {
            redirectServer.close()
        }
    }

    @Test
    fun `download does not follow redirects to another host`() = runBlocking {
        val redirectServer = MockWebServer()
        redirectServer.start()
        redirectServer.enqueue(MockResponse(code = 200, body = "redirected"))
        try {
            server.enqueue(
                MockResponse(
                    code = 302,
                    headers = headersOf("Location", redirectServer.url("/capture").toString()),
                ),
            )

            val result = api().downloadFile(endpoint, sessionKey, path)

            assertTrue("redirect response must be rejected", result is ApiResult.Failure)
            assertEquals(0, redirectServer.requestCount)
            assertEquals(sessionKey, server.takeRequest().headers["X-Session-API-Key"])
        } finally {
            redirectServer.close()
        }
    }

    @Test
    fun `upload does not follow redirects to another host`() = runBlocking {
        val redirectServer = MockWebServer()
        redirectServer.start()
        redirectServer.enqueue(MockResponse(code = 500, body = "redirected"))
        try {
            server.enqueue(
                MockResponse(
                    code = 302,
                    headers = headersOf("Location", redirectServer.url("/capture").toString()),
                ),
            )

            val error = failure(api().uploadFile(endpoint, sessionKey, path, source()))

            assertEquals(302, error.httpStatus)
            assertEquals(0, redirectServer.requestCount)
            assertEquals(sessionKey, server.takeRequest().headers["X-Session-API-Key"])
        } finally {
            redirectServer.close()
        }
    }

    @Test
    fun `success uses one range request and never HEAD or a full GET`() = runBlocking {
        server.enqueue(MockResponse(code = 200, body = """{"success":true,"file_size":5}"""))
        server.enqueue(
            MockResponse(
                code = 206,
                headers = headersOf("Content-Range", "bytes 0-0/5"),
                body = "h",
            ),
        )

        val result = api().uploadFile(endpoint, sessionKey, path, source())

        assertEquals(ApiResult.Success(UploadOutcome(verified = true)), result)
        val upload = server.takeRequest()
        assertEquals("POST", upload.method)
        assertEquals("/api/file/upload", upload.url.encodedPath)
        assertEquals(path, upload.url.queryParameter("path"))
        assertEquals(sessionKey, upload.headers["X-Session-API-Key"])
        assertTrue(upload.body?.utf8().orEmpty().contains("filename=\"report.txt\""))

        val verify = server.takeRequest()
        assertEquals("GET", verify.method)
        assertEquals("bytes=0-0", verify.headers["Range"])
        assertEquals("/api/file/download", verify.url.encodedPath)
        assertEquals(path, verify.url.queryParameter("path"))
        assertEquals(2, server.requestCount)
    }

    @Test
    fun `ignored range is unverified and never downloads the file`() = runBlocking {
        server.enqueue(MockResponse(code = 200, body = """{"success":true,"file_size":5}"""))
        server.enqueue(MockResponse(code = 200, body = "hello"))

        val result = api().uploadFile(endpoint, sessionKey, path, source())

        assertEquals(ApiResult.Success(UploadOutcome(verified = false)), result)
        assertEquals(2, server.requestCount)
        assertEquals("POST", server.takeRequest().method)
        assertEquals("GET", server.takeRequest().method)
    }

    @Test
    fun `405 on range is unverified not a failure`() = runBlocking {
        server.enqueue(MockResponse(code = 200, body = """{"success":true,"file_size":5}"""))
        server.enqueue(MockResponse(code = 405, body = ""))

        val result = api().uploadFile(endpoint, sessionKey, path, source())

        assertEquals(ApiResult.Success(UploadOutcome(verified = false)), result)
        assertEquals(2, server.requestCount)
    }

    @Test
    fun `range 404 is a verification failure`() = runBlocking {
        server.enqueue(MockResponse(code = 200, body = """{"success":true,"file_size":5}"""))
        server.enqueue(MockResponse(code = 404, body = """{"detail":"file not found"}"""))

        val error = failure(api().uploadFile(endpoint, sessionKey, path, source()))

        assertEquals(UploadStage.VERIFY_FILE, error.stage)
        assertEquals(404, error.httpStatus)
        assertTrue(error.reason.contains("range verification failed"))
        assertEquals(2, server.requestCount)
    }

    @Test
    fun `range with the wrong total is a verification failure`() = runBlocking {
        server.enqueue(MockResponse(code = 200, body = """{"success":true,"file_size":5}"""))
        server.enqueue(
            MockResponse(
                code = 206,
                headers = headersOf("Content-Range", "bytes 0-0/3"),
                body = "h",
            ),
        )

        val error = failure(api().uploadFile(endpoint, sessionKey, path, source()))

        assertEquals(UploadStage.VERIFY_FILE, error.stage)
        assertTrue(error.reason.contains("3 bytes"))
        assertTrue(error.reason.contains("expected 5"))
    }

    @Test
    fun `upload reports progress for bytes and verification`() = runBlocking {
        server.enqueue(MockResponse(code = 200, body = """{"success":true,"file_size":5}"""))
        server.enqueue(
            MockResponse(
                code = 206,
                headers = headersOf("Content-Range", "bytes 0-0/5"),
                body = "h",
            ),
        )
        val phases = mutableListOf<UploadPhase>()
        val sent = mutableListOf<Long>()

        api().uploadFile(endpoint, sessionKey, path, source()) { progress ->
            phases += progress.phase
            sent += progress.bytesSent
        }

        assertTrue(phases.contains(UploadPhase.UPLOADING))
        assertTrue(phases.contains(UploadPhase.VERIFYING))
        assertTrue(sent.contains(5L))
    }

    @Test
    fun `200 with success false is a failure and never verifies`() = runBlocking {
        server.enqueue(MockResponse(code = 200, body = """{"success":false,"file_size":5}"""))

        val error = failure(api().uploadFile(endpoint, sessionKey, path, source()))

        assertEquals(UploadStage.UPLOAD_RESPONSE, error.stage)
        assertEquals(200, error.httpStatus)
        assertEquals(path, error.path)
        assertTrue(error.reason.contains("success=true"))
        assertTrue(error.responseBody.orEmpty().contains("\"success\":false"))
        assertEquals(1, server.requestCount)
    }

    @Test
    fun `200 with a different file_size is a failure and never verifies`() = runBlocking {
        server.enqueue(MockResponse(code = 200, body = """{"success":true,"file_size":3}"""))

        val error = failure(api().uploadFile(endpoint, sessionKey, path, source()))

        assertEquals(UploadStage.UPLOAD_RESPONSE, error.stage)
        assertEquals(200, error.httpStatus)
        assertTrue(error.reason.contains("3 bytes"))
        assertTrue(error.reason.contains("expected 5"))
        assertEquals(1, server.requestCount)
    }

    @Test
    fun `diagnostics never expose the session key`() = runBlocking {
        server.enqueue(
            MockResponse(
                code = 200,
                body = """{"success":false,"file_size":5,"detail":"$sessionKey"}""",
            ),
        )

        val error = failure(api().uploadFile(endpoint, sessionKey, path, source()))

        assertTrue(error.responseBody.orEmpty().contains("[redacted]"))
        assertTrue(!error.responseBody.orEmpty().contains(sessionKey))
    }
}
