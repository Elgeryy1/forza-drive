# BUG-08 — `lastSpokenKey` duplicado en `NavigationManager` (nunca usado)

| Campo | Valor |
|---|---|
| Severidad | BAJO |
| Archivo | `NavigationManager.kt` |
| Líneas afectadas | ~98 y ~614 |
| Esfuerzo estimado | 10 minutos |

---

## Descripción

Hay dos campos `lastSpokenKey`:

1. En `NavigationManager` (línea ~98):
```kotlin
// NavigationManager object
private var lastSpokenKey = ""  // ← declarado pero NUNCA asignado ni leído aquí
```

2. En `VoiceGuidanceManager` (línea ~614):
```kotlin
// VoiceGuidanceManager object
private var lastSpokenKey = ""  // ← el REAL que se usa en speak()

fun speak(text: String, key: String) {
    if (key == lastSpokenKey) return  // ← usa este
    lastSpokenKey = key               // ← actualiza este
    // ...
}
```

El campo en `NavigationManager` se declara en la línea 98 pero nunca se usa en ningún método de `NavigationManager`. La deduplicación de voz la hace `VoiceGuidanceManager` internamente. El campo en `NavigationManager` es código muerto.

---

## Causa raíz

Refactorización incompleta: el campo se movió de `NavigationManager` a `VoiceGuidanceManager` pero no se eliminó el original.

---

## Fix

Eliminar la línea 98 de `NavigationManager`:

```kotlin
// ELIMINAR:
private var lastSpokenKey = ""
```

---

## Tests sugeridos

- `./gradlew compileDebugKotlin` → 0 errores.
- Las instrucciones de voz no deben repetirse innecesariamente (la deduplicación sigue funcionando en `VoiceGuidanceManager`).
