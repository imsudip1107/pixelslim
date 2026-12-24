package dev.pixelslim

import dev.pixelslim.data.repository.MockCompressionRepository
import dev.pixelslim.data.storage.OriginalReplaceHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OriginalReplacePolicyTest {

    @Test
    fun isOutputStrictlySmaller_handlesBoundaryCases() {
        assertTrue(OriginalReplaceHelper.isOutputStrictlySmaller(originalBytes = 1_000L, outputBytes = 500L))
        assertFalse(OriginalReplaceHelper.isOutputStrictlySmaller(originalBytes = 1_000L, outputBytes = 1_000L))
        assertFalse(OriginalReplaceHelper.isOutputStrictlySmaller(originalBytes = 1_000L, outputBytes = 1_200L))
        assertFalse(OriginalReplaceHelper.isOutputStrictlySmaller(originalBytes = 0L, outputBytes = 100L))
        assertFalse(OriginalReplaceHelper.isOutputStrictlySmaller(originalBytes = 1_000L, outputBytes = 0L))
    }

    @Test
    fun shouldAutoPrompt_requiresKeepOriginalsOff_realUri_andSmallerOutput() {
        val uri = "content://media/picker/0/com.android.providers.media.photopicker/media/123"

        assertTrue(
            OriginalReplaceHelper.shouldAutoPrompt(
                keepOriginals = false,
                originalUriString = uri,
                originalBytes = 10_000L,
                outputBytes = 4_000L,
            )
        )
        assertFalse(
            OriginalReplaceHelper.shouldAutoPrompt(
                keepOriginals = true,
                originalUriString = uri,
                originalBytes = 10_000L,
                outputBytes = 4_000L,
            )
        )
        assertFalse(
            OriginalReplaceHelper.shouldAutoPrompt(
                keepOriginals = false,
                originalUriString = null,
                originalBytes = 10_000L,
                outputBytes = 4_000L,
            )
        )
        assertFalse(
            OriginalReplaceHelper.shouldAutoPrompt(
                keepOriginals = false,
                originalUriString = "   ",
                originalBytes = 10_000L,
                outputBytes = 4_000L,
            )
        )
        assertFalse(
            OriginalReplaceHelper.shouldAutoPrompt(
                keepOriginals = false,
                originalUriString = uri,
                originalBytes = 5_000L,
                outputBytes = 5_000L,
            )
        )
        assertFalse(
            OriginalReplaceHelper.shouldAutoPrompt(
                keepOriginals = false,
                originalUriString = uri,
                originalBytes = 5_000L,
                outputBytes = 6_000L,
            )
        )
    }

    @Test
    fun mockRepository_marksReplacedAndConsumesAutoPromptFlag() {
        val repo = MockCompressionRepository()
        val first = repo.history.value.first()
        assertFalse(first.originalReplaced)

        repo.markOriginalsReplaced(listOf(first.id))
        val updated = repo.getRecord(first.id)
        assertEquals(true, updated?.originalReplaced)
        assertEquals(false, updated?.shouldAutoPromptReplace)

        // Calling consumeAutoPromptReplace on already-cleared record is a safe no-op.
        repo.consumeAutoPromptReplace(first.id)
        assertEquals(true, repo.getRecord(first.id)?.originalReplaced)
    }

    @Test
    fun extractLocalPickerMediaId_acceptsLocalProviderAndRejectsCloud() {
        val localSegments = listOf(
            "picker", "0", "com.android.providers.media.photopicker", "media", "1000142426"
        )
        assertEquals(1000142426L, OriginalReplaceHelper.extractLocalPickerMediaId(localSegments))

        val cloudSegments = listOf(
            "picker", "0", "com.google.android.apps.photos.cloudpicker", "media", "998877"
        )
        assertEquals(null, OriginalReplaceHelper.extractLocalPickerMediaId(cloudSegments))

        val nonNumeric = listOf(
            "picker", "0", "com.android.providers.media.photopicker", "media", "abc-def"
        )
        assertEquals(null, OriginalReplaceHelper.extractLocalPickerMediaId(nonNumeric))
    }
}
