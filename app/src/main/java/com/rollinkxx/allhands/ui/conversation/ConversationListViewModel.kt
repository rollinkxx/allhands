package com.rollinkxx.allhands.ui.conversation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rollinkxx.allhands.data.api.ApiResult
import com.rollinkxx.allhands.data.api.OpenHandsApi
import com.rollinkxx.allhands.data.api.model.AppConversation
import com.rollinkxx.allhands.data.repository.ConversationRepository
import com.rollinkxx.allhands.ui.requiresReauthentication
import com.rollinkxx.allhands.ui.toUserMessage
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
) {
    val hasMore: Boolean get() = nextPageId != null
}

class ConversationListViewModel(
    private val repository: ConversationRepository,
    private val pageSize: Int = OpenHandsApi.DEFAULT_LIMIT,
    private val searchDebounceMillis: Long = 300,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ConversationListUiState())
    val uiState: StateFlow<ConversationListUiState> = _uiState.asStateFlow()

    private var started = false
    private var queryJob: Job? = null
    private var requestGeneration = 0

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
                val next = if (isPullToRefresh) {
                    current.copy(isRefreshing = true, errorMessage = null)
                } else {
                    current.copy(isLoading = true, errorMessage = null, loadMoreErrorMessage = null)
                }
                next
            }
            val query = _uiState.value.query
            val result = repository.searchConversations(titleQuery = query, pageId = null, limit = pageSize)
            if (generation != requestGeneration) return@launch
            when (result) {
                is ApiResult.Success -> _uiState.update {
                    it.copy(
                        items = result.value.items.distinctBy { item -> item.id },
                        nextPageId = result.value.nextPageId,
                        isLoading = false,
                        isRefreshing = false,
                        errorMessage = null,
                    )
                }

                is ApiResult.Failure -> _uiState.update {
                    it.copy(
                        isLoading = false,
                        isRefreshing = false,
                        errorMessage = result.error.toUserMessage(),
                        sessionExpired = it.sessionExpired || result.error.requiresReauthentication(),
                    )
                }
            }
        }
    }

    fun retry() = refresh(isPullToRefresh = false)

    fun loadMore() {
        val state = _uiState.value
        val nextPageId = state.nextPageId ?: return
        if (state.isLoading || state.isRefreshing || state.isLoadingMore) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMore = true, loadMoreErrorMessage = null) }
            val result = repository.searchConversations(
                titleQuery = _uiState.value.query,
                pageId = nextPageId,
                limit = pageSize,
            )
            when (result) {
                is ApiResult.Success -> _uiState.update { current ->
                    val merged = (current.items + result.value.items).distinctBy { item -> item.id }
                    current.copy(
                        items = merged,
                        nextPageId = result.value.nextPageId,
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
}
