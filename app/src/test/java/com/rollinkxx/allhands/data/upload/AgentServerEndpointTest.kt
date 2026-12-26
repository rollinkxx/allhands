package com.rollinkxx.allhands.data.upload

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentServerEndpointTest {

    private val conversationId = "8ef1e521a4a146788ec83d878e9d0b30"
    private val validUrl = "https://sandbox.prod-runtime.all-hands.dev/api/conversations/$conversationId"

    @Test
    fun `resolves the https runtime host and drops the api path`() {
        val resolution = AgentServerUrlPolicy.resolve(validUrl, conversationId)

        assertTrue(resolution is EndpointResolution.Resolved)
        val endpoint = (resolution as EndpointResolution.Resolved).endpoint
        assertEquals("https://sandbox.prod-runtime.all-hands.dev/", endpoint.baseUrl.toString())
        assertEquals(conversationId, endpoint.conversationId)
        assertEquals(
            "https://sandbox.prod-runtime.all-hands.dev/api/file/upload",
            endpoint.fileUploadUrl().toString(),
        )
        assertEquals(
            "https://sandbox.prod-runtime.all-hands.dev/api/conversations/$conversationId",
            endpoint.conversationInfoUrl().toString(),
        )
    }

    @Test
    fun `only openhands runtime hosts are trusted`() {
        assertTrue(AgentServerUrlPolicy.isTrustedHost("app.all-hands.dev"))
        assertTrue(AgentServerUrlPolicy.isTrustedHost("sandbox.prod-runtime.all-hands.dev"))
        assertTrue(AgentServerUrlPolicy.isTrustedHost("canvas.openhands.dev"))
        assertFalse(AgentServerUrlPolicy.isTrustedHost("all-hands.dev.evil.example"))
        assertFalse(AgentServerUrlPolicy.isTrustedHost("evil-all-hands.dev"))
        assertFalse(AgentServerUrlPolicy.isTrustedHost("prod-runtime.all-hands.dev.evil"))
        assertFalse(AgentServerUrlPolicy.isTrustedHost("example.com"))
    }

    @Test
    fun `rejects missing malformed and insecure urls`() {
        assertEquals(EndpointResolution.MissingUrl, AgentServerUrlPolicy.resolve(null, conversationId))
        assertEquals(EndpointResolution.MissingUrl, AgentServerUrlPolicy.resolve("   ", conversationId))
        assertEquals(EndpointResolution.MissingUrl, AgentServerUrlPolicy.resolve(validUrl, " "))
        assertEquals(EndpointResolution.MalformedUrl, AgentServerUrlPolicy.resolve("not a url", conversationId))
        assertEquals(
            EndpointResolution.InsecureScheme,
            AgentServerUrlPolicy.resolve(validUrl.replace("https://", "http://"), conversationId),
        )
    }

    @Test
    fun `rejects untrusted hosts and non default ports`() {
        assertEquals(
            EndpointResolution.UntrustedHost,
            AgentServerUrlPolicy.resolve(
                "https://evil.example.com/api/conversations/$conversationId",
                conversationId,
            ),
        )
        assertEquals(
            EndpointResolution.UntrustedHost,
            AgentServerUrlPolicy.resolve(
                "https://sandbox.prod-runtime.all-hands.dev.evil.example/api/conversations/$conversationId",
                conversationId,
            ),
        )
        assertEquals(
            EndpointResolution.UntrustedHost,
            AgentServerUrlPolicy.resolve(
                "https://sandbox.prod-runtime.all-hands.dev:8443/api/conversations/$conversationId",
                conversationId,
            ),
        )
    }

    @Test
    fun `rejects credentials query fragments and mismatched paths`() {
        assertEquals(
            EndpointResolution.MalformedUrl,
            AgentServerUrlPolicy.resolve(
                "https://user:pass@sandbox.prod-runtime.all-hands.dev/api/conversations/$conversationId",
                conversationId,
            ),
        )
        assertEquals(
            EndpointResolution.MalformedUrl,
            AgentServerUrlPolicy.resolve("$validUrl?debug=1", conversationId),
        )
        assertEquals(
            EndpointResolution.UnexpectedPath,
            AgentServerUrlPolicy.resolve(
                "https://sandbox.prod-runtime.all-hands.dev/api/conversations/other-id",
                conversationId,
            ),
        )
        assertEquals(
            EndpointResolution.UnexpectedPath,
            AgentServerUrlPolicy.resolve(
                "https://sandbox.prod-runtime.all-hands.dev/api/conversations/$conversationId/extra",
                conversationId,
            ),
        )
    }
}
