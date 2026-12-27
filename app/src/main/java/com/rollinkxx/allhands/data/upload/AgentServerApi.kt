package com.rollinkxx.allhands.data.upload

import com.rollinkxx.allhands.data.api.ApiError
import com.rollinkxx.allhands.data.api.ApiResult
import com.rollinkxx.allhands.data.api.OpenHandsJson
import com.rollinkxx.allhands.data.api.UploadStage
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
        val host = endpoint.baseUrl.host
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
        try {
            httpClient.newCall(request).execute().use { response ->
                val status = response.code
                val body = response.body.string()
                if (!response.isSuccessful) {
                    return@withContext ApiResult.Failure(
                        uploadFailure(
                            UploadStage.UPLOAD_RESPONSE,
                            host,
                            absolutePath,
                            status,
                            body,
                            sessionApiKey,
                            "server rejected the upload",
                        ),
                    )
                }
                val parsed = try {
                    json.decodeFromString(FileUploadResult.serializer(), body)
                } catch (serialization: SerializationException) {
                    return@withContext ApiResult.Failure(
                        uploadFailure(
                            UploadStage.UPLOAD_RESPONSE,
                            host,
                            absolutePath,
                            status,
                            body,
                            sessionApiKey,
                            "response was not valid JSON",
                        ),
                    )
                }
                if (parsed.success != true) {
                    return@withContext ApiResult.Failure(
                        uploadFailure(
                            UploadStage.UPLOAD_RESPONSE,
                            host,
                            absolutePath,
                            status,
                            body,
                            sessionApiKey,
                            "response did not report success=true",
                        ),
                    )
                }
                if (parsed.fileSize == null) {
                    return@withContext ApiResult.Failure(
                        uploadFailure(
                            UploadStage.UPLOAD_RESPONSE,
                            host,
                            absolutePath,
                            status,
                            body,
                            sessionApiKey,
                            "response did not include file_size",
                        ),
                    )
                }
                if (parsed.fileSize != source.lengthBytes) {
                    return@withContext ApiResult.Failure(
                        uploadFailure(
                            UploadStage.UPLOAD_RESPONSE,
                            host,
                            absolutePath,
                            status,
                            body,
                            sessionApiKey,
                            "server wrote ${parsed.fileSize} bytes, expected ${source.lengthBytes}",
                        ),
                    )
                }
                verifyFile(endpoint, sessionApiKey, absolutePath, source.lengthBytes)
            }
        } catch (io: IOException) {
            ApiResult.Failure(
                uploadFailure(
                    UploadStage.UPLOAD_RESPONSE,
                    host,
                    absolutePath,
                    null,
                    null,
                    sessionApiKey,
                    "network error: ${io.message ?: io.javaClass.simpleName}",
                ),
            )
        }
    }

    /** Reads the file back from the agent server and compares the byte count with the request. */
    private fun verifyFile(
        endpoint: AgentServerEndpoint,
        sessionApiKey: String,
        absolutePath: String,
        expectedSize: Long,
    ): ApiResult<Unit> {
        val host = endpoint.baseUrl.host
        val downloadUrl = endpoint.baseUrl.newBuilder()
            .addPathSegments("api/file/download")
            .addQueryParameter("path", absolutePath)
            .build()
        val request = Request.Builder()
            .url(downloadUrl)
            .header(SESSION_HEADER, sessionApiKey)
            .header("Accept", "application/octet-stream")
            .get()
            .build()
        return try {
            httpClient.newCall(request).execute().use { response ->
                val status = response.code
                if (!response.isSuccessful) {
                    return ApiResult.Failure(
                        uploadFailure(
                            UploadStage.VERIFY_FILE,
                            host,
                            absolutePath,
                            status,
                            response.body.string(),
                            sessionApiKey,
                            "verification download failed",
                        ),
                    )
                }
                val declared = response.body.contentLength()
                if (declared >= 0 && declared != expectedSize) {
                    return ApiResult.Failure(
                        uploadFailure(
                            UploadStage.VERIFY_FILE,
                            host,
                            absolutePath,
                            status,
                            "content-length=$declared",
                            sessionApiKey,
                            "downloaded size $declared does not match expected $expectedSize",
                        ),
                    )
                }
                val read = countBytes(response.body.byteStream(), expectedSize)
                if (read != expectedSize) {
                    return ApiResult.Failure(
                        uploadFailure(
                            UploadStage.VERIFY_FILE,
                            host,
                            absolutePath,
                            status,
                            "content-length=$declared, read=$read",
                            sessionApiKey,
                            "downloaded size $read does not match expected $expectedSize",
                        ),
                    )
                }
                ApiResult.Success(Unit)
            }
        } catch (io: IOException) {
            ApiResult.Failure(
                uploadFailure(
                    UploadStage.VERIFY_FILE,
                    host,
                    absolutePath,
                    null,
                    null,
                    sessionApiKey,
                    "network error: ${io.message ?: io.javaClass.simpleName}",
                ),
            )
        }
    }

    private fun uploadFailure(
        stage: UploadStage,
        host: String,
        path: String,
        httpStatus: Int?,
        body: String?,
        sessionApiKey: String,
        reason: String,
    ): ApiError.UploadFailed {
        val safeBody = body
            ?.let { if (sessionApiKey.isBlank()) it else it.replace(sessionApiKey, "[redacted]") }
            ?.replace(Regex("\\s+"), " ")
            ?.trim()
            ?.take(MAX_DIAGNOSTIC_BODY_CHARS)
            ?.takeIf { it.isNotEmpty() }
        return ApiError.UploadFailed(
            stage = stage,
            host = host,
            path = path,
            httpStatus = httpStatus,
            responseBody = safeBody,
            reason = reason,
        )
    }

    private fun countBytes(stream: java.io.InputStream, expectedSize: Long): Long {
        val buffer = ByteArray(COUNT_BUFFER_SIZE)
        var total = 0L
        stream.use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                total += read
                if (total > expectedSize) return total
            }
        }
        return total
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
        private const val MAX_DIAGNOSTIC_BODY_CHARS = 512
        private const val COUNT_BUFFER_SIZE = 8 * 1024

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

@Serializable
private data class FileUploadResult(
    val success: Boolean? = null,
    @SerialName("file_size") val fileSize: Long? = null,
)
