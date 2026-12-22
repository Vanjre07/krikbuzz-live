# Requirements checklist

| Requirement | Status | Evidence |
|---|---|---|
| M1 Auth and roles | Verified | Signup, login, BCrypt, JWT, server-side FAN/ADMIN enforcement and manual admin simulation tests. |
| M2 Live feed | Verified | Flyway migrations and seeded demo, persistent sequence, legal-ball score/overs, run rate, extras, wickets, rotation, chase and repeated match cycles. |
| M3 Realtime | Verified locally | Raw JSON WebSocket, ordered reconnect replay and 50-client live tests with all deliveries under one second. |
| M4 Predictions | Verified | Eligibility and locking, duplicate prevention, transactional scoring and live leaderboard. |
| M5 Fan chat | Verified | Broadcast and persistence, Redis 5 messages/10 seconds rate limit, abuse HTTP 422, actual Gemini moderation. |
| M6 AI features | Implemented, partially individually verified | Asynchronous grounded commentary and statistical answers, unsupported-question refusal, 100% verified or AI-assisted commentary at the recorded checkpoint. Full individualized verification is quota-dependent. |
| M7 Product quality | Verified | Production build, mobile and desktop screenshots, loading/empty/error states, keyboard and screen-reader basics, seven unit tests and 16 browser tests. |
| G1 Redis multi-instance scaling | Verified locally | Both backend instances share persisted events; direct dual-instance 50-client and cross-instance contract tests passed. |
| G2 AI innings summaries | Verified or AI-assisted | All 25 summaries at the coverage checkpoint contain three verified match highlights. Individual provider availability remains quota-dependent. |
| Bonus: Offline PWA | Verified | Desktop and mobile offline scorecard browser tests. |
| Bonus: Voice Ask the Match | Implemented, partially verified | Transcript submission, no-speech feedback and browser language-pack preparation verified. Physical microphone transcription remains pending. |
| Bonus: Wicket push | Implemented, partially verified | Configured VAPID, real provider acceptance of live wickets and native service-worker display call verified. Receipt on a particular subscribed device remains unobserved. |
| Engineering and submission | Verified locally | Builds, health endpoint, migrations, Docker Compose, unit/integration/REST/load/browser tests, Postman collection, README, deployment and walkthrough docs. Private environment files are ignored. |
| Public live deployment | Pending | Local app is runnable on port 3000. A publicly reachable HTTPS deployment has yet to be provisioned and evaluated. |

See [TESTING.md](TESTING.md) for measured results, [API.md](API.md) for the required contract and [INTERVIEW_GUIDE.md](INTERVIEW_GUIDE.md) for technical walkthrough preparation.

## Known limitations

- The demo simplifies dismissals and extras to the specified nine outcomes. Scorecard coverage is focused on current-cycle deliveries and aggregate queries.
- The moderation fallback uses a deliberately limited vocabulary when AI is unavailable.
- Push delivery is best-effort and uses a bounded batch. The notification cursor advances before sending.
- AI recognizes supported questions and refuses unsupported questions. The full variety of historical, comparative and ambiguous queries needs additional domain coverage.
- Long-term event and delivery archival policy is required for extended production operation.
- Gemini commentary, summaries, intent classification and chat moderation were verified. Provider limits may temporarily trigger factual fallback. Background push delivery and actual microphone recognition depend on browser access. Redis-controlled endpoints may return 503 during the driver reconnection backoff.

### Expanded assistant

- Fixture metadata including the simulated toss, captains, vice-captains, coaches, wicketkeepers, playing XIs and venue is persisted in PostgreSQL.
- Direct factual answers, comparisons, scoring-rate analysis and contextual follow-ups were verified against the local application.
- Gemini 3.8 Flash is the preferred reasoning model; actual live requests encountered provider HTTP 503 and the configured Gemini 3.1 Flash-Lite fallback produced a validated analysis.
- Unmodeled conditions, officials and awards are identified as unavailable in this simulation.

### AI coverage and bonus follow-up

- All nine outcomes have verified Gemini wording evidence. At the local verification checkpoint, all 2,954 deliveries had either an individualized verified response or an AI-assisted line derived from one, and all 25 existing innings summaries had verified or AI-assisted wording with three stored highlights.
- Individualized batch verification operates within the configured provider budget. Full individualized coverage remains dependent on provider quota and validated responses.
- Push workers record aggregate accepted, failed and expired delivery counts. Real wicket pushes were accepted by the push provider, and system Chrome successfully executed the actual worker's native notification call with an injected wicket payload. An isolated Chrome test could not register a new background subscription; physical display on the subscribed device remains unobserved.
- Voice input supports on-device recognition in compatible browsers and falls back to the native network engine. Browser tests exercise transcript submission and grounded answers with a deterministic transcript. System Chrome installed the en-IN speech pack and recognized the start of speech from a synthesized audio input, but returned no transcript, so real microphone recognition still requires device verification.
