package com.rollinkxx.allhands.ui

import com.rollinkxx.allhands.data.api.ApiError

/** Human readable, non-secret error text for screens. Never includes request payloads or keys. */
fun ApiError.toUserMessage(): String = when (this) {
    is ApiError.Unauthorized -> "Your session expired. Sign in again."
    is ApiError.Forbidden -> "You do not have access to this resource."
    is ApiError.NotFound -> "That resource could not be found."
    is ApiError.Conflict -> "This conversation cannot accept messages right now."
    is ApiError.Gone -> "This conversation is no longer available."
    is ApiError.RateLimited -> retryAfterSeconds
        ?.let { "Too many requests. Try again in ${it}s." }
        ?: "Too many requests. Try again shortly."
    is ApiError.Server -> "The server is unavailable (HTTP $statusCode). Try again later."
    is ApiError.UnexpectedStatus -> "Unexpected response from the server (HTTP $statusCode)."
    is ApiError.Network -> "Network error. Check your connection and try again."
    is ApiError.Serialization -> "The server returned an unexpected response format."
}

fun ApiError.requiresReauthentication(): Boolean = this is ApiError.Unauthorized
