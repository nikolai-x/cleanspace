package com.cleanspace.platform.apps

import android.Manifest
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
import java.io.File

/**
 * Reads installed app sizes (StorageStatsManager) and last-opened dates (UsageStatsManager).
 * Falls back to listing launchable/user apps with APK size when Usage Access is not yet granted,
 * so the Biggest Apps screen is immediately useful and never blank.
 */
class AndroidAppStats(private val context: Context) : AppStats {

    override fun hasUsagePermission(): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
        val mode = appOps.unsafeCheckOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName
        )
        return when (mode) {
            AppOpsManager.MODE_ALLOWED -> true
            AppOpsManager.MODE_DEFAULT ->
                context.checkCallingOrSelfPermission(Manifest.permission.PACKAGE_USAGE_STATS) == PackageManager.PERMISSION_GRANTED
            else -> false
        }
    }

    override suspend fun listAppUsage(nowMillis: Long): List<AppUsageInfo> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val hasUsage = hasUsagePermission()
        val storageStatsManager = if (hasUsage) {
            context.getSystemService(Context.STORAGE_STATS_SERVICE) as? StorageStatsManager
        } else null
        val usageStatsManager = if (hasUsage) {
            context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
        } else null

        val oneYearAgo = nowMillis - (365L * 86_400_000L)
        val lastUsedByPkg: Map<String, Long> = if (usageStatsManager != null) {
            val map = HashMap<String, Long>()
            runCatching {
                usageStatsManager.queryAndAggregateUsageStats(oneYearAgo, nowMillis)?.forEach { (pkg, stat) ->
                    if (stat.lastTimeUsed > 0L) {
                        val prev = map[pkg] ?: 0L
                        if (stat.lastTimeUsed > prev) map[pkg] = stat.lastTimeUsed
                    }
                }
            }
            runCatching {
                usageStatsManager.queryUsageStats(UsageStatsManager.INTERVAL_YEARLY, oneYearAgo, nowMillis)?.forEach { stat ->
                    if (stat.lastTimeUsed > 0L) {
                        val prev = map[stat.packageName] ?: 0L
                        if (stat.lastTimeUsed > prev) map[stat.packageName] = stat.lastTimeUsed
                    }
                }
            }
            map
        } else emptyMap()

        val packages = runCatching {
            pm.getInstalledApplications(PackageManager.GET_META_DATA)
        }.getOrDefault(emptyList())

        val result = mutableListOf<AppUsageInfo>()

        for (appInfo in packages) {
            if (appInfo.packageName == context.packageName) continue
            val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
                (appInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
            val launchable = pm.getLaunchIntentForPackage(appInfo.packageName) != null
            if (isSystem && !launchable) continue

            val label = runCatching { pm.getApplicationLabel(appInfo).toString() }
                .getOrDefault(appInfo.packageName)

            val stats = if (storageStatsManager != null) {
                runCatching {
                    storageStatsManager.queryStatsForPackage(
                        appInfo.storageUuid,
                        appInfo.packageName,
                        Process.myUserHandle()
                    )
                }.getOrNull() ?: runCatching {
                    storageStatsManager.queryStatsForPackage(
                        StorageManager.UUID_DEFAULT,
                        appInfo.packageName,
                        Process.myUserHandle()
                    )
                }.getOrNull()
            } else null

            if (stats != null) {
                // On Android, stats.dataBytes includes stats.cacheBytes; split cleanly to avoid double counting
                val cacheBytes = stats.cacheBytes.coerceAtLeast(0L)
                val nonCacheDataBytes = (stats.dataBytes - cacheBytes).coerceAtLeast(0L)
                val appBytes = stats.appBytes.coerceAtLeast(0L)
                val total = appBytes + nonCacheDataBytes + cacheBytes
                if (total < 512L * 1024L) continue

                result += AppUsageInfo(
                    packageName = appInfo.packageName,
                    appName = label,
                    appBytes = appBytes,
                    dataBytes = nonCacheDataBytes,
                    cacheBytes = cacheBytes,
                    lastOpenedMillis = lastUsedByPkg[appInfo.packageName],
                    storageHint = DetectionEngine.hintForPackage(appInfo.packageName),
                    isSystemApp = isSystem,
                    hasExactStorageStats = true
                )
            } else {
                // Fallback when Usage Access is not yet granted: estimate APK size from sourceDir + split APKs
                val apkBytes = estimateApkBytes(appInfo)
                if (apkBytes <= 0L && isSystem) continue
                result += AppUsageInfo(
                    packageName = appInfo.packageName,
                    appName = label,
                    appBytes = apkBytes,
                    dataBytes = 0L,
                    cacheBytes = 0L,
                    lastOpenedMillis = null,
                    storageHint = DetectionEngine.hintForPackage(appInfo.packageName),
                    isSystemApp = isSystem,
                    hasExactStorageStats = false
                )
            }
        }

        result.sortedByDescending { it.totalBytes }
    }

    private fun estimateApkBytes(appInfo: ApplicationInfo): Long {
        var total = 0L
        runCatching {
            appInfo.sourceDir?.let { total += File(it).length().coerceAtLeast(0L) }
            appInfo.splitSourceDirs?.forEach { split ->
                total += File(split).length().coerceAtLeast(0L)
            }
        }
        return total
    }
}
