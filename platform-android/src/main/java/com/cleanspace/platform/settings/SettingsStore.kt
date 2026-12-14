package com.cleanspace.platform.settings

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.cleanspace.core.model.BackupAnswer
import com.cleanspace.core.model.CloudTestOutcome
import com.cleanspace.core.model.Sensitivity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.cleanSpaceDataStore by preferencesDataStore(name = "cleanspace_settings")

data class CleanSpaceSettings(
    val setupCompleted: Boolean = false,
    val backupAnswer: BackupAnswer = BackupAnswer.UNANSWERED,
    val cloudTestOutcome: CloudTestOutcome = CloudTestOutcome.NOT_TESTED,
    val cloudTestWarningShown: Boolean = false,
    val sensitivity: Sensitivity = Sensitivity.BROAD,
    val includeHiddenFolders: Boolean = false,
    val includeCrossFolderDuplicates: Boolean = false,
    val monthlyReminderEnabled: Boolean = false,
    val lastScanEpochSeconds: Long = 0L,
    val lastCleanupCompletedMillis: Long? = null,
    val lastSessionRoute: String? = null,
    val checkedClutterIds: Set<String> = emptySet(),
    val shrinkCloudWarningAck: Boolean = false
)

class SettingsStore(private val context: Context) {
    private object Keys {
        val SETUP_COMPLETED = booleanPreferencesKey("setup_completed")
        val BACKUP_ANSWER = stringPreferencesKey("backup_answer")
        val CLOUD_TEST_OUTCOME = stringPreferencesKey("cloud_test_outcome")
        val CLOUD_WARNING_SHOWN = booleanPreferencesKey("cloud_warning_shown")
        val SENSITIVITY = stringPreferencesKey("sensitivity")
        val INCLUDE_HIDDEN = booleanPreferencesKey("include_hidden_folders")
        val INCLUDE_CROSS_FOLDER_DUPES = booleanPreferencesKey("include_cross_folder_duplicates")
        val MONTHLY_REMINDER = booleanPreferencesKey("monthly_reminder")
        val LAST_SCAN_SEC = longPreferencesKey("last_scan_epoch_sec")
        val LAST_CLEANUP_MILLIS = longPreferencesKey("last_cleanup_completed_millis")
        val LAST_SESSION_ROUTE = stringPreferencesKey("last_session_route")
        val CHECKED_CLUTTER_IDS = stringSetPreferencesKey("checked_clutter_ids")
        val SHRINK_CLOUD_WARN = booleanPreferencesKey("shrink_cloud_warn_ack")
    }

    val settings: Flow<CleanSpaceSettings> = context.cleanSpaceDataStore.data.map { p ->
        CleanSpaceSettings(
            setupCompleted = p[Keys.SETUP_COMPLETED] ?: false,
            backupAnswer = p[Keys.BACKUP_ANSWER]?.let {
                runCatching { BackupAnswer.valueOf(it) }.getOrDefault(BackupAnswer.UNANSWERED)
            } ?: BackupAnswer.UNANSWERED,
            cloudTestOutcome = p[Keys.CLOUD_TEST_OUTCOME]?.let {
                runCatching { CloudTestOutcome.valueOf(it) }.getOrDefault(CloudTestOutcome.NOT_TESTED)
            } ?: CloudTestOutcome.NOT_TESTED,
            cloudTestWarningShown = p[Keys.CLOUD_WARNING_SHOWN] ?: false,
            sensitivity = p[Keys.SENSITIVITY]?.let {
                runCatching { Sensitivity.valueOf(it) }.getOrDefault(Sensitivity.BROAD)
            } ?: Sensitivity.BROAD,
            includeHiddenFolders = p[Keys.INCLUDE_HIDDEN] ?: false,
            includeCrossFolderDuplicates = p[Keys.INCLUDE_CROSS_FOLDER_DUPES] ?: false,
            monthlyReminderEnabled = p[Keys.MONTHLY_REMINDER] ?: false,
            lastScanEpochSeconds = p[Keys.LAST_SCAN_SEC] ?: 0L,
            lastCleanupCompletedMillis = p[Keys.LAST_CLEANUP_MILLIS],
            lastSessionRoute = p[Keys.LAST_SESSION_ROUTE],
            checkedClutterIds = p[Keys.CHECKED_CLUTTER_IDS] ?: emptySet(),
            shrinkCloudWarningAck = p[Keys.SHRINK_CLOUD_WARN] ?: false
        )
    }

    suspend fun setSetupCompleted(done: Boolean) {
        context.cleanSpaceDataStore.edit { it[Keys.SETUP_COMPLETED] = done }
    }

    suspend fun setBackupAnswer(answer: BackupAnswer) {
        context.cleanSpaceDataStore.edit { it[Keys.BACKUP_ANSWER] = answer.name }
    }

    suspend fun setCloudTestOutcome(outcome: CloudTestOutcome) {
        context.cleanSpaceDataStore.edit { it[Keys.CLOUD_TEST_OUTCOME] = outcome.name }
    }

    suspend fun markCloudWarningShown() {
        context.cleanSpaceDataStore.edit { it[Keys.CLOUD_WARNING_SHOWN] = true }
    }

    suspend fun setSensitivity(sensitivity: Sensitivity) {
        context.cleanSpaceDataStore.edit { it[Keys.SENSITIVITY] = sensitivity.name }
    }

    suspend fun setIncludeHiddenFolders(include: Boolean) {
        context.cleanSpaceDataStore.edit { it[Keys.INCLUDE_HIDDEN] = include }
    }

    suspend fun setIncludeCrossFolderDuplicates(include: Boolean) {
        context.cleanSpaceDataStore.edit { it[Keys.INCLUDE_CROSS_FOLDER_DUPES] = include }
    }

    suspend fun setMonthlyReminder(enabled: Boolean) {
        context.cleanSpaceDataStore.edit { it[Keys.MONTHLY_REMINDER] = enabled }
    }

    suspend fun setLastScanEpochSeconds(epochSec: Long) {
        context.cleanSpaceDataStore.edit { it[Keys.LAST_SCAN_SEC] = epochSec }
    }

    suspend fun setLastCleanupCompletedMillis(millis: Long) {
        context.cleanSpaceDataStore.edit { it[Keys.LAST_CLEANUP_MILLIS] = millis }
    }

    suspend fun setLastSessionRoute(route: String?) {
        context.cleanSpaceDataStore.edit {
            if (route == null) it.remove(Keys.LAST_SESSION_ROUTE) else it[Keys.LAST_SESSION_ROUTE] = route
        }
    }

    suspend fun toggleClutterItem(id: String) {
        context.cleanSpaceDataStore.edit { prefs ->
            val current = prefs[Keys.CHECKED_CLUTTER_IDS]?.toMutableSet() ?: mutableSetOf()
            if (!current.add(id)) current.remove(id)
            prefs[Keys.CHECKED_CLUTTER_IDS] = current
        }
    }

    suspend fun setCheckedClutterIds(ids: Set<String>) {
        context.cleanSpaceDataStore.edit { it[Keys.CHECKED_CLUTTER_IDS] = ids }
    }

    suspend fun markShrinkCloudWarningAck() {
        context.cleanSpaceDataStore.edit { it[Keys.SHRINK_CLOUD_WARN] = true }
    }
}
