package com.cleanspace.platform.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoPlacementRulesTest {
    private fun problem(
        inFolder: Boolean = true,
        pending: Boolean? = false,
        trashed: Boolean = false,
        fileBytes: Long? = 100L,
        indexedBytes: Long = 100L,
        expectedBytes: Long = 100L
    ) = placementProblem(inFolder, pending, trashed, fileBytes, indexedBytes, expectedBytes)

    @Test
    fun onlyACompletePublishedCopyMayReplaceTheOriginal() {
        assertNull(problem())
        assertNotNull(problem(inFolder = false))
        assertNotNull(problem(pending = true))
        assertNotNull(problem(pending = null))
        assertNotNull(problem(trashed = true))
        assertNotNull(problem(fileBytes = 99L))
        assertNotNull(problem(fileBytes = null))
        assertNotNull(problem(indexedBytes = 0L))
        assertNotNull(problem(fileBytes = 0L, indexedBytes = 0L, expectedBytes = 0L))
    }

    @Test
    fun publishesWithTheOriginalDateInOneStep() {
        val calls = mutableListOf<Long?>()
        assertTrue(publishKeepingDateAdded(1_700L) { calls += it; 1 })
        assertEquals(listOf<Long?>(1_700L), calls)
    }

    @Test
    fun stillPublishesWhenAndroidRefusesTheDate() {
        val calls = mutableListOf<Long?>()
        assertTrue(publishKeepingDateAdded(1_700L) { calls += it; if (it != null) error("read-only") else 1 })
        assertEquals(listOf(1_700L, null), calls)
        assertTrue(publishKeepingDateAdded(1_700L) { if (it != null) 0 else 1 })
    }

    @Test
    fun reportsACopyThatCouldNotBePublished() {
        assertFalse(publishKeepingDateAdded(1_700L) { 0 })
        assertFalse(publishKeepingDateAdded(null) { 0 })
    }

    @Test
    fun reportsDatesAndroidDidNotTakeOver() {
        assertNull(positionProblem(100L, 100L, 50L, 50L))
        assertNull("nothing to compare with", positionProblem(null, 999L, null, 999L))
        assertNotNull(positionProblem(100L, 999L, 50L, 50L))
        assertNotNull(positionProblem(100L, 100L, 50L, 999L))
        assertNotNull(positionProblem(100L, null, 50L, 50L))
    }
}
