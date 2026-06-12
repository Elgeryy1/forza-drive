# VISIÓN 03 — Análisis avanzado con telemetría completa (324 bytes)

| Campo | Valor |
|---|---|
| Tipo | Módulo de análisis — Windows/Web |
| Tecnología | Python (pandas, matplotlib, scikit-learn) / C# |
| Esfuerzo estimado | 1 mes para análisis completo |
| Valor | Herramienta para jugadores competitivos y speedrunners |

---

## Descripción

ForzaDrive Android usa solo 9 de los ~50 campos disponibles en el paquete de 324 bytes de FH6. La app Windows puede usar **todos** para análisis que van mucho más allá de mostrar velocidad y posición.

---

## Campos no usados actualmente con alto valor analítico

### Suspensión y dinámica de ruedas

```python
# Offsets de suspensión en el paquete FH6 (bytes):
SUSPENSION_TRAVEL_FL = 212   # F32 — Recorrido suspensión delantera izquierda
SUSPENSION_TRAVEL_FR = 216   # F32 — Recorrido suspensión delantera derecha
SUSPENSION_TRAVEL_RL = 220   # F32 — Recorrido suspensión trasera izquierda
SUSPENSION_TRAVEL_RR = 224   # F32 — Recorrido suspensión trasera derecha

WHEEL_ROTATION_FL = 304      # F32 — Velocidad angular rueda FL (rad/s)
WHEEL_ROTATION_FR = 308
WHEEL_ROTATION_RL = 312
WHEEL_ROTATION_RR = 316

TIRE_SLIP_RATIO_FL = 288     # F32 — Slip ratio neumático FL
TIRE_SLIP_RATIO_FR = 292
TIRE_SLIP_RATIO_RL = 296
TIRE_SLIP_RATIO_RR = 300

WHEEL_ON_RUMBLE_STRIP = 320  # F32×4 — 0/1 si está en bordillo
```

### Análisis de neumáticos

```python
import struct
import numpy as np

def parse_full_telemetry(data: bytes) -> dict:
    if len(data) < 324:
        return {}
    buf = memoryview(data)

    def f32(offset): return struct.unpack_from('<f', buf, offset)[0]
    def u8(offset):  return struct.unpack_from('B', buf, offset)[0]
    def s8(offset):  return struct.unpack_from('b', buf, offset)[0]

    return {
        # Básicos
        'speed_kmh': f32(256) * 3.6,
        'rpm': f32(16), 'max_rpm': f32(8), 'idle_rpm': f32(12),
        'gear': u8(319), 'throttle': u8(315), 'brake': u8(316),
        'clutch': u8(317), 'handbrake': u8(318), 'steer': s8(320),

        # Posición y orientación
        'pos_x': f32(244), 'pos_y': f32(248), 'pos_z': f32(252),
        'yaw': f32(56), 'pitch': f32(60), 'roll': f32(64),

        # Velocidad 3D
        'vel_x': f32(260), 'vel_y': f32(264), 'vel_z': f32(268),

        # Aceleraciones (G-forces)
        'accel_x': f32(20), 'accel_y': f32(24), 'accel_z': f32(28),

        # Neumáticos — slip ratio (0 = sin deslizamiento, >0.1 = patinaje)
        'slip_fl': f32(288), 'slip_fr': f32(292),
        'slip_rl': f32(296), 'slip_rr': f32(300),

        # Suspensión — recorrido normalizado (0-1)
        'susp_fl': f32(200), 'susp_fr': f32(204),
        'susp_rl': f32(208), 'susp_rr': f32(212),

        # Velocidad rotación ruedas
        'wheel_fl': f32(304), 'wheel_fr': f32(308),
        'wheel_rl': f32(312), 'wheel_rr': f32(316),

        # Bordillo / charco
        'on_rumble_fl': f32(320), 'on_rumble_fr': f32(324),
        'on_puddle_fl': f32(328), 'on_puddle_fr': f32(332),

        # Línea óptima de conducción (0-1)
        'driving_line': s8(321),
    }
```

### Análisis de sobreviraje/subviraje

```python
def classify_handling(tel: dict) -> str:
    """
    Detecta el comportamiento dinámico del coche en cada frame.
    """
    steer_input = tel['steer'] / 127.0   # -1 a +1
    slip_front = (abs(tel['slip_fl']) + abs(tel['slip_fr'])) / 2
    slip_rear  = (abs(tel['slip_rl']) + abs(tel['slip_rr'])) / 2

    if slip_rear > slip_front + 0.15 and abs(steer_input) > 0.2:
        return 'OVERSTEER'    # trasero patina más que el delantero
    elif slip_front > slip_rear + 0.15:
        return 'UNDERSTEER'   # delantero patina más que el trasero
    elif slip_front > 0.3 or slip_rear > 0.3:
        return 'WHEELSPIN'    # patinaje general (aceleración)
    return 'NEUTRAL'
```

---

## Visualizaciones avanzadas

### 1. Trazada con heatmap de comportamiento dinámico

```python
import matplotlib.pyplot as plt
from matplotlib.collections import LineCollection
import numpy as np

def plot_handling_map(df):
    """
    Dibuja la trazada coloreada por comportamiento:
    - Azul: neutro/bueno
    - Amarillo: subviraje
    - Rojo: sobreviraje
    - Verde: acelerando sin patinar
    """
    fig, ax = plt.subplots(figsize=(12, 10), facecolor='#0A0A0A')
    ax.set_facecolor('#0A0A0A')

    color_map = {'NEUTRAL': '#00E5FF', 'UNDERSTEER': '#FFD23F',
                 'OVERSTEER': '#FF3B30', 'WHEELSPIN': '#34A853'}

    points = np.array([df['pos_x'], df['pos_z']]).T.reshape(-1, 1, 2)
    segments = np.concatenate([points[:-1], points[1:]], axis=1)
    colors = [color_map[h] for h in df['handling'][:-1]]

    lc = LineCollection(segments, colors=colors, linewidth=2, alpha=0.9)
    ax.add_collection(lc)
    ax.autoscale()
    ax.set_aspect('equal')
    ax.axis('off')
    ax.set_title('Mapa de comportamiento dinámico', color='white', fontsize=16)

    # Leyenda
    from matplotlib.patches import Patch
    legend = [Patch(color=v, label=k) for k, v in color_map.items()]
    ax.legend(handles=legend, loc='lower right', facecolor='#1A1A1A',
              labelcolor='white', fontsize=10)

    plt.tight_layout()
    plt.savefig('handling_map.png', dpi=150, facecolor='#0A0A0A')
```

### 2. Análisis de frenadas

```python
def detect_braking_zones(df, min_decel=-5.0):
    """
    Detecta zonas de frenada (deceleración longitudinal > threshold).
    Calcula: punto de frenada, distancia de parada, velocidad de entrada.
    """
    in_brake = False
    zones = []
    start_idx = 0

    for i, row in df.iterrows():
        g_lon = row['accel_z'] / 9.81  # en G
        if not in_brake and g_lon < min_decel:
            in_brake = True
            start_idx = i
        elif in_brake and g_lon >= min_decel * 0.5:
            in_brake = False
            zones.append({
                'start_idx': start_idx,
                'end_idx': i,
                'entry_speed': df.loc[start_idx, 'speed_kmh'],
                'min_speed':   df.loc[start_idx:i, 'speed_kmh'].min(),
                'duration_ms': df.loc[i, 'timestamp_ms'] - df.loc[start_idx, 'timestamp_ms'],
                'pos_x': df.loc[start_idx, 'pos_x'],
                'pos_z': df.loc[start_idx, 'pos_z'],
            })
    return pd.DataFrame(zones)
```

### 3. Análisis de setup del coche (suspensión)

```python
def analyze_suspension_balance(df):
    """
    Detecta si la afinación del coche tiene el peso bien distribuido.
    """
    susp_front = (df['susp_fl'] + df['susp_fr']) / 2
    susp_rear  = (df['susp_rl'] + df['susp_rr']) / 2

    # Durante frenada (brake > 0.5):
    braking = df[df['brake'] > 127]
    front_load_braking = braking['susp_fl'] + braking['susp_fr']
    rear_load_braking  = braking['susp_rl'] + braking['susp_rr']
    brake_bias = front_load_braking.mean() / (front_load_braking.mean() + rear_load_braking.mean())

    # Durante aceleración (throttle > 0.5 + en marcha > 1):
    accelerating = df[(df['throttle'] > 127) & (df['gear'] > 1)]
    weight_transfer = accelerating['susp_rl'].mean() - accelerating['susp_fl'].mean()

    return {
        'brake_bias_pct': brake_bias * 100,
        'weight_transfer_accel': weight_transfer,
        'recommendation': 'Aumentar bias trasero' if brake_bias < 0.45 else
                          'Reducir bias trasero' if brake_bias > 0.60 else 'Balance OK'
    }
```

---

## Dashboard de análisis de sesión

Una pantalla dedicada en la app Windows con:

```
┌─────────────────────────────────────────────────────────────┐
│  Análisis de Sesión: Hakone Pass  — 12 vueltas              │
├──────────────┬──────────────┬──────────────┬────────────────┤
│ Vel. máxima  │ Vel. media   │ Mejor vuelta │ Km recorridos  │
│ 243 km/h     │ 124 km/h     │ 1:38.247     │ 47.3 km        │
├──────────────┴──────────────┴──────────────┴────────────────┤
│  Mapa de comportamiento (handling map)                       │
│  [trazada coloreada por oversteer/understeer/neutro]        │
├─────────────────────────────────────────────────────────────┤
│  Zonas de frenada detectadas: 14                            │
│  Frenazo más fuerte: 3.2g a 218 km/h (km 12.4)             │
│  Neumático que más patinó: RL (slip medio: 0.18)           │
├─────────────────────────────────────────────────────────────┤
│  Setup recomendado:                                         │
│  ✓ Brake bias: 52% — balance correcto                      │
│  ⚠ Overesteer detectado en 8 curvas — reducir potencia     │
│    trasera o aumentar presión neumáticos traseros           │
└─────────────────────────────────────────────────────────────┘
```

---

## Valor para el usuario

- **Jugadores competitivos**: datos concretos para mejorar tiempos en circuitos.
- **Creadores de contenido**: contenido visual atractivo para YouTube ("analicé mi conducción con datos reales").
- **Jugadores casuales**: entender por qué su coche derrapa y cómo solucionarlo.
