package com.sonora.hifi

import android.app.Application
import android.content.ComponentCallbacks2
import com.sonora.hifi.data.SonoraRepository
import com.sonora.hifi.ui.components.CoverMemory

class SonoraApplication : Application() {
    lateinit var repository: SonoraRepository
        private set

    override fun onCreate() {
        super.onCreate()
        repository = SonoraRepository(applicationContext)
    }

    // HP RAM 2/4 GB (mis. Samsung A07): saat buka sosmed, sistem minta memori.
    // Lepas cache cover biar proses Sonora nggak di-kill LMK dan lagu tetap jalan.
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        when (level) {
            ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW,
            ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL,
            ComponentCallbacks2.TRIM_MEMORY_MODERATE,
            ComponentCallbacks2.TRIM_MEMORY_COMPLETE -> CoverMemory.clear()
        }
    }
}
