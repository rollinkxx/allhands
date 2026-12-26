package com.rollinkxx.allhands.data.api

import com.rollinkxx.allhands.data.api.model.AppConversation
import com.rollinkxx.allhands.data.api.model.AppConversationPage
import com.rollinkxx.allhands.data.api.model.ConversationEvent
import com.rollinkxx.allhands.data.api.model.ConversationEventPage
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenHandsDtoTest {

    @Test
    fun `search payload with real shape parses and ignores unknown fields`() {
        val payload = """
            {
              "items": [
                {
                  "id": "conv_01",
                  "title": "Fix failing tests",
                  "sandbox_status": "RUNNING",
                  "execution_status": "IDLE",
                  "selected_repository": "rollinkxx/allhands",
                  "selected_branch": "feat/android-greenfield",
                  "created_at": "2026-12-26T10:00:00Z",
                  "updated_at": "2026-12-26T10:05:00Z",
                  "conversation_url": "https://app.all-hands.dev/conversations/conv_01",
                  "metrics": {"total_cost": 0.12, "token_usage": {"input": 100, "output": 200}},
                  "agent_kind": "openhands",
                  "tags": ["android", "phase-2"],
                  "unknown_nested": {"a": [1, 2, 3]}
                }
              ],
              "next_page_id": "page_2",
              "total_count": 1
            }
        """.trimIndent()

        val page = OpenHandsJson.decodeFromString(AppConversationPage.serializer(), payload)

        assertEquals(1, page.items.size)
        val item = page.items.single()
        assertEquals("conv_01", item.id)
        assertEquals("Fix failing tests", item.title)
        assertEquals("RUNNING", item.sandboxStatus)
        assertEquals("IDLE", item.executionStatus)
        assertEquals("rollinkxx/allhands", item.selectedRepository)
        assertEquals("feat/android-greenfield", item.selectedBranch)
        assertEquals("2026-12-26T10:00:00Z", item.createdAt)
        assertEquals("2026-12-26T10:05:00Z", item.updatedAt)
        assertEquals("https://app.all-hands.dev/conversations/conv_01", item.conversationUrl)
        assertTrue(item.metrics is JsonObject)
        assertEquals("page_2", page.nextPageId)
    }

    @Test
    fun `search payload without optional fields parses`() {
        val payload = """{"items":[{"id":"conv_02"}]}"""

        val page = OpenHandsJson.decodeFromString(AppConversationPage.serializer(), payload)

        val item = page.items.single()
        assertEquals("conv_02", item.id)
        assertNull(item.title)
        assertNull(item.sandboxStatus)
        assertNull(item.executionStatus)
        assertNull(item.selectedRepository)
        assertNull(item.selectedBranch)
        assertNull(item.createdAt)
        assertNull(item.updatedAt)
        assertNull(item.conversationUrl)
        assertNull(item.metrics)
        assertNull(page.nextPageId)
    }

    @Test
    fun `empty search page with explicit nulls parses`() {
        val payload = """{"items":[],"next_page_id":null}"""

        val page = OpenHandsJson.decodeFromString(AppConversationPage.serializer(), payload)

        assertTrue(page.items.isEmpty())
        assertNull(page.nextPageId)
    }

    @Test
    fun `events payload with mixed kinds and values parses without crashing`() {
        val payload = """
            {
              "items": [
                {
                  "id": "evt_1",
                  "key": "action",
                  "kind": "ActionEvent",
                  "source": "agent",
                  "timestamp": "2026-12-26T10:00:01Z",
                  "value": {"command": "ls -la", "timeout": 30},
                  "display_id": "1"
                },
                {
                  "id": "evt_2",
                  "key": "observation",
                  "kind": "ObservationEvent",
                  "source": "environment",
                  "timestamp": "2026-12-26T10:00:02Z",
                  "value": "plain text observation"
                },
                {
                  "id": "evt_3",
                  "kind": "SomeUnreleasedKind",
                  "value": [1, 2, 3],
                  "future_field": {"nested": true}
                },
                {
                  "id": "evt_4"
                }
              ],
              "next_page_id": "evt_page_2"
            }
        """.trimIndent()

        val page = OpenHandsJson.decodeFromString(ConversationEventPage.serializer(), payload)

        assertEquals(4, page.items.size)
        assertEquals("evt_page_2", page.nextPageId)

        val action = page.items[0]
        assertEquals("evt_1", action.id)
        assertEquals("action", action.key)
        assertEquals("ActionEvent", action.kind)
        assertEquals("agent", action.source)
        assertEquals("2026-12-26T10:00:01Z", action.timestamp)
        assertEquals("ls -la", action.value?.jsonObject?.get("command")?.jsonPrimitive?.content)

        val observation = page.items[1]
        assertEquals("ObservationEvent", observation.kind)
        assertEquals("plain text observation", observation.value?.jsonPrimitive?.content)

        val unknown = page.items[2]
        assertEquals("SomeUnreleasedKind", unknown.kind)
        assertTrue(unknown.value is JsonArray)

        val bare = page.items[3]
        assertEquals("evt_4", bare.id)
        assertNull(bare.kind)
        assertNull(bare.value)
    }

    @Test
    fun `events page without optional fields parses`() {
        val payload = """{"items":[{"id":"evt_only_id"}]}"""

        val page = OpenHandsJson.decodeFromString(ConversationEventPage.serializer(), payload)

        assertEquals(1, page.items.size)
        assertNull(page.nextPageId)
        assertNull(page.items.single().value)
    }

    @Test
    fun `conversation item decodes standalone with null metrics`() {
        val payload = """{"id":"conv_03","metrics":null,"title":"Only title"}"""

        val item = OpenHandsJson.decodeFromString(AppConversation.serializer(), payload)

        assertEquals("conv_03", item.id)
        assertEquals("Only title", item.title)
        assertNull(item.metrics)
    }

    @Test
    fun `event value keeps scalar types`() {
        val payload = """{"items":[{"id":"evt_5","kind":"TokenEvent","value":42}]}"""

        val page: ConversationEventPage =
            OpenHandsJson.decodeFromString(ConversationEventPage.serializer(), payload)
        val event: ConversationEvent = page.items.single()

        assertEquals(JsonPrimitive(42), event.value)
    }

    @Test
    fun `session key is parsed but never printed`() {
        val payload = """
            {
              "id": "conv_04",
              "conversation_url": "https://sandbox.prod-runtime.all-hands.dev/api/conversations/conv_04",
              "session_api_key": "super-secret-session-key"
            }
        """.trimIndent()

        val item = OpenHandsJson.decodeFromString(AppConversation.serializer(), payload)

        assertEquals("super-secret-session-key", item.sessionApiKey)
        assertTrue(!item.toString().contains("super-secret-session-key"))
        assertTrue(item.toString().contains("<redacted>"))
    }
}
