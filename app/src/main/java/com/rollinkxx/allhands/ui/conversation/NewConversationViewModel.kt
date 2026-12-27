package com.rollinkxx.allhands.ui.conversation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rollinkxx.allhands.data.api.ApiError
import com.rollinkxx.allhands.data.api.ApiResult
import com.rollinkxx.allhands.data.api.model.AppConversationStartTask
import com.rollinkxx.allhands.data.repository.ConversationCreationRepository
import com.rollinkxx.allhands.data.repository.StartConversationInput
import com.rollinkxx.allhands.ui.requiresReauthentication
import com.rollinkxx.allhands.ui.toUserMessage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class StartPhase { Idle, Submitting, Waiting, Ready, Failed, TimedOut }

data class NewConversationUiState(
    val instruction: String = "",
    val repository: String = "",
    val branch: String = "",
    val title: String = "",
    val phase: StartPhase = StartPhase.Idle,
    val progressStatus: String? = null,
    val errorMessage: String? = null,
    val conversationId: String? = null,
    val sessionExpired: Boolean = false,
) {
    val isBusy: Boolean get() = phase == StartPhase.Submitting || phase == StartPhase.Waiting

    val instructionLength: Int get() = instruction.length

    val isInstructionTooLong: Boolean get() = instructionLength > NewConversationViewModel.MAX_INSTRUCTION_LENGTH

    val canSubmit: Boolean
        get() = instruction.isNotBlank() && !isInstructionTooLong && !isBusy && phase != StartPhase.Ready
}

/** Human-readable progress text for the start-task statuses returned by the API. */
fun startStatusLabel(status: String?): String = when (status) {
    null, "" -> "Starting…"
    "WORKING" -> "Submitting the request…"
    "WAITING_FOR_SANDBOX" -> "Waiting for a sandbox…"
    "PREPARING_REPOSITORY" -> "Preparing the repository…"
    "RUNNING_SETUP_SCRIPT" -> "Running the setup script…"
    "SETTING_UP_GIT_HOOKS" -> "Setting up git hooks…"
    "SETTING_UP_SKILLS" -> "Setting up skills…"
    "STARTING_CONVERSATION" -> "Starting the agent…"
    "READY" -> "Ready"
    else -> "Starting ($status)…"
}

/**
 * Drives the create-conversation flow. `POST /app-conversations` is sent at most once per submit;
 * only the read-only start-task lookup is repeated while the sandbox is being provisioned.
 */
class NewConversationViewModel(
    private val repository: ConversationCreationRepository,
    private val pollIntervalMillis: Long = DEFAULT_POLL_INTERVAL_MILLIS,
    private val startTimeoutMillis: Long = DEFAULT_START_TIMEOUT_MILLIS,
) : ViewModel() {

    private val _uiState = MutableStateFlow(NewConversationUiState())
    val uiState: StateFlow<NewConversationUiState> = _uiState.asStateFlow()

    fun onInstructionChange(value: String) = _uiState.update { it.copy(instruction = value) }

    fun onRepositoryChange(value: String) = _uiState.update { it.copy(repository = value) }

    fun onBranchChange(value: String) = _uiState.update { it.copy(branch = value) }

    fun onTitleChange(value: String) = _uiState.update { it.copy(title = value) }

    fun submit() {
        val snapshot = _uiState.value
        if (snapshot.isInstructionTooLong) {
            // Never cut the instruction: refuse it and keep the text so the user can edit it.
            _uiState.update {
                it.copy(
                    errorMessage = "Instruction is ${snapshot.instructionLength} characters. " +
                        "The limit is $MAX_INSTRUCTION_LENGTH.",
                )
            }
            return
        }
        if (!snapshot.canSubmit) return

        _uiState.update {
            it.copy(
                phase = StartPhase.Submitting,
                progressStatus = null,
                errorMessage = null,
                conversationId = null,
            )
        }
        viewModelScope.launch {
            val input = StartConversationInput(
                instruction = snapshot.instruction,
                repository = snapshot.repository,
                branch = snapshot.branch,
                title = snapshot.title,
            )
            when (val started = repository.startConversation(input)) {
                is ApiResult.Failure -> fail(started.error.toUserMessage(), started.error.requiresReauthentication())
                is ApiResult.Success -> handleStartTask(started.value)
            }
        }
    }

    private suspend fun handleStartTask(initial: AppConversationStartTask) {
        var task = initial
        if (task.isReady) {
            ready(task.appConversationId!!)
            return
        }
        if (task.isFailed) {
            fail(describeServerFailure(task.detail))
            return
        }

        val maxAttempts = (startTimeoutMillis / pollIntervalMillis.coerceAtLeast(1L))
            .coerceAtLeast(1L)
            .toInt()
        var attempts = 0
        while (attempts < maxAttempts && viewModelScope.isActive) {
            _uiState.update {
                it.copy(phase = StartPhase.Waiting, progressStatus = startStatusLabel(task.status), errorMessage = null)
            }
            delay(pollIntervalMillis)
            attempts += 1

            when (val polled = repository.startTask(task.id)) {
                is ApiResult.Failure -> {
                    val error = polled.error
                    if (error.requiresReauthentication()) {
                        fail(error.toUserMessage(), sessionExpired = true)
                        return
                    }
                    if (error is ApiError.Local) {
                        fail(error.toUserMessage())
                        return
                    }
                    // Read-only polling is safe to retry; the POST is never repeated.
                    _uiState.update { it.copy(errorMessage = error.toUserMessage()) }
                }

                is ApiResult.Success -> polled.value?.let { latest ->
                    task = latest
                    if (latest.isReady) {
                        ready(latest.appConversationId!!)
                        return
                    }
                    if (latest.isFailed) {
                        fail(describeServerFailure(latest.detail))
                        return
                    }
                }
            }
        }

        _uiState.update {
            it.copy(
                phase = StartPhase.TimedOut,
                progressStatus = startStatusLabel(task.status),
                errorMessage = TIMEOUT_MESSAGE,
            )
        }
    }

    private fun ready(conversationId: String) {
        _uiState.update {
            it.copy(
                phase = StartPhase.Ready,
                progressStatus = startStatusLabel(AppConversationStartTask.STATUS_READY),
                errorMessage = null,
                conversationId = conversationId,
            )
        }
    }

    private fun fail(message: String, sessionExpired: Boolean = false) {
        _uiState.update {
            it.copy(
                phase = StartPhase.Failed,
                errorMessage = message,
                sessionExpired = sessionExpired || it.sessionExpired,
            )
        }
    }

    /**
     * Server error text is display-only. It is shortened with a visible ellipsis so a long detail
     * cannot flood the screen, and the shortening is never silent.
     */
    private fun describeServerFailure(detail: String?): String {
        val trimmed = detail?.trim()
        if (trimmed.isNullOrEmpty()) return "The conversation could not be started."
        val shown = if (trimmed.length > MAX_DETAIL_LENGTH) {
            trimmed.take(MAX_DETAIL_LENGTH) + "…"
        } else {
            trimmed
        }
        return "The conversation could not be started: $shown"
    }

    companion object {
        const val DEFAULT_POLL_INTERVAL_MILLIS = 2_000L
        const val DEFAULT_START_TIMEOUT_MILLIS = 180_000L

        /** Client-side guard, not a server limit. Over this the submit is refused, never cut. */
        const val MAX_INSTRUCTION_LENGTH = 4_000
        private const val MAX_DETAIL_LENGTH = 300
        private const val TIMEOUT_MESSAGE =
            "The conversation did not become ready in time. It may still start, so check the " +
                "conversation list before starting another one."
    }
}
