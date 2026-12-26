package com.rollinkxx.allhands.data.upload

/** Upload constraints shared by the picker, the repository and the tests. */
object UploadRules {
    const val MAX_UPLOAD_BYTES = 25L * 1024L * 1024L
    const val MAX_FILE_NAME_LENGTH = 200
    const val MAX_RELATIVE_PATH_LENGTH = 512
    const val MAX_DIRECTORY_LENGTH = 1024
    const val UPLOAD_DIRECTORY = "uploads"
}

sealed interface UploadRejection {
    data object EmptyFile : UploadRejection
    data object FileTooLarge : UploadRejection
    data object InvalidFileName : UploadRejection
    data object InvalidDestination : UploadRejection
    data object UnreadableFile : UploadRejection
}

/**
 * Pure validation helpers. Names and paths come from untrusted sources (document providers, the
 * agent server), so every segment is checked rather than rewritten silently.
 */
object UploadValidation {

    fun checkSize(sizeBytes: Long): UploadRejection? = when {
        sizeBytes <= 0L -> UploadRejection.EmptyFile
        sizeBytes > UploadRules.MAX_UPLOAD_BYTES -> UploadRejection.FileTooLarge
        else -> null
    }

    fun sanitizeFileName(raw: String?): String? {
        val name = raw?.trim().orEmpty()
        if (name.isEmpty() || name.length > UploadRules.MAX_FILE_NAME_LENGTH) return null
        if (name == "." || name == "..") return null
        if (name.any { it == '/' || it == '\\' || it.isISOControl() }) return null
        return name
    }

    /** Accepts a relative path such as `uploads/notes.txt`; rejects absolute paths and traversal. */
    fun sanitizeRelativePath(raw: String?): String? {
        val path = raw?.trim().orEmpty()
        if (path.isEmpty() || path.length > UploadRules.MAX_RELATIVE_PATH_LENGTH) return null
        if (path.startsWith("/") || path.any { it == '\\' || it.isISOControl() }) return null

        val segments = path.split('/')
        if (segments.size > 16) return null
        for (segment in segments) {
            if (segment.isEmpty() || segment == "." || segment == "..") return null
            if (segment.length > UploadRules.MAX_FILE_NAME_LENGTH) return null
        }
        return segments.joinToString("/")
    }

    /** The workspace root reported by the agent server must be an absolute, traversal-free path. */
    fun sanitizeWorkspaceDirectory(raw: String?): String? {
        val directory = raw?.trim().orEmpty()
        if (!directory.startsWith("/")) return null
        if (directory.length > UploadRules.MAX_DIRECTORY_LENGTH) return null
        if (directory.any { it.isISOControl() }) return null

        val segments = directory.split('/').filter { it.isNotEmpty() }
        if (segments.any { it == "." || it == ".." }) return null
        return "/" + segments.joinToString("/")
    }

    /** Destination is always a sanitized file name inside [UploadRules.UPLOAD_DIRECTORY]. */
    fun destinationPath(fileName: String): String? {
        val safeName = sanitizeFileName(fileName) ?: return null
        return sanitizeRelativePath("${UploadRules.UPLOAD_DIRECTORY}/$safeName")
    }
}

fun UploadRejection.toLocalFailure(): com.rollinkxx.allhands.data.api.LocalFailure = when (this) {
    UploadRejection.EmptyFile -> com.rollinkxx.allhands.data.api.LocalFailure.EmptyFile
    UploadRejection.FileTooLarge -> com.rollinkxx.allhands.data.api.LocalFailure.FileTooLarge
    UploadRejection.InvalidFileName -> com.rollinkxx.allhands.data.api.LocalFailure.InvalidFileName
    UploadRejection.InvalidDestination -> com.rollinkxx.allhands.data.api.LocalFailure.InvalidUploadPath
    UploadRejection.UnreadableFile -> com.rollinkxx.allhands.data.api.LocalFailure.UnreadableFile
}
