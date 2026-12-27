package com.rollinkxx.allhands.ui.conversation

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rollinkxx.allhands.data.api.ApiError
import com.rollinkxx.allhands.data.api.ApiResult
import com.rollinkxx.allhands.data.api.OpenHandsApi
import com.rollinkxx.allhands.data.api.OpenHandsJson
import com.rollinkxx.allhands.data.api.model.AppConversation
import com.rollinkxx.allhands.data.api.model.ConversationEvent
import com.rollinkxx.allhands.data.api.model.ConversationEventPage
import com.rollinkxx.allhands.data.repository.ConversationFilesRepository
import com.rollinkxx.allhands.data.repository.ConversationRepository
import com.rollinkxx.allhands.data.upload.UploadOutcome
import com.rollinkxx.allhands.data.upload.UploadPhase
import com.rollinkxx.allhands.data.upload.UploadProgress
import com.rollinkxx.allhands.data.upload.UploadRejection
import com.rollinkxx.allhands.data.upload.UploadSource
import com.rollinkxx.allhands.data.upload.UploadValidation
import com.rollinkxx.allhands.data.upload.toLocalFailure
import com.rollinkxx.allhands.ui.requiresReauthentication
import com.rollinkxx.allhands.ui.toUserMessage
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class ConversationDetailUiState(
    val conversationId: String,
    val title: String? = null,
    val sandboxStatus: String? = null,
    val executionStatus: String? = null,
    val entries: List<ChatEntry> = emptyList(),
    val rows: List<ChatRow> = emptyList(),
    val totalEntries: Int = 0,
    val windowSize: Int = ConversationDetailViewModel.DEFAULT_WINDOW_SIZE,
    val isLoading: Boolean = true,
    val isLoadingInitial: Boolean = false,
    val errorMessage: String? = null,
    val isSending: Boolean = false,
    val sendErrorMessage: String? = null,
    val isUploading: Boolean = false,
    val uploadPhase: UploadPhase? = null,
    val uploadBytesSent: Long = 0L,
    val uploadTotalBytes: Long = 0L,
    val uploadEntryId: String? = null,
    val uploadMessage: String? = null,
    val uploadErrorMessage: String? = null,
    val sessionExpired: Boolean = false,
    val activity: AgentActivity = AgentActivity.Waiting,
    val hasEarlier: Boolean = false,
    val isLoadingEarlier: Boolean = false,
    val earlierErrorMessage: String? = null,
    val newMessageCount: Int = 0,
    val scrollToBottomRequests: Int = 0,
    val expandedStepIds: Set<String> = emptySet(),
    val collapsedStepIds: Set<String> = emptySet(),
    val expandedActivityIds: Set<String> = emptySet(),
    val collapsedActivityIds: Set<String> = emptySet(),
    val animateEntryId: String? = null,
    val lastEventAtMillis: Long? = null,
    val sendSequence: Int = 0,
    val lastSentText: String? = null,
    val lastSendSucceeded: Boolean = false,
    val truncationWarning: String? = null,
) {
    val uploadFraction: Float?
        get() = if (uploadTotalBytes > 0L) {
            (uploadBytesSent.toFloat() / uploadTotalBytes.toFloat()).coerceIn(0f, 1f)
        } else {
            null
        }
}

class ConversationDetailViewModel(
    conversationId: String,
    private val repository: ConversationRepository,
    private val filesRepository: ConversationFilesRepository,
    private val pollIntervalMillis: Long = DEFAULT_POLL_INTERVAL_MILLIS,
    private val eventsPerPage: Int = OpenHandsApi.DEFAULT_LIMIT,
    private val windowStep: Int = DEFAULT_WINDOW_SIZE,
    private val nowMillis: () -> Long = { System.currentTimeMillis() },
    private val zone: java.time.ZoneId = java.time.ZoneId.systemDefault(),
    private val savedStateHandle: SavedStateHandle? = null,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        ConversationDetailUiState(conversationId = conversationId, windowSize = windowStep),
    )
    val uiState: StateFlow<ConversationDetailUiState> = _uiState.asStateFlow()

    val conversationId: String = conversationId

    private var events: List<ConversationEvent> = emptyList()
    private val optimistic = LinkedHashMap<String, ChatEntry>()
    private val attachments = LinkedHashMap<String, ChatEntry>()
    private val attachmentSources = HashMap<String, UploadSource>()
    private val attachmentIdByPath = HashMap<String, String>()
    private val attachmentPathByEntryId = HashMap<String, String>()
    private val announcementPathByEntryId = HashMap<String, String>()
    private val announcementEntryIdByAttachmentId = HashMap<String, String>()
    private val announcedUploadPaths = HashSet<String>()
    private val longestServerText = HashMap<String, KnownServerText>()
    private var olderPageId: String? = null
    private var initialPagesLoaded = 0
    private var window = windowStep
    private var metadataPolls = 0
    private var localId = 0
    private var pollJob: Job? = null
    private var uploadJob: Job? = null
    private var cancelledUploadEntryId: String? = null
    private var atBottom = true
    private var lastEventAtMillis: Long? = null

    init {
        restorePendingAttachments()
    }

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

    /** True when the newest row is visible; new rows only count as unread when it is false. */
    fun onAtBottomChanged(isAtBottom: Boolean) {
        atBottom = isAtBottom
        if (isAtBottom) _uiState.update { it.copy(newMessageCount = 0) }
    }

    fun onNewMessagesSeen() {
        atBottom = true
        _uiState.update { it.copy(newMessageCount = 0) }
    }

    fun toggleActivity(activityId: String) {
        _uiState.update { current ->
            val row = current.rows.firstOrNull { it.id == activityId } as? ChatRow.ActivityBubble
            val expanded = row?.expanded ?: (activityId in current.expandedActivityIds)
            if (expanded) {
                current.copy(
                    expandedActivityIds = current.expandedActivityIds - activityId,
                    collapsedActivityIds = current.collapsedActivityIds + activityId,
                )
            } else {
                current.copy(
                    expandedActivityIds = current.expandedActivityIds + activityId,
                    collapsedActivityIds = current.collapsedActivityIds - activityId,
                )
            }
        }
        publish()
    }

    fun toggleStep(entryId: String) {
        _uiState.update { current ->
            if (entryId in current.expandedStepIds) {
                current.copy(
                    expandedStepIds = current.expandedStepIds - entryId,
                    collapsedStepIds = current.collapsedStepIds + entryId,
                )
            } else {
                current.copy(
                    expandedStepIds = current.expandedStepIds + entryId,
                    collapsedStepIds = current.collapsedStepIds - entryId,
                )
            }
        }
        publish()
    }

    /**
     * Optimistic send: the row exists locally as pending, becomes sent when the request succeeds,
     * and stays failed with the original text when it does not. Nothing retries on its own.
     */
    fun sendMessage(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        if (_uiState.value.isSending) return
        if (trimmed.length > MAX_MESSAGE_LENGTH) {
            // Refuse instead of cutting: the composer keeps the text and shows the limit.
            _uiState.update {
                it.copy(
                    sendErrorMessage = "Message is ${trimmed.length} characters. " +
                        "The limit is $MAX_MESSAGE_LENGTH.",
                )
            }
            return
        }
        val entryId = "local-msg-${localId++}"
        optimistic[entryId] = ChatEntry(
            id = entryId,
            kind = ChatEntryKind.USER,
            label = "You",
            body = trimmed,
            timestamp = Instant.ofEpochMilli(nowMillis()).toString(),
            sender = ChatSender.USER,
            state = EntryState.PENDING,
        )
        _uiState.update {
            it.copy(
                sendSequence = it.sendSequence + 1,
                lastSentText = trimmed,
                lastSendSucceeded = false,
                truncationWarning = null,
                scrollToBottomRequests = it.scrollToBottomRequests + if (atBottom) 1 else 0,
            )
        }
        publish()
        dispatchSend(entryId)
    }

    fun retrySend(entryId: String) {
        val entry = optimistic[entryId] ?: return
        if (entry.state != EntryState.FAILED) return
        val isAnnouncement = entryId in announcementPathByEntryId
        optimistic[entryId] = entry.copy(state = EntryState.PENDING, failureMessage = null)
        if (isAnnouncement) {
            _uiState.update { it.copy(uploadErrorMessage = null) }
        } else {
            _uiState.update { it.copy(lastSendSucceeded = false) }
        }
        publish()
        dispatchSend(entryId, updateComposer = !isAnnouncement)
    }

    private fun dispatchSend(entryId: String, updateComposer: Boolean = true) {
        val entry = optimistic[entryId] ?: return
        val text = entry.body.orEmpty()
        viewModelScope.launch {
            if (updateComposer) _uiState.update { it.copy(isSending = true, sendErrorMessage = null) }
            when (val result = repository.sendMessage(conversationId, text)) {
                is ApiResult.Success -> {
                    optimistic[entryId]?.let { optimistic[entryId] = it.copy(state = EntryState.SENT) }
                    markAttachmentSent(entryId)
                    if (updateComposer) {
                        _uiState.update {
                            it.copy(isSending = false, sendErrorMessage = null, lastSendSucceeded = true)
                        }
                    } else {
                        _uiState.update {
                            it.copy(uploadMessage = "Sent to agent.", uploadErrorMessage = null)
                        }
                    }
                    publish()
                    refreshEvents(showLoading = false)
                }

                is ApiResult.Failure -> {
                    optimistic[entryId] = entry.copy(
                        state = EntryState.FAILED,
                        failureMessage = result.error.toUserMessage(),
                    )
                    if (updateComposer) {
                        _uiState.update {
                            it.copy(
                                isSending = false,
                                sendErrorMessage = result.error.toUserMessage(),
                                lastSendSucceeded = false,
                                sessionExpired = it.sessionExpired || result.error.requiresReauthentication(),
                            )
                        }
                    } else {
                        val message = "Uploaded to workspace, but the message to the " +
                            "agent failed: ${result.error.toUserMessage()}"
                        markAttachmentAnnouncementFailed(entryId, message)
                        _uiState.update {
                            it.copy(
                                uploadErrorMessage = null,
                                sessionExpired = it.sessionExpired || result.error.requiresReauthentication(),
                            )
                        }
                    }
                    publish()
                }
            }
        }
    }

    private fun markAttachmentSent(entryId: String) {
        val path = announcementPathByEntryId[entryId] ?: return
        val attachmentId = attachmentIdByPath[path] ?: return
        attachments[attachmentId]?.let {
            attachments[attachmentId] = it.copy(state = EntryState.SENT, failureMessage = null)
        }
        persistPendingAttachments()
    }

    private fun markAttachmentAnnouncementFailed(entryId: String, message: String) {
        val path = announcementPathByEntryId[entryId] ?: return
        val attachmentId = attachmentIdByPath[path] ?: return
        attachments[attachmentId]?.let {
            attachments[attachmentId] = it.copy(failureMessage = message)
        }
        persistPendingAttachments()
    }

    /** Uploads add their own chat row so the result is visible in the transcript. */
    fun uploadFile(source: UploadSource) {
        if (_uiState.value.isUploading) return
        val entryId = "local-upload-${localId++}"
        val relativePath = UploadValidation.destinationPath(source.fileName)
        attachmentSources[entryId] = source
        relativePath?.let {
            attachmentIdByPath[it] = entryId
            attachmentPathByEntryId[entryId] = it
        }
        attachments[entryId] = attachmentEntry(
            entryId = entryId,
            source = source,
            relativePath = relativePath,
            state = EntryState.UPLOADING,
            failure = null,
        )
        persistPendingAttachments()
        cancelledUploadEntryId = null
        _uiState.update {
            it.copy(
                isUploading = true,
                uploadPhase = UploadPhase.RESOLVING,
                uploadBytesSent = 0L,
                uploadTotalBytes = source.lengthBytes,
                uploadEntryId = entryId,
                uploadMessage = null,
                uploadErrorMessage = null,
                scrollToBottomRequests = it.scrollToBottomRequests + if (atBottom) 1 else 0,
            )
        }
        publish()
        dispatchUpload(entryId)
    }

    /** Cancels the active upload. The row stays visible with an explicit cancelled state. */
    fun cancelUpload() {
        val entryId = _uiState.value.uploadEntryId ?: return
        if (!_uiState.value.isUploading) return
        cancelledUploadEntryId = entryId
        uploadJob?.cancel()
        uploadJob = null
        attachments[entryId]?.let {
            attachments[entryId] = it.copy(state = EntryState.CANCELLED, failureMessage = null)
        }
        persistPendingAttachments()
        _uiState.update {
            it.copy(
                isUploading = false,
                uploadPhase = null,
                uploadBytesSent = 0L,
                uploadTotalBytes = 0L,
                uploadEntryId = null,
                uploadMessage = null,
                uploadErrorMessage = null,
            )
        }
        publish()
    }

    fun retryUpload(entryId: String) {
        val source = attachmentSources[entryId]
        val entry = attachments[entryId]
        if (source == null || entry == null || entry.state == EntryState.UPLOADING) return
        cancelledUploadEntryId = null
        attachments[entryId] = entry.copy(state = EntryState.UPLOADING, failureMessage = null)
        persistPendingAttachments()
        _uiState.update {
            it.copy(
                isUploading = true,
                uploadPhase = UploadPhase.RESOLVING,
                uploadBytesSent = 0L,
                uploadTotalBytes = source.lengthBytes,
                uploadEntryId = entryId,
                uploadMessage = null,
                uploadErrorMessage = null,
            )
        }
        publish()
        dispatchUpload(entryId)
    }

    /** Retry sends the announcement again when the bytes already landed, otherwise re-uploads. */
    fun retryAttachment(entryId: String) {
        val announcementId = announcementEntryIdByAttachmentId[entryId]
        if (announcementId != null && optimistic[announcementId] != null) {
            retrySend(announcementId)
        } else {
            retryUpload(entryId)
        }
    }

    private fun dispatchUpload(entryId: String) {
        val source = attachmentSources[entryId] ?: return
        cancelledUploadEntryId = null
        uploadJob = viewModelScope.launch {
            try {
                val result = filesRepository.uploadFile(conversationId, source) { progress ->
                    if (_uiState.value.uploadEntryId == entryId) {
                        _uiState.update {
                            it.copy(
                                uploadPhase = progress.phase,
                                uploadBytesSent = progress.bytesSent,
                                uploadTotalBytes = progress.totalBytes,
                            )
                        }
                    }
                }
                when (result) {
                    is ApiResult.Success -> {
                        val verified = result.value.verified
                        attachments[entryId]?.let {
                            attachments[entryId] = it.copy(
                                state = if (verified) EntryState.UPLOADED else EntryState.UPLOADED_UNVERIFIED,
                                failureMessage = null,
                            )
                        }
                        persistPendingAttachments()
                        _uiState.update {
                            it.copy(
                                isUploading = false,
                                uploadPhase = null,
                                uploadBytesSent = 0L,
                                uploadTotalBytes = 0L,
                                uploadEntryId = null,
                                uploadMessage = if (verified) {
                                    "Uploaded to workspace."
                                } else {
                                    "Uploaded to workspace, not verified."
                                },
                                uploadErrorMessage = null,
                            )
                        }
                        publish()
                        attachmentPathByEntryId[entryId]?.let { announceUploadedFile(it, entryId) }
                    }

                    is ApiResult.Failure -> {
                        attachments[entryId]?.let {
                            attachments[entryId] = it.copy(
                                state = EntryState.FAILED,
                                failureMessage = result.error.toUserMessage(),
                            )
                        }
                        persistPendingAttachments()
                        _uiState.update {
                            it.copy(
                                isUploading = false,
                                uploadPhase = null,
                                uploadBytesSent = 0L,
                                uploadTotalBytes = 0L,
                                uploadEntryId = null,
                                uploadMessage = null,
                                uploadErrorMessage = null,
                                sessionExpired = it.sessionExpired || result.error.requiresReauthentication(),
                            )
                        }
                    }
                }
                publish()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } finally {
                uploadJob = null
            }
        }
    }

    /**
     * A successful upload alone does not tell the agent about the file. Send one user message per
     * relative path, but hide that transport message from the transcript; the attachment row is the
     * user-facing record.
     */
    private fun announceUploadedFile(relativePath: String, attachmentId: String) {
        val announcement = announcementText(relativePath)
        val existingAnnouncementId = announcementEntryIdByAttachmentId[attachmentId]
        if (existingAnnouncementId != null) {
            val timestamp = optimistic[existingAnnouncementId]?.timestamp
            attachments[attachmentId]?.let {
                attachments[attachmentId] = it.copy(
                    state = EntryState.SENT,
                    failureMessage = null,
                    timestamp = timestamp ?: it.timestamp,
                )
            }
            publish()
            return
        }
        if (!announcedUploadPaths.add(relativePath) || hasUserMessage(announcement)) {
            attachments[attachmentId]?.let {
                attachments[attachmentId] = it.copy(state = EntryState.SENT, failureMessage = null)
            }
            publish()
            return
        }

        val entryId = "local-announcement-${localId++}"
        val timestamp = Instant.ofEpochMilli(nowMillis()).toString()
        announcementEntryIdByAttachmentId[attachmentId] = entryId
        announcementPathByEntryId[entryId] = relativePath
        attachments[attachmentId]?.let {
            attachments[attachmentId] = it.copy(timestamp = timestamp)
        }
        optimistic[entryId] = ChatEntry(
            id = entryId,
            kind = ChatEntryKind.USER,
            label = "You",
            body = announcement,
            timestamp = timestamp,
            sender = ChatSender.USER,
            state = EntryState.PENDING,
        )
        _uiState.update {
            it.copy(scrollToBottomRequests = it.scrollToBottomRequests + if (atBottom) 1 else 0)
        }
        publish()
        dispatchSend(entryId, updateComposer = false)
    }

    private fun announcementText(relativePath: String): String = "I attached a file: $relativePath"

    private fun knownAnnouncementTexts(): Set<String> =
        attachmentPathByEntryId.values.map(::announcementText).toSet()

    private fun isAnnouncementEntry(entry: ChatEntry, texts: Set<String> = knownAnnouncementTexts()): Boolean =
        entry.kind == ChatEntryKind.USER && entry.body?.trim() in texts

    private fun hasUserMessage(text: String): Boolean =
        events.any { event ->
            event.kind == "MessageEvent" &&
                event.toChatEntry().let { it.kind == ChatEntryKind.USER && it.body?.trim() == text }
        } || optimistic.values.any { it.kind == ChatEntryKind.USER && it.body?.trim() == text }

    suspend fun loadAttachmentThumbnail(relativePath: String): ByteArray? =
        when (val result = filesRepository.downloadFile(conversationId, relativePath)) {
            is ApiResult.Success -> result.value
            is ApiResult.Failure -> null
        }

    /** Reports a file that was rejected before any upload started (size, name, readability). */
    fun reportUploadProblem(rejection: UploadRejection) {
        _uiState.update {
            it.copy(
                isUploading = false,
                uploadPhase = null,
                uploadBytesSent = 0L,
                uploadTotalBytes = 0L,
                uploadEntryId = null,
                uploadMessage = null,
                uploadErrorMessage = ApiError.Local(rejection.toLocalFailure()).toUserMessage(),
            )
        }
    }

    /** Shows 200 more rows, using merged events first and the page cursor when they run out. */
    fun loadEarlier() {
        val state = _uiState.value
        if (state.isLoadingEarlier || !state.hasEarlier) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingEarlier = true, earlierErrorMessage = null) }
            val total = totalEntryCount()
            if (total > window) {
                window += windowStep
                publish(isLoadingEarlier = false)
                return@launch
            }
            val cursor = olderPageId
            if (cursor == null) {
                publish(isLoadingEarlier = false)
                return@launch
            }
            when (val result = repository.loadEvents(conversationId, limit = eventsPerPage, pageId = cursor)) {
                is ApiResult.Success -> {
                    val known = events.map { it.id }.toHashSet()
                    // The newest page arrives first, so a cursor page holds older events.
                    val fresh = ConversationEventPayloadGate.sanitize(result.value.items)
                        .asReversed()
                        .filter { it.id !in known }
                    if (fresh.isEmpty()) {
                        olderPageId = null
                    } else {
                        events = mergeConversationEvents(events, fresh)
                        olderPageId = result.value.nextPageId
                        window += fresh.size
                    }
                    publish(isLoadingEarlier = false)
                }

                is ApiResult.Failure -> _uiState.update {
                    it.copy(
                        isLoadingEarlier = false,
                        earlierErrorMessage = result.error.toUserMessage(),
                        sessionExpired = it.sessionExpired || result.error.requiresReauthentication(),
                    )
                }
            }
        }
    }

    private fun attachmentEntry(
        entryId: String,
        source: UploadSource,
        relativePath: String?,
        state: EntryState,
        failure: String?,
    ): ChatEntry = ChatEntry(
        id = entryId,
        kind = ChatEntryKind.ATTACHMENT,
        label = "Attachment",
        body = null,
        timestamp = Instant.ofEpochMilli(nowMillis()).toString(),
        sender = ChatSender.USER,
        state = state,
        attachment = AttachmentInfo(
            fileName = source.fileName,
            sizeBytes = source.lengthBytes,
            relativePath = relativePath,
            contentType = source.contentType,
            localUri = source.localUri,
        ),
        failureMessage = failure,
    )

    private fun restorePendingAttachments() {
        val raw = savedStateHandle?.get<String>(PENDING_ATTACHMENTS_KEY) ?: return
        val pending = runCatching {
            OpenHandsJson.decodeFromString<List<PendingAttachment>>(raw)
        }.getOrNull().orEmpty()
        for (item in pending) {
            val entryId = "restored-upload-${localId++}"
            attachments[entryId] = ChatEntry(
                id = entryId,
                kind = ChatEntryKind.ATTACHMENT,
                label = "Attachment",
                body = null,
                timestamp = Instant.ofEpochMilli(nowMillis()).toString(),
                sender = ChatSender.USER,
                state = EntryState.CANCELLED,
                attachment = AttachmentInfo(
                    fileName = item.fileName,
                    sizeBytes = item.sizeBytes,
                    relativePath = item.relativePath,
                    sourceAvailable = false,
                    contentType = item.contentType,
                    localUri = item.localUri,
                ),
                failureMessage = "Pick the file again after the app restarts",
            )
            item.relativePath?.let {
                attachmentPathByEntryId[entryId] = it
                attachmentIdByPath[it] = entryId
            }
        }
        if (pending.isNotEmpty()) {
            _uiState.update { it.copy(isLoading = false) }
            publish()
        }
    }

    private fun persistPendingAttachments() {
        val handle = savedStateHandle ?: return
        val pending = attachments.values
            .filter { it.state != EntryState.SENT }
            .mapNotNull { entry ->
                val info = entry.attachment ?: return@mapNotNull null
                PendingAttachment(
                    fileName = info.fileName,
                    sizeBytes = info.sizeBytes,
                    relativePath = info.relativePath,
                    contentType = info.contentType,
                    localUri = info.localUri,
                )
            }
        if (pending.isEmpty()) {
            handle.remove<String>(PENDING_ATTACHMENTS_KEY)
        } else {
            handle[PENDING_ATTACHMENTS_KEY] = OpenHandsJson.encodeToString(pending)
        }
    }

    private suspend fun refreshEvents(showLoading: Boolean) {
        if (showLoading) {
            _uiState.update {
                it.copy(isLoading = true, isLoadingInitial = true, errorMessage = null)
            }
        }
        refreshMetadataIfDue()
        when (val result = repository.loadEvents(conversationId, limit = eventsPerPage)) {
            is ApiResult.Success -> {
                val known = events.map { it.id }.toHashSet()
                val previousEventCount = events.size
                val incoming = if (previousEventCount == 0) {
                    val initial = loadInitialEvents(result.value)
                    olderPageId = initial.nextPageId
                    initialPagesLoaded = initial.pagesLoaded
                    initial.events
                } else {
                    if (olderPageId == null) olderPageId = result.value.nextPageId
                    // Server pages are newest first; reverse before merging into display order.
                    ConversationEventPayloadGate.sanitize(result.value.items).asReversed()
                }
                events = mergeConversationEvents(events, incoming)
                val appended = newMessageEntriesSince(known)
                lastEventAtMillis = newestEventMillis()
                val unread = if (atBottom) 0 else appended
                val followNewest = atBottom && appended > 0 && previousEventCount > 0
                _uiState.update { current ->
                    current.copy(
                        isLoading = false,
                        isLoadingInitial = false,
                        errorMessage = null,
                        newMessageCount = current.newMessageCount + unread,
                        animateEntryId = if (appended > 0) newestEntryId() else current.animateEntryId,
                        scrollToBottomRequests = current.scrollToBottomRequests +
                            if (followNewest) 1 else 0,
                    )
                }
                publish()
            }

            is ApiResult.Failure -> _uiState.update { current ->
                current.copy(
                    isLoading = false,
                    isLoadingInitial = false,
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

    /**
     * The newest page can be entirely tool activity. Walk older pages until three messages are
     * loaded, five pages are fetched, or the server runs out of pages.
     */
    private suspend fun loadInitialEvents(first: ConversationEventPage): InitialLoadResult {
        var merged = ConversationEventPayloadGate.sanitize(first.items).asReversed()
        var nextPageId = first.nextPageId
        var pages = 1
        var messages = merged.count { it.kind == "MessageEvent" }
        while (messages < INITIAL_MIN_MESSAGES &&
            nextPageId != null &&
            pages < INITIAL_PAGE_CAP
        ) {
            when (val older = repository.loadEvents(conversationId, limit = eventsPerPage, pageId = nextPageId)) {
                is ApiResult.Success -> {
                    merged = mergeConversationEvents(
                        merged,
                        ConversationEventPayloadGate.sanitize(older.value.items),
                    )
                    nextPageId = older.value.nextPageId
                    pages++
                    messages = merged.count { it.kind == "MessageEvent" }
                }

                is ApiResult.Failure -> break
            }
        }
        return InitialLoadResult(merged, nextPageId, pages)
    }

    /**
     * The screen calls this when the loaded rows do not fill the viewport. One older page is
     * fetched per call, with a hard cap of eight pages for the whole initial load.
     */
    fun loadMoreForViewport() {
        val state = _uiState.value
        if (state.isLoading || state.isLoadingInitial || !state.hasEarlier) return
        if (initialPagesLoaded >= VIEWPORT_FILL_PAGE_CAP) return
        val cursor = olderPageId ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingInitial = true) }
            when (val result = repository.loadEvents(conversationId, limit = eventsPerPage, pageId = cursor)) {
                is ApiResult.Success -> {
                    val known = events.map { it.id }.toHashSet()
                    val fresh = ConversationEventPayloadGate.sanitize(result.value.items)
                        .asReversed()
                        .filter { it.id !in known }
                    initialPagesLoaded++
                    if (fresh.isEmpty()) {
                        olderPageId = null
                    } else {
                        events = mergeConversationEvents(events, fresh)
                        olderPageId = result.value.nextPageId
                    }
                    _uiState.update { it.copy(isLoadingInitial = false) }
                    publish()
                }

                is ApiResult.Failure -> _uiState.update {
                    it.copy(
                        isLoadingInitial = false,
                        earlierErrorMessage = result.error.toUserMessage(),
                        sessionExpired = it.sessionExpired || result.error.requiresReauthentication(),
                    )
                }
            }
        }
    }

    private data class InitialLoadResult(
        val events: List<ConversationEvent>,
        val nextPageId: String?,
        val pagesLoaded: Int,
    )

    private fun newMessageEntriesSince(knownIds: Set<String>): Int {
        val announcements = knownAnnouncementTexts()
        return events.count { event ->
            event.id !in knownIds && event.kind == "MessageEvent" && event.toChatEntry().let {
                it.kind in MESSAGE_KINDS && !isAnnouncementEntry(it, announcements)
            }
        }
    }

    private fun newestEntryId(): String? =
        reconcileEntries(TimelineBuilder.build(events)).entries.lastOrNull()?.id

    private fun newestEventMillis(): Long? = events.mapNotNull { parseEventInstant(it.timestamp) }
        .maxOrNull()
        ?.toEpochMilli()

    private fun refreshMetadataIfDue() {
        if (metadataPolls % METADATA_POLL_EVERY != 0) {
            metadataPolls++
            return
        }
        metadataPolls++
        viewModelScope.launch {
            when (val result = repository.getConversation(conversationId)) {
                is ApiResult.Success -> {
                    applyMetadata(result.value)
                    publish()
                }

                is ApiResult.Failure -> {
                    if (result.error.requiresReauthentication()) {
                        _uiState.update { it.copy(sessionExpired = true) }
                    }
                }
            }
        }
    }

    private fun applyMetadata(conversation: AppConversation) {
        _uiState.update {
            it.copy(
                title = conversation.title?.takeIf { title -> title.isNotBlank() },
                sandboxStatus = conversation.sandboxStatus,
                executionStatus = conversation.executionStatus,
            )
        }
    }

    private fun totalEntryCount(): Int =
        TimelineBuilder.build(events).size + optimistic.size + attachments.size

    private data class ReconcileResult(
        val entries: List<ChatEntry>,
        val truncationWarning: String?,
    )

    private data class KnownServerText(
        val body: String,
        val truncation: ServerTruncation?,
    )

    /**
     * Reconciles local optimistic rows with the server echo. An echo that is a strict prefix of
     * the sent text keeps the sent text, so the bubble never shrinks after polling. The row is
     * marked as truncated so the UI can show a warning and copy the full text. The longest text
     * is remembered per server event id across polls.
     */
    private fun reconcileEntries(serverEntries: List<ChatEntry>): ReconcileResult {
        val announcements = knownAnnouncementTexts()
        val server = serverEntries.filterNot { isAnnouncementEntry(it, announcements) }.map { entry ->
            val known = longestServerText[entry.id] ?: return@map entry
            if ((entry.body?.length ?: 0) >= known.body.length) {
                longestServerText.remove(entry.id)
                entry.copy(truncation = null)
            } else {
                entry.copy(body = known.body, truncation = known.truncation)
            }
        }.toMutableList()
        val localOnly = ArrayList<ChatEntry>()
        var warning = server.firstNotNullOfOrNull { it.truncation }?.let { truncation ->
            "The server stored ${truncation.storedChars} of ${truncation.fullChars} characters."
        }
        val iterator = optimistic.entries.iterator()
        while (iterator.hasNext()) {
            val local = iterator.next().value
            if (isAnnouncementEntry(local, announcements)) {
                if (local.state == EntryState.SENT) iterator.remove()
                continue
            }
            if (local.state != EntryState.SENT) {
                localOnly += local
                continue
            }
            val text = local.body?.trim().orEmpty()
            if (text.isEmpty()) {
                localOnly += local
                continue
            }

            val exact = server.indexOfLast { it.kind == ChatEntryKind.USER && it.body?.trim() == text }
            if (exact >= 0) {
                iterator.remove()
                continue
            }

            val longer = server.indexOfLast { entry ->
                val body = entry.body?.trim()
                entry.kind == ChatEntryKind.USER && body != null &&
                    body.length > text.length && body.isNotEmpty() && text.startsWith(body)
            }
            if (longer >= 0) {
                iterator.remove()
                continue
            }

            val shorter = server.indexOfLast { entry ->
                val body = entry.body?.trim()
                entry.kind == ChatEntryKind.USER && body != null &&
                    body.isNotEmpty() && body.length < text.length &&
                    body.length >= MIN_TRUNCATION_MATCH && text.startsWith(body)
            }
            if (shorter >= 0) {
                val echo = server[shorter]
                val stored = echo.body?.trim()?.length ?: 0
                val truncation = ServerTruncation(storedChars = stored, fullChars = text.length)
                longestServerText[echo.id] = KnownServerText(body = text, truncation = truncation)
                server[shorter] = echo.copy(body = text, truncation = truncation)
                warning = "The server stored $stored of ${text.length} characters."
                iterator.remove()
                continue
            }

            localOnly += local
        }
        return ReconcileResult(
            orderTimelineEntries(server + localOnly + attachments.values),
            warning,
        )
    }

    private fun publish(isLoadingEarlier: Boolean = _uiState.value.isLoadingEarlier) {
        val windowTruncated = events.size > window || olderPageId != null
        val serverEntries = TimelineBuilder.build(events, windowTruncated = windowTruncated)
        val reconciled = reconcileEntries(serverEntries)
        val all = reconciled.entries
        // Entries are chronological, so takeLast keeps the newest window; pending rows stay last.
        val visible = all.takeLast(window)
        val expandedSteps = _uiState.value.expandedStepIds
        val collapsedSteps = _uiState.value.collapsedStepIds
        val expandedActivity = _uiState.value.expandedActivityIds
        val collapsedActivity = _uiState.value.collapsedActivityIds
        val now = nowMillis()
        val activity = AgentActivityRules.resolve(
            executionStatus = _uiState.value.executionStatus,
            lastEventAtMillis = lastEventAtMillis,
            nowMillis = now,
        )
        val rows = ChatRows.build(
            entries = visible,
            expandedStepIds = expandedSteps,
            collapsedStepIds = collapsedSteps,
            expandedActivityIds = expandedActivity,
            collapsedActivityIds = collapsedActivity,
            agentWorking = activity == AgentActivity.Working,
            zone = zone,
        )
        _uiState.update {
            it.copy(
                entries = visible,
                rows = rows,
                totalEntries = all.size,
                hasEarlier = windowTruncated,
                activity = activity,
                isLoadingEarlier = isLoadingEarlier,
                lastEventAtMillis = lastEventAtMillis,
                truncationWarning = reconciled.truncationWarning,
            )
        }
    }

    @Serializable
    private data class PendingAttachment(
        val fileName: String,
        val sizeBytes: Long,
        val relativePath: String? = null,
        val contentType: String? = null,
        val localUri: String? = null,
    )

    companion object {
        private const val PENDING_ATTACHMENTS_KEY = "pending_attachments"
        const val DEFAULT_POLL_INTERVAL_MILLIS = 2_000L

        /** Client-side guard, not a server limit. Over this the send is refused, never cut. */
        const val MAX_MESSAGE_LENGTH = 20_000
        const val DEFAULT_WINDOW_SIZE = 200
        const val METADATA_POLL_EVERY = 10
        const val INITIAL_MIN_MESSAGES = 3
        const val INITIAL_PAGE_CAP = 5
        const val VIEWPORT_FILL_PAGE_CAP = 8

        /** Short echoes below this length are still shown, but not treated as a truncation match. */
        private const val MIN_TRUNCATION_MATCH = 8
        private val MESSAGE_KINDS = setOf(
            ChatEntryKind.USER,
            ChatEntryKind.ASSISTANT,
            ChatEntryKind.ATTACHMENT,
        )
    }
}
