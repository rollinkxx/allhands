package com.rollinkxx.allhands.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.rollinkxx.allhands.ui.conversation.ChatRows
import com.rollinkxx.allhands.ui.conversation.ConversationDetailTestTags
import com.rollinkxx.allhands.ui.conversation.EntryState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ImageBubbleStatusTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun show(state: EntryState) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val uri = imageUri(context, "status-${state.name}.png")
        val entry = attachmentEntry("img2", "status.png", "image/png", localUri = uri.toString(), state = state)
        showDetail(composeRule, rows = ChatRows.build(listOf(entry)), entries = listOf(entry))
        composeRule.waitForTag(ConversationDetailTestTags.imageBubble("img2"))
    }

    @Test
    fun uploadingShowsProgressOverlay() {
        show(EntryState.UPLOADING)
        composeRule.onNodeWithTag(ConversationDetailTestTags.imageBubbleProgress("img2"), useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun uploadedShowsSentLabel() {
        show(EntryState.UPLOADED)
        composeRule.onNodeWithTag(ConversationDetailTestTags.imageBubbleSent("img2"), useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun failedShowsRetry() {
        show(EntryState.FAILED)
        composeRule.onNodeWithTag(ConversationDetailTestTags.imageBubbleFailed("img2"), useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag(ConversationDetailTestTags.imageBubbleRetry("img2"), useUnmergedTree = true).assertIsDisplayed()
    }
}
