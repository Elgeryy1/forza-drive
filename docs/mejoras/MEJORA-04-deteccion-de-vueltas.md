# MEJORA-04 — Detección de vueltas y tiempos por sector

| Campo | Valor |
|---|---|
| Prioridad | Alta |
| Tipo | Backend + Frontend |
| Esfuerzo estimado | 2 días |

---

## Descripción

Detectar automáticamente cuando el coche completa una vuelta a un circuito o un recorrido entre dos puntos, calcular el tiempo por vuelta y compararlo con la mejor vuelta de la sesión.

FH6 tiene circuitos propios (Nagoya Circuit, Autopista C1) donde este sistema tiene más sentido.

---

## Implementación

### Paso 1 — LapDetector en NavigationManager

```kotlin
data class LapTime(
    val lapNumber: Int,
    val timeMs: Long,
    val maxSpeedKmh: Float,
    val avgSpeedKmh: Float,
)

class LapDetector(
    private val finishX: Float,
    private val finishZ: Float,
    private val radiusM: Float = 20f,
) {
    private var lapStart = 0L
    private var inZone = false
    private var lapCount = 0
    private var bestLapMs = Long.MAX_VALUE
    val lapTimes = mutableListOf<LapTime>()

    fun update(carX: Float, carZ: Float, speedKmh: Float, timestampMs: Long): LapTime? {
        if (speedKmh < 20f) return null  // parado

        val dist = sqrt((carX - finishX).pow(2) + (carZ - finishZ).pow(2))
        val nowInZone = dist < radiusM

        return if (nowInZone && !inZone && lapStart > 0L) {
            val elapsed = timestampMs - lapStart
            lapCount++
            lapStart = timestampMs
            inZone = true
            val lap = LapTime(lapCount, elapsed, 0f, 0f)
            lapTimes.add(lap)
            if (elapsed < bestLapMs) bestLapMs = elapsed
            lap
        } else {
            if (!nowInZone) inZone = false
            if (lapStart == 0L && nowInZone) lapStart = timestampMs
            null
        }
    }

    val bestLap: LapTime? get() = lapTimes.minByOrNull { it.timeMs }
    val lastLap: LapTime? get() = lapTimes.lastOrNull()
    val deltaToBest: Long? get() = lastLap?.let { it.timeMs - (bestLapMs.takeIf { it < Long.MAX_VALUE } ?: return null) }
}
```

### Paso 2 — Overlay de vueltas en la HUD

```kotlin
// En MainScreen.kt — mostrar cuando hay un circuito activo:
if (lapDetector.lastLap != null) {
    Card(
        modifier = Modifier
            .align(Alignment.TopEnd)
            .padding(top = 70.dp, end = 16.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xF0181A1F))
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                "VUELTA ${lapDetector.lapCount}",
                color = Color(0xFFD0BCFF),
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp
            )
            Text(
                formatLapTime(lapDetector.lastLap!!.timeMs),
                color = Color.White,
                fontFamily = FontFamily.Monospace,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold
            )
            lapDetector.deltaToBest?.let { delta ->
                Text(
                    text = if (delta < 0) "-${formatLapTime(-delta)}" else "+${formatLapTime(delta)}",
                    color = if (delta < 0) Color(0xFF34A853) else Color(0xFFEA4335),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            lapDetector.bestLap?.let {
                Text("Mejor: ${formatLapTime(it.timeMs)}", color = Color(0xFFBDC1C6), fontSize = 11.sp)
            }
        }
    }
}

private fun formatLapTime(ms: Long): String {
    val m = ms / 60_000
    val s = (ms % 60_000) / 1000
    val milli = (ms % 1000) / 10
    return "%d:%02d.%02d".format(m, s, milli)
}
```

---

## Tests sugeridos

- Hacer una vuelta al C1 Loop → el timer debe aparecer al cruzar la meta y mostrar el tiempo.
- Segunda vuelta más rápida → el delta debe ser negativo y en verde.
- Segunda vuelta más lenta → delta positivo en rojo.
