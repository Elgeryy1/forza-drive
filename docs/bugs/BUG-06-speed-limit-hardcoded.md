# BUG-06 — Límite de velocidad siempre hardcodeado a 120 km/h

| Campo | Valor |
|---|---|
| Severidad | MEDIO |
| Archivo | `MainScreen.kt` |
| Líneas afectadas | ~575-590 (señal de límite de velocidad circular) |
| Esfuerzo estimado | 1 hora |

---

## Descripción

La señal de límite de velocidad en la HUD del panel de conducción siempre muestra "120" km/h:

```kotlin
// MainScreen.kt ~línea 575
// European style speed limit (120 km/h) circular card sign
Box(
    modifier = Modifier
        .size(40.dp)
        .clip(CircleShape)
        .background(Color.White)
        .border(4.dp, Color(0xFFEA4335), CircleShape),
    contentAlignment = Alignment.Center
) {
    Text(
        text = "120",          // ← HARDCODED siempre 120
        color = Color.Black,
        fontSize = 14.sp,
        fontWeight = FontWeight.Black,
        fontFamily = FontFamily.SansSerif
    )
}
```

El `NavigationManager` ya tiene una lista de `SpeedTrap` con límites de velocidad por ubicación:

```kotlin
val speedTraps = listOf(
    SpeedTrap("trap_tokaido", "Radar Autopista Tokaido", 0f, 3000f, 150),
    SpeedTrap("trap_c1", "Radar C1 Loop Norte", 2000f, 1000f, 120),
    SpeedTrap("trap_shibuya", "Radar Cruce Shibuya", -2500f, 800f, 80),
    SpeedTrap("trap_fuji", "Radar Subida a Fuji", -6000f, -1500f, 90)
)
```

Pero este límite no se muestra dinámicamente — la señal siempre dice 120 aunque el coche esté en una zona de 80 km/h.

---

## Causa raíz

La señal fue añadida como placeholder visual para imitar Google Maps, pero nunca se conectó al sistema de speed traps.

---

## Impacto

- UX engañosa: el usuario ve 120 km/h aunque el límite real sea 80 km/h en Shibuya.
- El alerta de `nearSpeedTrap` sí aparece correctamente (tarjeta roja con 📷), pero la señal circular siempre dice 120.

---

## Solución

### Mostrar el límite del speed trap más cercano, o un valor por defecto

```kotlin
// En MainScreen.kt — reemplazar el Text hardcodeado:

// Antes:
Text(text = "120", ...)

// Después:
val speedLimit = nearSpeedTrap?.limitKmh ?: 120  // fallback 120 en autopista

Text(
    text = speedLimit.toString(),
    color = Color.Black,
    fontSize = when {
        speedLimit >= 100 -> 12.sp   // más texto, fuente más pequeña
        else -> 14.sp
    },
    fontWeight = FontWeight.Black,
    fontFamily = FontFamily.SansSerif
)
```

### Añadir un límite general basado en el tipo de carretera actual

```kotlin
// En NavigationManager — exponer el límite del tramo actual:
private val _currentSpeedLimit = MutableStateFlow(120)
val currentSpeedLimit: StateFlow<Int> = _currentSpeedLimit.asStateFlow()

// En updateCarPosition(), actualizar el límite según el tipo de carretera:
val limit = when (cachedStartSnapType) {
    "dirt"      -> 60
    "dirtSnow"  -> 50
    else        -> nearSpeedTrap?.limitKmh ?: 120
}
_currentSpeedLimit.value = limit
```

### Animación cuando cambia el límite

```kotlin
val speedLimit by NavigationManager.currentSpeedLimit.collectAsState()
val prevSpeedLimit = remember { mutableStateOf(speedLimit) }

val borderColor by animateColorAsState(
    targetValue = if (speedLimit < prevSpeedLimit.value) Color(0xFFEA4335) // nuevo límite es menor
                  else Color(0xFFEA4335),
    animationSpec = tween(300),
    label = "speedLimitBorder"
)
```

---

## Tests sugeridos

- Conducir hacia el radar de Shibuya → la señal circular debe cambiar de 120 a 80.
- Salir de la zona del radar → la señal vuelve a 120.
- Por camino de tierra → la señal debe mostrar 60.
