# BUG-01 — `TelemetryManager` es un singleton global sin ciclo de vida

| Campo | Valor |
|---|---|
| Severidad | CRÍTICO |
| Archivo | `UdpListenerService.kt` — objeto `TelemetryManager` |
| Líneas afectadas | Todo el objeto `TelemetryManager` (líneas 24-132) |
| Esfuerzo estimado | 1-2 días (refactor arquitectural) |

---

## Descripción

`TelemetryManager` es un `object` de Kotlin (singleton global) que contiene `MutableStateFlow` con el estado de la telemetría, la calibración y las preferencias. Esto viola el patrón de arquitectura recomendado por Google (MVVM + ViewModel) y causa varios problemas:

```kotlin
object TelemetryManager {
    private val _state = MutableStateFlow(TelemetryState())
    val state: StateFlow<TelemetryState> = _state.asStateFlow()

    private val _port = MutableStateFlow(20440)
    // ... más StateFlows mutables en el singleton global
}
```

**Problemas concretos:**

1. `initialize(context)` se llama dos veces: desde `UdpListenerService.onCreate()` y desde `ForzaCarAppService.onCreate()`. El flag `loaded` en `NavigationManager` evita la doble carga del JSON, pero las calibraciones se inicializan dos veces potencialmente con contextos distintos.

2. Al morir el proceso de Android (kill por el sistema), el `object` se destruye. Al volver, el servicio puede recrearse sin que el `initialize()` se haya ejecutado de nuevo, dejando el estado sin inicializar.

3. Los `MutableStateFlow` de calibración (`gameX1`, `gameZ1`, etc.) son `public val MutableStateFlow<Float>`, lo que permite que cualquier parte del código los modifique sin pasar por `saveCalibration()`, saltándose la persistencia en SharedPreferences.

---

## Causa raíz

Diseño inicial como prototipo rápido sin separación de capas. El singleton es conveniente pero no es compatible con el ciclo de vida de Android.

---

## Impacto

- El estado puede quedar inconsistente entre `UdpListenerService` y `ForzaCarAppService` al inicializarse desde contextos distintos.
- Los `MutableStateFlow` públicos exponen escritura no controlada.
- Imposible hacer unit tests sin inicializar el singleton completo.
- El puerto UDP y la URL de tiles pueden quedar con valores por defecto si el servicio arranca antes de que `initialize()` sea llamado desde la Activity.

---

## Solución paso a paso

### Paso 1 — Extraer la configuración a un repositorio inyectable

Crear `app/src/main/java/com/example/telemetry/TelemetryRepository.kt`:

```kotlin
class TelemetryRepository(private val context: Context) {
    private val prefs = context.getSharedPreferences("forza_prefs", Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(TelemetryState())
    val state: StateFlow<TelemetryState> = _state.asStateFlow()

    val port: Int get() = prefs.getInt("port", 20440)
    val tileUrl: String get() = prefs.getString("tile_url", DEFAULT_TILE_URL) ?: DEFAULT_TILE_URL

    val calibration: CalibrationData
        get() = CalibrationData(
            gameX1 = prefs.getFloat("gameX1", -119.49154f),
            gameZ1 = prefs.getFloat("gameZ1", 3888.595f),
            pixelY1 = prefs.getFloat("lat1", 2087415.0f).toDouble(),
            pixelX1 = prefs.getFloat("lng1", 2089486.0f).toDouble(),
            gameX2 = prefs.getFloat("gameX2", -7104.7695f),
            gameZ2 = prefs.getFloat("gameZ2", -1863.08f),
            pixelY2 = prefs.getFloat("lat2", 2089556.0f).toDouble(),
            pixelX2 = prefs.getFloat("lng2", 2086885.0f).toDouble(),
        )

    fun updateTelemetry(state: TelemetryState) { _state.value = state }
    fun markInactive() { _state.value = TelemetryState(isActive = false) }

    fun saveCalibration(data: CalibrationData) {
        prefs.edit()
            .putFloat("gameX1", data.gameX1)
            .putFloat("gameZ1", data.gameZ1)
            // ... resto de campos
            .apply()
    }

    fun savePort(port: Int) { prefs.edit().putInt("port", port).apply() }
    fun saveTileUrl(url: String) { prefs.edit().putString("tile_url", url).apply() }

    companion object {
        private const val DEFAULT_TILE_URL = "https://tiles.mapgenie.io/games/forza-horizon-6/one/default-v2/{z}/{y}/{x}.jpg"
    }
}

data class CalibrationData(
    val gameX1: Float, val gameZ1: Float, val pixelY1: Double, val pixelX1: Double,
    val gameX2: Float, val gameZ2: Float, val pixelY2: Double, val pixelX2: Double,
)
```

### Paso 2 — Encapsular con una capa de Application o Hilt

```kotlin
// En Application class:
class ForzaDriveApp : Application() {
    val telemetryRepository by lazy { TelemetryRepository(this) }
    val navigationManager by lazy { NavigationManager(this, telemetryRepository) }
}

// Acceso desde cualquier parte:
val repo = (context.applicationContext as ForzaDriveApp).telemetryRepository
```

### Paso 3 — Hacer los MutableStateFlow privados

Todos los `MutableStateFlow` de calibración deben ser `private`:

```kotlin
// ANTES (escritura pública — peligroso):
val gameX1 = MutableStateFlow(-119.49154f)

// DESPUÉS (solo lectura pública):
private val _gameX1 = MutableStateFlow(-119.49154f)
val gameX1: StateFlow<Float> = _gameX1.asStateFlow()
```

---

## Solución mínima (sin refactor completo)

Si el tiempo es limitado, al menos proteger los MutableStateFlow de calibración:

```kotlin
// Cambiar de:
val gameX1 = MutableStateFlow(-119.49154f)

// A:
private val _gameX1 = MutableStateFlow(-119.49154f)
val gameX1: StateFlow<Float> = _gameX1.asStateFlow()

// Y exponer escritura solo a través del método saveCalibration()
```

Y garantizar que `initialize()` es idempotente:

```kotlin
private var initialized = false

fun initialize(context: Context) {
    if (initialized) return
    initialized = true
    // ... carga de prefs
}
```

---

## Tests sugeridos

- Matar el proceso desde ADB (`adb shell am kill com.aistudio.forzadrive.ntmxpq`) y volver a abrir → la calibración debe cargarse correctamente.
- Abrir la app y conectar Android Auto simultáneamente → ambas superficies deben mostrar la misma telemetría.
- Modificar calibración desde Settings → el `ForzaNavigationScreen` debe reflejar el cambio sin reiniciar.
