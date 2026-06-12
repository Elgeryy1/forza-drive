package com.example.telemetry

data class TelemetryState(
    val posX: Float = 0f,
    val posY: Float = 0f,
    val posZ: Float = 0f,
    val speedKmh: Float = 0f,
    val gear: Int = 0,
    val rpm: Float = 0f,
    val maxRpm: Float = 8000f,
    val idleRpm: Float = 1000f,
    val yaw: Float = 0f,
    val isRaceOn: Int = 0,
    val timestampMs: Long = 0L,
    val isActive: Boolean = false,
    val throttle: Int = 0,
    val brake: Int = 0,
    val clutch: Int = 0,
    val handBrake: Int = 0,
    val steer: Int = 0,
    val pitch: Float = 0f,
    val roll: Float = 0f,
    val accelX: Float = 0f,
    val accelY: Float = 0f,
    val accelZ: Float = 0f,
    val velocityX: Float = 0f,
    val velocityY: Float = 0f,
    val velocityZ: Float = 0f,
    val tireSlipRatioFL: Float = 0f,
    val tireSlipRatioFR: Float = 0f,
    val tireSlipRatioRL: Float = 0f,
    val tireSlipRatioRR: Float = 0f,
    val wheelRotationSpeedFL: Float = 0f,
    val wheelRotationSpeedFR: Float = 0f,
    val wheelRotationSpeedRL: Float = 0f,
    val wheelRotationSpeedRR: Float = 0f,
) {
    val gearDisplay: String
        get() = when (gear) {
            0 -> "R"
            11 -> "N"
            else -> gear.toString()
        }
}
