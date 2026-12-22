# Technical interview guide

1. Reconnect: the client sends its last processed sequence. The server queues database replay first, then committed live events, deduplicating overlap.
2. Ordering: simulation sequences are allocated under the match row lock. The event log is inserted under a transaction advisory lock, and each socket has a serial queue.
3. Grounding: the assistant builds a catalog of facts from the committed match snapshot and stored fixture metadata. Java/SQL calculate numerical values, and the reasoning model can select only validated evidence IDs. Commentary model outputs are limited to factual variants, with results checked before persistence.
4. Slow AI: background workers claim commentary and summary rows separately from simulation. HTTP calls have timeouts; ball broadcasts continue.
5. AI outage: verified templates remain available; supported questions use database facts. The chat fallback is intentionally restricted.
6. WebSockets: the server pushes changes immediately to connected fans over one bidirectional connection.
7. PostgreSQL: transactions, row locking, uniqueness and durable history provide the shared source of truth.
8. Redis Pub/Sub: each backend receives a lightweight signal after committed events. The database supplies durable replay and gap recovery.
9. Duplicate prediction: the database primary key includes user, match, cycle, innings and over.
10. Duplicate points: settlement updates only rows whose points are null, within the over completion transaction.
11. Simultaneous requests: simulation and prediction validation acquire the same match row lock.
12. Overs: legal-ball integers divide by 6 and use the remainder for display.
13. Wides and no-balls: one extra adds to the team and bowler total, without incrementing legal balls. No-ball enables a free hit.
14. Single simulator: a distributed match row lock protects the database due-time check and next-tick update.
15. Redis outage: durable event polling preserves ball delivery. Distributed rate-limited endpoints return 503 rather than bypass the limit.
16. Slow clients: bounded serial queues close overloaded sessions; clients reconnect from their last sequence.
17. At 100,000 fans, per-process socket capacity and repeated aggregate REST reads are likely bottlenecks. Measure before choosing changes.
18. For a million fans, shard gateway fleets, optimize fanout and snapshots, partition/replicate reads and provision disciplined backpressure. This implementation is a modular monolith.
19. AI cost: one commentary line is shared with all fans. Reusable provider-verified wording covers every known outcome; individual verification can be performed in quota-efficient batches. A Redis budget and cooldown reserve capacity for interactive questions and moderation. Supported factual answers use calculated evidence, limiting repeated provider calls.
20. Load testing: tests/load/run.mjs opens 50 sockets, disconnects five, replays from their cursors, compares received sequences against the REST high-water mark and reports latency. See TESTING.md for measured results.
