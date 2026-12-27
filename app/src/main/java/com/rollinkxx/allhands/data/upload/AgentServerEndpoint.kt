package com.rollinkxx.allhands.data.upload

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** Agent server base URL plus the conversation it serves. Built only from an API conversation URL. */
data class AgentServerEndpoint(
    val baseUrl: HttpUrl,
    val conversationId: String,
) {
    fun conversationInfoUrl(): HttpUrl =
        baseUrl.newBuilder()
            .addPathSegments("api/conversations")
            .addPathSegment(conversationId)
            .build()

    fun fileUploadUrl(): HttpUrl =
        baseUrl.newBuilder()
            .addPathSegments("api/file/upload")
            .build()

    fun fileDownloadUrl(): HttpUrl =
        baseUrl.newBuilder()
            .addPathSegments("api/file/download")
            .build()
}

sealed interface EndpointResolution {
    data class Resolved(val endpoint: AgentServerEndpoint) : EndpointResolution
    data object MissingUrl : EndpointResolution
    data object MalformedUrl : EndpointResolution
    data object InsecureScheme : EndpointResolution
    data object UntrustedHost : EndpointResolution
    data object UnexpectedPath : EndpointResolution
}

/**
 * Derives the agent-server endpoint from `conversation_url` returned by the Cloud API. User input
 * never reaches this policy, and only HTTPS hosts under the OpenHands runtime domains are accepted.
 */
object AgentServerUrlPolicy {
    private val TRUSTED_EXACT_HOSTS = setOf("all-hands.dev", "openhands.dev")
    private val TRUSTED_HOST_SUFFIXES = listOf(".all-hands.dev", ".openhands.dev")
    private const val HTTPS_PORT = 443

    fun isTrustedHost(host: String): Boolean {
        val normalized = host.lowercase()
        return normalized in TRUSTED_EXACT_HOSTS || TRUSTED_HOST_SUFFIXES.any { normalized.endsWith(it) }
    }

    fun resolve(conversationUrl: String?, conversationId: String): EndpointResolution {
        if (conversationUrl.isNullOrBlank() || conversationId.isBlank()) {
            return EndpointResolution.MissingUrl
        }
        val url = conversationUrl.trim().toHttpUrlOrNull() ?: return EndpointResolution.MalformedUrl
        if (url.scheme != "https") return EndpointResolution.InsecureScheme
        if (!isTrustedHost(url.host)) return EndpointResolution.UntrustedHost
        if (url.port != HTTPS_PORT) return EndpointResolution.UntrustedHost
        if (url.username.isNotEmpty() || url.password.isNotEmpty()) return EndpointResolution.MalformedUrl
        if (url.query != null || url.fragment != null) return EndpointResolution.MalformedUrl
        if (url.pathSegments != listOf("api", "conversations", conversationId)) {
            return EndpointResolution.UnexpectedPath
        }

        val baseUrl = url.newBuilder()
            .encodedPath("/")
            .query(null)
            .fragment(null)
            .build()
        return EndpointResolution.Resolved(AgentServerEndpoint(baseUrl = baseUrl, conversationId = conversationId))
    }
}
