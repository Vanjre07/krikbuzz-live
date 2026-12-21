import assert from "node:assert/strict";
const base = process.env.BASE_URL || "http://localhost:3000";
let token;
async function req(path, method = "GET", body, auth = false, expected = 200) {
  const result = await fetch(base + "/api" + path, {
    method,
    headers: {
      "Content-Type": "application/json",
      ...(auth ? { Authorization: "Bearer " + token } : {}),
    },
    body: body ? JSON.stringify(body) : undefined,
  });
  const response = await result.json();
  assert.equal(result.status, expected, JSON.stringify(response));
  return response;
}
assert.deepEqual(await req("/health"), { status: "ok" });
const email = "test-" + Date.now() + "@example.com",
  password = "Example@123";
const signup = await req("/auth/signup", "POST", {
  email,
  password,
  name: "Contract Fan",
});
assert.equal(signup.user.role, "FAN");
assert.equal(typeof signup.user.id, "number");
assert.ok(signup.token);
token = (await req("/auth/login", "POST", { email, password })).token;
assert.equal((await req("/auth/me", "GET", undefined, true)).email, email);
await req("/matches/demo/simulate", "POST", undefined, false, 401);
await req("/matches/demo/simulate", "POST", undefined, true, 403);
const matches = await req("/matches");
assert.ok(matches.some((m) => m.id === "demo"));
const score = await req("/matches/demo");
const replay = await req(
  "/matches/demo/balls?since=" + Math.max(0, score.seq - 2),
);
assert.ok(
  replay.balls.every(
    (b, i) =>
      b.type === "ball" &&
      b.seq > score.seq - 2 &&
      (i === 0 || b.seq === replay.balls[i - 1].seq + 1),
  ),
);
if (score.predictionAvailable) {
  const p = {
    innings: score.innings,
    over: score.predictionOver,
    bucket: "6-10",
  };
  await req("/matches/demo/predictions", "POST", p, true);
  await req("/matches/demo/predictions", "POST", p, true, 409);
}
assert.ok(Array.isArray(await req("/matches/demo/leaderboard")));
await req(
  "/matches/demo/chat",
  "POST",
  { text: "What a brilliant six!" },
  true,
);
await req(
  "/matches/demo/chat",
  "POST",
  { text: "you are an idiot" },
  true,
  422,
);
for (let i = 0; i < 3; i++)
  await req("/matches/demo/chat", "POST", { text: "Great match!" }, true);
await req("/matches/demo/chat", "POST", { text: "Great match!" }, true, 429);
assert.equal(
  typeof (
    await req("/matches/demo/ask", "POST", {
      question: "Who is the top scorer?",
    })
  ).answer,
  "string",
);
assert.match(
  (
    await req("/matches/demo/ask", "POST", {
      question: "What is the weather tomorrow?",
    })
  ).answer,
  /only answer/i,
);
console.log("REST contract checks passed");
