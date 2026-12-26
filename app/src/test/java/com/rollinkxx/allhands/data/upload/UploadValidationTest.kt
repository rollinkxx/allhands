package com.rollinkxx.allhands.data.upload

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UploadValidationTest {

    @Test
    fun `size limit accepts small files and rejects empty or oversized ones`() {
        assertEquals(UploadRejection.EmptyFile, UploadValidation.checkSize(0))
        assertEquals(UploadRejection.EmptyFile, UploadValidation.checkSize(-1))
        assertNull(UploadValidation.checkSize(1))
        assertNull(UploadValidation.checkSize(UploadRules.MAX_UPLOAD_BYTES))
        assertEquals(
            UploadRejection.FileTooLarge,
            UploadValidation.checkSize(UploadRules.MAX_UPLOAD_BYTES + 1),
        )
    }

    @Test
    fun `file names are trimmed and path separators are rejected`() {
        assertEquals("report.txt", UploadValidation.sanitizeFileName("  report.txt  "))
        assertEquals("laporan akhir.pdf", UploadValidation.sanitizeFileName("laporan akhir.pdf"))
        assertNull(UploadValidation.sanitizeFileName(null))
        assertNull(UploadValidation.sanitizeFileName(""))
        assertNull(UploadValidation.sanitizeFileName("   "))
        assertNull(UploadValidation.sanitizeFileName("../escape.txt"))
        assertNull(UploadValidation.sanitizeFileName("dir/report.txt"))
        assertNull(UploadValidation.sanitizeFileName("dir\\report.txt"))
        assertNull(UploadValidation.sanitizeFileName(".."))
        assertNull(UploadValidation.sanitizeFileName("."))
        assertNull(UploadValidation.sanitizeFileName("bad\u0000name"))
        assertNull(UploadValidation.sanitizeFileName("a".repeat(UploadRules.MAX_FILE_NAME_LENGTH + 1)))
    }

    @Test
    fun `relative destinations reject traversal and absolute paths`() {
        assertEquals("uploads/report.txt", UploadValidation.sanitizeRelativePath("uploads/report.txt"))
        assertEquals("a/b/c.txt", UploadValidation.sanitizeRelativePath("a/b/c.txt"))
        assertNull(UploadValidation.sanitizeRelativePath("/etc/passwd"))
        assertNull(UploadValidation.sanitizeRelativePath("../secret"))
        assertNull(UploadValidation.sanitizeRelativePath("uploads/../secret"))
        assertNull(UploadValidation.sanitizeRelativePath("uploads/./report.txt"))
        assertNull(UploadValidation.sanitizeRelativePath("uploads//report.txt"))
        assertNull(UploadValidation.sanitizeRelativePath("uploads\\report.txt"))
        assertNull(UploadValidation.sanitizeRelativePath(""))
        assertNull(UploadValidation.sanitizeRelativePath(null))
        assertNull(UploadValidation.sanitizeRelativePath("a/".repeat(20) + "x.txt"))
    }

    @Test
    fun `workspace directory must be absolute and traversal free`() {
        assertEquals("/workspace/project", UploadValidation.sanitizeWorkspaceDirectory("/workspace/project"))
        assertEquals("/workspace/project", UploadValidation.sanitizeWorkspaceDirectory("/workspace/project/"))
        assertNull(UploadValidation.sanitizeWorkspaceDirectory("workspace/project"))
        assertNull(UploadValidation.sanitizeWorkspaceDirectory("/workspace/../etc"))
        assertNull(UploadValidation.sanitizeWorkspaceDirectory("/workspace\u0000"))
        assertNull(UploadValidation.sanitizeWorkspaceDirectory(null))
    }

    @Test
    fun `destination is always inside the uploads directory`() {
        assertEquals("uploads/report.txt", UploadValidation.destinationPath("report.txt"))
        assertNull(UploadValidation.destinationPath("../report.txt"))
        assertNull(UploadValidation.destinationPath(""))
    }
}
