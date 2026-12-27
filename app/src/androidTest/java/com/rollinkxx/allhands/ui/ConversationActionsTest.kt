package com.rollinkxx.allhands.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.rollinkxx.allhands.data.api.ApiResult
import com.rollinkxx.allhands.data.api.model.AppConversationPage
import com.rollinkxx.allhands.data.secure.AuthIdentity
import com.rollinkxx.allhands.testing.FakeConversationRepository
import com.rollinkxx.allhands.testing.conversation
import com.rollinkxx.allhands.ui.conversation.ConversationListRoute
import com.rollinkxx.allhands.ui.conversation.ConversationListTestTags
import com.rollinkxx.allhands.ui.theme.AllHandsTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ConversationActionsTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun show(repository: FakeConversationRepository) {
        composeRule.setContent {
            AllHandsTheme {
                ConversationListRoute(
                    repository = repository,
                    identity = AuthIdentity(email = "dev@example.com"),
                    onNewConversation = {},
                    onOpenConversation = {},
                    onSignOut = {},
                    onSessionExpired = {},
                    searchDebounceMillis = 0,
                )
            }
        }
    }

    private fun repository() = FakeConversationRepository().apply {
        searchResult = ApiResult.Success(
            AppConversationPage(items = listOf(conversation("c1", "Build the Android app"))),
        )
    }

    @Test
    fun longPressOpensSheetAndDeleteNeedsConfirmation() {
        show(repository())
        composeRule.waitForTag(ConversationListTestTags.row("c1"))
        composeRule.onNodeWithTag(ConversationListTestTags.row("c1"))
            .performTouchInput { longClick() }
        composeRule.onNodeWithTag(ConversationListTestTags.ActionSheet).assertIsDisplayed()
        composeRule.onNodeWithTag(ConversationListTestTags.ActionDelete).performClick()
        composeRule.onNodeWithTag(ConversationListTestTags.DeleteDialog).assertIsDisplayed()
        composeRule.onAllNodesWithText("Build the Android app", substring = true).onFirst().assertIsDisplayed()
        composeRule.onNodeWithTag(ConversationListTestTags.DeleteConfirm).performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithTag(ConversationListTestTags.row("c1"))
                .fetchSemanticsNodes().isEmpty()
        }
    }

    @Test
    fun renameChangesTheTitle() {
        show(repository())
        composeRule.waitForTag(ConversationListTestTags.row("c1"))
        composeRule.onNodeWithTag(ConversationListTestTags.row("c1"))
            .performTouchInput { longClick() }
        composeRule.onNodeWithTag(ConversationListTestTags.ActionRename).performClick()
        composeRule.onNodeWithTag(ConversationListTestTags.RenameInput).performTextClearance()
        composeRule.onNodeWithTag(ConversationListTestTags.RenameInput).performTextInput("Renamed")
        composeRule.onNodeWithTag(ConversationListTestTags.RenameConfirm).performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Renamed").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Renamed").assertIsDisplayed()
    }
}
