package com.example.data

import android.content.Context
import com.example.map.NavigationManager
import com.example.telemetry.TelemetryState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.math.sqrt

object SessionRecorder {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var dao: SessionDao? = null
    private var sessionId = -1L
    private var startTimestamp = 0L
    private var maxSpeed = 0f
    private var speedSum = 0f
    private var speedSamples = 0
    private var totalDistance = 0f
    private var topGear = 0
    private var lastPosX = Float.NaN
    private var lastPosZ = Float.NaN
    private var lastPointTimestamp = 0L
    private var destinationName: String? = null
    private val pendingPoints = mutableListOf<TrackPointEntity>()
    private var flushJob: Job? = null

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    fun initialize(context: Context) {
        if (dao != null) return
        dao = ForzaDatabase.get(context).sessionDao()
    }

    fun record(state: TelemetryState) {
        if (!state.isActive || state.posX == 0f && state.posZ == 0f) return
        val activeDao = dao ?: return
        val timestamp = normalizedTimestamp(state)
        if (sessionId < 0) {
            startSession(activeDao, timestamp)
            return
        }
        if (timestamp - lastPointTimestamp < 250L) return

        maxSpeed = maxOf(maxSpeed, state.speedKmh)
        topGear = maxOf(topGear, state.gear)
        speedSum += state.speedKmh
        speedSamples++
        if (!lastPosX.isNaN()) {
            val dx = state.posX - lastPosX
            val dz = state.posZ - lastPosZ
            totalDistance += sqrt(dx * dx + dz * dz)
        }
        lastPosX = state.posX
        lastPosZ = state.posZ
        lastPointTimestamp = timestamp

        synchronized(pendingPoints) {
            pendingPoints += TrackPointEntity(
                sessionId = sessionId,
                timestampMs = timestamp,
                posX = state.posX,
                posZ = state.posZ,
                speedKmh = state.speedKmh,
                gear = state.gear,
                throttle = state.throttle,
                brake = state.brake,
            )
        }

        if (pendingPoints.size >= 120) {
            flush()
        }
    }

    fun stopSession() {
        val activeDao = dao ?: return
        if (sessionId < 0) return
        scope.launch {
            flushNow(activeDao)
            activeDao.updateSession(
                SessionEntity(
                    id = sessionId,
                    startTimestamp = startTimestamp,
                    endTimestamp = System.currentTimeMillis(),
                    maxSpeedKmh = maxSpeed,
                    totalDistanceM = totalDistance,
                    topGear = topGear,
                    avgSpeedKmh = if (speedSamples > 0) speedSum / speedSamples else 0f,
                    destinationName = destinationName,
                )
            )
            reset()
        }
    }

    private fun startSession(activeDao: SessionDao, timestamp: Long) {
        scope.launch {
            destinationName = NavigationManager.destination.value?.name
            startTimestamp = timestamp
            sessionId = activeDao.insertSession(
                SessionEntity(
                    startTimestamp = startTimestamp,
                    endTimestamp = 0,
                    maxSpeedKmh = 0f,
                    totalDistanceM = 0f,
                    topGear = 0,
                    avgSpeedKmh = 0f,
                    destinationName = destinationName,
                )
            )
            _isRecording.value = true
            startPeriodicFlush()
        }
    }

    private fun startPeriodicFlush() {
        if (flushJob != null) return
        flushJob = scope.launch {
            while (true) {
                delay(5_000)
                flush()
            }
        }
    }

    private fun flush() {
        val activeDao = dao ?: return
        scope.launch {
            flushNow(activeDao)
        }
    }

    private suspend fun flushNow(activeDao: SessionDao) {
        val batch = synchronized(pendingPoints) {
            if (pendingPoints.isEmpty()) return
            pendingPoints.toList().also { pendingPoints.clear() }
        }
        activeDao.insertTrackPoints(batch)
    }

    private fun reset() {
        flushJob?.cancel()
        flushJob = null
        sessionId = -1
        startTimestamp = 0L
        maxSpeed = 0f
        speedSum = 0f
        speedSamples = 0
        totalDistance = 0f
        topGear = 0
        lastPosX = Float.NaN
        lastPosZ = Float.NaN
        lastPointTimestamp = 0L
        destinationName = null
        _isRecording.value = false
    }

    private fun normalizedTimestamp(state: TelemetryState): Long {
        return state.timestampMs.takeIf { it > 0L } ?: System.currentTimeMillis()
    }
}
