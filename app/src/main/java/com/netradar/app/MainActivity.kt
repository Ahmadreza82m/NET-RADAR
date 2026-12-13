package com.netradar.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.viewmodel.compose.viewModel
import com.netradar.app.data.NetworkMonitor
import com.netradar.app.ui.NetradarApp
import com.netradar.app.ui.theme.NetradarTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val monitor = NetworkMonitor(applicationContext)
        setContent {
            NetradarTheme {
                val network by monitor.state.collectAsState()
                NetradarApp(network = network)
            }
        }
    }
}
