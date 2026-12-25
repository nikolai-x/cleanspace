package com.cleanspace.app

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.net.Uri
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.view.Window
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.cleanspace.app.ui.CleanSpaceUiState
import com.cleanspace.app.ui.CompressedVideoRecord
import com.cleanspace.app.ui.components.CalmBackdrop
import com.cleanspace.app.ui.components.SelectionBar
import com.cleanspace.app.ui.components.glassSource
import com.cleanspace.app.ui.screens.BiggestAppsScreen
import com.cleanspace.app.ui.screens.BrowseMediaScreen
import com.cleanspace.app.ui.screens.CardListScreen
import com.cleanspace.app.ui.screens.CompressionsScreen
import com.cleanspace.app.ui.screens.FoldersScreen
import com.cleanspace.app.ui.screens.HistoryScreen
import com.cleanspace.app.ui.screens.HomeScreen
import com.cleanspace.app.ui.screens.MonthViewScreen
import com.cleanspace.app.ui.screens.SetReviewScreen
import com.cleanspace.app.ui.screens.SettingsScreen
import com.cleanspace.app.ui.screens.SetupScreen
import com.cleanspace.app.ui.screens.TrashScreen
import com.cleanspace.app.ui.theme.CleanSpaceTheme
import com.cleanspace.core.model.Batch
import com.cleanspace.core.model.CleanupCard
import com.cleanspace.core.model.MediaItem
import com.cleanspace.core.model.MediaType
import com.cleanspace.core.model.TrashEntry
import com.cleanspace.core.rules.DetectionEngine
import com.cleanspace.core.rules.FolderBrowser
import com.cleanspace.platform.analyzer.AndroidAnalyzer
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog

/**
 * Draws the main screens with made-up files and saves them to app/build/screens, to judge the interface
 * without a phone. Also fails when a screen cannot be drawn at all.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xhdpi", application = Application::class)
class ScreenPicturesTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private val now = System.currentTimeMillis()
    private val day = 86_400_000L
    private val out = File("build/screens").apply { mkdirs() }
    private val analyzer by lazy { AndroidAnalyzer(app) }

    private val pictures by lazy {
        List(8) { index ->
            val file = File(app.cacheDir, "sample$index.jpg")
            val bitmap = Bitmap.createBitmap(360, 360, Bitmap.Config.ARGB_8888)
            val hue = index * 47f
            val top = android.graphics.Color.HSVToColor(floatArrayOf(hue % 360, .35f, .85f))
            val bottom = android.graphics.Color.HSVToColor(floatArrayOf((hue + 50) % 360, .5f, .35f))
            Canvas(bitmap).apply {
                drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, 0f, 360f, top, bottom, Shader.TileMode.CLAMP) })
                drawCircle(90f + index * 25, 110f, 38f, Paint().apply { color = 0xCCFFF2D0.toInt() })
            }
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it) }
            Uri.fromFile(file).toString()
        }
    }

    private fun item(n: Int, folder: String, name: String, type: MediaType, mb: Double, daysAgo: Int, hash: String? = null) = MediaItem(
        id = "id$n",
        uri = pictures[n % pictures.size],
        path = "${FolderBrowser.ROOT}/$folder/$name",
        displayName = name,
        mimeType = when (type) { MediaType.VIDEO -> "video/mp4"; MediaType.PHOTO -> "image/jpeg"; else -> "application/pdf" },
        type = type,
        sizeBytes = (mb * 1024 * 1024).toLong(),
        dateTakenMillis = now - daysAgo * day,
        dateModifiedMillis = now - daysAgo * day,
        width = if (type == MediaType.VIDEO) 3840 else 4000,
        height = if (type == MediaType.VIDEO) 2160 else 3000,
        durationMillis = if (type == MediaType.VIDEO) 95_000L else 0L,
        partialHash = hash, fullSha256 = hash,
        dHash = if (type == MediaType.FILE) null else (n / 3) * 0x0F0F_1234_5678L + n % 3,
        sharpness = 100.0 + n, meanBrightness = 120.0, brightPixelRatio = 0.05, edgeDensity = 0.2
    )

    private val items by lazy {
        val whatsapp = "Android/media/com.whatsapp/WhatsApp/Media"
        buildList {
            repeat(9) { add(item(size, "DCIM/Camera", "2025${10 + it % 3}1${it}_14305$it.mp4", MediaType.VIDEO, 1400.0 - it * 130, it * 19)) }
            repeat(5) { add(item(size, "$whatsapp/WhatsApp Video", "VID-2025110$it-WA000$it.mp4", MediaType.VIDEO, 180.0 - it * 22, 20 + it * 9)) }
            repeat(18) { add(item(size, "DCIM/Camera", "IMG_2025111${it % 10}_10$it.jpg", MediaType.PHOTO, 5.2, 12 + it / 3 * 6)) }
            repeat(8) { add(item(size, "$whatsapp/WhatsApp Images", "IMG-2025100$it-WA001$it.jpg", MediaType.PHOTO, 0.9, 40 + it)) }
            repeat(3) { add(item(size, "DCIM/Camera", "copy_$it.jpg", MediaType.PHOTO, 6.0, 30, hash = "same")) }
            repeat(7) { add(item(size, "Pictures/Screenshots", "Screenshot_2025120$it.png", MediaType.PHOTO, 1.8, 15 + it * 12)) }
            repeat(6) { add(item(size, "Download", listOf("Invoice.pdf", "Manual.pdf", "Lease contract.pdf", "Tickets.pdf", "Slides.pdf", "Backup.zip")[it], MediaType.FILE, 60.0 - it * 9, 25 + it * 30)) }
        }
    }

    private val state by lazy {
        val trash = List(3) {
            TrashEntry("t$it", "gone$it", "2025090${it}_holiday.mp4", "${FolderBrowser.ROOT}/DCIM/Camera/2025090${it}_holiday.mp4", pictures[(it + 3) % pictures.size], null,
                true, "b1", (420L - it * 90) * 1024 * 1024, now - 3 * day, now + (27 - it) * day)
        }
        CleanSpaceUiState(
            settingsLoaded = true, isLibraryLoaded = true,
            allItemsById = items.associateBy { it.id },
            snapshot = DetectionEngine.analyzeLibrary(items, emptyMap(), emptySet(), emptyList(), nowMillis = now),
            activeTrash = trash,
            batches = listOf(Batch("b1", now - 3 * day, CleanupCard.LARGE_VIDEOS, "Large videos", 3, trash.sumOf { it.sizeBytes })),
            compressedHistory = listOf(record(0, private = true), record(1, private = false)),
            hasMediaPermission = true, hasAllFilesPermission = true, hasManageMediaPermission = true, hasUsagePermission = true,
            deviceTotalBytes = 256L shl 30, deviceFreeBytes = 31L shl 30, totalMediaCount = items.size
        )
    }

    private fun record(n: Int, private: Boolean): CompressedVideoRecord {
        val original = items[n]
        val copy = original.copy(id = if (private) "own_x$n" else original.id, sizeBytes = original.sizeBytes / 4)
        return CompressedVideoRecord(
            "r$n", original.id, original.displayName, "1080p HEVC", original.sizeBytes, copy.sizeBytes,
            original.sizeBytes - copy.sizeBytes, copy.uri, copy.path, now, originalUri = original.uri,
            originalPath = original.path, originalItem = original, outputItem = copy
        )
    }

    private fun settle(rounds: Int = 40) = repeat(rounds) {
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(40))
        // Without a real frame loop, changes made outside composition have to be announced.
        androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
        Thread.sleep(20)
    }

    /** Presses the button that carries this text or description. */
    private fun press(root: View, label: String) {
        fun views(view: View): List<View> =
            listOf(view) + ((view as? ViewGroup)?.let { group -> List(group.childCount) { views(group.getChildAt(it)) }.flatten() }.orEmpty())
        fun nodes(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::nodes)
        val button = views(root).filterIsInstance<RootForTest>()
            .flatMap { nodes(it.semanticsOwner.rootSemanticsNode) }
            .first { node ->
                val config = node.config
                SemanticsActions.OnClick in config && (
                    config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().contains(label) ||
                        config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == label })
            }
        button.config[SemanticsActions.OnClick].action!!.invoke()
        settle(10)
    }

    private fun save(name: String, window: Window) {
        val view = window.decorView
        assertTrue(name, view.width > 0 && view.height > 0)
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        var copied = -1
        android.view.PixelCopy.request(window, bitmap, { copied = it }, android.os.Handler(Looper.getMainLooper()))
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue("$name could not be copied: $copied", copied == android.view.PixelCopy.SUCCESS)
        File(out, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun draw(name: String, afterwards: (ComponentActivity) -> Unit = {}, content: @Composable () -> Unit) {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val activity = controller.get()
        activity.setContent {
            CleanSpaceTheme { Box(Modifier.fillMaxSize()) { CalmBackdrop(); content() } }
        }
        // Pictures and lists are prepared on background threads.
        settle()
        save(name, activity.window)
        afterwards(activity)
        controller.pause().stop().destroy()
    }

    @Composable
    private fun Home(state: CleanSpaceUiState) = HomeScreen(state, false, {}, {}, {}, {}, {}, {}, {}, {}, {}, {})

    @Composable
    private fun Browse(type: MediaType?, state: CleanSpaceUiState = this.state) = BrowseMediaScreen(
        type, state = state, onBack = {}, onToggleSelect = {}, onSelectAll = {}, onDeselectAll = {},
        onSetDecision = { _, _ -> }, onShrinkVideo = { _, _ -> }, onMoveToTrash = {}, onOpenCompressions = {}
    )

    @Composable
    private fun Card(card: CleanupCard) = CardListScreen(
        card, false, state, analyzer, {}, {}, {}, {}, {}, {}, { _, _ -> }, {}, { _, _ -> }, {}, { _, _, _, _ -> }, {}, { _, _ -> }
    )

    /** One test on purpose: Compose keeps the frame clock of the first test, so later ones would stand still. */
    @Test
    fun drawsEveryScreen() {
        home()
        timeline()
        videos()
        files()
        selection()
        folders()
        appFiles()
        largeVideos()
        screenshots()
        received()
        duplicates()
        month()
        compressions()
        trash()
        settings()
        history()
        setup()
        RuntimeEnvironment.setQualifiers("w400dp-h1500dp-xhdpi")
        homeLong()
    }

    private fun home() = draw("01_home") { Home(state) }
    private fun homeLong() = draw("01b_home_long") { Home(state) }
    private fun timeline() = draw("02_timeline") { Home(state.copy(homeTab = 1)) }
    private fun videos() = draw("03_videos") { Browse(MediaType.VIDEO) }
    private fun files() = draw("04_files") { Browse(MediaType.FILE) }
    private fun selection() = draw("05_selection") {
        val selected = items.take(3)
        val backdrop = com.cleanspace.app.ui.components.rememberGlassBackdrop()
        Box(Modifier.fillMaxSize().glassSource(backdrop)) {
            Browse(MediaType.VIDEO, state.copy(selectedForRemoval = selected.map { it.id }.toSet()))
        }
        Box(Modifier.fillMaxSize(), Alignment.BottomCenter) { SelectionBar(selected, null, {}, {}, {}, {}, {}, backdrop) }
    }
    private fun folders() = draw("06_folders") { FoldersScreen(null, state, {}, {}, {}, {}) }
    private fun appFiles() = draw("07_app_files") { BiggestAppsScreen(state, {}, {}, {}, {}, {}, {}, {}, { _, _ -> }, {}, {}) }
    private fun largeVideos() = draw("08_large_videos") { Card(CleanupCard.LARGE_VIDEOS) }
    private fun screenshots() = draw("09_screenshots") { Card(CleanupCard.SCREENSHOTS) }
    private fun received() = draw("10_received") { Card(CleanupCard.NOT_FROM_CAMERA) }
    private fun duplicates() = draw("11_duplicates") {
        val groups = state.snapshot!!.exactDuplicateGroups
        SetReviewScreen(CleanupCard.EXACT_DUPLICATES, groups.first().id, groups, null, null, {}, state, analyzer, {}, {}, {}, null,
            { _, _ -> }, { _, _ -> }, { _, _, _, _ -> }, {}, { _, _ -> })
    }
    private fun month() = draw("12_month") {
        MonthViewScreen(state.snapshot!!.monthSummaries.first().key, state, {}, {}, {}, {}, {}, {}, { _, _ -> }, {}, {}, {})
    }
    private fun compressions() = draw("13_compressions") {
        CompressionsScreen(state, null, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {})
    }
    private fun trash() {
        val deleted = mutableListOf<List<String>>()
        draw("14_trash", afterwards = { activity ->
            val second = state.activeTrash[1]
            press(activity.window.decorView, "Delete ${second.displayName} permanently")
            assertTrue("Nothing may be deleted before the question is answered", deleted.isEmpty())
            val question = ShadowDialog.getLatestDialog().window!!
            save("14b_trash_question", question)
            press(question.decorView, "Delete permanently")
            assertEquals(listOf(listOf(second.id)), deleted)

            press(activity.window.decorView, "Delete these")
            press(ShadowDialog.getLatestDialog().window!!.decorView, "Cancel")
            assertEquals("Cancel must not delete anything", 1, deleted.size)
        }) { TrashScreen(state, {}, {}, { deleted += it }) }
    }
    private fun settings() = draw("15_settings") { SettingsScreen(state, {}, {}, {}, {}, {}, {}, {}, {}, {}) }
    private fun history() = draw("16_history") { HistoryScreen(state, {}, {}) }
    private fun setup() = draw("17_setup") { SetupScreen(state.copy(hasMediaPermission = false, hasAllFilesPermission = false), {}, {}, {}, {}, {}, {}, {}, {}) }
}
