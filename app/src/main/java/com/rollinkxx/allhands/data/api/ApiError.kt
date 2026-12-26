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
}
