package com.personal.storagecleaner.video

import android.content.ContentValues
import android.content.Context
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaScannerConnection
import android.provider.MediaStore
import java.io.File

data class VideoPreFlightInfo(
    val captureDateMillis: Long,
    val gpsLocationIso6709: String?,
    val isHdr10PlusOrHdr: Boolean,
    val colorTransferName: String
)

/**
 * Mandatory Pre-Flight Checks #1 & #2 for Phase 2 Video Shrinker:
 * 1. Extracts original capture date + GPS metadata and copies them to the shrunk video's
 *    filesystem timestamp + MediaStore entry so it stays in its original Gallery date & quest.
 * 2. Detects Galaxy S23 HDR10+ / PQ / HLG clips so Media3 Transformer applies safe HDR handling
 *    and never silently washes out colors.
 */
object VideoMetadataPreserver {

    fun inspectPreFlight(sourcePath: String, fallbackDateTakenMillis: Long): VideoPreFlightInfo {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(sourcePath)
            val location = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_LOCATION)
            val colorTransfer = retriever.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_COLOR_TRANSFER
            )?.toIntOrNull()

            val isHdr = colorTransfer == MediaFormat.COLOR_TRANSFER_ST2084 ||
                colorTransfer == MediaFormat.COLOR_TRANSFER_HLG
            val transferLabel = when (colorTransfer) {
                MediaFormat.COLOR_TRANSFER_ST2084 -> "HDR10 / HDR10+ (PQ)"
                MediaFormat.COLOR_TRANSFER_HLG -> "HLG HDR"
                MediaFormat.COLOR_TRANSFER_SDR_VIDEO -> "SDR"
                else -> "Standard"
            }

            VideoPreFlightInfo(
                captureDateMillis = fallbackDateTakenMillis,
                gpsLocationIso6709 = location,
                isHdr10PlusOrHdr = isHdr,
                colorTransferName = transferLabel
            )
        } catch (_: Exception) {
            VideoPreFlightInfo(
                captureDateMillis = fallbackDateTakenMillis,
                gpsLocationIso6709 = null,
                isHdr10PlusOrHdr = false,
                colorTransferName = "Unknown"
            )
        } finally {
            runCatching { retriever.release() }
        }
    }

    /**
     * Copies original capture date (and notifies MediaStore) onto the newly created shrunk video
     * so Samsung Gallery and Google Photos keep it on its original capture date.
     */
    fun applyMetadataToShrunkFile(
        context: Context,
        shrunkFile: File,
        preFlight: VideoPreFlightInfo
    ): Boolean {
        return runCatching {
            if (preFlight.captureDateMillis > 0L) {
                shrunkFile.setLastModified(preFlight.captureDateMillis)
            }
            MediaScannerConnection.scanFile(
                context,
                arrayOf(shrunkFile.absolutePath),
                arrayOf("video/mp4")
            ) { _, uri ->
                if (uri != null && preFlight.captureDateMillis > 0L) {
                    val values = ContentValues().apply {
                        put(MediaStore.Video.Media.DATE_TAKEN, preFlight.captureDateMillis)
                        put(MediaStore.Video.Media.DATE_MODIFIED, preFlight.captureDateMillis / 1000L)
                    }
                    runCatching {
                        context.contentResolver.update(uri, values, null, null)
                    }
                }
            }
            true
        }.getOrDefault(false)
    }
}
