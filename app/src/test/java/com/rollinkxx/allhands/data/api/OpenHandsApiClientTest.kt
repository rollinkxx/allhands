package com.rollinkxx.allhands.data.api

import com.rollinkxx.allhands.data.api.model.ConversationMessageRequest
import com.rollinkxx.allhands.data.api.model.MessageTextPart
import com.rollinkxx.allhands.data.api.model.StartConversationRequest
import java.net.ConnectException
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.Headers.Companion.headersOf
import okhttp3.HttpUrl
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class OpenHandsApiClientTest {

    private lateinit var server: MockWebServer
    private lateinit var baseUrl: HttpUrl

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        baseUrl = server.url("/")
    }

    @After
    fun tearDown() {
        server.close()
    }

    private fun api(key: String = API_KEY) = OpenHandsApiClient(apiKey = key, baseUrl = baseUrl)

    @Test
    fun `currentUser sends bearer token and parses body`() = runTest {
        server.enqueue(
            MockResponse(
                code = 200,
                body = """{"id":"user_1","email":"dev@example.com","name":"Dev","org_id":"org_1"}""",
            ),
        )

        val result = api().currentUser()

        assertTrue(result is ApiResult.Success)
        val user = (result as ApiResult.Success).value
        assertEquals("user_1", user.id)
        assertEquals("dev@example.com", user.email)

        val request = server.takeRequest()
        assertEquals("GET", request.method)
        assertEquals("/api/v1/users/me", request.url.encodedPath)
        assertEquals("Bearer $API_KEY", request.headers["Authorization"])
        assertEquals("application/json", request.headers["Accept"])
    }

    @Test
    fun `searchAppConversations sends limit and parses page`() = runTest {
        server.enqueue(
            MockResponse(
                code = 200,
                body = """
                    {
                      "items": [
                        {
                          "id": "conv_01",
                          "title": "Build the Android app",
                          "sandbox_status": "RUNNING",
                          "execution_status": "IDLE",
                          "selected_repository": "rollinkxx/allhands",
                          "selected_branch": "feat/android-greenfield",
                          "created_at": "2026-12-26T10:00:00Z",
                          "updated_at": "2026-12-26T10:05:00Z",
                          "conversation_url": "https://app.all-hands.dev/conversations/conv_01",
                          "metrics": {"total_cost": 0.12},
                          "unexpected_field": "ignored"
                        }
                      ],
                      "next_page_id": "page_2"
                    }
                """.trimIndent(),
            ),
        )

        val result = api().searchAppConversations(limit = 5, pageId = "page_1")

        assertTrue(result is ApiResult.Success)
        val page = (result as ApiResult.Success).value
        assertEquals(1, page.items.size)
        assertEquals("conv_01", page.items.single().id)
        assertEquals("page_2", page.nextPageId)

        val request = server.takeRequest()
        assertEquals("/api/v1/app-conversations/search", request.url.encodedPath)
        assertEquals("5", request.url.queryParameter("limit"))
        assertEquals("page_1", request.url.queryParameter("page_id"))
    }

    @Test
    fun `searchAppConversations sends title filter when provided`() = runTest {
        server.enqueue(MockResponse(code = 200, body = """{"items":[],"next_page_id":null}"""))

        val result = api().searchAppConversations(limit = 5, titleQuery = "  android  ")

        assertTrue(result is ApiResult.Success)
        val request = server.takeRequest()
        assertEquals("android", request.url.queryParameter("title__contains"))
    }

    @Test
    fun `searchAppConversations omits blank title filter`() = runTest {
        server.enqueue(MockResponse(code = 200, body = """{"items":[]}"""))

        api().searchAppConversations(limit = 5, titleQuery = "   ")

        assertNull(server.takeRequest().url.queryParameter("title__contains"))
    }

    @Test
    fun `searchAppConversations sends the updated activity filter`() = runTest {
        server.enqueue(MockResponse(code = 200, body = """{"items":[]}"""))

        api().searchAppConversations(
            limit = 100,
            updatedAfter = "2026-11-27T04:11:00Z",
        )

        val request = server.takeRequest()
        assertEquals("100", request.url.queryParameter("limit"))
        assertEquals("2026-11-27T04:11:00Z", request.url.queryParameter("updated_at__gte"))
    }

    @Test
    fun `sendMessage posts the documented text body`() = runTest {
        server.enqueue(MockResponse(code = 200, body = """{"success":true,"sandbox_status":"RUNNING"}"""))

        val result = api().sendMessage(conversationId = "conv-1", text = "hello there")

        assertTrue(result is ApiResult.Success)
        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/api/v1/app-conversations/conv-1/send-message", request.url.encodedPath)
        assertEquals("Bearer $API_KEY", request.headers["Authorization"])
        assertEquals("application/json; charset=utf-8", request.headers["Content-Type"])
        assertEquals(
            """{"content":[{"type":"text","text":"hello there"}]}""",
            request.body?.utf8(),
        )
    }

    @Test
    fun `sendMessage sends a five thousand character message without truncation`() = runTest {
        server.enqueue(MockResponse(code = 200, body = """{"success":true}"""))
        val text = buildString {
            repeat(4_980) { index -> append(('a'.code + index % 26).toChar()) }
            append("END-MARKER")
        }
        assertEquals(4_990, text.length)

        val result = api().sendMessage(conversationId = "conv-1", text = text)

        assertTrue(result is ApiResult.Success)
        val body = server.takeRequest().body?.utf8().orEmpty()
        val sent = kotlinx.serialization.json.Json
            .parseToJsonElement(body)
            .let { it as kotlinx.serialization.json.JsonObject }
            .getValue("content")
            .let { it as kotlinx.serialization.json.JsonArray }[0]
            .let { it as kotlinx.serialization.json.JsonObject }
            .getValue("text")
            .let { it as kotlinx.serialization.json.JsonPrimitive }
            .content
        assertEquals(text.length, sent.length)
        assertEquals(text, sent)
        assertTrue(sent.endsWith("END-MARKER"))
    }

    @Test
    fun `sendMessage maps gone and conflict without retrying`() = runTest {
        server.enqueue(MockResponse(code = 409, body = """{"detail":"finished"}"""))
        server.enqueue(MockResponse(code = 410, body = """{"detail":"deleted"}"""))

        assertEquals(ApiResult.Failure(ApiError.Conflict), api().sendMessage("conv-1", "x"))
        assertEquals(ApiResult.Failure(ApiError.Gone), api().sendMessage("conv-1", "x"))
        assertEquals(2, server.requestCount)
    }

    @Test
    fun `getAppConversations sends ids and accepts items wrapper`() = runTest {
        server.enqueue(MockResponse(code = 200, body = """{"items":[{"id":"conv_a"},{"id":"conv_b"}]}"""))

        val result = api().getAppConversations(listOf("conv_a", "conv_b"))

        assertTrue(result is ApiResult.Success)
        val conversations = (result as ApiResult.Success).value
        assertEquals(listOf("conv_a", "conv_b"), conversations.map { it.id })

        val request = server.takeRequest()
        assertEquals("/api/v1/app-conversations", request.url.encodedPath)
        assertEquals("conv_a,conv_b", request.url.queryParameter("ids"))
    }

    @Test
    fun `getAppConversations accepts bare array payload`() = runTest {
        server.enqueue(MockResponse(code = 200, body = """[{"id":"conv_a"}]"""))

        val result = api().getAppConversations(listOf("conv_a"))

        assertTrue(result is ApiResult.Success)
        assertEquals("conv_a", (result as ApiResult.Success).value.single().id)
    }

    @Test
    fun `searchConversationEvents requests the newest page first`() = runTest {
        server.enqueue(
            MockResponse(
                code = 200,
                body = """{"items":[{"id":"evt_1","kind":"ActionEvent","value":{"command":"ls"}}]}""",
            ),
        )

        val result = api().searchConversationEvents(conversationId = "conv-1", limit = 7)

        assertTrue(result is ApiResult.Success)
        assertEquals("evt_1", (result as ApiResult.Success).value.items.single().id)

        val request = server.takeRequest()
        assertEquals("/api/v1/conversation/conv-1/events/search", request.url.encodedPath)
        assertEquals("7", request.url.queryParameter("limit"))
        assertEquals(
            OpenHandsApi.EVENT_SORT_ORDER_NEWEST_FIRST,
            request.url.queryParameter("sort_order"),
        )
        assertEquals("TIMESTAMP_DESC", request.url.queryParameter("sort_order"))
    }

    @Test
    fun `searchConversationEvents forwards the page cursor with newest first`() = runTest {
        server.enqueue(MockResponse(code = 200, body = """{"items":[],"next_page_id":null}"""))

        api().searchConversationEvents(conversationId = "conv-1", limit = 3, pageId = "cursor-2")

        val request = server.takeRequest()
        assertEquals("3", request.url.queryParameter("limit"))
        assertEquals("cursor-2", request.url.queryParameter("page_id"))
        assertEquals("TIMESTAMP_DESC", request.url.queryParameter("sort_order"))
    }

    @Test
    fun `auth and client status codes map to typed errors`() = runTest {
        val expectations = listOf(
            401 to ApiError.Unauthorized,
            403 to ApiError.Forbidden,
            404 to ApiError.NotFound,
            409 to ApiError.Conflict,
        )

        for ((status, expected) in expectations) {
            server.enqueue(MockResponse(code = status, body = """{"detail":"error"}"""))

            val result = api().currentUser()

            assertTrue("status $status should fail", result is ApiResult.Failure)
            assertEquals("status $status", expected, (result as ApiResult.Failure).error)
            assertEquals("/api/v1/users/me", server.takeRequest().url.encodedPath)
        }
    }

    @Test
    fun `rate limited response carries retry after seconds`() = runTest {
        server.enqueue(
            MockResponse(
                code = 429,
                headers = headersOf("Retry-After", "42"),
                body = """{"detail":"slow down"}""",
            ),
        )

        val result = api().searchAppConversations(limit = 1)

        assertTrue(result is ApiResult.Failure)
        assertEquals(
            ApiError.RateLimited(retryAfterSeconds = 42),
            (result as ApiResult.Failure).error,
        )
    }

    @Test
    fun `rate limited response without retry after header keeps null`() = runTest {
        server.enqueue(MockResponse(code = 429, body = ""))

        val result = api().searchAppConversations(limit = 1)

        assertEquals(
            ApiError.RateLimited(retryAfterSeconds = null),
            (result as ApiResult.Failure).error,
        )
    }

    @Test
    fun `server errors map to Server error with status code`() = runTest {
        for (status in listOf(500, 502, 503)) {
            server.enqueue(MockResponse(code = status, body = ""))

            val result = api().currentUser()

            assertEquals(ApiError.Server(status), (result as ApiResult.Failure).error)
            server.takeRequest()
        }
    }

    @Test
    fun `unknown status maps to UnexpectedStatus`() = runTest {
        server.enqueue(MockResponse(code = 418, body = ""))

        val result = api().currentUser()

        assertEquals(ApiError.UnexpectedStatus(418), (result as ApiResult.Failure).error)
    }

    @Test
    fun `io failure maps to Network error`() = runTest {
        val offlineBaseUrl = baseUrl
        server.close()

        val result = OpenHandsApiClient(apiKey = API_KEY, baseUrl = offlineBaseUrl).currentUser()

        assertTrue(result is ApiResult.Failure)
        val error = (result as ApiResult.Failure).error
        assertTrue("expected Network error but was $error", error is ApiError.Network)
        assertTrue(
            "connection refusal should surface as IOException",
            (error as ApiError.Network).cause is ConnectException,
        )
    }

    @Test
    fun `malformed json maps to Serialization error`() = runTest {
        server.enqueue(MockResponse(code = 200, body = "this is not json"))

        val result = api().currentUser()

        assertTrue(result is ApiResult.Failure)
        val error = (result as ApiResult.Failure).error
        assertTrue("expected Serialization error but was $error", error is ApiError.Serialization)
    }

    @Test
    fun `missing required field maps to Serialization error`() = runTest {
        server.enqueue(MockResponse(code = 200, body = """{"items":[{"title":"no id here"}]}"""))

        val result = api().searchAppConversations(limit = 1)

        assertTrue(result is ApiResult.Failure)
        assertTrue((result as ApiResult.Failure).error is ApiError.Serialization)
    }

    @Test
    fun `unexpected payload shape for ids lookup maps to Serialization error`() = runTest {
        server.enqueue(MockResponse(code = 200, body = """"a string""""))

        val result = api().getAppConversations(listOf("conv_a"))

        assertTrue(result is ApiResult.Failure)
        assertTrue((result as ApiResult.Failure).error is ApiError.Serialization)
    }

    @Test
    fun `startAppConversation posts the documented body and parses the start task`() = runTest {
        server.enqueue(
            MockResponse(
                code = 200,
                body = """
                    {
                      "id": "task_1",
                      "status": "WORKING",
                      "detail": null,
                      "app_conversation_id": null,
                      "created_at": "2026-12-26T10:00:00Z",
                      "request": {"selected_repository": "owner/repo"},
                      "unknown_field": "ignored"
                    }
                """.trimIndent(),
            ),
        )
        val request = StartConversationRequest(
            initialMessage = ConversationMessageRequest(
                content = listOf(MessageTextPart(type = "text", text = "do it")),
            ),
            selectedRepository = "owner/repo",
            selectedBranch = "main",
            title = "My task",
        )

        val result = api().startAppConversation(request)

        assertTrue(result is ApiResult.Success)
        val task = (result as ApiResult.Success).value
        assertEquals("task_1", task.id)
        assertEquals("WORKING", task.status)
        assertNull(task.appConversationId)

        val recorded = server.takeRequest()
        assertEquals("POST", recorded.method)
        assertEquals("/api/v1/app-conversations", recorded.url.encodedPath)
        assertEquals("Bearer $API_KEY", recorded.headers["Authorization"])
        assertEquals("application/json; charset=utf-8", recorded.headers["Content-Type"])
        assertEquals(
            """{"initial_message":{"content":[{"type":"text","text":"do it"}]},""" +
                """"selected_repository":"owner/repo","selected_branch":"main","title":"My task"}""",
            recorded.body?.utf8(),
        )
    }

    @Test
    fun `startAppConversation omits blank optional fields`() = runTest {
        server.enqueue(MockResponse(code = 200, body = """{"id":"task_1","status":"WORKING"}"""))

        api().startAppConversation(
            StartConversationRequest(
                initialMessage = ConversationMessageRequest(listOf(MessageTextPart(type = "text", text = "only text"))),
            ),
        )

        assertEquals(
            """{"initial_message":{"content":[{"type":"text","text":"only text"}]}}""",
            server.takeRequest().body?.utf8(),
        )
    }

    @Test
    fun `getStartTasks sends ids and skips null entries`() = runTest {
        server.enqueue(
            MockResponse(
                code = 200,
                body = """[{"id":"task_1","status":"READY","app_conversation_id":"conv_1"},null]""",
            ),
        )

        val result = api().getStartTasks(listOf("task_1"))

        assertTrue(result is ApiResult.Success)
        val tasks = (result as ApiResult.Success).value
        assertEquals(1, tasks.size)
        assertEquals("READY", tasks.single().status)
        assertEquals("conv_1", tasks.single().appConversationId)
        assertTrue(tasks.single().isReady)

        val recorded = server.takeRequest()
        assertEquals("/api/v1/app-conversations/start-tasks", recorded.url.encodedPath)
        assertEquals("task_1", recorded.url.queryParameter("ids"))
    }

    @Test
    fun `getStartTasks maps auth failures`() = runTest {
        server.enqueue(MockResponse(code = 401, body = """{"detail":"expired"}"""))

        val result = api().getStartTasks(listOf("task_1"))

        assertEquals(ApiResult.Failure(ApiError.Unauthorized), result)
    }

    @Test
    fun `result helpers expose value and error`() = runTest {
        server.enqueue(MockResponse(code = 200, body = """{"id":"user_1"}"""))

        val success = api().currentUser()
        assertEquals("user_1", success.getOrNull()?.id)
        assertNull(success.errorOrNull())

        server.enqueue(MockResponse(code = 401, body = ""))

        val failure = api().currentUser()
        assertEquals(ApiError.Unauthorized, failure.errorOrNull())
        assertNull(failure.getOrNull())
    }

    private companion object {
        const val API_KEY = "test-api-key"
    }
}
