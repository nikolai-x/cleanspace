package com.personal.storagecleaner.domain

import com.personal.storagecleaner.data.db.FileCategory
import com.personal.storagecleaner.data.db.FileRecordEntity
import com.personal.storagecleaner.data.db.ReviewedState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SizeFirstDuplicateDetectorTest {

    private fun fakeFile(
        path: String,
        sizeBytes: Long,
        dateTakenMillis: Long = 1_700_000_000_000L,
        isFavorite: Boolean = false
    ): FileRecordEntity {
        val parent = path.substringBeforeLast('/')
        val name = path.substringAfterLast('/')
        return FileRecordEntity(
            fileKey = path.lowercase(),
            mediaStoreUri = "content://media/external/images/media/${path.hashCode()}",
            absolutePath = path,
            displayName = name,
            sizeBytes = sizeBytes,
            dateTakenMillis = dateTakenMillis,
            dateModifiedMillis = dateTakenMillis,
            mimeType = "image/jpeg",
            bucketName = parent.substringAfterLast('/'),
            parentFolderPath = parent,
            category = FileCategory.PHOTO,
            reviewedState = ReviewedState.UNSEEN,
            isFavorite = isFavorite
        )
    }

    @Test
    fun uniqueSizedFilesAreNeverHashed() {
        val hashedPaths = mutableListOf<String>()
        val fakeHasher = object : Sha256Hasher {
            override fun sha256(path: String): String {
                hashedPaths += path
                return "hash_same"
            }
        }
        val detector = SizeFirstDuplicateDetector(fakeHasher)

        val uniqueFile = fakeFile("/storage/emulated/0/DCIM/Camera/unique.jpg", sizeBytes = 123_456L)
        val dupA = fakeFile("/storage/emulated/0/Download/a.jpg", sizeBytes = 200_000L)
        val dupB = fakeFile("/storage/emulated/0/Download/b.jpg", sizeBytes = 200_000L)

        val result = detector.detect(listOf(uniqueFile, dupA, dupB), emptySet())

        assertFalse("Unique-sized file must never be hashed", uniqueFile.absolutePath in hashedPaths)
        assertEquals(2, hashedPaths.size)
        assertEquals(1, result.exactDuplicates.size)
        assertTrue(result.exactDuplicates.first().preSelected)
        assertTrue(result.crossAlbumCopies.isEmpty())
    }

    @Test
    fun crossAlbumCopiesAreUncheckedByDefaultAndRespectExemptions() {
        val fakeHasher = object : Sha256Hasher {
            override fun sha256(path: String): String = "sha_italy_sunset"
        }
        val detector = SizeFirstDuplicateDetector(fakeHasher)

        val cameraCopy = fakeFile("/storage/emulated/0/DCIM/Camera/IMG_001.jpg", sizeBytes = 500_000L)
        val italyCopy = fakeFile("/storage/emulated/0/Pictures/Italy/sunset.jpg", sizeBytes = 500_000L)

        // Without exemption: surfaces as Cross-Album Copy, unchecked by default
        val result = detector.detect(listOf(cameraCopy, italyCopy), emptySet())
        assertTrue(result.exactDuplicates.isEmpty())
        assertEquals(1, result.crossAlbumCopies.size)
        assertFalse("Cross-album copies must NOT be pre-selected", result.crossAlbumCopies.first().preSelected)
        assertTrue(result.crossAlbumCopies.first().isCrossAlbum)

        // With permanent "Keep in Both" exemption: excluded completely
        val exemptedResult = detector.detect(listOf(cameraCopy, italyCopy), setOf("sha_italy_sunset"))
        assertTrue(exemptedResult.exactDuplicates.isEmpty())
        assertTrue(exemptedResult.crossAlbumCopies.isEmpty())
    }
}
