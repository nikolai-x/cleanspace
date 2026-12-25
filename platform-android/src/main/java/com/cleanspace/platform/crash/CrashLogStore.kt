package com.cleanspace.platform.crash

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Captures the last uncaught crash stack trace to a local file so sideloaded builds
 * can be diagnosed directly from Settings -> Crash log without Android Studio.
 */
object CrashLogStore {
    private const val FILE_NAME = "last_crash.txt"
    private const val ERRORS_FILE = "recent_problems.txt"
    private const val MAX_ERROR_CHARS = 48_000
    @Volatile private var appContext: Context? = null

    /**
     * Notes a problem the app recovered from (a failed scan, move or background job), so it can be
     * seen later in Settings instead of disappearing silently. Keeps only the most recent problems.
     */
    fun recordProblem(where: String, error: Throwable? = null, message: String? = null) {
        val context = appContext ?: return
        runCatching {
            val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
            val detail = message ?: error?.let { "${it.javaClass.simpleName}: ${it.message}" } ?: ""
            val cause = error?.stackTrace?.firstOrNull { it.className.startsWith("com.cleanspace") }
            val line = "$time  $where — $detail" + (cause?.let { "\n    at ${it.className.substringAfterLast('.')}.${it.methodName}:${it.lineNumber}" } ?: "")
            synchronized(this) {
                val file = File(context.filesDir, ERRORS_FILE)
                val all = (if (file.exists()) file.readText() else "") + line + "\n"
                // When trimming, start at a whole line.
                val kept = if (all.length <= MAX_ERROR_CHARS) all else all.takeLast(MAX_ERROR_CHARS).substringAfter('\n')
                file.writeText(kept)
            }
        }
    }

    /**
     * Notes when Android itself ended the app since the last check: it hung, ran out of memory, or
     * crashed in native code. The crash handler below never sees those, so they left no trace.
     * Reads from disk, so call it off the main thread. Returns true when something was added.
     */
    fun recordSystemExits(context: Context): Boolean {
        val app = context.applicationContext
        return runCatching {
            val prefs = app.getSharedPreferences("exit_reasons", Context.MODE_PRIVATE)
            val lastSeen = prefs.getLong("last_seen", 0L)
            val exits = app.getSystemService(ActivityManager::class.java)
                .getHistoricalProcessExitReasons(app.packageName, 0, 10)
                .filter { it.timestamp > lastSeen }
                .sortedBy { it.timestamp }
            if (exits.isEmpty()) return false
            var added = false
            for (exit in exits) {
                val what = SystemExitRules.describe(exit.reason, exit.importance) ?: continue
                val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(exit.timestamp))
                val stack = if (exit.reason == ApplicationExitInfo.REASON_ANR) {
                    runCatching {
                        exit.traceInputStream?.bufferedReader()?.use { SystemExitRules.mainThreadStack(it.lineSequence()) }
                    }.getOrNull()
                } else null
                recordProblem("App stopped at $time", message = buildString {
                    append(what)
                    exit.description?.takeIf { it.isNotBlank() }?.let { append(" ($it)") }
                    append(", memory ${exit.pss / 1024} MB")
                    if (!stack.isNullOrBlank()) append("\n").append(stack)
                })
                added = true
            }
            prefs.edit().putLong("last_seen", exits.last().timestamp).apply()
            added
        }.getOrDefault(false)
    }

    fun install(context: Context, appVersion: String, flavor: String) {
        val appContext = context.applicationContext
        this.appContext = appContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                val sw = StringWriter()
                throwable.printStackTrace(PrintWriter(sw))
                val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
                val report = buildString {
                    appendLine("CleanSpace Crash Report")
                    appendLine("Time: $timestamp")
                    appendLine("Version: $appVersion ($flavor)")
                    appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE}, API ${Build.VERSION.SDK_INT})")
                    appendLine("Thread: ${thread.name}")
                    appendLine("---")
                    append(sw.toString())
                }
                File(appContext.filesDir, FILE_NAME).writeText(report)
            }
            previous?.uncaughtException(thread, throwable)
        }
    }

    /** The last crash and the recent recovered problems, newest problems last; null when there are none. */
    fun readLastCrash(context: Context): String? {
        val dir = context.applicationContext.filesDir
        fun read(name: String) = File(dir, name).takeIf { it.exists() }?.let { runCatching { it.readText() }.getOrNull() }
            ?.takeIf { it.isNotBlank() }
        val crash = read(FILE_NAME)
        val problems = read(ERRORS_FILE)
        if (crash == null && problems == null) return null
        return buildString {
            if (problems != null) {
                appendLine("RECENT PROBLEMS")
                appendLine(problems.trimEnd())
            }
            if (crash != null) {
                if (problems != null) appendLine().appendLine()
                appendLine("LAST CRASH")
                append(crash)
            }
        }
    }

    fun clear(context: Context) {
        runCatching { File(context.applicationContext.filesDir, FILE_NAME).delete() }
        runCatching { File(context.applicationContext.filesDir, ERRORS_FILE).delete() }
    }
}
