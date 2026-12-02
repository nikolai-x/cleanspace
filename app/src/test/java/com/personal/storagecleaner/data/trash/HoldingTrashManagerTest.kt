package com.personal.storagecleaner.data.trash

import com.personal.storagecleaner.data.db.FileCategory
import com.personal.storagecleaner.data.db.FileRecordEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class HoldingTrashManagerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun moveToHoldingTrashAndOneTapRestorePreservesContentAndPath() {
        val trashDir = File(tempFolder.root, ".CleanerTrash")
        val downloadDir = File(tempFolder.root, "Download").apply { mkdirs() }
        val original = File(downloadDir, "invoice.pdf").apply {
            writeText("important pdf payload")
        }

        val manager = HoldingTrashManager(trashRootDir = trashDir)
        val record = FileRecordEntity(
            fileKey = original.absolutePath.lowercase(),
            mediaStoreUri = null,
            absolutePath = original.absolutePath,
            displayName = original.name,
            sizeBytes = original.length(),
            dateTakenMillis = original.lastModified(),
            dateModifiedMillis = original.lastModified(),
            mimeType = "application/pdf",
            bucketName = "Download",
            parentFolderPath = downloadDir.absolutePath,
            category = FileCategory.DOWNLOAD
        )

        val trashed = manager.moveToHoldingTrash(record).getOrThrow()
        assertFalse("Original should be moved out of Download/", original.exists())
        assertTrue("File should exist in /.CleanerTrash/", File(trashed.holdingPath).exists())
        assertTrue(".nomedia must be created in /.CleanerTrash/", File(trashDir, ".nomedia").exists())

        val restored = manager.restoreFromHoldingTrash(trashed).getOrThrow()
        assertEquals(original.absolutePath, restored.absolutePath)
        assertTrue(restored.exists())
        assertEquals("important pdf payload", restored.readText())
        assertFalse(File(trashed.holdingPath).exists())
    }
}
