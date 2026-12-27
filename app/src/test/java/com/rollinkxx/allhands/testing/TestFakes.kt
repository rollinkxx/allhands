package com.rollinkxx.allhands.testing

import com.rollinkxx.allhands.data.api.ApiResult
import com.rollinkxx.allhands.data.api.OpenHandsApi
import com.rollinkxx.allhands.data.api.model.AppConversation
import com.rollinkxx.allhands.data.api.model.AppConversationPage
import com.rollinkxx.allhands.data.api.model.AppConversationStartTask
import com.rollinkxx.allhands.data.api.model.ConversationEvent
import com.rollinkxx.allhands.data.api.model.ConversationEventPage
import com.rollinkxx.allhands.data.api.model.LlmMessage
import com.rollinkxx.allhands.data.api.model.MessageContentPart
import com.rollinkxx.allhands.data.api.model.Observation
import com.rollinkxx.allhands.data.api.model.StartConversationRequest
import com.rollinkxx.allhands.data.api.model.User
import com.rollinkxx.allhands.data.repository.AuthRepository
import com.rollinkxx.allhands.data.repository.ConversationCreationRepository
import com.rollinkxx.allhands.data.repository.ConversationFilesRepository
import com.rollinkxx.allhands.data.repository.ConversationRepository
import com.rollinkxx.allhands.data.repository.SignInOutcome
import com.rollinkxx.allhands.data.repository.StartConversationInput
import com.rollinkxx.allhands.data.secure.ApiKeyStore
import com.rollinkxx.allhands.data.secure.AuthIdentity
import com.rollinkxx.allhands.data.secure.KeyValueStore
import com.rollinkxx.allhands.data.secure.SecretCipher
import com.rollinkxx.allhands.data.upload.AgentServerApi
import com.rollinkxx.allhands.data.upload.UploadOutcome
import com.rollinkxx.allhands.data.upload.UploadPhase
import com.rollinkxx.allhands.data.upload.UploadProgress
import com.rollinkxx.allhands.data.upload.AgentServerEndpoint
import com.rollinkxx.allhands.data.upload.UploadSource
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** JVM AES-GCM cipher so storage logic can be exercised without an Android device. */
class JvmAesGcmSecretCipher : SecretCipher {
    private var key: SecretKey? = null

    private fun key(): SecretKey = key ?: KeyGenerator.getInstance("AES")
        .apply { init(256) }
        .generateKey()
        .also { key = it }

    override fun encrypt(plaintext: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        return cipher.iv + cipher.doFinal(plaintext)
    }

    override fun decrypt(payload: ByteArray): ByteArray {
        val iv = payload.copyOfRange(0, IV_SIZE)
        val ciphertext = payload.copyOfRange(IV_SIZE, payload.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
        return cipher.doFinal(ciphertext)
    }

    override fun reset() {
        key = null
    }

    private companion object {
        const val IV_SIZE = 12
    }
}

class InMemoryKeyValueStore : KeyValueStore {
    val values = mutableMapOf<String, String>()

    override fun getString(key: String): String? = values[key]

    override fun putString(key: String, value: String) {
        values[key] = value
    }

    override fun remove(key: String) {
        values.remove(key)
    }

    override fun clear() {
        values.clear()
    }
}

class FakeApiKeyStore : ApiKeyStore {
    var apiKey: String? = null
    var identity: AuthIdentity? = null
    var cleared = false

    override fun save(apiKey: String, identity: AuthIdentity) {
        this.apiKey = apiKey
        this.identity = identity
    }

    override fun loadApiKey(): String? = apiKey

    override fun loadIdentity(): AuthIdentity? = identity

    override fun clear() {
        apiKey = null
        identity = null
        cleared = true
    }
}

class FakeAuthRepository(var apiKey: String? = null) : AuthRepository {
    override fun storedIdentity(): AuthIdentity? = null
    override fun storedApiKey(): String? = apiKey
    override suspend fun signIn(rawApiKey: String): SignInOutcome = SignInOutcome.EmptyKey
    override suspend fun signOut() {
        apiKey = null
    }
}

data class SearchCall(
    val titleQuery: String?,
    val pageId: String?,
    val limit: Int,
    val updatedAfter: String? = null,
)

class FakeOpenHandsApi : OpenHandsApi {
    var userResult: ApiResult<User> = ApiResult.Success(User(id = "user_1", email = "dev@example.com"))
    var searchResult: ApiResult<AppConversationPage> = ApiResult.Success(AppConversationPage())
    var eventsResult: ApiResult<ConversationEventPage> = ApiResult.Success(ConversationEventPage())
    var sendResult: ApiResult<Unit> = ApiResult.Success(Unit)
    var conversationsResult: ApiResult<List<AppConversation>> = ApiResult.Success(emptyList())
    var startResult: ApiResult<AppConversationStartTask> =
        ApiResult.Success(AppConversationStartTask(id = "task_1", status = "WORKING"))
    var startTasksHandler: suspend (List<String>) -> ApiResult<List<AppConversationStartTask>> =
        { ApiResult.Success(emptyList()) }

    val searchCalls = mutableListOf<SearchCall>()
    val sendCalls = mutableListOf<Pair<String, String>>()
    val startCalls = mutableListOf<StartConversationRequest>()
    val startTaskCalls = mutableListOf<List<String>>()

    override suspend fun currentUser(): ApiResult<User> = userResult

    override suspend fun searchAppConversations(
        limit: Int,
        pageId: String?,
        titleQuery: String?,
        updatedAfter: String?,
    ): ApiResult<AppConversationPage> {
        searchCalls += SearchCall(titleQuery, pageId, limit, updatedAfter)
        return searchResult
    }

    override suspend fun getAppConversations(ids: List<String>): ApiResult<List<AppConversation>> =
        conversationsResult

    override suspend fun searchConversationEvents(
        conversationId: String,
        limit: Int,
        pageId: String?,
    ): ApiResult<ConversationEventPage> = eventsResult

    override suspend fun sendMessage(conversationId: String, text: String): ApiResult<Unit> {
        sendCalls += conversationId to text
        return sendResult
    }

    override suspend fun startAppConversation(
        request: StartConversationRequest,
    ): ApiResult<AppConversationStartTask> {
        startCalls += request
        return startResult
    }

    override suspend fun getStartTasks(ids: List<String>): ApiResult<List<AppConversationStartTask>> {
        startTaskCalls += ids
        return startTasksHandler(ids)
    }

    override suspend fun deleteAppConversation(conversationId: String): ApiResult<Unit> =
        ApiResult.Success(Unit)

    override suspend fun renameAppConversation(conversationId: String, title: String): ApiResult<Unit> =
        ApiResult.Success(Unit)
}

class FakeConversationRepository : ConversationRepository {
    var searchHandler: suspend (String?, String?, Int, String?) -> ApiResult<AppConversationPage> =
        { _, _, _, _ -> ApiResult.Success(AppConversationPage()) }
    var eventsHandler: suspend (String, Int) -> ApiResult<ConversationEventPage> =
        { _, _ -> ApiResult.Success(ConversationEventPage()) }
    var sendHandler: suspend (String, String) -> ApiResult<Unit> = { _, _ -> ApiResult.Success(Unit) }
    var conversationHandler: suspend (String) -> ApiResult<AppConversation> =
        { id -> ApiResult.Success(conversation(id)) }

    val searchCalls = mutableListOf<SearchCall>()
    val eventCalls = mutableListOf<Pair<String, Int>>()
    val eventPageCalls = mutableListOf<String?>()
    val sendCalls = mutableListOf<Pair<String, String>>()
    val conversationCalls = mutableListOf<String>()

    override suspend fun searchConversations(
        titleQuery: String?,
        pageId: String?,
        limit: Int,
        updatedAfter: String?,
    ): ApiResult<AppConversationPage> {
        searchCalls += SearchCall(titleQuery, pageId, limit, updatedAfter)
        return searchHandler(titleQuery, pageId, limit, updatedAfter)
    }

    override suspend fun loadEvents(
        conversationId: String,
        limit: Int,
        pageId: String?,
    ): ApiResult<ConversationEventPage> {
        eventCalls += conversationId to limit
        eventPageCalls += pageId
        return eventsHandler(conversationId, limit)
    }

    override suspend fun getConversation(conversationId: String): ApiResult<AppConversation> {
        conversationCalls += conversationId
        return conversationHandler(conversationId)
    }

    override suspend fun sendMessage(conversationId: String, text: String): ApiResult<Unit> {
        sendCalls += conversationId to text
        return sendHandler(conversationId, text)
    }

    override suspend fun deleteConversation(conversationId: String): ApiResult<Unit> =
        ApiResult.Success(Unit)

    override suspend fun renameConversation(conversationId: String, title: String): ApiResult<Unit> =
        ApiResult.Success(Unit)
}

fun conversation(id: String, title: String? = "Conversation $id") = AppConversation(
    id = id,
    title = title,
    selectedRepository = "rollinkxx/allhands",
    selectedBranch = "feat/android-greenfield",
    sandboxStatus = "RUNNING",
    executionStatus = "idle",
    updatedAt = "2026-12-26T10:00:00Z",
)

fun messageEvent(id: String, role: String, text: String, timestamp: String) = ConversationEvent(
    id = id,
    kind = "MessageEvent",
    source = if (role == "user") "user" else "agent",
    timestamp = timestamp,
    llmMessage = LlmMessage(role = role, content = listOf(MessageContentPart("text", text))),
)

fun observationEvent(id: String, text: String, timestamp: String) = ConversationEvent(
    id = id,
    kind = "ObservationEvent",
    source = "environment",
    timestamp = timestamp,
    toolName = "terminal",
    observation = Observation(content = listOf(MessageContentPart("text", text))),
)

class FakeConversationCreationRepository : ConversationCreationRepository {
    var startHandler: suspend (StartConversationInput) -> ApiResult<AppConversationStartTask> =
        { ApiResult.Success(AppConversationStartTask(id = "task_1", status = "WORKING")) }
    var startTaskHandler: suspend (String) -> ApiResult<AppConversationStartTask?> =
        { ApiResult.Success(null) }

    val startCalls = mutableListOf<StartConversationInput>()
    val startTaskCalls = mutableListOf<String>()

    override suspend fun startConversation(
        input: StartConversationInput,
    ): ApiResult<AppConversationStartTask> {
        startCalls += input
        return startHandler(input)
    }

    override suspend fun startTask(startTaskId: String): ApiResult<AppConversationStartTask?> {
        startTaskCalls += startTaskId
        return startTaskHandler(startTaskId)
    }
}

class FakeConversationFilesRepository : ConversationFilesRepository {
    var uploadHandler: suspend (String, UploadSource) -> ApiResult<UploadOutcome> =
        { _, _ -> ApiResult.Success(UploadOutcome(verified = true)) }
    var progressDuringUpload: ((UploadProgress) -> Unit) -> Unit = {}

    val uploadCalls = mutableListOf<Pair<String, UploadSource>>()

    override suspend fun uploadFile(
        conversationId: String,
        source: UploadSource,
        onProgress: (UploadProgress) -> Unit,
    ): ApiResult<UploadOutcome> {
        uploadCalls += conversationId to source
        progressDuringUpload(onProgress)
        return uploadHandler(conversationId, source)
    }

    override suspend fun downloadFile(conversationId: String, relativePath: String): ApiResult<ByteArray> =
        ApiResult.Success(ByteArray(0))
}

data class AgentUploadCall(
    val workspaceAbsolutePath: String,
    val source: UploadSource,
)

class FakeAgentServerApi(
    var workspaceResult: ApiResult<String> = ApiResult.Success("/workspace/project/allhands"),
    var uploadResult: ApiResult<UploadOutcome> = ApiResult.Success(UploadOutcome(verified = true)),
) : AgentServerApi {

    val workspaceCalls = mutableListOf<Pair<AgentServerEndpoint, String>>()
    val uploadCalls = mutableListOf<AgentUploadCall>()

    override suspend fun workspaceDirectory(
        endpoint: AgentServerEndpoint,
        sessionApiKey: String,
    ): ApiResult<String> {
        workspaceCalls += endpoint to sessionApiKey
        return workspaceResult
    }

    override suspend fun uploadFile(
        endpoint: AgentServerEndpoint,
        sessionApiKey: String,
        absolutePath: String,
        source: UploadSource,
        onProgress: (UploadProgress) -> Unit,
    ): ApiResult<UploadOutcome> {
        uploadCalls += AgentUploadCall(absolutePath, source)
        onProgress(UploadProgress(UploadPhase.UPLOADING, source.lengthBytes, source.lengthBytes))
        onProgress(UploadProgress(UploadPhase.VERIFYING, source.lengthBytes, source.lengthBytes))
        return uploadResult
    }

    override suspend fun downloadFile(
        endpoint: AgentServerEndpoint,
        sessionApiKey: String,
        absolutePath: String,
    ): ApiResult<ByteArray> = ApiResult.Success(ByteArray(0))
}
