# MEJORA-06 — Comparativa de trazadas (overlay de sesiones)

| Campo | Valor |
|---|---|
| Prioridad | Media |
| Tipo | Frontend + Backend |
| Esfuerzo estimado | 2 días |

---

## Descripción

Al ver una sesión guardada, permitir comparar visualmente su trazada con otra sesión anterior usando colores diferenciados. Útil para analizar si se está tomando la misma línea de carrera entre sesiones.

---

## Implementación

### Paso 1 — Pantalla de comparación de sesiones

```kotlin
@Composable
fun SessionCompareScreen(
    session1: SessionEntity,
    session2: SessionEntity,
    trackPoints1: List<TrackPointEntity>,
    trackPoints2: List<TrackPointEntity>,
) {
    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF121212))) {
        // Mapa base (sin telemetría live, centrado en la trazada)
        StaticMapView(
            centerX = trackPoints1.map { it.posX }.average().toFloat(),
            centerZ = trackPoints1.map { it.posZ }.average().toFloat(),
        )

        // Trazada sesión 1 (azul)
        TrackOverlay(
            points = trackPoints1,
            color = Color(0xFF8AB4F8),
            speedColorize = false
        )

        // Trazada sesión 2 (naranja)
        TrackOverlay(
            points = trackPoints2,
            color = Color(0xFFFFAB40),
            speedColorize = false
        )

        // Leyenda
        ComparisonLegend(session1, session2)
    }
}
```

### Paso 2 — Heatmap de velocidad en la trazada

```kotlin
@Composable
fun TrackOverlay(
    points: List<TrackPointEntity>,
    color: Color,
    speedColorize: Boolean,
) {
    if (points.size < 2) return
    Canvas(modifier = Modifier.fillMaxSize()) {
        val maxSpeed = points.maxOf { it.speedKmh }

        for (i in 0 until points.size - 1) {
            val p1 = points[i]
            val p2 = points[i + 1]
            val s1 = gameCoordsToScreenOffset(p1.posX, p1.posZ)
            val s2 = gameCoordsToScreenOffset(p2.posX, p2.posZ)

            val segmentColor = if (speedColorize) {
                val ratio = p1.speedKmh / maxSpeed
                Color(
                    red = ratio,
                    green = 1f - ratio,
                    blue = 0f
                )
            } else color

            drawLine(
                color = segmentColor,
                start = s1, end = s2,
                strokeWidth = 4f,
                cap = StrokeCap.Round
            )
        }
    }
}
```

---

## Tests sugeridos

- Seleccionar 2 sesiones del mismo circuito → las trazadas deben superponerse aproximadamente.
- Trazadas de diferentes circuitos → deben verse en sus posiciones correctas en el mapa.
- Comparar sesión rápida vs lenta → el heatmap de velocidad debe mostrar diferencias claras en las frenadas.
