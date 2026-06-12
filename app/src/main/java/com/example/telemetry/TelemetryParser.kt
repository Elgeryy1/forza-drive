package com.example.telemetry

import java.nio.ByteBuffer
import java.nio.ByteOrder

object TelemetryParser {
    fun parse(bytes: ByteArray): TelemetryState? {
        // Forza Horizon 6 uses 324-byte packets. Let's allow slightly larger packets too just in case
        if (bytes.size < 324) return null
        
        return try {
            val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            
            val isRaceOn = buffer.getInt(0)
            val timestampMs = buffer.getInt(4).toLong() and 0xFFFFFFFFL
            
            val maxRpm = buffer.getFloat(8)
            val idleRpm = buffer.getFloat(12)
            val rpm = buffer.getFloat(16)
            
            val yaw = buffer.getFloat(56) // Yaw in radians
            val pitch = buffer.getFloat(60)
            val roll = buffer.getFloat(64)
            
            val posX = buffer.getFloat(244)
            val posY = buffer.getFloat(248)
            val posZ = buffer.getFloat(252)
            
            val speedMs = buffer.getFloat(256)
            val speedKmh = speedMs * 3.6f
            val velocityX = buffer.getFloat(260)
            val velocityY = buffer.getFloat(264)
            val velocityZ = buffer.getFloat(268)
            
            val gear = buffer.get(319).toInt() and 0xFF
            val throttle = buffer.get(315).toInt() and 0xFF
            val brake = buffer.get(316).toInt() and 0xFF
            val clutch = buffer.get(317).toInt() and 0xFF
            val handBrake = buffer.get(318).toInt() and 0xFF
            val steer = buffer.get(320).toInt()
            
            val accelX = buffer.getFloat(20)
            val accelY = buffer.getFloat(24)
            val accelZ = buffer.getFloat(28)
            val tireSlipRatioFL = buffer.getFloat(288)
            val tireSlipRatioFR = buffer.getFloat(292)
            val tireSlipRatioRL = buffer.getFloat(296)
            val tireSlipRatioRR = buffer.getFloat(300)
            val wheelRotationSpeedFL = buffer.getFloat(304)
            val wheelRotationSpeedFR = buffer.getFloat(308)
            val wheelRotationSpeedRL = buffer.getFloat(312)
            val wheelRotationSpeedRR = buffer.getFloat(316)
            
            TelemetryState(
                posX = posX,
                posY = posY,
                posZ = posZ,
                speedKmh = speedKmh,
                gear = gear,
                rpm = rpm,
                maxRpm = maxRpm,
                idleRpm = idleRpm,
                yaw = yaw,
                pitch = pitch,
                roll = roll,
                isRaceOn = isRaceOn,
                timestampMs = timestampMs,
                isActive = true,
                throttle = throttle,
                brake = brake,
                clutch = clutch,
                handBrake = handBrake,
                steer = steer,
                accelX = accelX,
                accelY = accelY,
                accelZ = accelZ,
                velocityX = velocityX,
                velocityY = velocityY,
                velocityZ = velocityZ,
                tireSlipRatioFL = tireSlipRatioFL,
                tireSlipRatioFR = tireSlipRatioFR,
                tireSlipRatioRL = tireSlipRatioRL,
                tireSlipRatioRR = tireSlipRatioRR,
                wheelRotationSpeedFL = wheelRotationSpeedFL,
                wheelRotationSpeedFR = wheelRotationSpeedFR,
                wheelRotationSpeedRL = wheelRotationSpeedRL,
                wheelRotationSpeedRR = wheelRotationSpeedRR,
            )
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }
}
