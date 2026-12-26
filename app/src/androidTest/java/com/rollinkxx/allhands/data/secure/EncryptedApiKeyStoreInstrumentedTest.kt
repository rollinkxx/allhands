package com.rollinkxx.allhands.data.secure

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.util.UUID
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EncryptedApiKeyStoreInstrumentedTest {

    private val alias = "allhands_test_store_${UUID.randomUUID()}"
    private val prefsName = "allhands_test_prefs_${UUID.randomUUID()}"
    private lateinit var context: Context
    private lateinit var cipher: AndroidKeystoreSecretCipher
    private lateinit var store: EncryptedApiKeyStore
    private lateinit var preferences: android.content.SharedPreferences

    @Before
    fun setUp() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        cipher = AndroidKeystoreSecretCipher(keyAlias = alias)
        preferences = context.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        store = EncryptedApiKeyStore(SharedPreferencesKeyValueStore(preferences), cipher)
    }

    @After
    fun tearDown() {
        runCatching { store.clear() }
        context.deleteSharedPreferences(prefsName)
    }

    @Test
    fun roundTripThroughRealKeystoreAndPreferences() {
        val identity = AuthIdentity(id = "user_1", email = "dev@example.com", name = "Dev")

        store.save(API_KEY, identity)

        assertEquals(API_KEY, store.loadApiKey())
        assertEquals(identity, store.loadIdentity())

        val rawPref = preferences.getString(EncryptedApiKeyStore.KEY_SESSION, null)
        assertFalse("preferences must not hold the plaintext key", rawPref!!.contains(API_KEY))
    }

    @Test
    fun clearRemovesCiphertext() {
        store.save(API_KEY, AuthIdentity(email = "dev@example.com"))

        store.clear()

        assertNull(store.loadApiKey())
        assertNull(preferences.getString(EncryptedApiKeyStore.KEY_SESSION, null))
    }

    private companion object {
        const val API_KEY = "sk-instrumented-secret"
    }
}
