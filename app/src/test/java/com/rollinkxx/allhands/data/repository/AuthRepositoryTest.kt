package com.rollinkxx.allhands.data.repository

import com.rollinkxx.allhands.data.api.ApiError
import com.rollinkxx.allhands.data.api.ApiResult
import com.rollinkxx.allhands.data.api.model.User
import com.rollinkxx.allhands.data.secure.AuthIdentity
import com.rollinkxx.allhands.testing.FakeApiKeyStore
import com.rollinkxx.allhands.testing.FakeOpenHandsApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthRepositoryTest {

    private val api = FakeOpenHandsApi()
    private val store = FakeApiKeyStore()
    private val repository = DefaultAuthRepository(store) { api }

    @Test
    fun `successful sign in validates the key and stores the identity`() = runTest {
        api.userResult = ApiResult.Success(User(id = "user_1", email = "dev@example.com", name = "Dev"))

        val outcome = repository.signIn("  $API_KEY  ")

        assertTrue(outcome is SignInOutcome.Success)
        assertEquals("dev@example.com", (outcome as SignInOutcome.Success).identity.email)
        assertEquals(API_KEY, store.apiKey)
        assertEquals(AuthIdentity(id = "user_1", email = "dev@example.com", name = "Dev"), store.identity)
    }

    @Test
    fun `rejected key is not stored`() = runTest {
        api.userResult = ApiResult.Failure(ApiError.Unauthorized)

        val outcome = repository.signIn(API_KEY)

        assertEquals(SignInOutcome.Failure(ApiError.Unauthorized), outcome)
        assertNull(store.apiKey)
        assertNull(store.identity)
    }

    @Test
    fun `blank key is rejected without a network call`() = runTest {
        val outcome = repository.signIn("   ")

        assertEquals(SignInOutcome.EmptyKey, outcome)
        assertNull(store.apiKey)
    }

    @Test
    fun `sign out clears the stored key`() = runTest {
        api.userResult = ApiResult.Success(User(id = "user_1", email = "dev@example.com"))
        repository.signIn(API_KEY)
        assertEquals(API_KEY, repository.storedApiKey())

        repository.signOut()

        assertNull(repository.storedApiKey())
        assertTrue(store.cleared)
    }

    private companion object {
        const val API_KEY = "sk-test-key"
    }
}
