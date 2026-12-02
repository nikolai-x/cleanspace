package com.personal.storagecleaner.domain

import com.personal.storagecleaner.data.db.FileCategory
import com.personal.storagecleaner.data.db.PreferenceStatDao
import com.personal.storagecleaner.data.db.PreferenceStatEntity

/**
 * Lightweight Personal Preference Learning (no custom model training):
 * Tracks what the user keeps vs. removes per (category, bucketName) and returns a
 * gentle priority multiplier (0.65..1.35) so future recommendations adapt over time.
 *
 * SAFETY RULE: Preferences ONLY adjust ranking order — they NEVER override uniqueness
 * protection or explicit PROTECTED rules.
 */
class PersonalPreferenceLearner(
    private val dao: PreferenceStatDao
) {

    companion object {
        fun keyFor(category: FileCategory, bucketName: String): String =
            "${category.name}::${bucketName.trim().lowercase()}"

        /**
         * Pure-Kotlin Laplace-smoothed ranking multiplier:
         * - Neutral (no history): 1.0
         * - Frequently removed bucket: up to 1.35
         * - Frequently kept bucket: down to 0.65
         */
        fun computeMultiplier(keptCount: Int, removedCount: Int): Double {
            val total = keptCount + removedCount
            if (total <= 0) return 1.0
            // Laplace prior (alpha = 2, beta = 2) avoids overfitting on 1-2 decisions
            val removeRate = (removedCount + 2.0) / (total + 4.0)
            // Map [0.0..1.0] around 0.5 -> [0.65..1.35]
            return (1.0 + (removeRate - 0.5) * 0.70).coerceIn(0.65, 1.35)
        }
    }

    suspend fun recordKept(category: FileCategory, bucketName: String) {
        val key = keyFor(category, bucketName)
        val existing = dao.getByKey(key)
        dao.upsert(
            PreferenceStatEntity(
                prefKey = key,
                category = category,
                bucketName = bucketName,
                keptCount = (existing?.keptCount ?: 0) + 1,
                removedCount = existing?.removedCount ?: 0,
                updatedAtMillis = System.currentTimeMillis()
            )
        )
    }

    suspend fun recordRemoved(category: FileCategory, bucketName: String) {
        val key = keyFor(category, bucketName)
        val existing = dao.getByKey(key)
        dao.upsert(
            PreferenceStatEntity(
                prefKey = key,
                category = category,
                bucketName = bucketName,
                keptCount = existing?.keptCount ?: 0,
                removedCount = (existing?.removedCount ?: 0) + 1,
                updatedAtMillis = System.currentTimeMillis()
            )
        )
    }

    suspend fun loadMultipliers(): Map<String, Double> {
        return dao.getAll().associate { stat ->
            stat.prefKey to computeMultiplier(stat.keptCount, stat.removedCount)
        }
    }
}
