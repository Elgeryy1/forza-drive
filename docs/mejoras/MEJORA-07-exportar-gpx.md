# MEJORA-07 — Exportar sesión como GPX / CSV

| Campo | Valor |
|---|---|
| Prioridad | Media |
| Tipo | Backend |
| Esfuerzo estimado | 3 horas |

---

## Descripción

Exportar sesiones guardadas en formato GPX (compatible con Google Earth, Strava, Garmin Connect) o CSV (para análisis en Excel/Python).

---

## Implementación

### Exportar a GPX

```kotlin
fun exportSessionToGpx(
    session: SessionEntity,
    points: List<TrackPointEntity>,
    calibration: CalibrationData,
): String {
    val sb = StringBuilder()
    sb.appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
    sb.appendLine("""<gpx version="1.1" creator="ForzaDrive" xmlns="http://www.topografix.com/GPX/1/1">""")
    sb.appendLine("""  <trk>""")
    sb.appendLine("""    <name>${session.destinationName ?: "Sesión ForzaDrive"}</name>""")
    sb.appendLine("""    <trkseg>""")

    points.forEach { pt ->
        // Convertir coordenadas de juego a lat/lng reales usando calibración
        // En este caso usamos las coordenadas de píxel como "lat/lng" aproximadas
        val latLng = CoordinateCalibration.gameToLatLng(pt.posX, pt.posZ)
        val lat = latLng.first
        val lng = latLng.second
        val time = java.time.Instant.ofEpochMilli(pt.timestampMs)
            .toString()  // ISO 8601

        sb.appendLine("""      <trkpt lat="$lat" lon="$lng">""")
        sb.appendLine("""        <time>$time</time>""")
        sb.appendLine("""        <extensions>""")
        sb.appendLine("""          <speed>${pt.speedKmh / 3.6f}</speed>""")  // m/s
        sb.appendLine("""          <gear>${pt.gear}</gear>""")
        sb.appendLine("""        </extensions>""")
        sb.appendLine("""      </trkpt>""")
    }

    sb.appendLine("""    </trkseg>""")
    sb.appendLine("""  </trk>""")
    sb.appendLine("""</gpx>""")
    return sb.toString()
}
```

### Exportar a CSV

```kotlin
fun exportSessionToCsv(points: List<TrackPointEntity>): String {
    val sb = StringBuilder()
    sb.appendLine("timestamp_ms,pos_x,pos_z,speed_kmh,gear,throttle,brake")
    points.forEach { pt ->
        sb.appendLine("${pt.timestampMs},${pt.posX},${pt.posZ},${pt.speedKmh},${pt.gear},${pt.throttle},${pt.brake}")
    }
    return sb.toString()
}
```

### UI de exportación

```kotlin
// En SessionCard o pantalla de detalle:
Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    OutlinedButton(onClick = { shareFile(exportSessionToGpx(session, points)) }) {
        Text("Exportar GPX")
    }
    OutlinedButton(onClick = { shareFile(exportSessionToCsv(points)) }) {
        Text("Exportar CSV")
    }
}

fun shareFile(content: String, filename: String) {
    val uri = FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        File(context.cacheDir, filename).also { it.writeText(content) }
    )
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_STREAM, uri)
    }
    context.startActivity(Intent.createChooser(intent, "Exportar sesión"))
}
```

---

## Tests sugeridos

- Exportar GPX → abrir en Google Earth → la trazada debe verse en el mapa ficticio de Japón de FH6.
- Exportar CSV → abrir en Excel → velocidad, marcha y pedales deben tener valores coherentes.
- El archivo GPX debe ser válido según el validador `https://www.topografix.com/gpx_validation.asp`.
