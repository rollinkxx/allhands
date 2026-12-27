package com.rollinkxx.allhands.ui.conversation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.rollinkxx.allhands.R
import com.rollinkxx.allhands.data.repository.ConversationCreationRepository
import com.rollinkxx.allhands.ui.AppBackHandler
import com.rollinkxx.allhands.ui.theme.AllHandsTheme

object NewConversationTestTags {
    const val Screen = "new_conversation_screen"
    const val Instruction = "new_conversation_instruction"
    const val Repository = "new_conversation_repository"
    const val Branch = "new_conversation_branch"
    const val Title = "new_conversation_title"
    const val Submit = "new_conversation_submit"
    const val Progress = "new_conversation_progress"
    const val Status = "new_conversation_status"
    const val Error = "new_conversation_error"
    const val InstructionCounter = "new_conversation_instruction_counter"
    const val InstructionLimit = "new_conversation_instruction_limit"
    const val Back = "new_conversation_back"
}

@Composable
fun NewConversationRoute(
    repository: ConversationCreationRepository,
    onBack: () -> Unit,
    onConversationCreated: (String) -> Unit,
    onSessionExpired: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: NewConversationViewModel = viewModel(
        factory = viewModelFactory { initializer { NewConversationViewModel(repository) } },
    ),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    AppBackHandler(
        overlayOpen = false,
        onCloseOverlay = {},
        onNavigateBack = onBack,
    )

    LaunchedEffect(state.sessionExpired) {
        if (state.sessionExpired) onSessionExpired()
    }
    LaunchedEffect(state.phase, state.conversationId) {
        if (state.phase == StartPhase.Ready) {
            state.conversationId?.let(onConversationCreated)
        }
    }

    NewConversationScreen(
        state = state,
        onInstructionChange = viewModel::onInstructionChange,
        onRepositoryChange = viewModel::onRepositoryChange,
        onBranchChange = viewModel::onBranchChange,
        onTitleChange = viewModel::onTitleChange,
        onSubmit = viewModel::submit,
        onBack = onBack,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewConversationScreen(
    state: NewConversationUiState,
    onInstructionChange: (String) -> Unit,
    onRepositoryChange: (String) -> Unit,
    onBranchChange: (String) -> Unit,
    onTitleChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .testTag(NewConversationTestTags.Screen),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.new_conversation_title)) },
                navigationIcon = {
                    TextButton(
                        onClick = onBack,
                        modifier = Modifier.testTag(NewConversationTestTags.Back),
                    ) {
                        Text(stringResource(R.string.conversation_back))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = state.instruction,
                onValueChange = onInstructionChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(NewConversationTestTags.Instruction),
                label = { Text(stringResource(R.string.new_conversation_instruction_label)) },
                placeholder = { Text(stringResource(R.string.new_conversation_instruction_hint)) },
                minLines = 4,
                maxLines = 8,
                enabled = !state.isBusy,
                isError = state.isInstructionTooLong,
            )
            Text(
                text = stringResource(
                    R.string.new_conversation_instruction_counter,
                    state.instructionLength,
                    NewConversationViewModel.MAX_INSTRUCTION_LENGTH,
                ),
                style = MaterialTheme.typography.labelSmall,
                color = if (state.isInstructionTooLong) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.testTag(NewConversationTestTags.InstructionCounter),
            )
            if (state.isInstructionTooLong) {
                Text(
                    text = stringResource(
                        R.string.new_conversation_instruction_too_long,
                        state.instructionLength,
                        NewConversationViewModel.MAX_INSTRUCTION_LENGTH,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.testTag(NewConversationTestTags.InstructionLimit),
                )
            }
            OutlinedTextField(
                value = state.repository,
                onValueChange = onRepositoryChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(NewConversationTestTags.Repository),
                label = { Text(stringResource(R.string.new_conversation_repository_label)) },
                placeholder = { Text(stringResource(R.string.new_conversation_repository_hint)) },
                singleLine = true,
                enabled = !state.isBusy,
            )
            OutlinedTextField(
                value = state.branch,
                onValueChange = onBranchChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(NewConversationTestTags.Branch),
                label = { Text(stringResource(R.string.new_conversation_branch_label)) },
                placeholder = { Text(stringResource(R.string.new_conversation_branch_hint)) },
                singleLine = true,
                enabled = !state.isBusy,
            )
            OutlinedTextField(
                value = state.title,
                onValueChange = onTitleChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(NewConversationTestTags.Title),
                label = { Text(stringResource(R.string.new_conversation_name_label)) },
                placeholder = { Text(stringResource(R.string.new_conversation_name_hint)) },
                singleLine = true,
                enabled = !state.isBusy,
            )

            Button(
                onClick = onSubmit,
                enabled = state.canSubmit,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(NewConversationTestTags.Submit),
            ) {
                Text(
                    if (state.isBusy) {
                        stringResource(R.string.new_conversation_starting)
                    } else {
                        stringResource(R.string.new_conversation_start)
                    },
                )
            }

            if (state.isBusy) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .width(20.dp)
                            .height(20.dp)
                            .testTag(NewConversationTestTags.Progress),
                        strokeWidth = 2.dp,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = state.progressStatus ?: stringResource(R.string.new_conversation_starting),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.testTag(NewConversationTestTags.Status),
                    )
                }
                Text(
                    text = stringResource(R.string.new_conversation_progress_hint),
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            state.errorMessage?.let { message ->
                Text(
                    text = message,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.testTag(NewConversationTestTags.Error),
                )
                Text(
                    text = stringResource(R.string.new_conversation_no_auto_retry),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun NewConversationPreview() {
    AllHandsTheme {
        NewConversationScreen(
            state = NewConversationUiState(
                instruction = "Add a dark theme toggle to the settings screen.",
                repository = "rollinkxx/allhands",
                branch = "feat/android-greenfield",
                phase = StartPhase.Waiting,
                progressStatus = startStatusLabel("PREPARING_REPOSITORY"),
            ),
            onInstructionChange = {},
            onRepositoryChange = {},
            onBranchChange = {},
            onTitleChange = {},
            onSubmit = {},
            onBack = {},
        )
    }
}
