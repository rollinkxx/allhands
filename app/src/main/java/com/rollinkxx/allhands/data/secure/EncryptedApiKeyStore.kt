package com.rollinkxx.allhands.data.secure

import com.rollinkxx.allhands.data.api.OpenHandsJson
import java.util.Base64
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Stores the API key and identity as a single AES-GCM encrypted JSON blob. Nothing is written
 * in plaintext, and [clear] also destroys the Keystore key.
 */
class EncryptedApiKeyStore(
    private val store: KeyValueStore,
    private val cipher: SecretCipher,
    private val json: Json = OpenHandsJson,
) : ApiKeyStore {

    override fun save(apiKey: String, identity: AuthIdentity) {
        val plaintext = json.encodeToString(
            SessionPayload.serializer(),
            SessionPayload(apiKey = apiKey, identity = identity),
        )
        val encrypted = cipher.encrypt(plaintext.encodeToByteArray())
        store.putString(KEY_SESSION, Base64.getEncoder().encodeToString(encrypted))
    }

    override fun loadApiKey(): String? = readSession()?.apiKey

    override fun loadIdentity(): AuthIdentity? = readSession()?.identity

    override fun clear() {
        store.remove(KEY_SESSION)
        runCatching { cipher.reset() }
    }

    private fun readSession(): SessionPayload? {
        val encoded = store.getString(KEY_SESSION) ?: return null
        return try {
            val decrypted = cipher.decrypt(Base64.getDecoder().decode(encoded))
            json.decodeFromString(SessionPayload.serializer(), decrypted.decodeToString())
        } catch (exception: Exception) {
            // Undecryptable ciphertext (for example after a Keystore reset) is unusable; drop it.
            store.remove(KEY_SESSION)
            null
        }
    }

    @Serializable
    private data class SessionPayload(
        val apiKey: String,
        val identity: AuthIdentity,
    )

    companion object {
        const val KEY_SESSION = "session_v1"
    }
}
