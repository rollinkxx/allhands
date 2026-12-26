package com.rollinkxx.allhands.data.local

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.rollinkxx.allhands.data.openhands.CloudCredential
import com.rollinkxx.allhands.data.openhands.CloudCredentialSource
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.credentialDataStore by preferencesDataStore(name = "openhands_credentials")

/** AES/GCM envelope encrypted by a non-exportable Android Keystore key. */
internal class ApiKeyCipher {
    fun encrypt(value: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val ciphertext = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        val iv = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
        val body = Base64.encodeToString(ciphertext, Base64.NO_WRAP)
        return "$iv:$body"
    }

    fun decrypt(envelope: String): String {
        val splitAt = envelope.indexOf(':')
        require(splitAt > 0 && splitAt < envelope.lastIndex) { "Invalid encrypted credential." }
        val iv = Base64.decode(envelope.substring(0, splitAt), Base64.NO_WRAP)
        val body = Base64.decode(envelope.substring(splitAt + 1), Base64.NO_WRAP)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
        return cipher.doFinal(body).toString(Charsets.UTF_8)
    }

    fun deleteKey() {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        if (keyStore.containsAlias(KEY_ALIAS)) keyStore.deleteEntry(KEY_ALIAS)
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER).run {
            init(
                KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setRandomizedEncryptionRequired(true)
                    .build(),
            )
            generateKey()
        }
    }

    private companion object {
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        const val KEY_ALIAS = "openhands-cloud-api-key-v1"
    }
}

/** Persists only an authenticated-encryption envelope and a non-secret header selector. */
class ApiKeyStore(context: Context) : CloudCredentialSource {
    private val appContext = context.applicationContext
    private val cipher = ApiKeyCipher()

    val hasApiKey: Flow<Boolean> = appContext.credentialDataStore.data.map {
        !it[ENCRYPTED_KEY].isNullOrBlank()
    }

    override suspend fun current(): CloudCredential? {
        val preferences = appContext.credentialDataStore.data.first()
        val envelope = preferences[ENCRYPTED_KEY] ?: return null
        val header = preferences[AUTH_HEADER] ?: return null
        return try {
            CloudCredential(cipher.decrypt(envelope), header)
        } catch (_: Exception) {
            clear()
            null
        }
    }

    suspend fun save(apiKey: String, authHeaderName: String) {
        require(authHeaderName in SUPPORTED_CLOUD_HEADERS)
        val encrypted = cipher.encrypt(apiKey)
        appContext.credentialDataStore.edit { preferences ->
            preferences[ENCRYPTED_KEY] = encrypted
            preferences[AUTH_HEADER] = authHeaderName
        }
    }

    suspend fun clear() {
        appContext.credentialDataStore.edit { preferences ->
            preferences.remove(ENCRYPTED_KEY)
            preferences.remove(AUTH_HEADER)
        }
        cipher.deleteKey()
    }

    private companion object {
        val ENCRYPTED_KEY = stringPreferencesKey("api_key_ciphertext")
        val AUTH_HEADER = stringPreferencesKey("api_auth_header")
        val SUPPORTED_CLOUD_HEADERS = setOf("X-Session-API-Key", "X-Access-Token", "Authorization")
    }
}
