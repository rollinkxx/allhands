package com.rollinkxx.allhands.data.secure

import kotlinx.serialization.Serializable

/** Identity returned by `GET /api/v1/users/me`, kept alongside the API key after validation. */
@Serializable
data class AuthIdentity(
    val id: String? = null,
    val email: String? = null,
    val name: String? = null,
) {
    val displayLabel: String
        get() = email?.takeIf { it.isNotBlank() }
            ?: name?.takeIf { it.isNotBlank() }
            ?: id?.takeIf { it.isNotBlank() }
            ?: "Signed in"
}
