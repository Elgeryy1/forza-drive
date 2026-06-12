# MEJORA-05 — LRU cache de tiles con límite de memoria

| Campo | Valor |
|---|---|
| Prioridad | Alta |
| Tipo | Backend |
| Esfuerzo estimado | 1 hora |

---

## Descripción

Reemplazar los caches de tiles sin límite por `LruCache` con límite de ~1/8 de la memoria disponible.

Ver implementación completa en [BUG-03](../bugs/BUG-03-tile-cache-sin-limite.md).

---

## Métricas objetivo

| Escenario | Antes | Después |
|---|---|---|
| Heap tras 10 min de navegación | ~250 MB | ~60-80 MB |
| Tiles en cache simultáneos | ilimitado | ~200 tiles |
| Tiempo de carga de tile (hit) | <1ms | <1ms |
| Tiempo de carga de tile (miss) | 200-500ms | 200-500ms |
