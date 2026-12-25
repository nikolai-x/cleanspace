package com.cleanspace.platform.compressor

import com.cleanspace.platform.compressor.OriginalState.AVAILABLE
import com.cleanspace.platform.compressor.OriginalState.IN_TRASH
import com.cleanspace.platform.compressor.OriginalState.MISSING
import com.cleanspace.platform.compressor.OriginalState.UNKNOWN
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SmallerCopiesTest {
    @get:Rule
    val temp = TemporaryFolder()

    private fun action(
        original: OriginalState,
        isPrivate: Boolean = true,
        inTrash: Boolean = false,
        keptOnPurpose: Boolean = false,
        hasCopy: Boolean = true
    ) = smallerCopyAction(hasCopy, inTrash, isPrivate, original, keptOnPurpose)

    private fun record(id: String) = CompressedVideoRecord(
        id = id, originalItemId = "o$id", displayName = id, targetLabel = "", originalBytes = 2, shrunkBytes = 1,
        savedBytes = 1, outputUri = "", outputPath = "", completedAtMillis = 0
    )

    @Test
    fun followsKeepUndoAndKeepAgain() {
        assertEquals(SmallerCopyAction.KEEP, action(AVAILABLE))
        assertEquals(SmallerCopyAction.UNDO_KEEP, action(IN_TRASH, isPrivate = false))
        assertEquals(SmallerCopyAction.RESTORE_COPY, action(AVAILABLE, isPrivate = false, inTrash = true))
        assertEquals(SmallerCopyAction.KEEP, action(AVAILABLE, isPrivate = false))
    }

    @Test
    fun offersNoUndoOnceTheOriginalIsGone() {
        assertEquals(SmallerCopyAction.NONE, action(MISSING, isPrivate = false))
    }

    @Test
    fun aPrivateCopyIsNeverStuckInTheApp() {
        for (original in listOf(AVAILABLE, IN_TRASH, MISSING)) for (keptOnPurpose in listOf(true, false)) {
            assertNotEquals(SmallerCopyAction.NONE, action(original, keptOnPurpose = keptOnPurpose))
        }
        assertEquals(SmallerCopyAction.SAVE_TO_GALLERY, action(MISSING))
        assertEquals(SmallerCopyAction.SAVE_TO_GALLERY, action(AVAILABLE, keptOnPurpose = true))
        assertEquals(SmallerCopyAction.NONE, action(UNKNOWN))
    }

    @Test
    fun neverReplacesAFavoriteOrProtectedOriginal() {
        for (isPrivate in listOf(true, false)) {
            assertNotEquals(SmallerCopyAction.KEEP, action(AVAILABLE, isPrivate = isPrivate, keptOnPurpose = true))
        }
    }

    @Test
    fun restoresTheOriginalFirstWhenBothAreInTrash() {
        assertEquals(SmallerCopyAction.RESTORE_ORIGINAL, action(IN_TRASH, inTrash = true))
    }

    @Test
    fun roundsRemainingDaysUp() {
        val day = 86_400_000L
        assertEquals(30, daysLeft(30 * day, 0))
        assertEquals(1, daysLeft(1, 0))
        assertEquals(0, daysLeft(0, 0))
        assertEquals(0, daysLeft(0, day))
    }

    @Test
    fun finishedCopyKeepsTheOriginalsDateInWholeSeconds() {
        val unfinished = PrivateCopies.newUnfinishedFile(temp.root).apply { writeText("video") }
        val (id, file) = PrivateCopies.finish(unfinished, "clip_1080p.mp4", 1_600_000_000_987L)
        assertFalse(unfinished.exists())
        assertEquals("video", file.readText())
        assertEquals(1_600_000_000_000L, file.lastModified())
        assertTrue(id.isNotBlank() && PrivateCopies.contains(temp.root, file.absolutePath))
    }

    @Test
    fun cleansUpOnlyInterruptedAndUnlistedFiles() {
        val listed = File(temp.root, "a_clip.mp4").apply { writeText("1") }
        val unlisted = File(temp.root, "b_clip.mp4").apply { writeText("1") }
        val interrupted = PrivateCopies.newUnfinishedFile(temp.root)

        PrivateCopies.removeLeftovers(temp.root, emptySet())
        assertTrue("records may be unreadable", listed.exists() && unlisted.exists())
        assertFalse(interrupted.exists())

        PrivateCopies.removeLeftovers(temp.root, setOf(listed.absolutePath))
        assertTrue(listed.exists())
        assertFalse(unlisted.exists())
    }

    @Test
    fun historyLimitNeverDropsAnUndecidedCopy() {
        val kept = limitHistory(listOf("1", "2", "3", "4").map(::record), 2) { it.id == "4" }
        assertEquals(listOf("1", "2", "4"), kept.map { it.id })
    }
}
