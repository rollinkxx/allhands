package com.rollinkxx.allhands

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import android.content.Context
import com.rollinkxx.allhands.data.local.ApiKeyStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ApiKeyStorageTest {
    @Test
    fun keyIsEncryptedOnDiskAndRemovedOnSignOut() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = ApiKeyStore(context)
        val secret = "oh_unit_test_key_never_plaintext_0123456789"

        store.clear()
        store.save(secret, "X-Access-Token")

        val persistedFiles = context.filesDir.walkTopDown()
            .filter { it.isFile }
            .flatMap { file -> file.readBytes().asSequence() }
            .toList()
        val persistedText = persistedFiles.toByteArray().decodeToString()
        assertFalse("API key must not appear in app files", persistedText.contains(secret))
        assertEquals(secret, store.current()?.apiKey)
        assertEquals("X-Access-Token", store.current()?.authHeaderName)
        assertTrue(store.hasApiKey.first())

        store.clear()
        assertEquals(null, store.current())
        assertFalse(store.hasApiKey.first())
    }
}
