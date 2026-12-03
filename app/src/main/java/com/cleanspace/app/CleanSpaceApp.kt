package com.cleanspace.app

import android.app.Application
import com.cleanspace.platform.crash.CrashLogStore
import com.cleanspace.platform.work.CleanSpaceWorkScheduler

class CleanSpaceApp : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashLogStore.install(
            context = this,
            appVersion = BuildConfig.VERSION_NAME,
            flavor = if (BuildConfig.IS_FULL_FLAVOR) "full" else "play"
        )
        CleanSpaceWorkScheduler.ensureChannels(this)
        CleanSpaceWorkScheduler.scheduleDailyTrashMaintenance(this)
    }
}
