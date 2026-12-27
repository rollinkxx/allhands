package com.rollinkxx.allhands.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import com.rollinkxx.allhands.ui.conversation.ConversationDetailScreen
import com.rollinkxx.allhands.ui.conversation.ConversationDetailTestTags
import com.rollinkxx.allhands.ui.conversation.ConversationDetailUiState
import com.rollinkxx.allhands.ui.theme.AllHandsTheme
import org.junit.Rule
import org.junit.Test

class LoadingIndicatorUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun loadingIndicatorIsVisibleDuringInitialMultiPageFetch() {
        composeRule.setContent {
            AllHandsTheme(animationsEnabled = false) {
                ConversationDetailScreen(
                    state = ConversationDetailUiState(
                        conversationId = "conv_1",
                        isLoading = false,
                        isLoadingInitial = true,
                    ),
                    onSend = {},
                    onRetry = {},
                    onBack = {},
                    onAttachFile = {},
                )
            }
        }

        composeRule.onNodeWithTag(ConversationDetailTestTags.Loading).assertIsDisplayed()
    }
}
