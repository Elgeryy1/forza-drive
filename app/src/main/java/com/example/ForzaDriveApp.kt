package com.example

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import com.example.data.SessionRecorder
import com.example.map.NavigationManager
import com.example.telemetry.TelemetryManager

class ForzaDriveApp : Application() {
    override fun onCreate() {
        super.onCreate()

        val channel = NotificationChannel(
            TELEMETRY_CHANNEL_ID,
            "Forza telemetry",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            setSound(null, null)
        }

        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(channel)

        TelemetryManager.initialize(this)
        NavigationManager.initialize(this)
        SessionRecorder.initialize(this)
    }

    companion object {
        const val TELEMETRY_CHANNEL_ID = "forza_telemetry"
    }
}
