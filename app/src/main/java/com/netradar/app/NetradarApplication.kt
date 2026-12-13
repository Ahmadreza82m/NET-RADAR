package com.netradar.app

import android.app.Application
import com.netradar.app.data.NetworkMonitor

class NetradarApplication : Application() {
    lateinit var networkMonitor: NetworkMonitor
        private set

    override fun onCreate() {
        super.onCreate()
        networkMonitor = NetworkMonitor(this)
    }
}
