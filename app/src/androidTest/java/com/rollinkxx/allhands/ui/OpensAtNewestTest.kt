package com.rollinkxx.allhands.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import com.rollinkxx.allhands.ui.conversation.ChatEntry
import com.rollinkxx.allhands.ui.conversation.ChatEntryKind
import com.rollinkxx.allhands.ui.conversation.ChatRows
import com.rollinkxx.allhands.ui.conversation.ChatSender
import com.rollinkxx.allhands.ui.conversation.ConversationDetailScreen
import com.rollinkxx.allhands.ui.conversation.ConversationDetailTestTags
import com.rollinkxx.allhands.ui.conversation.ConversationDetailUiState
import com.rollinkxx.allhands.ui.theme.AllHandsTheme
import org.junit.Rule
import org.junit.Test

class OpensAtNewestTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun listOpensAtTheNewestMessageWhenRowsAreAlreadyLoaded() {
        val entries = (1..30).map { index ->
            ChatEntry(
                id = "m$index",
                kind = ChatEntryKind.USER,
                label = "You",
                body = "message $index",
                timestamp = "2026-12-26T10:00:${index.toString().padStart(2, '0')}Z",
                sender = ChatSender.USER,
            )
        }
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

        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithTag(ConversationDetailTestTags.BottomSentinel)
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag(ConversationDetailTestTags.BottomSentinel).assertIsDisplayed()
        composeRule.onNodeWithTag(ConversationDetailTestTags.entry("m30")).assertIsDisplayed()
    }
}
