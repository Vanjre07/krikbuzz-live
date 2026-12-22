import React, { useEffect, useState } from "react";
import { Link, NavLink, Route, Routes, useNavigate } from "react-router-dom";
import {
  Activity,
  Bell,
  ChevronRight,
  Moon,
  Radio,
  Trophy,
  Sparkles,
  ArrowUpRight,
  Sun,
  UserRound,
  Eye,
  EyeOff,
} from "lucide-react";
import { MotionConfig, motion } from "framer-motion";
import { togglePush } from "./push";
import { api, failure } from "./api";
import { useLive, startLive, stopLive, syncManualDelivery } from "./live";
import {
  Prediction,
  Leaderboard,
  Chat,
  Ask,
  Scorecard,
  Statistics,
} from "./Panels";
const readUser = () => {
  try {
    return JSON.parse(localStorage.getItem("krikbuzz-user"));
  } catch {
    return null;
  }
};
export default function App() {
  const [user, setUser] = useState(readUser),
    [light, setLight] = useState(localStorage.getItem("theme") === "light"),
    [notice, setNotice] = useState("");
  useEffect(() => {
    startLive();
    return stopLive;
  }, []);
  useEffect(() => {
    document.documentElement.dataset.theme = light ? "light" : "dark";
    localStorage.setItem("theme", light ? "light" : "dark");
  }, [light]);
  useEffect(() => {
    const expire = () => setUser(null);
    window.addEventListener("auth-expired", expire);
    return () => window.removeEventListener("auth-expired", expire);
  }, []);
  const logout = () => {
    localStorage.removeItem("krikbuzz-token");
    localStorage.removeItem("krikbuzz-user");
    setUser(null);
  };
  return (
    <MotionConfig reducedMotion="user">
      <header>
        <div className="header-inner">
          <Link className="brand" to="/">
            <img src="/icon.svg" alt="" />
            krikbuzz<span>live</span>
          </Link>
          <nav>
            <NavLink to="/matches">Matches</NavLink>
            <NavLink to="/leaderboard">Leaderboard</NavLink>
          </nav>
          <div className="actions">
            <button
              className="icon"
              aria-label="Switch theme"
              onClick={() => setLight(!light)}
            >
              {light ? <Moon size={19} /> : <Sun size={19} />}
            </button>
            <button
              className="icon"
              aria-label="Enable wicket notifications"
              onClick={() =>
                togglePush(user)
                  .then(setNotice)
                  .catch((e) => setNotice(e.message))
              }
            >
              <Bell size={19} />
            </button>
            {user ? (
              <button className="outline" onClick={logout}>
                Sign out
              </button>
            ) : (
              <Link className="primary" to="/login">
                <UserRound size={16} /> Sign in
              </Link>
            )}
          </div>
        </div>
      </header>
      {notice && (
        <div className="toast" role="status">
          {notice}
          <button className="outline" onClick={() => setNotice("")}>
            Dismiss
          </button>
        </div>
      )}
      <main>
        <Routes>
          <Route path="/" element={<Centre user={user} />} />
          <Route path="/matches" element={<Home />} />
          <Route path="/match/demo" element={<Centre user={user} />} />
          <Route
            path="/leaderboard"
            element={
              <section className="page">
                <h1>Fan leaderboard</h1>
                <Leaderboard user={user} />
              </section>
            }
          />
          <Route path="/login" element={<Auth setUser={setUser} />} />
          <Route path="/signup" element={<Auth signup setUser={setUser} />} />
        </Routes>
      </main>
      <nav aria-label="Mobile navigation" className="mobile-nav">
        <NavLink to="/">
          <Radio size={20} /> Live match
        </NavLink>
        <NavLink to="/leaderboard">
          <Trophy size={20} /> Leaderboard
        </NavLink>
        <NavLink to="/login">
          <UserRound size={20} /> Account
        </NavLink>
      </nav>
      <footer>
        KRIKBUZZ LIVE <span>Simulated T20 · Real-time match centre</span>
      </footer>
    </MotionConfig>
  );
}
function Home() {
  const { score, status } = useLive();
  return (
    <section className="page">
      <p className="eyebrow">MATCH CENTRE</p>
      <h1>Live cricket</h1>
      <p className="muted">
        Follow the T20 demo and play along with other fans.
      </p>
      <div className="card feed" style={{ marginTop: 24, maxWidth: 720 }}>
        <div className="section-title">
          <h2>
            <Radio size={20} /> India vs Australia
          </h2>
          <span className="connection online">
            <i />
            {status}
          </span>
        </div>
        {score ? (
          <>
            <p className="eyebrow">
              {score.battingTeam} batting · Innings {score.innings}
            </p>
            <h1>{score.score}</h1>
            <p className="muted">{score.overs} overs · T20</p>
          </>
        ) : (
          <p className="empty">Loading match…</p>
        )}
        <div className="input-row">
          <Link to="/match/demo" className="primary">
            Watch live <ArrowUpRight size={16} />
          </Link>
          <Link to="/leaderboard" className="outline">
            Leaderboard
          </Link>
        </div>
      </div>
    </section>
  );
}
function Centre({ user }) {
  const { score, balls, status, error, lastUpdated } = useLive(),
    [tab, setTab] = useState("Commentary");
  if (!score)
    return (
      <section className="page">
        <div className="card empty">
          <Radio /> {error || "Connecting to the live match…"}
        </div>
      </section>
    );
  return (
    <section className="page">
      <div className="breadcrumb">
        Matches <ChevronRight size={15} /> India vs Australia
      </div>
      <div className="title-row">
        <div>
          <p className="eyebrow">T20 INTERNATIONAL · DEMO SERIES</p>
          <h1>
            India <span className="muted">vs</span> Australia
          </h1>
          <p className="muted">20-over format · Match #{score.matchCycle}</p>
        </div>
        <span
          aria-live="polite"
          className={"connection " + (status === "live" ? "online" : "")}
        >
          <i />
          {status === "live" ? "Live now" : status}
        </span>
      </div>
      {error && (
        <p className="notice">
          {error} {lastUpdated && new Date(lastUpdated).toLocaleTimeString()}
        </p>
      )}
      <Scoreboard score={score} />
      <div className="layout">
        <div className="main-column">
          <div className="tabs" role="tablist">
            {["Commentary", "Scorecard", "Statistics", "Ask the match"].map(
              (t) => (
                <button
                  role="tab"
                  aria-selected={tab === t}
                  className={tab === t ? "active" : ""}
                  onClick={() => setTab(t)}
                  key={t}
                >
                  {t}
                </button>
              ),
            )}
          </div>
          {tab === "Commentary" ? (
            <Commentary balls={balls} />
          ) : tab === "Scorecard" ? (
            <Scorecard />
          ) : tab === "Statistics" ? (
            <Statistics />
          ) : (
            <Ask />
          )}
        </div>
        <aside>
          <Prediction user={user} score={score} />
          <Leaderboard user={user} compact />
          <Chat user={user} />
          <button
            className="card ask-shortcut"
            onClick={() => {
              setTab("Ask the match");
              document
                .querySelector(".tabs")
                ?.scrollIntoView({ block: "nearest" });
            }}
          >
            <Sparkles size={23} />
            <span>
              <strong>Ask the Match</strong>
              <small>Get answers from verified match data</small>
            </span>
            <ArrowUpRight size={18} />
          </button>
          {user?.role === "ADMIN" && <AdminSimulation />}
        </aside>
      </div>
    </section>
  );
}

function AdminSimulation() {
  const [busy, setBusy] = useState(false);
  const [delivery, setDelivery] = useState(null);
  const [error, setError] = useState("");
  const [syncError, setSyncError] = useState("");

  async function simulate() {
    if (busy) return;
    setBusy(true);
    setDelivery(null);
    setError("");
    setSyncError("");
    try {
      const ball = await api.post("/matches/demo/simulate");
      setDelivery(ball);
      try {
        await syncManualDelivery(ball);
      } catch {
        setSyncError(
          "Delivery saved. The live score could not be refreshed yet.",
        );
      }
    } catch (e) {
      setError(failure(e));
    } finally {
      setBusy(false);
    }
  }

  return (
    <section className="card side">
      <h2>Admin controls</h2>
      <button className="outline full" disabled={busy} onClick={simulate}>
        {busy ? "Simulating delivery…" : "Simulate next delivery"}
      </button>
      {delivery && (
        <p className="green" role="status">
          Delivery #{delivery.seq} recorded ·{" "}
          {delivery.isWicket
            ? "Wicket"
            : delivery.extraType === "WIDE"
              ? "Wide"
              : delivery.extraType === "NO_BALL"
                ? "No-ball"
                : delivery.runs === 0
                  ? "Dot ball"
                  : delivery.runs + (delivery.runs === 1 ? " run" : " runs")}
          {" · "}
          {delivery.totalRuns}/{delivery.totalWickets} ({delivery.overs} overs)
        </p>
      )}
      {syncError && (
        <p className="notice" role="status">
          {syncError}
        </p>
      )}
      {error && (
        <p className="error" role="alert">
          Simulation request failed: {error}
        </p>
      )}
    </section>
  );
}
function Scoreboard({ score }) {
  const { scorecard } = useLive();
  const onStrike = scorecard?.batting.find(
    (x) => x.innings === score.innings && x.name === score.batsman,
  );
  const currentBowler = scorecard?.bowling.find(
    (x) => x.innings === score.innings && x.name === score.bowler,
  );
  return (
    <article className="score card">
      <div className="score-top">
        <span className="live-pill">
          <i /> LIVE MATCH · INNINGS {score.innings}
        </span>
        <span className="muted">
          {score.status === "completed" ? score.result : "T20 · 20 overs"}
        </span>
      </div>
      <div className="score-main">
        <div className="team">
          <div className="team-icon india">IND</div>
          <div>
            <h2>India</h2>
            <small>
              {score.battingTeam === "India" ? "Batting" : "Fielding"}
            </small>
          </div>
        </div>
        <div className="score-number">
          <motion.strong
            key={score.score}
            initial={{ opacity: 0.7 }}
            animate={{ opacity: 1 }}
          >
            {score.score}
          </motion.strong>
          <span>{score.overs} / 20 overs</span>
          <small>{score.battingTeam} batting</small>
        </div>
        <div className="team right">
          <div>
            <h2>Australia</h2>
            <small>
              {score.battingTeam === "Australia" ? "Batting" : "Fielding"}
            </small>
          </div>
          <div className="team-icon australia">AUS</div>
        </div>
      </div>
      <div className="metrics">
        <Metric label="Current run rate" value={score.runRate?.toFixed(2)} />
        <Metric
          label="Partnership"
          value={(score.partnership ?? 0) + " runs"}
        />
        <Metric label="This over" value={(score.overRuns ?? 0) + " runs"} />
        {score.target > 0 && (
          <Metric
            label="Target / RRR"
            value={score.target + " / " + score.requiredRunRate}
          />
        )}
      </div>
      <div className="score-bottom">
        <div>
          <small>ON STRIKE</small>
          <strong>
            {score.batsman}{" "}
            <span className="green">
              * {onStrike && onStrike.runs + " (" + onStrike.balls + ")"}
            </span>
          </strong>
          <small>{score.nonStriker}</small>
        </div>
        <div>
          <small>BOWLING</small>
          <strong>{score.bowler}</strong>
          {currentBowler && (
            <small>
              {currentBowler.wickets}/{currentBowler.runs} ·{" "}
              {Math.floor(currentBowler.legal / 6)}.{currentBowler.legal % 6}{" "}
              overs
            </small>
          )}
        </div>
        <div>
          <small>LAST DELIVERIES</small>
          <div className="deliveries">
            {(score.recent || []).map((b, i) => (
              <Outcome key={i} value={b} />
            ))}
          </div>
        </div>
      </div>
    </article>
  );
}
function Metric({ label, value }) {
  return (
    <div>
      <small>{label}</small>
      <strong>{value}</strong>
    </div>
  );
}
function Outcome({ value }) {
  return (
    <span
      className={
        "outcome " +
        (value === "W"
          ? "wicket"
          : value === "6"
            ? "six"
            : value === "4"
              ? "four"
              : "")
      }
    >
      {value === "0" ? "•" : value}
    </span>
  );
}
function Commentary({ balls }) {
  const [limit, setLimit] = useState(30);
  return (
    <section className="card feed">
      <div className="section-title">
        <h2>
          <Activity size={18} /> Ball-by-ball commentary
        </h2>
        <span className="muted">Latest first</span>
      </div>
      {balls.length === 0 ? (
        <p className="empty">Waiting for the first delivery.</p>
      ) : (
        [...balls]
          .reverse()
          .slice(0, limit)
          .map((b) => (
            <motion.div
              initial={{ opacity: 0.6 }}
              animate={{ opacity: 1 }}
              className="delivery-row"
              data-seq={b.seq}
              key={b.seq}
            >
              <span className="muted">
                {b.over - 1}.{b.ball}
              </span>
              <Outcome
                value={
                  b.isWicket
                    ? "W"
                    : b.extras
                      ? b.extraType === "WIDE"
                        ? "Wd"
                        : "Nb"
                      : String(b.batterRuns)
                }
              />
              <div>
                <strong>
                  {b.bowler} to {b.batsman}
                </strong>
                <p>
                  {b.commentary}{" "}
                  {b.commentarySource === "ai" && (
                    <small className="green">· AI verified</small>
                  )}
                  {b.commentarySource === "ai-template" && (
                    <small className="green">· AI-assisted</small>
                  )}
                </p>
              </div>
              <span className="muted ball-score">
                {b.totalRuns}/{b.totalWickets}
              </span>
            </motion.div>
          ))
      )}
      {balls.length > limit && (
        <button className="outline" onClick={() => setLimit(limit + 30)}>
          Load older deliveries
        </button>
      )}
    </section>
  );
}
function Auth({ signup, setUser }) {
  const [name, setName] = useState(""),
    [email, setEmail] = useState(""),
    [password, setPassword] = useState(""),
    [confirm, setConfirm] = useState(""),
    [visible, setVisible] = useState(false),
    [error, setError] = useState(""),
    [busy, setBusy] = useState(false),
    navigate = useNavigate();
  async function submit(e) {
    e.preventDefault();
    setError("");
    if (signup && password !== confirm) {
      setError("Passwords must match.");
      return;
    }
    setBusy(true);
    try {
      let r = await api.post(
        "/auth/" + (signup ? "signup" : "login"),
        signup ? { name, email, password } : { email, password },
      );
      localStorage.setItem("krikbuzz-token", r.token);
      localStorage.setItem("krikbuzz-user", JSON.stringify(r.user));
      setUser(r.user);
      navigate("/");
    } catch (e) {
      setError(failure(e));
    } finally {
      setBusy(false);
    }
  }
  return (
    <section className="auth card">
      <img src="/icon.svg" alt="" width="54" />
      <h1>{signup ? "Join the club" : "Welcome back"}</h1>
      <p className="muted">
        {signup
          ? "Make predictions and join the live fan community."
          : "Sign in to your Krikbuzz Live account."}
      </p>
      <form onSubmit={submit}>
        {signup && (
          <label>
            Name
            <input
              required
              value={name}
              onChange={(e) => setName(e.target.value)}
              maxLength={50}
            />
          </label>
        )}
        <label>
          Email
          <input
            type="email"
            required
            value={email}
            onChange={(e) => setEmail(e.target.value)}
          />
        </label>
        <label>
          Password
          <div className="input-row">
            <input
              type={visible ? "text" : "password"}
              minLength={signup ? 8 : undefined}
              required
              value={password}
              onChange={(e) => setPassword(e.target.value)}
            />
            <button
              type="button"
              className="icon"
              aria-label="Toggle password"
              onClick={() => setVisible(!visible)}
            >
              {visible ? <EyeOff /> : <Eye />}
            </button>
          </div>
        </label>
        {signup && (
          <label>
            Confirm password
            <input
              type="password"
              required
              value={confirm}
              onChange={(e) => setConfirm(e.target.value)}
            />
          </label>
        )}
        {error && (
          <p className="error" role="alert">
            {error}
          </p>
        )}
        <button className="primary full" disabled={busy}>
          {busy ? "Please wait…" : signup ? "Create account" : "Sign in"}
        </button>
      </form>
      <p>
        {signup ? "Already registered?" : "New to Krikbuzz?"}{" "}
        <Link className="green" to={signup ? "/login" : "/signup"}>
          {signup ? "Sign in" : "Create an account"}
        </Link>
      </p>
    </section>
  );
}
