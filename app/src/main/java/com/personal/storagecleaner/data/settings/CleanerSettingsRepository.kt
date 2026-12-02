package com.personal.storagecleaner.data.settings

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore by preferencesDataStore(name = "cleaner_settings")

data class CleanerSettings(
    /** Minimum file size in KB to consider for duplicate hashing (default 50 KB). */
    val minDuplicateSizeKb: Long = 50L,
    /** Age in days after which screenshots gain higher delete probability (default 60 days). */
    val screenshotOldAgeDays: Int = 60,
    /** Minimum video size in MB to surface in Large Videos quick-win filter (default 100 MB). */
    val largeVideoThresholdMb: Long = 100L,
    /** Recently modified/viewed protection window in hours (default 48 hours). */
    val recentProtectionHours: Int = 48,
    /** Maximum perceptual Hamming distance (out of 64) for WhatsApp Sent <-> Camera match. */
    val whatsAppMatchMaxHamming: Int = 8,
    /** Cumulative bytes actually freed via permanent Trash erasure (distinct from potential/pending). */
    val actuallyFreedBytes: Long = 0L
)

class CleanerSettingsRepository(private val context: Context) {

    private object Keys {
        val MIN_DUPLICATE_SIZE_KB = longPreferencesKey("min_duplicate_size_kb")
        val SCREENSHOT_OLD_AGE_DAYS = intPreferencesKey("screenshot_old_age_days")
        val LARGE_VIDEO_THRESHOLD_MB = longPreferencesKey("large_video_threshold_mb")
        val RECENT_PROTECTION_HOURS = intPreferencesKey("recent_protection_hours")
        val WHATSAPP_MATCH_MAX_HAMMING = intPreferencesKey("whatsapp_match_max_hamming")
        val ACTUALLY_FREED_BYTES = longPreferencesKey("actually_freed_bytes")
    }

    val settingsFlow: Flow<CleanerSettings> = context.settingsDataStore.data.map { prefs ->
        CleanerSettings(
            minDuplicateSizeKb = prefs[Keys.MIN_DUPLICATE_SIZE_KB] ?: 50L,
            screenshotOldAgeDays = prefs[Keys.SCREENSHOT_OLD_AGE_DAYS] ?: 60,
            largeVideoThresholdMb = prefs[Keys.LARGE_VIDEO_THRESHOLD_MB] ?: 100L,
            recentProtectionHours = prefs[Keys.RECENT_PROTECTION_HOURS] ?: 48,
            whatsAppMatchMaxHamming = prefs[Keys.WHATSAPP_MATCH_MAX_HAMMING] ?: 8,
            actuallyFreedBytes = prefs[Keys.ACTUALLY_FREED_BYTES] ?: 0L
        )
    }

    suspend fun recordActuallyFreedBytes(deltaBytes: Long) {
        if (deltaBytes <= 0L) return
        context.settingsDataStore.edit { prefs ->
            val current = prefs[Keys.ACTUALLY_FREED_BYTES] ?: 0L
            prefs[Keys.ACTUALLY_FREED_BYTES] = current + deltaBytes
        }
    }

    suspend fun updateSettings(transform: (CleanerSettings) -> CleanerSettings) {
        context.settingsDataStore.edit { prefs ->
            val current = CleanerSettings(
                minDuplicateSizeKb = prefs[Keys.MIN_DUPLICATE_SIZE_KB] ?: 50L,
                screenshotOldAgeDays = prefs[Keys.SCREENSHOT_OLD_AGE_DAYS] ?: 60,
                largeVideoThresholdMb = prefs[Keys.LARGE_VIDEO_THRESHOLD_MB] ?: 100L,
                recentProtectionHours = prefs[Keys.RECENT_PROTECTION_HOURS] ?: 48,
                whatsAppMatchMaxHamming = prefs[Keys.WHATSAPP_MATCH_MAX_HAMMING] ?: 8,
                actuallyFreedBytes = prefs[Keys.ACTUALLY_FREED_BYTES] ?: 0L
            )
            val updated = transform(current)
            prefs[Keys.MIN_DUPLICATE_SIZE_KB] = updated.minDuplicateSizeKb
            prefs[Keys.SCREENSHOT_OLD_AGE_DAYS] = updated.screenshotOldAgeDays
            prefs[Keys.LARGE_VIDEO_THRESHOLD_MB] = updated.largeVideoThresholdMb
            prefs[Keys.RECENT_PROTECTION_HOURS] = updated.recentProtectionHours
            prefs[Keys.WHATSAPP_MATCH_MAX_HAMMING] = updated.whatsAppMatchMaxHamming
            prefs[Keys.ACTUALLY_FREED_BYTES] = updated.actuallyFreedBytes
        }
    }
}
