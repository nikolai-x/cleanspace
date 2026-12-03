package com.cleanspace.platform.apps

import android.app.AppOpsManager
import android.app.usage.StorageStatsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Process
import android.os.storage.StorageManager
import com.cleanspace.core.model.AppUsageInfo
import com.cleanspace.core.ports.AppStats
import com.cleanspace.core.rules.DetectionEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Reads installed app sizes (StorageStatsManager) and last-opened dates (UsageStatsManager).
 * Used lazily in the `full` flavor when the user opens the "Biggest apps" card.
 */
class AndroidAppStats(private val context: Context) : AppStats {

    override fun hasUsagePermission(): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
        val mode = appOps.unsafeCheckOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }

    override suspend fun listAppUsage(nowMillis: Long): List<AppUsageInfo> = withContext(Dispatchers.IO) {
        if (!hasUsagePermission()) return@withContext emptyList()

        val pm = context.packageManager
        val storageStatsManager = context.getSystemService(Context.STORAGE_STATS_SERVICE) as? StorageStatsManager
            ?: return@withContext emptyList()
        val usageStatsManager = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager

        val oneYearAgo = nowMillis - (365L * 86_400_000L)
        val lastUsedByPkg = usageStatsManager
            ?.queryUsageStats(UsageStatsManager.INTERVAL_YEARLY, oneYearAgo, nowMillis)
            ?.groupBy { it.packageName }
            ?.mapValues { (_, stats) -> stats.maxOfOrNull { it.lastTimeUsed }?.takeIf { it > 0L } }
            ?: emptyMap()

        val packages = pm.getInstalledApplications(PackageManager.GET_META_DATA)
        val result = mutableListOf<AppUsageInfo>()

        for (appInfo in packages) {
            // Skip pure system components without launch intent unless they have significant data
            val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            val launchable = pm.getLaunchIntentForPackage(appInfo.packageName) != null
            if (isSystem && !launchable) continue

            val stats = runCatching {
                storageStatsManager.queryStatsForPackage(
                    StorageManager.UUID_DEFAULT,
                    appInfo.packageName,
                    Process.myUserHandle()
                )
            }.getOrNull() ?: continue

            val total = stats.appBytes + stats.dataBytes + stats.cacheBytes
            if (total < 1024L * 1024L) continue

            val label = runCatching { pm.getApplicationLabel(appInfo).toString() }
                .getOrDefault(appInfo.packageName)

            result += AppUsageInfo(
                packageName = appInfo.packageName,
                appName = label,
                appBytes = stats.appBytes,
                dataBytes = stats.dataBytes,
                cacheBytes = stats.cacheBytes,
                lastOpenedMillis = lastUsedByPkg[appInfo.packageName],
                storageHint = DetectionEngine.hintForPackage(appInfo.packageName)
            )
        }

        result.sortedByDescending { it.totalBytes }
    }
}
