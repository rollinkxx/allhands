package com.rollinkxx.allhands.data.api.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class User(
    val id: String? = null,
    val email: String? = null,
    val name: String? = null,
)
