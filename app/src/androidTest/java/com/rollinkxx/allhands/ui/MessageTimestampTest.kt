package com.rollinkxx.allhands.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.rollinkxx.allhands.ui.conversation.ChatEntry
import com.rollinkxx.allhands.ui.conversation.ChatEntryKind
import com.rollinkxx.allhands.ui.conversation.ChatRows
import com.rollinkxx.allhands.ui.conversation.ChatSender
import com.rollinkxx.allhands.ui.conversation.ConversationDetailTestTags
import com.rollinkxx.allhands.ui.format.RelativeTime
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MessageTimestampTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun message(id: String, text: String) = ChatEntry(
        id = id,
        kind = ChatEntryKind.USER,
        label = "You",
        body = text,
        timestamp = "2026-12-26T10:05:00Z",
        sender = ChatSender.USER,
    )

    @Test
    fun everyBubbleShowsOneLocalClock() {
        val entries = listOf(message("m1", "one"), message("m2", "two"))
        showDetail(composeRule, rows = ChatRows.build(entries), entries = entries)
        composeRule.onNodeWithTag(ConversationDetailTestTags.messageTime("m1"), useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag(ConversationDetailTestTags.messageTime("m2"), useUnmergedTree = true).assertIsDisplayed()
        assertEquals(1, composeRule.onAllNodesWithTag(ConversationDetailTestTags.messageTime("m1"), useUnmergedTree = true).fetchSemanticsNodes().size)
    }

    @Test
    fun clockUsesTwentyFourHourFormatInTwoLocales() {
        val instant = Instant.parse("2026-12-26T14:05:00Z")
        assertEquals("14:05", RelativeTime.clockLabel(instant, ZoneId.of("UTC"), Locale.US))
        assertEquals("14:05", RelativeTime.clockLabel(instant, ZoneId.of("UTC"), Locale.GERMANY))
    }

    @Test
    fun pollingTheSameEventDoesNotDuplicateTheClock() {
        val entries = listOf(message("m1", "one"))
        showDetail(composeRule, rows = ChatRows.build(entries), entries = entries)
        val expected = RelativeTime.clockLabel(Instant.parse("2026-12-26T10:05:00Z"))
        composeRule.onNodeWithTag(ConversationDetailTestTags.messageTime("m1"), useUnmergedTree = true).assertTextEquals(expected)
        assertEquals(1, composeRule.onAllNodesWithTag(ConversationDetailTestTags.messageTime("m1"), useUnmergedTree = true).fetchSemanticsNodes().size)
    }
}
