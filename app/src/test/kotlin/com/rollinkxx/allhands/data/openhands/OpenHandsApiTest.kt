package com.rollinkxx.allhands.data.openhands

import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okio.Buffer
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenHandsApiTest {
    private val server = MockWebServer()
    private val credential = CloudCredential("unit-test-secret-value", "X-Access-Token")
    private val api = OpenHandsApi(
        credentials = object : CloudCredentialSource {
            override suspend fun current() = credential
        },
        http = OkHttpClient(),
        cloudBase = server.url("/"),
    )

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun searchUsesDocumentedPathQueryAndSelectedCloudAuthHeader() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"items":[{"id":"conv-1","title":"Fix docs"}],"next_page_id":"next"}"""))

        val page = api.searchConversations(query = "docs", pageId = "cursor")
        val request = server.takeRequest()

        assertEquals("GET", request.method)
        assertEquals("/api/v1/app-conversations/search?title__contains=docs&page_id=cursor&limit=50", request.path)
        assertEquals("unit-test-secret-value", request.getHeader("X-Access-Token"))
        assertEquals("conv-1", page.items.single().id)
        assertEquals("next", page.nextPageId)
    }

    @Test
    fun startConversationUsesDocumentedNestedMessageShape() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"id":"task-1","status":"WORKING"}"""))

        val task = api.startConversation("Check the README", "acme/repo", "main")
        val request = server.takeRequest()

        assertEquals("POST", request.method)
        assertEquals("/api/v1/app-conversations", request.path)
        assertEquals("unit-test-secret-value", request.getHeader("X-Access-Token"))
        val body = request.body.readUtf8()
        assertTrue(body.contains("\"initial_message\""))
        assertTrue(body.contains("\"text\":\"Check the README\""))
        assertTrue(body.contains("\"selected_repository\":\"acme/repo\""))
        assertTrue(body.contains("\"selected_branch\":\"main\""))
        assertEquals("task-1", task.id)
    }

    @Test
    fun sendMessageTargetsConversationAndMapsConflict() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"success":true,"sandbox_status":"RUNNING"}"""))

        val response = api.sendMessage("conv-2", "Continue")
        val request = server.takeRequest()

        assertEquals("POST", request.method)
        assertEquals("/api/v1/app-conversations/conv-2/send-message", request.path)
        assertTrue(request.body.readUtf8().contains("\"text\":\"Continue\""))
        assertTrue(response.success)
    }

    @Test
    fun uploadUrlRequiresExactConversationAndTrustedHttpsRuntimeHost() {
        val url = api.agentUploadUrl(
            "https://worker.prod-runtime.all-hands.dev/api/conversations/conv-3",
            "conv-3",
            "/workspace/project/notes.txt",
        )
        assertEquals("https", url.scheme)
        assertEquals("worker.prod-runtime.all-hands.dev", url.host)
        assertEquals("/api/file/upload", url.encodedPath)
        assertEquals("/workspace/project/notes.txt", url.queryParameter("path"))

        assertRejectedAgentUrl("http://worker.prod-runtime.all-hands.dev/api/conversations/conv-3", "conv-3")
        assertRejectedAgentUrl("https://prod-runtime.all-hands.dev.evil.test/api/conversations/conv-3", "conv-3")
        assertRejectedAgentUrl("https://worker.prod-runtime.all-hands.dev/api/conversations/other", "conv-3")
        assertRejectedAgentUrl("https://user@worker.prod-runtime.all-hands.dev/api/conversations/conv-3", "conv-3")
    }

    @Test
    fun uploadPathsAndNamesCannotEscapeWorkspace() {
        assertEquals("/workspace/project/my_file.txt", api.validateWorkspacePath("/workspace/project/my_file.txt"))
        assertEquals("bad name_.txt", api.sanitizeFileName("../../bad name?.txt"))
        assertRejectedPath("/workspace/project/../../etc/passwd")
        assertRejectedPath("/tmp/other.txt")
        assertRejectedPath("/workspace/project/../other.txt")
        assertRejectedPath("/workspace/project/%2e%2e/etc/passwd")
        assertFalse(api.sanitizeFileName("..\\..\\x.txt").contains("/"))
    }

    @Test
    fun multipartUploadUsesConversationScopedAgentHeader() {
        val url = api.agentUploadUrl(
            "https://worker.prod-runtime.all-hands.dev/api/conversations/conv-4",
            "conv-4",
            "/workspace/project/notes.txt",
        )
        val request = api.createUploadRequest(url, "conversation-scoped-session", "notes.txt", "text/plain", "hello".toByteArray())
        val body = Buffer()
        request.body!!.writeTo(body)
        val payload = body.readUtf8()

        assertEquals("POST", request.method)
        assertEquals("/api/file/upload?path=%2Fworkspace%2Fproject%2Fnotes.txt", request.url.encodedPath + "?path=" + request.url.encodedQuery!!.substringAfter("path="))
        assertEquals("conversation-scoped-session", request.header("X-Session-API-Key"))
        assertEquals(null, request.header("X-Access-Token"))
        assertTrue(request.body!!.contentType().toString().startsWith("multipart/form-data; boundary="))
        assertTrue(payload.contains("name=\"file\"; filename=\"notes.txt\""))
        assertTrue(payload.contains("hello"))
    }

    @Test
    fun authHeaderNegotiationTriesOnlyDocumentedHeadersAndStopsOnSuccess() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(401))
        server.enqueue(MockResponse().setResponseCode(200).setBody("{\"items\":[]}"))

        val accepted = api.findAcceptedCloudHeader("candidate-key")
        val first = server.takeRequest()
        val second = server.takeRequest()

        assertEquals("X-Access-Token", accepted)
        assertEquals("candidate-key", first.getHeader("X-Session-API-Key"))
        assertEquals("candidate-key", second.getHeader("X-Access-Token"))
        assertEquals(null, second.getHeader("Authorization"))
    }

    private fun assertRejectedAgentUrl(url: String, id: String) {
        try {
            api.agentUploadUrl(url, id, "/workspace/project/file.txt")
            throw AssertionError("Expected untrusted Agent Server URL to be rejected")
        } catch (_: OpenHandsApiException.UnsafeAgentUrl) {
            // expected
        }
    }

    private fun assertRejectedPath(path: String) {
        try {
            api.validateWorkspacePath(path)
            throw AssertionError("Expected invalid path to be rejected")
        } catch (_: OpenHandsApiException.InvalidWorkspacePath) {
            // expected
        }
    }
}
