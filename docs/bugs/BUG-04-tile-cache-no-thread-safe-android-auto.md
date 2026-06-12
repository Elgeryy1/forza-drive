# BUG-04 — `tileCache` no es thread-safe en `ForzaNavigationScreen`

| Campo | Valor |
|---|---|
| Severidad | ALTO |
| Archivo | `ForzaNavigationScreen.kt` |
| Líneas afectadas | ~47, ~230-260, ~302-323 |
| Esfuerzo estimado | 1 hora |

---

## Descripción

En `ForzaNavigationScreen`, el `tileCache` es un `mutableMapOf<String, Bitmap>()` (que internamente es un `LinkedHashMap`) accedido desde múltiples hilos:

- El **hilo principal** (Dispatchers.Main) lee el cache en `drawOnCarScreen()` al iterar `visibleTiles`
- Hilos de `Dispatchers.IO` escriben en el cache al descargar tiles

El código usa `synchronized(tileCache)` para proteger las operaciones, pero hay un problema: el **bloqueo no es aplicado de forma consistente**. En la línea ~302 del renderizado:

```kotlin
val bitmap = synchronized(tileCache) { tileCache[key] }  // ← lectura sincronizada ✓
```

Pero la iteración del cache en otras partes puede no estar sincronizada, y la escritura:

```kotlin
synchronized(tileCache) {
    tileCache[key] = result.bitmap  // ← escritura sincronizada ✓
}
```

El problema más grave es que `mutableMapOf()` devuelve un `LinkedHashMap` cuyo iterador **lanza `ConcurrentModificationException`** si se modifica mientras se itera, incluso con `synchronized` a nivel de método (porque `synchronized` en Kotlin sobre un objeto no previene `ConcurrentModificationException` durante iteración).

---

## Causa raíz

Se asumió que `synchronized(map)` es suficiente para thread safety, pero la iteración implícita en el renderizado no está protegida de modificaciones concurrentes.

---

## Impacto

- `ConcurrentModificationException` en el hilo de renderizado de Android Auto → crash de la pantalla del coche.
- Renderizado inconsistente: tiles pueden aparecer en el cache a medias durante la copia del bitmap.

---

## Solución

### Reemplazar `mutableMapOf()` por `ConcurrentHashMap`

```kotlin
// ANTES:
private val tileCache = mutableMapOf<String, Bitmap>()
private val loadingTiles = mutableSetOf<String>()

// DESPUÉS — thread-safe sin synchronized manual:
private val tileCache = java.util.concurrent.ConcurrentHashMap<String, Bitmap>()
private val loadingTiles = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
```

`ConcurrentHashMap` es thread-safe para lecturas/escrituras concurrentes **y** permite iterar de forma segura. Elimina la necesidad de `synchronized(tileCache)` en todos los accesos.

### Actualizar todos los accesos

```kotlin
// Leer (sin synchronized):
val bitmap = tileCache[key]

// Escribir (sin synchronized):
tileCache[key] = result.bitmap

// Verificar y marcar loading (atómico con computeIfAbsent):
val isNew = loadingTiles.add(key)  // devuelve false si ya existe
if (isNew) {
    // cargar el tile
}
```

---

## Tests sugeridos

- Conducir por el mapa en Android Auto durante 5 minutos variando velocidad → sin `ConcurrentModificationException` en Logcat.
- Forzar carga rápida de tiles haciendo zoom in/out agresivo → sin crash en la pantalla del coche.
- `adb logcat | grep ConcurrentModification` → 0 líneas.
