package com.cleanspace.platform.trash

import com.cleanspace.core.model.TrashEntry
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class HoldingFilesTest {
    @get:Rule
    val temp = TemporaryFolder()

    private val now = 1_800_000_000_000L
    private val retention = 30L * 86_400_000L
    private lateinit var holding: File

    @Before
    fun setUp() {
        holding = temp.newFolder("Documents", ".CleanSpaceTrash")
    }

    private fun held(name: String, text: String = name): File =
        File(holding, HoldingFiles.heldFileName(now - 1_000L, "a1b2c3", name)).apply { writeText(text) }

    private fun entry(file: File, id: String = "tr_1", expiresAt: Long = now + retention) = TrashEntry(
        id = id,
        itemId = "fs_1",
        displayName = "report.pdf",
        originalPath = File(temp.root, "Download/report.pdf").absolutePath,
        uri = "",
        holdingPath = file.absolutePath,
        isMediaStoreTrash = false,
        batchId = "batch_1",
        sizeBytes = file.length(),
        trashedAtMillis = now - 1_000L,
        expiresAtMillis = expiresAt
    )

    private fun find(ids: Set<String> = emptySet(), paths: Set<String> = emptySet()) =
        HoldingFiles.findRecoverable(holding, ids, paths, now, retention)

    @Test
    fun recoversListedFilesWithTheirOriginalLocationAfterAReinstall() {
        val file = held("report.pdf")
        HoldingFiles.writeManifest(holding, listOf(entry(file)), now)

        val found = find().single()

        assertEquals("tr_1", found.id)
        assertEquals(entry(file).originalPath, found.originalPath)
        assertEquals(now + retention, found.expiresAtMillis)
    }

    @Test
    fun givesExpiredRecoveredFilesTimeToBeRestored() {
        val file = held("report.pdf")
        HoldingFiles.writeManifest(holding, listOf(entry(file, expiresAt = now - 1L)), now)
        assertEquals(now + HoldingFiles.RECOVERY_GRACE_MS, find().single().expiresAtMillis)
    }

    @Test
    fun recoversUnlistedFilesUnderTheirOwnName() {
        held("my_old file.zip")
        val found = find().single()
        assertEquals("my_old file.zip", found.displayName)
        assertEquals(File(holding.parentFile, "CleanSpace restored/my_old file.zip").absolutePath, found.originalPath)
        assertEquals(now + retention, found.expiresAtMillis)
    }

    @Test
    fun ignoresKnownAndForeignFiles() {
        val known = held("report.pdf")
        File(holding, "somebody-elses.txt").writeText("x")
        File(holding, ".nomedia").writeText("")
        assertTrue(find(paths = setOf(known.absolutePath)).isEmpty())
    }

    @Test
    fun neverAdoptsPathsOutsideTheHoldingFolder() {
        val outside = temp.newFile("precious.txt")
        HoldingFiles.writeManifest(holding, listOf(entry(outside)), now)
        assertTrue(find().isEmpty())
    }

    @Test
    fun keepsAnUnreadableManifestWhenSavingANewOne() {
        val file = held("report.pdf")
        File(holding, HoldingFiles.MANIFEST_NAME).writeText("{broken")
        HoldingFiles.writeManifest(holding, listOf(entry(file)), now)
        assertEquals("{broken", File(holding, "manifest-unreadable-$now.json").readText())
        assertEquals(entry(file).originalPath, find().single().originalPath)
    }

    @Test
    fun restoresToTheOriginalPlace() {
        val file = held("report.pdf", "content")
        val target = File(temp.root, "Download/report.pdf")
        assertTrue(HoldingFiles.restore(file, target.absolutePath))
        assertEquals("content", target.readText())
        assertFalse(file.exists())
    }

    @Test
    fun restoringNeverReplacesANewerFileWithTheSameName() {
        val file = held("report.pdf", "old")
        val newer = File(temp.newFolder("Download"), "report.pdf").apply { writeText("new") }
        assertTrue(HoldingFiles.restore(file, newer.absolutePath))
        assertEquals("new", newer.readText())
        assertEquals("old", File(newer.parentFile, "report (1).pdf").readText())
    }

    @Test
    fun reportsMissingFilesCorrectly() {
        val missing = File(holding, "missing")
        assertFalse(HoldingFiles.restore(missing, File(temp.root, "x").absolutePath))
        assertTrue(HoldingFiles.delete(missing.absolutePath))
    }

    @Test
    fun reportsFilesThatCouldNotBeDeleted() {
        // A folder with content cannot be deleted by File.delete(), on any system.
        val stuck = File(holding, "stuck").apply { mkdirs() }
        File(stuck, "child").writeText("x")
        assertFalse(HoldingFiles.delete(stuck.absolutePath))
    }
}
