package com.cleanspace.platform.crash

import android.app.ActivityManager.RunningAppProcessInfo
import android.app.ApplicationExitInfo

object SystemExitRules {
    /** What to write in the problem log, or null for ordinary exits such as swiping the app away. */
    fun describe(reason: Int, importance: Int): String? {
        // Android closes apps in the background all the time; only a stop during use is a problem.
        val inUse = importance <= RunningAppProcessInfo.IMPORTANCE_FOREGROUND_SERVICE
        return when (reason) {
            ApplicationExitInfo.REASON_ANR -> "The app hung and Android closed it"
            ApplicationExitInfo.REASON_CRASH_NATIVE -> "Crash in a system component (e.g. video or PDF decoder)"
            ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> "The app could not start"
            ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "Android closed the app for using too many resources"
            ApplicationExitInfo.REASON_LOW_MEMORY -> if (inUse) "The phone ran out of memory" else null
            ApplicationExitInfo.REASON_SIGNALED -> if (inUse) "Android ended the app, probably to free memory" else null
            else -> null
        }
    }

    /** The part of a hang report that says what the screen was busy with. */
    fun mainThreadStack(lines: Sequence<String>, maxLines: Int = 40): String =
        lines.dropWhile { !it.startsWith("\"main\"") }
            .takeWhile { it.isNotBlank() }
            .filter { it.trimStart().startsWith("at ") || it.startsWith("\"main\"") }
            .take(maxLines)
            .joinToString("\n") { "    " + it.trim() }
}
