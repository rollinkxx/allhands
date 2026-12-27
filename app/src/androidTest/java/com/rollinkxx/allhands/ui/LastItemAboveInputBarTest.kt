package com.rollinkxx.allhands.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import com.rollinkxx.allhands.ui.conversation.ChatEntry
import com.rollinkxx.allhands.ui.conversation.ChatEntryKind
import com.rollinkxx.allhands.ui.conversation.ChatRows
import com.rollinkxx.allhands.ui.conversation.ChatSender
import com.rollinkxx.allhands.ui.conversation.ConversationDetailScreen
import com.rollinkxx.allhands.ui.conversation.ConversationDetailTestTags
import com.rollinkxx.allhands.ui.conversation.ConversationDetailUiState
import com.rollinkxx.allhands.ui.theme.AllHandsTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class LastItemAboveInputBarTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun lastItemIsFullyAboveTheInputBar() {
        val body = (1..12).joinToString("\n") { "line $it" }
        val entries = listOf(
            ChatEntry(
                id = "m1",
                kind = ChatEntryKind.USER,
                label = "You",
                body = body,
                timestamp = "2026-12-26T10:00:00Z",
                sender = ChatSender.USER,
            ),
        )
        val state = ConversationDetailUiState(
            conversationId = "conv_1",
            isLoading = false,
            entries = entries,
            rows = ChatRows.build(entries),
            totalEntries = entries.size,
        )

        composeRule.setContent {
            AllHandsTheme(animationsEnabled = false) {
                ConversationDetailScreen(
                    state = state,
                    onSend = {},
                    onRetry = {},
                    onBack = {},
                    onAttachFile = {},
                    onNewMessagesSeen = {},
                )
            }
        }

        composeRule.waitForIdle()
        val item = composeRule.onNodeWithTag(ConversationDetailTestTags.entry("m1"))
            .fetchSemanticsNode().boundsInRoot
        val input = composeRule.onNodeWithTag(ConversationDetailTestTags.InputBar)
            .fetchSemanticsNode().boundsInRoot
        assertTrue(
            "last item bottom ${item.bottom} must be above input top ${input.top}",
            item.bottom <= input.top + 1f,
        )
    }
}
