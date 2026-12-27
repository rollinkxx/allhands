package com.rollinkxx.allhands.ui.conversation

import com.rollinkxx.allhands.data.api.model.ConversationEvent
import com.rollinkxx.allhands.data.api.model.MessageContentPart
import com.rollinkxx.allhands.data.api.model.ThinkingBlock

object ReasoningExtractor {
    fun extract(event: ConversationEvent): ReasoningInfo {
        val text = sequenceOf(
            event.reasoningContent,
            event.thought.joinedText(),
            event.thinkingBlocks.safeThinking(),
            event.responsesReasoningItem?.let { item ->
                (item.summary + item.content).joinedText()
            },
        ).firstOrNull { !it.isNullOrBlank() }
        return ReasoningInfo(text = text, empty = text.isNullOrBlank())
    }

    private fun List<ThinkingBlock>.safeThinking(): String? =
        mapNotNull { block ->
            if (block.isRedacted()) null else block.thinking?.takeIf { it.isNotBlank() }
        }.joinToString("\n").ifBlank { null }

    private fun ThinkingBlock.isRedacted(): Boolean {
        val type = type.orEmpty().lowercase()
        return redacted == true ||
            encrypted == true ||
            data != null ||
            signature != null ||
            encryptedContent != null ||
            "redacted" in type ||
            "encrypted" in type
    }

    private fun List<MessageContentPart>.joinedText(): String? =
        mapNotNull { part -> part.text?.takeIf { it.isNotBlank() } }
            .joinToString("\n")
            .ifBlank { null }
}
