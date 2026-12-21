import { createRequire } from "node:module";
import { setTimeout as wait } from "node:timers/promises";
const require = createRequire(
  new URL("../../frontend/package.json", import.meta.url),
);
const WebSocket = require("ws");
const base = process.env.BASE_URL || "http://localhost:3000";
const wsBases = (process.env.WS_URLS || base.replace(/^http/, "ws")).split(",");
const api = async (path) => {
  const r = await fetch(base + "/api" + path);
  if (!r.ok) throw Error("HTTP " + r.status);
  return r.json();
};
const initial = await api("/matches/demo");
const baseline = initial.seq;
const count = 50,
  duration = 60000;
const latency = [],
  clients = Array.from({ length: count }, (_, index) => ({
    endpoint: index % wsBases.length,
    last: baseline,
    received: new Set(),
    duplicate: 0,
    outOfOrder: 0,
    connections: 0,
    reconnected: false,
    offline: false,
  }));
function connect(client) {
  return new Promise((resolve, reject) => {
    const ws = new WebSocket(
      wsBases[client.endpoint] + "/ws?matchId=demo&since=" + client.last,
    );
    client.ws = ws;
    const timer = setTimeout(
      () => reject(Error("Connection timed out")),
      10000,
    );
    ws.once("open", () => {
      clearTimeout(timer);
      client.connections++;
      resolve();
    });
    ws.once("error", reject);
    ws.on("message", (raw) => {
      const ball = JSON.parse(raw.toString());
      if (ball.type !== "ball") return;
      if (client.received.has(ball.seq)) client.duplicate++;
      if (ball.seq !== client.last + 1) client.outOfOrder++;
      client.received.add(ball.seq);
      client.last = Math.max(client.last, ball.seq);
      if (!client.offline && !client.recovering)
        latency.push(Date.now() - Date.parse(ball.timestamp));
      if (client.recovering && ball.seq >= client.replayTo) {
        client.recovering = false;
        client.reconnected = true;
      }
    });
  });
}
await Promise.all(clients.map(connect));
const start = Date.now();
await wait(20000);
const selected = clients.slice(0, 5);
await Promise.all(
  selected.map(
    (c) =>
      new Promise((resolve) => {
        c.offline = true;
        c.ws.once("close", resolve);
        c.ws.close();
      }),
  ),
);
await wait(8000);
const replayTo = (await api("/matches/demo")).seq;
await Promise.all(
  selected.map((c) => {
    c.offline = false;
    c.recovering = true;
    c.replayTo = replayTo;
    c.endpoint = (c.endpoint + 1) % wsBases.length;
    return connect(c);
  }),
);
await wait(Math.max(0, duration - (Date.now() - start)));
const high = (await api("/matches/demo")).seq;
let deadline = Date.now() + 1200;
while (clients.some((c) => c.last < high) && Date.now() < deadline)
  await wait(50);
let missing = 0;
for (const c of clients) {
  for (let seq = baseline + 1; seq <= high; seq++)
    if (!c.received.has(seq)) missing++;
  c.ws.close();
}
latency.sort((a, b) => a - b);
const p = (n) =>
  latency[Math.max(0, Math.ceil(latency.length * n) - 1)] ?? null;
const report = {
  endpoints: wsBases,
  baseline,
  highWater: high,
  totalConnections: clients.reduce((s, c) => s + c.connections, 0),
  successfulClients: clients.filter((c) => c.connections > 0).length,
  messagesPerClient: clients.map((c) => c.received.size),
  missing,
  duplicates: clients.reduce((s, c) => s + c.duplicate, 0),
  outOfOrder: clients.reduce((s, c) => s + c.outOfOrder, 0),
  latencyMs: {
    average: latency.length
      ? latency.reduce((a, b) => a + b, 0) / latency.length
      : null,
    p95: p(0.95),
    p99: p(0.99),
    maximum: p(1),
  },
  reconnectionSuccessRate:
    selected.filter((c) => c.reconnected).length / selected.length,
};
console.log(JSON.stringify(report, null, 2));
if (
  missing ||
  report.duplicates ||
  report.outOfOrder ||
  report.reconnectionSuccessRate !== 1 ||
  !latency.length ||
  report.latencyMs.maximum >= 1000
)
  process.exitCode = 1;
