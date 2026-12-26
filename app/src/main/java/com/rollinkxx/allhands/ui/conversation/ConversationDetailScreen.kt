package com.rollinkxx.allhands.ui.conversation

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.rollinkxx.allhands.R
import com.rollinkxx.allhands.data.repository.ConversationFilesRepository
import com.rollinkxx.allhands.data.repository.ConversationRepository
import com.rollinkxx.allhands.data.upload.SafUploadResult
import com.rollinkxx.allhands.data.upload.SafUploadSource
import com.rollinkxx.allhands.ui.theme.AllHandsTheme
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch

object ConversationDetailTestTags {
    const val Screen = "conversation_detail_screen"
    const val Input = "conversation_detail_input"
    const val Send = "conversation_detail_send"
    const val Attach = "conversation_detail_attach"
    const val Retry = "conversation_detail_retry"
    const val Back = "conversation_detail_back"
    const val Loading = "conversation_detail_loading"
    const val Error = "conversation_detail_error"
    const val Empty = "conversation_detail_empty"
    const val SendError = "conversation_detail_send_error"
    const val UploadStatus = "conversation_detail_upload_status"
    const val UploadError = "conversation_detail_upload_error"
    const val Uploading = "conversation_detail_uploading"
    const val EventList = "conversation_detail_events"

    fun entry(id: String): String = "conversation_detail_entry_$id"
}

@Composable
fun ConversationDetailRoute(
    conversationId: String,
    repository: ConversationRepository,
    filesRepository: ConversationFilesRepository,
    onBack: () -> Unit,
    onSessionExpired: () -> Unit,
    modifier: Modifier = Modifier,
    pollIntervalMillis: Long = ConversationDetailViewModel.DEFAULT_POLL_INTERVAL_MILLIS,
    viewModel: ConversationDetailViewModel = viewModel(
        key = "detail-$conversationId",
        factory = viewModelFactory {
            initializer {
                ConversationDetailViewModel(
                    conversationId = conversationId,
                    repository = repository,
                    filesRepository = filesRepository,
                    pollIntervalMillis = pollIntervalMillis,
                )
            }
        },
    ),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                when (val read = SafUploadSource.read(context, uri)) {
                    is SafUploadResult.Success -> viewModel.uploadFile(read.source)
                    is SafUploadResult.Rejected -> viewModel.reportUploadProblem(read.rejection)
                }
            }
        }
    }

    // Poll only while the screen is started; this stops when the app goes to the background.
    LaunchedEffect(lifecycleOwner, viewModel) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            viewModel.startPolling()
            try {
                awaitCancellation()
            } finally {
                viewModel.stopPolling()
            }
        }
    }
    LaunchedEffect(state.sessionExpired) {
        if (state.sessionExpired) onSessionExpired()
    }

    ConversationDetailScreen(
        state = state,
        onSend = viewModel::sendMessage,
        onRetry = viewModel::retry,
        onBack = onBack,
        onAttachFile = { filePicker.launch(arrayOf("*/*")) },
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConversationDetailScreen(
    state: ConversationDetailUiState,
    onSend: (String) -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    onAttachFile: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var draft by rememberSaveable { mutableStateOf("") }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .testTag(ConversationDetailTestTags.Screen),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.conversation_detail_title)) },
                navigationIcon = {
                    TextButton(
                        onClick = onBack,
                        modifier = Modifier.testTag(ConversationDetailTestTags.Back),
                    ) {
                        Text(stringResource(R.string.conversation_back))
                    }
                },
            )
        },
        bottomBar = {
            Column(modifier = Modifier.padding(12.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    TextButton(
                        onClick = onAttachFile,
                        enabled = !state.isUploading,
                        modifier = Modifier.testTag(ConversationDetailTestTags.Attach),
                    ) {
                        Text(stringResource(R.string.conversation_attach))
                    }
                    if (state.isUploading) {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .width(16.dp)
                                .height(16.dp)
                                .testTag(ConversationDetailTestTags.Uploading),
                            strokeWidth = 2.dp,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.conversation_uploading),
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
                state.uploadMessage?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.testTag(ConversationDetailTestTags.UploadStatus),
                    )
                }
                state.uploadErrorMessage?.let {
                    Text(
                        text = it,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.testTag(ConversationDetailTestTags.UploadError),
                    )
                }
                state.sendErrorMessage?.let {
                    Text(
                        text = it,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.testTag(ConversationDetailTestTags.SendError),
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        modifier = Modifier
                            .weight(1f)
                            .testTag(ConversationDetailTestTags.Input),
                        label = { Text(stringResource(R.string.conversation_send_hint)) },
                        maxLines = 4,
                    )
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            val text = draft
                            if (text.isNotBlank()) {
                                onSend(text)
                                draft = ""
                            }
                        },
                        enabled = draft.isNotBlank() && !state.isSending,
                        modifier = Modifier.testTag(ConversationDetailTestTags.Send),
                    ) {
                        Text(
                            if (state.isSending) {
                                stringResource(R.string.conversation_sending)
                            } else {
                                stringResource(R.string.conversation_send)
                            },
                        )
                    }
                }
            }
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
        ) {
            when {
                state.isLoading && state.entries.isEmpty() -> CenteredColumn {
                    CircularProgressIndicator(
                        modifier = Modifier.testTag(ConversationDetailTestTags.Loading),
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(stringResource(R.string.conversation_loading))
                }

                state.errorMessage != null && state.entries.isEmpty() -> CenteredColumn {
                    Text(
                        text = state.errorMessage,
                        modifier = Modifier.testTag(ConversationDetailTestTags.Error),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Spacer(Modifier.height(12.dp))
                    TextButton(
                        onClick = onRetry,
                        modifier = Modifier.testTag(ConversationDetailTestTags.Retry),
                    ) {
                        Text(stringResource(R.string.conversation_retry))
                    }
                }

                state.entries.isEmpty() -> CenteredColumn {
                    Text(
                        text = stringResource(R.string.conversation_empty),
                        modifier = Modifier.testTag(ConversationDetailTestTags.Empty),
                    )
                }

                else -> LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag(ConversationDetailTestTags.EventList),
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(state.entries, key = { it.id }) { entry ->
                        ChatEntryRow(entry)
                    }
                }
            }
        }
    }
}

@Composable
private fun CenteredColumn(content: @Composable () -> Unit) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) { content() }
    }
}

@Composable
private fun ChatEntryRow(entry: ChatEntry) {
    val background = when (entry.kind) {
        ChatEntryKind.USER -> MaterialTheme.colorScheme.secondaryContainer
        ChatEntryKind.ASSISTANT -> MaterialTheme.colorScheme.surfaceVariant
        ChatEntryKind.ACTION -> MaterialTheme.colorScheme.tertiaryContainer
        ChatEntryKind.OBSERVATION -> MaterialTheme.colorScheme.surfaceVariant
        ChatEntryKind.UNKNOWN -> MaterialTheme.colorScheme.outlineVariant
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(background, RoundedCornerShape(12.dp))
            .testTag(ConversationDetailTestTags.entry(entry.id))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = entry.label,
            style = MaterialTheme.typography.labelMedium,
        )
        entry.body?.let {
            Text(
                text = it,
                style = if (entry.kind == ChatEntryKind.ACTION || entry.kind == ChatEntryKind.OBSERVATION) {
                    MaterialTheme.typography.bodySmall
                } else {
                    MaterialTheme.typography.bodyMedium
                },
                fontFamily = if (entry.kind == ChatEntryKind.ACTION) {
                    FontFamily.Monospace
                } else {
                    null
                },
            )
        }
        entry.timestamp?.let {
            Text(text = it, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun ConversationDetailPreview() {
    AllHandsTheme {
        ConversationDetailScreen(
            state = ConversationDetailUiState(
                conversationId = "conv_01",
                isLoading = false,
                entries = listOf(
                    ChatEntry("1", ChatEntryKind.USER, "You", "Build the list screen", "2026-12-26T10:00:00Z"),
                    ChatEntry("2", ChatEntryKind.ASSISTANT, "Assistant", "On it.", "2026-12-26T10:00:10Z"),
                    ChatEntry("3", ChatEntryKind.ACTION, "terminal", "ls -la", "2026-12-26T10:00:20Z"),
                    ChatEntry("4", ChatEntryKind.OBSERVATION, "terminal", "README.md", "2026-12-26T10:00:21Z"),
                    ChatEntry("5", ChatEntryKind.UNKNOWN, "ConversationStateUpdateEvent", null, "2026-12-26T10:00:22Z"),
                ),
            ),
            onSend = {},
            onRetry = {},
            onBack = {},
            onAttachFile = {},
        )
    }
}
