package com.rollinkxx.allhands.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.rollinkxx.allhands.ui.conversation.ChatRows
import com.rollinkxx.allhands.ui.conversation.ConversationDetailTestTags
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ImageBubbleViewerTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun tapOpensViewerAndBackClosesOnlyTheViewer() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val uri = imageUri(context, "viewer.png")
        val entry = attachmentEntry("img4", "viewer.png", "image/png", localUri = uri.toString())
        showDetail(composeRule, rows = ChatRows.build(listOf(entry)), entries = listOf(entry))
        composeRule.waitForTag(ConversationDetailTestTags.imageBubble("img4"))
        composeRule.onNodeWithTag(ConversationDetailTestTags.imageBubble("img4")).performClick()
        composeRule.onNodeWithTag(ConversationDetailTestTags.ImagePreview).assertIsDisplayed()
        composeRule.runOnUiThread {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithTag(ConversationDetailTestTags.ImagePreview)
                .fetchSemanticsNodes().isEmpty()
        }
        composeRule.onNodeWithTag(ConversationDetailTestTags.Screen).assertIsDisplayed()
    }
}
