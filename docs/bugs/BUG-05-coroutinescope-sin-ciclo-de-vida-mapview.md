# BUG-05 — `CoroutineScope` sin ciclo de vida en `ForzaMapView`

| Campo | Valor |
|---|---|
| Severidad | ALTO |
| Archivo | `ForzaMapView.kt` |
| Líneas afectadas | ~173 — `CoroutineScope(Dispatchers.IO).launch { ... }` |
| Esfuerzo estimado | 30 minutos |

---

## Descripción

Dentro del composable `ForzaMapView`, se lanza una coroutine en un scope global para cargar tiles:

```kotlin
// ForzaMapView.kt ~línea 173
LaunchedEffect(visibleTiles, tileUrlPattern) {
    visibleTiles.forEach { tile ->
        val key = "${tile.z}_${tile.x}_${tile.y}"
        if (!tileCache.containsKey(key)) {
            val url = ...
            CoroutineScope(Dispatchers.IO).launch {  // ← SCOPE SIN CICLO DE VIDA
                try {
                    val result = imageLoader.execute(request)
                    // ...
                    tileCache[key] = bitmap
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }
    }
}
```

`CoroutineScope(Dispatchers.IO).launch { ... }` crea un scope que **no está vinculado** al ciclo de vida del composable ni de la Activity. Cuando el composable es destruido (por rotación, navegación, o cierre), estas coroutines **siguen ejecutándose** e intentan actualizar el `tileCache` de un composable que ya no existe.

---

## Causa raíz

Se creó un scope desvinculado para evitar bloquear el `LaunchedEffect`, pero la solución correcta es usar el scope que Compose ya provee.

---

## Impacto

- Memory leak: las coroutines mantienen vivo el `tileCache` y el `context` incluso tras destruir el composable.
- Crash potencial: intentar acceder a `tileCache` (un `SnapshotStateMap`) desde un hilo IO tras destruir la Composition puede causar `IllegalStateException`.
- El `imageLoader` puede intentar ejecutar requests después de que el contexto ha sido destruido.

---

## Solución

### Usar `rememberCoroutineScope()` de Compose

`rememberCoroutineScope()` devuelve un scope vinculado al ciclo de vida del composable — se cancela automáticamente cuando el composable sale de la Composition.

```kotlin
@Composable
fun ForzaMapView(
    // ...
) {
    val context = LocalContext.current
    val imageLoader = remember { ImageLoader(context) }
    val tileCache = remember { mutableStateMapOf<String, ImageBitmap>() }

    // ANTES:
    // val scope = CoroutineScope(Dispatchers.IO)  ← no hacer esto

    // DESPUÉS:
    val composableScope = rememberCoroutineScope()  // ← vinculado al composable

    // ...

    LaunchedEffect(visibleTiles, tileUrlPattern) {
        visibleTiles.forEach { tile ->
            val key = "${tile.z}_${tile.x}_${tile.y}"
            if (!tileCache.containsKey(key)) {
                composableScope.launch(Dispatchers.IO) {  // ← usar el scope del composable
                    try {
                        val result = imageLoader.execute(request)
                        // ...
                        withContext(Dispatchers.Main) {
                            tileCache[key] = bitmap  // actualizar SnapshotState en Main
                        }
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }
            }
        }
    }
}
```

> **Nota importante:** Los `SnapshotStateMap` (como `mutableStateMapOf`) deben modificarse siempre desde el hilo principal (`Dispatchers.Main`). La lectura del tile desde IO y la escritura en el cache desde Main es el patrón correcto.

---

## Tests sugeridos

- Rotar la pantalla mientras se cargan tiles → sin `IllegalStateException` en Logcat.
- Navegar a SettingsScreen y volver → las coroutines de carga se cancelan y reinician correctamente.
- Android Studio → Profiler → Coroutines → no debe haber coroutines activas después de salir del composable.
