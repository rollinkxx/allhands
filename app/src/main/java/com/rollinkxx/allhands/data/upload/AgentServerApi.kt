package com.rollinkxx.allhands.data.upload

import com.rollinkxx.allhands.data.api.ApiError
import com.rollinkxx.allhands.data.api.ApiResult
import com.rollinkxx.allhands.data.api.OpenHandsJson
import com.rollinkxx.allhands.data.api.UploadStage
import com.rollinkxx.allhands.data.api.apiErrorForStatus
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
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

/** Agent-server (sandbox) API. Authenticates with X-Session-API-Key, never with the Cloud key. */
interface AgentServerApi {
    suspend fun workspaceDirectory(endpoint: AgentServerEndpoint, sessionApiKey: String): ApiResult<String>

    suspend fun uploadFile(
        endpoint: AgentServerEndpoint,
        sessionApiKey: String,
        absolutePath: String,
        source: UploadSource,
        onProgress: (UploadProgress) -> Unit = {},
    ): ApiResult<UploadOutcome>

    suspend fun downloadFile(
        endpoint: AgentServerEndpoint,
        sessionApiKey: String,
        absolutePath: String,
    ): ApiResult<ByteArray>
}

class OkHttpAgentServerApi(
    httpClient: OkHttpClient = defaultHttpClient(),
    private val json: Json = OpenHandsJson,
) : AgentServerApi {
    // Enforce the credential boundary even when a caller injects a client with redirects enabled.
    private val httpClient = httpClient.newBuilder()
        .followRedirects(false)
        .build()


    override suspend fun workspaceDirectory(
        endpoint: AgentServerEndpoint,
        sessionApiKey: String,
    ): ApiResult<String> {
        val request = Request.Builder()
            .url(endpoint.conversationInfoUrl())
            .header(SESSION_HEADER, sessionApiKey)
            .header("Accept", "application/json")
            .get()
            .build()
        return execute(request) { body ->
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
        onProgress: (UploadProgress) -> Unit,
    ): ApiResult<UploadOutcome> {
        val host = endpoint.baseUrl.host
        onProgress(UploadProgress(UploadPhase.UPLOADING, 0L, source.lengthBytes))
        return withTimeoutOrNull(UPLOAD_TIMEOUT_MILLIS) {
            performUpload(endpoint, sessionApiKey, absolutePath, source, onProgress)
        } ?: ApiResult.Failure(
            uploadFailure(
                UploadStage.UPLOAD_RESPONSE,
                host,
                absolutePath,
                null,
                null,
                sessionApiKey,
                "upload timed out after ${UPLOAD_TIMEOUT_MILLIS / 1_000} seconds",
            ),
        )
    }

    private suspend fun performUpload(
        endpoint: AgentServerEndpoint,
        sessionApiKey: String,
        absolutePath: String,
        source: UploadSource,
        onProgress: (UploadProgress) -> Unit,
    ): ApiResult<UploadOutcome> {
        val host = endpoint.baseUrl.host
        val uploadUrl = endpoint.fileUploadUrl().newBuilder()
            .addQueryParameter("path", absolutePath)
            .build()
        val requestBody = StreamingRequestBody(
            contentType = source.contentType?.toMediaTypeOrNull(),
            length = source.lengthBytes,
            openStream = source::openStream,
            onProgress = { sent ->
                onProgress(UploadProgress(UploadPhase.UPLOADING, sent, source.lengthBytes))
            },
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
        val response = try {
            executeAsync(request)
        } catch (io: IOException) {
            return ApiResult.Failure(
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
        val status = response.code
        val body = response.body
        if (status !in 200..299) {
            return ApiResult.Failure(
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
            return ApiResult.Failure(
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
            return ApiResult.Failure(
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
            return ApiResult.Failure(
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
            return ApiResult.Failure(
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

        onProgress(UploadProgress(UploadPhase.VERIFYING, source.lengthBytes, source.lengthBytes))
        return withTimeoutOrNull(VERIFY_TIMEOUT_MILLIS) {
            verifyFile(endpoint, sessionApiKey, absolutePath, source.lengthBytes)
        } ?: ApiResult.Failure(
            uploadFailure(
                UploadStage.VERIFY_FILE,
                host,
                absolutePath,
                null,
                null,
                sessionApiKey,
                "verification timed out after ${VERIFY_TIMEOUT_MILLIS / 1_000} seconds",
            ),
        )
    }

    /**
     * A one-byte Range request is the only verification the client performs. If the server ignores
     * Range or does not report a total, the upload is accepted as unverified instead of downloading
     * the whole file again.
     */
    private suspend fun verifyFile(
        endpoint: AgentServerEndpoint,
        sessionApiKey: String,
        absolutePath: String,
        expectedSize: Long,
    ): ApiResult<UploadOutcome> {
        val host = endpoint.baseUrl.host
        val downloadUrl = endpoint.baseUrl.newBuilder()
            .addPathSegments("api/file/download")
            .addQueryParameter("path", absolutePath)
            .build()
        val request = Request.Builder()
            .url(downloadUrl)
            .header(SESSION_HEADER, sessionApiKey)
            .header("Accept", "application/octet-stream")
            .header("Range", "bytes=0-0")
            .get()
            .build()
        val response = try {
            executeAsync(request)
        } catch (io: IOException) {
            return ApiResult.Failure(verificationNetworkFailure(host, absolutePath, sessionApiKey, io))
        }
        val status = response.code
        return when {
            status == 206 -> {
                val contentRange = response.headers["Content-Range"].orEmpty()
                val total = CONTENT_RANGE_TOTAL.find(contentRange)
                    ?.groupValues?.getOrNull(1)?.toLongOrNull()
                when {
                    total == expectedSize -> ApiResult.Success(UploadOutcome(verified = true))
                    total == null -> ApiResult.Success(UploadOutcome(verified = false))
                    else -> ApiResult.Failure(
                        uploadFailure(
                            UploadStage.VERIFY_FILE,
                            host,
                            absolutePath,
                            status,
                            "content-range=$contentRange",
                            sessionApiKey,
                            "range reported $total bytes, expected $expectedSize",
                        ),
                    )
                }
            }

            status in 200..299 -> ApiResult.Success(UploadOutcome(verified = false))
            status == 405 || status == 501 -> ApiResult.Success(UploadOutcome(verified = false))
            else -> ApiResult.Failure(
                uploadFailure(
                    UploadStage.VERIFY_FILE,
                    host,
                    absolutePath,
                    status,
                    response.body,
                    sessionApiKey,
                    "range verification failed",
                ),
            )
        }
    }

    private fun verificationNetworkFailure(
        host: String,
        absolutePath: String,
        sessionApiKey: String,
        io: IOException,
    ): ApiError.UploadFailed = uploadFailure(
        UploadStage.VERIFY_FILE,
        host,
        absolutePath,
        null,
        null,
        sessionApiKey,
        "network error: ${io.message ?: io.javaClass.simpleName}",
    )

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

    private suspend fun <T> execute(request: Request, decode: (String) -> T): ApiResult<T> =
        withContext(Dispatchers.IO) {
            try {
                val response = executeAsync(request)
                if (response.code !in 200..299) {
                    return@withContext ApiResult.Failure(
                        apiErrorForStatus(response.code, response.headers["Retry-After"]?.trim()?.toLongOrNull()),
                    )
                }
                ApiResult.Success(decode(response.body))
            } catch (io: IOException) {
                ApiResult.Failure(ApiError.Network(io))
            } catch (serialization: SerializationException) {
                ApiResult.Failure(ApiError.Serialization(serialization))
            }
        }

    override suspend fun downloadFile(
        endpoint: AgentServerEndpoint,
        sessionApiKey: String,
        absolutePath: String,
    ): ApiResult<ByteArray> = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(
                endpoint.fileDownloadUrl().newBuilder()
                    .addQueryParameter("path", absolutePath)
                    .build(),
            )
            .header(SESSION_HEADER, sessionApiKey)
            .header("Accept", "application/octet-stream")
            .get()
            .build()
        try {
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    ApiResult.Failure(apiErrorForStatus(response.code, null))
                } else {
                    val bytes = response.body.byteStream().readAtMost(MAX_THUMBNAIL_BYTES)
                    if (bytes == null) {
                        ApiResult.Failure(ApiError.Network(IOException("thumbnail exceeds 2 MiB")))
                    } else {
                        ApiResult.Success(bytes)
                    }
                }
            }
        } catch (io: IOException) {
            ApiResult.Failure(ApiError.Network(io))
        }
    }

    private suspend fun executeAsync(request: Request): HttpResponseData =
        suspendCancellableCoroutine { continuation ->
            val call = httpClient.newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : okhttp3.Callback {
                override fun onFailure(call: okhttp3.Call, e: IOException) {
                    if (continuation.isActive) continuation.resumeWithException(e)
                }

                override fun onResponse(call: okhttp3.Call, response: okhttp3.Response) {
                    try {
                        response.use {
                            val data = HttpResponseData(
                                code = it.code,
                                headers = it.headers,
                                body = it.body.string(),
                            )
                            if (continuation.isActive) continuation.resume(data)
                        }
                    } catch (io: IOException) {
                        if (continuation.isActive) continuation.resumeWithException(io)
                    }
                }
            })
        }

    companion object {
        const val SESSION_HEADER = "X-Session-API-Key"
        private const val MAX_DIAGNOSTIC_BODY_CHARS = 512
        private const val UPLOAD_TIMEOUT_MILLIS = 120_000L
        private const val VERIFY_TIMEOUT_MILLIS = 20_000L

        /**
         * Uploads can be up to 25 MiB, so use a longer call timeout than the JSON API client.
         *
         * Session credentials use a custom header, which OkHttp does not strip on cross-origin
         * redirects. Reject redirects so X-Session-API-Key is never forwarded to another origin.
         */
        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .followRedirects(false)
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
    private val onProgress: (Long) -> Unit,
) : RequestBody() {

    override fun contentType() = contentType

    override fun contentLength() = length

    override fun writeTo(sink: BufferedSink) {
        val reporter = ProgressReporter(length, onProgress)
        val buffer = ByteArray(PROGRESS_BUFFER_BYTES)
        var sent = 0L
        openStream().use { input ->
            BoundedInputStream(input, length).use { bounded ->
                while (true) {
                    val read = bounded.read(buffer)
                    if (read < 0) break
                    if (read == 0) continue
                    sink.write(buffer, 0, read)
                    sent += read
                    reporter.report(sent)
                }
            }
        }
        reporter.finish()
    }

    private companion object {
        const val PROGRESS_BUFFER_BYTES = 8 * 1024
    }
}

/** Throttles byte progress to at most four callbacks per second, plus one zero and one final. */
private class ProgressReporter(
    private val total: Long,
    private val onProgress: (Long) -> Unit,
) {
    private var lastReportNanos = 0L

    fun report(sent: Long) {
        val now = System.nanoTime()
        if (lastReportNanos == 0L || now - lastReportNanos >= REPORT_INTERVAL_NANOS) {
            lastReportNanos = now
            onProgress(sent)
        }
    }

    fun finish() {
        onProgress(total)
    }

    private companion object {
        const val REPORT_INTERVAL_NANOS = 250_000_000L
    }
}

private data class HttpResponseData(
    val code: Int,
    val headers: okhttp3.Headers,
    val body: String,
)

@Serializable
private data class AgentConversationInfo(val workspace: AgentWorkspace? = null)

@Serializable
private data class AgentWorkspace(@SerialName("working_dir") val workingDir: String? = null)

@Serializable
private data class FileUploadResult(
    val success: Boolean? = null,
    @SerialName("file_size") val fileSize: Long? = null,
)

private val CONTENT_RANGE_TOTAL = Regex("""bytes\s+\d+-\d+/(\d+)""")
private const val MAX_THUMBNAIL_BYTES = 2 * 1024 * 1024

private fun java.io.InputStream.readAtMost(maxBytes: Int): ByteArray? {
    val output = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(8 * 1024)
    var total = 0
    while (true) {
        val read = read(buffer)
        if (read < 0) break
        total += read
        if (total > maxBytes) return null
        output.write(buffer, 0, read)
    }
    return output.toByteArray()
}
