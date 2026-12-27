package com.rollinkxx.allhands.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.rollinkxx.allhands.ui.conversation.ChatRows
import com.rollinkxx.allhands.ui.conversation.ConversationDetailTestTags
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ImageBubbleTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun imageBubbleKeepsAspectRatioAndShowsClock() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val uri = imageUri(context, "bubble.png", width = 400, height = 200)
        val entry = attachmentEntry("img1", "bubble.png", "image/png", localUri = uri.toString())
        showDetail(composeRule, rows = ChatRows.build(listOf(entry)), entries = listOf(entry))
        composeRule.waitForTag(ConversationDetailTestTags.imageBubble("img1"))
        composeRule.onNodeWithTag(ConversationDetailTestTags.imageBubbleTime("img1"), useUnmergedTree = true).assertIsDisplayed()
        val bubble = composeRule.onNodeWithTag(ConversationDetailTestTags.imageBubble("img1")).getBoundsInRoot()
        val root = composeRule.onRoot().getBoundsInRoot()
        assertTrue((bubble.right - bubble.left).value <= (root.right - root.left).value * 0.8f)
    }
}
