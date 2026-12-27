package com.rollinkxx.allhands.ui

import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.rollinkxx.allhands.testing.FakeConversationCreationRepository
import com.rollinkxx.allhands.testing.FakeConversationFilesRepository
import com.rollinkxx.allhands.testing.FakeConversationRepository
import com.rollinkxx.allhands.ui.conversation.ConversationDetailRoute
import com.rollinkxx.allhands.ui.conversation.ConversationListRoute
import com.rollinkxx.allhands.ui.conversation.NewConversationRoute
import com.rollinkxx.allhands.ui.theme.AllHandsTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BackNavigationTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun pressSystemBack() {
        composeRule.runOnUiThread {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()
    }

    @Test
    fun systemBackFromDetailNavigatesBack() {
        var backCalls = 0
        composeRule.setContent {
            AllHandsTheme {
                ConversationDetailRoute(
                    conversationId = "conv_1",
                    repository = FakeConversationRepository(),
                    filesRepository = FakeConversationFilesRepository(),
                    onBack = { backCalls++ },
                    onSessionExpired = {},
                    pollIntervalMillis = 60_000,
                )
            }
        }
        composeRule.waitUntil(5_000) { backCalls == 0 }

        pressSystemBack()

        composeRule.waitUntil(5_000) { backCalls == 1 }
    }

    @Test
    fun systemBackFromNewConversationNavigatesBack() {
        var backCalls = 0
        composeRule.setContent {
            AllHandsTheme {
                NewConversationRoute(
                    repository = FakeConversationCreationRepository(),
                    onBack = { backCalls++ },
                    onConversationCreated = {},
                    onSessionExpired = {},
                )
            }
        }

        pressSystemBack()

        composeRule.waitUntil(5_000) { backCalls == 1 }
    }

    @Test
    fun overlayClosesBeforeNavigation() {
        val overlayOpen = mutableStateOf(true)
        val navigations = mutableIntStateOf(0)
        composeRule.setContent {
            AllHandsTheme {
                AppBackHandler(
                    overlayOpen = overlayOpen.value,
                    onCloseOverlay = { overlayOpen.value = false },
                    onNavigateBack = { navigations.intValue++ },
                )
                Text(
                    text = "overlay=${overlayOpen.value} nav=${navigations.intValue}",
                    modifier = Modifier.testTag("back_state"),
                )
            }
        }

        pressSystemBack()
        composeRule.onNodeWithTag("back_state").assertIsDisplayed()
        assertEquals(false, overlayOpen.value)
        assertEquals(0, navigations.intValue)

        pressSystemBack()
        assertEquals(1, navigations.intValue)
    }

    @Test
    fun listDoesNotInterceptSystemBack() {
        composeRule.setContent {
            AllHandsTheme {
                ConversationListRoute(
                    repository = FakeConversationRepository(),
                    identity = null,
                    onOpenConversation = {},
                    onNewConversation = {},
                    onSignOut = {},
                    onSessionExpired = {},
                    searchDebounceMillis = 0,
                )
            }
        }
        composeRule.waitForIdle()

        var hasCallbacks = true
        composeRule.runOnUiThread {
            hasCallbacks = composeRule.activity.onBackPressedDispatcher.hasEnabledCallbacks()
        }
        assertFalse("list must let the system back leave the app", hasCallbacks)
    }
}
