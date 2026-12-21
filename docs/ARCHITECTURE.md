# Architecture

The model is a modular Spring Boot monolith. Controllers validate DTOs and delegate to services. A JPA user repository persists account records. MatchService uses parameterized JDBC because the delivery stream, grouped statistical queries and row-lock transaction require explicit SQL. Its simulation engine is a pure Java class.

The match row holds a materialized simulation state and the next permitted tick. A transaction locks the row, checks time, generates a delivery, writes it and updates innings, predictions, event log and state together. If the transaction rolls back, no delivery or points are visible. Multiple instances can compete for the same row and only one due tick succeeds.

FanService handles moderation, Redis rate limiting and statistical queries. AI provider requests use a bounded number of scheduled workers and explicit HTTP timeouts. Commentary and innings summary work are claimed from PostgreSQL using skip-locked rows, so they cannot delay the match transaction.

Raw WebSocket clients are isolated through bounded serial dispatch queues and a shared fixed writer pool. Redis signals wake the durable event-log reader. A timed reader catches missed notifications; the database cursor and per-client ball cursor preserve ordering.

Nginx terminates the HTTP origin and upgrades /ws. Compose scale configuration adds a second backend with the same database, Redis instance and signing secret.

## Assumptions

The simulation uses five rotating bowlers per innings, four overs each. A wicket is a bowler-credited dismissal and no-ball free hits suppress the wicket outcome. Wides and no-balls are one extra; the current generator does not model all rare forms of cricket extras or dismissals.

Predictions are scoped by cycle and innings. Fans can predict the current over only before its first delivery; after it starts, the next over becomes eligible. A partial over when the innings ends and any remaining unsettled predictions are voided. Ties use correct count and user ID after points.

The durable event log and ball history are append-only. A long-running production installation needs archival and retention planning tied to replay requirements.