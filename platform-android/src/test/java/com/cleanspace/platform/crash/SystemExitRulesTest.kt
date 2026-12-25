package com.cleanspace.platform.crash

import android.app.ActivityManager.RunningAppProcessInfo.IMPORTANCE_CACHED
import android.app.ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
import android.app.ApplicationExitInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class SystemExitRulesTest {
    @Test fun reportsHangsAndMemoryStopsDuringUseOnly() {
        assertNotNull(SystemExitRules.describe(ApplicationExitInfo.REASON_ANR, IMPORTANCE_CACHED))
        assertNotNull(SystemExitRules.describe(ApplicationExitInfo.REASON_CRASH_NATIVE, IMPORTANCE_FOREGROUND))
        assertNotNull(SystemExitRules.describe(ApplicationExitInfo.REASON_LOW_MEMORY, IMPORTANCE_FOREGROUND))
        assertNull(SystemExitRules.describe(ApplicationExitInfo.REASON_LOW_MEMORY, IMPORTANCE_CACHED))
        assertNull(SystemExitRules.describe(ApplicationExitInfo.REASON_USER_REQUESTED, IMPORTANCE_FOREGROUND))
        // Java crashes are already written by the crash handler.
        assertNull(SystemExitRules.describe(ApplicationExitInfo.REASON_CRASH, IMPORTANCE_FOREGROUND))
    }

    @Test fun keepsOnlyTheMainThread() {
        val trace = """
            |----- pid 1 -----
            |"Signal Catcher" daemon
            |  at other.Thing(Thing.kt:1)
            |
            |"main" prio=5 tid=1 Runnable
            |  | group="main"
            |  at com.cleanspace.Sort.run(Sort.kt:12)
            |  at android.os.Looper.loop(Looper.java:1)
            |
            |"worker"
            |  at nope.Nope(Nope.kt:1)
        """.trimMargin()
        assertEquals(
            "    \"main\" prio=5 tid=1 Runnable\n    at com.cleanspace.Sort.run(Sort.kt:12)\n    at android.os.Looper.loop(Looper.java:1)",
            SystemExitRules.mainThreadStack(trace.lineSequence())
        )
    }
}
