package com.cleanspace.platform.trash

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MediaTrashStateTest {
    @Test
    fun somethingRestoredInTheGalleryIsNeverTreatedAsTrash() {
        for (access in listOf(true, false)) for (mounted in listOf(true, false)) {
            assertEquals(MediaTrashState.RESTORED, mediaTrashState(false, access, mounted))
            assertEquals(MediaTrashState.IN_TRASH, mediaTrashState(true, access, mounted))
        }
    }

    @Test
    fun aMissingRowOnlyCountsAsGoneWhenItWouldBeVisible() {
        assertEquals(MediaTrashState.GONE, mediaTrashState(null, canSeeAllMedia = true, volumeMounted = true))
        assertEquals(MediaTrashState.UNKNOWN, mediaTrashState(null, canSeeAllMedia = false, volumeMounted = true))
        assertEquals(MediaTrashState.UNKNOWN, mediaTrashState(null, canSeeAllMedia = true, volumeMounted = false))
    }

    @Test
    fun mapsPathsToMediaStoreVolumes() {
        assertEquals("external_primary", mediaVolumeOf("/storage/emulated/0/DCIM/Camera/a.mp4"))
        assertEquals("1a2b-3c4d", mediaVolumeOf("/storage/1A2B-3C4D/DCIM/a.mp4"))
        assertNull(mediaVolumeOf(""))
    }
}
