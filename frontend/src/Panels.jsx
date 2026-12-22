import React, { useState, useEffect, useRef } from "react";
import { Link } from "react-router-dom";
import {
  Trophy,
  MessageCircle,
  Mic,
  Send,
  Sparkles,
  BarChart3,
} from "lucide-react";
import {
  BarChart,
  Bar,
  CartesianGrid,
  ResponsiveContainer,
  XAxis,
  YAxis,
  Tooltip,
  LineChart,
  Line,
} from "recharts";
import { api, failure, match } from "./api";
import { useLive } from "./live";
export function Prediction({ user, score }) {
  const [choice, setChoice] = useState(""),
    [message, setMessage] = useState(""),
    [busy, setBusy] = useState(false),
    [mine, setMine] = useState([]);
  const refresh = () =>
    user &&
    match("/predictions/me")
      .then(setMine)
      .catch(() => {});
  useEffect(() => {
    setChoice("");
    setMessage("");
    refresh();
  }, [score.predictionOver, score.innings, score.matchCycle, user]);
  useEffect(() => {
    refresh();
  }, [score.previousOverRuns]);
  const submitted = mine.find(
    (x) => x.innings === score.innings && x.over === score.predictionOver,
  );
  async function submit() {
    setBusy(true);
    try {
      await api.post("/matches/demo/predictions", {
        innings: score.innings,
        over: score.predictionOver,
        bucket: choice,
      });
      setMessage("Prediction submitted!");
      refresh();
    } catch (e) {
      setMessage(failure(e));
    } finally {
      setBusy(false);
    }
  }
  return (
    <section className="card side">
      <div className="section-title">
        <h2>
          <Trophy size={18} /> Predict the over
        </h2>
        <span className="tag">OVER {score.predictionOver || "—"}</span>
      </div>
      <p className="muted">How many runs in the upcoming over?</p>
      <div className="buckets">
        {["0-5", "6-10", "11+"].map((x) => (
          <button
            key={x}
            className={
              choice === x || submitted?.bucket === x ? "selected" : ""
            }
            aria-label={x + " RUNS"}
            aria-pressed={choice === x || submitted?.bucket === x}
            disabled={!score.predictionAvailable || !!submitted}
            onClick={() => setChoice(x)}
          >
            {x}
            <small>RUNS</small>
          </button>
        ))}
      </div>
      {user ? (
        <button
          className="primary full"
          disabled={
            !choice || !!submitted || busy || !score.predictionAvailable
          }
          onClick={submit}
        >
          {submitted
            ? "Prediction submitted"
            : busy
              ? "Submitting…"
              : "Submit prediction"}
        </button>
      ) : (
        <Link className="primary full" to="/login">
          Sign in to predict
        </Link>
      )}
      <p className="hint">Correct +10 pts · Adjacent +3 pts</p>
      {message && <p role="status">{message}</p>}
      <p className="muted">Previous over: {score.previousOverRuns || 0} runs</p>
      {mine.slice(-3).map((x) => (
        <small className="result" key={x.innings + "-" + x.over}>
          Over {x.over}: {x.bucket} ·{" "}
          {x.voided
            ? "Voided"
            : x.points == null
              ? "Awaiting outcome"
              : x.points + " points"}
        </small>
      ))}
    </section>
  );
}
export function Leaderboard({ user, compact }) {
  const { rankings } = useLive();
  return (
    <section className="card side">
      <div className="section-title">
        <h2>
          <Trophy size={18} /> Leaderboard
        </h2>
        {compact && (
          <Link className="green" to="/leaderboard">
            View all
          </Link>
        )}
      </div>
      {!rankings.length ? (
        <p className="empty">
          Be the first to predict and join the leaderboard.
        </p>
      ) : (
        <div>
          {rankings.slice(0, compact ? 5 : undefined).map((r) => (
            <div
              className={"rank " + (r.userId === user?.id ? "own" : "")}
              key={r.userId}
            >
              <span>{r.rank}</span>
              <span className="avatar">{r.name.slice(0, 2).toUpperCase()}</span>
              <div>
                <strong>{r.name}</strong>
                <small>
                  {r.correctPredictionCount}/{r.predictionCount} correct ·{" "}
                  {r.accuracy}%
                </small>
              </div>
              <strong className="green">{r.points} pts</strong>
            </div>
          ))}
        </div>
      )}
    </section>
  );
}
export function Chat({ user }) {
  const { chat, status } = useLive(),
    [text, setText] = useState(""),
    [error, setError] = useState(""),
    [busy, setBusy] = useState(false);
  const list = useRef();
  useEffect(() => {
    const el = list.current;
    if (el && el.scrollHeight - el.scrollTop - el.clientHeight < 140)
      el.scrollTop = el.scrollHeight;
  }, [chat]);
  async function send(e) {
    e.preventDefault();
    setBusy(true);
    setError("");
    try {
      await api.post("/matches/demo/chat", { text });
      setText("");
    } catch (e) {
      setError(failure(e));
    } finally {
      setBusy(false);
    }
  }
  return (
    <section className="card side">
      <div className="section-title">
        <h2>
          <MessageCircle size={18} /> Fan chat
        </h2>
        <span className="muted">{status}</span>
      </div>
      <div className="chat-list" ref={list}>
        {!chat.length ? (
          <p className="empty">No messages yet. Start the conversation!</p>
        ) : (
          chat.slice(-30).map((m) => (
            <div className="chat-row" key={m.id}>
              <span className="avatar">{m.name.slice(0, 2).toUpperCase()}</span>
              <div>
                <strong>{m.name}</strong>
                <small>
                  {new Date(m.timestamp).toLocaleTimeString([], {
                    hour: "2-digit",
                    minute: "2-digit",
                  })}
                </small>
                <p>{m.text}</p>
              </div>
            </div>
          ))
        )}
      </div>
      {user ? (
        <form onSubmit={send} className="input-row">
          <input
            aria-label="Chat message"
            placeholder="Share your thoughts…"
            value={text}
            maxLength={300}
            onChange={(e) => setText(e.target.value)}
          />
          <button
            className="primary"
            disabled={!text.trim() || busy}
            aria-label="Send message"
          >
            <Send size={17} />
          </button>
        </form>
      ) : (
        <Link to="/login" className="outline full">
          Sign in to chat
        </Link>
      )}
      {error && (
        <p role="alert" className="error">
          {error}
        </p>
      )}
    </section>
  );
}
export function Ask() {
  const [question, setQuestion] = useState(""),
    [messages, setMessages] = useState([]),
    [busy, setBusy] = useState(false),
    [listening, setListening] = useState(false),
    [voicePreparing, setVoicePreparing] = useState(false),
    [voiceError, setVoiceError] = useState("");
  async function ask(q) {
    if (!q.trim() || busy) return;
    setQuestion("");
    setBusy(true);
    setMessages((m) => [
      ...m,
      { question: q, answer: "Thinking…", pending: true },
    ]);
    try {
      const r = await api.post(
        "/matches/demo/ask",
        {
          question: q,
          history: messages.slice(-4).map((m) => m.question),
        },
        { timeout: 30000 },
      );
      setMessages((m) =>
        m.map((x, i) =>
          i === m.length - 1
            ? {
                ...x,
                answer: r.answer,
                source: r.source,
                model: r.model,
                matchCycle: r.matchCycle,
                pending: false,
              }
            : x,
        ),
      );
    } catch (e) {
      setMessages((m) =>
        m.map((x, i) =>
          i === m.length - 1 ? { ...x, answer: failure(e), pending: false } : x,
        ),
      );
    } finally {
      setBusy(false);
    }
  }
  const recognition = useRef(null);
  const voiceMounted = useRef(true);
  useEffect(() => {
    voiceMounted.current = true;
    return () => {
      voiceMounted.current = false;
      recognition.current?.abort();
    };
  }, []);
  async function voice() {
    if (listening) {
      recognition.current?.stop();
      return;
    }
    const Speech = window.SpeechRecognition || window.webkitSpeechRecognition;
    setVoiceError("");
    if (!Speech) {
      setVoiceError(
        "Voice input is unavailable in this browser. Type your question instead.",
      );
      return;
    }
    let local = false;
    if (
      typeof Speech.available === "function" &&
      typeof Speech.install === "function"
    ) {
      setVoicePreparing(true);
      try {
        const options = { langs: ["en-IN"], processLocally: true };
        const availability = await Speech.available(options);
        local =
          availability === "available" ||
          ((availability === "downloadable" ||
            availability === "downloading") &&
            (await Speech.install(options)));
      } catch {
        /* The browser's network speech engine remains available. */
      }
      if (!voiceMounted.current) return;
      setVoicePreparing(false);
    }
    const r = new Speech();
    let receivedTranscript = false;
    let reportedError = false;
    recognition.current = r;
    r.lang = "en-IN";
    if (local) r.processLocally = true;
    r.onstart = () => setListening(true);
    r.onend = () => {
      recognition.current = null;
      setListening(false);
      if (!receivedTranscript && !reportedError && voiceMounted.current)
        setVoiceError(
          "No speech was recognized. Try again or type your question.",
        );
    };
    r.onerror = (event) => {
      reportedError = true;
      if (event.error !== "aborted")
        setVoiceError(
          event.error === "not-allowed"
            ? "Microphone permission was denied. Allow microphone access to use voice input."
            : "Speech could not be recognized. Try again or type your question.",
        );
      setListening(false);
    };
    r.onresult = (e) => {
      const transcript = e.results[0][0].transcript.trim();
      if (transcript) {
        receivedTranscript = true;
        setQuestion(transcript);
      }
    };
    try {
      r.start();
    } catch {
      setListening(false);
      setVoiceError(
        "Voice input could not start. Try again or type your question.",
      );
    }
  }
  return (
    <section className="card feed">
      <div className="section-title">
        <h2>
          <Sparkles size={20} /> Ask the Match
        </h2>
        <button
          className="outline"
          disabled={busy}
          onClick={() => setMessages([])}
        >
          Clear
        </button>
      </div>
      <p className="muted">
        Ask for match analysis, player comparisons or follow-up explanations
        using verified live data.
      </p>
      <div className="chips">
        {[
          "Who is the top scorer?",
          "Who has the advantage and why?",
          "Who won the toss?",
          "Who are the captains and coaches?",
          "Compare India and Australia",
          "What has changed in the last two overs?",
          "What is the required run rate?",
        ].map((q) => (
          <button key={q} disabled={busy} onClick={() => ask(q)}>
            {q}
          </button>
        ))}
      </div>
      <div>
        {messages.map((m, i) => (
          <div key={i}>
            <div className="question">{m.question}</div>
            <div className="answer" aria-live="polite">
              <Sparkles size={17} />
              <div className="answer-content">
                <p>{m.answer}</p>
                {!m.pending && m.source && (
                  <small className="answer-source">
                    {m.source === "ai+match-data"
                      ? (m.model || "AI") + " · Verified match data"
                      : "Verified match data"}
                    {m.matchCycle ? " · Match #" + m.matchCycle : ""}
                  </small>
                )}
              </div>
            </div>
          </div>
        ))}
      </div>
      <form
        className="input-row"
        onSubmit={(e) => {
          e.preventDefault();
          ask(question);
        }}
      >
        <input
          aria-label="Question"
          placeholder="Ask about the match…"
          value={question}
          maxLength={500}
          onChange={(e) => setQuestion(e.target.value)}
        />
        <button
          type="button"
          className="icon"
          aria-label={listening ? "Stop listening" : "Voice input"}
          disabled={voicePreparing}
          onClick={voice}
        >
          <Mic color={listening ? "#10b981" : undefined} />
        </button>
        <button
          className="primary"
          aria-label="Send question"
          disabled={busy || !question.trim()}
        >
          <Send size={18} />
        </button>
      </form>
      {listening && (
        <p role="status" className="muted">
          Listening…
        </p>
      )}
      {voicePreparing && (
        <p role="status" className="muted">
          Preparing on-device speech recognition…
        </p>
      )}
      {voiceError && (
        <p role="alert" className="error">
          {voiceError}
        </p>
      )}
    </section>
  );
}
export function Scorecard() {
  const { scorecard } = useLive(),
    [innings, setInnings] = useState(1);
  if (!scorecard) return <div className="card empty">Scorecard loading…</div>;
  const batting = scorecard.batting.filter((b) => b.innings === innings),
    bowling = scorecard.bowling.filter((b) => b.innings === innings);
  return (
    <div className="card feed">
      <div className="section-title">
        <h2>Full scorecard</h2>
        <select
          aria-label="Innings"
          value={innings}
          onChange={(e) => setInnings(+e.target.value)}
        >
          <option value="1">India innings</option>
          <option value="2">Australia innings</option>
        </select>
      </div>
      <div className="table-wrap">
        <table>
          <thead>
            <tr>
              {["Batter", "Status", "R", "B", "4s", "6s", "SR"].map((x) => (
                <th key={x}>{x}</th>
              ))}
            </tr>
          </thead>
          <tbody>
            {batting.map((b) => (
              <tr key={b.name}>
                <td>{b.name}</td>
                <td>{b.dismissed ? "b " + (b.dismissal || "") : "Not out"}</td>
                <td>{b.runs}</td>
                <td>{b.balls}</td>
                <td>{b.fours}</td>
                <td>{b.sixes}</td>
                <td>{b.balls ? ((100 * b.runs) / b.balls).toFixed(1) : "0"}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
      <div className="metrics">
        <div>
          <small>Extras</small>
          <strong>
            {scorecard.extras?.find((x) => x.innings === innings)?.extras ?? 0}
          </strong>
        </div>
        <div>
          <small>Total</small>
          <strong>
            {scorecard.innings.find((x) => x.number === innings)?.runs ?? 0}/
            {scorecard.innings.find((x) => x.number === innings)?.wickets ?? 0}
          </strong>
        </div>
      </div>
      <h3>Fall of wickets</h3>
      <p className="muted">
        {scorecard.fallOfWickets
          ?.filter((x) => x.innings === innings)
          .map((x) => x.runs + "-" + x.wickets + " (" + x.name + ")")
          .join(", ") || "No wickets yet"}
      </p>
      <h3>Bowling</h3>
      <div className="table-wrap">
        <table>
          <thead>
            <tr>
              {["Bowler", "O", "M", "R", "W", "Econ"].map((x) => (
                <th key={x}>{x}</th>
              ))}
            </tr>
          </thead>
          <tbody>
            {bowling.map((b) => (
              <tr key={b.name}>
                <td>{b.name}</td>
                <td>
                  {Math.floor(b.legal / 6)}.{b.legal % 6}
                </td>
                <td>{b.maidens ?? 0}</td>
                <td>{b.runs}</td>
                <td>{b.wickets}</td>
                <td>{b.legal ? ((6 * b.runs) / b.legal).toFixed(2) : "0"}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
      {!batting.length && (
        <p className="empty">No deliveries for this innings yet.</p>
      )}
    </div>
  );
}
export function Statistics() {
  const { scorecard, summaries } = useLive(),
    data = scorecard?.overs || [];
  const progression = Array.from({ length: 20 }, (_, i) => {
    let over = i + 1;
    let result = { over };
    for (const innings of [1, 2]) {
      const completed = data.filter(
        (x) => x.innings === innings && x.over <= over,
      );
      if (!completed.some((x) => x.over === over)) continue;
      const runs = completed.reduce((sum, x) => sum + Number(x.runs), 0),
        legal = completed.reduce((sum, x) => sum + Number(x.legal || 0), 0);
      const team = innings === 1 ? "India" : "Australia";
      result[team] = runs;
      result[team + " rate"] = legal
        ? Number(((runs * 6) / legal).toFixed(2))
        : 0;
    }
    return result;
  });
  const boundaries = [1, 2].map((innings) => ({
    team: innings === 1 ? "India" : "Australia",
    fours:
      scorecard?.batting
        .filter((x) => x.innings === innings)
        .reduce((sum, x) => sum + Number(x.fours), 0) || 0,
    sixes:
      scorecard?.batting
        .filter((x) => x.innings === innings)
        .reduce((sum, x) => sum + Number(x.sixes), 0) || 0,
  }));
  return (
    <div className="card feed">
      <h2>
        <BarChart3 size={19} /> Runs per over
      </h2>
      <div className="chart">
        <ResponsiveContainer width="100%" height={250}>
          <BarChart data={data}>
            <CartesianGrid strokeDasharray="3 3" vertical={false} />
            <XAxis dataKey="over" />
            <YAxis />
            <Tooltip />
            <Bar dataKey="runs" fill="#10b981" radius={[4, 4, 0, 0]} />
          </BarChart>
        </ResponsiveContainer>
      </div>
      <h2>Cumulative runs</h2>
      <div className="chart">
        <ResponsiveContainer width="100%" height={210}>
          <LineChart data={progression}>
            <XAxis dataKey="over" />
            <YAxis />
            <Tooltip />
            <Line dataKey="India" stroke="#22d3ee" connectNulls={false} />
            <Line dataKey="Australia" stroke="#f59e0b" connectNulls={false} />
          </LineChart>
        </ResponsiveContainer>
      </div>
      <h2>Run-rate progression</h2>
      <div className="chart">
        <ResponsiveContainer width="100%" height={180}>
          <LineChart data={progression}>
            <XAxis dataKey="over" />
            <YAxis />
            <Tooltip />
            <Line dataKey="India rate" stroke="#22d3ee" />
            <Line dataKey="Australia rate" stroke="#f59e0b" />
          </LineChart>
        </ResponsiveContainer>
      </div>
      <h2>Boundaries</h2>
      <div className="chart">
        <ResponsiveContainer width="100%" height={180}>
          <BarChart data={boundaries}>
            <XAxis dataKey="team" />
            <YAxis />
            <Tooltip />
            <Bar dataKey="fours" fill="#10b981" />
            <Bar dataKey="sixes" fill="#8b5cf6" />
          </BarChart>
        </ResponsiveContainer>
      </div>
      <h2>Wickets by over</h2>
      <div className="chart">
        <ResponsiveContainer width="100%" height={180}>
          <LineChart data={data}>
            <XAxis dataKey="over" />
            <YAxis />
            <Tooltip />
            <Line dataKey="wickets" stroke="#f59e0b" />
          </LineChart>
        </ResponsiveContainer>
      </div>
      {summaries.map((s) => (
        <div key={s.innings}>
          <h3>Innings {s.innings} summary</h3>
          <p>{s.summary}</p>
          <p className="muted">
            {s.source === "ai"
              ? "AI-verified summary"
              : s.source === "ai-template"
                ? "AI-assisted summary"
                : "Verified match-data summary"}
          </p>
          <ul>
            {s.highlights.map((x) => (
              <li key={x}>{x}</li>
            ))}
          </ul>
        </div>
      ))}
    </div>
  );
}
