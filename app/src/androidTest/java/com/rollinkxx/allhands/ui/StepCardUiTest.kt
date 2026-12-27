package com.rollinkxx.allhands.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.rollinkxx.allhands.ui.conversation.ChatEntry
import com.rollinkxx.allhands.ui.conversation.ChatEntryKind
import com.rollinkxx.allhands.ui.conversation.ChatRow
import com.rollinkxx.allhands.ui.conversation.ChatSender
import com.rollinkxx.allhands.ui.conversation.ConversationDetailTestTags
import com.rollinkxx.allhands.ui.conversation.ReasoningInfo
import com.rollinkxx.allhands.ui.conversation.StepInfo
import com.rollinkxx.allhands.ui.conversation.StepStatus
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StepCardUiTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val entry = ChatEntry(
        id = "step-1",
        kind = ChatEntryKind.STEP,
        label = "terminal",
        body = null,
        timestamp = "2026-12-26T10:00:00Z",
        sender = ChatSender.AGENT,
        step = StepInfo(
            actionId = "call-1",
            title = "terminal",
            reasoning = ReasoningInfo(text = "thinking", empty = false),
            actionBody = "ls -la",
            observationBody = "README.md",
            status = StepStatus.DONE,
            actionTimestamp = "2026-12-26T10:00:00Z",
        ),
    )

    @Test
    fun stepCardShowsTitleReasoningArgumentsAndResult() {
        showDetail(composeRule, rows = listOf(ChatRow.Step(entry.id, entry, expanded = true)), entries = listOf(entry))
        composeRule.onNodeWithTag(ConversationDetailTestTags.entry(entry.id)).assertIsDisplayed()
        composeRule.onNodeWithTag(ConversationDetailTestTags.stepReasoning(entry.id)).assertIsDisplayed()
        composeRule.onNodeWithTag(ConversationDetailTestTags.stepAction(entry.id)).assertTextContains("ls -la")
        composeRule.onNodeWithTag(ConversationDetailTestTags.stepObservation(entry.id)).assertTextContains("README.md")
    }

    @Test
    fun stepCardToggleKeepsStableIdentity() {
        showDetail(composeRule, rows = listOf(ChatRow.Step(entry.id, entry, expanded = false)), entries = listOf(entry))
        composeRule.onNodeWithTag(ConversationDetailTestTags.stepToggle(entry.id)).performClick()
        composeRule.onNodeWithTag(ConversationDetailTestTags.entry(entry.id)).assertIsDisplayed()
    }
}
