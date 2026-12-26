package com.rollinkxx.allhands.data.upload

import com.rollinkxx.allhands.data.api.ApiError
import com.rollinkxx.allhands.data.api.ApiResult
import com.rollinkxx.allhands.data.api.OpenHandsJson
import com.rollinkxx.allhands.data.api.apiErrorForStatus
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okio.BufferedSink
import okio.source

/** Agent-server (sandbox) API. Authenticates with X-Session-API-Key, never with the Cloud key. */
interface AgentServerApi {
    suspend fun workspaceDirectory(endpoint: AgentServerEndpoint, sessionApiKey: String): ApiResult<String>

    suspend fun uploadFile(
        endpoint: AgentServerEndpoint,
        sessionApiKey: String,
        absolutePath: String,
        source: UploadSource,
    ): ApiResult<Unit>
}

class OkHttpAgentServerApi(
    private val httpClient: OkHttpClient = defaultHttpClient(),
    private val json: Json = OpenHandsJson,
) : AgentServerApi {

    override suspend fun workspaceDirectory(
        endpoint: AgentServerEndpoint,
        sessionApiKey: String,
    ): ApiResult<String> = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(endpoint.conversationInfoUrl())
            .header(SESSION_HEADER, sessionApiKey)
            .header("Accept", "application/json")
            .get()
            .build()
        execute(request) { body ->
            val info = json.decodeFromString(AgentConversationInfo.serializer(), body)
            info.workspace?.workingDir
                ?: throw SerializationException("Agent server did not report a workspace directory")
        }
    }

    override suspend fun uploadFile(
        endpoint: AgentServerEndpoint,
        sessionApiKey: String,
        absolutePath: String,
        source: UploadSource,
    ): ApiResult<Unit> = withContext(Dispatchers.IO) {
        val uploadUrl = endpoint.fileUploadUrl().newBuilder()
            .addQueryParameter("path", absolutePath)
            .build()
        val requestBody = StreamingRequestBody(
            contentType = source.contentType?.toMediaTypeOrNull(),
            length = source.lengthBytes,
            openStream = source::openStream,
        )
        val multipart = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("file", source.fileName, requestBody)
            .build()
        val request = Request.Builder()
            .url(uploadUrl)
            .header(SESSION_HEADER, sessionApiKey)
            .header("Accept", "application/json")
            .post(multipart)
            .build()
        execute(request) { }
    }

    private suspend fun <T> execute(request: Request, decode: (String) -> T): ApiResult<T> =
        withContext(Dispatchers.IO) {
            try {
                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        return@withContext ApiResult.Failure(
                            apiErrorForStatus(response.code, response.header("Retry-After")?.trim()?.toLongOrNull()),
                        )
                    }
                    ApiResult.Success(decode(response.body.string()))
                }
            } catch (io: IOException) {
                ApiResult.Failure(ApiError.Network(io))
            } catch (serialization: SerializationException) {
                ApiResult.Failure(ApiError.Serialization(serialization))
            }
        }

    companion object {
        const val SESSION_HEADER = "X-Session-API-Key"

        /** Uploads can be up to 25 MiB, so use a longer call timeout than the JSON API client. */
        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .writeTimeout(120, TimeUnit.SECONDS)
            .callTimeout(180, TimeUnit.SECONDS)
            .build()
    }
}

/** Streams an [java.io.InputStream] into the request without buffering the whole file. */
private class StreamingRequestBody(
    private val contentType: okhttp3.MediaType?,
    private val length: Long,
    private val openStream: () -> java.io.InputStream,
) : RequestBody() {

    override fun contentType() = contentType

    override fun contentLength() = length

    override fun writeTo(sink: BufferedSink) {
        openStream().use { input ->
            BoundedInputStream(input, length).use { bounded ->
                sink.writeAll(bounded.source())
            }
        }
    }
}

@Serializable
private data class AgentConversationInfo(val workspace: AgentWorkspace? = null)

@Serializable
private data class AgentWorkspace(@SerialName("working_dir") val workingDir: String? = null)
