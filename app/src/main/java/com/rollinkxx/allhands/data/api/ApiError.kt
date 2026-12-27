package com.rollinkxx.allhands.data.api

import java.io.IOException

sealed interface ApiError {
    data object Unauthorized : ApiError
    data object Forbidden : ApiError
    data object NotFound : ApiError
    data object Conflict : ApiError
    data object Gone : ApiError
    data class RateLimited(val retryAfterSeconds: Long?) : ApiError
    data class Server(val statusCode: Int) : ApiError
    data class UnexpectedStatus(val statusCode: Int) : ApiError
    data class Network(val cause: IOException) : ApiError
    data class Serialization(val cause: Throwable) : ApiError

    /** Client-side validation failure, detected before any request is sent. */
    data class Local(val failure: LocalFailure) : ApiError

    /**
     * Upload response or post-upload verification failed. [responseBody] is capped and must never
     * contain the session key or API key.
     */
    data class UploadFailed(
        val stage: UploadStage,
        val host: String,
        val path: String,
        val httpStatus: Int?,
        val responseBody: String?,
        val reason: String,
    ) : ApiError
}

enum class UploadStage { RESOLVING, WORKSPACE, UPLOAD_RESPONSE, VERIFY_FILE }

enum class LocalFailure {
    EmptyFile,
    FileTooLarge,
    InvalidFileName,
    InvalidUploadPath,
    UntrustedAgentServer,
    MissingSessionKey,
    UnreadableFile,
    EmptyInstruction,
}
