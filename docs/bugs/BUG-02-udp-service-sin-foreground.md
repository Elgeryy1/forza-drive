# BUG-02 — `UdpListenerService` no se ejecuta como Foreground Service

| Campo | Valor |
|---|---|
| Severidad | CRÍTICO |
| Archivo | `UdpListenerService.kt` |
| Líneas afectadas | Método `onCreate()` y `onStartCommand()` |
| Esfuerzo estimado | 1 hora |

---

## Descripción

`UdpListenerService` extiende `Service` y se inicia con `startService()` desde `MainActivity`. En Android 8+ (API 26+), un servicio background que no muestra notificación puede ser **kilado por el sistema en cualquier momento**, especialmente cuando la app va al background o el sistema tiene poca RAM.

El `minSdk` del proyecto es 29 (Android 10), donde esta restricción es aún más agresiva. En Android 12+ (API 31+), los procesos background son limitados a pocos minutos.

```kotlin
// MainActivity.kt — inicia el servicio como background service
val serviceIntent = Intent(this, UdpListenerService::class.java)
startService(serviceIntent)  // ← Sin startForeground(), será kilado
```

```kotlin
// UdpListenerService.kt — nunca llama a startForeground()
override fun onCreate() {
    super.onCreate()
    TelemetryManager.initialize(applicationContext)
    startListening()  // ← El socket UDP se cierra cuando el sistema mata el servicio
}
```

---

## Impacto

- La recepción de telemetría UDP se corta cuando el usuario cambia de app o apaga la pantalla.
- En Android Auto, el mapa deja de actualizarse si el sistema decide matar el servicio background.
- El usuario no recibe ningún indicador de que la telemetría se ha interrumpido.

---

## Solución paso a paso

### Paso 1 — Crear el canal de notificación

Crear `ForzaDriveApp.kt`:

```kotlin
class ForzaDriveApp : Application() {
    companion object {
        const val CHANNEL_ID = "forza_telemetry_channel"
    }

    override fun onCreate() {
        super.onCreate()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Telemetría Forza",
                NotificationManager.IMPORTANCE_LOW  // LOW = sin sonido ni vibración
            ).apply {
                description = "Recepción de datos UDP de Forza Horizon en segundo plano"
            }
            getSystemService(NotificationManager::class.java)
                .createNotificationChannel(channel)
        }
    }
}
```

Registrar en `AndroidManifest.xml`:

```xml
<application
    android:name=".ForzaDriveApp"
    ...>
```

### Paso 2 — Convertir `UdpListenerService` a Foreground Service

```kotlin
class UdpListenerService : Service() {

    override fun onCreate() {
        super.onCreate()
        TelemetryManager.initialize(applicationContext)
        startForeground(NOTIFICATION_ID, buildNotification("Esperando Forza..."))
        startListening()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (listenJob == null || listenJob?.isCompleted == true) {
            startListening()
        }
        return START_STICKY
    }

    private fun buildNotification(status: String): Notification {
        // Intent para abrir la app al tocar la notificación
        val pendingIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, ForzaDriveApp.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("ForzaDrive")
            .setContentText(status)
            .setOngoing(true)          // No se puede quitar con swipe
            .setContentIntent(pendingIntent)
            .build()
    }

    // Actualizar el texto de la notificación cuando llegan/cesan paquetes
    private fun updateNotificationStatus(active: Boolean) {
        val status = if (active) "Forza conectado — recibiendo telemetría" else "Esperando Forza en puerto ${TelemetryManager.port.value}"
        getSystemService(NotificationManager::class.java)
            .notify(NOTIFICATION_ID, buildNotification(status))
    }

    companion object {
        private const val NOTIFICATION_ID = 1001
    }
}
```

### Paso 3 — Actualizar el AndroidManifest

```xml
<!-- Ya existe FOREGROUND_SERVICE, añadir el tipo: -->
<uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
<uses-permission android:name="android.permission.FOREGROUND_SERVICE_CONNECTED_DEVICE" />

<service
    android:name=".telemetry.UdpListenerService"
    android:exported="false"
    android:foregroundServiceType="connectedDevice" />
```

### Paso 4 — Detener el servicio limpiamente cuando la app se destruye

```kotlin
// En MainActivity.kt:
override fun onDestroy() {
    super.onDestroy()
    stopService(Intent(this, UdpListenerService::class.java))
}
```

---

## Tests sugeridos

- Iniciar la app, ir al home → el mapa sigue moviéndose con Forza activo (comprobar en Android Auto).
- Comprobar que la notificación persistente aparece en la barra de estado.
- Esperar 5 minutos con la app en background → la telemetría sigue llegando.
- Bajar la RAM al máximo → el sistema no debe kila el foreground service.
