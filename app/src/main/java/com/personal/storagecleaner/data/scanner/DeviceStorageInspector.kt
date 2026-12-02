package com.personal.storagecleaner.data.scanner

import android.os.Environment
import android.os.StatFs

data class DeviceStorageStats(
    val totalBytes: Long = 0L,
    val usedBytes: Long = 0L,
    val availableBytes: Long = 0L
) {
    val usedFraction: Float
        get() = if (totalBytes > 0L) (usedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
}

object DeviceStorageInspector {
    fun readStats(): DeviceStorageStats {
        return runCatching {
            val stat = StatFs(Environment.getDataDirectory().path)
            val total = stat.totalBytes
            val avail = stat.availableBytes
            val used = (total - avail).coerceAtLeast(0L)
            DeviceStorageStats(totalBytes = total, usedBytes = used, availableBytes = avail)
        }.getOrDefault(DeviceStorageStats())
    }
}
