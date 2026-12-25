package com.cleanspace.app

import android.Manifest
import android.app.Application
import android.content.ContentValues
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.cleanspace.app.ui.CleanSpaceViewModel
import com.cleanspace.core.model.MediaItem
import com.cleanspace.core.model.MediaType
import com.cleanspace.platform.compressor.CompressedVideoRecord
import com.cleanspace.platform.compressor.PrivateCopies
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Keeps a smaller copy and undoes it against Android's real media list, and checks the dates galleries sort by. */
@RunWith(AndroidJUnit4::class)
class GalleryPositionTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app = instrumentation.targetContext.applicationContext as Application
    private val resolver = app.contentResolver
    private val scope = CoroutineScope(Dispatchers.Default)
    private val created = mutableListOf<Uri>()

    private val addedSeconds = 1_600_000_000L
    private val modifiedSeconds = 1_590_000_000L

    @Before
    fun grantAccess() {
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            instrumentation.uiAutomation.grantRuntimePermission(app.packageName, Manifest.permission.READ_MEDIA_VIDEO)
            instrumentation.uiAutomation.grantRuntimePermission(app.packageName, Manifest.permission.READ_MEDIA_IMAGES)
        }
        shell("appops set --uid ${app.packageName} MANAGE_EXTERNAL_STORAGE allow")
        shell("appops set ${app.packageName} MANAGE_MEDIA allow")
    }

    @After
    fun cleanUp() {
        scope.cancel()
        created.forEach { runCatching { resolver.delete(it, null, null) } }
    }

    @Test
    fun keptCopyTakesTheOriginalsDatesAndUndoBringsTheOriginalBack() {
        val originalUri = insertOldVideo()
        assertEquals("date added can be set while pending", addedSeconds, column(originalUri, MediaStore.MediaColumns.DATE_ADDED))

        instrumentation.runOnMainSync { viewModel = CleanSpaceViewModel(app) }
        scope.launch { viewModel.uiState.collect {} }
        val original = runBlocking { viewModel.mediaLibrary.readPublishedVideo(originalUri)!! }
        waitFor("the scan to find the original") { original.id in viewModel.uiState.value.allItemsById }

        val copy = privateCopy()
        val before = videoCount()
        viewModel.compressionStore.markCompleted("test", record(original, copy))
        assertEquals("an undecided copy is not in the gallery", before, videoCount())

        viewModel.keepCompressedCopy("test")
        waitFor("the smaller copy to be kept") { stored("test").replacedInPlace && column(originalUri, MediaStore.MediaColumns.SIZE) == copy.sizeBytes }
        // The same gallery entry with the same dates: nothing a gallery could sort differently.
        assertEquals(originalUri.toString(), stored("test").outputUri)
        assertEquals("no entry was added or removed", before, videoCount())
        assertDates(originalUri)
        assertEquals(original.displayName, text(originalUri, MediaStore.MediaColumns.DISPLAY_NAME))
        assertTrue(File(original.path).readBytes().all { it == 2.toByte() })
        waitFor("the private file to be gone") { !File(copy.path).exists() }
        val held = runBlocking { viewModel.trash.listActiveTrash() }.single(stored("test")::isOriginalIn)
        assertTrue(File(held.holdingPath!!).readBytes().let { bytes -> bytes.size == 4_000 && bytes.all { it == 1.toByte() } })

        viewModel.undoKeepCompressedCopy("test")
        waitFor("the original to be back") { column(originalUri, MediaStore.MediaColumns.SIZE) == original.sizeBytes }
        waitFor("the backup to be gone") { !File(held.holdingPath!!).exists() }
        assertTrue(File(original.path).readBytes().all { it == 1.toByte() })
        assertEquals(before, videoCount())
        assertDates(originalUri)
        assertTrue("the smaller copy waits for a new decision", stored("test").privateCopyExists())
    }

    private lateinit var viewModel: CleanSpaceViewModel

    private fun stored(id: String) = viewModel.compressionStore.history.value.first { it.id == id }

    private fun assertDates(uri: Uri) {
        assertEquals("date added", addedSeconds, column(uri, MediaStore.MediaColumns.DATE_ADDED))
        assertEquals("date modified", modifiedSeconds, column(uri, MediaStore.MediaColumns.DATE_MODIFIED))
    }

    private fun insertOldVideo(): Uri {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "position_test_${System.nanoTime()}.mp4")
            put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "DCIM/Camera/")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values)!!
        created += uri
        resolver.openOutputStream(uri, "w")!!.use { it.write(ByteArray(4_000) { 1 }) }
        assertTrue(File(text(uri, MediaStore.MediaColumns.DATA)!!).setLastModified(modifiedSeconds * 1000L))
        val publish = ContentValues().apply {
            put(MediaStore.MediaColumns.IS_PENDING, 0)
            put(MediaStore.MediaColumns.DATE_ADDED, addedSeconds)
        }
        assertEquals(1, resolver.update(uri, publish, null, null))
        return uri
    }

    private fun privateCopy(): MediaItem {
        val unfinished = PrivateCopies.newUnfinishedFile(PrivateCopies.folder(app))
        unfinished.writeBytes(ByteArray(1_000) { 2 })
        val name = "position_test_${System.nanoTime()}_1080p_hevc.mp4"
        val (id, file) = PrivateCopies.finish(unfinished, name, modifiedSeconds * 1000L)
        return MediaItem(
            id = id,
            uri = Uri.fromFile(file).toString(),
            path = file.absolutePath,
            displayName = name,
            mimeType = "video/mp4",
            type = MediaType.VIDEO,
            sizeBytes = file.length(),
            dateModifiedMillis = file.lastModified(),
            isMediaStoreIndexed = false
        )
    }

    private fun record(original: MediaItem, copy: MediaItem) = CompressedVideoRecord(
        id = "test",
        originalItemId = original.id,
        displayName = original.displayName,
        targetLabel = "1080p HEVC",
        originalBytes = original.sizeBytes,
        shrunkBytes = copy.sizeBytes,
        savedBytes = original.sizeBytes - copy.sizeBytes,
        outputUri = copy.uri,
        outputPath = copy.path,
        completedAtMillis = System.currentTimeMillis(),
        originalUri = original.uri,
        originalPath = original.path,
        originalItem = original,
        outputItem = copy
    )

    private fun text(uri: Uri, column: String): String? =
        resolver.query(uri, arrayOf(column), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }

    private fun column(uri: Uri, column: String): Long? = text(uri, column)?.toLongOrNull()

    private fun videoCount(): Int =
        resolver.query(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, arrayOf(MediaStore.MediaColumns._ID), null, null, null)!!
            .use { it.count }

    private fun shell(command: String) {
        ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command))
            .use { it.readBytes() }
    }

    private fun waitFor(what: String, condition: () -> Boolean) {
        val end = System.currentTimeMillis() + 30_000L
        while (!condition()) {
            check(System.currentTimeMillis() < end) { "Timed out waiting for $what" }
            Thread.sleep(200)
        }
    }
}
