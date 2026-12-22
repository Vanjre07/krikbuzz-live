# WebSocket protocol

Connect using a raw WebSocket, for example:

```js
const socket = new WebSocket('ws://localhost:3000/ws?matchId=demo&since=100')
socket.onmessage = ({data}) => console.log(JSON.parse(data))
```

Use wss:// for HTTPS deployments. No JWT is required for the public match feed.

The canonical ball contains top-level type, seq, matchId, matchCycle, innings, one-based over and ball, batsman, nonStriker, bowler, batterRuns, extras, runs, isLegal, isWicket, totalRuns, totalWickets, legalBallCount, overs, runRate, timestamp and commentary. An asynchronously enriched ball may also contain `commentarySource` and the originating `commentaryTemplateSeq`. The `commentary` event references the original ball sequence; it does not increment the delivery cursor.

Other events include commentary, chat, leaderboard, prediction_locked, over_completed, innings_completed, innings_summary, match_completed, match_started and wicket.

The client starts with a snapshot and requests replay after the snapshot's sequence. Server registration and event dispatch share a synchronized boundary. Initial replay is the first task enqueued for the session. It captures a committed high-water sequence and reads batches of 500 deliveries; live event tasks follow. The session checks the sequence, discards overlap and queries the durable ball history on a gap. A slow session with a full queue is closed and can recover by reconnecting. The browser stores the processed sequence and repeats a reconnect with backoff and jitter.

Delivery rows and event-log records are committed together. Redis Pub/Sub wakes other instances after commit. Timed durable event-log readers protect against missed signals. Native WebSocket ping frames are sent every 20 seconds, and clients that fail to return a pong within 65 seconds are closed.

Latency uses UTC timestamp from each ball plus local receive time. For load measurements use clocks synchronized to the same time source. Replay deliveries are separated from live latency measurements.
