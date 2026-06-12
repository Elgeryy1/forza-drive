# VISIÓN 02 — Overlay para streaming OBS / Twitch

| Campo | Valor |
|---|---|
| Tipo | Web app embebible como Browser Source en OBS |
| Tecnología | HTML + CSS + JavaScript + WebSocket |
| Esfuerzo estimado | 1 semana para v1 funcional |
| Potencial | Streamers de Forza (>50k streamers activos en Twitch) |

---

## Descripción

Crear un overlay web profesional que los streamers de Forza Horizon 6 puedan añadir en OBS Studio como Browser Source. Recibe la telemetría de ForzaDrive (via WebSocket) y muestra datos en tiempo real sobre el stream.

---

## Overlay completo (HTML/CSS)

```html
<!DOCTYPE html>
<html>
<head>
  <meta charset="UTF-8">
  <style>
    * { margin: 0; padding: 0; box-sizing: border-box; }
    body { background: transparent; overflow: hidden; }

    /* ── Posicionamiento de elementos en la pantalla ─────────────────── */
    .overlay { position: fixed; width: 1920px; height: 1080px; }

    /* ── Panel inferior izquierdo: velocidad + marcha ────────────────── */
    .speed-panel {
      position: absolute;
      bottom: 80px; left: 40px;
      display: flex; align-items: flex-end; gap: 12px;
    }
    .speed-value {
      font-family: 'Rajdhani', monospace;
      font-size: 96px; font-weight: 700;
      color: white;
      text-shadow: 0 0 20px rgba(0,229,255,0.6);
      line-height: 1;
    }
    .speed-value.speeding { color: #FF3B30; text-shadow: 0 0 20px rgba(255,59,48,0.8); }
    .speed-unit { font-size: 20px; color: #A8B3C2; margin-bottom: 14px; letter-spacing: 2px; }

    .gear-badge {
      width: 64px; height: 64px; border-radius: 50%;
      background: #FFD23F; border: 4px solid rgba(0,0,0,0.5);
      display: flex; align-items: center; justify-content: center;
      font-family: monospace; font-size: 36px; font-weight: 900;
      color: #000; margin-bottom: 6px;
      box-shadow: 0 4px 20px rgba(0,0,0,0.6);
    }

    /* ── RPM bar (borde inferior) ────────────────────────────────────── */
    .rpm-bar-container {
      position: absolute;
      bottom: 50px; left: 0; right: 0;
      height: 8px; background: rgba(0,0,0,0.4);
    }
    .rpm-bar-fill {
      height: 100%; border-radius: 0 4px 4px 0;
      transition: width 0.05s, background 0.1s;
    }

    /* ── Inputs (freno/acelerador) ───────────────────────────────────── */
    .inputs-panel {
      position: absolute;
      bottom: 80px; left: 220px;
      display: flex; gap: 6px; align-items: flex-end;
    }
    .input-bar {
      width: 10px; height: 60px;
      background: rgba(255,255,255,0.1);
      border-radius: 2px; position: relative; overflow: hidden;
    }
    .input-fill {
      position: absolute; bottom: 0; width: 100%;
      border-radius: 2px; transition: height 0.05s;
    }
    .input-fill.throttle { background: #34A853; }
    .input-fill.brake    { background: #EA4335; }

    /* ── G-force indicator ───────────────────────────────────────────── */
    .g-force-circle {
      position: absolute; bottom: 80px; left: 280px;
      width: 60px; height: 60px; border-radius: 50%;
      background: rgba(0,0,0,0.6);
      border: 2px solid rgba(255,255,255,0.15);
    }

    /* ── Mini mapa (esquina inferior derecha) ────────────────────────── */
    .minimap {
      position: absolute; bottom: 80px; right: 40px;
      width: 220px; height: 220px; border-radius: 12px;
      background: rgba(10,15,20,0.85);
      border: 2px solid rgba(0,229,255,0.3);
      overflow: hidden;
    }
    .minimap canvas { width: 100%; height: 100%; }

    /* ── Vuelta y sectores (parte superior central) ──────────────────── */
    .lap-panel {
      position: absolute;
      top: 20px; left: 50%; transform: translateX(-50%);
      background: rgba(0,0,0,0.7); border-radius: 8px;
      padding: 8px 16px;
      border: 1px solid rgba(0,229,255,0.3);
      display: flex; gap: 20px; align-items: center;
    }
    .lap-time { font-family: monospace; font-size: 28px; color: white; font-weight: bold; }
    .lap-delta { font-size: 16px; font-weight: bold; }
    .lap-delta.positive { color: #FF3B30; }
    .lap-delta.negative { color: #34A853; }

    /* ── Speed trap alert ────────────────────────────────────────────── */
    .speed-trap-alert {
      position: absolute; top: 80px; right: 40px;
      background: #EA4335; border-radius: 8px;
      padding: 8px 16px;
      font-size: 18px; font-weight: bold; color: white;
      display: none;
    }
    .speed-trap-alert.visible { display: flex; gap: 8px; align-items: center; }
  </style>
  <link rel="preconnect" href="https://fonts.googleapis.com">
  <link href="https://fonts.googleapis.com/css2?family=Rajdhani:wght@700&display=swap" rel="stylesheet">
</head>
<body>
  <div class="overlay">

    <!-- Speed Panel -->
    <div class="speed-panel">
      <div class="gear-badge" id="gear">N</div>
      <div>
        <div class="speed-value" id="speed">0</div>
        <div class="speed-unit">KM/H</div>
      </div>
    </div>

    <!-- Inputs -->
    <div class="inputs-panel">
      <div class="input-bar">
        <div class="input-fill brake" id="brakeBar" style="height:0%"></div>
      </div>
      <div class="input-bar">
        <div class="input-fill throttle" id="throttleBar" style="height:0%"></div>
      </div>
    </div>

    <!-- RPM Bar -->
    <div class="rpm-bar-container">
      <div class="rpm-bar-fill" id="rpmBar" style="width:0%"></div>
    </div>

    <!-- Lap Panel -->
    <div class="lap-panel" id="lapPanel" style="display:none">
      <div>
        <div style="color:#A8B3C2;font-size:11px;letter-spacing:2px">VUELTA</div>
        <div class="lap-time" id="lapTime">0:00.000</div>
      </div>
      <div>
        <div style="color:#A8B3C2;font-size:11px;letter-spacing:2px">MEJOR</div>
        <div class="lap-time" id="bestLap" style="color:#34A853">--:--.---</div>
      </div>
      <div class="lap-delta" id="lapDelta"></div>
    </div>

    <!-- Speed Trap Alert -->
    <div class="speed-trap-alert" id="speedTrap">
      <span>📷</span>
      <span id="trapLimit">120</span>
    </div>

  </div>

  <script>
    // Conectar al servidor WebSocket de ForzaDrive Windows o Android
    const ws = new WebSocket('ws://localhost:8765');
    let lastUpdate = 0;

    ws.onmessage = (event) => {
      const now = performance.now();
      if (now - lastUpdate < 16) return; // cap a 60fps
      lastUpdate = now;

      const d = JSON.parse(event.data);
      const speed = Math.round(d.speed_kmh || 0);
      const gear = d.gear || 0;
      const throttle = Math.round((d.throttle || 0) / 255 * 100);
      const brake = Math.round((d.brake || 0) / 255 * 100);
      const rpm = d.rpm || 0;
      const rpmMax = d.rpm_max || 8000;
      const rpmPct = Math.min(100, rpm / rpmMax * 100);

      // Velocidad
      const speedEl = document.getElementById('speed');
      speedEl.textContent = speed;
      speedEl.className = 'speed-value' + (speed > 200 ? ' speeding' : '');

      // Marcha
      document.getElementById('gear').textContent =
        gear === -1 ? 'R' : (gear === 0 ? 'N' : gear);

      // Inputs
      document.getElementById('throttleBar').style.height = throttle + '%';
      document.getElementById('brakeBar').style.height = brake + '%';

      // RPM bar color y ancho
      const rpmBar = document.getElementById('rpmBar');
      rpmBar.style.width = rpmPct + '%';
      rpmBar.style.background = rpmPct > 88 ? '#FF3B30' : rpmPct > 70 ? '#FFD23F' : '#00E5FF';

      // Speed trap
      const trapEl = document.getElementById('speedTrap');
      if (d.near_speed_trap) {
        trapEl.classList.add('visible');
        document.getElementById('trapLimit').textContent = d.near_speed_trap.limitKmh;
      } else {
        trapEl.classList.remove('visible');
      }

      // Lap time
      if (d.lap_time_ms) {
        document.getElementById('lapPanel').style.display = 'flex';
        document.getElementById('lapTime').textContent = formatLapTime(d.lap_time_ms);
        if (d.best_lap_ms) {
          document.getElementById('bestLap').textContent = formatLapTime(d.best_lap_ms);
          const delta = d.lap_time_ms - d.best_lap_ms;
          const deltaEl = document.getElementById('lapDelta');
          deltaEl.className = 'lap-delta ' + (delta > 0 ? 'positive' : 'negative');
          deltaEl.textContent = (delta > 0 ? '+' : '') + (delta / 1000).toFixed(3) + 's';
        }
      }
    };

    function formatLapTime(ms) {
      const m = Math.floor(ms / 60000);
      const s = Math.floor((ms % 60000) / 1000);
      const milli = Math.floor((ms % 1000) / 10);
      return `${m}:${String(s).padStart(2,'0')}.${String(milli).padStart(2,'0')}`;
    }
  </script>
</body>
</html>
```

---

## Configuración en OBS

1. Añadir fuente → **Browser Source**.
2. URL local: `file:///C:/ForzaDrive/overlay.html`
3. Dimensiones: `1920 × 1080`.
4. **CSS personalizado** (fondo transparente ya está en el HTML).
5. Marcar "Refresh browser when scene becomes active".

---

## Capturas de pantalla del overlay (descripción visual)

```
╔═══════════════════════════════════════════════════════════════╗
║                                                               ║
║  Vuelta 3   1:42.847   Mejor 1:41.203   +1.644s              ║
║                                              📷 120 km/h    ║
║                                                               ║
║ [GAMEPLAY DE FORZA HORIZON 6]                                 ║
║                                                               ║
║                                         ┌─────────────────┐  ║
║                                         │  MINI MAPA      │  ║
║                                         │  (posición      │  ║
║  [R] [B]                                │   en vivo)      │  ║
║                                         └─────────────────┘  ║
║ 6     240     KM/H                                           ║
║  ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━   ║
╚═══════════════════════════════════════════════════════════════╝
    RPM bar (azul→amarillo→rojo según saturación)
```

---

## Distribución

- **GitHub**: repositorio open-source del overlay HTML.
- **StreamElements/Streamlabs**: publicar como widget reutilizable.
- **gumroad.com**: versión Pro con más widgets a USD 9.99.
