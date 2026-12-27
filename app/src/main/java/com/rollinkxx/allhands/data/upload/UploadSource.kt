package com.rollinkxx.allhands.data.upload

import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream

/**
 * A file ready to upload. Only metadata is retained; bytes are streamed from [openStream] so a
 * 25 MiB file never has to sit in the heap. [toString] never includes file content.
 */
class UploadSource(
    val fileName: String,
    val lengthBytes: Long,
    val contentType: String?,
    val localUri: String? = null,
    private val streamOpener: () -> InputStream,
) {
    fun openStream(): InputStream = streamOpener()

    override fun toString(): String = "UploadSource(fileName=$fileName, lengthBytes=$lengthBytes)"

    companion object {
        fun fromBytes(
            fileName: String,
            bytes: ByteArray,
            contentType: String? = "application/octet-stream",
        ): UploadSource = UploadSource(fileName, bytes.size.toLong(), contentType) {
            ByteArrayInputStream(bytes)
        }
    }
}

/** Stops a stream that produces more bytes than the size that was declared to the server. */
internal class BoundedInputStream(
    private val delegate: InputStream,
    private val maxBytes: Long,
) : InputStream() {

    private var readBytes = 0L

    override fun read(): Int {
        val value = delegate.read()
        if (value >= 0) {
            readBytes += 1
            if (readBytes > maxBytes) throw sizeExceeded()
        }
        return value
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        val read = delegate.read(buffer, offset, length)
        if (read > 0) {
            readBytes += read
            if (readBytes > maxBytes) throw sizeExceeded()
        }
        return read
    }

    override fun available(): Int = delegate.available()

    override fun close() = delegate.close()

    private fun sizeExceeded() = IOException("Upload stream exceeds the declared size of $maxBytes bytes")
}
