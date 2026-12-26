package com.rollinkxx.allhands.data.api

import kotlinx.serialization.json.Json

val OpenHandsJson: Json = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
}
