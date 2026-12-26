package com.rollinkxx.allhands.data.secure

/** Persists the validated API key and identity. Implementations must encrypt at rest. */
interface ApiKeyStore {
    fun save(apiKey: String, identity: AuthIdentity)
    fun loadApiKey(): String?
    fun loadIdentity(): AuthIdentity?
    fun clear()
}
