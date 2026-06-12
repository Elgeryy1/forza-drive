import { WebSocketServer, WebSocket } from "ws";

const port = Number(process.env.PORT || 8766);
const wss = new WebSocketServer({ port });
const sessions = new Map();
const spectators = new Map();

function bucket(map, code) {
  if (!map.has(code)) map.set(code, new Set());
  return map.get(code);
}

function send(ws, payload) {
  if (ws.readyState === WebSocket.OPEN) ws.send(JSON.stringify(payload));
}

wss.on("connection", ws => {
  ws.on("message", raw => {
    const msg = JSON.parse(raw);
    if (msg.type === "join_as_driver") {
      const driver = { ws, playerName: msg.playerName || "Driver", lastTelemetry: null };
      bucket(sessions, msg.sessionCode).add(driver);
      ws.driver = driver;
      ws.sessionCode = msg.sessionCode;
      ws.role = "driver";
      send(ws, { type: "joined", role: "driver", sessionCode: msg.sessionCode });
      return;
    }

    if (msg.type === "join_as_spectator") {
      ws.sessionCode = msg.sessionCode;
      ws.role = "spectator";
      bucket(spectators, msg.sessionCode).add(ws);
      for (const driver of sessions.get(msg.sessionCode) || []) {
        if (driver.lastTelemetry) {
          send(ws, {
            type: "player_update",
            playerName: driver.playerName,
            data: driver.lastTelemetry,
            timestamp: Date.now()
          });
        }
      }
      return;
    }

    if (msg.type === "telemetry" && ws.driver) {
      ws.driver.lastTelemetry = msg.data;
      const payload = {
        type: "player_update",
        playerName: ws.driver.playerName,
        data: msg.data,
        timestamp: Date.now()
      };
      for (const spectator of spectators.get(ws.sessionCode) || []) send(spectator, payload);
    }
  });

  ws.on("close", () => {
    if (ws.role === "driver" && ws.driver) sessions.get(ws.sessionCode)?.delete(ws.driver);
    if (ws.role === "spectator") spectators.get(ws.sessionCode)?.delete(ws);
  });
});

console.log(`ForzaDrive multiplayer relay listening on ws://localhost:${port}`);
