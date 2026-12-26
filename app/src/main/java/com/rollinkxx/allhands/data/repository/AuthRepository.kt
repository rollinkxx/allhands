package com.rollinkxx.allhands.data.repository

import com.rollinkxx.allhands.data.api.ApiError
import com.rollinkxx.allhands.data.api.ApiResult
import com.rollinkxx.allhands.data.api.OpenHandsApi
import com.rollinkxx.allhands.data.api.OpenHandsApiClient
import com.rollinkxx.allhands.data.secure.ApiKeyStore
import com.rollinkxx.allhands.data.secure.AuthIdentity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

sealed interface SignInOutcome {
    data class Success(val identity: AuthIdentity) : SignInOutcome
    data class Failure(val error: ApiError) : SignInOutcome
    data object EmptyKey : SignInOutcome
}

/** Owns the API key lifecycle: validate, persist encrypted, expose, and delete on sign out. */
interface AuthRepository {
    fun storedIdentity(): AuthIdentity?
    fun storedApiKey(): String?
    suspend fun signIn(rawApiKey: String): SignInOutcome
    suspend fun signOut()
}

class DefaultAuthRepository(
    private val store: ApiKeyStore,
    private val clientFactory: (String) -> OpenHandsApi = { OpenHandsApiClient(apiKey = it) },
) : AuthRepository {

    override fun storedIdentity(): AuthIdentity? = store.loadIdentity()

    override fun storedApiKey(): String? = store.loadApiKey()

    override suspend fun signIn(rawApiKey: String): SignInOutcome {
        val apiKey = rawApiKey.trim()
        if (apiKey.isEmpty()) return SignInOutcome.EmptyKey

        return when (val result = clientFactory(apiKey).currentUser()) {
            is ApiResult.Success -> {
                val user = result.value
                val identity = AuthIdentity(id = user.id, email = user.email, name = user.name)
                store.save(apiKey, identity)
                SignInOutcome.Success(identity)
            }

            is ApiResult.Failure -> SignInOutcome.Failure(result.error)
        }
    }

    override suspend fun signOut() {
        withContext(Dispatchers.IO) { store.clear() }
    }
}
