# ForzaDrive — Contexto para IA

## Qué hace
App Android + Android Auto que actúa como GPS navegador para Forza Horizon 6. Recibe telemetría UDP del juego (paquetes de 324 bytes "Car Dash"), dibuja el mapa de Japón (FH6) con tiles de MapGenie, calcula rutas Dijkstra sobre un grafo de carreteras del juego, da instrucciones de giro por voz en español y proyecta todo en la pantalla del coche via Android Auto.

## Stack
Kotlin · Jetpack Compose · Android Auto (Car App Library) · UDP/DatagramSocket · Coil (carga tiles) · TextToSpeech · Room (comentado, no activo) · Retrofit+Moshi (importados, no usados actualmente) · minSdk 29 · targetSdk 36

## Mapa de archivos clave
```
app/src/main/java/com/example/
├── MainActivity.kt                      — ComponentActivity. Inicia UdpListenerService. Navega Main↔Settings con enum AppScreen
├── telemetry/
│   ├── TelemetryState.kt                — Data class con todos los campos de telemetría parseados
│   ├── TelemetryParser.kt               — Parsea ByteArray de 324 bytes con ByteBuffer.LITTLE_ENDIAN
│   ├── UdpListenerService.kt            — Service (NO foreground — BUG). DatagramSocket en coroutine IO. Watchdog 3s.
│   │                                      También contiene: object TelemetryManager (singleton global — BUG-01)
│   └── TelemetryManager (en el .kt)     — Singleton: StateFlow<TelemetryState> + config (port, tileUrl, calibración)
├── map/
│   ├── CoordinateCalibration.kt         — Transformación afín 2 puntos: (gameX,gameZ) → (pixelY,pixelX) a zoom 14
│   ├── ForzaMapView.kt                  — Composable. Renderiza tiles WebMercator + breadcrumbs + ruta azul + puntero del coche
│   └── NavigationManager.kt            — Singleton: Dijkstra + instrucciones de giro + SpeedTrap detection + VoiceGuidanceManager
│                                          Carga fh6_labsgg_roads.json desde assets al inicializar
├── car/
│   ├── ForzaCarAppService.kt            — CarAppService para Android Auto. Crea ForzaNavigationScreen
│   └── ForzaNavigationScreen.kt         — Screen AA con SurfaceCallback. Renderiza mapa+HUD con Canvas nativo (sin Compose)
└── ui/
    ├── MainScreen.kt                    — UI principal Compose. Google Maps dark style. HUD: velocidad, marcha, pedales, G-force, SpeedTrap
    └── SettingsScreen.kt                — Puerto, URL tiles, 2 puntos de calibración, modo routing, estilo de puntero
assets/
└── fh6_labsgg_roads.json               — Grafo de carreteras del mapa de FH6 Japón. Tipos: asphalt | dirt | dirtSnow
```

## Arquitectura en pocas líneas
- **`TelemetryManager`** es un `object` global (singleton) — **todos los componentes lo leen directamente**. No hay ViewModel. Es el único "state container". (Esto es el BUG-01 — ver más abajo).
- **`UdpListenerService`** corre en background, parsea paquetes y llama `TelemetryManager.updateTelemetry()` + `NavigationManager.updateCarPosition()`.
- **`ForzaMapView`** (Compose) y **`ForzaNavigationScreen`** (Canvas nativo para AA) son dos renders independientes del mismo estado — ambos leen `TelemetryManager.state`.
- **El mapa no usa coordenadas geográficas reales** — usa "píxeles de mapa" a zoom 14 de MapGenie como sistema de coordenadas. La calibración 2 puntos mapea el espacio del juego a ese sistema.
- **`NavigationManager`** tiene el grafo cargado en memoria: `graphNodes: List<GraphNode>` + `edges: List<GraphEdge>` + `graph: Map<Int, List<GraphEdge>>` (precalculado para acceso O(1)). El pathfinding recalcula si el coche se aleja >40px de la ruta (campo `isFarFromCachedRoute`).
- **Heading-up**: el Canvas/Compose se rota `-yaw_degrees` alrededor del puntero del coche. El puntero siempre apunta arriba.

## Sistema de coordenadas (crítico para no romper el mapa)
```
Espacio del juego:    gameX, gameZ  (float, escala ~metros del juego)
    ↓ CoordinateCalibration.gameToLatLng()
Píxeles mapa zoom 14: (pixelY, pixelX) — llamados lat/lng históricamente
    ↓ getTileFractionX/Y()
Tiles WebMercator:    (tileX, tileY) a nivel de zoom dado
    ↓ render
Pantalla:             offset en px desde el centro

El grafo de carreteras usa coordenadas de "imagen lab" (0..2160) — espacio interno
del JSON. NavigationManager tiene funciones gameToImage()/imageToGame() para convertir.
Las constantes LAB_TO_Z12_* son la transformación afín entre imagen lab y zoom 12.
```

## Formato del paquete UDP (324 bytes, Little-Endian)
```
Offset  Tipo   Campo
0       S32    IsRaceOn
4       U32    TimestampMs
8       F32    MaxRpm
12      F32    IdleRpm
16      F32    CurrentRpm
20      F32    AccelX (m/s²)
24      F32    AccelY
28      F32    AccelZ
56      F32    Yaw (rad)
60      F32    Pitch (rad)
64      F32    Roll (rad)
244     F32    PositionX
248     F32    PositionY
252     F32    PositionZ
256     F32    Speed (m/s)  → ×3.6 para km/h
260     F32    VelocityX
264     F32    VelocityY
268     F32    VelocityZ
288-303 F32×4  TireSlipRatio FL/FR/RL/RR
304-319 F32×4  WheelRotationSpeed FL/FR/RL/RR
315     U8     Throttle (0-255)
316     U8     Brake (0-255)
317     U8     Clutch
318     U8     HandBrake
319     U8     Gear  (0=R, 11=N, 1-6=marchas)
320     S8     Steer (-127..127)
321     S8     NormalDrivingLine
```

## Convenciones del código
- Los StateFlows del `TelemetryManager` siguen el patrón `private val _x = MutableStateFlow(...)` + `val x: StateFlow<...>`.
- EXCEPCIÓN: `gameX1`, `gameZ1`, `lat1`, `lng1`, etc. son `MutableStateFlow` públicos (mal — se pueden escribir desde fuera sin persistir).
- `NavigationManager.updateCarPosition()` se llama desde el hilo IO del servicio UDP — sus operaciones internas usan los StateFlows de forma segura porque Kotlin Flows son thread-safe para lectura/escritura atómica de valores simples.
- Los `VoiceGuidanceManager.speak(text, key)` tienen deduplicación por `key` — solo habla si el `key` es distinto al último.
- El `NavigationManager` tiene throttling de recalculación: recalcula solo si el coche se movió >10px Y han pasado >1500ms desde el último cálculo, O si se desvió de la ruta.

## Bugs críticos conocidos (ver docs/bugs/)
1. **BUG-01**: `TelemetryManager` es un `object` global con `MutableStateFlow` públicos. El estado no sobrevive correctamente al kill del proceso.
2. **BUG-02**: `UdpListenerService` no usa `startForeground()` → el sistema lo kila en background.
3. **BUG-03**: `tileCache` en `ForzaMapView` crece sin límite → OOM tras uso prolongado.
4. **BUG-04**: `tileCache` en `ForzaNavigationScreen` usa `mutableMapOf()` (no thread-safe) con `synchronized()` que no previene `ConcurrentModificationException`.
5. **BUG-07**: Calibración guardada como Float en SharedPreferences → pierde decimales en valores ~2087415.x.

## Gotchas críticos
- **NO modificar los `MutableStateFlow` de calibración directamente**: pasar siempre por `TelemetryManager.saveCalibration()` para que persistan en SharedPreferences.
- **El mapa es ficticio**: el tile URL por defecto es MapGenie FH6 (`https://tiles.mapgenie.io/games/forza-horizon-6/...`). NO mezclar con coordenadas geográficas reales.
- **`NavigationManager.initialize(context)`** tiene un flag `loaded` que previene la doble carga del JSON. Si se necesita recargar el grafo (ej: para soporte de otro juego), poner `loaded = false` antes.
- **Routing modes** afectan el `roadCost()`: modo 0=Equilibrado (dirt=1.25x), modo 1=Solo asfalto (dirt=15x, evita tierra), modo 2=Rally (dirt=0.5x, prefiere tierra).
- **`ForzaNavigationScreen`** usa `Surface.lockCanvas()` directamente — no es Compose. Para añadir nuevos elementos al HUD de Android Auto, editar `drawRacingHud()` con `Canvas` nativo de Android.
- **El puntero del coche en Android Auto NO rota con el mapa**: el canvas se guarda con `canvas.save()`, se rota el mapa, se restaura con `canvas.restore()`, y luego se dibuja el puntero en posición fija `(cx, cy)`. Esto es intencional.
- **`HostValidator.ALLOW_ALL_HOSTS_VALIDATOR`** en `ForzaCarAppService` — en producción cambiar por validator restrictivo.
- **Breadcrumbs**: se guardan hasta 200 puntos (últimos ~5-10 min de conducción). Se añade un punto solo si el coche se movió >5 unidades desde el último.

## Estado actual del proyecto
- ✅ Telemetría UDP recibida y parseada correctamente (ByteBuffer, offsets verificados)
- ✅ Mapa renderizado con tiles MapGenie
- ✅ Puntero del coche con rotación heading-up
- ✅ Pathfinding Dijkstra funcional
- ✅ Instrucciones de voz en español
- ✅ Speed trap detection y alertas
- ✅ Android Auto con HUD completo (velocidad, RPM, marcha, instrucción, distancia)
- ✅ 3 estilos de puntero (flecha, deportivo, todoterreno)
- ✅ Zoom adaptativo por velocidad
- ⚠️ Solo 9 de 50+ campos del paquete se usan actualmente
- ❌ Service se kila en background (sin foreground)
- ❌ Tile cache sin límite (OOM en uso prolongado)
- ❌ POIs con coordenadas aproximadas (solo Festival y Fuji son precisos)
- ❌ Sin grabación de sesiones
- ❌ Sin detección de vueltas
- ❌ Calibración pierde precisión decimal (Float vs Double)

## Cómo añadir un nuevo campo de telemetría
1. Añadir el campo en `TelemetryState.kt`.
2. Parsear el byte offset correcto en `TelemetryParser.kt` con `buffer.getFloat(offset)`.
3. Exponer vía `TelemetryManager.state`.
4. Usar donde sea necesario (`MainScreen.kt`, `ForzaNavigationScreen.kt`, `NavigationManager.kt`).

## Cómo añadir un nuevo POI de navegación
1. En `NavigationManager.kt`, añadir a la lista `nodes`:
   ```kotlin
   RouteNode("id", "Nombre visible", gameX, gameZ, "Tipo de carretera", isPoi = true)
   ```
2. Para encontrar las coordenadas exactas: conducir hasta el punto en el juego, leer `posX` y `posZ` de la telemetría en vivo.
3. Las coordenadas de la `nodes` list son en espacio del juego (mismas unidades que `posX`/`posZ` del paquete UDP).
