package com.personal.storagecleaner.domain

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest

interface Sha256Hasher {
    fun sha256(path: String): String?
}

class StreamingSha256Hasher : Sha256Hasher {
    override fun sha256(path: String): String? {
        val file = File(path)
        if (!file.exists() || !file.isFile || !file.canRead()) return null
        return runCatching {
            val digest = MessageDigest.getInstance("SHA-256")
            val buffer = ByteArray(64 * 1024)
            FileInputStream(file).use { input ->
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    digest.update(buffer, 0, read)
                }
            }
            digest.digest().joinToString("") { "%02x".format(it) }
        }.getOrNull()
    }
}

interface ImageDHasher {
    fun computeDHash(path: String): Long?
}

/**
 * 64-bit Difference Hash (dHash) computed on a 9x8 grayscale downsampled image.
 * Pure bit-level comparison via Hamming distance (0 = identical, <= 8 = near-identical).
 */
object PerceptualHash {

    fun hammingDistance(a: Long, b: Long): Int = java.lang.Long.bitCount(a xor b)

    /**
     * Computes a 64-bit dHash from an 8-row by 9-column luminance grid (row-major, length 72).
     */
    fun computeFromGrayscale9x8(luminance9x8: IntArray): Long {
        require(luminance9x8.size == 72) { "Expected 9x8 (72) luminance values" }
        var hash = 0L
        var bitIndex = 0
        for (row in 0 until 8) {
            val rowOffset = row * 9
            for (col in 0 until 8) {
                if (luminance9x8[rowOffset + col] > luminance9x8[rowOffset + col + 1]) {
                    hash = hash or (1L shl bitIndex)
                }
                bitIndex++
            }
        }
        return hash
    }
}

class AndroidImageDHasher : ImageDHasher {
    override fun computeDHash(path: String): Long? {
        val file = File(path)
        if (!file.exists() || !file.canRead()) return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            val sampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, 36, 32)
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = BitmapFactory.decodeFile(path, decodeOpts) ?: return null
            val scaled = Bitmap.createScaledBitmap(decoded, 9, 8, true)
            if (scaled !== decoded) decoded.recycle()

            val luminance = IntArray(72)
            for (y in 0 until 8) {
                for (x in 0 until 9) {
                    val px = scaled.getPixel(x, y)
                    val r = (px shr 16) and 0xFF
                    val g = (px shr 8) and 0xFF
                    val b = px and 0xFF
                    luminance[y * 9 + x] = (r * 299 + g * 587 + b * 114) / 1000
                }
            }
            scaled.recycle()
            PerceptualHash.computeFromGrayscale9x8(luminance)
        }.getOrNull()
    }

    private fun calculateInSampleSize(width: Int, height: Int, reqW: Int, reqH: Int): Int {
        var inSampleSize = 1
        while (width / (inSampleSize * 2) >= reqW && height / (inSampleSize * 2) >= reqH) {
            inSampleSize *= 2
        }
        return inSampleSize
    }
}
