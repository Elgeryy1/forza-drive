package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import com.example.telemetry.UdpListenerService
import com.example.ui.MainScreen
import com.example.ui.SettingsScreen
import com.example.ui.theme.MyApplicationTheme

enum class AppScreen {
    Main,
    Settings
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        // Start UdpListenerService foreground socket loop
        val serviceIntent = Intent(this, UdpListenerService::class.java)
        ContextCompat.startForegroundService(this, serviceIntent)
        
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                var currentScreen by remember { mutableStateOf(AppScreen.Main) }
                
                when (currentScreen) {
                    AppScreen.Main -> {
                        MainScreen(
                            onNavigateToSettings = { currentScreen = AppScreen.Settings },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    AppScreen.Settings -> {
                        SettingsScreen(
                            onNavigateBack = { currentScreen = AppScreen.Main },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }
    }
}
