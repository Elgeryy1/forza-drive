# MEJORA-01 — Foreground Service con notificación persistente

| Campo | Valor |
|---|---|
| Prioridad | CRÍTICA |
| Tipo | Backend |
| Esfuerzo estimado | 1 hora |

---

## Descripción

Convertir `UdpListenerService` en un Foreground Service con notificación persistente para que el sistema Android no lo mate cuando la app va al background. Sin esto, la telemetría se corta al minimizar la app.

Ver implementación completa en [BUG-02](../bugs/BUG-02-udp-service-sin-foreground.md).

---

## Resultado esperado

```
┌─────────────────────────────────────────┐
│ [ícono] ForzaDrive                      │
│         Forza conectado · Puerto 20440  │  ← notificación persistente
└─────────────────────────────────────────┘
```

La notificación actualiza su texto dinámicamente:
- `"Esperando Forza en puerto 20440"` — sin telemetría activa
- `"Forza conectado — recibiendo telemetría"` — datos llegando
- `"Desconectado"` — sin paquetes por > 3s
