# BUG-10 — POIs del mapa con coordenadas aproximadas/inventadas

| Campo | Valor |
|---|---|
| Severidad | MEDIO |
| Archivo | `NavigationManager.kt` |
| Líneas afectadas | 43-55 (lista `nodes`) |
| Esfuerzo estimado | 2-4 horas (requiere jugar y medir) |

---

## Descripción

Los nodos de navegación (POIs) tienen coordenadas de juego aproximadas o potencialmente inventadas:

```kotlin
val nodes = listOf(
    RouteNode("festival", "Horizon Stage Japón", -119f, 3888f, ...),   // ← de calibración
    RouteNode("fuji", "Pico del Monte Fuji", -7104f, -1863f, ...),     // ← de calibración
    RouteNode("kyoto", "Barrio Histórico de Kioto", 2500f, 1500f, ...), // ← ¿exacto?
    RouteNode("yokohama", "Puerto de Yokohama", 1200f, -3500f, ...),    // ← ¿exacto?
    RouteNode("hakone", "Paso de Montaña Hakone", -4500f, -500f, ...),  // ← ¿exacto?
    // ...
)
```

Solo el Festival (-119, 3888) y el Monte Fuji (-7104, -1863) son precisos porque se usan como puntos de calibración. El resto (`kyoto`, `yokohama`, `hakone`, `osaka`, etc.) son estimaciones que pueden no coincidir con las ubicaciones reales del mapa de FH6.

**Consecuencia:** El GPS navega hacia un punto que no existe en esa ubicación, generando rutas confusas o erróneas.

---

## Causa raíz

Las coordenadas se estimaron visualmente sobre el mapa de MapGenie en lugar de medirse directamente desde la telemetría del juego en cada POI.

---

## Solución — Calibrar todos los POIs desde el juego

### Paso 1 — Proceso de calibración

1. En ForzaDrive Settings → activar modo calibración (a implementar, ver MEJORA-02).
2. Conducir en Forza hasta el POI exacto (ej: cruce de Shibuya, puerto de Yokohama).
3. Pulsar "Capturar posición" → la app registra (posX, posZ) desde la telemetría en vivo.
4. Repetir para cada POI.

### Paso 2 — Actualizar las coordenadas

Reemplazar las coordenadas aproximadas con las medidas reales. Ejemplo de proceso:

```
POI             | X medido  | Z medido
----------------|-----------|----------
Horizon Stage   | -119.49   | 3888.60   ← ya calibrado
Monte Fuji      | -7104.77  | -1863.08  ← ya calibrado  
Cruce Shibuya   | ?         | ?         ← MEDIR
Puerto Yokohama | ?         | ?         ← MEDIR
Paso Hakone     | ?         | ?         ← MEDIR
```

### Paso 3 — Añadir modo de exportación de POIs

Para facilitar la calibración colaborativa, añadir un botón en Settings que exporte las coordenadas actuales del coche y permita añadirlas como nuevo POI:

```kotlin
// En SettingsScreen:
Button(onClick = {
    val state = TelemetryManager.state.value
    // Mostrar dialog para nombrar el POI
    // Añadirlo a la lista de nodes de NavigationManager
}) {
    Text("Añadir POI aquí")
}
```

---

## Tests sugeridos

- Seleccionar destino "Barrio Histórico de Kioto" → la ruta azul debe terminar en la entrada real del barrio histórico del mapa de FH6.
- Llegar al destino → la instrucción debe decir "Llegando a..." y no desviar decenas de metros.
- Comparar la posición del marcador de destino con la ubicación real en MapGenie.
