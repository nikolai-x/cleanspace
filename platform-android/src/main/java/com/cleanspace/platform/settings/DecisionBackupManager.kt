package com.cleanspace.platform.settings

import com.cleanspace.core.model.DecisionExport
import com.cleanspace.platform.db.CleanSpaceDatabase
import com.cleanspace.platform.db.MonthStatusEntity
import com.cleanspace.platform.db.toCore
import com.cleanspace.platform.db.toEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Exports and imports all user decisions (Keep, Protect, Skipped), done months,
 * and prevent-clutter ticks as a single portable JSON file.
 */
class DecisionBackupManager(
    private val db: CleanSpaceDatabase,
    private val settingsStore: SettingsStore
) {
    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true }

    suspend fun exportJson(): String = withContext(Dispatchers.IO) {
        val decisions = db.decisionDao().getAll().map { it.toCore() }
        val doneMonths = db.progressDao().getDoneMonths()
        val checkedClutter = settingsStore.settings.first().checkedClutterIds.toList()
        val payload = DecisionExport(
            version = 1,
            exportedAtMillis = System.currentTimeMillis(),
            decisions = decisions,
            doneMonths = doneMonths,
            checkedClutterItems = checkedClutter
        )
        json.encodeToString(payload)
    }

    suspend fun importJson(rawJson: String): Int = withContext(Dispatchers.IO) {
        val payload = json.decodeFromString<DecisionExport>(rawJson)
        val now = System.currentTimeMillis()
        db.decisionDao().upsertAll(payload.decisions.map { it.toEntity() })
        for (monthKey in payload.doneMonths) {
            db.progressDao().upsertMonthStatus(MonthStatusEntity(monthKey, true, now))
        }
        if (payload.checkedClutterItems.isNotEmpty()) {
            settingsStore.setCheckedClutterIds(payload.checkedClutterItems.toSet())
        }
        payload.decisions.size + payload.doneMonths.size
    }
}
