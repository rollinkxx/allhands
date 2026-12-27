package com.rollinkxx.allhands.data.api

import com.rollinkxx.allhands.data.api.model.AppConversation
import com.rollinkxx.allhands.data.api.model.AppConversationPage
import com.rollinkxx.allhands.data.api.model.AppConversationStartTask
import com.rollinkxx.allhands.data.api.model.ConversationEventPage
import com.rollinkxx.allhands.data.api.model.ConversationMessageRequest
import com.rollinkxx.allhands.data.api.model.MessageTextPart
import com.rollinkxx.allhands.data.api.model.StartConversationRequest
import com.rollinkxx.allhands.data.api.model.User
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response

class OpenHandsApiClient(
    private val apiKey: String,
    private val baseUrl: HttpUrl = DEFAULT_BASE_URL.toHttpUrl(),
    private val httpClient: OkHttpClient = defaultHttpClient(),
    private val json: Json = OpenHandsJson,
) : OpenHandsApi {

    override suspend fun currentUser(): ApiResult<User> =
        get(url("api/v1/users/me"), User.serializer())

    override suspend fun searchAppConversations(
        limit: Int,
        pageId: String?,
        titleQuery: String?,
        updatedAfter: String?,
    ): ApiResult<AppConversationPage> =
        get(
            url("api/v1/app-conversations/search") {
                addQueryParameter("limit", limit.toString())
                if (pageId != null) addQueryParameter("page_id", pageId)
                val title = titleQuery?.trim()
                if (!title.isNullOrEmpty()) addQueryParameter("title__contains", title)
                updatedAfter?.takeIf { it.isNotBlank() }?.let {
                    addQueryParameter("updated_at__gte", it)
                }
            },
            AppConversationPage.serializer(),
        )

    override suspend fun getAppConversations(ids: List<String>): ApiResult<List<AppConversation>> =
        request(
            url("api/v1/app-conversations") {
                addQueryParameter("ids", ids.joinToString(","))
            },
        ) { body ->
            when (val payload = json.parseToJsonElement(body)) {
                is JsonArray -> json.decodeFromJsonElement(ListSerializer(AppConversation.serializer()), payload)
                is JsonObject -> json.decodeFromJsonElement(AppConversationPage.serializer(), payload).items
                else -> throw SerializationException("Unexpected payload shape for app-conversations lookup")
            }
        }

    override suspend fun searchConversationEvents(
        conversationId: String,
        limit: Int,
        pageId: String?,
    ): ApiResult<ConversationEventPage> =
        get(
            baseUrl.newBuilder()
                .addPathSegments("api/v1/conversation")
                .addPathSegment(conversationId)
                .addPathSegments("events/search")
                .addQueryParameter("limit", limit.toString())
                .addQueryParameter("sort_order", OpenHandsApi.EVENT_SORT_ORDER_NEWEST_FIRST)
                .apply { pageId?.takeIf { it.isNotBlank() }?.let { addQueryParameter("page_id", it) } }
                .build(),
            ConversationEventPage.serializer(),
        )

    override suspend fun sendMessage(
        conversationId: String,
        text: String,
    ): ApiResult<Unit> {
        val body = json.encodeToString(
            ConversationMessageRequest.serializer(),
            ConversationMessageRequest(content = listOf(MessageTextPart(type = "text", text = text))),
        )
        return post(
            baseUrl.newBuilder()
                .addPathSegments("api/v1/app-conversations")
                .addPathSegment(conversationId)
                .addPathSegments("send-message")
                .build(),
            body,
        )
    }

    override suspend fun startAppConversation(
        request: StartConversationRequest,
    ): ApiResult<AppConversationStartTask> =
        postForBody(
            url("api/v1/app-conversations"),
            json.encodeToString(StartConversationRequest.serializer(), request),
            AppConversationStartTask.serializer(),
        )

    override suspend fun getStartTasks(ids: List<String>): ApiResult<List<AppConversationStartTask>> =
        request(
            url("api/v1/app-conversations/start-tasks") {
                addQueryParameter("ids", ids.joinToString(","))
            },
        ) { body ->
            when (val payload = json.parseToJsonElement(body)) {
                is JsonArray -> payload.mapNotNull { element ->
                    if (element is JsonNull) {
                        null
                    } else {
                        json.decodeFromJsonElement(AppConversationStartTask.serializer(), element)
                    }
                }

                is JsonObject -> listOf(
                    json.decodeFromJsonElement(AppConversationStartTask.serializer(), payload),
                )

                else -> throw SerializationException("Unexpected payload shape for start-tasks lookup")
            }
        }

    override suspend fun deleteAppConversation(conversationId: String): ApiResult<Unit> =
        execute(
            method = "DELETE",
            url = baseUrl.newBuilder()
                .addPathSegments("api/v1/app-conversations")
                .addPathSegment(conversationId)
                .build(),
            body = null,
        ) { ApiResult.Success(Unit) }

    override suspend fun renameAppConversation(conversationId: String, title: String): ApiResult<Unit> {
        val body = json.encodeToString(
            kotlinx.serialization.json.JsonObject.serializer(),
            JsonObject(mapOf("title" to kotlinx.serialization.json.JsonPrimitive(title))),
        )
        return execute(
            method = "PATCH",
            url = baseUrl.newBuilder()
                .addPathSegments("api/v1/app-conversations")
                .addPathSegment(conversationId)
                .build(),
            body = body,
        ) { ApiResult.Success(Unit) }
    }

    private suspend fun <T> execute(
        method: String,
        url: HttpUrl,
        body: String?,
        decode: (String) -> T,
    ): ApiResult<T> = withContext(Dispatchers.IO) {
        val builder = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $apiKey")
            .header("Accept", "application/json")
        if (body != null) {
            builder.header("Content-Type", "application/json")
            builder.method(method, body.toRequestBody(JSON_MEDIA_TYPE))
        } else {
            builder.method(method, null)
        }
        try {
            httpClient.newCall(builder.build()).execute().use { response ->
                if (!response.isSuccessful) {
                    ApiResult.Failure(apiErrorForStatus(response.code, response.retryAfterSeconds()))
                } else {
                    decodeBody(decode, response.body.string())
                }
            }
        } catch (io: IOException) {
            ApiResult.Failure(ApiError.Network(io))
        }
    }

    private fun url(path: String, configure: HttpUrl.Builder.() -> Unit = {}): HttpUrl =
        baseUrl.newBuilder()
            .addPathSegments(path)
            .apply(configure)
            .build()

    private suspend fun <T> get(
        url: HttpUrl,
        deserializer: DeserializationStrategy<T>,
    ): ApiResult<T> = request(url) { body -> json.decodeFromString(deserializer, body) }

    private suspend fun <T> request(url: HttpUrl, decode: (String) -> T): ApiResult<T> =
        withContext(Dispatchers.IO) {
            val request = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $apiKey")
                .header("Accept", "application/json")
                .get()
                .build()
            try {
                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        ApiResult.Failure(apiErrorForStatus(response.code, response.retryAfterSeconds()))
                    } else {
                        decodeBody(decode, response.body.string())
                    }
                }
            } catch (io: IOException) {
                ApiResult.Failure(ApiError.Network(io))
            }
        }

    private suspend fun post(url: HttpUrl, body: String): ApiResult<Unit> =
        executePost(url, body) { ApiResult.Success(Unit) }

    private suspend fun <T> postForBody(
        url: HttpUrl,
        body: String,
        deserializer: DeserializationStrategy<T>,
    ): ApiResult<T> =
        executePost(url, body) { payload -> json.decodeFromString(deserializer, payload) }

    private suspend fun <T> executePost(
        url: HttpUrl,
        body: String,
        decode: (String) -> T,
    ): ApiResult<T> =
        withContext(Dispatchers.IO) {
            val request = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $apiKey")
                .header("Accept", "application/json")
                .header("Content-Type", "application/json")
                .post(body.toRequestBody(JSON_MEDIA_TYPE))
                .build()
            try {
                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        ApiResult.Failure(apiErrorForStatus(response.code, response.retryAfterSeconds()))
                    } else {
                        decodeBody(decode, response.body.string())
                    }
                }
            } catch (io: IOException) {
                ApiResult.Failure(ApiError.Network(io))
            }
        }

    private fun <T> decodeBody(decode: (String) -> T, body: String): ApiResult<T> = try {
        ApiResult.Success(decode(body))
    } catch (serialization: SerializationException) {
        ApiResult.Failure(ApiError.Serialization(serialization))
    }

    companion object {
        const val DEFAULT_BASE_URL = "https://app.all-hands.dev"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .callTimeout(45, TimeUnit.SECONDS)
            .build()
    }
}

internal fun apiErrorForStatus(statusCode: Int, retryAfterSeconds: Long?): ApiError = when {
    statusCode == 401 -> ApiError.Unauthorized
    statusCode == 403 -> ApiError.Forbidden
    statusCode == 404 -> ApiError.NotFound
    statusCode == 409 -> ApiError.Conflict
    statusCode == 410 -> ApiError.Gone
    statusCode == 429 -> ApiError.RateLimited(retryAfterSeconds)
    statusCode in 500..599 -> ApiError.Server(statusCode)
    else -> ApiError.UnexpectedStatus(statusCode)
}

private fun Response.retryAfterSeconds(): Long? = header("Retry-After")?.trim()?.toLongOrNull()
