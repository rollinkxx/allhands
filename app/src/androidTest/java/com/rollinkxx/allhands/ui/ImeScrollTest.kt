package com.rollinkxx.allhands.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.rollinkxx.allhands.ui.conversation.ChatEntry
import com.rollinkxx.allhands.ui.conversation.ChatEntryKind
import com.rollinkxx.allhands.ui.conversation.ChatRows
import com.rollinkxx.allhands.ui.conversation.ChatSender
import com.rollinkxx.allhands.ui.conversation.ConversationDetailTestTags
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ImeScrollTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun focusingInputKeepsTheNewestMessageAtTheBottom() {
        val entries = (1..40).map { index ->
            ChatEntry(
                id = "m$index",
                kind = ChatEntryKind.USER,
                label = "You",
                body = "message $index",
                timestamp = "2026-12-26T10:00:00Z",
                sender = ChatSender.USER,
            )
        }
        showDetail(composeRule, rows = ChatRows.build(entries), entries = entries)
        composeRule.onNodeWithTag(ConversationDetailTestTags.Input).performClick()
        composeRule.waitForTag(ConversationDetailTestTags.BottomSentinel)
        composeRule.onNodeWithTag(ConversationDetailTestTags.BottomSentinel).assertIsDisplayed()
    }
}
