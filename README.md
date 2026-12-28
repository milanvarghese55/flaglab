# FlagLab

FlagLab is a production-style feature flag and A/B experimentation engine. It assigns users to variants with deterministic hashing, evaluates targeting rules in process, ingests exposure and conversion events through a bounded JDBC batch pipeline, and computes experiment results with a pure-Java statistics engine.

![FlagLab live API demo](docs/demo.gif)

*Live local demo: create a targeted flag, raise rollout, evaluate users deterministically, ingest events, and review documented k6 throughput.*

This repository is a backend portfolio project: Java 21, Spring Boot 3, PostgreSQL, Flyway, Testcontainers, and k6.

## Architecture

```mermaid
flowchart LR
    Client[Client / SDK] --> API[REST API]
    API --> Eval[Evaluation Service]
    API --> Admin[Experiment Service]
    API --> Ingest[Event Ingestion]
    Eval --> Cache[(Caffeine cache)]
    Cache --> Engine[Hash + Targeting Engine]
    Admin --> PG[(PostgreSQL)]
    Admin --> Audit[Audit log]
    Ingest --> Buffer[Bounded queues]
    Buffer --> JDBC[JdbcTemplate.batchUpdate]
    JDBC --> PG
    API --> Stats[Statistical Engine]
    Stats --> PG
```

Evaluation is a read path: load a cached experiment snapshot, apply overrides, targeting, rollout, then MurmurHash3 bucketing. Writes go to PostgreSQL. Config changes append an immutable audit row and evict the cache entry.

## Tech stack

| Layer | Choice |
| --- | --- |
| Language / runtime | Java 21 |
| Framework | Spring Boot 3.5 |
| Persistence | PostgreSQL 16, Spring Data JPA, JdbcTemplate |
| Migrations | Flyway |
| Cache | Caffeine |
| API docs | springdoc-openapi / Swagger UI |
| Observability | Spring Boot Actuator |
| Tests | JUnit 5, Testcontainers |
| Load tests | k6 |
| Build | Maven Wrapper (`./mvnw`) |

## Engineering highlights

- **Deterministic bucketing.** MurmurHash3 maps `experimentKey + purpose + salt + userId` into `[0, 10_000)` basis points. The same user always sees the same variant. Rollout uses a separate hash from variant assignment, so raising traffic from 10% to 25% keeps every previously included user.
- **Orthogonal experiments.** Different experiment keys hash independently, so assignment in experiment A does not predict assignment in experiment B.
- **Targeting and overrides.** Attribute rules (`country`, `plan`, `beta`, …) gate eligibility. Per-user overrides win over hashing.
- **Lifecycle and audit.** Experiments move through `DRAFT → RUNNING → PAUSED → CONCLUDED`. Every create, update, transition, and override writes before/after JSON to `audit_log`.
- **Fast evaluation.** Active definitions live in Caffeine. `POST /api/v1/evaluate` and `/evaluate/batch` avoid a database round trip on the hot path.
- **Batched ingestion.** Exposure and conversion APIs enqueue into bounded buffers. A scheduler and size trigger flush with `JdbcTemplate.batchUpdate`. `event_id` uniqueness makes retries idempotent. Remaining events flush on shutdown.
- **Built-in analysis.** Results include conversion rates, absolute/relative lift, a pooled two-proportion z-test, Wilson intervals, a lift confidence interval, and a chi-square sample-ratio mismatch check. `/api/v1/stats/sample-size` sizes a two-arm test from baseline rate, MDE, alpha, and power.

## Quickstart

Requirements: Java 21, Docker.

```bash
docker compose up -d postgres
./mvnw spring-boot:run
```

Optional full stack (API container + Postgres):

```bash
docker compose --profile app up --build
```

Useful URLs:

- Swagger UI: http://localhost:8080/swagger-ui.html
- OpenAPI: http://localhost:8080/v3/api-docs
- Health: http://localhost:8080/actuator/health

### Create, start, and evaluate

```bash
curl -s -X POST localhost:8080/api/v1/experiments \
  -H 'Content-Type: application/json' \
  -H 'X-Actor: demo' \
  -d '{
    "key": "checkout-redesign",
    "name": "Checkout redesign",
    "type": "EXPERIMENT",
    "rolloutPercentage": 100,
    "salt": "v1",
    "variants": [
      {"key": "control", "name": "Control", "weight": 50, "control": true, "payload": {"cta": "Buy"}},
      {"key": "treatment", "name": "Treatment", "weight": 50, "control": false, "payload": {"cta": "Buy now"}}
    ],
    "targetingRules": [
      {"attribute": "country", "operator": "IN", "values": ["US", "CA"]}
    ]
  }'

curl -s -X POST localhost:8080/api/v1/experiments/checkout-redesign/start

curl -s -X POST localhost:8080/api/v1/evaluate \
  -H 'Content-Type: application/json' \
  -d '{"experimentKey":"checkout-redesign","userId":"user-42","attributes":{"country":"US","plan":"pro"}}'
```

`/api/v1/flags` is an alias of `/api/v1/experiments`.

### Ingest events and read results

```bash
curl -s -X POST localhost:8080/api/v1/events/exposures \
  -H 'Content-Type: application/json' \
  -d '{"eventId":"exp-1","experimentKey":"checkout-redesign","userId":"user-42","variantKey":"treatment"}'

curl -s -X POST localhost:8080/api/v1/events/conversions \
  -H 'Content-Type: application/json' \
  -d '{"eventId":"conv-1","experimentKey":"checkout-redesign","userId":"user-42","metricKey":"conversion"}'

curl -s localhost:8080/api/v1/experiments/checkout-redesign/results
curl -s 'localhost:8080/api/v1/stats/sample-size?baselineRate=0.10&mde=0.02&alpha=0.05&power=0.80'
```

Lifecycle endpoints: `POST .../start`, `/pause`, `/resume`, `/conclude`. Overrides: `POST .../overrides`. Audit trail: `GET .../audit`.

## Tests

```bash
./mvnw test      # unit tests: hashing, targeting, statistics
./mvnw verify    # unit tests + Testcontainers integration tests
```

Unit tests cover:

- Bucketing determinism, uniformity over 100k synthetic users (chi-square), rollout monotonicity, and cross-experiment orthogonality
- Targeting operators, overrides, paused flags, and zero rollout
- Two-proportion z-test, two-sided p-values, Wilson intervals, SRM chi-square, and sample size against reference values

Integration tests boot PostgreSQL 16 with Testcontainers and verify Flyway, REST CRUD, evaluation, batched ingestion, `event_id` deduplication, and end-to-end results.

GitHub Actions (`.github/workflows/ci.yml`) runs `./mvnw verify` on `ubuntu-latest`.

## Load tests

Scripts live in `loadtest/`. See `loadtest/README.md`.

Measured on this environment (not a production SLA):

| Item | Value |
| --- | --- |
| Host | Linux 6.12, 4 vCPU Intel Xeon, OpenJDK 21.0.13 |
| App | FlagLab `spring-boot:run` on localhost:8080 |
| Database | PostgreSQL 16 Alpine in Docker Compose |
| k6 | v0.57.0 |

**`loadtest/evaluate.js`** — 20 VUs, 20s, `POST /api/v1/evaluate`

| Metric | Measured |
| --- | --- |
| Requests | 155,539 |
| Throughput | 7,775 req/s |
| Error rate | 0.00% |
| Latency avg / p95 / p99 | 2.46 ms / 4.55 ms / 7.42 ms |

**`loadtest/ingest.js`** — 10 VUs, 20s, exposure + sampled conversion posts

| Metric | Measured |
| --- | --- |
| HTTP requests | 141,211 |
| Throughput | 7,054 req/s |
| Error rate | 0.00% |
| Latency avg / p95 / p99 | 1.33 ms / 2.56 ms / 4.14 ms |

These numbers are from a single local run on the machine above. Re-run the scripts on your hardware before quoting them.

## Project layout

```
src/main/java/dev/flaglab/
  controller/     REST endpoints
  service/        use cases, cache, results
  engine/         hashing, targeting, evaluation, statistics
  ingestion/      bounded buffers and JDBC batch writes
  repository/     Spring Data JPA
  domain/         JPA entities
  dto/            request records
  config/         cache, OpenAPI, ingestion properties
src/main/resources/db/migration/V1__init_schema.sql
```

Deep design notes and interview Q&A: [HOW_IT_WORKS.md](HOW_IT_WORKS.md).
