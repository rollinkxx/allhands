package com.rollinkxx.allhands.data.secure

import androidx.test.ext.junit.runners.AndroidJUnit4
import java.util.UUID
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AndroidKeystoreSecretCipherTest {

    private val alias = "allhands_test_cipher_${UUID.randomUUID()}"
    private lateinit var cipher: AndroidKeystoreSecretCipher

    @Before
    fun setUp() {
        cipher = AndroidKeystoreSecretCipher(keyAlias = alias)
    }

    @After
    fun tearDown() {
        runCatching { cipher.reset() }
    }

    @Test
    fun encryptDecryptRoundTrip() {
        val plaintext = "sk-roundtrip-secret-value".encodeToByteArray()

        val payload = cipher.encrypt(plaintext)

        assertFalse("ciphertext must differ from plaintext", payload.contentEquals(plaintext))
        assertArrayEquals(plaintext, cipher.decrypt(payload))
    }

    @Test
    fun encryptionUsesRandomIvSoCiphertextsDiffer() {
        val plaintext = "same-plaintext".encodeToByteArray()

        val first = cipher.encrypt(plaintext)
        val second = cipher.encrypt(plaintext)

        assertFalse("GCM must use a fresh IV per encryption", first.contentEquals(second))
        assertArrayEquals(plaintext, cipher.decrypt(first))
        assertArrayEquals(plaintext, cipher.decrypt(second))
    }
}
