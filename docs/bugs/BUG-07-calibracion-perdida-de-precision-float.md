# BUG-07 — Calibración pierde precisión al guardar Double como Float

| Campo | Valor |
|---|---|
| Severidad | MEDIO |
| Archivo | `UdpListenerService.kt` (método `saveCalibration` de `TelemetryManager`) |
| Líneas afectadas | ~112-122 |
| Esfuerzo estimado | 1 hora |

---

## Descripción

Los valores de calibración de píxeles del mapa son números del orden de `2087415.0` (coordenadas en píxeles a zoom 14 de MapGenie). Se almacenan internamente como `Double` pero se **guardan y cargan como `Float`** en SharedPreferences:

```kotlin
// Guardar — pierde precisión al convertir Double → Float:
prefs.edit()
    .putFloat("lat1", l1.toFloat())   // 2087415.0 → 2087415.0f (7 dígitos significativos)
    .putFloat("lng1", ln1.toFloat())  // 2089486.0 → 2089486.0f
    .apply()

// Cargar — carga Float, convierte a Double:
lat1.value = prefs.getFloat("lat1", 2087415.0f).toDouble()
```

`Float` tiene 7 dígitos significativos de precisión. Los valores de calibración son del orden de `2.0×10^6`, lo que deja solo 1 decimal de precisión después del punto. Pero la calibración requiere subdivisiones de píxel para una buena alineación — un error de ±1 píxel a zoom 14 equivale a ~20 metros en el mapa del juego.

**Ejemplo:**
- Valor original: `2087415.123456`
- Guardado como Float: `2087415.0` (se pierden los decimales)
- Error acumulado: puede ser de varios píxeles → desalineación del puntero de 10-50 metros

---

## Causa raíz

`SharedPreferences` no tiene `putDouble()`. El desarrollador usó `putFloat()` como alternativa sin considerar la pérdida de precisión.

---

## Solución

### Opción A — Guardar como `Long` (reinterpretación de bits)

`Double.toLongBits()` convierte el Double a su representación en bits como Long, sin pérdida de precisión:

```kotlin
// Guardar sin pérdida de precisión:
prefs.edit()
    .putLong("lat1", java.lang.Double.doubleToRawLongBits(l1))
    .putLong("lng1", java.lang.Double.doubleToRawLongBits(ln1))
    .apply()

// Cargar:
lat1.value = java.lang.Double.longBitsToDouble(prefs.getLong("lat1",
    java.lang.Double.doubleToRawLongBits(2087415.0)))
```

### Opción B — Guardar como `String` (más legible)

```kotlin
prefs.edit()
    .putString("lat1", l1.toString())
    .apply()

// Cargar:
lat1.value = prefs.getString("lat1", "2087415.0")?.toDoubleOrNull() ?: 2087415.0
```

### Opción C — Migrar a Jetpack DataStore (recomendada)

DataStore Preferences soporta `Double` nativamente:

```kotlin
val LAT1_KEY = doublePreferencesKey("lat1")

// Guardar:
dataStore.edit { it[LAT1_KEY] = l1 }

// Leer:
dataStore.data.map { it[LAT1_KEY] ?: 2087415.0 }
```

---

## Tests sugeridos

- Guardar calibración con un punto 2 con coordenada `2089556.789012` → reabrir app → el valor cargado debe tener los decimales intactos.
- Comparar la posición del puntero antes y después de guardar/cargar → no debe haber desplazamiento visible.
- Verificar en Logcat que los valores cargados coinciden exactamente con los guardados.
