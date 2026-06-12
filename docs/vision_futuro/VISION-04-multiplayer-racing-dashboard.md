# VISIÓN 04 — Dashboard multijugador en tiempo real

| Campo | Valor |
|---|---|
| Tipo | Servicio web en la nube |
| Tecnología | Node.js + WebSocket + React + Supabase |
| Esfuerzo estimado | 2-3 meses |
| Potencial | Torneos privados, clubes de Forza, eventos esports |

---

## Descripción

Servicio online donde múltiples jugadores de Forza Horizon 6 en la misma sesión multijugador pueden compartir su telemetría en tiempo real. Un espectador (organizador de torneo, streamer) ve todos los coches en el mismo mapa, sus velocidades, posiciones y ranking en vivo.

---

## Arquitectura del sistema

```
[Jugador 1 - PC]         [Jugador 2 - PC]         [Jugador 3 - PC]
FH6 → UDP:20440         FH6 → UDP:20440          FH6 → UDP:20440
     ↓                       ↓                        ↓
[ForzaDrive.exe]        [ForzaDrive.exe]          [ForzaDrive.exe]
     ↓ WebSocket             ↓ WebSocket               ↓ WebSocket
     └──────────────────────→ [ForzaDrive Cloud] ←──────┘
                                    ↓
                         [Dashboard Espectador]
                         - Mapa con los 3 coches
                         - Ranking en tiempo real
                         - Telemetría de cada uno
                         - Comentarista overlay
```

---

## Implementación del servidor

### Backend Node.js

```javascript
// server.js — WebSocket server para relay de telemetría multijugador
const WebSocket = require('ws');
const wss = new WebSocket.Server({ port: 8766 });

const sessions = new Map();  // sessionCode → Set<{ws, playerName, lastTelemetry}>
const spectators = new Map(); // sessionCode → Set<ws>

wss.on('connection', (ws) => {
    ws.on('message', (raw) => {
        const msg = JSON.parse(raw);

        switch (msg.type) {
            case 'join_as_driver':
                // Jugador se une a una sesión como conductor
                if (!sessions.has(msg.sessionCode)) {
                    sessions.set(msg.sessionCode, new Set());
                }
                const driver = { ws, playerName: msg.playerName, lastTelemetry: null };
                sessions.get(msg.sessionCode).add(driver);
                ws._driver = driver;
                ws._sessionCode = msg.sessionCode;
                ws._isDriver = true;
                break;

            case 'telemetry':
                // Actualizar telemetría del conductor y retransmitir a espectadores
                if (ws._driver) {
                    ws._driver.lastTelemetry = msg.data;
                    const sessionSpectators = spectators.get(ws._sessionCode) || new Set();
                    const payload = JSON.stringify({
                        type: 'player_update',
                        playerName: ws._driver.playerName,
                        data: msg.data,
                        timestamp: Date.now(),
                    });
                    sessionSpectators.forEach(specWs => {
                        if (specWs.readyState === WebSocket.OPEN) {
                            specWs.send(payload);
                        }
                    });
                }
                break;

            case 'join_as_spectator':
                // Espectador se conecta y recibe el estado actual de todos los conductores
                if (!spectators.has(msg.sessionCode)) {
                    spectators.set(msg.sessionCode, new Set());
                }
                spectators.get(msg.sessionCode).add(ws);
                ws._sessionCode = msg.sessionCode;
                ws._isSpectator = true;

                // Enviar estado actual de todos los conductores
                const currentDrivers = sessions.get(msg.sessionCode) || new Set();
                currentDrivers.forEach(driver => {
                    if (driver.lastTelemetry) {
                        ws.send(JSON.stringify({
                            type: 'player_update',
                            playerName: driver.playerName,
                            data: driver.lastTelemetry,
                        }));
                    }
                });
                break;
        }
    });

    ws.on('close', () => {
        // Limpiar al desconectarse
        const code = ws._sessionCode;
        if (ws._isDriver && ws._driver) {
            sessions.get(code)?.delete(ws._driver);
        }
        if (ws._isSpectator) {
            spectators.get(code)?.delete(ws);
        }
    });
});
```

### Dashboard de espectador (React)

```jsx
// SpectatorDashboard.jsx
function SpectatorDashboard({ sessionCode }) {
    const [players, setPlayers] = useState({});

    useEffect(() => {
        const ws = new WebSocket('wss://api.forzadrive.app/ws');
        ws.onopen = () => ws.send(JSON.stringify({
            type: 'join_as_spectator', sessionCode
        }));
        ws.onmessage = (e) => {
            const msg = JSON.parse(e.data);
            if (msg.type === 'player_update') {
                setPlayers(prev => ({
                    ...prev,
                    [msg.playerName]: {
                        ...msg.data,
                        name: msg.playerName,
                        lastUpdate: Date.now(),
                    }
                }));
            }
        };
        return () => ws.close();
    }, [sessionCode]);

    // Ordenar por velocidad (ranking instantáneo)
    const ranking = Object.values(players)
        .sort((a, b) => b.speed_kmh - a.speed_kmh);

    return (
        <div className="spectator-dashboard">
            {/* Mapa con todos los coches */}
            <MultiplayerMap players={players} />

            {/* Ranking en tiempo real */}
            <div className="ranking-panel">
                {ranking.map((p, i) => (
                    <PlayerRow key={p.name} rank={i + 1} player={p} />
                ))}
            </div>

            {/* Telemetría del jugador seleccionado */}
            <SelectedPlayerTelemetry player={selectedPlayer} />
        </div>
    );
}
```

---

## Casos de uso

### Para organizadores de torneos
- Ver todos los participantes en el mapa simultáneamente.
- Ranking automático por velocidad/tiempo de vuelta.
- Detectar automáticamente quién completó la ruta.
- Exportar resultados al finalizar la competición.

### Para streamers
- Overlay de streaming que muestra a todos los participantes.
- Cambiar entre las cámaras/trazadas de diferentes jugadores.
- Comentar en vivo con datos reales.

### Para amigos
- Compartir un código de sesión (ej: `JAPAN-2026`).
- Ver dónde está cada amigo en el mapa en tiempo real.
- Comparar velocidades y rutas.

---

## Privacidad y seguridad

- Las sesiones son privadas por código (no indexadas).
- Los datos de posición son datos del juego, no ubicación real del usuario.
- La telemetría se elimina del servidor cuando la sesión termina.
- Autenticación opcional via cuenta ForzaDrive o Google/Discord.

---

## Escalabilidad

Con 10 conductores por sesión y 60 FPS de telemetría:
- `10 drivers × 60 fps × 100 bytes/msg = 60 KB/s` por sesión
- Un servidor WebSocket de $20/mes puede manejar ~500 sesiones simultáneas
- Con Cloudflare Workers, escalado automático sin servidor propio

---

## Modelo de negocio

| Plan | Precio | Límite |
|---|---|---|
| Gratis | $0 | 4 jugadores, 2h por sesión |
| Club | $4.99/mes | 8 jugadores, sesiones ilimitadas |
| Pro Torneo | $19.99/mes | 20 jugadores, replays grabados, export |
| Organización | $99/mes | Torneos públicos, API, branding |
