# BUG-03 — Tile cache sin límite de tamaño (memory leak)

| Campo | Valor |
|---|---|
| Severidad | ALTO |
| Archivos | `ForzaMapView.kt` (línea 61), `ForzaNavigationScreen.kt` (línea 47) |
| Esfuerzo estimado | 1 hora |

---

## Descripción

Ambas superficies de renderizado usan un cache de tiles de mapa sin límite de tamaño:

```kotlin
// ForzaMapView.kt
val tileCache = remember { mutableStateMapOf<String, ImageBitmap>() }  // ← sin límite

// ForzaNavigationScreen.kt
private val tileCache = mutableMapOf<String, Bitmap>()  // ← sin límite
```

Cada tile ocupa `256 × 256 × 4 bytes (ARGB_8888) = 262 KB`. Al navegar por el mapa a diferentes niveles de zoom, se acumulan tiles que nunca se liberan. Con uso normal de 30 minutos recorriendo el mapa de FH6 Japón:

- Zoom 14: el mapa completo tiene ~16×16 = 256 tiles = **67 MB**
- Con zoom dinámico (11-18), la variación genera tiles de múltiples niveles
- Estimación real: **200-400 MB** de tiles cacheados tras 1 hora de uso

---

## Causa raíz

Se usó un `Map` simple como cache sin política de evicción. Para un MVP es razonable, pero en producción causa `OutOfMemoryError` en dispositivos con poca RAM.

---

## Impacto

- `OutOfMemoryError` en dispositivos con < 3 GB de RAM tras uso prolongado.
- Degradación del rendimiento por presión en el GC.
- En Android Auto con pantallas de baja resolución, el impacto es menor pero existe.

---

## Solución — Implementar LRU cache con límite de memoria

### Paso 1 — Reemplazar el cache en `ForzaMapView.kt`

```kotlin
import android.util.LruCache

// Calcular 1/8 de la memoria disponible para tiles (máx. 64 MB)
val maxMemoryKB = (Runtime.getRuntime().maxMemory() / 1024).toInt()
val cacheSizeKB = (maxMemoryKB / 8).coerceAtMost(65_536)  // máx 64 MB

val tileCache = remember {
    object : LruCache<String, ImageBitmap>(cacheSizeKB) {
        override fun sizeOf(key: String, value: ImageBitmap): Int {
            // Cada pixel = 4 bytes (ARGB_8888), tile = 256×256
            return (256 * 256 * 4) / 1024  // en KB
        }
    }
}
```

Pero `LruCache` no es un `SnapshotStateMap`, así que Compose no recompone automáticamente cuando se carga un tile. Solución: mantener un `Set<String>` de keys cargadas como estado:

```kotlin
val tileCache = remember { object : LruCache<String, ImageBitmap>(cacheSizeKB) { ... } }
val loadedTileKeys = remember { mutableStateOf<Set<String>>(emptySet()) }

// Al cargar un tile:
tileCache.put(key, bitmap)
loadedTileKeys.value = loadedTileKeys.value + key  // trigger recomposición
```

### Paso 2 — Reemplazar en `ForzaNavigationScreen.kt`

```kotlin
// Usar ConcurrentHashMap con límite manual:
private val tileCache = object : java.util.LinkedHashMap<String, Bitmap>(64, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Bitmap>?): Boolean {
        return size > 200  // máximo 200 tiles (~52 MB)
    }
}
```

O usar `android.util.LruCache<String, Bitmap>` directamente:

```kotlin
private val tileCacheLru = android.util.LruCache<String, Bitmap>(
    (Runtime.getRuntime().maxMemory() / 1024 / 8).toInt().coerceAtMost(65_536)
) { _, bmp -> (bmp.byteCount / 1024) }
```

---

## Tests sugeridos

- Navegar por todo el mapa de Japón durante 10 minutos → la memoria de la app no debe superar 300 MB en el profiler.
- Hacer zoom in/out repetido → el GC no debe kila la app por OOM.
- Android Profiler: el heap de bitmaps debe estabilizarse, no crecer infinitamente.
