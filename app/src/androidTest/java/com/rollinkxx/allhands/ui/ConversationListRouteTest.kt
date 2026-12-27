package com.rollinkxx.allhands.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.rollinkxx.allhands.data.api.ApiError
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
class ConversationListRouteTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun ComposeTestRule.waitForTag(tag: String) {
        waitUntil(5_000) { onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }
    }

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

    @Test
    fun rendersConversationRowsFromRepository() {
        val repository = FakeConversationRepository().apply {
            searchResult = ApiResult.Success(
                AppConversationPage(items = listOf(conversation("c1", "Build the Android app"))),
            )
        }

        show(repository)
        composeRule.waitForTag(ConversationListTestTags.row("c1"))

        composeRule.onNodeWithTag(ConversationListTestTags.row("c1")).assertIsDisplayed()
        composeRule.onNodeWithText("Build the Android app").assertIsDisplayed()
        composeRule.onNodeWithText("rollinkxx/allhands @ feat/android-greenfield").assertIsDisplayed()
    }

    @Test
    fun refreshKeyReloadsTheListWithoutPullToRefresh() {
        val repository = FakeConversationRepository().apply {
            searchResult = ApiResult.Success(
                AppConversationPage(items = listOf(conversation("c1", "First title"))),
            )
        }
        val refreshKey = mutableIntStateOf(0)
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
                    refreshKey = refreshKey.value,
                )
            }
        }
        composeRule.waitForTag(ConversationListTestTags.row("c1"))

        repository.searchResult = ApiResult.Success(
            AppConversationPage(items = listOf(conversation("c1", "Updated title"))),
        )
        composeRule.runOnUiThread { refreshKey.intValue++ }
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Updated title").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Updated title").assertIsDisplayed()
    }

    @Test
    fun showsRetryActionWhenLoadingFails() {
        val repository = FakeConversationRepository().apply {
            searchResult = ApiResult.Failure(ApiError.Server(500))
        }

        show(repository)
        composeRule.waitForTag(ConversationListTestTags.Error)

        composeRule.onNodeWithTag(ConversationListTestTags.Error).assertIsDisplayed()
        composeRule.onNodeWithTag(ConversationListTestTags.Retry).assertIsDisplayed()
    }

    @Test
    fun showsEmptyStateWhenRepositoryReturnsNothing() {
        val repository = FakeConversationRepository().apply {
            searchResult = ApiResult.Success(AppConversationPage(items = emptyList()))
        }

        show(repository)
        composeRule.waitForTag(ConversationListTestTags.Empty)

        composeRule.onNodeWithTag(ConversationListTestTags.Empty).assertIsDisplayed()
    }
}
