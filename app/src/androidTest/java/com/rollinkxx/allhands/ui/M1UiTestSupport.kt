package com.rollinkxx.allhands.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onAllNodesWithTag
import com.rollinkxx.allhands.ui.conversation.ChatEntry
import com.rollinkxx.allhands.ui.conversation.ChatEntryKind
import com.rollinkxx.allhands.ui.conversation.ChatRow
import com.rollinkxx.allhands.ui.conversation.ChatSender
import com.rollinkxx.allhands.ui.conversation.ConversationDetailScreen
import com.rollinkxx.allhands.ui.conversation.ConversationDetailUiState
import com.rollinkxx.allhands.ui.theme.AllHandsTheme
import java.io.File
import java.io.FileOutputStream

fun ComposeContentTestRule.waitForTag(tag: String, timeoutMillis: Long = 5_000) {
    waitUntil(timeoutMillis) {
        onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    }
}

fun imageUri(context: Context, name: String = "image.png", width: Int = 200, height: Int = 100): Uri {
    val file = File(context.cacheDir, name)
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    bitmap.eraseColor(Color.RED)
    FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    return Uri.fromFile(file)
}

fun showDetail(
    rule: ComposeContentTestRule,
    rows: List<ChatRow>,
    entries: List<ChatEntry> = emptyList(),
    onLoadThumbnail: suspend (String) -> ByteArray? = { null },
) {
    rule.setContent {
        AllHandsTheme {
            ConversationDetailScreen(
                state = ConversationDetailUiState(
                    conversationId = "conv_1",
                    isLoading = false,
                    entries = entries,
                    rows = rows,
                ),
                onSend = {},
                onRetry = {},
                onBack = {},
                onAttachFile = {},
                onLoadThumbnail = onLoadThumbnail,
            )
        }
    }
}

fun attachmentEntry(
    id: String,
    fileName: String,
    contentType: String?,
    localUri: String? = null,
    relativePath: String? = null,
    state: com.rollinkxx.allhands.ui.conversation.EntryState =
        com.rollinkxx.allhands.ui.conversation.EntryState.UPLOADED,
): ChatEntry = ChatEntry(
    id = id,
    kind = ChatEntryKind.ATTACHMENT,
    label = "Attachment",
    body = null,
    timestamp = "2026-12-26T10:00:00Z",
    sender = ChatSender.USER,
    state = state,
    attachment = com.rollinkxx.allhands.ui.conversation.AttachmentInfo(
        fileName = fileName,
        sizeBytes = 1024,
        relativePath = relativePath,
        contentType = contentType,
        localUri = localUri,
    ),
)
