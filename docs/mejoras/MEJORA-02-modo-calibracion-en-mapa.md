# MEJORA-02 — Modo calibración interactivo con tap en el mapa

| Campo | Valor |
|---|---|
| Prioridad | Alta |
| Tipo | Frontend + Backend |
| Esfuerzo estimado | 1 día |

---

## Descripción

Actualmente calibrar el mapa requiere introducir 8 números en la pantalla de Settings: las coordenadas (X, Z) del juego y las coordenadas de píxel del mapa para 2 puntos. Es un proceso propenso a errores.

La mejora propone un flujo visual:
1. El usuario conduce hasta un landmark reconocible en Forza.
2. Pulsa "Capturar punto 1" → la app registra (posX, posZ) automáticamente.
3. El usuario toca el mapa en la pantalla donde debería estar ese landmark.
4. La app registra las coordenadas de píxel del toque.
5. Repetir para el punto 2.
6. La calibración se aplica automáticamente.

---

## Implementación

### Paso 1 — Añadir detección de tap en el mapa

```kotlin
// En ForzaMapView.kt — añadir callback de tap:
@Composable
fun ForzaMapView(
    // ...
    onMapTap: ((pixelX: Double, pixelY: Double) -> Unit)? = null,
    isCalibrationMode: Boolean = false,
) {
    // ...
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(autoCenter, isCalibrationMode) {
                if (isCalibrationMode) {
                    detectTapGestures { offset ->
                        // Convertir offset de pantalla a coordenadas de píxel del mapa
                        val pixelX = centerLng + (offset.x - width/2) / renderTileSize * 256.0
                        val pixelY = centerLat + (offset.y - height/2) / renderTileSize * 256.0
                        onMapTap?.invoke(pixelX, pixelY)
                    }
                } else {
                    detectTransformGestures { ... }
                }
            }
    )
}
```

### Paso 2 — UI del modo calibración

```kotlin
// En MainScreen.kt — overlay de calibración:
if (isCalibrationMode) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.5f)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF1C1B1F))
                .padding(24.dp)
        ) {
            val step = calibrationStep  // 1 o 2
            Text(
                "Modo calibración — Punto $step/2",
                color = Color(0xFFD0BCFF),
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp
            )
            Spacer(Modifier.height(12.dp))
            Text(
                when (step) {
                    1 -> "Conduce hasta un landmark y pulsa 'Capturar'.\nLuego toca el mapa donde está ese punto."
                    else -> "Conduce a un segundo landmark diferente\ny repite el proceso."
                },
                color = Color.White,
                textAlign = TextAlign.Center,
                fontSize = 13.sp
            )
            Spacer(Modifier.height(16.dp))

            // Mostrar coordenadas capturadas
            if (capturedGameCoords != null) {
                Text(
                    "Juego: X=${capturedGameCoords!!.first.format(1)}, Z=${capturedGameCoords!!.second.format(1)}",
                    color = Color(0xFF34A853),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp
                )
            }
            if (capturedMapCoords != null) {
                Text(
                    "Mapa: px=${capturedMapCoords!!.first.toInt()}, py=${capturedMapCoords!!.second.toInt()}",
                    color = Color(0xFF34A853),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp
                )
            }

            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = { /* capturar posición del coche */ },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8AB4F8))
                ) { Text("Capturar coche") }

                if (capturedGameCoords != null && capturedMapCoords != null) {
                    Button(
                        onClick = { /* avanzar al siguiente punto o guardar */ },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF34A853))
                    ) { Text(if (step == 1) "Siguiente →" else "Guardar") }
                }
            }
        }
    }
}
```

---

## Tests sugeridos

- Modo calibración: capturar el Festival → tocar el mapa en la posición correcta → el puntero del coche debe quedar alineado.
- Guardar calibración en modo calibración → abrir Settings → los valores deben aparecer correctos.
- Calibración incorrecta (puntos muy cercanos) → debe mostrarse un error de "Los puntos de calibración son demasiado próximos".
