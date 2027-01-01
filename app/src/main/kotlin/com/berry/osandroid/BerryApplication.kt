package com.berry.osandroid

import android.app.Application
import com.berry.osandroid.data.ContainerStore
import com.berry.osandroid.data.DownloadManager
import com.berry.osandroid.data.UpdateManager
import com.berry.osandroid.engine.BerryEngine

/**
 * Process-wide singletons so the QEMU engine keeps running when the activity is destroyed
 * while the foreground [EngineService] holds the process and a partial wake lock.
 */
class BerryApplication : Application() {
    lateinit var store: ContainerStore
        private set
    lateinit var engine: BerryEngine
        private set
    lateinit var downloads: DownloadManager
        private set
    lateinit var updates: UpdateManager
        private set

    override fun onCreate() {
        super.onCreate()
        store = ContainerStore(this)
        engine = BerryEngine(this)
        downloads = DownloadManager(this, store)
        updates = UpdateManager(this)
    }
}