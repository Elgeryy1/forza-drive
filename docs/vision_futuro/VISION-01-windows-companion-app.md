# VISIÓN 01 — ForzaDrive Windows Companion App

| Campo | Valor |
|---|---|
| Tipo | Aplicación de escritorio Windows |
| Tecnología sugerida | .NET 8 + WinUI 3 / WPF / Electron + React |
| Esfuerzo estimado | 2-3 meses para MVP |
| Potencial comercial | Alto — nicho sim-racing con ~5M jugadores activos en FH6 |

---

## ¿Por qué una app Windows?

ForzaDrive Android ya hace lo imposible en móvil. Pero el PC donde corre Forza tiene ventajas enormes:

1. **Latencia cero** — la telemetría UDP llega al mismo PC, sin WiFi de por medio.
2. **Pantalla grande** — mapas de alta resolución, múltiples panels simultáneos.
3. **Procesamiento** — más CPU para análisis en tiempo real, ML, predicciones.
4. **Integración con el ecosistema** — OBS, Discord, Streamlabs, Xbox Game Bar.

---

## Arquitectura propuesta

```
[Forza Horizon 6]
      │ UDP :20440 (localhost)
      ▼
[ForzaDrive.exe — Windows App]
      │
      ├── Dashboard principal (WinUI 3)
      │       ├── Mapa en tiempo real (WebView2 + MapLibre GL)
      │       ├── HUD de telemetría
      │       ├── Historial de sesiones
      │       └── Análisis de conducción
      │
      ├── WebSocket Server :8765 (opcional)
      │       └── Para conectar ForzaDrive Android como pantalla secundaria
      │
      └── OBS Integration (WebSocket a OBS)
              └── Actualiza fuentes de overlay en tiempo real
```

---

## Feature Set completo para la app Windows

### 1. Dashboard de telemetría en tiempo real

Panel principal con múltiples widgets arrastrables (tipo iRacing Crew Chief):

```
┌────────────────────────────────────────────────────────────────┐
│  ForzaDrive Windows                            ● LIVE  240km/h │
├──────────────────┬─────────────────────────────────────────────┤
│                  │  RPM ████████████░░░  7840/8200             │
│   MAPA           │  MARCHA    6                                │
│   (tiempo real)  │  THROTTLE  ████████░░  82%                  │
│                  │  BRAKE     ░░░░░░░░░░   0%                  │
│                  │  G-LAT     +1.84g ◄──►                      │
│                  │  G-LON     -0.21g ▲▼                        │
├──────────────────┴─────────────────────────────────────────────┤
│  VUELTA  3    1:42.847    MEJOR 1:41.203    DELTA +1.644       │
│  SECTOR 1 ✓ 0:34.1  SECTOR 2 ✓ 0:38.4  SECTOR 3 0:30.3...    │
└────────────────────────────────────────────────────────────────┘
```

**Campos telemetría FH6 disponibles (324 bytes):**

| Offset | Campo | Tipo | Descripción |
|--------|-------|------|-------------|
| 0 | IsRaceOn | S32 | 1 = carrera activa |
| 4 | TimestampMs | U32 | Timestamp en ms |
| 8 | MaxRpm | F32 | RPM máximo del motor |
| 12 | IdleRpm | F32 | RPM en ralentí |
| 16 | CurrentRpm | F32 | RPM actual |
| 20-52 | Aceleraciones | F32×9 | X, Y, Z en m/s² |
| 56 | Yaw | F32 | Guiñada en rad/s |
| 60 | Pitch | F32 | Cabeceo en rad/s |
| 64 | Roll | F32 | Balanceo en rad/s |
| 68-128 | Velocidades ruedas | F32×16 | Por rueda (fl,fr,rl,rr) × 4 |
| 132-196 | Suspensión | F32×16 | Recorrido y velocidad por rueda |
| 200-244 | Slips y freno | F32×12 | Slips combinados, freno, mano |
| 244 | PositionX | F32 | Posición X en el mundo |
| 248 | PositionY | F32 | Posición Y (altura) |
| 252 | PositionZ | F32 | Posición Z en el mundo |
| 256 | Speed | F32 | Velocidad en m/s |
| 260-268 | Velocidad 3D | F32×3 | VX, VY, VZ en m/s |
| 272 | NormSuspTL/TR/RL/RR | F32×4 | Viaje suspensión normalizado |
| 288 | TireSlipRatioFL/FR/RL/RR | F32×4 | Slip de neumático |
| 304 | WheelRotationSpeedFL... | F32×4 | Velocidad rotación |
| 308 | WheelOnRumbleFL... | F32×4 | ¿En bordillo? |
| 312 | WheelInPuddleFL... | F32×4 | ¿En charco? |
| 315 | Throttle | U8 | Acelerador 0-255 |
| 316 | Brake | U8 | Freno 0-255 |
| 317 | Clutch | U8 | Embrague 0-255 |
| 318 | HandBrake | U8 | Freno de mano 0-255 |
| 319 | Gear | U8 | Marcha (0=R, 11=N, 1-6=marchas) |
| 320 | Steer | S8 | Volante -127..127 |
| 321 | NormalDrivingLine | S8 | Línea de conducción óptima |

> **Nota:** ForzaDrive Android solo usa una fracción de estos campos. La app Windows puede usar **todos**.

---

### 2. Mapa avanzado con MapLibre GL JS

```javascript
// Mapa en WebView2 con MapLibre GL JS:
const map = new maplibregl.Map({
    container: 'map',
    style: 'forza-style.json',  // tiles MapGenie FH6
    zoom: 15,
});

// Actualizar posición del coche en tiempo real via WebSocket interno:
ws.onmessage = (event) => {
    const tel = JSON.parse(event.data);
    const [lat, lng] = gameToLatLng(tel.posX, tel.posZ);

    // Actualizar puntero del coche con rotación suave
    map.easeTo({ center: [lng, lat], bearing: tel.yaw * 180 / Math.PI });
    carMarker.setLngLat([lng, lat]);

    // Añadir punto a la trazada
    addTrackPoint(lng, lat, tel.speedKmh);
};
```

Características del mapa Windows que no tiene el Android:
- Zoom hasta nivel 18 con interpolación suave
- Múltiples capas: carreteras, puntos de interés, radares, circuitos
- Click derecho en el mapa → "Navegar aquí" → route building
- Replay visual de sesiones grabadas con velocidad ajustable

---

### 3. Análisis de conducción con visualizaciones

**A) Gráfico de telemetría sincronizado con el mapa:**

```python
# Ejemplo de análisis posible con los datos exportados:
import pandas as pd
import matplotlib.pyplot as plt

df = pd.read_csv("sesion.csv")

fig, (ax1, ax2, ax3) = plt.subplots(3, 1, figsize=(14, 8), sharex=True)

ax1.plot(df.session_time_s, df.speed_kmh, 'g-', linewidth=0.8)
ax1.set_ylabel('Velocidad (km/h)')
ax1.fill_between(df.session_time_s, df.speed_kmh, alpha=0.2)

ax2.plot(df.session_time_s, df.throttle/255*100, 'g-', linewidth=0.8, label='Acelerador')
ax2.plot(df.session_time_s, df.brake/255*100, 'r-', linewidth=0.8, label='Freno')
ax2.set_ylabel('Inputs (%)')
ax2.legend()

ax3.plot(df.session_time_s, df.rpm, 'b-', linewidth=0.8)
ax3.set_ylabel('RPM')
ax3.set_xlabel('Tiempo (s)')
```

**B) Mapa de calor de frenadas:**

Detectar automáticamente los puntos de freno (cuando brake > 100 y velocidad decrece > 50 km/h) y mostrarlos como puntos rojos en el mapa.

**C) Análisis de slip de neumáticos:**

Con los campos `TireSlipRatioFL/FR/RL/RR`, detectar pérdidas de tracción, sobrevirajes y subvirajes. Mostrar en el mapa dónde el coche pierde adherencia.

---

### 4. Integración con OBS Studio

ForzaDrive Windows puede actuar como fuente para OBS via el plugin WebSocket de OBS:

```csharp
// Actualizar una fuente de texto en OBS con la velocidad actual:
await obsClient.Requests.SetInputSettings("ForzaSpeed", new Dictionary<string, object> {
    ["text"] = $"{speedKmh:F0} km/h"
});

// Mostrar/ocultar el panel de ruta cuando hay navegación activa:
if (hasActiveNavigation) {
    await obsClient.Requests.SetSceneItemEnabled("ForzaRouteOverlay", true);
}
```

**Overlay para streaming:**

El overlay HTML de la MEJORA-08 del test.py original aplica aquí, pero con muchos más datos:
- Velocidad, marcha, RPM, G-forces
- Tiempo de vuelta en tiempo real
- Mini-mapa de la posición
- Radar de velocidad activo

---

### 5. Predictor de vuelta (ML)

Con suficientes datos de sesiones, entrenar un modelo ligero (scikit-learn o ONNX Runtime) que prediga:
- Tiempo de vuelta final basándose en los primeros 2 sectores
- Zonas donde se puede mejorar el tiempo (comparando con la vuelta referencia)
- Velocidad de entrada óptima a cada curva

```python
from sklearn.ensemble import GradientBoostingRegressor
import onnxruntime as rt

# Entrenar con sesiones grabadas:
# features: sectores 1 y 2 tiempo, velocidad media, aceleración media
# target: tiempo de vuelta final
model = GradientBoostingRegressor(n_estimators=100, max_depth=3)
model.fit(X_train, y_train)

# Exportar a ONNX para usar en la app Windows:
from skl2onnx import convert_sklearn
model_onnx = convert_sklearn(model, "lap_predictor", ...)
```

---

## Stack tecnológico recomendado

### Opción A — WinUI 3 + .NET 8 (nativa Microsoft, mejor integración Windows 11)

```xml
<!-- .NET 8 WinUI 3 -->
<PackageReference Include="Microsoft.WindowsAppSDK" Version="1.6.*" />
<PackageReference Include="Microsoft.Graphics.Win2D" />  <!-- para el mapa Canvas -->
<PackageReference Include="Microsoft.Web.WebView2" />    <!-- para MapLibre GL -->
<PackageReference Include="obs-websocket-dotnet" />      <!-- OBS integration -->
```

### Opción B — Electron + React (más rápido de desarrollar, cross-platform)

```json
{
  "dependencies": {
    "electron": "^32",
    "react": "^18",
    "maplibre-gl": "^4",
    "recharts": "^2",
    "dgram": "^1"
  }
}
```

**Recomendación:** WinUI 3 para una experiencia Windows 11 nativa. Electron si se quiere llegar también a macOS para los jugadores de FH6 en Mac con Game Pass.

---

## Roadmap de desarrollo

```
Semana 1-2: UDP receiver + parser completo (todos los campos)
Semana 3-4: Dashboard básico (velocidad, RPM, marcha, mapa)
Semana 5-6: Grabación de sesiones + visualización de trazada
Semana 7-8: Overlay OBS + streaming integration
Semana 9-10: Análisis avanzado + comparativa de sesiones
Semana 11-12: Lap timer + sector splits
Mes 3: ML predictor + distribución en Microsoft Store
```

---

## Monetización

| Modelo | Precio | Audiencia |
|---|---|---|
| Freemium (básico gratis) | Gratis / EUR 9.99 Pro | Jugadores casuales |
| Suscripción anual | EUR 19.99/año | Simracers activos |
| Licencia streamer | EUR 49.99 | Streamers de Forza |
| API para terceros | EUR 99/mes | Desarrolladores de overlays |
