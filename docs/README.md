# ForzaDrive — Documentación técnica completa

**GPS Navigator + Android Auto para Forza Horizon 6**

App Android que recibe telemetría UDP de FH6 en tiempo real, dibuja el mapa de Japón con tiles de MapGenie, calcula rutas Dijkstra sobre el grafo de carreteras del juego, da instrucciones de voz en español y muestra todo en Android Auto.

---

## Stack técnico

| Capa | Tecnología |
|---|---|
| Lenguaje | Kotlin 100% |
| UI principal | Jetpack Compose + Material 3 |
| Android Auto | Car App Library (NavigationTemplate + SurfaceCallback) |
| Telemetría | UDP 324 bytes, ByteBuffer Little-Endian |
| Mapa | Tiles MapGenie FH6 via Coil, proyección WebMercator |
| Navegación | Dijkstra sobre grafo de `fh6_labsgg_roads.json` |
| Voz | TextToSpeech Android (español ES) |
| Calibración | Transformación afín 2 puntos (Game X,Z → píxeles mapa) |
| Persistencia | SharedPreferences (puerto, tiles URL, calibración) |
| Tests | Robolectric + Roborazzi (screenshots) |

---

## Bugs

| Archivo | Severidad | Descripción | Esfuerzo |
|---|---|---|---|
| [BUG-01 — TelemetryManager singleton global](bugs/BUG-01-telemetrymanager-singleton-global.md) | CRÍTICO | Singleton sin ciclo de vida, MutableStateFlows públicos | 1-2 días |
| [BUG-02 — UdpService sin foreground](bugs/BUG-02-udp-service-sin-foreground.md) | CRÍTICO | El servicio UDP es kilado en background | 1 hora |
| [BUG-03 — Tile cache sin límite](bugs/BUG-03-tile-cache-sin-limite.md) | ALTO | OOM tras navegación prolongada (~250 MB de tiles) | 1 hora |
| [BUG-04 — Tile cache no thread-safe (AA)](bugs/BUG-04-tile-cache-no-thread-safe-android-auto.md) | ALTO | ConcurrentModificationException en Android Auto | 1 hora |
| [BUG-05 — CoroutineScope sin ciclo de vida](bugs/BUG-05-coroutinescope-sin-ciclo-de-vida-mapview.md) | ALTO | Leak de coroutines al destruir el composable | 30 min |
| [BUG-06 — Speed limit hardcoded 120](bugs/BUG-06-speed-limit-hardcoded.md) | MEDIO | La señal de límite siempre muestra 120 km/h | 1 hora |
| [BUG-07 — Calibración pierde precisión](bugs/BUG-07-calibracion-perdida-de-precision-float.md) | MEDIO | Double → Float al guardar = desalineación del mapa | 1 hora |
| [BUG-08 — lastSpokenKey duplicado](bugs/BUG-08-lastSpokenKey-duplicado-nunca-usado.md) | BAJO | Campo de deduplicación de voz declarado pero no usado | 10 min |
| [BUG-09 — ALLOW_ALL_HOSTS CarApp](bugs/BUG-09-car-app-allow-all-hosts.md) | MEDIO | Seguridad: acepta cualquier host Android Auto | 30 min |
| [BUG-10 — POIs con coordenadas aproximadas](bugs/BUG-10-pois-coordenadas-aproximadas.md) | MEDIO | Solo Festival y Fuji son precisos, el resto estimado | 2-4 horas |

---

## Mejoras

| Archivo | Tipo | Prioridad | Esfuerzo |
|---|---|---|---|
| [MEJORA-01 — Foreground Service notificación](mejoras/MEJORA-01-foreground-service-notificacion.md) | Backend | CRÍTICA | 1 hora |
| [MEJORA-02 — Calibración interactiva en mapa](mejoras/MEJORA-02-modo-calibracion-en-mapa.md) | Frontend+Backend | Alta | 1 día |
| [MEJORA-03 — Grabación sesiones Room](mejoras/MEJORA-03-grabacion-sesion-room.md) | Backend | Alta | 2-3 días |
| [MEJORA-04 — Detección de vueltas](mejoras/MEJORA-04-deteccion-de-vueltas.md) | Backend+Frontend | Alta | 2 días |
| [MEJORA-05 — LRU cache tiles](mejoras/MEJORA-05-lru-cache-tiles.md) | Backend | Alta | 1 hora |
| [MEJORA-06 — Comparativa de trazadas](mejoras/MEJORA-06-comparativa-de-trazadas.md) | Frontend+Backend | Media | 2 días |
| [MEJORA-07 — Exportar GPX / CSV](mejoras/MEJORA-07-exportar-gpx.md) | Backend | Media | 3 horas |
| [MEJORA-08 — POI Manager personalizado](mejoras/MEJORA-08-poi-manager-personalizado.md) | Frontend+Backend | Media | 1 día |

---

## Visión de futuro

| Archivo | Descripción | Potencial |
|---|---|---|
| [VISIÓN-01 — Windows Companion App](vision_futuro/VISION-01-windows-companion-app.md) | App WinUI3/.NET con todos los 324 bytes de telemetría, análisis avanzado, OBS integration | ★★★★★ |
| [VISIÓN-02 — Overlay OBS Streaming](vision_futuro/VISION-02-overlay-obs-streaming.md) | Overlay HTML para streamers de Forza en Twitch/YouTube | ★★★★☆ |
| [VISIÓN-03 — Análisis avanzado telemetría](vision_futuro/VISION-03-analisis-avanzado-telemetria-completa.md) | Suspensión, slip de neumáticos, sobreviraje, frenadas — todos los campos no usados | ★★★★☆ |
| [VISIÓN-04 — Dashboard multijugador](vision_futuro/VISION-04-multiplayer-racing-dashboard.md) | Servicio en la nube para ver a varios jugadores en el mismo mapa en tiempo real | ★★★☆☆ |

---

## Diagrama de arquitectura actual

```
[Forza Horizon 6] ──UDP:20440──► [UdpListenerService]
                                          │
                                  TelemetryParser.parse()
                                  (ByteBuffer 324 bytes)
                                          │
                                  TelemetryManager (singleton)
                                  ├── _state: StateFlow<TelemetryState>
                                  └── Calibración + configuración
                                          │
                    ┌─────────────────────┴──────────────────────┐
                    │                                             │
             [MainActivity]                           [ForzaCarAppService]
             [MainScreen]                             [ForzaNavigationScreen]
             - ForzaMapView                           - Canvas directo
             - HUD overlay                           - HUD adaptativo
             - Búsqueda destinos                     - Zoom +/- controls
                    │                                             │
             NavigationManager                       NavigationManager
             - Dijkstra pathfinding                  (mismo objeto)
             - VoiceGuidanceManager TTS
             - SpeedTrap detection
```

---

## Características únicas del proyecto

- **Único navegador GPS para Forza Horizon 6**: no existe ninguna app similar en Play Store o GitHub con este nivel de funcionalidad.
- **Android Auto nativo**: renderizado personalizado en la pantalla del coche con Canvas, no solo una app de teléfono proyectada.
- **Pathfinding real**: Dijkstra sobre un grafo real de carreteras del juego con tipos (asfalto, tierra, nieve).
- **Guía de voz en español**: instrucciones localizadas completamente en castellano.
- **Calibración flexible**: 2 puntos afines permite adaptar el mapa a cualquier versión del juego o servidor de tiles alternativo.
