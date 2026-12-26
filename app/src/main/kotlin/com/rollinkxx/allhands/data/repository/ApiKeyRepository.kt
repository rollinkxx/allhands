package com.rollinkxx.allhands.data.repository

import com.rollinkxx.allhands.data.local.ApiKeyStore
import com.rollinkxx.allhands.data.openhands.OpenHandsApi

class ApiKeyRepository(
    private val store: ApiKeyStore,
    private val api: OpenHandsApi,
) {
    suspend fun saveAndValidate(candidate: String): Result<Unit> = runCatching {
        val apiKey = candidate.trim()
        require(apiKey.length >= 16) { "API key terlalu pendek." }
        val header = api.findAcceptedCloudHeader(apiKey)
            ?: throw IllegalArgumentException("API key tidak diterima. Periksa kembali key dari OpenHands Cloud.")
        store.save(apiKey, header)
    }

    suspend fun clear() = store.clear()
}
