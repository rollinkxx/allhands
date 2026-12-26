package com.rollinkxx.allhands.ui.conversation

import androidx.compose.foundation.clickable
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.rollinkxx.allhands.R
import com.rollinkxx.allhands.data.api.model.AppConversation
import com.rollinkxx.allhands.data.repository.ConversationRepository
import com.rollinkxx.allhands.data.secure.AuthIdentity
import com.rollinkxx.allhands.ui.theme.AllHandsTheme

object ConversationListTestTags {
    const val Screen = "conversation_list_screen"
    const val Search = "conversation_list_search"
    const val Retry = "conversation_list_retry"
    const val SignOut = "conversation_list_sign_out"
    const val NewConversation = "conversation_list_new"
    const val Empty = "conversation_list_empty"
    const val Error = "conversation_list_error"
    const val Loading = "conversation_list_loading"

    fun row(id: String): String = "conversation_list_row_$id"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConversationListRoute(
    repository: ConversationRepository,
    identity: AuthIdentity?,
    onOpenConversation: (String) -> Unit,
    onNewConversation: () -> Unit,
    onSignOut: () -> Unit,
    onSessionExpired: () -> Unit,
    modifier: Modifier = Modifier,
    searchDebounceMillis: Long = 300L,
    refreshKey: Int = 0,
    viewModel: ConversationListViewModel = viewModel(
        factory = viewModelFactory {
            initializer { ConversationListViewModel(repository, searchDebounceMillis = searchDebounceMillis) }
        },
    ),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { viewModel.start() }
    LaunchedEffect(refreshKey) {
        if (refreshKey > 0) viewModel.refresh(isPullToRefresh = true)
    }
    LaunchedEffect(state.sessionExpired) {
        if (state.sessionExpired) onSessionExpired()
    }

    ConversationListScreen(
        state = state,
        identity = identity,
        onQueryChange = viewModel::onQueryChange,
        onRefresh = { viewModel.refresh(isPullToRefresh = true) },
        onRetry = viewModel::retry,
        onLoadMore = viewModel::loadMore,
        onOpenConversation = onOpenConversation,
        onNewConversation = onNewConversation,
        onSignOut = onSignOut,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConversationListScreen(
    state: ConversationListUiState,
    identity: AuthIdentity?,
    onQueryChange: (String) -> Unit,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    onOpenConversation: (String) -> Unit,
    onNewConversation: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .testTag(ConversationListTestTags.Screen),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(stringResource(R.string.conversations_title))
                        identity?.displayLabel?.let {
                            Text(it, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                },
                actions = {
                    TextButton(
                        onClick = onNewConversation,
                        modifier = Modifier.testTag(ConversationListTestTags.NewConversation),
                    ) {
                        Text(stringResource(R.string.conversations_new))
                    }
                    TextButton(
                        onClick = onSignOut,
                        modifier = Modifier.testTag(ConversationListTestTags.SignOut),
                    ) {
                        Text(stringResource(R.string.conversations_sign_out))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
        ) {
            OutlinedTextField(
                value = state.query,
                onValueChange = onQueryChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .testTag(ConversationListTestTags.Search),
                label = { Text(stringResource(R.string.conversations_search_hint)) },
                singleLine = true,
            )

            PullToRefreshBox(
                isRefreshing = state.isRefreshing,
                onRefresh = onRefresh,
                modifier = Modifier.fillMaxSize(),
            ) {
                when {
                    state.isLoading && state.items.isEmpty() -> CenteredContent {
                        CircularProgressIndicator(
                            modifier = Modifier.testTag(ConversationListTestTags.Loading),
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(stringResource(R.string.conversations_loading))
                    }

                    state.errorMessage != null && state.items.isEmpty() -> CenteredContent {
                        Text(
                            text = state.errorMessage,
                            modifier = Modifier.testTag(ConversationListTestTags.Error),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        Spacer(Modifier.height(12.dp))
                        TextButton(
                            onClick = onRetry,
                            modifier = Modifier.testTag(ConversationListTestTags.Retry),
                        ) {
                            Text(stringResource(R.string.conversations_retry))
                        }
                    }

                    state.items.isEmpty() -> CenteredContent {
                        Text(
                            text = if (state.query.isBlank()) {
                                stringResource(R.string.conversations_empty)
                            } else {
                                stringResource(R.string.conversations_empty_search)
                            },
                            modifier = Modifier.testTag(ConversationListTestTags.Empty),
                        )
                    }

                    else -> ConversationList(
                        state = state,
                        onOpenConversation = onOpenConversation,
                        onLoadMore = onLoadMore,
                        onRetryLoadMore = onLoadMore,
                    )
                }
            }
        }
    }
}

@Composable
private fun CenteredContent(content: @Composable () -> Unit) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) { content() }
    }
}

@Composable
private fun ConversationList(
    state: ConversationListUiState,
    onOpenConversation: (String) -> Unit,
    onLoadMore: () -> Unit,
    onRetryLoadMore: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 8.dp),
    ) {
        items(state.items, key = { it.id }) { conversation ->
            ConversationRow(
                conversation = conversation,
                onClick = { onOpenConversation(conversation.id) },
            )
            HorizontalDivider()
        }
        if (state.hasMore || state.isLoadingMore || state.loadMoreErrorMessage != null) {
            item(key = "load_more") {
                LoadMoreFooter(
                    state = state,
                    onLoadMore = onLoadMore,
                    onRetryLoadMore = onRetryLoadMore,
                )
            }
        }
    }
}

@Composable
private fun ConversationRow(conversation: AppConversation, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag(ConversationListTestTags.row(conversation.id))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = conversation.title?.takeIf { it.isNotBlank() } ?: conversation.id,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        val repository = conversation.selectedRepository
        val branch = conversation.selectedBranch
        Text(
            text = when {
                repository != null && branch != null -> "$repository @ $branch"
                repository != null -> repository
                branch != null -> branch
                else -> stringResource(R.string.conversations_no_repository)
            },
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = stringResource(
                R.string.conversations_status,
                conversation.sandboxStatus ?: "—",
                conversation.executionStatus ?: "—",
            ),
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
        )
        conversation.updatedAt?.let { updated ->
            Text(
                text = stringResource(R.string.conversations_updated, updated),
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

@Composable
private fun LoadMoreFooter(
    state: ConversationListUiState,
    onLoadMore: () -> Unit,
    onRetryLoadMore: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        when {
            state.isLoadingMore -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.width(20.dp).height(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.conversations_loading_more))
                }
            }

            state.loadMoreErrorMessage != null -> {
                Text(state.loadMoreErrorMessage, style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = onRetryLoadMore) {
                    Text(stringResource(R.string.conversations_retry))
                }
            }

            else -> TextButton(onClick = onLoadMore) {
                Text(stringResource(R.string.conversations_load_more))
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun ConversationListPreview() {
    AllHandsTheme {
        ConversationListScreen(
            state = ConversationListUiState(
                items = listOf(
                    AppConversation(
                        id = "conv_01",
                        title = "Build the Android app",
                        selectedRepository = "rollinkxx/allhands",
                        selectedBranch = "feat/android-greenfield",
                        sandboxStatus = "RUNNING",
                        executionStatus = "idle",
                        updatedAt = "2026-12-26T10:05:00Z",
                    ),
                ),
            ),
            identity = AuthIdentity(email = "dev@example.com"),
            onQueryChange = {},
            onRefresh = {},
            onRetry = {},
            onLoadMore = {},
            onOpenConversation = {},
            onNewConversation = {},
            onSignOut = {},
        )
    }
}
