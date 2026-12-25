package com.cleanspace.app

import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** Starts the real app on an emulator, then starts it again, and checks it keeps running both times. */
@RunWith(AndroidJUnit4::class)
class AppStartTest {
    @Test
    fun startsAndRestartsWithoutCrashing() {
        repeat(2) {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                Thread.sleep(4_000)
                assertEquals(Lifecycle.State.RESUMED, scenario.state)
            }
        }
    }
}
