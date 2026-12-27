package com.rollinkxx.allhands.ui

import com.rollinkxx.allhands.data.api.ApiError
import com.rollinkxx.allhands.data.api.LocalFailure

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
    is ApiError.UploadFailed -> buildString {
        append("File upload failed during ${stage.name.lowercase().replace('_', ' ')}: $reason.")
        httpStatus?.let { append(" HTTP $it.") }
        append(" Host: $host.")
        append(" Path: $path.")
        responseBody?.takeIf { it.isNotBlank() }?.let { append(" Response: $it") }
    }

    is ApiError.Local -> when (failure) {
        LocalFailure.EmptyFile -> "That file is empty."
        LocalFailure.FileTooLarge -> "The file is larger than the 25 MiB upload limit."
        LocalFailure.InvalidFileName -> "That file name is not supported."
        LocalFailure.InvalidUploadPath -> "The upload destination is not valid."
        LocalFailure.UntrustedAgentServer -> "This conversation's file server address is not trusted."
        LocalFailure.MissingSessionKey -> "This conversation has no active file session. Refresh and try again."
        LocalFailure.UnreadableFile -> "That file could not be read."
        LocalFailure.EmptyInstruction -> "Enter an instruction for the new conversation."
    }
}

fun ApiError.requiresReauthentication(): Boolean = this is ApiError.Unauthorized
