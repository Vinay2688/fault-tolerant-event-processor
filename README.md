# Fault-Tolerant Event Processing System

A Spring Boot service that accepts events over HTTP and processes them reliably. Events are never processed twice, are not lost if the app crashes, are retried when processing fails, and keep being accepted while the database is down.

**Stack:** Java 17 · Spring Boot 4.2 · Spring Data JPA · MySQL 8 · Redis 7 (Streams) · Docker Compose · k6

---

## What it does

| Problem | How it is handled |
|---|---|
| The same event is sent twice | **Idempotent ingestion.** `event_id` has a UNIQUE constraint and a lookup check. A new event returns `201`, a duplicate returns `200`. |
| The app crashes between saving an event and queueing it | **Transactional outbox.** The event row and an outbox row are written in one database transaction. A relay publishes outbox rows to a Redis Stream. |
| A worker processes the same message twice (at-least-once delivery) | **Idempotent worker.** An atomic conditional update (`RECEIVED` to `PROCESSED` only if still `RECEIVED`) tells the worker whether the work was already done. |
| Processing fails | **Retries, then dead-letter.** Failed messages stay pending in the consumer group and are retried (3 attempts). After that they are copied to an `events-dead` stream with the reason, and the event is marked `FAILED`. |
| A failed event needs another try after the cause is fixed | **Replay.** An admin endpoint moves a `FAILED` event back to `RECEIVED` and writes a new outbox row in one transaction. |
| One client floods the API | **Per-client rate limiting** with atomic Redis counters (fixed window, keys expire automatically). Over the limit returns `429`. |
| The database goes down | **Intake buffer.** If MySQL is unreachable, the API stores the event in a Redis stream and answers `202 Accepted`. A background drainer files buffered events into MySQL once it is back, using the same duplicate-safe path. |

## Architecture

```mermaid
flowchart LR
    C[Client] -->|POST /events| RL[Rate limiter - Redis counters]
    RL --> API[API]
    API -->|one transaction| DB[(MySQL: events + outbox)]
    API -.->|MySQL down, 202| BUF[(Redis intake buffer)]
    BUF -.->|drainer| DB
    DB --> RELAY[Outbox relay]
    RELAY --> S[(Redis Stream: events-stream)]
    S --> W[Worker - consumer group]
    W -->|PROCESSED| DB
    W -->|after 3 failures| DL[(events-dead)]
    DL -.->|admin replay| DB
```

## Running it

Prerequisites: Java 17, Docker.

```powershell
# 1. Start MySQL (host port 3307) and Redis (6379)
docker compose up -d

# 2. Start the app (port 8080)
.\mvnw.cmd spring-boot:run          # macOS/Linux: ./mvnw spring-boot:run
```

Send an event (PowerShell):

```powershell
$body = @{ eventId = "evt-001"; type = "ORDER_PLACED"; payload = '{"orderId":1}' } | ConvertTo-Json
Invoke-WebRequest -UseBasicParsing -Method Post -Uri http://localhost:8080/events `
  -ContentType "application/json" -Body $body
```

## API

| Method and path | Purpose | Responses |
|---|---|---|
| `POST /events` | Submit an event | `201` new, `200` duplicate, `202` buffered (database down), `400` invalid, `429` rate limited |
| `GET /events/{eventId}` | Read an event's status | `200`, `404` |
| `GET /admin/events/failed` | List events that ended up `FAILED` | `200` |
| `POST /admin/events/{eventId}/replay` | Send a `FAILED` event back through processing | `202` replayed, `404` unknown, `409` not failed |
| `GET /health` | MySQL and Redis check | `200` |

Clients are identified by the `X-Client-Id` header (falling back to the caller's IP). The default limit is 5 requests per 10 seconds per client.

**Test hooks.** Event ids starting with `fail-` fail on purpose while the simulated "card machine" is down, so retries, dead-lettering and replay can be demonstrated. `POST /admin/simulator/fix` and `POST /admin/simulator/break` flip it. `GET /admin/simulator` shows its state.

## Measured results

All numbers come from my own runs on a single laptop. The app, MySQL, Redis and the k6 load generator all shared the same machine, so treat them as indicative, not as production benchmarks.

**Load test:** 50 requests/s for 30 s (about 1,500 events), each from a different client id so the rate limiter did not interfere.

| Metric | Result |
|---|---|
| Errors | 0% (all `201`) |
| Response time | p95 between 53 ms and 73 ms across two runs, average 32 to 44 ms |

**Worker throughput.** The first version read 10 messages per second and processed about 8 events/s, so a 1,500-event burst took about 150 seconds to clear. After raising the batch size to 100 and polling every 200 ms, it processed roughly 30 to 40 events/s. In a rerun, the backlog peaked at about 370 events and was fully cleared about 12 seconds after the load stopped. Every test event reached `PROCESSED`.

**Database outage test:** 20 requests/s for 60 s, with MySQL stopped partway through. The app could not reach the database for about 37 seconds.

| | Without intake buffer | With intake buffer |
|---|---|---|
| Requests sent | 1,201 | 1,201 |
| Failed requests | 292 (24.3%) | **0** |
| Events in MySQL afterwards | 909 | **1,201, all `PROCESSED`** |

During the outage, responses took about 2 seconds, because each request first waits for the 2-second database connection timeout before falling back to the buffer.

**Other behaviours checked by hand:**
- Crash safety: with the transaction removed on purpose, an event was saved without its outbox row (the lost-order bug). With the transaction in place, a forced failure rolled back both rows.
- A message that always fails was retried 3 times, dead-lettered with its reason, marked `FAILED`, and then replayed successfully after the simulated fault was fixed.
- A 6th request inside the rate-limit window returned `429`, while a different client was unaffected.

## Load testing

Scripts are in `loadtest/`. With Docker (no k6 install needed):

```powershell
docker run --rm -i -v "${PWD}\loadtest:/scripts" `
  -e BASE_URL=http://host.docker.internal:8080 grafana/k6 run /scripts/load.js
```

`load.js` is the throughput test. `outage.js` is the outage test: stop the database with `docker stop events-mysql` while it runs, and start it again with `docker start events-mysql`.

## Limitations

- **Only writes are protected during a database outage.** Reading an event fails while MySQL is down.
- **Redis is a single point of failure for buffered events.** If Redis and MySQL are both down at once, accepted events can be lost. Redis runs with an append-only file and a volume so buffered events survive a restart.
- **Ordering across an outage is not guaranteed.** Buffered events may be filed after events that arrived later. Events here are independent, so this is acceptable.
- **The `/admin` endpoints have no authentication.** Fine for local use; a real deployment would protect them.
- **The rate limiter is a fixed window.** A client can send a short burst across a window boundary. A sliding window or token bucket would smooth this.
- **A relay crash can publish a message twice.** The worker's idempotent update absorbs this.
- **Credentials in `docker-compose.yml` and `application.yml` are local development defaults.**
- **Single worker instance.** Several workers could share the consumer group, but each would need a distinct consumer name, which is not configurable yet.
