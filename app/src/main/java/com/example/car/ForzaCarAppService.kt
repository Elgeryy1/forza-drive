package com.example.car

import android.content.Intent
import androidx.car.app.CarAppService
import androidx.car.app.Screen
import androidx.car.app.Session
import androidx.car.app.validation.HostValidator
import com.example.BuildConfig

class ForzaCarAppService : CarAppService() {
    override fun onCreate() {
        super.onCreate()
        com.example.telemetry.TelemetryManager.initialize(applicationContext)
    }

    override fun createHostValidator(): HostValidator {
        return if (BuildConfig.DEBUG) {
            HostValidator.ALLOW_ALL_HOSTS_VALIDATOR
        } else {
            HostValidator.Builder(applicationContext)
                .addAllowedHosts(androidx.car.app.R.array.hosts_allowlist_sample)
                .build()
        }
    }

    override fun onCreateSession(): Session {
        return ForzaSession()
    }
}

class ForzaSession : Session() {
    override fun onCreateScreen(intent: Intent): Screen {
        return ForzaNavigationScreen(carContext)
    }
}
