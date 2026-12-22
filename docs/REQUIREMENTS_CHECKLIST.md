# Requirements checklist

| Area | Status |
|---|---|
| Project initialization, migrations, seeded rosters | Implemented; PostgreSQL migration verified in integration test |
| Signup, login, JWT, BCrypt and FAN/ADMIN security | Implemented and tested |
| Automatic simulation and persistent sequence | Implemented; deterministic and integration tests passed |
| Legal delivery counting, extras, rotation, wickets, chase, restart | Implemented and deterministic tests passed |
| Prediction eligibility, duplicate rejection and points | Implemented; integration and scoring tests passed |
| Raw JSON WebSocket, ordered replay and Redis event propagation | Implemented and tested with 50 clients in single and dual instance mode |
| Chat persistence, moderation and Redis sliding-window limit | Implemented; integration tests exercise message submission and rate limit |
| Provider abstraction, asynchronous commentary, grounded questions, innings summaries | Implemented; actual Gemini commentary, innings summaries, structured intent response, and provider-backed chat moderation verified; shared quota control deployed |
| Responsive React centre, authentication, scorecard, predictions, leaderboard, chat | Implemented; production build, four frontend tests and desktop/mobile browser suites passed |
| Offline PWA, IndexedDB cache, voice questions | Implemented; offline scorecard verified on desktop and mobile; real microphone input unverified |
| VAPID push subscription and delivery | Implemented; VAPID public key configuration verified across both backends and Nginx; browser push delivery remains unverified |
| Docker single and horizontal scale configuration | Implemented and both configurations built, started and tested |
| REST and WebSocket load harnesses, Playwright journeys | Implemented and executed; see TESTING.md for measured results |
| Documentation and Postman collection | Implemented |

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
