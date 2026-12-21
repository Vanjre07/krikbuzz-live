import { create } from "zustand";
import { get, set } from "idb-keyval";
import { match } from "./api";
export const mergeBalls = (old, incoming) =>
  [...new Map([...old, ...incoming].map((b) => [b.seq, b])).values()]
    .sort((a, b) => a.seq - b.seq)
    .slice(-200);
export const useLive = create(() => ({
  score: null,
  balls: [],
  scorecard: null,
  rankings: [],
  chat: [],
  summaries: [],
  status: "connecting",
  error: "",
  lastUpdated: null,
}));
let socket,
  timer,
  stopped = true,
  attempt = 0,
  cursor = 0,
  chain = Promise.resolve();
async function details() {
  const responses = await Promise.allSettled(
    ["/scorecard", "/summary", "/leaderboard", "/chat"].map(match),
  );
  const keys = ["scorecard", "summaries", "rankings", "chat"];
  useLive.setState(
    Object.fromEntries(
      responses.flatMap((r, i) =>
        r.status === "fulfilled" ? [[keys[i], r.value]] : [],
      ),
    ),
  );
  const { score, scorecard, balls, lastUpdated } = useLive.getState();
  await set("krikbuzz-snapshot", {
    score,
    scorecard,
    balls,
    lastUpdated,
  }).catch(() => {});
}
async function apply(ball) {
  if (ball.seq <= cursor) return;
  if (ball.seq !== cursor + 1) {
    const missed = await match("/balls?since=" + cursor);
    for (const b of missed.balls) if (b.seq === cursor + 1) save(b);
  }
  if (ball.seq === cursor + 1) save(ball);
}
function save(ball) {
  const state = useLive.getState();
  useLive.setState({
    score:
      state.score?.seq > ball.seq
        ? state.score
        : {
            ...state.score,
            seq: ball.seq,
            score: ball.totalRuns + "/" + ball.totalWickets,
            innings: ball.innings,
            overs: ball.overs,
            runRate: ball.runRate,
            batsman: ball.batsman,
            bowler: ball.bowler,
          },
    balls: mergeBalls(state.balls, [ball]),
    lastUpdated: new Date().toISOString(),
  });
  cursor = ball.seq;
  localStorage.setItem("krikbuzz-seq-demo", String(cursor));
}
async function refresh() {
  const score = await match();
  if (score.seq <= cursor) useLive.setState({ score });
  await details();
}
function connect() {
  if (stopped) return;
  socket = new WebSocket(
    (location.protocol === "https:" ? "wss:" : "ws:") +
      "//" +
      location.host +
      "/ws?matchId=demo&since=" +
      cursor,
  );
  socket.onopen = () => {
    attempt = 0;
    useLive.setState({ status: "live", error: "" });
  };
  socket.onmessage = (e) => {
    chain = chain
      .then(async () => {
        const data = JSON.parse(e.data),
          state = useLive.getState();
        if (data.type === "ball") {
          await apply(data);
          await refresh();
        } else if (data.type === "commentary")
          useLive.setState({
            balls: state.balls.map((b) =>
              b.seq === data.seq
                ? {
                    ...b,
                    commentary: data.commentary,
                    commentarySource: data.source,
                  }
                : b,
            ),
          });
        else if (data.type === "chat")
          useLive.setState({
            chat: [...state.chat.filter((m) => m.id !== data.id), data].slice(
              -100,
            ),
          });
        else if (data.type === "leaderboard")
          useLive.setState({ rankings: data.rankings });
        else if (
          data.type === "wicket" &&
          "Notification" in window &&
          Notification.permission === "granted"
        )
          new Notification("Wicket!", { body: data.commentary });
        else if (
          [
            "match_started",
            "match_completed",
            "innings_completed",
            "innings_summary",
            "over_completed",
          ].includes(data.type)
        )
          await refresh();
      })
      .catch(() => socket?.close());
  };
  socket.onerror = () => socket.close();
  socket.onclose = () => {
    if (!stopped) {
      useLive.setState({ status: "reconnecting" });
      timer = setTimeout(
        connect,
        Math.min(15000, 500 * 2 ** attempt++) + Math.random() * 400,
      );
    }
  };
}
export async function startLive() {
  if (!stopped) return;
  stopped = false;
  try {
    const cached = await get("krikbuzz-snapshot");
    if (cached) useLive.setState(cached);
    const score = await match();
    if (stopped) return;
    const saved = Number(localStorage.getItem("krikbuzz-seq-demo"));
    cursor = cached && saved > 0 && saved <= score.seq ? saved : score.seq;
    localStorage.setItem("krikbuzz-seq-demo", String(cursor));
    useLive.setState({ score, lastUpdated: new Date().toISOString() });
    const recent = await match("/recent");
    useLive.setState({ balls: mergeBalls(cached?.balls || [], recent.balls) });
    await details();
    connect();
  } catch {
    useLive.setState({
      status: "offline",
      error: "Unable to connect. Showing saved data if available.",
    });
    timer = setTimeout(() => {
      stopped = true;
      startLive();
    }, 3000);
  }
}
export function stopLive() {
  stopped = true;
  clearTimeout(timer);
  socket?.close();
}
