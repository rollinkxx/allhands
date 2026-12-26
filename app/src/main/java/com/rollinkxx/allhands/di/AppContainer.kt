package com.rollinkxx.allhands.di

import android.content.Context
import com.rollinkxx.allhands.data.api.OpenHandsApi
import com.rollinkxx.allhands.data.api.OpenHandsApiClient
import com.rollinkxx.allhands.data.api.OpenHandsJson
import com.rollinkxx.allhands.data.repository.AuthRepository
import com.rollinkxx.allhands.data.repository.ConversationCreationRepository
import com.rollinkxx.allhands.data.repository.ConversationFilesRepository
import com.rollinkxx.allhands.data.repository.ConversationRepository
import com.rollinkxx.allhands.data.repository.DefaultAuthRepository
import com.rollinkxx.allhands.data.repository.DefaultConversationCreationRepository
import com.rollinkxx.allhands.data.repository.DefaultConversationFilesRepository
import com.rollinkxx.allhands.data.repository.DefaultConversationRepository
import com.rollinkxx.allhands.data.secure.ApiKeyStore
import com.rollinkxx.allhands.data.secure.AndroidKeystoreSecretCipher
import com.rollinkxx.allhands.data.secure.EncryptedApiKeyStore
import com.rollinkxx.allhands.data.secure.SecretCipher
import com.rollinkxx.allhands.data.secure.SharedPreferencesKeyValueStore
import com.rollinkxx.allhands.data.upload.OkHttpAgentServerApi
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl

/** Manual dependency container: one shared OkHttp client and one encrypted key store per process. */
class AppContainer(
    context: Context,
    baseUrl: HttpUrl = OpenHandsApiClient.DEFAULT_BASE_URL.toHttpUrl(),
) {
    private val appContext = context.applicationContext
    private val httpClient = OpenHandsApiClient.defaultHttpClient()
    private val json = OpenHandsJson
    private val secretCipher: SecretCipher = AndroidKeystoreSecretCipher()
    private val keyValueStore = SharedPreferencesKeyValueStore(
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE),
    )
    private val apiKeyStore: ApiKeyStore = EncryptedApiKeyStore(keyValueStore, secretCipher, json)

    private val clientFactory: (String) -> OpenHandsApi = { apiKey ->
        OpenHandsApiClient(apiKey = apiKey, baseUrl = baseUrl, httpClient = httpClient, json = json)
    }

    val authRepository: AuthRepository = DefaultAuthRepository(apiKeyStore, clientFactory)
    val conversationRepository: ConversationRepository =
        DefaultConversationRepository(authRepository, clientFactory)
    val creationRepository: ConversationCreationRepository =
        DefaultConversationCreationRepository(authRepository, clientFactory)
    val filesRepository: ConversationFilesRepository = DefaultConversationFilesRepository(
        authRepository = authRepository,
        clientFactory = clientFactory,
        agentServerApi = OkHttpAgentServerApi(),
    )

    companion object {
        const val PREFS_NAME = "allhands_secure"
    }
}
