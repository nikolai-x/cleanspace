package com.cleanspace.core

import com.cleanspace.core.model.MediaItem
import com.cleanspace.core.model.MediaType
import com.cleanspace.core.rules.FileKinds
import com.cleanspace.core.rules.FolderBrowser
import com.cleanspace.core.rules.MediaSort
import com.cleanspace.core.rules.MediaSources
import com.cleanspace.core.rules.sortMedia
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull

class LibraryBrowsingTest {
    private val root = FolderBrowser.ROOT
    private val waMedia = "$root/Android/media/com.whatsapp/WhatsApp/Media"

    private fun item(folder: String, name: String, size: Long = 10, modified: Long = 0) = TestItems.item(folder, name, size, modified)

    @Test fun sortsBySizeAndByTheDateInTheFileName() {
        val old = item("$root/Download", "IMG-20200101-WA0001.jpg", size = 5, modified = 9_999_999_999_999)
        val new = item("$root/Download", "plain.jpg", size = 1, modified = 1_700_000_000_000)
        val list = listOf(new, old)
        assertEquals(listOf(old, new), sortMedia(list, MediaSort.LARGEST) { it })
        assertEquals(listOf(new, old), sortMedia(list, MediaSort.NEWEST) { it })
        assertEquals(listOf(old, new), sortMedia(list, MediaSort.OLDEST) { it })
    }

    @Test fun sortingByDateStaysFastOnALargeLibrary() {
        val many = List(60_000) { item("$root/$it", "holiday-video-number-$it-of-many-files.mp4", modified = (it * 7919L) % 60_000 + 1) }
        val start = System.nanoTime()
        sortMedia(many, MediaSort.NEWEST) { it }
        assertEquals(true, (System.nanoTime() - start) / 1_000_000 < 3_000)
    }

    @Test fun namesTheSource() {
        fun source(folder: String, name: String = "a.jpg") = MediaSources.of(item(folder, name))
        assertEquals("WhatsApp", source("$waMedia/WhatsApp Video"))
        assertEquals("WhatsApp", source("$root/WhatsApp/Media"))
        assertEquals("Telegram", source("$root/Pictures/Telegram"))
        assertEquals("Camera", source("$root/DCIM/Camera"))
        assertEquals("Screenshots", source("$root/DCIM/Screenshots"))
        assertEquals("Downloads", source("$root/Download", "whatsapp-backup.pdf"))
        assertEquals("App: com.spotify.music", source("$root/Android/media/com.spotify.music/x"))
        assertEquals("Other folders", source("$root/Music"))
        assertEquals(true, MediaSources.isApp("WhatsApp"))
        assertEquals(false, MediaSources.isApp("Downloads"))
    }

    @Test fun listsFoldersBiggestFirstAndSkipsEmptySteps() {
        val items = listOf(
            item("$waMedia/WhatsApp Video", "a.mp4", 100),
            item("$waMedia/WhatsApp Video/Sent", "b.mp4", 50),
            item("$waMedia/WhatsApp Images", "c.jpg", 30),
            item("/sdcard/Download", "d.pdf", 20),
            item(root, "e.txt", 1)
        )
        val top = FolderBrowser.list(items, root)
        assertEquals(listOf("Android › media › com.whatsapp › WhatsApp › Media", "Download"), top.folders.map { it.name })
        assertEquals(180L, top.folders[0].totalBytes)
        assertEquals(waMedia, top.folders[0].path)
        assertEquals(listOf("e.txt"), top.filesHere.map { it.displayName })

        val inside = FolderBrowser.list(items, waMedia)
        assertEquals(listOf("WhatsApp Video", "WhatsApp Images"), inside.folders.map { it.name })
        assertEquals(listOf(true, false), inside.folders.map { it.hasSubfolders })
        assertEquals(1, FolderBrowser.list(items, "$waMedia/WhatsApp Video").filesHere.size)
    }

    @Test fun recognisesPdfsEvenWithoutAName() {
        val pdf = "%PDF-1.7\n".toByteArray()
        assertEquals("application/pdf", FileKinds.mimeType("DOC-20240101-WA0003", "application/octet-stream", pdf))
        assertEquals("application/pdf", FileKinds.mimeType("ticket.bin", "", "\uFEFF%PDF-1.4".toByteArray()))
        assertEquals("application/pdf", FileKinds.mimeType("Invoice.PDF", "*/*", null))
        assertEquals("image/jpeg", FileKinds.mimeType("photo", "image/jpeg", ByteArray(4)))
        assertNull(FileKinds.mimeType("mystery", "*/*", ByteArray(4)))
    }
}

private object TestItems {
    private var next = 0
    fun item(folder: String, name: String, size: Long, modified: Long) = MediaItem(
        id = "i${next++}", uri = "content://x", path = "$folder/$name", displayName = name,
        type = MediaType.PHOTO, mimeType = "image/jpeg", sizeBytes = size, dateModifiedMillis = modified, dateTakenMillis = null
    )
}
