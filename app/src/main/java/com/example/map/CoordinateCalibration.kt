package com.example.map

import com.example.telemetry.TelemetryManager

object CoordinateCalibration {
    fun gameToLatLng(gameX: Float, gameZ: Float): Pair<Double, Double> {
        val gx1 = TelemetryManager.gameX1.value
        val gz1 = TelemetryManager.gameZ1.value
        val py1 = TelemetryManager.lat1.value  // lat1 represents pixelY1
        val px1 = TelemetryManager.lng1.value  // lng1 represents pixelX1

        val gx2 = TelemetryManager.gameX2.value
        val gz2 = TelemetryManager.gameZ2.value
        val py2 = TelemetryManager.lat2.value  // lat2 represents pixelY2
        val px2 = TelemetryManager.lng2.value  // lng2 represents pixelX2

        val dWX = gx2 - gx1
        val dWZ = gz2 - gz1

        // Slope: world X -> pixel X, world Z -> pixel Y
        val mX = if (Math.abs(dWX) > 1e-6) (px2 - px1) / dWX else 0.3723545450630737
        val mZ = if (Math.abs(dWZ) > 1e-6) (py2 - py1) / dWZ else -0.3722394279899142

        val bX = px1 - mX * gx1
        val bY = py1 - mZ * gz1

        val pixelX = mX * gameX + bX
        val pixelY = mZ * gameZ + bY

        // Return Pair(pixelY, pixelX) representing (lat=pixelY, lng=pixelX)
        return Pair(pixelY, pixelX)
    }
}
