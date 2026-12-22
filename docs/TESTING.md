# Testing

## Commands

Run the backend suite in backend:

```sh
mvn test
mvn package
```

The Java engine tests cover legal/illegal deliveries, free hits, strike rotation, innings termination, chase, match restart, sequence continuity, four-over bowler rotation and all nine prediction scoring combinations. The AI unit test verifies exact structured classification and rejects malformed/unknown output. The integration test starts PostgreSQL and Redis through Testcontainers and verifies migrations, persistence, authentication, authorization, prediction locking and settlement, replay, chat rate limiting, scorecard and grounded answers.

In frontend:

```sh
npm ci
npm test
npm run build
npx playwright install chromium
npm run e2e
```

Vitest exercises the ball reducer, registration validation, scorecard rendering and locked prediction controls. Playwright runs the desktop (1440×900) and mobile (360×800) match journey, registration validation, registration/prediction/chat moderation flow and offline scorecard. Run `node e2e/capture.mjs` to capture the live match at desktop, 390px and 320px widths and inspect page errors/overflow.

Run against the active stack from frontend:

```sh
node ../tests/contract/run.mjs
npm run load
```

Start the scale stack, then use direct instance addresses to prove both backends share the same events. In PowerShell:

```powershell
docker compose -f docker-compose.yml -f docker-compose.scale.yml up -d --build
cd frontend
node ../tests/contract/scale.mjs
$env:WS_URLS='ws://localhost:8080,ws://localhost:8081'
npm run load
```

The load harness records sequence numbers, gaps, duplicates, out-of-order events, reconnect success and live message latency percentiles. Its 60-second runtime includes an eight-second disconnect for five clients. In scale mode those clients reconnect to the other instance. The server generates UTC event timestamps; the measurement assumes the load runner and container clocks are synchronized. Replayed deliveries are excluded from live latency calculations.

## Measured results

Executed locally on December 21, 2026 using Docker Desktop, Java 17, Maven and Node 22.

| Check | Result |
|---|---|
| Backend Maven unit and Testcontainers integration suite | 7 passed, 0 failures, 0 errors, 0 skipped |
| Spring Boot executable JAR | Built successfully |
| PostgreSQL Flyway migration | Succeeded in Testcontainers and Compose |
| Frontend Vitest/React Testing Library | 4 passed, 0 failures |
| Vite production build and PWA service worker | Successful |
| REST contract harness | Passed |
| Playwright (desktop and mobile) | 8 passed |
| Docker Compose (single and scale config) | Validated; services healthy |
| Admin bootstrap and manual simulation | Verified, manual delivery sequence 245 |
| Persistence and continuous lifecycle | First match completed (Australia won by 8 wickets), cycle 2 initialized, 245 contiguous stored deliveries, sequences 1–245 |
| Screenshot inspection | Desktop, 390px and 320px; no page errors or horizontal overflow |

The single-instance load run measured 55 successful connection attempts (50 initial plus 5 reconnects), 23 deliveries per client, zero missing/duplicate/out-of-order deliveries, 100% reconnect success, average 18.58 ms, P95 33 ms, P99 107 ms and maximum 113 ms. Raw [single-instance results](test-results/websocket-single.json).

The two-instance load run connected 25 clients directly to each backend (8080 and 8081). All five reconnecting clients switched to the other instance. It measured 55 successful connections, 23 deliveries per client, zero missing/duplicate/out-of-order deliveries, 100% reconnect success, average 19.87 ms, P95 41 ms, P99 62 ms and maximum 102 ms. Raw [two-instance results](test-results/websocket-scale.json).

The separate cross-instance contract check passed for JWT portability, fan chat on both sockets, the shared Redis sliding-window limit and duplicate prediction rejection. The desktop/mobile suite ran again on the scale stack with 8 passing tests. Final screenshots were captured and inspected after correcting the 320px sign-in header wrapping.

A separate controlled Redis outage produced four ordered live deliveries within ten seconds and HTTP 503 for the rate-limited ask endpoint. Redis was restarted immediately. The first probe during reconnection returned 503; both instances then reconnected and answered grounded score questions successfully, including through Nginx.

The external AI provider, actual background push-service delivery and live microphone input require appropriate credentials or browser capabilities. Local deterministic fallback and offline rendering were exercised. No external deployment was performed.

## Configured Gemini and VAPID follow-up

After private configuration, 142 verified Gemini commentary records and three verified innings summaries were observed. A direct structured classification test returned HTTP 200 with the expected CURRENT_SCORE intent. An authenticated chat message outside the deterministic fallback vocabulary was accepted by provider moderation. The running Ask endpoint returned the grounded live score. VAPID public keys matched the private configuration on ports 8080, 8081 and 3000.

An initial provider HTTP 429 led to a shared outbound AI budget and cooldown. The revised Maven suite ran 8 tests with zero failures, errors or skips, including a real Redis test of the shared budget, interactive reserve and cooldown. Both rebuilt containers were healthy. Background push delivery and voice input still require real browser verification.
## Expanded match assistant

The full revised backend suite ran 13 tests with zero failures, including exact chase analysis, player follow-ups, milestone calculation, invalid evidence rejection, reasoning-model fallback, and fixture metadata questions against PostgreSQL. The frontend suite ran 5 tests; the new assistant test verified contextual history and model attribution. Desktop and mobile Ask journeys also passed.

Flyway V7 was applied to the running persistent database, and both instances served the fixture information. Live API checks returned the simulated toss, captains, coaches, venue, format, wicketkeeper, playing XI and full match details. A follow-up asking about Australia after asking about India's coach correctly resolved to Andrew McDonald. The preferred Gemini 3.8 Flash and alternate 3.6 Flash returned HTTP 503 in direct checks. The deployed assistant then returned a grounded match analysis using the verified Gemini 3.1 Flash-Lite fallback, with the actual model identified in the response.
After the final wording and question-coverage refinements, the five focused assistant/provider tests passed again. Both backends and Nginx were healthy. The live analytical response correctly explained that Australia had 118 runs required from 81 legal balls, seven wickets in hand, and a current rate of 8.77 against a required rate of 8.74. The most recent 12 legal balls produced 19 runs and one wicket. The response reported Gemini 3.1 Flash-Lite as the provider actually used.

## Admin manual delivery controls

The simulation endpoint persisted a delivery successfully, but the original frontend ignored the returned ball and depended on the live WebSocket to display it. The revised controls display the committed delivery, prevent repeated submissions while the request is pending, and reconcile ordered replay with the scorecard. A dot ball has explicit confirmation, and request failures are visible.

The frontend suite passed all 7 tests, the production Docker frontend build succeeded, and all 4 targeted Playwright tests passed on the running scale stack. The admin tests authenticated with the configured account and verified the returned delivery sequence in the commentary. The desktop test deliberately disconnected the WebSocket to verify REST-based delivery updates. The mobile test used the normal live connection. The existing live match and scorecard journey passed at both viewport sizes.

Set `TEST_ADMIN_EMAIL` and `TEST_ADMIN_PASSWORD` privately in the test runner environment to enable the admin browser regression. Run `npx playwright test e2e/admin.spec.js` from `frontend` against the active stack.

## AI coverage and bonus follow-up

The deployed database contained 2,954 consecutive deliveries, including 255 individually verified provider responses and 2,699 AI-assisted responses derived from their verified wording choices. All nine outcome types were covered. All 25 innings summaries had individualized or reusable verified wording and three persisted highlights. The new batch worker validates individual model selections in groups of up to 512; the current background provider budget was already consumed, so successful live batch upgrades remain dependent on quota availability.

The full backend suite passed 14 tests after the reusable commentary implementation. The final focused AI suite passed four tests, including validation of full and incomplete batch selections. The frontend suite passed seven tests. All 16 browser tests passed on the final deployed release, including voice transcript submission, no-speech feedback, notification payload handling and offline scorecard. Both backend instances and the frontend were rebuilt successfully. The post-change 50-client load run delivered 24 balls to every client, with zero missing, duplicate or out-of-order balls, 100% reconnect success, average latency 24.59 ms, P95 63 ms and maximum 115 ms.

The background push provider accepted live wicket deliveries for the existing subscription, and native system Chrome successfully invoked `ServiceWorkerRegistration.showNotification` in the installed worker for an injected wicket payload. Automated Chromium tests verify push payload handling at the notification boundary. Native registration of a new subscription in the isolated test profile was unsuccessful. Voice tests submit a deterministic transcript to the actual Ask endpoint. System Chrome installed the en-IN on-device speech pack and emitted speech-start events, but the synthesized audio tests did not produce a transcript. The UI reports no recognized speech, permission errors and unsupported browsers, and a physical microphone test remains pending.

## Pre-submission verification

Re-executed the REST contract and screenshot capture on the final local scale deployment. The contract passed and current 1440 px desktop, 390 px mobile, 320 px narrow and scorecard screenshots were saved without page errors or horizontal document overflow.

The 50-client test through `ws://localhost:3000` passed again. All 50 clients received 23 deliveries (sequences 3249–3271), five clients reconnected successfully, and no missing, duplicate or out-of-order deliveries were detected. Average latency was 13.05 ms, P95 19 ms, P99 65 ms and maximum 65 ms. [Raw JSON report](test-results/websocket-latest.json).
