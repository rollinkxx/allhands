package com.rollinkxx.allhands.ui.conversation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rollinkxx.allhands.data.api.ApiResult
import com.rollinkxx.allhands.data.api.OpenHandsApi
import com.rollinkxx.allhands.data.api.model.ConversationEvent
import com.rollinkxx.allhands.data.repository.ConversationRepository
import com.rollinkxx.allhands.ui.requiresReauthentication
import com.rollinkxx.allhands.ui.toUserMessage
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class ConversationDetailUiState(
    val conversationId: String,
    val entries: List<ChatEntry> = emptyList(),
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val isSending: Boolean = false,
    val sendErrorMessage: String? = null,
    val sessionExpired: Boolean = false,
)

class ConversationDetailViewModel(
    conversationId: String,
    private val repository: ConversationRepository,
    private val pollIntervalMillis: Long = DEFAULT_POLL_INTERVAL_MILLIS,
    private val eventsPerPage: Int = OpenHandsApi.DEFAULT_LIMIT,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ConversationDetailUiState(conversationId = conversationId))
    val uiState: StateFlow<ConversationDetailUiState> = _uiState.asStateFlow()

    private var events: List<ConversationEvent> = emptyList()
    private var pollJob: Job? = null

    val conversationId: String = conversationId

    /** Polls while the screen is visible. Safe to call repeatedly; duplicate calls are ignored. */
    fun startPolling() {
        if (pollJob?.isActive == true) return
        pollJob = viewModelScope.launch {
            var first = true
            while (isActive) {
                refreshEvents(showLoading = first)
                first = false
                delay(pollIntervalMillis)
            }
        }
    }

    /** Cancels the polling loop, for example when the app moves to the background. */
    fun stopPolling() {
        pollJob?.cancel()
        pollJob = null
    }

    fun retry() {
        viewModelScope.launch { refreshEvents(showLoading = true) }
    }

    fun sendMessage(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || _uiState.value.isSending) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSending = true, sendErrorMessage = null) }
            when (val result = repository.sendMessage(conversationId, trimmed)) {
                is ApiResult.Success -> {
                    _uiState.update { it.copy(isSending = false, sendErrorMessage = null) }
                    refreshEvents(showLoading = false)
                }

                is ApiResult.Failure -> _uiState.update {
                    it.copy(
                        isSending = false,
                        sendErrorMessage = result.error.toUserMessage(),
                        sessionExpired = it.sessionExpired || result.error.requiresReauthentication(),
                    )
                }
            }
        }
    }

    private suspend fun refreshEvents(showLoading: Boolean) {
        if (showLoading) _uiState.update { it.copy(isLoading = true, errorMessage = null) }
        when (val result = repository.loadEvents(conversationId, limit = eventsPerPage)) {
            is ApiResult.Success -> {
                events = mergeConversationEvents(events, result.value.items)
                _uiState.update {
                    it.copy(
                        entries = events.toChatEntries(),
                        isLoading = false,
                        errorMessage = null,
                    )
                }
            }

            is ApiResult.Failure -> _uiState.update { current ->
                current.copy(
                    isLoading = false,
                    errorMessage = if (current.entries.isEmpty()) {
                        result.error.toUserMessage()
                    } else {
                        current.errorMessage
                    },
                    sessionExpired = current.sessionExpired || result.error.requiresReauthentication(),
                )
            }
        }
    }

    companion object {
        const val DEFAULT_POLL_INTERVAL_MILLIS = 2_000L
    }
}
