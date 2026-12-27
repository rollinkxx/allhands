package com.rollinkxx.allhands.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.rollinkxx.allhands.ui.conversation.ConversationDetailTestTags
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class InputBarLayoutTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun shortDraftDoesNotChangeInputBarHeight() {
        showDetail(composeRule, rows = emptyList())
        val before = composeRule.onNodeWithTag(ConversationDetailTestTags.InputBar).getBoundsInRoot()
        composeRule.onNodeWithTag(ConversationDetailTestTags.Input).performTextInput("hi")
        val after = composeRule.onNodeWithTag(ConversationDetailTestTags.InputBar).getBoundsInRoot()
        assertEquals((before.bottom - before.top).value, (after.bottom - after.top).value, 1f)
    }
}
