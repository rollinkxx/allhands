package com.rollinkxx.allhands.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.rollinkxx.allhands.data.local.ApiKeyStore
import com.rollinkxx.allhands.data.openhands.ConversationDto
import com.rollinkxx.allhands.data.openhands.ConversationEvent
import com.rollinkxx.allhands.data.openhands.OpenHandsApi
import com.rollinkxx.allhands.data.openhands.OpenHandsApiException
import com.rollinkxx.allhands.data.openhands.StartTask
import com.rollinkxx.allhands.data.repository.ApiKeyRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun OpenHandsApp() {
    val context = LocalContext.current
    val keyStore = remember(context) { ApiKeyStore(context) }
    val api = remember(keyStore) { OpenHandsApi(keyStore) }
    val apiKeyRepository = remember(keyStore, api) { ApiKeyRepository(keyStore, api) }
    val hasKey by keyStore.hasApiKey.collectAsState(initial = false)
    val scope = rememberCoroutineScope()

    var keyText by remember { mutableStateOf("") }
    var searchText by rememberSaveable { mutableStateOf("") }
    var initialTask by rememberSaveable { mutableStateOf("") }
    var repository by rememberSaveable { mutableStateOf("") }
    var branch by rememberSaveable { mutableStateOf("") }
    var message by rememberSaveable { mutableStateOf("") }
    var conversations by remember { mutableStateOf<List<ConversationDto>>(emptyList()) }
    var selected by remember { mutableStateOf<ConversationDto?>(null) }
    var events by remember { mutableStateOf<List<ConversationEvent>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val conversation = selected
            if (conversation == null || conversation.conversationUrl.isNullOrBlank() || conversation.sessionApiKey.isNullOrBlank()) {
                status = "Conversation belum menyediakan akses workspace untuk upload."
            } else {
                busy = true
                scope.launch {
                    status = try {
                        val path = api.uploadFile(
                            context.contentResolver,
                            uri,
                            conversation.id,
                            conversation.conversationUrl,
                            conversation.sessionApiKey,
                        )
                        "Berkas berhasil diunggah ke $path"
                    } catch (error: Exception) {
                        safeMessage(error)
                    } finally {
                        busy = false
                    }
                }
            }
        }
    }

    LaunchedEffect(hasKey) {
        if (hasKey) {
            busy = true
            try {
                conversations = api.searchConversations().items
                status = "${conversations.size} percakapan dimuat."
            } catch (error: Exception) {
                status = safeMessage(error)
            } finally {
                busy = false
            }
        }
    }

    LaunchedEffect(selected?.id, selected?.sandboxStatus, selected?.executionStatus) {
        val conversationId = selected?.id ?: return@LaunchedEffect
        while (true) {
            try {
                events = api.searchEvents(conversationId)
            } catch (error: Exception) {
                status = safeMessage(error)
            }
            delay(8_000)
        }
    }

    Scaffold { padding ->
        Surface(
            modifier = Modifier.fillMaxSize().padding(padding),
            color = MaterialTheme.colorScheme.background,
        ) {
            if (!hasKey) {
                ApiKeyOnboarding(
                    apiKey = keyText,
                    busy = busy,
                    status = status,
                    onApiKeyChange = { keyText = it },
                    onConnect = {
                        busy = true
                        status = "Memvalidasi API key dengan OpenHands Cloud…"
                        scope.launch {
                            try {
                                apiKeyRepository.saveAndValidate(keyText).getOrThrow()
                                keyText = ""
                                status = "API key tersimpan terenkripsi dan valid."
                            } catch (error: Exception) {
                                status = safeMessage(error)
                            } finally {
                                busy = false
                            }
                        }
                    },
                )
            } else {
                if (selected == null) {
                    ConversationList(
                        conversations = conversations,
                        searchText = searchText,
                        status = status,
                        busy = busy,
                        onSearchChange = { searchText = it },
                        onSearch = {
                            busy = true
                            scope.launch {
                                try {
                                    conversations = api.searchConversations(searchText).items
                                    status = "Hasil pencarian diperbarui."
                                } catch (error: Exception) { status = safeMessage(error) }
                                finally { busy = false }
                            }
                        },
                        onCreate = {
                            if (initialTask.isBlank()) {
                                status = "Tulis instruksi untuk conversation baru."
                            } else {
                                busy = true
                                scope.launch {
                                    try {
                                        val task = api.startConversation(initialTask, repository, branch)
                                        status = "Task ${task.id}: ${task.status ?: "dimulai"}"
                                        var resolvedConversationId = task.appConversationId
                                        for (attempt in 0 until 12) {
                                            if (!resolvedConversationId.isNullOrBlank()) break
                                            delay(2_000)
                                            val updated = api.getStartTask(task.id)
                                            if (!updated.appConversationId.isNullOrBlank()) {
                                                resolvedConversationId = updated.appConversationId
                                                status = "Conversation siap: ${updated.appConversationId}"
                                                conversations = api.searchConversations().items
                                                break
                                            }
                                            status = "Menyiapkan conversation: ${updated.status ?: "menunggu"}"
                                            if (updated.status in setOf("ERROR", "FAILED")) break
                                        }
                                        conversations = api.searchConversations().items
                                    } catch (error: Exception) { status = safeMessage(error) }
                                    finally { busy = false }
                                }
                            }
                        },
                        initialTask = initialTask,
                        repository = repository,
                        branch = branch,
                        onInitialTaskChange = { initialTask = it },
                        onRepositoryChange = { repository = it },
                        onBranchChange = { branch = it },
                        onRefresh = {
                            busy = true
                            scope.launch {
                                try { conversations = api.searchConversations(searchText).items; status = "Daftar diperbarui." }
                                catch (error: Exception) { status = safeMessage(error) }
                                finally { busy = false }
                            }
                        },
                        onSelect = { conversation ->
                            busy = true
                            scope.launch {
                                try {
                                    selected = api.getConversation(conversation.id)
                                    events = api.searchEvents(conversation.id)
                                    status = "Percakapan dibuka."
                                } catch (error: Exception) { status = safeMessage(error) }
                                finally { busy = false }
                            }
                        },
                        onSignOut = {
                            scope.launch {
                                apiKeyRepository.clear()
                                conversations = emptyList()
                                selected = null
                                events = emptyList()
                                status = "API key dihapus dari perangkat."
                            }
                        },
                    )
                } else {
                    ChatScreen(
                        conversation = selected!!,
                        events = events,
                        message = message,
                        busy = busy,
                        status = status,
                        onMessageChange = { message = it },
                        onBack = {
                            selected = null
                            events = emptyList()
                            scope.launch { conversations = api.searchConversations(searchText).items }
                        },
                        onSend = {
                            val text = message.trim()
                            if (text.isNotEmpty()) {
                                busy = true
                                scope.launch {
                                    try {
                                        val response = api.sendMessage(selected!!.id, text)
                                        status = if (response.success) "Pesan terkirim." else "Pesan belum diterima."
                                        message = ""
                                        events = api.searchEvents(selected!!.id)
                                    } catch (error: Exception) { status = safeMessage(error) }
                                    finally { busy = false }
                                }
                            }
                        },
                        onUpload = { filePicker.launch(arrayOf("*/*")) },
                        onRefresh = {
                            busy = true
                            scope.launch {
                                try { events = api.searchEvents(selected!!.id); status = "Aktivitas diperbarui." }
                                catch (error: Exception) { status = safeMessage(error) }
                                finally { busy = false }
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun ApiKeyOnboarding(
    apiKey: String,
    busy: Boolean,
    status: String,
    onApiKeyChange: (String) -> Unit,
    onConnect: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("OpenHands Mobile", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.testTag("openhands-home-title"))
        Text("Masuk menggunakan API key OpenHands Cloud Anda. Key dienkripsi dengan Android Keystore dan hanya dikirim ke app.all-hands.dev.")
        OutlinedTextField(
            value = apiKey,
            onValueChange = onApiKeyChange,
            modifier = Modifier.fillMaxWidth().testTag("api-key-field"),
            label = { Text("OpenHands Cloud API key") },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
        )
        Button(onClick = onConnect, enabled = !busy && apiKey.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
            Text(if (busy) "Menghubungkan…" else "Simpan & hubungkan")
        }
        StatusText(status)
    }
}

@Composable
private fun ConversationList(
    conversations: List<ConversationDto>, searchText: String, status: String, busy: Boolean,
    onSearchChange: (String) -> Unit, onSearch: () -> Unit, onCreate: () -> Unit,
    initialTask: String, repository: String, branch: String,
    onInitialTaskChange: (String) -> Unit, onRepositoryChange: (String) -> Unit, onBranchChange: (String) -> Unit,
    onRefresh: () -> Unit, onSelect: (ConversationDto) -> Unit, onSignOut: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 16.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("OpenHands", style = MaterialTheme.typography.headlineSmall)
            OutlinedButton(onClick = onSignOut) { Text("Keluar") }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(searchText, onSearchChange, modifier = Modifier.weight(1f), label = { Text("Cari percakapan") }, singleLine = true)
            Button(onClick = onSearch, enabled = !busy) { Text("Cari") }
            OutlinedButton(onClick = onRefresh, enabled = !busy) { Text("↻") }
        }
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(initialTask, onInitialTaskChange, modifier = Modifier.fillMaxWidth(), label = { Text("Instruksi untuk tugas baru") }, minLines = 2)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(repository, onRepositoryChange, modifier = Modifier.weight(1f), label = { Text("Repositori (opsional)") }, singleLine = true)
            OutlinedTextField(branch, onBranchChange, modifier = Modifier.weight(1f), label = { Text("Branch") }, singleLine = true)
        }
        Button(onClick = onCreate, enabled = !busy && initialTask.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
            Text("Mulai conversation")
        }
        StatusText(status)
        if (busy) CircularProgressIndicator()
        Text("Percakapan", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(vertical = 8.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(conversations, key = { it.id }) { conversation ->
                Card(modifier = Modifier.fillMaxWidth().clickable { onSelect(conversation) }) {
                    Column(Modifier.padding(14.dp)) {
                        Text(conversation.title ?: "Conversation ${conversation.id.take(8)}", style = MaterialTheme.typography.titleMedium)
                        Text(listOfNotNull(conversation.selectedRepository, conversation.sandboxStatus, conversation.executionStatus).joinToString(" • "))
                        Text(conversation.updatedAt.orEmpty(), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatScreen(
    conversation: ConversationDto, events: List<ConversationEvent>, message: String, busy: Boolean, status: String,
    onMessageChange: (String) -> Unit, onBack: () -> Unit, onSend: () -> Unit, onUpload: () -> Unit, onRefresh: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            OutlinedButton(onClick = onBack) { Text("← Kembali") }
            OutlinedButton(onClick = onRefresh, enabled = !busy) { Text("Refresh") }
        }
        Text(conversation.title ?: "Conversation ${conversation.id.take(8)}", style = MaterialTheme.typography.headlineSmall)
        Text("${conversation.sandboxStatus ?: "status tidak diketahui"} • ${conversation.executionStatus ?: "menunggu"}")
        StatusText(status)
        Divider(Modifier.padding(vertical = 8.dp))
        Text("Aktivitas", style = MaterialTheme.typography.titleLarge)
        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(events, key = { "${it.timestamp}-${it.kind}-${it.summary.hashCode()}" }) { event ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text(event.kind, style = MaterialTheme.typography.labelLarge)
                        if (event.timestamp.isNotBlank()) Text(event.timestamp, style = MaterialTheme.typography.bodySmall)
                        Text(event.summary)
                    }
                }
            }
        }
        OutlinedTextField(message, onMessageChange, modifier = Modifier.fillMaxWidth(), label = { Text("Pesan") }, minLines = 2)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onUpload, enabled = !busy && !conversation.conversationUrl.isNullOrBlank() && !conversation.sessionApiKey.isNullOrBlank()) {
                Text("Lampirkan berkas")
            }
            Button(onClick = onSend, enabled = !busy && message.isNotBlank(), modifier = Modifier.weight(1f)) {
                Text(if (busy) "Mengirim…" else "Kirim")
            }
        }
    }
}

@Composable
private fun StatusText(text: String) {
    if (text.isNotBlank()) Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
}

private fun safeMessage(error: Throwable): String = when (error) {
    OpenHandsApiException.MissingCredentials -> error.message ?: "Masukkan API key terlebih dahulu."
    OpenHandsApiException.InvalidApiKey -> error.message ?: "API key tidak valid."
    OpenHandsApiException.UnsafeAgentUrl -> error.message ?: "URL Agent Server ditolak demi keamanan."
    OpenHandsApiException.UploadTooLarge -> error.message ?: "Berkas terlalu besar."
    OpenHandsApiException.InvalidWorkspacePath -> error.message ?: "Path workspace tidak valid."
    is OpenHandsApiException.Http -> when (error.statusCode) {
        401, 403 -> "Akses ditolak OpenHands (HTTP ${error.statusCode}). Periksa API key atau izin akun."
        404 -> "Conversation atau berkas tidak ditemukan."
        409 -> "Sandbox belum siap. Coba lagi setelah status berjalan."
        410 -> "Conversation ini sudah diarsipkan."
        413 -> "Server menolak berkas karena terlalu besar."
        429 -> "Batas permintaan tercapai. Tunggu sebentar lalu coba lagi."
        else -> "Permintaan OpenHands gagal (HTTP ${error.statusCode})."
    }
    else -> error.message?.takeIf { it.isNotBlank() } ?: "Terjadi kesalahan jaringan. Coba lagi."
}
