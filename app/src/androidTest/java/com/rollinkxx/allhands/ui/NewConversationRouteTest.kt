package com.rollinkxx.allhands.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.rollinkxx.allhands.data.api.ApiResult
import com.rollinkxx.allhands.data.api.model.AppConversationStartTask
import com.rollinkxx.allhands.testing.FakeConversationCreationRepository
import com.rollinkxx.allhands.ui.conversation.NewConversationRoute
import com.rollinkxx.allhands.ui.conversation.NewConversationTestTags
import com.rollinkxx.allhands.ui.theme.AllHandsTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NewConversationRouteTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun show(
        repository: FakeConversationCreationRepository,
        onCreated: (String) -> Unit = {},
    ) {
        composeRule.setContent {
            AllHandsTheme {
                NewConversationRoute(
                    repository = repository,
                    onBack = {},
                    onConversationCreated = onCreated,
                    onSessionExpired = {},
                )
            }
        }
    }

    @Test
    fun submitIsDisabledUntilAnInstructionIsEntered() {
        show(FakeConversationCreationRepository())

        composeRule.onNodeWithTag(NewConversationTestTags.Screen).assertIsDisplayed()
        composeRule.onNodeWithTag(NewConversationTestTags.Submit).assertIsNotEnabled()

        composeRule.onNodeWithTag(NewConversationTestTags.Instruction).performTextInput("Add a dark theme")

        composeRule.onNodeWithTag(NewConversationTestTags.Submit).assertIsEnabled()
    }

    @Test
    fun readyStartTaskNavigatesToTheNewConversation() {
        val repository = FakeConversationCreationRepository().apply {
            startResult = ApiResult.Success(
                AppConversationStartTask(id = "task_1", status = "READY", appConversationId = "conv_42"),
            )
        }
        var created: String? = null

        show(repository) { created = it }
        composeRule.onNodeWithTag(NewConversationTestTags.Instruction).performTextInput("Add a dark theme")
        composeRule.onNodeWithTag(NewConversationTestTags.Repository).performTextInput("rollinkxx/allhands")
        composeRule.onNodeWithTag(NewConversationTestTags.Submit).performClick()

        composeRule.waitUntil(5_000) { created != null }
        assertEquals("conv_42", created)
        assertEquals(1, repository.startCalls.size)
        assertEquals("rollinkxx/allhands", repository.startCalls.single().repository)
    }
}
