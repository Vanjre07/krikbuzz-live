# Krikbuzz Live

A real-time T20 cricket match centre. India and Australia play an automatically generated, continuously repeating demo with persistent deliveries, shared predictions, fan chat and match-data questions.

## Features

- Mobile-first live scoreboard, batting and bowling scorecards, ball-by-ball commentary and match statistics.
- Sequenced WebSocket events, ordered reconnection replay and persistent match history.
- Fan registration, JWT authentication, administrator simulation, over predictions and live leaderboard.
- Rate-limited moderated fan chat, grounded match questions, AI-assisted commentary and three-highlight innings summaries.
- Offline scorecard PWA, wicket notifications and browser voice questions.

## Start locally

Prerequisites are Java 17 and Maven 3.9, Node.js 22 and Docker Compose v2. For the containerized path only Docker is required.

From the repository root, copy the configuration template (Windows PowerShell):

```powershell
Copy-Item .env.example .env
```

On Linux/macOS use `cp .env.example .env`. Edit `.env` before startup. Set a strong `POSTGRES_PASSWORD` and a unique `JWT_SECRET` of at least 32 bytes. Optionally set `ADMIN_EMAIL` and `ADMIN_PASSWORD` to create an administrator before the first start.

```sh
docker compose config --quiet
docker compose up -d --build
docker compose ps
```

Open [http://localhost:3000](http://localhost:3000). The direct API is at [http://localhost:8080/api/health](http://localhost:8080/api/health).

Public registration always creates a FAN. Sign in with the configured administrator to access **Simulate next delivery**. The bootstrap creates an administrator only if the configured email does not already exist. PostgreSQL and Redis are started by Compose, Flyway initializes the database, and the demo match starts automatically. The database uses a persistent named volume.

### AI and bonus configuration

To use Gemini, configure the following in the private `.env` file. `AI_MODEL` must be a model your provider account can access. Gemini 3.1 Flash-Lite was verified with the local configuration. Leave `AI_BASE_URL` empty to use the provider's built-in endpoint. Groq and OpenRouter are also supported.

```dotenv
AI_PROVIDER=gemini
AI_API_KEY=
AI_MODEL=gemini-3.1-flash-lite
AI_BASE_URL=
```

Set `AI_API_KEY` privately before starting or recreating the backend. The app uses factual deterministic responses when AI is unavailable and reserves provider quota for interactive questions and moderation. Commentary and summaries are processed asynchronously. AI-assisted wording can be reused across deliveries, and batches can subsequently verify individual deliveries through the provider. See [AI configuration and limitations](docs/AI_INTEGRATION.md).

- Offline scorecard works after the match and service worker have loaded at least once.
- Wicket push requires a configured VAPID key pair, browser support and notification permission. Sign in and click the bell. See [Web Push setup](docs/DEPLOYMENT.md#web-push-setup).
- Voice input is available in **Ask the match** in supporting browsers. Allow microphone access, speak a question, then submit its transcript. Compatible browsers can prepare an on-device speech package.

For local development with an existing PostgreSQL database and Redis server, export the variables from .env into your environment and set SPRING_DATASOURCE_URL to the local database URL.

```sh
cd backend
mvn spring-boot:run
# In another terminal
cd frontend
npm ci
npm run dev
```

## Environment variables

| Variable | Purpose |
|---|---|
| POSTGRES_DB, POSTGRES_USER, POSTGRES_PASSWORD | Database name, user and required private password |
| SPRING_DATASOURCE_URL | JDBC URL for a non-Compose backend |
| JWT_SECRET, JWT_EXPIRATION_MS | Required signing key (32+ random bytes) and token lifetime |
| ADMIN_EMAIL, ADMIN_PASSWORD | Optional initial administrator bootstrap |
| REDIS_HOST, REDIS_PORT | Distributed rate limiter and event signal server |
| AI_PROVIDER, AI_API_KEY, AI_MODEL, AI_BASE_URL, AI_TIMEOUT_MS | Optional server-side provider configuration |
| AI_ASK_MODEL, AI_ASK_THINKING_LEVEL, AI_ASK_TIMEOUT_MS | Optional model and settings for match analysis |
| AI_REQUESTS_PER_MINUTE, AI_REQUESTS_PER_DAY, AI_COMMENTARY_REUSE, AI_COMMENTARY_BATCH_SIZE | Shared quota and AI-assisted/batched verification controls |
| SIMULATOR_ENABLED, SIMULATOR_INTERVAL_MS, SIMULATOR_WEIGHTS | Simulation enablement, target interval and nine outcome weights |
| FRONTEND_URL | Allowed frontend origin |
| VAPID_PUBLIC_KEY, VAPID_PRIVATE_KEY, VAPID_SUBJECT | Optional background Web Push configuration |

The repository includes `.env.example` with empty private credential fields. `.env` and local override files are ignored. Keep real database passwords, API keys, JWT signing secrets and VAPID private keys in your local environment or deployment secret manager.
## Architecture

```mermaid
flowchart LR
    Browser[React / PWA] --> Proxy[Nginx]
    Proxy --> API1[Spring Boot instance 1]
    Proxy --> API2[Spring Boot instance 2]
    API1 --> DB[(PostgreSQL)]
    API2 --> DB
    API1 <--> Redis[(Redis)]
    API2 <--> Redis
    API1 --> AI[Configurable LLM provider]
    API2 --> AI
    DB --> API1
    DB --> API2
```

The backend uses Java 17, Spring Boot 3.5, Spring Security JWT, BCrypt, Spring Data JPA for accounts, JDBC for aggregate and ordered delivery operations, Flyway, PostgreSQL, Redis, raw Spring WebSocket and scheduled background workers. React 19, Vite, Tailwind, Zustand, Axios, Lucide, Recharts, Framer Motion and the service worker form the frontend.

See [architecture](docs/ARCHITECTURE.md), [database](docs/DATABASE.md), [API](docs/API.md), [WebSocket protocol](docs/WEBSOCKET.md) and [AI integration](docs/AI_INTEGRATION.md).

### Match simulation and predictions

The simulator produces a delivery approximately every 2.5 seconds. A PostgreSQL transaction allocates a globally increasing sequence, stores the delivery and updates the innings and event log. Legal balls advance the over count. Wides and no-balls add extras, and a completed T20 starts a new cycle without resetting its sequence.

Each fan can submit one prediction per match cycle, innings and over. The eligible over locks when its first delivery begins. The final over total is classified as `0-5`, `6-10` or `11+`. A correct bucket awards 10 points, an adjacent bucket 3 points and the remaining bucket 0 points. Settlements and leaderboard events are committed transactionally.

### Reconnect and replay

The browser connects to `/ws?matchId=demo&since=<last-seq>` and persists its processed cursor. The server captures the committed sequence, replays missing deliveries in order, then drains live events. Both server and client deduplicate overlap. Redis Pub/Sub signals every backend instance, while PostgreSQL provides durable replay and recovery during Redis signal interruptions.

## Project layout

- backend/ — Spring application, migrations, simulation and tests
- frontend/ — match centre, auth, scorecards, predictions, leaderboard, chat, AI and PWA
- nginx/ — single-instance and two-instance proxy configuration
- tests/ — runnable REST contract and WebSocket load harnesses
- docs/ — architecture, operations, test evidence and interview guide

## Scale

```sh
docker compose -f docker-compose.yml -f docker-compose.scale.yml up --build -d
```

Each instance competes for a PostgreSQL row lock on the match. The winner of the due-tick check persists the ball. Every instance receives Redis signals and drains the durable ordered event log. A timed drain recovers events if Pub/Sub is unavailable.

## Verification

```sh
cd backend && mvn test
cd ../frontend && npm ci && npm test && npm run build
node ../tests/contract/run.mjs
npm run load
npx playwright install chromium
npm run e2e
```

The contract, browser and load tests require a running stack. Set BASE_URL to a different origin if necessary. See [testing](docs/TESTING.md) for execution evidence and assumptions, and [requirements checklist](docs/REQUIREMENTS_CHECKLIST.md) for implementation status.

The administrator browser regression is enabled by privately setting `TEST_ADMIN_EMAIL` and `TEST_ADMIN_PASSWORD` in the test shell. Without them, its tests are skipped. The [Postman collection](tests/contract/Krikbuzz.postman_collection.json) can also be imported for manual endpoint testing. See [raw WebSocket load reports](docs/test-results/) for the measured local 50-client runs.

## Verified results and limitations

- The final full desktop and mobile suite ran 16 passing browser tests, and the frontend unit suite ran 7 passing tests. Backend integration, simulator and AI tests are recorded in [the testing report](docs/TESTING.md).
- The pre-submission 50-client test measured 65 ms maximum delivery latency, with zero missing, duplicate or out-of-order balls and 100% reconnect success. [Raw report](docs/test-results/websocket-latest.json).
- At the AI coverage checkpoint, all 2,954 stored deliveries and 25 completed innings summaries had individualized verified or AI-assisted wording. Full individualized provider verification depends on available model quota and valid responses.
- Offline scorecards passed real browser tests. A real push provider accepted wicket deliveries and system Chrome executed the installed worker's notification call. Actual receipt on a subscribed device and recognition through a physical microphone remain unverified.
- The simulated fixture models nine delivery outcomes, a limited set of match facts, and no external match feed. Public hosting and production-scale capacity beyond the measured 50-client tests have yet to be verified.

## Deployment

Deploy persistent containers on a host with HTTPS, WebSocket upgrades and durable PostgreSQL storage. Use secrets supplied by the platform. See [deployment](docs/DEPLOYMENT.md).

## Repository contents

The repository tracks the application source, dependency manifests and lockfile, migrations, container and proxy configuration, automated tests, documentation, anonymized screenshots and measured JSON load results. These files allow reviewers to build and evaluate the project from a fresh clone.

Git ignores private `.env` files, signing keys, local browser profiles and downloaded runtimes under `.local/`, IDE metadata, installed dependencies, generated build output, caches, test-run artifacts and database backups. Create `.env` locally using the committed `.env.example` template.

## Troubleshooting

- Startup fails if JWT_SECRET is missing or shorter than 32 bytes. Set it before launching.
- Check `docker compose ps` and `docker compose logs backend` if the demo fails to initialize.
- Redis must be reachable for the distributed chat and question rate limits.
- If Docker Desktop is paused, resume it before running integration tests.
- Service-worker caching and push require localhost or HTTPS. Voice support depends on browser capabilities.
- To inspect the status of external AI, configure the correct model and credentials for the provider. No key is sent to the browser.

## Screenshots

Actual running application, captured from Chromium.

![Match centre desktop](docs/screenshots/desktop.png)

[Mobile layout](docs/screenshots/mobile.png) · [320 px layout](docs/screenshots/narrow.png) · [Scorecard](docs/screenshots/scorecard.png)

See [implementation report](docs/IMPLEMENTATION_REPORT.md), [interview guide](docs/INTERVIEW_GUIDE.md) and [AI notes](AI_NOTES.md).
