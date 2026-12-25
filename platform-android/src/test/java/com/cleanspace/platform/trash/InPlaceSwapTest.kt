package com.cleanspace.platform.trash

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class InPlaceSwapTest {
    @get:Rule
    val temp = TemporaryFolder()

    private val date = 1_600_000_000_000L
    private val big = ByteArray(3_000_000) { (it % 251).toByte() }
    private val small = ByteArray(1_200_000) { (it % 13).toByte() }

    private fun file(name: String, bytes: ByteArray) = File(temp.root, name).apply { writeBytes(bytes) }

    @Test
    fun replacesTheContentsAndBringsTheOriginalBack() {
        val target = file("clip.mp4", big)
        val backup = File(temp.root, "backup.mp4")
        InPlaceSwap.copyVerified(target, backup, date)
        assertArrayEquals(big, backup.readBytes())
        assertEquals(date, backup.lastModified())

        InPlaceSwap.overwrite(target, file("small.mp4", small), date)
        assertArrayEquals(small, target.readBytes())
        assertEquals(date, target.lastModified())

        InPlaceSwap.overwrite(target, backup, date)
        assertArrayEquals(big, target.readBytes())
        assertEquals(date, target.lastModified())
    }

    @Test
    fun keepsTheSameFileInsteadOfCreatingANewOne() {
        val target = file("clip.mp4", big)
        val link = File(temp.root, "link.mp4")
        Files.createLink(link.toPath(), target.toPath())
        InPlaceSwap.overwrite(target, file("small.mp4", small), date)
        assertArrayEquals(small, link.readBytes())
    }

    @Test
    fun neverOverwritesAnExistingBackupAndLeavesNoPartialFile() {
        val source = file("clip.mp4", big)
        val backup = file("backup.mp4", small)
        assertThrows(IllegalStateException::class.java) { InPlaceSwap.copyVerified(source, backup, date) }
        assertArrayEquals(small, backup.readBytes())
        assertEquals(setOf("clip.mp4", "backup.mp4"), temp.root.list()!!.toSet())
    }

    @Test
    fun refusesToEmptyAFileWhenTheReplacementIsMissing() {
        val target = file("clip.mp4", big)
        assertThrows(IllegalStateException::class.java) {
            InPlaceSwap.overwrite(target, File(temp.root, "missing.mp4"), date)
        }
        assertThrows(IllegalStateException::class.java) { InPlaceSwap.overwrite(target, file("empty.mp4", ByteArray(0)), date) }
        assertArrayEquals(big, target.readBytes())
    }

    @Test
    fun aPartialBackupIsNeverOfferedAsARecoveredFile() {
        val held = HoldingFiles.heldFileName(date, "a1b2c3", "clip.mp4")
        file("partial_$held", small)
        assertTrue(HoldingFiles.findRecoverable(temp.root, emptySet(), emptySet(), date, 1L).isEmpty())
        InPlaceSwap.removePartialCopies(temp.root)
        assertTrue(temp.root.list()!!.isEmpty())
    }

    @Test
    fun remembersAnUnfinishedSwap() {
        val file = File(temp.root, "swap.json")
        assertNull(InPlaceSwap.readJournal(file))
        val journal = InPlaceSwap.Journal("/a.mp4", "/b.mp4", date, "tr_1")
        InPlaceSwap.writeJournal(file, journal)
        assertEquals(journal, InPlaceSwap.readJournal(file))
    }

    @Test
    fun onlyMp4OriginalsCanBeReplaced() {
        assertTrue(InPlaceSwap.canReplace("/DCIM/Camera/a.MP4"))
        assertFalse(InPlaceSwap.canReplace("/DCIM/Camera/a.mov"))
        assertFalse(InPlaceSwap.canReplace(""))
    }
}
