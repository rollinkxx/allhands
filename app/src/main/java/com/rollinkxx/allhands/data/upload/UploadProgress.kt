package com.rollinkxx.allhands.data.upload

/** User-visible upload phases. RESOLVING and WORKSPACE happen before any bytes leave the device. */
enum class UploadPhase {
    RESOLVING,
    WORKSPACE,
    UPLOADING,
    VERIFYING,
}

data class UploadProgress(
    val phase: UploadPhase,
    val bytesSent: Long = 0L,
    val totalBytes: Long = 0L,
) {
    val fraction: Float?
        get() = if (totalBytes > 0L) (bytesSent.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else null
}

/**
 * A successful upload with [verified] false means the server accepted the bytes but would not
 * report a size through a one-byte Range request. The app must not download the whole file to
 * prove it.
 */
data class UploadOutcome(val verified: Boolean)
