# Database

Flyway migrations in backend/src/main/resources/db/migration create all tables and seed India and Australia, their 11 players, the demo match and its initial cycle/innings.

- users — unique normalized email, BCrypt password hash and role
- teams and players — seeded roster, player roles, configured captains, vice-captains, coaches and wicketkeepers
- matches — simulated venue, series, format, overs per innings and current state JSON, global match sequence and database due time
- match_cycles — one record per repeated T20, including toss winner, decision and cycle start timestamp
- innings — materialized runs, wickets and legal-ball count
- balls — canonical immutable delivery facts, JSON replay payload and commentary status. Primary key (match_id, seq)
- predictions — unique user/match/cycle/innings/over key, bucket, actual runs, points and void status
- chat_messages — accepted content and author; indexed match history
- innings_summaries — three verified highlights and optional provider selection
- match_events — committed event records ordered by monotonic ID
- push_subscriptions, push_cursor — VAPID subscription details and notification cursor

The match row is locked for prediction validation and simulation. An advisory transaction lock serializes event ID allocation so dispatch cannot skip a late-committing lower event ID. Points are updated only while null. Primary and foreign keys protect state consistency. PostgreSQL timestamps use timestamptz.

For persistent deployment mount the database data directory to a named volume and implement regular backups.