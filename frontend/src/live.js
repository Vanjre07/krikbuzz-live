import { create } from "zustand";
import { get, set } from "idb-keyval";
import { match } from "./api";
import { notifyWicket } from "./push";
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
function displayBall(ball) {
  const state = useLive.getState();
  const sameInnings =
    state.score?.matchCycle === ball.matchCycle &&
    state.score?.innings === ball.innings &&
    state.score?.seq === ball.seq - 1;
  const outcome = ball.isWicket
    ? "W"
    : ball.extras
      ? ball.extraType === "WIDE"
        ? "Wd"
        : "Nb"
      : String(ball.batterRuns);
  const existing = state.balls.find((b) => b.seq === ball.seq);
  useLive.setState({
    score:
      state.score?.seq >= ball.seq
        ? state.score
        : {
            ...state.score,
            seq: ball.seq,
            lastSeq: ball.seq,
            matchCycle: ball.matchCycle,
            score: ball.totalRuns + "/" + ball.totalWickets,
            totalRuns: ball.totalRuns,
            totalWickets: ball.totalWickets,
            innings: ball.innings,
            battingTeam: ball.innings === 1 ? "India" : "Australia",
            overs: ball.overs,
            runRate: ball.runRate,
            batsman: ball.batsman,
            nonStriker: ball.nonStriker,
            bowler: ball.bowler,
            recent: [
              ...(sameInnings ? state.score.recent || [] : []),
              outcome,
            ].slice(-6),
          },
    balls:
      ["ai", "ai-template"].includes(existing?.commentarySource) &&
      !["ai", "ai-template"].includes(ball.commentarySource)
        ? state.balls
        : mergeBalls(state.balls, [ball]),
    lastUpdated: new Date().toISOString(),
  });
}
function save(ball) {
  displayBall(ball);
  cursor = ball.seq;
  localStorage.setItem("krikbuzz-seq-demo", String(cursor));
}
async function refresh() {
  const score = await match();
  if (score.seq >= (useLive.getState().score?.seq ?? 0)) {
    useLive.setState({ score });
  }
  await details();
}

// A successful manual POST contains the committed delivery. Render it immediately,
// then reconcile gaps through the same ordered cursor used by the WebSocket.
export function syncManualDelivery(ball) {
  displayBall(ball);
  const synced = chain.then(async () => {
    await apply(ball);
    await refresh();
  });
  chain = synced.catch(() => socket?.close());
  return synced;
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
                    commentaryTemplateSeq: data.templateSeq,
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
        else if (data.type === "wicket") notifyWicket(data).catch(() => {});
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
    useLive.setState({
      balls: mergeBalls(useLive.getState().balls, recent.balls),
    });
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
