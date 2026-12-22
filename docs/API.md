# REST API

All endpoints are relative to the application origin. Content-Type is application/json. Protected requests carry Authorization: Bearer <token>. Errors return an error string and a relevant HTTP status. A rate limit rejection includes Retry-After.

| Method | Endpoint | Request / response |
|---|---|---|
| GET | /api/health | {"status":"ok"} |
| POST | /api/auth/signup | {"email":"fan@example.com","password":"Example@123","name":"Fan"} → {"token":"…","user":{"id":1,"name":"Fan","email":"fan@example.com","role":"FAN"}} |
| POST | /api/auth/login | {"email":"fan@example.com","password":"Example@123"} → same token/user shape |
| GET | /api/auth/me | User ID, name, email, role (authenticated) |
| GET | /api/matches | Array including demo and current score, teams, innings, overs, seq, predictionOver |
| GET | /api/matches/demo | Snapshot with active batting team, score, seq, prediction availability and target |
| GET | /api/matches/demo/balls?since=100 | {"balls":[{"type":"ball","seq":101,...}]} ordered and exclusive |
| GET | /api/matches/demo/recent | {"balls":[...]} with the last 60 canonical deliveries |
| GET | /api/matches/demo/scorecard | innings, batting, bowling, overs, extras, fallOfWickets |
| GET | /api/matches/demo/statistics | Scorecard aggregate statistics |
| GET | /api/matches/demo/summary | Array of completed innings summaries |
| POST | /api/matches/demo/predictions | {"innings":1,"over":2,"bucket":"6-10"} (authenticated) → innings, over, bucket, status |
| GET | /api/matches/demo/predictions/me | Current-cycle prediction history (authenticated) |
| GET | /api/matches/demo/leaderboard | Array of rank, userId, name, points, predictionCount, correctPredictionCount, accuracy |
| POST | /api/matches/demo/chat | {"text":"What a brilliant six!"} (authenticated) → persisted message |
| GET | /api/matches/demo/chat | Recent accepted messages with name and timestamp |
| POST | /api/matches/demo/ask | {"question":"Who is the top scorer?","history":[]} → {"answer":"…","source":"match-data","asOfSeq":101,"matchCycle":1,"model":null} |
| POST | /api/matches/demo/simulate | Admin only; returns canonical ball |
| GET | /api/push/key | {"publicKey":"…"} |
| POST | /api/push/subscriptions | {"endpoint":"https://...","keys":{"p256dh":"…","auth":"…"}} (authenticated) |
| DELETE | /api/push/subscriptions | {"endpoint":"https://..."} (authenticated) |

Prediction buckets are exactly 0-5, 6-10 and 11+. Invalid inputs return 400; duplicate or locked predictions return 409. Admin simulation returns 401 without authentication and 403 for a FAN. Rejected chat returns 422, excessive chat returns 429 and unavailable moderation may return 503. An unknown match returns 404.

Use the [importable Postman collection](../tests/contract/Krikbuzz.postman_collection.json). Run Signup and Login to populate the fan bearer token. Fetch the current match snapshot immediately before a prediction and use its `innings` and `predictionOver`; the server returns 409 if that window closes before submission. For the administrator requests, configure private admin credentials in your Postman environment or supply an administrator bearer token. IDs, token, score and sequence numbers in examples are illustrative; runtime responses come from the database.
