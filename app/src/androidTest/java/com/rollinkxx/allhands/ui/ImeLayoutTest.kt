package com.rollinkxx.allhands.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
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
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ImeLayoutTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun simulatedImeInsetShrinksTheListWithoutAGap() {
        val entries = (1..20).map { index ->
            ChatEntry(
                id = "m$index",
                kind = ChatEntryKind.USER,
                label = "You",
                body = "message $index",
                timestamp = "2026-12-26T10:00:00Z",
                sender = ChatSender.USER,
            )
        }
        var inset by mutableIntStateOf(0)
        composeRule.setContent {
            AllHandsTheme {
                Box(Modifier.padding(bottom = inset.dp)) {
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
        }
        composeRule.runOnIdle { inset = 200 }
        composeRule.onNodeWithTag(ConversationDetailTestTags.InputBar).assertIsDisplayed()
        composeRule.onNodeWithTag(ConversationDetailTestTags.EventList)
            .performScrollToNode(hasTestTag(ConversationDetailTestTags.entry("m20")))
        composeRule.onNodeWithTag(ConversationDetailTestTags.entry("m20")).assertExists()
    }
}
