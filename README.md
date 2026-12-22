# Krikbuzz Live

A real-time T20 cricket match centre. India and Australia play an automatically generated, continuously repeating demo with persistent deliveries, shared predictions, fan chat and match-data questions.

## Start locally

Prerequisites are Java 17 and Maven 3.9, Node.js 22 and Docker Compose v2. For the containerized path only Docker is required.

```sh
cp .env.example .env
# Set POSTGRES_PASSWORD and JWT_SECRET in .env (at least 32 random bytes).
docker compose up --build
```

Open [http://localhost:3000](http://localhost:3000). The direct API is at [http://localhost:8080/api/health](http://localhost:8080/api/health).

Set ADMIN_EMAIL and ADMIN_PASSWORD before the first start to bootstrap an administrator. Public registration always creates a FAN. Set AI_API_KEY and AI_MODEL for your selected provider to enable provider-backed classification and commentary. Without credentials, verified-data commentary and supported statistical questions work deterministically. The default chat fallback accepts only a limited sports vocabulary and rejects unsafe or unverified content.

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
| AI_PROVIDER, AI_API_KEY, AI_MODEL, AI_BASE_URL, AI_TIMEOUT_MS, AI_ASK_MODEL, AI_ASK_THINKING_LEVEL, AI_ASK_TIMEOUT_MS, AI_REQUESTS_PER_MINUTE, AI_REQUESTS_PER_DAY | Optional server-side model configuration |
| SIMULATOR_ENABLED, SIMULATOR_INTERVAL_MS, SIMULATOR_WEIGHTS | Simulation enablement, target interval and nine outcome weights |
| FRONTEND_URL | Allowed frontend origin |
| VAPID_PUBLIC_KEY, VAPID_PRIVATE_KEY, VAPID_SUBJECT | Optional background Web Push configuration |

The local testing setup uses a generated, ignored .env file. For a fresh clone, create your own values from .env.example.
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

## Deployment

Deploy persistent containers on a host with HTTPS, WebSocket upgrades and durable PostgreSQL storage. Use secrets supplied by the platform. See [deployment](docs/DEPLOYMENT.md).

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