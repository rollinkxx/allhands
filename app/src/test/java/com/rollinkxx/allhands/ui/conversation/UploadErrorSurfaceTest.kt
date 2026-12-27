package com.rollinkxx.allhands.ui.conversation

import com.rollinkxx.allhands.data.api.ApiError
import com.rollinkxx.allhands.data.api.ApiResult
import com.rollinkxx.allhands.data.api.LocalFailure
import com.rollinkxx.allhands.data.upload.UploadSource
import com.rollinkxx.allhands.testing.FakeConversationFilesRepository
import com.rollinkxx.allhands.testing.FakeConversationRepository
import com.rollinkxx.allhands.testing.MainDispatcherRule
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UploadErrorSurfaceTest {
    @get:org.junit.Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `upload failure is shown on the attachment row only`() = runTest(mainDispatcherRule.dispatcher) {
        val files = FakeConversationFilesRepository().apply {
            uploadHandler = { _, _ -> ApiResult.Failure(ApiError.Local(LocalFailure.FileTooLarge)) }
        }
        val model = ConversationDetailViewModel("conv_1", FakeConversationRepository(), files)

        model.uploadFile(UploadSource.fromBytes("big.bin", ByteArray(4)))
        advanceUntilIdle()

        val attachment = model.uiState.value.entries.single { it.kind == ChatEntryKind.ATTACHMENT }
        assertEquals("The file is larger than the 25 MiB upload limit.", attachment.failureMessage)
        assertNull(model.uiState.value.uploadErrorMessage)
    }
}
