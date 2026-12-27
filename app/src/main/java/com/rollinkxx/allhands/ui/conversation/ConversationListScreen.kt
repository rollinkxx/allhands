package com.rollinkxx.allhands.ui.conversation

import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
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
import com.rollinkxx.allhands.ui.components.RepositoryAvatar
import com.rollinkxx.allhands.ui.components.StatusChip
import com.rollinkxx.allhands.ui.components.StatusTones
import com.rollinkxx.allhands.ui.format.RelativeTime
import com.rollinkxx.allhands.ui.theme.AllHandsTheme
import com.rollinkxx.allhands.ui.theme.allHandsColors
import java.time.Instant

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
    fun avatar(id: String): String = "conversation_list_avatar_$id"
    fun time(id: String): String = "conversation_list_time_$id"
    fun sandboxChip(id: String): String = "conversation_list_sandbox_$id"
    fun executionChip(id: String): String = "conversation_list_execution_$id"
    const val ActionSheet = "conversation_list_action_sheet"
    const val ActionOpen = "conversation_list_action_open"
    const val ActionRename = "conversation_list_action_rename"
    const val ActionDelete = "conversation_list_action_delete"
    const val DeleteDialog = "conversation_list_delete_dialog"
    const val DeleteConfirm = "conversation_list_delete_confirm"
    const val RenameDialog = "conversation_list_rename_dialog"
    const val RenameInput = "conversation_list_rename_input"
    const val RenameConfirm = "conversation_list_rename_confirm"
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
        onDeleteConversation = viewModel::deleteConversation,
        onRenameConversation = viewModel::renameConversation,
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
    onDeleteConversation: (String) -> Unit = {},
    onRenameConversation: (String, String) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
    now: Instant = Instant.now(),
) {
    var actionTarget by remember { mutableStateOf<AppConversation?>(null) }
    var deleteTarget by remember { mutableStateOf<AppConversation?>(null) }
    var renameTarget by remember { mutableStateOf<AppConversation?>(null) }
    var renameText by remember { mutableStateOf("") }
    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .testTag(ConversationListTestTags.Screen),
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.conversations_title),
                            style = MaterialTheme.typography.headlineSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        identity?.displayLabel?.let {
                            Text(
                                text = it,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.allHandsColors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Column {
                        TextButton(
                            onClick = onNewConversation,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag(ConversationListTestTags.NewConversation),
                        ) {
                            Text(stringResource(R.string.conversations_new))
                        }
                        TextButton(
                            onClick = onSignOut,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag(ConversationListTestTags.SignOut),
                        ) {
                            Text(stringResource(R.string.conversations_sign_out))
                        }
                    }
                }
            }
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
                    .padding(horizontal = 16.dp, vertical = 4.dp)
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
                        Text(
                            text = stringResource(R.string.conversations_loading),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.allHandsColors.textSecondary,
                        )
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
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag(ConversationListTestTags.Retry),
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
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }

                    else -> ConversationList(
                        state = state,
                        onOpenConversation = onOpenConversation,
                        onLongPressConversation = { actionTarget = it },
                        onLoadMore = onLoadMore,
                        onRetryLoadMore = onLoadMore,
                        now = now,
                    )
                }
            }
        }
    }

    actionTarget?.let { target ->
        ModalBottomSheet(
            onDismissRequest = { actionTarget = null },
            modifier = Modifier.testTag(ConversationListTestTags.ActionSheet),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = target.title?.takeIf { it.isNotBlank() } ?: target.id,
                    style = MaterialTheme.typography.titleMedium,
                )
                TextButton(
                    onClick = {
                        actionTarget = null
                        onOpenConversation(target.id)
                    },
                    modifier = Modifier.testTag(ConversationListTestTags.ActionOpen),
                ) { Text("Buka") }
                TextButton(
                    onClick = {
                        actionTarget = null
                        renameTarget = target
                        renameText = target.title.orEmpty()
                    },
                    modifier = Modifier.testTag(ConversationListTestTags.ActionRename),
                ) { Text("Ganti judul") }
                TextButton(
                    onClick = {
                        actionTarget = null
                        deleteTarget = target
                    },
                    modifier = Modifier.testTag(ConversationListTestTags.ActionDelete),
                ) { Text("Hapus percakapan") }
            }
        }
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Hapus percakapan?") },
            text = {
                Text("Percakapan \"${target.title?.takeIf { it.isNotBlank() } ?: target.id}\" akan dihapus.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        deleteTarget = null
                        onDeleteConversation(target.id)
                    },
                    modifier = Modifier.testTag(ConversationListTestTags.DeleteConfirm),
                ) { Text("Hapus") }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("Batal") }
            },
            modifier = Modifier.testTag(ConversationListTestTags.DeleteDialog),
        )
    }

    renameTarget?.let { target ->
        val valid = renameText.trim().isNotEmpty() &&
            renameText.trim().length <= ConversationListViewModel.MAX_TITLE_LENGTH
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Ganti judul") },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    label = { Text("Judul") },
                    modifier = Modifier.testTag(ConversationListTestTags.RenameInput),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val title = renameText.trim()
                        renameTarget = null
                        onRenameConversation(target.id, title)
                    },
                    enabled = valid,
                    modifier = Modifier.testTag(ConversationListTestTags.RenameConfirm),
                ) { Text("Simpan") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Batal") }
            },
            modifier = Modifier.testTag(ConversationListTestTags.RenameDialog),
        )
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
    onLongPressConversation: (AppConversation) -> Unit,
    onLoadMore: () -> Unit,
    onRetryLoadMore: () -> Unit,
    now: Instant,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 4.dp),
    ) {
        items(state.items, key = { it.id }) { conversation ->
            ConversationRow(
                conversation = conversation,
                now = now,
                onClick = { onOpenConversation(conversation.id) },
                onLongPress = { onLongPressConversation(conversation) },
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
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

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
private fun ConversationRow(
    conversation: AppConversation,
    now: Instant,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
) {
    val colors = MaterialTheme.allHandsColors
    val title = conversation.title?.takeIf { it.isNotBlank() } ?: conversation.id
    val repository = conversation.selectedRepository
    val branch = conversation.selectedBranch
    val snippet = remember(repository, branch) {
        when {
            repository != null && branch != null -> "$repository @ $branch"
            repository != null -> repository
            branch != null -> branch
            else -> null
        }
    }
    val relative = remember(conversation.updatedAt, now) {
        RelativeTime.format(parseEventInstant(conversation.updatedAt), now)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongPress)
            .testTag(ConversationListTestTags.row(conversation.id))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        RepositoryAvatar(
            repository = repository,
            size = 44.dp,
            modifier = Modifier.testTag(ConversationListTestTags.avatar(conversation.id)),
        )
        Spacer(Modifier.width(12.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Row(verticalAlignment = Alignment.Top) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                if (relative.isNotEmpty()) {
                    Text(
                        text = relative,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary,
                        modifier = Modifier
                            .widthIn(min = 24.dp)
                            .testTag(ConversationListTestTags.time(conversation.id)),
                    )
                }
            }
            Text(
                text = snippet ?: stringResource(R.string.conversations_no_repository),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                StatusChip(
                    label = conversation.sandboxStatus
                        ?: stringResource(R.string.chat_status_unknown),
                    tone = StatusTones.toneFor(conversation.sandboxStatus),
                    modifier = Modifier.testTag(ConversationListTestTags.sandboxChip(conversation.id)),
                )
                StatusChip(
                    label = conversation.executionStatus
                        ?: stringResource(R.string.chat_status_unknown),
                    tone = StatusTones.toneFor(conversation.executionStatus),
                    modifier = Modifier.testTag(ConversationListTestTags.executionChip(conversation.id)),
                )
            }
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
                TextButton(
                    onClick = onRetryLoadMore,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(stringResource(R.string.conversations_retry))
                }
            }

            else -> TextButton(
                onClick = onLoadMore,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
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
