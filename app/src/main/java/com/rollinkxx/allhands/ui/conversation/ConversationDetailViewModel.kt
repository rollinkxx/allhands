package com.rollinkxx.allhands.ui.conversation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rollinkxx.allhands.data.api.ApiError
import com.rollinkxx.allhands.data.api.ApiResult
import com.rollinkxx.allhands.data.api.OpenHandsApi
import com.rollinkxx.allhands.data.api.model.AppConversation
import com.rollinkxx.allhands.data.api.model.ConversationEvent
import com.rollinkxx.allhands.data.repository.ConversationFilesRepository
import com.rollinkxx.allhands.data.repository.ConversationRepository
import com.rollinkxx.allhands.data.upload.UploadRejection
import com.rollinkxx.allhands.data.upload.UploadSource
import com.rollinkxx.allhands.data.upload.UploadValidation
import com.rollinkxx.allhands.data.upload.toLocalFailure
import com.rollinkxx.allhands.ui.requiresReauthentication
import com.rollinkxx.allhands.ui.toUserMessage
import java.time.Instant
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
    val title: String? = null,
    val sandboxStatus: String? = null,
    val executionStatus: String? = null,
    val entries: List<ChatEntry> = emptyList(),
    val rows: List<ChatRow> = emptyList(),
    val totalEntries: Int = 0,
    val windowSize: Int = ConversationDetailViewModel.DEFAULT_WINDOW_SIZE,
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val isSending: Boolean = false,
    val sendErrorMessage: String? = null,
    val isUploading: Boolean = false,
    val uploadMessage: String? = null,
    val uploadErrorMessage: String? = null,
    val sessionExpired: Boolean = false,
    val activity: AgentActivity = AgentActivity.Waiting,
    val hasEarlier: Boolean = false,
    val isLoadingEarlier: Boolean = false,
    val earlierErrorMessage: String? = null,
    val newMessageCount: Int = 0,
    val scrollToBottomRequests: Int = 0,
    val expandedGroupIds: Set<String> = emptySet(),
    val expandedToolIds: Set<String> = emptySet(),
    val animateEntryId: String? = null,
    val lastEventAtMillis: Long? = null,
    val sendSequence: Int = 0,
    val lastSentText: String? = null,
    val lastSendSucceeded: Boolean = false,
    val truncationWarning: String? = null,
)

class ConversationDetailViewModel(
    conversationId: String,
    private val repository: ConversationRepository,
    private val filesRepository: ConversationFilesRepository,
    private val pollIntervalMillis: Long = DEFAULT_POLL_INTERVAL_MILLIS,
    private val eventsPerPage: Int = OpenHandsApi.DEFAULT_LIMIT,
    private val windowStep: Int = DEFAULT_WINDOW_SIZE,
    private val nowMillis: () -> Long = { System.currentTimeMillis() },
    private val zone: java.time.ZoneId = java.time.ZoneId.systemDefault(),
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
    private val announcementPathByEntryId = HashMap<String, String>()
    private val announcedUploadPaths = HashSet<String>()
    private val longestServerText = HashMap<String, KnownServerText>()
    private var olderPageId: String? = null
    private var window = windowStep
    private var metadataPolls = 0
    private var localId = 0
    private var pollJob: Job? = null
    private var atBottom = true
    private var lastEventAtMillis: Long? = null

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

    fun toggleToolGroup(groupId: String) {
        _uiState.update { current ->
            val expanded = if (groupId in current.expandedGroupIds) {
                current.expandedGroupIds - groupId
            } else {
                current.expandedGroupIds + groupId
            }
            current.copy(expandedGroupIds = expanded)
        }
        publish()
    }

    fun toggleTool(entryId: String) {
        _uiState.update { current ->
            val expanded = if (entryId in current.expandedToolIds) {
                current.expandedToolIds - entryId
            } else {
                current.expandedToolIds + entryId
            }
            current.copy(expandedToolIds = expanded)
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
                        _uiState.update {
                            it.copy(
                                uploadErrorMessage = "Uploaded to workspace, but the message to the " +
                                    "agent failed: ${result.error.toUserMessage()}",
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
    }

    /** Uploads add their own chat row so the result is visible in the transcript. */
    fun uploadFile(source: UploadSource) {
        if (_uiState.value.isUploading) return
        val entryId = "local-upload-${localId++}"
        attachmentSources[entryId] = source
        UploadValidation.destinationPath(source.fileName)?.let { attachmentIdByPath[it] = entryId }
        attachments[entryId] = attachmentEntry(entryId, source, EntryState.UPLOADING, null)
        _uiState.update {
            it.copy(
                isUploading = true,
                uploadMessage = null,
                uploadErrorMessage = null,
                scrollToBottomRequests = it.scrollToBottomRequests + if (atBottom) 1 else 0,
            )
        }
        publish()
        dispatchUpload(entryId)
    }

    fun retryUpload(entryId: String) {
        val source = attachmentSources[entryId]
        val entry = attachments[entryId]
        if (source == null || entry == null || entry.state == EntryState.UPLOADING) return
        attachments[entryId] = entry.copy(state = EntryState.UPLOADING, failureMessage = null)
        _uiState.update { it.copy(isUploading = true, uploadErrorMessage = null) }
        publish()
        dispatchUpload(entryId)
    }

    private fun dispatchUpload(entryId: String) {
        val source = attachmentSources[entryId] ?: return
        viewModelScope.launch {
            when (val result = filesRepository.uploadFile(conversationId, source)) {
                is ApiResult.Success -> {
                    attachments[entryId]?.let {
                        attachments[entryId] = it.copy(state = EntryState.UPLOADED, failureMessage = null)
                    }
                    _uiState.update {
                        it.copy(
                            isUploading = false,
                            uploadMessage = "Uploaded to workspace.",
                            uploadErrorMessage = null,
                        )
                    }
                    publish()
                    UploadValidation.destinationPath(source.fileName)?.let { announceUploadedFile(it) }
                }

                is ApiResult.Failure -> {
                    attachments[entryId]?.let {
                        attachments[entryId] = it.copy(
                            state = EntryState.FAILED,
                            failureMessage = result.error.toUserMessage(),
                        )
                    }
                    _uiState.update {
                        it.copy(
                            isUploading = false,
                            uploadMessage = null,
                            uploadErrorMessage = result.error.toUserMessage(),
                            sessionExpired = it.sessionExpired || result.error.requiresReauthentication(),
                        )
                    }
                }
            }
            publish()
        }
    }

    /**
     * A successful upload alone does not tell the agent about the file. Send one visible user
     * message per relative path; retries of that message never re-upload the file.
     */
    private fun announceUploadedFile(relativePath: String) {
        val announcement = "I attached a file: $relativePath"
        if (!announcedUploadPaths.add(relativePath)) return
        if (hasUserMessage(announcement)) return

        val entryId = "local-announcement-${localId++}"
        announcementPathByEntryId[entryId] = relativePath
        optimistic[entryId] = ChatEntry(
            id = entryId,
            kind = ChatEntryKind.USER,
            label = "You",
            body = announcement,
            timestamp = Instant.ofEpochMilli(nowMillis()).toString(),
            sender = ChatSender.USER,
            state = EntryState.PENDING,
        )
        _uiState.update {
            it.copy(scrollToBottomRequests = it.scrollToBottomRequests + if (atBottom) 1 else 0)
        }
        publish()
        dispatchSend(entryId, updateComposer = false)
    }

    private fun hasUserMessage(text: String): Boolean =
        events.any { event ->
            event.toChatEntry().let { it.kind == ChatEntryKind.USER && it.body?.trim() == text }
        } || optimistic.values.any { it.kind == ChatEntryKind.USER && it.body?.trim() == text }

    /** Reports a file that was rejected before any upload started (size, name, readability). */
    fun reportUploadProblem(rejection: UploadRejection) {
        _uiState.update {
            it.copy(
                isUploading = false,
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
                    val fresh = result.value.items.asReversed().filter { it.id !in known }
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
        attachment = AttachmentInfo(source.fileName, source.lengthBytes),
        failureMessage = failure,
    )

    private suspend fun refreshEvents(showLoading: Boolean) {
        if (showLoading) _uiState.update { it.copy(isLoading = true, errorMessage = null) }
        refreshMetadataIfDue()
        when (val result = repository.loadEvents(conversationId, limit = eventsPerPage)) {
            is ApiResult.Success -> {
                val known = events.map { it.id }.toHashSet()
                val previousEventCount = events.size
                // Server pages are newest first; reverse before merging into display order.
                events = mergeConversationEvents(events, result.value.items.asReversed())
                if (olderPageId == null && previousEventCount == 0) {
                    olderPageId = result.value.nextPageId
                }
                val appended = newMessageEntriesSince(known)
                lastEventAtMillis = newestEventMillis()
                val unread = if (atBottom) 0 else appended
                val followNewest = atBottom && appended > 0 && previousEventCount > 0
                _uiState.update { current ->
                    current.copy(
                        isLoading = false,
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

    private fun newMessageEntriesSince(knownIds: Set<String>): Int =
        events.count { event ->
            event.id !in knownIds && event.toChatEntry().kind in MESSAGE_KINDS
        }

    private fun newestEntryId(): String? =
        reconcileEntries(events.toChatEntries()).entries.lastOrNull()?.id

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
        events.size + optimistic.size + attachments.size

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
        val server = serverEntries.map { entry ->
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
        return ReconcileResult(server + localOnly + attachments.values, warning)
    }

    private fun publish(isLoadingEarlier: Boolean = _uiState.value.isLoadingEarlier) {
        val serverEntries = events.toChatEntries()
        val reconciled = reconcileEntries(serverEntries)
        val all = reconciled.entries
        // Entries are chronological, so takeLast keeps the newest window; pending rows stay last.
        val visible = all.takeLast(window)
        val expandedGroups = _uiState.value.expandedGroupIds
        val expandedTools = _uiState.value.expandedToolIds
        val rows = ChatRows.build(visible, expandedGroups, expandedTools, zone)
        val now = nowMillis()
        val activity = AgentActivityRules.resolve(
            executionStatus = _uiState.value.executionStatus,
            lastEventAtMillis = lastEventAtMillis,
            nowMillis = now,
        )
        _uiState.update {
            it.copy(
                entries = visible,
                rows = rows,
                totalEntries = all.size,
                hasEarlier = all.size > window || olderPageId != null,
                activity = activity,
                isLoadingEarlier = isLoadingEarlier,
                lastEventAtMillis = lastEventAtMillis,
                truncationWarning = reconciled.truncationWarning,
            )
        }
    }

    companion object {
        const val DEFAULT_POLL_INTERVAL_MILLIS = 2_000L

        /** Client-side guard, not a server limit. Over this the send is refused, never cut. */
        const val MAX_MESSAGE_LENGTH = 20_000
        const val DEFAULT_WINDOW_SIZE = 200
        const val METADATA_POLL_EVERY = 10

        /** Short echoes below this length are still shown, but not treated as a truncation match. */
        private const val MIN_TRUNCATION_MATCH = 8
        private val MESSAGE_KINDS = setOf(
            ChatEntryKind.USER,
            ChatEntryKind.ASSISTANT,
            ChatEntryKind.ATTACHMENT,
        )
    }
}
