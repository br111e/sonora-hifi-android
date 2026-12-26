package com.sonora.hifi

import android.app.Application
import com.sonora.hifi.data.SonoraRepository

class SonoraApplication : Application() {
    lateinit var repository: SonoraRepository
        private set

    override fun onCreate() {
        super.onCreate()
        repository = SonoraRepository(applicationContext)
    }
}
