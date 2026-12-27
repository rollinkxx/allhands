package com.rollinkxx.allhands.ui.conversation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rollinkxx.allhands.data.api.ApiResult
import com.rollinkxx.allhands.data.api.OpenHandsApi
import com.rollinkxx.allhands.data.api.model.AppConversation
import com.rollinkxx.allhands.data.repository.ConversationRepository
import com.rollinkxx.allhands.ui.requiresReauthentication
import com.rollinkxx.allhands.ui.toUserMessage
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ConversationListUiState(
    val query: String = "",
    val items: List<AppConversation> = emptyList(),
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val isLoadingMore: Boolean = false,
    val nextPageId: String? = null,
    val errorMessage: String? = null,
    val loadMoreErrorMessage: String? = null,
    val sessionExpired: Boolean = false,
    val isActionRunning: Boolean = false,
    val actionMessage: String? = null,
    val actionError: String? = null,
) {
    val hasMore: Boolean get() = nextPageId != null
}

class ConversationListViewModel(
    private val repository: ConversationRepository,
    private val pageSize: Int = OpenHandsApi.DEFAULT_LIMIT,
    private val searchDebounceMillis: Long = 300,
    private val nowMillis: () -> Long = { System.currentTimeMillis() },
    private val recentWindowDays: Long = 30,
    private val recentLimit: Int = 100,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ConversationListUiState())
    val uiState: StateFlow<ConversationListUiState> = _uiState.asStateFlow()

    private var started = false
    private var queryJob: Job? = null
    private var requestGeneration = 0
    private var recentNextPageId: String? = null
    private var historyNextPageId: String? = null
    private var recentAfterFilter: String? = null

    fun start() {
        if (started) return
        started = true
        refresh(isPullToRefresh = false)
    }

    fun onQueryChange(query: String) {
        _uiState.update { it.copy(query = query) }
        queryJob?.cancel()
        queryJob = viewModelScope.launch {
            if (searchDebounceMillis > 0) delay(searchDebounceMillis)
            refresh(isPullToRefresh = false)
        }
    }

    fun refresh(isPullToRefresh: Boolean = false) {
        val generation = ++requestGeneration
        viewModelScope.launch {
            _uiState.update { current ->
                if (isPullToRefresh) {
                    current.copy(isRefreshing = true, errorMessage = null)
                } else {
                    current.copy(isLoading = true, errorMessage = null, loadMoreErrorMessage = null)
                }
            }
            val query = _uiState.value.query
            val updatedAfter = recentAfterFilter()
            val recent = repository.searchConversations(
                titleQuery = query,
                pageId = null,
                limit = recentLimit,
                updatedAfter = updatedAfter,
            )
            if (generation != requestGeneration) return@launch
            if (recent is ApiResult.Failure) {
                publishFailure(recent)
                return@launch
            }
            val history = repository.searchConversations(
                titleQuery = query,
                pageId = null,
                limit = pageSize,
                updatedAfter = null,
            )
            if (generation != requestGeneration) return@launch
            when (history) {
                is ApiResult.Success -> {
                    recentAfterFilter = updatedAfter
                    recentNextPageId = (recent as ApiResult.Success).value.nextPageId
                    historyNextPageId = history.value.nextPageId
                    val merged = sortByRecentActivity(
                        (recent.value.items + history.value.items),
                    )
                    _uiState.update {
                        it.copy(
                            items = merged,
                            nextPageId = recentNextPageId ?: historyNextPageId,
                            isLoading = false,
                            isRefreshing = false,
                            errorMessage = null,
                        )
                    }
                }

                is ApiResult.Failure -> publishFailure(history)
            }
        }
    }

    private fun publishFailure(failure: ApiResult.Failure) {
        _uiState.update {
            it.copy(
                isLoading = false,
                isRefreshing = false,
                errorMessage = failure.error.toUserMessage(),
                sessionExpired = it.sessionExpired || failure.error.requiresReauthentication(),
            )
        }
    }

    fun retry() = refresh(isPullToRefresh = false)

    fun deleteConversation(conversationId: String) {
        if (_uiState.value.isActionRunning) return
        viewModelScope.launch {
            _uiState.update { it.copy(isActionRunning = true, actionError = null, actionMessage = null) }
            when (val result = repository.deleteConversation(conversationId)) {
                is ApiResult.Success -> _uiState.update { current ->
                    current.copy(
                        items = current.items.filterNot { it.id == conversationId },
                        isActionRunning = false,
                        actionMessage = "Conversation deleted.",
                    )
                }

                is ApiResult.Failure -> {
                    if (result.error == com.rollinkxx.allhands.data.api.ApiError.NotFound) {
                        _uiState.update { current ->
                            current.copy(
                                items = current.items.filterNot { it.id == conversationId },
                                isActionRunning = false,
                                actionMessage = "Conversation no longer exists.",
                            )
                        }
                    } else {
                        _uiState.update {
                            it.copy(
                                isActionRunning = false,
                                actionError = result.error.toUserMessage(),
                                sessionExpired = it.sessionExpired || result.error.requiresReauthentication(),
                            )
                        }
                    }
                }
            }
        }
    }

    fun renameConversation(conversationId: String, title: String) {
        val trimmed = title.trim()
        if (trimmed.isEmpty() || trimmed.length > MAX_TITLE_LENGTH || _uiState.value.isActionRunning) return
        viewModelScope.launch {
            _uiState.update { it.copy(isActionRunning = true, actionError = null, actionMessage = null) }
            when (val result = repository.renameConversation(conversationId, trimmed)) {
                is ApiResult.Success -> _uiState.update { current ->
                    current.copy(
                        items = current.items.map {
                            if (it.id == conversationId) it.copy(title = trimmed) else it
                        },
                        isActionRunning = false,
                        actionMessage = "Conversation renamed.",
                    )
                }

                is ApiResult.Failure -> {
                    if (result.error == com.rollinkxx.allhands.data.api.ApiError.NotFound) {
                        _uiState.update { current ->
                            current.copy(
                                items = current.items.filterNot { it.id == conversationId },
                                isActionRunning = false,
                                actionMessage = "Conversation no longer exists.",
                            )
                        }
                    } else {
                        _uiState.update {
                            it.copy(
                                isActionRunning = false,
                                actionError = result.error.toUserMessage(),
                                sessionExpired = it.sessionExpired || result.error.requiresReauthentication(),
                            )
                        }
                    }
                }
            }
        }
    }

    fun clearActionMessage() {
        _uiState.update { it.copy(actionMessage = null, actionError = null) }
    }

    fun loadMore() {
        val state = _uiState.value
        if (state.isLoading || state.isRefreshing || state.isLoadingMore) return
        val recentCursor = recentNextPageId
        val historyCursor = historyNextPageId
        val pageId = recentCursor ?: historyCursor ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMore = true, loadMoreErrorMessage = null) }
            val result = repository.searchConversations(
                titleQuery = _uiState.value.query,
                pageId = pageId,
                limit = if (recentCursor != null) recentLimit else pageSize,
                updatedAfter = if (recentCursor != null) recentAfterFilter else null,
            )
            when (result) {
                is ApiResult.Success -> _uiState.update { current ->
                    if (recentCursor != null) {
                        recentNextPageId = result.value.nextPageId
                    } else {
                        historyNextPageId = result.value.nextPageId
                    }
                    current.copy(
                        items = sortByRecentActivity(current.items + result.value.items),
                        nextPageId = recentNextPageId ?: historyNextPageId,
                        isLoadingMore = false,
                        loadMoreErrorMessage = null,
                    )
                }

                is ApiResult.Failure -> _uiState.update {
                    it.copy(
                        isLoadingMore = false,
                        loadMoreErrorMessage = result.error.toUserMessage(),
                        sessionExpired = it.sessionExpired || result.error.requiresReauthentication(),
                    )
                }
            }
        }
    }

    companion object {
        const val MAX_TITLE_LENGTH = 120
    }

    private fun recentAfterFilter(): String =
        Instant.ofEpochMilli(nowMillis()).minus(Duration.ofDays(recentWindowDays)).toString()

    private fun sortByRecentActivity(items: List<AppConversation>): List<AppConversation> =
        items.distinctBy { it.id }.sortedWith(
            compareByDescending<AppConversation> {
                parseEventInstant(it.updatedAt)?.toEpochMilli() ?: Long.MIN_VALUE
            }.thenByDescending {
                parseEventInstant(it.createdAt)?.toEpochMilli() ?: Long.MIN_VALUE
            }.thenBy { it.id },
        )
}
