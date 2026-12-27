package com.rollinkxx.allhands.ui.conversation

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.repeatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.rollinkxx.allhands.R
import com.rollinkxx.allhands.data.repository.ConversationFilesRepository
import com.rollinkxx.allhands.data.repository.ConversationRepository
import com.rollinkxx.allhands.data.upload.SafUploadResult
import com.rollinkxx.allhands.data.upload.SafUploadSource
import com.rollinkxx.allhands.data.upload.UploadPhase
import com.rollinkxx.allhands.ui.AppBackHandler
import com.rollinkxx.allhands.ui.components.ActivityDot
import com.rollinkxx.allhands.ui.components.RepositoryAvatar
import com.rollinkxx.allhands.ui.components.StatusChip
import com.rollinkxx.allhands.ui.components.StatusTones
import com.rollinkxx.allhands.ui.format.ChatTextLimits
import com.rollinkxx.allhands.ui.format.RelativeTime
import com.rollinkxx.allhands.ui.format.formatFileSize
import com.rollinkxx.allhands.ui.format.hardCut
import com.rollinkxx.allhands.ui.theme.AllHandsTheme
import com.rollinkxx.allhands.ui.theme.LocalAnimationsEnabled
import com.rollinkxx.allhands.ui.theme.MotionSpecs
import com.rollinkxx.allhands.ui.theme.ToolBodyStyle
import com.rollinkxx.allhands.ui.theme.allHandsColors
import java.time.Instant
import java.time.LocalDate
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
    const val Skeleton = "conversation_detail_skeleton"
    const val Error = "conversation_detail_error"
    const val Empty = "conversation_detail_empty"
    const val SendError = "conversation_detail_send_error"
    const val UploadStatus = "conversation_detail_upload_status"
    const val UploadError = "conversation_detail_upload_error"
    const val Uploading = "conversation_detail_uploading"
    const val UploadProgress = "conversation_detail_upload_progress"
    const val UploadCancel = "conversation_detail_upload_cancel"
    const val InputBar = "conversation_detail_input_bar"
    const val EventList = "conversation_detail_events"
    const val BottomSentinel = "conversation_detail_bottom_sentinel"
    const val Activity = "conversation_detail_activity"
    const val LoadEarlier = "conversation_detail_load_earlier"
    const val EarlierError = "conversation_detail_earlier_error"
    const val NewMessages = "conversation_detail_new_messages"
    const val NewMessagesCount = "conversation_detail_new_messages_count"
    const val DraftCounter = "conversation_detail_draft_counter"
    const val DraftLimit = "conversation_detail_draft_limit"
    const val TruncationWarning = "conversation_detail_truncation_warning"
    const val Title = "conversation_detail_title"
    const val SandboxChip = "conversation_detail_sandbox_chip"
    const val ExecutionChip = "conversation_detail_execution_chip"

    fun entry(id: String): String = "conversation_detail_entry_$id"
    fun bubble(id: String): String = "conversation_detail_bubble_$id"
    fun day(epochDay: Long): String = "conversation_detail_day_$epochDay"
    fun status(id: String): String = "conversation_detail_status_$id"
    fun retrySend(id: String): String = "conversation_detail_retry_send_$id"
    fun retryUpload(id: String): String = "conversation_detail_retry_upload_$id"
    fun attachmentName(id: String): String = "conversation_detail_attachment_$id"
    fun attachmentPath(id: String): String = "conversation_detail_attachment_path_$id"
    fun attachmentThumbnail(id: String): String = "conversation_detail_attachment_thumbnail_$id"
    fun attachmentFallback(id: String): String = "conversation_detail_attachment_fallback_$id"
    fun imageBubble(id: String): String = "conversation_detail_image_bubble_$id"
    fun imageBubbleImage(id: String): String = "conversation_detail_image_$id"
    fun imageBubbleProgress(id: String): String = "conversation_detail_image_progress_$id"
    fun imageBubbleSent(id: String): String = "conversation_detail_image_sent_$id"
    fun imageBubbleFailed(id: String): String = "conversation_detail_image_failed_$id"
    fun imageBubbleRetry(id: String): String = "conversation_detail_image_retry_$id"
    fun imageBubbleTime(id: String): String = "conversation_detail_image_time_$id"
    fun imageBubblePlaceholder(id: String): String = "conversation_detail_image_placeholder_$id"
    const val ImagePreview = "conversation_detail_image_preview"
    const val ImagePreviewClose = "conversation_detail_image_preview_close"
    fun attachmentSize(id: String): String = "conversation_detail_attachment_size_$id"
    fun attachmentIcon(id: String): String = "conversation_detail_attachment_icon_$id"
    fun stepToggle(entryId: String): String = "conversation_detail_step_toggle_$entryId"
    fun stepReasoning(entryId: String): String = "conversation_detail_step_reasoning_$entryId"
    fun stepAction(entryId: String): String = "conversation_detail_step_action_$entryId"
    fun stepObservation(entryId: String): String = "conversation_detail_step_observation_$entryId"
    fun stepStatus(entryId: String): String = "conversation_detail_step_status_$entryId"
    fun stepRisk(entryId: String): String = "conversation_detail_step_risk_$entryId"
    fun stepCritic(entryId: String): String = "conversation_detail_step_critic_$entryId"
    fun stepCopy(entryId: String): String = "conversation_detail_step_copy_$entryId"
    fun activityBubble(id: String): String = "conversation_detail_activity_$id"
    fun activityToggle(id: String): String = "conversation_detail_activity_toggle_$id"
    fun activityCount(id: String): String = "conversation_detail_activity_count_$id"
    fun activityStatus(id: String): String = "conversation_detail_activity_status_$id"
    fun activityStep(id: String): String = "conversation_detail_activity_step_$id"
    fun activityStepToggle(id: String): String = "conversation_detail_activity_step_toggle_$id"
    fun activityStepAction(id: String): String = "conversation_detail_activity_step_action_$id"
    fun activityStepObservation(id: String): String = "conversation_detail_activity_step_observation_$id"
    fun unknownGroup(entryId: String): String = "conversation_detail_unknown_group_$entryId"
    fun unknownKinds(entryId: String): String = "conversation_detail_unknown_kinds_$entryId"
    fun unknownIds(entryId: String): String = "conversation_detail_unknown_ids_$entryId"
    fun entryBody(id: String): String = "conversation_detail_body_$id"
    fun messageTime(id: String): String = "conversation_detail_message_time_$id"
    fun truncation(id: String): String = "conversation_detail_truncation_$id"
    fun copyFullText(id: String): String = "conversation_detail_copy_full_$id"
}

@Composable
private fun DownArrowIcon(modifier: Modifier = Modifier) {
    val color = LocalContentColor.current
    Canvas(modifier = modifier.size(24.dp)) {
        val stroke = 2.2.dp.toPx()
        val middleX = size.width * 0.5f
        val tipY = size.height * 0.68f
        val wingY = size.height * 0.38f
        drawLine(
            color = color,
            start = Offset(size.width * 0.22f, wingY),
            end = Offset(middleX, tipY),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = color,
            start = Offset(middleX, tipY),
            end = Offset(size.width * 0.78f, wingY),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = color,
            start = Offset(middleX, size.height * 0.18f),
            end = Offset(middleX, tipY),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
    }
}

@Composable
fun ConversationDetailRoute(
    conversationId: String,
    repository: ConversationRepository,
    filesRepository: ConversationFilesRepository,
    onBack: () -> Unit,
    onSessionExpired: () -> Unit,
    modifier: Modifier = Modifier,
    overlayOpen: Boolean = false,
    onCloseOverlay: () -> Unit = {},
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
                    savedStateHandle = createSavedStateHandle(),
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

    AppBackHandler(
        overlayOpen = overlayOpen,
        onCloseOverlay = onCloseOverlay,
        onNavigateBack = onBack,
    )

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
        onCancelUpload = viewModel::cancelUpload,
        onLoadEarlier = viewModel::loadEarlier,
        onToggleStep = viewModel::toggleStep,
        onToggleActivity = viewModel::toggleActivity,
        onRetrySend = viewModel::retrySend,
        onRetryUpload = viewModel::retryUpload,
        onLoadThumbnail = viewModel::loadAttachmentThumbnail,
        onAtBottomChanged = viewModel::onAtBottomChanged,
        onNewMessagesSeen = viewModel::onNewMessagesSeen,
        onViewportNotFilled = viewModel::loadMoreForViewport,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ConversationDetailScreen(
    state: ConversationDetailUiState,
    onSend: (String) -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    onAttachFile: () -> Unit,
    onCancelUpload: () -> Unit = {},
    onLoadEarlier: () -> Unit = {},
    onToggleStep: (String) -> Unit = {},
    onToggleActivity: (String) -> Unit = {},
    onRetrySend: (String) -> Unit = {},
    onRetryUpload: (String) -> Unit = {},
    onLoadThumbnail: suspend (String) -> ByteArray? = { null },
    onAtBottomChanged: (Boolean) -> Unit = {},
    onNewMessagesSeen: () -> Unit = {},
    onViewportNotFilled: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val draftState = rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(""))
    }
    val listState = rememberLazyListState()
    val animationsEnabled = LocalAnimationsEnabled.current
    val snackbarHostState = remember { SnackbarHostState() }
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val inputFocus = remember { FocusRequester() }
    var inputFocused by remember { mutableStateOf(false) }
    var previewImage by remember { mutableStateOf<ImagePreviewRequest?>(null) }
    val copiedLabel = stringResource(R.string.chat_copied)
    val working = state.activity == AgentActivity.Working
    val activityLabel = stringResource(
        if (working) R.string.chat_working else R.string.chat_waiting,
    )

    val density = LocalDensity.current
    val atBottomTolerancePx = with(density) { 8.dp.toPx() }
    val atBottom by remember(listState, atBottomTolerancePx) {
        derivedStateOf {
            if (!listState.canScrollForward) return@derivedStateOf true
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull() ?: return@derivedStateOf true
            last.index == info.totalItemsCount - 1 &&
                last.offset + last.size <= info.viewportEndOffset + atBottomTolerancePx
        }
    }
    LaunchedEffect(atBottom) { onAtBottomChanged(atBottom) }
    LaunchedEffect(state.rows.size, state.hasEarlier, state.isLoading, state.isLoadingInitial) {
        if (state.isLoading || state.isLoadingInitial || !state.hasEarlier || state.rows.isEmpty()) {
            return@LaunchedEffect
        }
        val info = listState.layoutInfo
        val fillsViewport = info.visibleItemsInfo.isNotEmpty() &&
            (listState.canScrollForward || listState.canScrollBackward)
        if (!fillsViewport) onViewportNotFilled()
    }

    val leadingItemCount = if (state.hasEarlier || state.earlierErrorMessage != null) 1 else 0
    val bottomItemIndex = leadingItemCount + state.rows.size
    var didInitialScroll by remember(state.conversationId) { mutableStateOf(false) }

    // First load opens at the newest row instead of the top of the window.
    LaunchedEffect(state.rows.isNotEmpty()) {
        if (!didInitialScroll && state.rows.isNotEmpty()) {
            listState.scrollToItem(bottomItemIndex)
            didInitialScroll = true
        }
    }
    LaunchedEffect(state.scrollToBottomRequests) {
        if (state.scrollToBottomRequests > 0 && state.rows.isNotEmpty()) {
            listState.scrollToItem(bottomItemIndex)
        }
    }
    LaunchedEffect(inputFocused) {
        if (inputFocused && state.rows.isNotEmpty()) {
            listState.scrollToItem(bottomItemIndex)
        }
    }

    // Older pages are prepended; keep the row the user was reading at the same screen offset.
    var earlierAnchorKey by remember { mutableStateOf<Any?>(null) }
    var earlierAnchorOffset by remember { mutableStateOf(0) }
    val loadEarlierPreservingPosition: () -> Unit = {
        listState.layoutInfo.visibleItemsInfo.firstOrNull()?.let { info ->
            earlierAnchorKey = info.key
            earlierAnchorOffset = listState.firstVisibleItemScrollOffset
        }
        onLoadEarlier()
    }
    LaunchedEffect(state.rows.size, state.isLoadingEarlier) {
        val anchorKey = earlierAnchorKey ?: return@LaunchedEffect
        if (state.isLoadingEarlier) return@LaunchedEffect
        val anchorIndex = when (anchorKey) {
            "load_earlier" -> 0
            "bottom_spacer" -> bottomItemIndex
            else -> state.rows.indexOfFirst { it.id == anchorKey }
                .takeIf { it >= 0 }
                ?.plus(leadingItemCount)
                ?: -1
        }
        if (anchorIndex >= 0) {
            listState.requestScrollToItem(anchorIndex, earlierAnchorOffset)
            earlierAnchorKey = null
        }
    }

    // The composer keeps the text until the server confirms, so a failed send never loses it.
    LaunchedEffect(state.sendSequence, state.lastSendSucceeded) {
        val sent = state.lastSentText
        if (state.lastSendSucceeded && sent != null && draftState.value.text.trim() == sent) {
            draftState.value = TextFieldValue("")
        }
    }

    val copyText: (String) -> Unit = { text ->
        clipboard.setText(AnnotatedString(text))
        scope.launch { snackbarHostState.showSnackbar(copiedLabel) }
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .testTag(ConversationDetailTestTags.Screen),
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 4.dp, vertical = 4.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        onClick = onBack,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag(ConversationDetailTestTags.Back),
                    ) {
                        Text(stringResource(R.string.conversation_back))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = state.title ?: stringResource(R.string.conversation_detail_title),
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag(ConversationDetailTestTags.Title),
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.semantics(mergeDescendants = true) {
                                liveRegion = LiveRegionMode.Polite
                            }.testTag(ConversationDetailTestTags.Activity),
                        ) {
                            ActivityDot(working = working)
                            Text(
                                text = activityLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.allHandsColors.textSecondary,
                            )
                        }
                    }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(start = 12.dp, bottom = 4.dp),
                ) {
                    state.sandboxStatus?.let { status ->
                        StatusChip(
                            label = stringResource(R.string.chat_sandbox_chip, status),
                            tone = StatusTones.toneFor(status),
                            modifier = Modifier.testTag(ConversationDetailTestTags.SandboxChip),
                        )
                    }
                    state.executionStatus?.let { status ->
                        StatusChip(
                            label = stringResource(R.string.chat_execution_chip, status),
                            tone = StatusTones.toneFor(status),
                            modifier = Modifier.testTag(ConversationDetailTestTags.ExecutionChip),
                        )
                    }
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            InputBar(
                draft = draftState.value,
                onDraftChange = { draftState.value = it },
                isSending = state.isSending,
                isUploading = state.isUploading,
                uploadPhase = state.uploadPhase,
                uploadFraction = state.uploadFraction,
                uploadMessage = state.uploadMessage,
                uploadErrorMessage = state.uploadErrorMessage,
                sendErrorMessage = state.sendErrorMessage,
                truncationWarning = state.truncationWarning,
                onAttachFile = onAttachFile,
                onCancelUpload = onCancelUpload,
                onInputFocusChanged = { inputFocused = it },
                onSend = {
                    // Read the state object, not a captured snapshot, at click time.
                    val text = draftState.value.text
                    if (text.isNotBlank()) onSend(text)
                },
                inputFocus = inputFocus,
            )
        },
    ) { padding ->
        val colors = MaterialTheme.allHandsColors
        val layoutDirection = LocalLayoutDirection.current
        val imeBottom = with(density) { WindowInsets.ime.getBottom(this).toDp() }
        val navigationBottom = with(density) { WindowInsets.navigationBars.getBottom(this).toDp() }
        val bottomInset = inputBarPadding(
            scaffoldBottom = padding.calculateBottomPadding(),
            imeBottom = imeBottom,
            navigationBottom = navigationBottom,
        ).calculateBottomPadding()
        Box(
            modifier = Modifier
                .padding(
                    start = padding.calculateStartPadding(layoutDirection),
                    top = padding.calculateTopPadding(),
                    end = padding.calculateEndPadding(layoutDirection),
                    bottom = 0.dp,
                )
                .fillMaxSize(),
        ) {
            if (state.isLoadingInitial) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .testTag(ConversationDetailTestTags.Loading),
                )
            }
            when {
                state.isLoading && state.rows.isEmpty() -> ChatSkeleton()

                state.errorMessage != null && state.rows.isEmpty() -> CenteredColumn {
                    Text(
                        text = state.errorMessage,
                        modifier = Modifier.testTag(ConversationDetailTestTags.Error),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Spacer(Modifier.height(12.dp))
                    TextButton(
                        onClick = onRetry,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag(ConversationDetailTestTags.Retry),
                    ) {
                        Text(stringResource(R.string.conversation_retry))
                    }
                }

                state.rows.isEmpty() -> CenteredColumn {
                    Text(
                        text = stringResource(R.string.conversation_empty),
                        modifier = Modifier.testTag(ConversationDetailTestTags.Empty),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.chat_empty_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                    )
                    Spacer(Modifier.height(12.dp))
                    TextButton(
                        onClick = { inputFocus.requestFocus() },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text(stringResource(R.string.chat_empty_action))
                    }
                }

                else -> {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag(ConversationDetailTestTags.EventList),
                        contentPadding = PaddingValues(
                            start = 12.dp,
                            top = 12.dp,
                            end = 12.dp,
                            bottom = 12.dp + bottomInset,
                        ),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        if (leadingItemCount > 0) {
                            item(key = "load_earlier") {
                                LoadEarlierRow(
                                    state = state,
                                    onLoadEarlier = loadEarlierPreservingPosition,
                                )
                            }
                        }
                        items(state.rows, key = { it.id }) { row ->
                            ChatRowItem(
                                row = row,
                                animateEntryId = state.animateEntryId,
                                uploadEntryId = state.uploadEntryId,
                                uploadFraction = state.uploadFraction,
                                onCopy = copyText,
                                onToggleStep = onToggleStep,
                                onToggleActivity = onToggleActivity,
                                expandedStepIds = state.expandedStepIds,
                                onRetrySend = onRetrySend,
                                onRetryUpload = onRetryUpload,
                                onLoadThumbnail = onLoadThumbnail,
                                onOpenImage = { bitmap, attachment ->
                                    if (attachment != null) {
                                        previewImage = ImagePreviewRequest(bitmap, attachment, onLoadThumbnail)
                                    }
                                },
                            )
                        }
                        item(key = "bottom_spacer") {
                            Spacer(
                                Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .testTag(ConversationDetailTestTags.BottomSentinel),
                            )
                        }
                    }

                    val scrollLabel = if (state.newMessageCount > 0) {
                        pluralStringResource(
                            R.plurals.chat_scroll_to_bottom_new,
                            state.newMessageCount,
                            state.newMessageCount,
                        )
                    } else {
                        stringResource(R.string.chat_scroll_to_bottom)
                    }
                    AnimatedVisibility(
                        visible = !atBottom,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(16.dp)
                            .padding(bottom = bottomInset),
                        enter = fadeIn(tween(MotionSpecs.fabEnter.duration(animationsEnabled))) +
                            scaleIn(
                                animationSpec = MotionSpecs.fabEnterSpring(),
                                initialScale = 0.88f,
                            ),
                        exit = fadeOut(tween(MotionSpecs.fabEnter.duration(animationsEnabled))) +
                            scaleOut(targetScale = 0.9f),
                    ) {
                        Surface(
                            onClick = {
                                onNewMessagesSeen()
                                scope.launch {
                                    listState.animateScrollToItem(bottomItemIndex)
                                }
                            },
                            shape = RoundedCornerShape(24.dp),
                            color = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            shadowElevation = 3.dp,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .semantics(mergeDescendants = true) {
                                    contentDescription = scrollLabel
                                }
                                .testTag(ConversationDetailTestTags.NewMessages),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            ) {
                                DownArrowIcon()
                                if (state.newMessageCount > 0) {
                                    Badge(
                                        containerColor = MaterialTheme.colorScheme.error,
                                        contentColor = MaterialTheme.colorScheme.onError,
                                    ) {
                                        Text(
                                            text = pluralStringResource(
                                                R.plurals.chat_new_messages,
                                                state.newMessageCount,
                                                state.newMessageCount,
                                            ),
                                            style = MaterialTheme.typography.labelMedium,
                                            modifier = Modifier.testTag(
                                                ConversationDetailTestTags.NewMessagesCount,
                                            ),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    previewImage?.let { request ->
        ImagePreviewDialog(request = request, onDismiss = { previewImage = null })
    }
}

@Composable
private fun ChatRowItem(
    row: ChatRow,
    animateEntryId: String?,
    uploadEntryId: String?,
    uploadFraction: Float?,
    onCopy: (String) -> Unit,
    onToggleStep: (String) -> Unit,
    onToggleActivity: (String) -> Unit,
    expandedStepIds: Set<String>,
    onRetrySend: (String) -> Unit,
    onRetryUpload: (String) -> Unit,
    onLoadThumbnail: suspend (String) -> ByteArray?,
    onOpenImage: (ImageBitmap, AttachmentInfo?) -> Unit,
) {
    when (row) {
        is ChatRow.Day -> DayRow(row)
        is ChatRow.Message -> MessageRow(row, row.entry.id == animateEntryId, onCopy, onRetrySend)
        is ChatRow.Step -> StepCard(row, onToggleStep, onCopy)
        is ChatRow.ActivityBubble -> ActivityBubbleCard(
            row = row,
            expandedStepIds = expandedStepIds,
            onToggleBubble = onToggleActivity,
            onToggleStep = onToggleStep,
            onCopy = onCopy,
        )
        is ChatRow.UnknownGroup -> UnknownGroupRow(row)
        is ChatRow.Notice -> NoticeRow(row)
        is ChatRow.Attachment -> AttachmentRow(
            row = row,
            onRetry = onRetryUpload,
            fraction = if (row.entry.id == uploadEntryId) uploadFraction else null,
            onLoadThumbnail = onLoadThumbnail,
            onOpenImage = onOpenImage,
        )
    }
}

@Composable
private fun DayRow(row: ChatRow.Day) {
    val colors = MaterialTheme.allHandsColors
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = RelativeTime.dayLabel(row.epochDay, LocalDate.now()),
            style = MaterialTheme.typography.labelMedium,
            color = colors.textSecondary,
            modifier = Modifier
                .testTag(ConversationDetailTestTags.day(row.epochDay))
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(horizontal = 10.dp, vertical = 3.dp),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageRow(
    row: ChatRow.Message,
    animate: Boolean,
    onCopy: (String) -> Unit,
    onRetrySend: (String) -> Unit,
) {
    val entry = row.entry
    val colors = MaterialTheme.allHandsColors
    val animationsEnabled = LocalAnimationsEnabled.current
    val isUser = entry.kind == ChatEntryKind.USER
    val body = entry.body.orEmpty()
    if (body.isBlank()) return
    val copyMessage = stringResource(R.string.chat_copy)

    val content: @Composable () -> Unit = {
        Box(modifier = Modifier.testTag(ConversationDetailTestTags.entry(entry.id))) {
        Column(
            modifier = Modifier
                .clip(
                    if (isUser) {
                        RoundedCornerShape(
                            topStart = 18.dp,
                            topEnd = 18.dp,
                            bottomEnd = if (row.isLastOfGroup) 6.dp else 18.dp,
                            bottomStart = 18.dp,
                        )
                    } else {
                        RoundedCornerShape(
                            topStart = 18.dp,
                            topEnd = 18.dp,
                            bottomEnd = 18.dp,
                            bottomStart = if (row.isLastOfGroup) 6.dp else 18.dp,
                        )
                    },
                )
                .background(if (isUser) colors.userBubble else colors.assistantCard)
                .combinedClickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                    onLongClick = { onCopy(body) },
                )
                .semantics {
                    customActions = listOf(
                        CustomAccessibilityAction(copyMessage) {
                            onCopy(body)
                            true
                        },
                    )
                }
                .testTag(ConversationDetailTestTags.bubble(entry.id))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (row.showHeader) {
                Text(
                    text = if (isUser) stringResource(R.string.chat_you) else stringResource(R.string.chat_agent),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textSecondary,
                )
            }
            if (body.isNotBlank()) {
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (isUser) colors.onUserBubble else colors.textPrimary,
                    modifier = Modifier.testTag(ConversationDetailTestTags.entryBody(entry.id)),
                )
            }
            entry.truncation?.let { truncation ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = stringResource(
                            R.string.chat_server_truncated,
                            truncation.storedChars,
                            truncation.fullChars,
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag(ConversationDetailTestTags.truncation(entry.id)),
                    )
                    TextButton(
                        onClick = { onCopy(body) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag(ConversationDetailTestTags.copyFullText(entry.id)),
                    ) {
                        Text(stringResource(R.string.chat_copy_full))
                    }
                }
            }
            when (entry.state) {
                EntryState.PENDING -> Text(
                    text = stringResource(R.string.chat_sending),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary,
                    modifier = Modifier.testTag(ConversationDetailTestTags.status(entry.id)),
                )

                EntryState.FAILED -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = entry.failureMessage ?: stringResource(R.string.chat_failed),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag(ConversationDetailTestTags.status(entry.id)),
                    )
                    TextButton(
                        onClick = { onRetrySend(entry.id) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag(ConversationDetailTestTags.retrySend(entry.id)),
                    ) {
                        Text(stringResource(R.string.chat_try_again))
                    }
                }

                else -> Unit
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                Text(
                    text = RelativeTime.clockLabel(parseEventInstant(entry.timestamp)),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary.copy(alpha = 0.7f),
                    modifier = Modifier.testTag(ConversationDetailTestTags.messageTime(entry.id)),
                )
            }
        }
        }
    }

    val animated = @Composable {
        if (animate && animationsEnabled) {
            AnimatedVisibility(
                visibleState = remember {
                    androidx.compose.animation.core.MutableTransitionState(false).apply {
                        targetState = true
                    }
                },
                enter = fadeIn(tween(MotionSpecs.messageEnter.duration(true))) +
                    slideInVertically(
                        animationSpec = MotionSpecs.tweenOf<IntOffset>(MotionSpecs.messageEnter, true),
                        initialOffsetY = { it / 3 },
                    ),
            ) {
                content()
            }
        } else {
            content()
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val bubbleMax = maxWidth * 0.78f
        if (isUser) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                Box(modifier = Modifier.widthIn(max = bubbleMax)) { animated() }
            }
        } else if (row.showHeader) {
            Row(modifier = Modifier.fillMaxWidth()) {
                RepositoryAvatar(repository = null, size = 28.dp, labelOverride = "AI", toneKey = "assistant")
                Spacer(Modifier.width(8.dp))
                Box(modifier = Modifier.weight(1f)) { animated() }
            }
        } else {
            Row(modifier = Modifier.fillMaxWidth()) {
                Spacer(Modifier.width(36.dp))
                Box(modifier = Modifier.weight(1f)) { animated() }
            }
        }
    }
}


@Composable
private fun ActivityBubbleCard(
    row: ChatRow.ActivityBubble,
    expandedStepIds: Set<String>,
    onToggleBubble: (String) -> Unit,
    onToggleStep: (String) -> Unit,
    onCopy: (String) -> Unit,
) {
    val colors = MaterialTheme.allHandsColors
    val last = row.steps.lastOrNull()?.step
    val label = last?.title ?: "aktivitas"
    val status = last?.status ?: StepStatus.WAITING
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.assistantCard)
            .testTag(ConversationDetailTestTags.activityBubble(row.id))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onToggleBubble(row.id) }
                .testTag(ConversationDetailTestTags.activityToggle(row.id)),
        ) {
            Text(text = "\u2699", style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "${row.steps.size} langkah",
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary,
                modifier = Modifier.testTag(ConversationDetailTestTags.activityCount(row.id)),
            )
            Spacer(Modifier.width(6.dp))
            status.displayLabel?.let { label ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary,
                    modifier = Modifier.testTag(ConversationDetailTestTags.activityStatus(row.id)),
                )
            }
            Text(text = if (row.expanded) "▴" else "▾", color = colors.textSecondary)
        }
        if (row.expanded) {
            row.steps.forEach { entry ->
                val step = entry.step ?: return@forEach
                val stepExpanded = entry.id in expandedStepIds
                ActivityStepRow(
                    entry = entry,
                    step = step,
                    expanded = stepExpanded,
                    onToggle = { onToggleStep(entry.id) },
                    onCopy = onCopy,
                )
            }
        }
    }
}

@Composable
private fun ActivityStepRow(
    entry: ChatEntry,
    step: StepInfo,
    expanded: Boolean,
    onToggle: () -> Unit,
    onCopy: (String) -> Unit,
) {
    val colors = MaterialTheme.allHandsColors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(ConversationDetailTestTags.activityStep(entry.id)),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggle)
                .testTag(ConversationDetailTestTags.activityStepToggle(entry.id)),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                step.toolName?.let { tool ->
                    Text(
                        text = tool,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = step.title,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            step.status.displayLabel?.let { label ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary,
                )
            }
            Text(text = if (expanded) "▴" else "▾", color = colors.textSecondary)
        }
        if (expanded) {
            ReasoningBlock(step.reasoning, true, ChatTextLimits.STEP_BODY_OPEN_CHARS, entry.id, onCopy)
            step.actionBody?.takeIf { it.isNotBlank() }?.let { body ->
                StepTextBlock(
                    label = "argumen",
                    body = body,
                    expanded = true,
                    limit = ChatTextLimits.STEP_BODY_OPEN_CHARS,
                    entryId = entry.id,
                    tag = ConversationDetailTestTags.activityStepAction(entry.id),
                    onCopy = onCopy,
                )
            }
            step.observationBody?.takeIf { it.isNotBlank() }?.let { body ->
                StepTextBlock(
                    label = "hasil",
                    body = body,
                    expanded = true,
                    limit = ChatTextLimits.STEP_BODY_OPEN_CHARS,
                    entryId = entry.id,
                    tag = ConversationDetailTestTags.activityStepObservation(entry.id),
                    onCopy = onCopy,
                )
            }
        }
    }
}

@Composable
private fun StepCard(
    row: ChatRow.Step,
    onToggle: (String) -> Unit,
    onCopy: (String) -> Unit,
) {
    val step = row.entry.step ?: return
    val colors = MaterialTheme.allHandsColors
    val limit = if (row.expanded) {
        ChatTextLimits.STEP_BODY_OPEN_CHARS
    } else {
        ChatTextLimits.STEP_BODY_CLOSED_CHARS
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.assistantCard)
            .testTag(ConversationDetailTestTags.entry(row.entry.id))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                step.toolName?.let { tool ->
                    Text(
                        text = tool,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = step.title,
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StepStatusChip(step.status, row.entry.id)
                    step.securityRisk?.let { RiskChip(it, row.entry.id) }
                    step.critic?.let { CriticBadge(it, row.entry.id) }
                }
            }
            TextButton(
                onClick = { onToggle(row.entry.id) },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag(ConversationDetailTestTags.stepToggle(row.entry.id)),
            ) {
                Text(stringResource(if (row.expanded) R.string.chat_hide else R.string.chat_open))
            }
        }
        ReasoningBlock(step.reasoning, row.expanded, limit, row.entry.id, onCopy)
        step.actionBody?.takeIf { it.isNotBlank() }?.let { body ->
            StepTextBlock(
                label = "aksi",
                body = body,
                expanded = row.expanded,
                limit = limit,
                entryId = row.entry.id,
                tag = ConversationDetailTestTags.stepAction(row.entry.id),
                onCopy = onCopy,
            )
        }
        step.observationBody?.takeIf { it.isNotBlank() }?.let { body ->
            StepTextBlock(
                label = "hasil",
                body = body,
                expanded = row.expanded,
                limit = limit,
                entryId = row.entry.id,
                tag = ConversationDetailTestTags.stepObservation(row.entry.id),
                onCopy = onCopy,
            )
        }
    }
}

@Composable
private fun ReasoningBlock(
    reasoning: ReasoningInfo,
    expanded: Boolean,
    limit: Int,
    entryId: String,
    onCopy: (String) -> Unit,
) {
    val colors = MaterialTheme.allHandsColors
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = if (reasoning.empty) "berpikir · kosong" else "berpikir",
            style = MaterialTheme.typography.labelSmall,
            color = colors.textSecondary,
            modifier = Modifier.testTag(ConversationDetailTestTags.stepReasoning(entryId)),
        )
        reasoning.text?.takeIf { it.isNotBlank() }?.let { text ->
            val cut = hardCut(text, limit)
            Text(
                text = cut.text,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = if (expanded) Int.MAX_VALUE else 4,
                overflow = TextOverflow.Ellipsis,
            )
            if (cut.truncated) {
                TextButton(
                    onClick = { onCopy(text) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag(ConversationDetailTestTags.stepCopy(entryId)),
                ) {
                    Text(stringResource(R.string.chat_copy_full))
                }
            }
        }
    }
}

@Composable
private fun StepTextBlock(
    label: String,
    body: String,
    expanded: Boolean,
    limit: Int,
    entryId: String,
    tag: String,
    onCopy: (String) -> Unit,
) {
    val colors = MaterialTheme.allHandsColors
    val cut = hardCut(body, limit)
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = colors.textSecondary,
        )
        Text(
            text = cut.text,
            style = ToolBodyStyle.copy(textDirection = TextDirection.Ltr),
            color = colors.textPrimary,
            maxLines = if (expanded) Int.MAX_VALUE else 4,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag(tag),
        )
        if (cut.truncated) {
            TextButton(
                onClick = { onCopy(body) },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag(ConversationDetailTestTags.stepCopy(entryId)),
            ) {
                Text(stringResource(R.string.chat_copy_full))
            }
        }
    }
}

@Composable
private fun StepStatusChip(status: StepStatus, entryId: String) {
    val label = status.displayLabel ?: return
    val colors = MaterialTheme.allHandsColors
    val background = when (status) {
        StepStatus.DONE -> colors.statusIdleBg
        StepStatus.FAILED, StepStatus.REJECTED -> MaterialTheme.colorScheme.errorContainer
        StepStatus.CANCELLED -> colors.statusIdleBg
        StepStatus.WAITING,
        StepStatus.OUTSIDE_WINDOW,
        StepStatus.RESULT_WITHOUT_STEP,
        -> colors.statusIdleBg
        StepStatus.RESULT_NOT_FOUND -> MaterialTheme.colorScheme.errorContainer
    }
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = background,
        modifier = Modifier.testTag(ConversationDetailTestTags.stepStatus(entryId)),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = colors.textSecondary,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

@Composable
private fun RiskChip(risk: String, entryId: String) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = Modifier.testTag(ConversationDetailTestTags.stepRisk(entryId)),
    ) {
        Text(
            text = "risk: $risk",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

@Composable
private fun CriticBadge(critic: String, entryId: String) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier.testTag(ConversationDetailTestTags.stepCritic(entryId)),
    ) {
        Text(
            text = "critic: $critic",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

@Composable
private fun UnknownGroupRow(row: ChatRow.UnknownGroup) {
    val colors = MaterialTheme.allHandsColors
    val group = row.entry.unknownGroup ?: return
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.toolRail)
            .testTag(ConversationDetailTestTags.unknownGroup(row.entry.id))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = "${group.count} event tak dikenal",
            style = MaterialTheme.typography.labelMedium,
            color = colors.textSecondary,
        )
        Text(
            text = group.kinds.joinToString(", "),
            style = MaterialTheme.typography.labelSmall,
            color = colors.textSecondary,
            modifier = Modifier.testTag(ConversationDetailTestTags.unknownKinds(row.entry.id)),
        )
        Text(
            text = group.ids.joinToString(", "),
            style = MaterialTheme.typography.labelSmall,
            color = colors.textSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag(ConversationDetailTestTags.unknownIds(row.entry.id)),
        )
    }
}

@Composable
private fun NoticeRow(row: ChatRow.Notice) {
    val colors = MaterialTheme.allHandsColors
    Box(modifier = Modifier.testTag(ConversationDetailTestTags.entry(row.entry.id))) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.assistantCard)
            .testTag(ConversationDetailTestTags.bubble(row.entry.id))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = row.entry.label,
            style = MaterialTheme.typography.labelSmall,
            color = colors.textSecondary,
        )
        row.entry.body?.takeIf { it.isNotBlank() }?.let {
            Text(
                text = hardCut(it, ChatTextLimits.STEP_BODY_CLOSED_CHARS).text,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
        }
    }
    }
}

@Composable
private fun AttachmentRow(
    row: ChatRow.Attachment,
    onRetry: (String) -> Unit,
    fraction: Float?,
    onLoadThumbnail: suspend (String) -> ByteArray?,
    onOpenImage: (ImageBitmap, AttachmentInfo?) -> Unit,
) {
    val colors = MaterialTheme.allHandsColors
    val entry = row.entry
    val attachment = entry.attachment
    val iconDescription = stringResource(R.string.chat_attachment_icon_description)
    if (attachment != null && thumbnailKind(attachment.contentType, attachment.fileName) == ThumbnailKind.IMAGE) {
        ImageAttachmentBubble(
            entry = entry,
            attachment = attachment,
            fraction = fraction,
            remoteLoader = onLoadThumbnail,
            onOpenImage = { bitmap, info -> onOpenImage(bitmap, info) },
            onRetry = { onRetry(entry.id) },
        )
        return
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.assistantCard)
            .testTag(ConversationDetailTestTags.entry(entry.id))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AttachmentThumbnail(
                attachment = attachment,
                remoteLoader = onLoadThumbnail,
                onOpenImage = { bitmap -> onOpenImage(bitmap, attachment) },
                modifier = Modifier
                    .semantics { contentDescription = iconDescription }
                    .testTag(ConversationDetailTestTags.attachmentIcon(entry.id)),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = attachment?.fileName ?: entry.label,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .testTag(ConversationDetailTestTags.attachmentName(entry.id)),
            )
        }
        attachment?.let {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = formatFileSize(it.sizeBytes),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary,
                    modifier = Modifier.testTag(ConversationDetailTestTags.attachmentSize(entry.id)),
                )
                it.relativePath?.let { path ->
                    Text(
                        text = path,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag(ConversationDetailTestTags.attachmentPath(entry.id)),
                    )
                }
            }
        }
        when (entry.state) {
            EntryState.UPLOADING -> Row(verticalAlignment = Alignment.CenterVertically) {
                ActivityDot(working = true, size = 6)
                Spacer(Modifier.width(6.dp))
                val percent = fraction?.let { (it * 100f).toInt().coerceIn(0, 100) }
                Text(
                    text = percent?.let {
                        stringResource(R.string.chat_attachment_uploading_progress, it)
                    } ?: stringResource(R.string.chat_attachment_uploading),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary,
                    modifier = Modifier.testTag(ConversationDetailTestTags.status(entry.id)),
                )
            }

            EntryState.CANCELLED -> AttachmentStatusWithRetry(
                label = stringResource(R.string.chat_attachment_cancelled),
                failure = entry.failureMessage,
                entryId = entry.id,
                canRetry = attachment?.sourceAvailable != false,
                onRetry = onRetry,
            )

            EntryState.FAILED -> AttachmentStatusWithRetry(
                label = stringResource(R.string.chat_attachment_failed),
                failure = entry.failureMessage,
                entryId = entry.id,
                canRetry = attachment?.sourceAvailable != false,
                onRetry = onRetry,
            )

            EntryState.UPLOADED -> if (entry.failureMessage != null) {
                AttachmentStatusWithRetry(
                    label = stringResource(R.string.chat_attachment_uploaded),
                    failure = entry.failureMessage,
                    entryId = entry.id,
                    canRetry = attachment?.sourceAvailable != false,
                    onRetry = onRetry,
                )
            } else {
                AttachmentStatusText(
                    text = stringResource(R.string.chat_attachment_uploaded),
                    entryId = entry.id,
                )
            }

            EntryState.UPLOADED_UNVERIFIED -> AttachmentStatusWithRetry(
                label = stringResource(R.string.chat_attachment_unverified),
                failure = entry.failureMessage,
                entryId = entry.id,
                canRetry = attachment?.sourceAvailable != false,
                onRetry = onRetry,
            )

            else -> AttachmentStatusText(
                text = stringResource(R.string.chat_attachment_sent),
                entryId = entry.id,
            )
        }
    }
}

@Composable
private fun AttachmentStatusText(text: String, entryId: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.allHandsColors.textSecondary,
        modifier = Modifier.testTag(ConversationDetailTestTags.status(entryId)),
    )
}

@Composable
private fun AttachmentStatusWithRetry(
    label: String,
    failure: String?,
    entryId: String,
    canRetry: Boolean,
    onRetry: (String) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = failure ?: label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier
                .weight(1f)
                .testTag(ConversationDetailTestTags.status(entryId)),
        )
        if (canRetry) {
            TextButton(
                onClick = { onRetry(entryId) },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag(ConversationDetailTestTags.retryUpload(entryId)),
            ) {
                Text(stringResource(R.string.chat_try_again))
            }
        }
    }
}

@Composable
private fun LoadEarlierRow(state: ConversationDetailUiState, onLoadEarlier: () -> Unit) {
    val colors = MaterialTheme.allHandsColors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        TextButton(
            onClick = onLoadEarlier,
            enabled = !state.isLoadingEarlier,
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag(ConversationDetailTestTags.LoadEarlier),
        ) {
            Text(
                text = if (state.isLoadingEarlier) {
                    stringResource(R.string.chat_loading_earlier)
                } else {
                    stringResource(R.string.chat_load_earlier)
                },
                style = MaterialTheme.typography.labelLarge,
            )
        }
        state.earlierErrorMessage?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag(ConversationDetailTestTags.EarlierError),
            )
        }
    }
}

/** Three rail-shaped blocks that fade in three times and then hold still. */
@Composable
private fun ChatSkeleton() {
    val animationsEnabled = LocalAnimationsEnabled.current
    val colors = MaterialTheme.allHandsColors
    val pulse = remember(animationsEnabled) { Animatable(if (animationsEnabled) 0.6f else 0.75f) }
    LaunchedEffect(animationsEnabled) {
        if (!animationsEnabled) {
            pulse.snapTo(0.75f)
            return@LaunchedEffect
        }
        pulse.snapTo(0.6f)
        pulse.animateTo(
            targetValue = 1f,
            animationSpec = repeatable(
                iterations = MotionSpecs.CYCLE_LIMIT,
                animation = tween(
                    durationMillis = MotionSpecs.skeletonPulse.durationMillis,
                    easing = MotionSpecs.skeletonPulse.easing,
                ),
                repeatMode = RepeatMode.Reverse,
            ),
        )
        pulse.snapTo(0.75f)
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .testTag(ConversationDetailTestTags.Skeleton),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        repeat(3) { index ->
            Box(
                modifier = Modifier
                    .fillMaxWidth(if (index == 1) 0.7f else 0.9f)
                    .height(56.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.toolRail.copy(alpha = pulse.value)),
            )
        }
    }
}

@Composable
private fun InputBar(
    draft: TextFieldValue,
    onDraftChange: (TextFieldValue) -> Unit,
    isSending: Boolean,
    isUploading: Boolean,
    uploadPhase: UploadPhase?,
    uploadFraction: Float?,
    uploadMessage: String?,
    uploadErrorMessage: String?,
    sendErrorMessage: String?,
    truncationWarning: String?,
    onAttachFile: () -> Unit,
    onCancelUpload: () -> Unit,
    onInputFocusChanged: (Boolean) -> Unit,
    onSend: () -> Unit,
    inputFocus: FocusRequester,
) {
    val colors = MaterialTheme.allHandsColors
    val animationsEnabled = LocalAnimationsEnabled.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = tween(
            durationMillis = MotionSpecs.pressDown.duration(animationsEnabled),
            easing = MotionSpecs.pressDown.easing,
        ),
        label = "send-press",
    )
    val enabled = draft.text.isNotBlank() &&
        draft.text.length <= ConversationDetailViewModel.MAX_MESSAGE_LENGTH
    val background by animateColorAsState(
        targetValue = if (enabled) MaterialTheme.colorScheme.primary else colors.statusIdleBg,
        animationSpec = MotionSpecs.tweenOf(MotionSpecs.sendState, animationsEnabled),
        label = "send-background",
    )
    val contentColor by animateColorAsState(
        targetValue = if (enabled) MaterialTheme.colorScheme.onPrimary else colors.statusIdleFg,
        animationSpec = MotionSpecs.tweenOf(MotionSpecs.sendState, animationsEnabled),
        label = "send-content",
    )

    Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 0.dp) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .testTag(ConversationDetailTestTags.InputBar),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (isUploading) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ActivityDot(
                        working = true,
                        size = 8,
                        modifier = Modifier.testTag(ConversationDetailTestTags.Uploading),
                    )
                    Spacer(Modifier.width(6.dp))
                    val phaseLabel = when (uploadPhase) {
                        UploadPhase.RESOLVING -> stringResource(R.string.chat_upload_phase_resolving)
                        UploadPhase.WORKSPACE -> stringResource(R.string.chat_upload_phase_workspace)
                        UploadPhase.UPLOADING -> stringResource(R.string.chat_upload_phase_uploading)
                        UploadPhase.VERIFYING -> stringResource(R.string.chat_upload_phase_verifying)
                        null -> stringResource(R.string.conversation_uploading)
                    }
                    val percent = uploadFraction?.let { (it * 100f).toInt().coerceIn(0, 100) }
                    Text(
                        text = percent?.let { "$phaseLabel $it%" } ?: phaseLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary,
                        modifier = Modifier.testTag(ConversationDetailTestTags.UploadProgress),
                    )
                    TextButton(
                        onClick = onCancelUpload,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag(ConversationDetailTestTags.UploadCancel),
                    ) {
                        Text(stringResource(R.string.chat_upload_cancel))
                    }
                }
            }
            uploadMessage?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    modifier = Modifier.testTag(ConversationDetailTestTags.UploadStatus),
                )
            }
            uploadErrorMessage?.let {
                Text(
                    text = it,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.testTag(ConversationDetailTestTags.UploadError),
                )
            }
            sendErrorMessage?.let {
                Text(
                    text = it,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.testTag(ConversationDetailTestTags.SendError),
                )
            }
            truncationWarning?.let {
                Text(
                    text = it,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.testTag(ConversationDetailTestTags.TruncationWarning),
                )
            }
            val tooLong = draft.text.length > ConversationDetailViewModel.MAX_MESSAGE_LENGTH
            if (com.rollinkxx.allhands.ui.format.shouldShowDraftCounter(
                    draft.text.length,
                    ConversationDetailViewModel.MAX_MESSAGE_LENGTH,
                )
            ) {
                Text(
                    text = stringResource(
                        R.string.chat_draft_counter,
                        draft.text.length,
                        ConversationDetailViewModel.MAX_MESSAGE_LENGTH,
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (tooLong) {
                        MaterialTheme.colorScheme.error
                    } else {
                        colors.textSecondary
                    },
                    modifier = Modifier.testTag(ConversationDetailTestTags.DraftCounter),
                )
            }
            if (tooLong) {
                Text(
                    text = stringResource(
                        R.string.chat_draft_too_long,
                        draft.text.length,
                        ConversationDetailViewModel.MAX_MESSAGE_LENGTH,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.testTag(ConversationDetailTestTags.DraftLimit),
                )
            }
            Row(verticalAlignment = Alignment.Bottom) {
                TextButton(
                    onClick = onAttachFile,
                    enabled = !isUploading,
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier
                        .heightIn(min = 40.dp)
                        .testTag(ConversationDetailTestTags.Attach),
                ) {
                    Text(stringResource(R.string.conversation_attach))
                }
                OutlinedTextField(
                    value = draft,
                    onValueChange = onDraftChange,
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(inputFocus)
                        .onFocusChanged { onInputFocusChanged(it.isFocused) }
                        .testTag(ConversationDetailTestTags.Input),
                    label = { Text(stringResource(R.string.conversation_send_hint)) },
                    maxLines = 6,
                )
                Spacer(Modifier.width(8.dp))
                Surface(
                    onClick = onSend,
                    enabled = enabled && !isSending,
                    shape = CircleShape,
                    color = background,
                    contentColor = contentColor,
                    interactionSource = interaction,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .scale(scale)
                        .testTag(ConversationDetailTestTags.Send),
                ) {
                    // Grows with the font scale instead of clipping inside a fixed 48dp box.
                    Box(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (isSending) {
                                stringResource(R.string.conversation_sending)
                            } else {
                                stringResource(R.string.conversation_send)
                            },
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                        )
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

@Preview(showBackground = true)
@Composable
private fun ConversationDetailPreview() {
    AllHandsTheme {
        ConversationDetailScreen(
            state = ConversationDetailUiState(
                conversationId = "conv_01",
                title = "Build the Android app",
                sandboxStatus = "RUNNING",
                executionStatus = "running",
                isLoading = false,
                entries = listOf(
                    ChatEntry("1", ChatEntryKind.USER, "You", "Build the list screen", "2026-12-26T10:00:00Z", ChatSender.USER),
                    ChatEntry("2", ChatEntryKind.ASSISTANT, "agent", "On it.", "2026-12-26T10:00:10Z", ChatSender.AGENT),
                    ChatEntry("3", ChatEntryKind.ACTION, "terminal", "ls -la", "2026-12-26T10:00:20Z"),
                    ChatEntry("4", ChatEntryKind.OBSERVATION, "terminal", "README.md", "2026-12-26T10:00:21Z"),
                ),
                rows = ChatRows.build(
                    listOf(
                        ChatEntry("1", ChatEntryKind.USER, "You", "Build the list screen", "2026-12-26T10:00:00Z", ChatSender.USER),
                        ChatEntry("2", ChatEntryKind.ASSISTANT, "agent", "On it.", "2026-12-26T10:00:10Z", ChatSender.AGENT),
                        ChatEntry("3", ChatEntryKind.ACTION, "terminal", "ls -la", "2026-12-26T10:00:20Z"),
                        ChatEntry("4", ChatEntryKind.OBSERVATION, "terminal", "README.md", "2026-12-26T10:00:21Z"),
                    ),
                ),
            ),
            onSend = {},
            onRetry = {},
            onBack = {},
            onAttachFile = {},
        )
    }
}
