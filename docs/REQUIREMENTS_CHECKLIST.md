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
| Provider abstraction, asynchronous commentary, grounded questions, innings summaries | Implemented; deterministic questions and structured classification validation tested; live provider credentials still required |
| Responsive React centre, authentication, scorecard, predictions, leaderboard, chat | Implemented; production build, four frontend tests and desktop/mobile browser suites passed |
| Offline PWA, IndexedDB cache, voice questions | Implemented; offline scorecard verified on desktop and mobile; real microphone input unverified |
| VAPID push subscription and delivery | Implemented; requires configured VAPID keys and browser permission |
| Docker single and horizontal scale configuration | Implemented and both configurations built, started and tested |
| REST and WebSocket load harnesses, Playwright journeys | Implemented and executed; see TESTING.md for measured results |
| Documentation and Postman collection | Implemented |

## Known limitations

- The demo simplifies dismissals and extras to the specified nine outcomes. Scorecard coverage is focused on current-cycle deliveries and aggregate queries.
- The moderation fallback uses a deliberately limited vocabulary when AI is unavailable.
- Push delivery is best-effort and uses a bounded batch. The notification cursor advances before sending.
- AI recognizes supported questions and refuses unsupported questions. The full variety of historical, comparative and ambiguous queries needs additional domain coverage.
- Long-term event and delivery archival policy is required for extended production operation.
- Provider-backed AI and background push require credentials for verification; actual microphone recognition depends on the browser. Redis-controlled endpoints may return 503 during the driver reconnection backoff.
