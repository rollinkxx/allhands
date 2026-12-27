package com.rollinkxx.allhands.data.upload

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

sealed interface SafUploadResult {
    data class Success(val source: UploadSource) : SafUploadResult
    data class Rejected(val rejection: UploadRejection) : SafUploadResult
}

/**
 * Reads metadata for a Storage Access Framework document and enforces the upload limits before
 * any network call. Known sizes are streamed; unknown sizes are read once with a hard byte cap.
 */
object SafUploadSource {
    private const val FALLBACK_CONTENT_TYPE = "application/octet-stream"
    private const val BUFFER_SIZE = 64 * 1024

    suspend fun read(context: Context, uri: Uri): SafUploadResult = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        try {
            var displayName: String? = null
            var declaredSize: Long? = null
            resolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIndex >= 0 && !cursor.isNull(nameIndex)) {
                        displayName = cursor.getString(nameIndex)
                    }
                    val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) {
                        declaredSize = cursor.getLong(sizeIndex)
                    }
                }
            }

            val fileName = UploadValidation.sanitizeFileName(
                displayName ?: uri.lastPathSegment?.substringAfterLast('/'),
            ) ?: return@withContext SafUploadResult.Rejected(UploadRejection.InvalidFileName)
            val contentType = resolver.getType(uri) ?: FALLBACK_CONTENT_TYPE
            val size = declaredSize
            if (size != null) {
                UploadValidation.checkSize(size)?.let {
                    return@withContext SafUploadResult.Rejected(it)
                }
                return@withContext SafUploadResult.Success(
                    UploadSource(fileName, size, contentType, localUri = uri.toString()) {
                        resolver.openInputStream(uri) ?: throw IOException("Document is no longer readable")
                    },
                )
            }

            val bytes = resolver.openInputStream(uri)?.use { it.readAtMost(UploadRules.MAX_UPLOAD_BYTES) }
                ?: return@withContext SafUploadResult.Rejected(UploadRejection.UnreadableFile)
                ?: return@withContext SafUploadResult.Rejected(UploadRejection.FileTooLarge)
            if (bytes.isEmpty()) return@withContext SafUploadResult.Rejected(UploadRejection.EmptyFile)

            SafUploadResult.Success(
                UploadSource(fileName, bytes.size.toLong(), contentType, localUri = uri.toString()) {
                    bytes.inputStream()
                },
            )
        } catch (io: IOException) {
            SafUploadResult.Rejected(UploadRejection.UnreadableFile)
        } catch (security: SecurityException) {
            SafUploadResult.Rejected(UploadRejection.UnreadableFile)
        }
    }

    /** Returns null when the stream is longer than [maxBytes]. */
    private fun InputStream.readAtMost(maxBytes: Long): ByteArray? {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(BUFFER_SIZE)
        var total = 0L
        while (true) {
            val read = read(buffer)
            if (read < 0) break
            total += read
            if (total > maxBytes) return null
            output.write(buffer, 0, read)
        }
        return output.toByteArray()
    }
}
