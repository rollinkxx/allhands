package com.rollinkxx.allhands.data.secure

/**
 * Encrypts and decrypts small secrets. Implementations must keep their key material
 * non-exportable, and [reset] must make previous ciphertext unreadable.
 */
interface SecretCipher {
    fun encrypt(plaintext: ByteArray): ByteArray
    fun decrypt(payload: ByteArray): ByteArray
    fun reset()
}
