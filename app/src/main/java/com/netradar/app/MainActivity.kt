package com.netradar.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.activity.compose.setContent
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.netradar.app.data.NetworkMonitor
import com.netradar.app.ui.NetradarApp
import com.netradar.app.ui.theme.NetradarTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        val monitor = NetworkMonitor(applicationContext)
        networkMonitor = monitor
        setContent {
            NetradarTheme {
                val network by monitor.state.collectAsState()
                NetradarApp(network = network)
            }
        }
    }

    private var networkMonitor: NetworkMonitor? = null

    override fun onDestroy() {
        networkMonitor?.close()
        networkMonitor = null
        super.onDestroy()
    }
}
