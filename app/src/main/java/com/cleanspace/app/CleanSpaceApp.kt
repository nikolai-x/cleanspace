package com.cleanspace.app

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.VideoFrameDecoder
import coil.memory.MemoryCache
import com.cleanspace.platform.crash.CrashLogStore
import com.cleanspace.platform.work.CleanSpaceWorkScheduler

class CleanSpaceApp : Application(), ImageLoaderFactory {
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

    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .components {
            add(VideoFrameDecoder.Factory())
        }
        .memoryCache {
            MemoryCache.Builder(this)
                .maxSizePercent(0.18)
                .build()
        }
        .crossfade(true)
        .build()
}
