package com.rollinkxx.allhands.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.rollinkxx.allhands.ui.conversation.ChatRows
import com.rollinkxx.allhands.ui.conversation.ConversationDetailTestTags
import com.rollinkxx.allhands.ui.conversation.ThumbnailKind
import com.rollinkxx.allhands.ui.conversation.thumbnailKind
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AttachmentThumbnailTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun imageTypesAreImagesAndPdfIsAFile() {
        assertEquals(ThumbnailKind.IMAGE, thumbnailKind("image/jpeg", "a.jpg"))
        assertEquals(ThumbnailKind.IMAGE, thumbnailKind("image/png", "a.png"))
        assertEquals(ThumbnailKind.FILE, thumbnailKind("application/pdf", "a.pdf"))
    }

    @Test
    fun pngShowsAnImageBubble() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val uri = imageUri(context, "thumb.png")
        val entry = attachmentEntry("a1", "thumb.png", "image/png", localUri = uri.toString())
        showDetail(composeRule, rows = ChatRows.build(listOf(entry)), entries = listOf(entry))
        composeRule.waitForTag(ConversationDetailTestTags.imageBubble("a1"))
        composeRule.onNodeWithTag(ConversationDetailTestTags.imageBubble("a1")).assertIsDisplayed()
    }

    @Test
    fun pdfKeepsTheFileIcon() {
        val entry = attachmentEntry("a2", "report.pdf", "application/pdf")
        showDetail(composeRule, rows = ChatRows.build(listOf(entry)), entries = listOf(entry))
        composeRule.onNodeWithTag(ConversationDetailTestTags.attachmentFallback("report.pdf"), useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun failedDownloadFallsBackToAPlaceholder() {
        val entry = attachmentEntry("a3", "missing.png", "image/png", relativePath = "uploads/missing.png")
        showDetail(composeRule, rows = ChatRows.build(listOf(entry)), entries = listOf(entry)) { null }
        composeRule.waitForTag(ConversationDetailTestTags.imageBubblePlaceholder("a3"))
        composeRule.onNodeWithTag(ConversationDetailTestTags.imageBubblePlaceholder("a3"), useUnmergedTree = true).assertIsDisplayed()
    }
}
