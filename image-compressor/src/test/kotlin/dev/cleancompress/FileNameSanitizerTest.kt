package dev.cleancompress

import dev.cleancompress.internal.FileNameSanitizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class FileNameSanitizerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `strips directory traversal forbidden characters and known image extensions`() {
        val cleaned = FileNameSanitizer.sanitizeBaseName("../../DCIM/photo 100%:final?.JPG")
        assertEquals("photo_100_final", cleaned)
        assertFalse(cleaned.contains('/'))
        assertFalse(cleaned.contains('%'))
        assertFalse(cleaned.contains('?'))
    }

    @Test
    fun `generates fallback token for empty or dot-only names`() {
        val fromNull = FileNameSanitizer.sanitizeBaseName(null)
        val fromDots = FileNameSanitizer.sanitizeBaseName("...")
        assertTrue(fromNull.startsWith("compressed_"))
        assertTrue(fromDots.startsWith("compressed_"))
    }

    @Test
    fun `withExtension appends canonical lowercase extension without duplication`() {
        assertEquals("vacation.webp", FileNameSanitizer.withExtension("vacation.JPG", ".WEBP"))
        assertEquals("clip.v2.jpg", FileNameSanitizer.withExtension("clip.v2", "jpg"))
    }

    @Test
    fun `resolveUniqueFile avoids collisions when overwrite is false`() {
        val dir = tempFolder.newFolder("out")
        File(dir, "sample.jpg").writeText("a")
        File(dir, "sample_1.jpg").writeText("b")

        val unique = FileNameSanitizer.resolveUniqueFile(dir, "sample.png", "jpg", overwrite = false)
        assertEquals("sample_2.jpg", unique.name)

        val overwriting = FileNameSanitizer.resolveUniqueFile(dir, "sample", "jpg", overwrite = true)
        assertEquals("sample.jpg", overwriting.name)
    }
}
