import assert from "node:assert/strict";
import { createRequire } from "node:module";
const require = createRequire(
  new URL("../../frontend/package.json", import.meta.url),
);
const WebSocket = require("ws");
const origins = (
  process.env.SCALE_URLS || "http://localhost:8080,http://localhost:8081"
).split(",");
let token = "";
async function req(index, path, method = "GET", body, expected = 200) {
  const result = await fetch(origins[index] + "/api" + path, {
    method,
    headers: {
      "Content-Type": "application/json",
      ...(token ? { Authorization: "Bearer " + token } : {}),
    },
    body: body ? JSON.stringify(body) : undefined,
  });
  const data = await result.json();
  assert.equal(result.status, expected, JSON.stringify(data));
  return data;
}
const initial = await req(0, "/matches/demo");
const sockets = await Promise.all(
  origins.map(
    (origin) =>
      new Promise((resolve, reject) => {
        const socket = new WebSocket(
          origin.replace(/^http/, "ws") +
            "/ws?matchId=demo&since=" +
            initial.seq,
        );
        socket.once("open", () => resolve(socket));
        socket.once("error", reject);
      }),
  ),
);
try {
  const signup = await req(0, "/auth/signup", "POST", {
    name: "Scale Fan",
    email: "scale-" + Date.now() + "@example.com",
    password: "Example@123",
  });
  token = signup.token;
  assert.equal((await req(1, "/auth/me")).id, signup.user.id);
  const chatEvents = sockets.map(
    (socket) =>
      new Promise((resolve, reject) => {
        const timeout = setTimeout(
          () => reject(Error("Cross-instance chat event not received")),
          8000,
        );
        socket.on("message", (raw) => {
          const event = JSON.parse(raw.toString());
          if (event.type === "chat" && event.userId === signup.user.id) {
            clearTimeout(timeout);
            resolve(event);
          }
        });
      }),
  );
  const chat = await req(1, "/matches/demo/chat", "POST", {
    text: "Great match!",
  });
  const events = await Promise.all(chatEvents);
  assert.ok(
    events.every((event) => event.id === chat.id && event.text === chat.text),
  );
  for (let i = 0; i < 4; i++)
    await req(i % 2, "/matches/demo/chat", "POST", { text: "Great match!" });
  await req(1, "/matches/demo/chat", "POST", { text: "Great match!" }, 429);
  const score = await req(1, "/matches/demo");
  if (score.predictionAvailable) {
    const prediction = {
      innings: score.innings,
      over: score.predictionOver,
      bucket: "6-10",
    };
    await req(0, "/matches/demo/predictions", "POST", prediction);
    await req(1, "/matches/demo/predictions", "POST", prediction, 409);
  }
  console.log(
    "Cross-instance JWT, chat broadcast, distributed limits and prediction uniqueness checks passed.",
  );
} finally {
  sockets.forEach((socket) => socket.close());
}
