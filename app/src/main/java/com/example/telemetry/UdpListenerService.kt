package com.example.telemetry

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Binder
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.ForzaDriveApp
import com.example.MainActivity
import com.example.R
import com.example.data.SessionRecorder
import com.example.map.NavigationManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.SocketException

object TelemetryManager {
    @Volatile private var initialized = false

    private val _state = MutableStateFlow(TelemetryState())
    val state: StateFlow<TelemetryState> = _state.asStateFlow()

    private val _port = MutableStateFlow(20440)
    val port: StateFlow<Int> = _port.asStateFlow()

    private val _tileUrl = MutableStateFlow("https://tiles.mapgenie.io/games/forza-horizon-6/one/default-v2/{z}/{y}/{x}.jpg")
    val tileUrl: StateFlow<String> = _tileUrl.asStateFlow()

    private val _routingMode = MutableStateFlow(0)
    val routingMode: StateFlow<Int> = _routingMode.asStateFlow()

    private val _carPointerStyle = MutableStateFlow(0)
    val carPointerStyle: StateFlow<Int> = _carPointerStyle.asStateFlow()

    // Calibration points: 2 points scale and offset (using flat pixel coords at zoom 14)
    // Pt 1: Game X, Z -> Lat (pixelY), Lng (pixelX)
    private val _gameX1 = MutableStateFlow(-119.49154f)
    val gameX1: StateFlow<Float> = _gameX1.asStateFlow()
    private val _gameZ1 = MutableStateFlow(3888.595f)
    val gameZ1: StateFlow<Float> = _gameZ1.asStateFlow()
    private val _lat1 = MutableStateFlow(2087415.0)
    val lat1: StateFlow<Double> = _lat1.asStateFlow()
    private val _lng1 = MutableStateFlow(2089486.0)
    val lng1: StateFlow<Double> = _lng1.asStateFlow()

    // Pt 2: Game X, Z -> Lat (pixelY), Lng (pixelX)
    private val _gameX2 = MutableStateFlow(-7104.7695f)
    val gameX2: StateFlow<Float> = _gameX2.asStateFlow()
    private val _gameZ2 = MutableStateFlow(-1863.08f)
    val gameZ2: StateFlow<Float> = _gameZ2.asStateFlow()
    private val _lat2 = MutableStateFlow(2089556.0)
    val lat2: StateFlow<Double> = _lat2.asStateFlow()
    private val _lng2 = MutableStateFlow(2086885.0)
    val lng2: StateFlow<Double> = _lng2.asStateFlow()

    @Synchronized
    fun initialize(context: Context) {
        if (initialized) return
        initialized = true
        val prefs = context.getSharedPreferences("forza_prefs", Context.MODE_PRIVATE)
        _port.value = prefs.getInt("port", 20440)
        _tileUrl.value = prefs.getString("tile_url", "https://tiles.mapgenie.io/games/forza-horizon-6/one/default-v2/{z}/{y}/{x}.jpg") ?: "https://tiles.mapgenie.io/games/forza-horizon-6/one/default-v2/{z}/{y}/{x}.jpg"
        _routingMode.value = prefs.getInt("routing_mode", 0)
        _carPointerStyle.value = prefs.getInt("car_pointer_style", 0)
        
        _gameX1.value = prefs.getFloat("gameX1", -119.49154f)
        _gameZ1.value = prefs.getFloat("gameZ1", 3888.595f)
        _lat1.value = if (prefs.contains("lat1_bits"))
            java.lang.Double.longBitsToDouble(prefs.getLong("lat1_bits", 0L))
        else
            prefs.getFloat("lat1", 2087415.0f).toDouble()
        _lng1.value = if (prefs.contains("lng1_bits"))
            java.lang.Double.longBitsToDouble(prefs.getLong("lng1_bits", 0L))
        else
            prefs.getFloat("lng1", 2089486.0f).toDouble()

        _gameX2.value = prefs.getFloat("gameX2", -7104.7695f)
        _gameZ2.value = prefs.getFloat("gameZ2", -1863.08f)
        _lat2.value = if (prefs.contains("lat2_bits"))
            java.lang.Double.longBitsToDouble(prefs.getLong("lat2_bits", 0L))
        else
            prefs.getFloat("lat2", 2089556.0f).toDouble()
        _lng2.value = if (prefs.contains("lng2_bits"))
            java.lang.Double.longBitsToDouble(prefs.getLong("lng2_bits", 0L))
        else
            prefs.getFloat("lng2", 2086885.0f).toDouble()
        NavigationManager.initialize(context)
    }

    fun savePort(context: Context, newPort: Int) {
        _port.value = newPort
        val prefs = context.getSharedPreferences("forza_prefs", Context.MODE_PRIVATE)
        prefs.edit().putInt("port", newPort).apply()
    }

    fun saveTileUrl(context: Context, newUrl: String) {
        _tileUrl.value = newUrl
        val prefs = context.getSharedPreferences("forza_prefs", Context.MODE_PRIVATE)
        prefs.edit().putString("tile_url", newUrl).apply()
    }

    fun saveRoutingMode(context: Context, mode: Int) {
        _routingMode.value = mode
        val prefs = context.getSharedPreferences("forza_prefs", Context.MODE_PRIVATE)
        prefs.edit().putInt("routing_mode", mode).apply()
        NavigationManager.selectDestination(NavigationManager.destination.value?.id)
    }

    fun saveCarPointerStyle(context: Context, style: Int) {
        _carPointerStyle.value = style
        val prefs = context.getSharedPreferences("forza_prefs", Context.MODE_PRIVATE)
        prefs.edit().putInt("car_pointer_style", style).apply()
    }

    fun saveCalibration(
        context: Context,
        gX1: Float, gZ1: Float, l1: Double, ln1: Double,
        gX2: Float, gZ2: Float, l2: Double, ln2: Double
    ) {
        _gameX1.value = gX1
        _gameZ1.value = gZ1
        _lat1.value = l1
        _lng1.value = ln1

        _gameX2.value = gX2
        _gameZ2.value = gZ2
        _lat2.value = l2
        _lng2.value = ln2

        val prefs = context.getSharedPreferences("forza_prefs", Context.MODE_PRIVATE)
        prefs.edit()
            .putFloat("gameX1", gX1)
            .putFloat("gameZ1", gZ1)
            .putLong("lat1_bits", java.lang.Double.doubleToRawLongBits(l1))
            .putLong("lng1_bits", java.lang.Double.doubleToRawLongBits(ln1))
            .putLong("lat2_bits", java.lang.Double.doubleToRawLongBits(l2))
            .putLong("lng2_bits", java.lang.Double.doubleToRawLongBits(ln2))
            .putFloat("lat1", l1.toFloat())
            .putFloat("lng1", ln1.toFloat())
            .putFloat("gameX2", gX2)
            .putFloat("gameZ2", gZ2)
            .putFloat("lat2", l2.toFloat())
            .putFloat("lng2", ln2.toFloat())
            .apply()
    }

    fun updateTelemetry(newState: TelemetryState) {
        _state.value = newState
    }

    fun markInactive() {
        _state.value = TelemetryState(isActive = false)
    }
}

class UdpListenerService : Service() {

    private val binder = LocalBinder()
    private val serviceScope = CoroutineScope(Dispatchers.IO)
    
    private var socket: DatagramSocket? = null
    private var listenJob: Job? = null
    private var watchdogJob: Job? = null
    private var lastPacketTime = 0L

    inner class LocalBinder : Binder() {
        fun getService(): UdpListenerService = this@UdpListenerService
    }

    override fun onBind(intent: Intent?): IBinder {
        return binder
    }

    override fun onCreate() {
        super.onCreate()
        TelemetryManager.initialize(applicationContext)
        SessionRecorder.initialize(applicationContext)
        startForeground(NOTIFICATION_ID, buildNotification("Esperando Forza..."))
        startListening()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Ensure starting socket loop if stopped
        if (listenJob == null || listenJob?.isCompleted == true) {
            startListening()
        }
        return START_STICKY
    }

    @Synchronized
    fun startListening() {
        stopListening()
        
        val portNumber = TelemetryManager.port.value
        Log.d("UdpListenerService", "Starting UDP listener on port $portNumber")

        listenJob = serviceScope.launch {
            val buffer = ByteArray(1024)
            val packet = DatagramPacket(buffer, buffer.size)

            try {
                socket = DatagramSocket(portNumber).apply {
                    soTimeout = 2000 // timeout so we don't block socket closing forever
                }

                while (socket != null && !socket!!.isClosed) {
                    try {
                        packet.prepareForReceive()
                        socket!!.receive(packet)
                        val length = packet.length
                        val payload = packet.data.copyOf(length)
                        
                        val state = TelemetryParser.parse(payload)
                        if (state != null) {
                            lastPacketTime = System.currentTimeMillis()
                            TelemetryManager.updateTelemetry(state)
                            SessionRecorder.record(state)
                            NavigationManager.updateCarPosition(state.posX, state.posZ, state.speedKmh, state.timestampMs)
                        }
                    } catch (e: java.io.InterruptedIOException) {
                        // socket timeout reached, loop again
                    } catch (e: IOException) {
                        Log.e("UdpListenerService", "Error receiving packet: ${e.message}")
                        break
                    }
                }
            } catch (e: SocketException) {
                Log.e("UdpListenerService", "SocketException: ${e.message}")
            } finally {
                socket?.close()
                socket = null
            }
        }

        // Watchdog to mark connection inactive if packets cease for > 3.0s
        watchdogJob = serviceScope.launch {
            var lastActive: Boolean? = null
            while (true) {
                delay(1000)
                val active = System.currentTimeMillis() - lastPacketTime <= 3000
                if (!active) {
                    TelemetryManager.markInactive()
                    SessionRecorder.stopSession()
                }
                if (active != lastActive) {
                    getSystemService(NotificationManager::class.java)
                        .notify(
                            NOTIFICATION_ID,
                            buildNotification(
                                if (active) {
                                    "Forza conectado"
                                } else {
                                    "Esperando Forza en puerto ${TelemetryManager.port.value}"
                                }
                            )
                        )
                    lastActive = active
                }
            }
        }
    }

    private fun buildNotification(status: String): Notification {
        val intent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, ForzaDriveApp.TELEMETRY_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("ForzaDrive")
            .setContentText(status)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .build()
    }

    @Synchronized
    fun stopListening() {
        listenJob?.cancel()
        listenJob = null
        watchdogJob?.cancel()
        watchdogJob = null
        socket?.close()
        socket = null
        TelemetryManager.markInactive()
    }

    override fun onDestroy() {
        super.onDestroy()
        stopListening()
    }

    companion object {
        private const val NOTIFICATION_ID = 1001
    }
}
