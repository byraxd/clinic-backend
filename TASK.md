# Test Task — Patient Visit Tracker

A small clinic system built as **two microservices**: `PatientService` (patient registry) and
`VisitTrackerService` (visit scheduling). The goal is to exercise the full stack below in a
realistic inter-service scenario.

## Tech stack (mandatory)

| Concern | Technology |
|---|---|
| Language / runtime | Java 21 |
| Framework | Spring Boot, Spring JDBC (`NamedParameterJdbcTemplate`, hand-written SQL — no JPA) |
| Inter-service calls | OpenFeign + Resilience4j (circuit breaker, retry, timeout) |
| Mapping | MapStruct |
| Boilerplate | Lombok |
| Storage | PostgreSQL; Redis for caching |
| Migrations | Liquibase |
| Build | Maven (multi-module per service: `service` + `integration-tests`) |
| Messaging | RabbitMQ |
| API style | RESTful JSON |
| Containerization | Docker + docker-compose |
| Testing | Groovy + Spock (unit, `@WebMvcTest` slices, Testcontainers integration/E2E) |

## Domain

- **Patient** — id, first/last name, date of birth, email (unique), phone, created/updated timestamps, last visit date (denormalized, updated from events).
- **Visit** — id, patient id, doctor name, start/end time (stored in UTC), status (`SCHEDULED`, `COMPLETED`, `CANCELLED`), reason, created/updated timestamps.

## PatientService — requirements

1. REST CRUD for patients:
   - `POST /api/v1/patients` — create; email must be unique → `409` on conflict.
   - `GET /api/v1/patients/{id}` — `404` if missing.
   - `GET /api/v1/patients` — pagination (`page`, `size`) + optional filters: name substring search, email. Response includes total count.
   - `PUT /api/v1/patients/{id}`, `DELETE /api/v1/patients/{id}`.
2. **Redis caching** on `GET /patients/{id}` (cache-aside, TTL ~10 min); evict/refresh on update and delete.
3. **RabbitMQ consumer**: listens for `visit.completed` events and updates the patient's `last_visit_date`. Must be idempotent (re-delivered events don't corrupt data) and route failures to a dead-letter queue.
4. Liquibase migrations for schema; validation errors return `400` with a structured error body via a global exception handler.

## VisitTrackerService — requirements

1. REST API for visits:
   - `POST /api/v1/visits` — create a visit. Before saving, verify the patient exists by calling PatientService **via OpenFeign**; `422` if the patient is unknown.
   - Reject overlapping visits for the same patient (same time window) → `409`. The overlap check must be race-safe (`SELECT ... FOR UPDATE` or equivalent — document the chosen strategy in the README).
   - `PATCH /api/v1/visits/{id}/status` — status transitions (`SCHEDULED → COMPLETED | CANCELLED` only; anything else → `409`).
   - `GET /api/v1/visits` — pagination + filters: patient id, status, date range.
   - `GET /api/v1/visits/{id}`.
2. **Resilience4j** on the Feign client: circuit breaker + limited retry + timeout. When PatientService is down, visit creation fails fast with `503` and a clear error body (no hanging requests).
3. **RabbitMQ producer**: on transition to `COMPLETED`, publish a `visit.completed` event (visit id, patient id, end time). Publishing must not be lost if it happens — use a transactional outbox **or** publish-after-commit with documented trade-offs.
4. All timestamps stored in UTC; API accepts/returns ISO-8601 with offset.

## GatewayService — requirements

Third project: **Spring Cloud Gateway** as the single entry point (port 8080), same two-module
Maven layout. Routes `/api/v1/patients/**` → `lb://patient-service` and `/api/v1/visits/**` →
`lb://visit-tracker-service`, resolved through **Consul** service discovery. Spock tests for
route configuration + integration test proving routing works.

## Cross-cutting requirements

- **Service discovery (Consul)**: all services register in Consul with actuator health checks;
  the VisitTrackerService Feign client resolves `patient-service` by name via Consul +
  Spring Cloud LoadBalancer (direct-URL property override retained for tests).
- **Consumer resilience (PatientService)**: JSON message conversion via a converter (no manual
  `ObjectMapper` in listeners); fatal errors (bad payload, validation) go straight to the DLQ,
  transient errors (DB down) are retried with backoff and republished to the DLQ with exception
  headers only after retries are exhausted. The timing aspect also covers the `messaging` package.
- **AOP (Spring AOP, both services)**:
  - A timing aspect (`@Around`) over controller, service, and DAO layers that logs each invocation's execution time (DEBUG for normal calls, WARN above a configurable slow-call threshold) — no manual timing code in business classes.
  - The aspect also aggregates per-method statistics in memory (call count, total/avg/max time), exposed via a **performance endpoint**: `GET /api/v1/performance` returns the collected stats as JSON; `DELETE /api/v1/performance` resets them.
  - A logging aspect for exceptions crossing the service boundary (method, args summary, exception) so failures are traceable without try/catch noise.
  - Aspects must be covered by Spock tests (stats accumulate correctly, slow-call warning fires).

- Follow SOLID, DRY, KISS. Layering: `Controller → Service (interface) → Dao (interface)`; DAO implementations named by technology (`PatientDaoJdbc`). MapStruct for entity/DTO mapping.
- Each service is a Maven multi-module project: `service` (app + unit/slice tests, surefire) and `integration-tests` (Testcontainers DAO + E2E tests, failsafe, `mvn verify`).
- `docker-compose.yml` at repo root starting both services + PostgreSQL (one instance per service or separate schemas), Redis, RabbitMQ. Each service has its own `Dockerfile`.
- README per service: run instructions, API examples (curl), and **Design notes** (locking strategy, outbox vs publish-after-commit decision, cache strategy).

## Testing requirements (Groovy + Spock)

- Unit tests for services and mappers (mocked collaborators).
- `@WebMvcTest` slices for controllers (validation, error mapping).
- Integration tests (Testcontainers: PostgreSQL, Redis, RabbitMQ):
  - DAO tests against real PostgreSQL, including the overlap/`FOR UPDATE` race scenario.
  - E2E: create patient → create visit (Feign stubbed or both services' contexts) → complete visit → event consumed → `last_visit_date` updated.
  - Circuit breaker behavior when the downstream is unavailable.

## Acceptance criteria

1. `mvn verify` passes for both projects (Docker required for integration tests).
2. `docker compose up` brings up the whole system; the E2E happy path works via curl.
3. No JPA; all SQL hand-written with named parameters; count + page queries share one WHERE builder.
4. Events survive consumer restarts; duplicate delivery is harmless.
