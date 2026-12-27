package com.rollinkxx.allhands.ui

import androidx.compose.ui.test.assertIsDisplayed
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
import org.junit.Rule
import org.junit.Test

class MessageAlwaysInBubbleUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun userAndAssistantMessagesRenderInsideBubbles() {
        val entries = listOf(
            ChatEntry(
                id = "u1",
                kind = ChatEntryKind.USER,
                label = "You",
                body = "hello",
                timestamp = "2026-12-26T10:00:00Z",
                sender = ChatSender.USER,
            ),
            ChatEntry(
                id = "a1",
                kind = ChatEntryKind.ASSISTANT,
                label = "Assistant",
                body = "hi",
                timestamp = "2026-12-26T10:00:01Z",
                sender = ChatSender.AGENT,
            ),
        )
        composeRule.setContent {
            AllHandsTheme(animationsEnabled = false) {
                ConversationDetailScreen(
                    state = ConversationDetailUiState(
                        conversationId = "conv_1",
                        isLoading = false,
                        entries = entries,
                        rows = ChatRows.build(entries),
                    ),
                    onSend = {},
                    onRetry = {},
                    onBack = {},
                    onAttachFile = {},
                )
            }
        }

        composeRule.onNodeWithTag(ConversationDetailTestTags.bubble("u1")).assertExists()
        composeRule.onNodeWithTag(ConversationDetailTestTags.bubble("a1")).assertExists()
        composeRule.onNodeWithTag(
            ConversationDetailTestTags.entryBody("u1"),
            useUnmergedTree = true,
        ).assertExists()
        composeRule.onNodeWithTag(
            ConversationDetailTestTags.entryBody("a1"),
            useUnmergedTree = true,
        ).assertExists()
    }

    @Test
    fun animatedMessageBubbleIsVisibleWithItsAvatar() {
        val entries = listOf(
            ChatEntry(
                id = "a1",
                kind = ChatEntryKind.ASSISTANT,
                label = "Assistant",
                body = "hi",
                timestamp = "2026-12-26T10:00:01Z",
                sender = ChatSender.AGENT,
            ),
        )
        composeRule.setContent {
            AllHandsTheme(animationsEnabled = true) {
                ConversationDetailScreen(
                    state = ConversationDetailUiState(
                        conversationId = "conv_1",
                        isLoading = false,
                        entries = entries,
                        rows = ChatRows.build(entries),
                        animateEntryId = "a1",
                    ),
                    onSend = {},
                    onRetry = {},
                    onBack = {},
                    onAttachFile = {},
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag(ConversationDetailTestTags.bubble("a1")).assertIsDisplayed()
    }
}
