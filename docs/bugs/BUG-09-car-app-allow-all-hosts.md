# BUG-09 — `ForzaCarAppService` usa `ALLOW_ALL_HOSTS_VALIDATOR` (inseguro en producción)

| Campo | Valor |
|---|---|
| Severidad | MEDIO |
| Archivo | `ForzaCarAppService.kt` |
| Líneas afectadas | 15-17 |
| Esfuerzo estimado | 30 minutos |

---

## Descripción

```kotlin
class ForzaCarAppService : CarAppService() {
    override fun createHostValidator(): HostValidator {
        // Allow all houses validator for debug and developer mode flexibility
        return HostValidator.ALLOW_ALL_HOSTS_VALIDATOR  // ← permite CUALQUIER host
    }
}
```

`ALLOW_ALL_HOSTS_VALIDATOR` significa que **cualquier aplicación** puede conectarse al `CarAppService` como host de Android Auto, no solo la app oficial de Android Auto/AA para teléfono. Esto expone el servicio a ser usado por hosts maliciosos.

El comentario dice "debug and developer mode flexibility" pero este validador se aplica también en builds de release.

---

## Causa raíz

Durante el desarrollo es conveniente usar `ALLOW_ALL_HOSTS_VALIDATOR` para evitar problemas con el emulador de escritorio de Android Auto. Se olvidó restringirlo para release.

---

## Impacto

- En producción, cualquier app con el intent `androidx.car.app.CarAppService` podría conectarse al servicio.
- Bajo para el uso actual (app de telemetría de juego), pero es una mala práctica documentada por Google.

---

## Solución

### Usar `ALLOW_ALL_HOSTS_VALIDATOR` solo en debug

```kotlin
class ForzaCarAppService : CarAppService() {
    override fun createHostValidator(): HostValidator {
        return if (BuildConfig.DEBUG) {
            // Solo en debug: permite el emulador de escritorio de AA
            HostValidator.ALLOW_ALL_HOSTS_VALIDATOR
        } else {
            // En release: solo hosts oficiales (Android Auto / AA for Phone)
            HostValidator.Builder(applicationContext)
                .addAllowedHosts(androidx.car.app.R.array.hosts_allowlist_sample)
                .build()
        }
    }
}
```

O si se quiere soportar solo Android Auto oficial:

```kotlin
return HostValidator.Builder(applicationContext)
    .addAllowedHost(
        "com.google.android.projection.gearhead",  // Android Auto
        "GOOGLE_ANDROID_AUTO_CERTIFICATE_HASH"     // certificado oficial
    )
    .build()
```

---

## Tests sugeridos

- Build debug: Android Auto Desktop Head Unit funciona correctamente.
- Build release: `adb shell am startservice -n com.aistudio.forzadrive.ntmxpq/.car.ForzaCarAppService` desde una app no autorizada debe ser rechazado.
