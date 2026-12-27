package com.rollinkxx.allhands.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.rollinkxx.allhands.ui.conversation.ChatRows
import com.rollinkxx.allhands.ui.conversation.ConversationDetailTestTags
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ImageBubbleRestoreTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun missingLocalUriLoadsFromAgentServerWithPlaceholder() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val uri = imageUri(context, "restore.png")
        val bytes = File(uri.path!!).readBytes()
        val gate = CompletableDeferred<ByteArray?>()
        val entry = attachmentEntry("img3", "restore.png", "image/png", relativePath = "uploads/restore.png")
        showDetail(composeRule, rows = ChatRows.build(listOf(entry)), entries = listOf(entry)) {
            gate.await()
        }
        composeRule.onNodeWithTag(ConversationDetailTestTags.imageBubblePlaceholder("img3"), useUnmergedTree = true).assertIsDisplayed()
        gate.complete(bytes)
        composeRule.waitForTag(ConversationDetailTestTags.imageBubbleImage("img3"))
        composeRule.onNodeWithTag(ConversationDetailTestTags.imageBubbleImage("img3"), useUnmergedTree = true).assertIsDisplayed()
    }
}
