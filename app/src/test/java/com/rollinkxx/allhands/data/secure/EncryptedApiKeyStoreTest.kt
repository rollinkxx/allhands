package com.rollinkxx.allhands.data.secure

import com.rollinkxx.allhands.testing.InMemoryKeyValueStore
import com.rollinkxx.allhands.testing.JvmAesGcmSecretCipher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class EncryptedApiKeyStoreTest {

    private lateinit var keyValueStore: InMemoryKeyValueStore
    private lateinit var cipher: JvmAesGcmSecretCipher
    private lateinit var apiKeyStore: EncryptedApiKeyStore

    @Before
    fun setUp() {
        keyValueStore = InMemoryKeyValueStore()
        cipher = JvmAesGcmSecretCipher()
        apiKeyStore = EncryptedApiKeyStore(keyValueStore, cipher)
    }

    @Test
    fun `save then load returns the key and identity`() {
        apiKeyStore.save(API_KEY, AuthIdentity(id = "user_1", email = "dev@example.com", name = "Dev"))

        assertEquals(API_KEY, apiKeyStore.loadApiKey())
        assertEquals(
            AuthIdentity(id = "user_1", email = "dev@example.com", name = "Dev"),
            apiKeyStore.loadIdentity(),
        )
    }

    @Test
    fun `stored value is not the plaintext key`() {
        apiKeyStore.save(API_KEY, AuthIdentity(email = "dev@example.com"))

        val stored = keyValueStore.values.getValue(EncryptedApiKeyStore.KEY_SESSION)
        assertFalse("raw preference must not contain the key", stored.contains(API_KEY))
        assertFalse("raw preference must not contain the email", stored.contains("dev@example.com"))
        assertTrue("stored value should be base64 ciphertext", stored.isNotEmpty())
    }

    @Test
    fun `load returns null when nothing was saved`() {
        assertNull(apiKeyStore.loadApiKey())
        assertNull(apiKeyStore.loadIdentity())
    }

    @Test
    fun `clear removes ciphertext and marks the store empty`() {
        apiKeyStore.save(API_KEY, AuthIdentity(email = "dev@example.com"))

        apiKeyStore.clear()

        assertNull(apiKeyStore.loadApiKey())
        assertNull(apiKeyStore.loadIdentity())
        assertFalse(keyValueStore.values.containsKey(EncryptedApiKeyStore.KEY_SESSION))
    }

    @Test
    fun `corrupted ciphertext is dropped instead of crashing`() {
        keyValueStore.putString(EncryptedApiKeyStore.KEY_SESSION, "this-is-not-valid-base64!")

        assertNull(apiKeyStore.loadApiKey())
        assertFalse(keyValueStore.values.containsKey(EncryptedApiKeyStore.KEY_SESSION))
    }

    @Test
    fun `ciphertext becomes unreadable after the cipher key is reset`() {
        apiKeyStore.save(API_KEY, AuthIdentity(email = "dev@example.com"))

        cipher.reset()

        assertNull(apiKeyStore.loadApiKey())
        assertFalse(keyValueStore.values.containsKey(EncryptedApiKeyStore.KEY_SESSION))
    }

    private companion object {
        const val API_KEY = "sk-test-super-secret-value"
    }
}
