# Krikbuzz Live implementation report

## 1. Project overview

A multiplayer, continuously simulated India–Australia T20 match centre using a Java/Spring backend, PostgreSQL, Redis and a responsive React PWA. After starting the repository's Docker Compose stack, the local web application is available at http://localhost:3000.

## 2. Implemented functionality

Automatic delivery simulation, persisted scorecards and replay, JWT registration/login and administrator roles, native live WebSockets, over predictions and ranked points, match chat, grounded statistical questions, asynchronous provider-backed commentary and summaries, mobile/desktop layouts, themes, offline scorecard caching, voice-question controls and wicket notifications.

## 3. Technology stack

Java 17, Spring Boot 3.5.8, Maven, Spring Web/Security/JPA/WebSocket/Validation/Scheduler/Async/Data Redis/Actuator, BCrypt/JWT, JDBC aggregate queries, Flyway, PostgreSQL 16, Redis 7, React, Vite, JSX, Tailwind, Zustand, Axios, React Router, Lucide, Recharts, Framer Motion, Vite PWA, Docker and Nginx. Tests use JUnit 5, Mockito, MockMvc, Testcontainers, Vitest, React Testing Library, Playwright and the native-protocol Node WebSocket load harness.

## 4. Folder structure

- backend/ — Spring application, migrations, tests, Dockerfile
- frontend/ — React app, PWA, browser tests, Dockerfile
- nginx/ — reverse proxy and upstream scaling
- tests/contract/ — Postman collection and runnable contract checks
- tests/load/ — 50-client load harness
- docs/ — architecture, APIs, database, AI, deployment, testing, interview preparation and screenshots

## 5. Local installation

Install Java 17, Maven 3.9, Node 22 and configure PostgreSQL and Redis. Copy `.env.example` to `.env`, set the required private credentials, and export the settings with a reachable SPRING_DATASOURCE_URL. Start the applications in separate terminals:

```sh
cd backend && mvn spring-boot:run
cd frontend && npm ci && npm run dev
```

The Docker path below requires only Docker Compose v2 and the private environment configuration.

## 6. Docker startup

```sh
docker compose up --build
docker compose -f docker-compose.yml -f docker-compose.scale.yml up -d --build
```

The scale command starts both backend instances, one PostgreSQL server, Redis, frontend and Nginx. The application was left running locally in this configuration.

## 7. Environment variables

See .env.example and the table in README.md. Required secrets include POSTGRES_PASSWORD and JWT_SECRET. Configure optional credentials for the admin account, AI provider and Web Push. Simulation interval/weights, JWT expiration, Redis host/port and frontend origin are configurable.

## 8. Database configuration

Compose configures PostgreSQL database krikbuzz by default, with a persistent volume, and executes Flyway migrations at Spring Boot startup. Redis is used for Pub/Sub notification and atomic rate limiting. SQL constraints and database row locks protect delivery and prediction state.

## 9. AI API key configuration

Set AI_PROVIDER (gemini, groq or openrouter), AI_API_KEY and AI_MODEL in the backend environment. AI_BASE_URL and AI_TIMEOUT_MS are optional. The original assessment verified deterministic fallback and subsequent testing verified the live Gemini provider, including commentary, summaries and moderation. The provider budget, reusable AI-assisted wording and individualized batch processing are described in [AI_INTEGRATION.md](AI_INTEGRATION.md).

## 10. Admin account

Set ADMIN_EMAIL and ADMIN_PASSWORD privately before startup. On an initial database, the application creates an administrator using the configured email and a BCrypt password hash. Public signup always yields FAN. Login, role enforcement and manual simulation feedback were verified through the API and desktop/mobile tests.

## 11. API endpoint list

- GET /api/health
- POST /api/auth/signup, POST /api/auth/login, GET /api/auth/me
- GET /api/matches and GET /api/matches/demo
- GET /api/matches/demo/balls?since=, GET /api/matches/demo/recent
- GET /api/matches/demo/scorecard, /statistics and /summary
- POST /api/matches/demo/predictions, GET /api/matches/demo/predictions/me
- GET /api/matches/demo/leaderboard
- POST and GET /api/matches/demo/chat
- POST /api/matches/demo/ask
- POST /api/matches/demo/simulate (admin only)
- GET /api/push/key, POST and DELETE /api/push/subscriptions

See API.md for request/response shapes and the Postman collection in tests/contract.

## 12. WebSocket connection

```js
const socket = new WebSocket('ws://localhost:3000/ws?matchId=demo&since=100');
socket.onmessage = ({data}) => console.log(JSON.parse(data));
```

Use wss:// when deployed under HTTPS. The canonical ball includes top-level type and seq. Replay is complete and ordered after the requested sequence.

## 13. All test commands

```sh
cd backend && mvn test && mvn package
cd ../frontend && npm ci && npm test && npm run build
node ../tests/contract/run.mjs
npx playwright install chromium
npm run e2e
npm run load
node ../tests/contract/scale.mjs
```

Run runtime tests with the corresponding Compose stack already started. See TESTING.md for direct dual-instance WebSocket arguments and screenshot capture.

## 14. Actual test results

The full backend suite passed 14 tests including real PostgreSQL/Redis integration; the final focused AI suite passed four tests, including the additional batch-selection validation. Frontend Vitest passed seven tests. All 16 desktop/mobile browser tests passed on the final deployed release. Maven executable JAR and Vite/PWA production builds passed. Both Compose configurations were built and tested. REST and cross-instance contract checks passed. A controlled Redis outage preserved four ordered live deliveries in ten seconds, returned 503 on the rate-limited API and recovered automatically on both instances after Redis was restored. At the final AI coverage checkpoint, PostgreSQL stored a continuous sequence of 2,954 deliveries. See [TESTING.md](TESTING.md) for the execution history and raw load results.

## 15. Actual WebSocket load results

| Metric | Single backend | Two backends |
|---|---:|---:|
| Initial clients | 50 | 50 |
| Successful connection opens incl. reconnects | 55 | 55 |
| Deliveries per client | 23 | 23 |
| Missing | 0 | 0 |
| Duplicates | 0 | 0 |
| Out of order | 0 | 0 |
| Reconnection success | 100% | 100% |
| Mean latency | 18.58 ms | 19.87 ms |
| P95 | 33 ms | 41 ms |
| P99 | 107 ms | 62 ms |
| Maximum | 113 ms | 102 ms |

Each run lasted 60 seconds and five clients disconnected/reconnected. The dual-instance run assigned 25 initial clients to each backend and switched the reconnecting clients to the other instance. Raw JSON reports are in docs/test-results/.

The pre-submission run through the Nginx origin on the scale stack delivered 23 balls to each of 50 clients, with 100% reconnect success, no ordering errors, average latency 13.05 ms, P95 19 ms, P99 65 ms and maximum 65 ms. [Latest raw JSON report](test-results/websocket-latest.json).

## 16. Mandatory requirements

The required REST paths, stateless JWT roles, shared continuous simulation, persisted sequences, legal-ball scoring, raw WebSocket replay, transactional prediction locking and points, chat moderation, atomic rate limit, protected admin simulation, grounded question answers and responsive match centre are implemented and verified by the tests recorded above. Every stored delivery received verified or AI-assisted wording at the coverage checkpoint. Full individualized provider verification depends on the available provider quota. See [REQUIREMENTS_CHECKLIST.md](REQUIREMENTS_CHECKLIST.md) for the M1–M7 and bonus assessment.

## 17. Good-to-have requirements

All eleven event types are implemented, along with lifecycle summaries, saved prediction history, previous over results, match statistics charts, themes, distributed Pub/Sub, double-instance configuration, user feedback and interview/deployment documentation.

## 18. Bonus requirements

PWA service worker and IndexedDB scorecard caching were verified by desktop and mobile offline tests. The voice question UI passed transcript submission and no-speech feedback tests. System Chrome installed its on-device en-IN speech package and detected speech onset, but the synthesized recording produced no transcript. Server-side VAPID subscription management and wicket dispatch are implemented. The real provider accepted wicket notifications and system Chrome executed the native service-worker notification call with a test payload. Physical microphone recognition and receipt on the subscribed device remain unverified.

## 19. Remaining limitations and unverified functionality

- Gemini was verified with private credentials; the configurable Groq and OpenRouter paths remain externally unverified. Full individualized AI commentary coverage depends on quota and successful batch responses.
- Actual background push receipt requires a supported browser profile and notification permission. Physical microphone recognition remains unverified.
- The simulation focuses on the nine specified outcomes with bowler-credited wickets and one-run wides/no-balls. The scorecard lists batters who appeared.
- Complex ambiguous and historical questions have limited intent coverage, and the generated commentary uses tightly constrained factual variants.
- Long-running production use requires a data retention and archival strategy. The measured capacity is 50 simultaneous clients under local conditions.
- The local test database contains accounts/messages created by genuine contract and browser tests. No external deployment was performed.

## 20. Deployment

Use the provided multistage Dockerfiles and Compose definitions on an HTTPS-capable persistent host. Configure encrypted secrets, PostgreSQL backups, Redis connectivity, public origin, WebSocket upgrades and health probes. See [DEPLOYMENT.md](DEPLOYMENT.md) for instructions. A public hosting environment has yet to be provisioned and verified.
## Follow-up: configured Gemini and VAPID

The initial post-configuration checkpoint observed 142 provider-validated commentary records, three provider-validated innings summaries, a correct JSON classification returned directly by Gemini (HTTP 200), a grounded answer from the application and a successful provider-backed chat moderation check. The three public push-key endpoints matched the configured VAPID key. The shared per-minute and daily AI budget and cooldown were added after encountering HTTP 429; the updated Maven suite passed eight tests and both rebuilt backend instances were healthy. See TESTING.md for details. Subsequent verification is recorded in sections 14 and 18.
## Follow-up: expanded analytical match assistant

Ask the Match now answers fixture metadata (captains, coaches, toss, playing XIs, venue, format, start time and team roles), grounded match statistics, player comparisons, milestones, scoring momentum and chase pressure, and accepts recent questions for contextual follow-ups. The preferred assistant model is Gemini 3.8 Flash with medium thinking and a bounded fallback to the configured general model. The provider may select only validated evidence, allowing accurate deterministic answers even during AI outages. Live verification showed Gemini 3.8/3.6 Flash returning HTTP 503 and the assistant successfully returning an analysis with Gemini 3.1 Flash-Lite. Thirteen backend, five frontend and two targeted browser tests passed.

## Follow-up: AI coverage and bonuses

The coverage checkpoint recorded 255 individually verified provider decisions, 2,699 AI-assisted deliveries using verified wording, and all 25 innings summaries with verified or AI-assisted wording and three match-derived highlights. Individualized model decisions can subsequently be applied in batches of 512 deliveries, subject to shared quota. The post-change 50-client run had a maximum latency of 115 ms and zero missing, duplicate or out-of-order deliveries. Browser tests verified the admin delivery result even with the WebSocket disconnected, push notification payloads, voice transcript submission and error feedback. Full details and the outstanding physical-device tests are in [TESTING.md](TESTING.md).
