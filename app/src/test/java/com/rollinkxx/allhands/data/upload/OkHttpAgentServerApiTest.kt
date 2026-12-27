package com.rollinkxx.allhands.data.upload

import com.rollinkxx.allhands.data.api.ApiError
import com.rollinkxx.allhands.data.api.ApiResult
import com.rollinkxx.allhands.data.api.UploadStage
import kotlinx.coroutines.test.runTest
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

    private fun failure(result: ApiResult<Unit>): ApiError.UploadFailed {
        assertTrue("expected failure but was $result", result is ApiResult.Failure)
        val error = (result as ApiResult.Failure).error
        assertTrue("expected UploadFailed but was $error", error is ApiError.UploadFailed)
        return error as ApiError.UploadFailed
    }

    @Test
    fun `success requires matching file_size and a verified download`() = runTest {
        server.enqueue(MockResponse(code = 200, body = """{"success":true,"file_size":5}"""))
        server.enqueue(MockResponse(code = 200, body = "hello"))

        val result = api().uploadFile(endpoint, sessionKey, path, source())

        assertEquals(ApiResult.Success(Unit), result)
        val upload = server.takeRequest()
        assertEquals("POST", upload.method)
        assertEquals("/api/file/upload", upload.url.encodedPath)
        assertEquals(path, upload.url.queryParameter("path"))
        assertEquals(sessionKey, upload.headers["X-Session-API-Key"])
        assertTrue(upload.body?.utf8().orEmpty().contains("filename=\"report.txt\""))

        val verify = server.takeRequest()
        assertEquals("GET", verify.method)
        assertEquals("/api/file/download", verify.url.encodedPath)
        assertEquals(path, verify.url.queryParameter("path"))
        assertEquals(sessionKey, verify.headers["X-Session-API-Key"])
    }

    @Test
    fun `200 with success false is a failure and never verifies`() = runTest {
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
    fun `200 with a different file_size is a failure and never verifies`() = runTest {
        server.enqueue(MockResponse(code = 200, body = """{"success":true,"file_size":3}"""))

        val error = failure(api().uploadFile(endpoint, sessionKey, path, source()))

        assertEquals(UploadStage.UPLOAD_RESPONSE, error.stage)
        assertEquals(200, error.httpStatus)
        assertTrue(error.reason.contains("3 bytes"))
        assertTrue(error.reason.contains("expected 5"))
        assertTrue(error.responseBody.orEmpty().contains("\"file_size\":3"))
        assertEquals(1, server.requestCount)
    }

    @Test
    fun `200 upload with a 404 verification download is a failure`() = runTest {
        server.enqueue(MockResponse(code = 200, body = """{"success":true,"file_size":5}"""))
        server.enqueue(MockResponse(code = 404, body = """{"detail":"file not found"}"""))

        val error = failure(api().uploadFile(endpoint, sessionKey, path, source()))

        assertEquals(UploadStage.VERIFY_FILE, error.stage)
        assertEquals(404, error.httpStatus)
        assertEquals(path, error.path)
        assertTrue(error.reason.contains("verification download failed"))
        assertTrue(error.responseBody.orEmpty().contains("file not found"))
        assertEquals(2, server.requestCount)
    }

    @Test
    fun `verified download with a different size is a failure`() = runTest {
        server.enqueue(MockResponse(code = 200, body = """{"success":true,"file_size":5}"""))
        server.enqueue(MockResponse(code = 200, body = "hel"))

        val error = failure(api().uploadFile(endpoint, sessionKey, path, source()))

        assertEquals(UploadStage.VERIFY_FILE, error.stage)
        assertEquals(200, error.httpStatus)
        assertTrue(error.reason.contains("3"))
        assertTrue(error.reason.contains("expected 5"))
    }

    @Test
    fun `diagnostics never expose the session key`() = runTest {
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
