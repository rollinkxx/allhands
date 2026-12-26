package com.rollinkxx.allhands.data

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.rollinkxx.allhands.data.api.ApiResult
import com.rollinkxx.allhands.data.api.OpenHandsApiClient
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Read-only live smoke test against the real OpenHands Cloud API, using the production
 * [OpenHandsApiClient] data layer rather than a test-only HTTP client.
 *
 * The key is injected through the instrumented test argument `openhandsTestApiKey`. When the
 * argument is missing or blank the test is skipped with an explicit, logged reason.
 */
@RunWith(AndroidJUnit4::class)
class LiveApiSmokeTest {

    private val apiKey: String? = InstrumentationRegistry.getArguments()
        .getString(ARG_API_KEY)
        ?.takeIf { it.isNotBlank() }

    @Test(timeout = 90_000)
    fun liveReadOnlySmoke() {
        if (apiKey == null) {
            Log.i(TAG, "Skipping live API smoke test: instrumented argument '$ARG_API_KEY' was not provided")
        }
        assumeTrue(
            "Skipping live API smoke test: instrumented argument '$ARG_API_KEY' was not provided",
            apiKey != null,
        )

        Log.i(TAG, "Live API smoke test starting against ${OpenHandsApiClient.DEFAULT_BASE_URL}")
        val api = OpenHandsApiClient(apiKey = apiKey!!)

        runBlocking {
            val me = api.currentUser()
            assertTrue("GET /users/me failed: $me", me is ApiResult.Success)
            val user = (me as ApiResult.Success).value
            assertTrue(
                "GET /users/me returned neither email nor id",
                !user.email.isNullOrBlank() || !user.id.isNullOrBlank(),
            )
            Log.i(TAG, "GET /api/v1/users/me -> 200 (identity present)")

            val page = api.searchAppConversations(limit = 5)
            assertTrue("GET /app-conversations/search failed: $page", page is ApiResult.Success)
            val conversations = (page as ApiResult.Success).value.items
            assertTrue("search returned no conversations to read events from", conversations.isNotEmpty())
            Log.i(TAG, "GET /api/v1/app-conversations/search?limit=5 -> 200 (items=${conversations.size})")

            val conversationId = conversations.first().id
            val events = api.searchConversationEvents(conversationId = conversationId, limit = 10)
            assertTrue("GET /conversation/{id}/events/search failed: $events", events is ApiResult.Success)
            Log.i(
                TAG,
                "GET /api/v1/conversation/{id}/events/search?limit=10 -> 200 " +
                    "(items=${(events as ApiResult.Success).value.items.size}) for $conversationId",
            )
        }
    }

    private companion object {
        const val TAG = "LiveApiSmokeTest"
        const val ARG_API_KEY = "openhandsTestApiKey"
    }
}
