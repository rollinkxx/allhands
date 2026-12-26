package com.rollinkxx.allhands.data.openhands

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

const val OPENHANDS_CLOUD_BASE_URL = "https://app.all-hands.dev/"
const val MAX_UPLOAD_BYTES = 25L * 1024L * 1024L

/** The Cloud API key is distinct from the conversation-scoped Agent Server key. */
data class CloudCredential(val apiKey: String, val authHeaderName: String)

interface CloudCredentialSource {
    suspend fun current(): CloudCredential?
}

@Serializable
data class ConversationPage(
    val items: List<ConversationDto> = emptyList(),
    @SerialName("next_page_id") val nextPageId: String? = null,
)

@Serializable
data class ConversationDto(
    val id: String,
    val title: String? = null,
    @SerialName("selected_repository") val selectedRepository: String? = null,
    @SerialName("selected_branch") val selectedBranch: String? = null,
    @SerialName("sandbox_status") val sandboxStatus: String? = null,
    @SerialName("execution_status") val executionStatus: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
    @SerialName("conversation_url") val conversationUrl: String? = null,
    @SerialName("session_api_key") val sessionApiKey: String? = null,
)

@Serializable
data class StartConversationRequest(
    @SerialName("initial_message") val initialMessage: InitialMessage,
    @SerialName("selected_repository") val selectedRepository: String? = null,
    @SerialName("selected_branch") val selectedBranch: String? = null,
    @SerialName("git_provider") val gitProvider: String? = null,
)

@Serializable
data class InitialMessage(val content: List<TextContent>)

@Serializable
data class TextContent(val type: String = "text", val text: String)

@Serializable
data class StartTask(
    val id: String,
    val status: String? = null,
    @SerialName("app_conversation_id") val appConversationId: String? = null,
)

@Serializable
data class SendMessageRequest(val content: List<TextContent>, val run: Boolean = true)

@Serializable
data class SendMessageResponse(
    val success: Boolean,
    @SerialName("sandbox_status") val sandboxStatus: String,
    val message: String? = null,
)

@Serializable
data class PendingMessageResponse(
    val id: String,
    val queued: Boolean,
    val position: Int,
)

@Serializable
data class EventPage(
    val items: List<JsonElement> = emptyList(),
    @SerialName("next_page_id") val nextPageId: String? = null,
)

data class ConversationEvent(val kind: String, val timestamp: String, val summary: String)

sealed class OpenHandsApiException(message: String) : IOException(message) {
    data object MissingCredentials : OpenHandsApiException("Masukkan API key OpenHands terlebih dahulu.")
    data object InvalidApiKey : OpenHandsApiException("API key tidak diterima oleh OpenHands Cloud.")
    data object UnsafeAgentUrl : OpenHandsApiException("URL Agent Server tidak valid atau bukan host OpenHands yang diizinkan.")
    data class Http(val statusCode: Int) : OpenHandsApiException("OpenHands mengembalikan HTTP $statusCode.")
    data object UploadTooLarge : OpenHandsApiException("Berkas melebihi batas 25 MiB.")
    data object InvalidWorkspacePath : OpenHandsApiException("Nama berkas tidak valid untuk workspace.")
}

/** Cloud API client. The base URL override is internal for MockWebServer contract tests only. */
class OpenHandsApi internal constructor(
    private val credentials: CloudCredentialSource,
    private val http: OkHttpClient = OkHttpClient.Builder().build(),
    private val cloudBase: HttpUrl = OPENHANDS_CLOUD_BASE_URL.toHttpUrl(),
) {
    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }

    /** Try only the three authentication forms documented by first-party OpenHands sources. */
    suspend fun findAcceptedCloudHeader(apiKey: String): String? = withContext(Dispatchers.IO) {
        val candidates = listOf("X-Session-API-Key", "X-Access-Token", "Authorization")
        for (header in candidates) {
            val value = if (header == "Authorization") "Bearer $apiKey" else apiKey
            val request = Request.Builder()
                .url(cloudUrl("api/v1/app-conversations/search") { addQueryParameter("limit", "1") })
                .header(header, value)
                .get()
                .build()
            http.newCall(request).execute().use { response ->
                if (response.isSuccessful) return@withContext header
                if (response.code !in setOf(401, 403)) throw OpenHandsApiException.Http(response.code)
            }
        }
        null
    }

    suspend fun searchConversations(query: String? = null, pageId: String? = null): ConversationPage {
        val request = cloudRequest(cloudUrl("api/v1/app-conversations/search") {
            if (!query.isNullOrBlank()) addQueryParameter("title__contains", query)
            if (!pageId.isNullOrBlank()) addQueryParameter("page_id", pageId)
            addQueryParameter("limit", "50")
        }).get().build()
        val page: ConversationPage = executeJson(request)
        return page.copy(items = page.items.map { it.copy(conversationUrl = null, sessionApiKey = null) })
    }

    suspend fun startConversation(
        message: String,
        repository: String? = null,
        branch: String? = null,
    ): StartTask {
        val body = StartConversationRequest(
            initialMessage = InitialMessage(listOf(TextContent(text = message))),
            selectedRepository = repository?.trim()?.takeIf(String::isNotEmpty),
            selectedBranch = branch?.trim()?.takeIf(String::isNotEmpty),
        )
        val request = cloudRequest(cloudUrl("api/v1/app-conversations"))
            .post(json.encodeToString(StartConversationRequest.serializer(), body)
                .toRequestBody("application/json; charset=utf-8".toMediaTypeOrNull()))
            .build()
        return executeJson(request)
    }

    suspend fun getStartTask(taskId: String): StartTask {
        requireSafeId(taskId)
        val request = cloudRequest(cloudUrl("api/v1/app-conversations/start-tasks") {
            addQueryParameter("ids", taskId)
        }).get().build()
        val element = json.parseToJsonElement(executeBody(request))
        val item = (if (element is kotlinx.serialization.json.JsonArray) element.firstOrNull() else element)
            ?: throw OpenHandsApiException.Http(404)
        return json.decodeFromJsonElement(StartTask.serializer(), item)
    }

    suspend fun getConversation(conversationId: String): ConversationDto {
        requireSafeId(conversationId)
        val request = cloudRequest(cloudUrl("api/v1/app-conversations") {
            addQueryParameter("ids", conversationId)
        }).get().build()
        val raw = executeBody(request)
        val element = json.parseToJsonElement(raw)
        val item = when {
            element is kotlinx.serialization.json.JsonArray -> element.firstOrNull()
            element.jsonObject["items"] is kotlinx.serialization.json.JsonArray -> element.jsonObject["items"]!!.jsonArray.firstOrNull()
            else -> element
        } ?: throw OpenHandsApiException.Http(404)
        return json.decodeFromJsonElement(ConversationDto.serializer(), item)
    }

    suspend fun sendMessage(conversationId: String, message: String): SendMessageResponse {
        requireSafeId(conversationId)
        val body = SendMessageRequest(listOf(TextContent(text = message)))
        val request = cloudRequest(cloudUrl("api/v1/app-conversations/$conversationId/send-message"))
            .post(json.encodeToString(SendMessageRequest.serializer(), body)
                .toRequestBody("application/json; charset=utf-8".toMediaTypeOrNull()))
            .build()
        return executeJson(request)
    }

    suspend fun queueMessage(conversationId: String, message: String): PendingMessageResponse {
        requireSafeId(conversationId)
        val body = SendMessageRequest(listOf(TextContent(text = message)))
        val request = cloudRequest(cloudUrl("api/v1/conversations/$conversationId/pending-messages"))
            .post(json.encodeToString(SendMessageRequest.serializer(), body)
                .toRequestBody("application/json; charset=utf-8".toMediaTypeOrNull()))
            .build()
        return executeJson(request)
    }

    suspend fun searchEvents(conversationId: String): List<ConversationEvent> {
        requireSafeId(conversationId)
        val request = cloudRequest(cloudUrl("api/v1/conversation/$conversationId/events/search") {
            addQueryParameter("sort_order", "TIMESTAMP_DESC")
            addQueryParameter("limit", "50")
        }).get().build()
        val page: EventPage = executeJson(request)
        return page.items.map { event ->
            val objectValue = event.jsonObject
            val kind = objectValue["kind"]?.jsonPrimitive?.contentOrNull() ?: "Event"
            val timestamp = objectValue["timestamp"]?.jsonPrimitive?.contentOrNull().orEmpty()
            val summary = listOf("text", "content", "message", "action", "observation", "source")
                .firstNotNullOfOrNull { key -> objectValue[key]?.displayText() }
                ?.take(500)
                ?: event.toString().take(500)
            ConversationEvent(kind, timestamp, summary)
        }
    }

    suspend fun readConversationFile(conversationId: String, path: String): String {
        requireSafeId(conversationId)
        val safePath = validateWorkspacePath(path)
        val request = cloudRequest(cloudUrl("api/v1/app-conversations/$conversationId/file") {
            addQueryParameter("file_path", safePath)
        }).get().build()
        return executeBody(request).trim('"')
    }

    /** Uploads only to the server-issued conversation's Agent Server using its scoped key. */
    suspend fun uploadFile(
        resolver: ContentResolver,
        uri: Uri,
        conversationId: String,
        conversationUrl: String,
        sessionApiKey: String,
    ): String = withContext(Dispatchers.IO) {
        requireSafeId(conversationId)
        require(sessionApiKey.isNotBlank()) { throw OpenHandsApiException.MissingCredentials }
        val destinationName = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
            ?.takeIf(String::isNotBlank)
            ?: "attachment"
        val sanitizedName = sanitizeFileName(destinationName)
        val path = validateWorkspacePath("/workspace/project/$sanitizedName")
        val agentUrl = agentUploadUrl(conversationUrl, conversationId, path)
        val mimeType = resolver.getType(uri) ?: "application/octet-stream"
        val bytes = resolver.openInputStream(uri)?.use { input ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            var total = 0L
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                total += read
                if (total > MAX_UPLOAD_BYTES) throw OpenHandsApiException.UploadTooLarge
                output.write(buffer, 0, read)
            }
            output.toByteArray()
        } ?: throw IOException("Tidak dapat membaca berkas yang dipilih.")
        if (bytes.size.toLong() > MAX_UPLOAD_BYTES) throw OpenHandsApiException.UploadTooLarge
        val request = createUploadRequest(agentUrl, sessionApiKey, sanitizedName, mimeType, bytes)
        executeBody(request)
        path
    }

    internal fun createUploadRequest(
        agentUrl: HttpUrl,
        sessionApiKey: String,
        fileName: String,
        mimeType: String,
        bytes: ByteArray,
    ): Request {
        if (sessionApiKey.isBlank()) throw OpenHandsApiException.MissingCredentials
        if (bytes.size.toLong() > MAX_UPLOAD_BYTES) throw OpenHandsApiException.UploadTooLarge
        val safeName = sanitizeFileName(fileName)
        val multipart = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("file", safeName, bytes.toRequestBody(mimeType.toMediaTypeOrNull()))
            .build()
        return Request.Builder()
            .url(agentUrl)
            .header("X-Session-API-Key", sessionApiKey)
            .post(multipart)
            .build()
    }

    private suspend inline fun <reified T> executeJson(request: Request): T =
        json.decodeFromString(executeBody(request))

    private suspend fun executeBody(request: Request): String = withContext(Dispatchers.IO) {
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw OpenHandsApiException.Http(response.code)
            response.body?.string().orEmpty()
        }
    }

    private suspend fun cloudRequest(url: HttpUrl): Request.Builder {
        val credential = credentials.current() ?: throw OpenHandsApiException.MissingCredentials
        val value = if (credential.authHeaderName == "Authorization") {
            "Bearer ${credential.apiKey}"
        } else credential.apiKey
        return Request.Builder().url(url).header(credential.authHeaderName, value)
    }

    private fun cloudUrl(path: String, query: HttpUrl.Builder.() -> Unit = {}): HttpUrl =
        cloudBase.newBuilder().encodedPath("/$path").query(null).apply(query).build()

    internal fun agentUploadUrl(conversationUrl: String, id: String, workspacePath: String): HttpUrl {
        val conversation = conversationUrl.toHttpUrlOrNull() ?: throw OpenHandsApiException.UnsafeAgentUrl
        if (!conversation.isHttps || conversation.username.isNotEmpty() || conversation.password.isNotEmpty()) {
            throw OpenHandsApiException.UnsafeAgentUrl
        }
        val host = conversation.host.lowercase(Locale.ROOT)
        if (!host.endsWith(".prod-runtime.all-hands.dev") || conversation.port != 443) {
            throw OpenHandsApiException.UnsafeAgentUrl
        }
        if (conversation.encodedPath != "/api/conversations/$id") throw OpenHandsApiException.UnsafeAgentUrl
        return conversation.newBuilder()
            .encodedPath("/api/file/upload")
            .query(null)
            .addQueryParameter("path", workspacePath)
            .build()
    }

    internal fun sanitizeFileName(original: String): String {
        val basename = original.replace('\\', '/').substringAfterLast('/')
        val safe = basename.map { char ->
            if (char.isLetterOrDigit() || char in "._- ") char else '_'
        }.joinToString("").trim().trim('.')
        if (safe.isBlank() || safe == "." || safe == "..") throw OpenHandsApiException.InvalidWorkspacePath
        return safe.take(128)
    }

    internal fun validateWorkspacePath(path: String): String {
        val normalized = path.replace('\\', '/')
        val segments = normalized.split('/').filter(String::isNotEmpty)
        if (normalized.contains('%') || segments.isEmpty() || segments.any { it == "." || it == ".." || it.contains('\u0000') }) {
            throw OpenHandsApiException.InvalidWorkspacePath
        }
        if (!normalized.startsWith("/workspace/project/")) throw OpenHandsApiException.InvalidWorkspacePath
        return normalized
    }

    private fun requireSafeId(value: String) {
        require(value.matches(Regex("[A-Za-z0-9-]{1,128}"))) { "Invalid conversation ID." }
    }

    private fun kotlinx.serialization.json.JsonPrimitive.contentOrNull(): String? =
        if (isString) content else content.takeIf { it != "null" }

    private fun JsonElement.displayText(): String? = when (this) {
        is kotlinx.serialization.json.JsonPrimitive -> contentOrNull()
        is kotlinx.serialization.json.JsonObject -> listOf("text", "content", "message", "name", "command")
            .firstNotNullOfOrNull { key -> this[key]?.displayText() }
        is kotlinx.serialization.json.JsonArray -> joinToString(" ") { it.displayText().orEmpty() }
            .takeIf(String::isNotBlank)
    }
}
