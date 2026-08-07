# VisitTrackerService

Visit scheduling microservice of the clinic system. Manages patient visits (create, status
transitions, listing), validates patients against PatientService over OpenFeign with Resilience4j,
and publishes `visit.completed` events to RabbitMQ through a transactional outbox.

## Tech stack

Java 21, Spring Boot 3.5, Spring JDBC (`NamedParameterJdbcTemplate`, hand-written SQL — no JPA),
MapStruct, Lombok, PostgreSQL (`visits_db`), Liquibase, OpenFeign + Resilience4j, Consul service
discovery + Spring Cloud LoadBalancer, RabbitMQ,
Spring AOP (timing + exception-logging aspects), Groovy + Spock tests (Testcontainers, WireMock,
Awaitility), Maven, Docker.

## Modules

| Module | Purpose |
|---|---|
| `service` | Spring Boot app + unit and `@WebMvcTest` Spock specs (surefire, `mvn test`) |
| `integration-tests` | DAO + E2E Spock `*Spec` specs against real PostgreSQL/RabbitMQ via Testcontainers, PatientService stubbed with WireMock (failsafe, `mvn verify`, requires Docker) |

`service` builds a plain jar (test-scope dependency of `integration-tests`) plus a runnable
`*-exec.jar` (spring-boot-maven-plugin classifier).

## Running

Local (needs PostgreSQL `visits_db` with `clinic`/`clinic`, RabbitMQ on `localhost`):

```bash
mvn -pl service spring-boot:run
```

Full system from the repo root: `docker compose up` (see root `docker-compose.yml`). All
connection settings are env-overridable: `POSTGRES_HOST/PORT/DB/USER/PASSWORD`,
`RABBITMQ_HOST/PORT/USER/PASSWORD`, `PATIENT_SERVICE_URL`.

Build & test (Docker required for the integration tests):

```bash
mvn verify
```

## API examples

```bash
# create a visit (validates the patient via PatientService; 422 if unknown, 409 on overlap)
curl -i -X POST http://localhost:8082/api/v1/visits \
  -H 'Content-Type: application/json' \
  -d '{"patientId":45,"doctorName":"Dr. House","startTime":"2026-09-01T12:00:00+02:00","endTime":"2026-09-01T12:30:00+02:00","reason":"checkup"}'

# transition status (SCHEDULED -> COMPLETED | CANCELLED only; otherwise 409).
# COMPLETED publishes the visit.completed event
curl -i -X PATCH http://localhost:8082/api/v1/visits/1/status \
  -H 'Content-Type: application/json' -d '{"status":"COMPLETED"}'

# get by id (404 if missing)
curl -i http://localhost:8082/api/v1/visits/1

# list with pagination + filters
curl -i 'http://localhost:8082/api/v1/visits?page=0&size=20&patientId=45&status=SCHEDULED&from=2026-09-01T00:00:00Z&to=2026-09-30T00:00:00Z'

# per-method timing stats collected by the AOP timing aspect / reset them
curl -i http://localhost:8082/api/v1/performance
curl -i -X DELETE http://localhost:8082/api/v1/performance
```

All timestamps are stored in UTC; the API accepts ISO-8601 with any offset and always renders
UTC (`...Z`). Errors use the shared structured body (`timestamp`, `status`, `error`, `message`,
`path`, plus `fieldErrors` for validation failures) — see `CONTRACTS.md`.

## Design notes

### Overlap locking strategy

Creating a visit must never allow two overlapping bookings for one patient, even under
concurrency. Inside a single transaction the service:

1. takes `SELECT pg_advisory_xact_lock(:patientId)` — a transaction-scoped advisory lock keyed
   by patient id;
2. runs the overlap check `... WHERE patient_id = :p AND status <> 'CANCELLED' AND
   start_time < :end AND end_time > :start FOR UPDATE` (half-open interval: adjacent visits do
   not overlap);
3. inserts the row.

`SELECT ... FOR UPDATE` alone locks *existing* candidate rows but cannot fence the phantom case
where the patient has no visits yet (there is nothing to lock, so two inserts both see an empty
result). The advisory lock closes that window by serializing all bookings per patient; the row
locks additionally protect against interleaving with status updates. Rejected alternative: an
exclusion constraint (`EXCLUDE USING gist`) would enforce this in the schema but needs
`btree_gist` and turns the business rule into a constraint-violation mapping exercise; the
explicit lock keeps the rule visible and testable. The race is proven end-to-end by
`OverlapRaceSpec` (N simultaneous bookings → exactly one `201`, N−1 `409`, one row).

### Outbox vs publish-after-commit

Chosen: **transactional outbox**. The `visit.completed` event row is written to `outbox_event`
in the same transaction as the status update, so the event exists if and only if the transition
committed. A scheduled relay (`OutboxRelay`, every `outbox.relay.delay-ms`) drains unpublished
rows with `FOR UPDATE SKIP LOCKED` (safe under multiple instances), publishes to the durable
topic exchange `visit.events` with routing key `visit.completed`, and marks them published.

Trade-offs vs publish-after-commit: publish-after-commit is simpler and lower-latency but can
*lose* events (crash between commit and publish) and can *misorder* under retries; the outbox
guarantees no loss at the cost of one extra table, a polling delay (≤1 s by default) and
at-least-once delivery — a crash between publish and mark-published re-publishes the event, so
consumers deduplicate by `eventId` (which is why the payload carries one). `completedAt` carries
the visit's end time (the event contract carries visit id, patient id and end time) as a UTC instant.

### Service discovery (Consul) and the direct-URL override

The service registers itself in Consul as `visit-tracker-service` (env `CONSUL_HOST`/`CONSUL_PORT`,
defaults `localhost`/`8500`) with the actuator health check (`/actuator/health`, 10 s interval).
The Feign client is declared as `@FeignClient(name = "patient-service",
url = "${clients.patient-service.url:}")`: with the property **empty (the default)** the empty
`url` falls back to name-based resolution through Consul + Spring Cloud LoadBalancer; with the
property **set** Feign targets that URL directly and discovery is bypassed. The override exists
so tests (and local debugging) can point the client at WireMock or a fixed instance without a
Consul agent — all tests run with `spring.cloud.consul.enabled=false` and the ITs inject the
WireMock URL through this property. Resilience4j decorates the call identically in both modes:
when no instance is resolvable (Consul empty or downstream dead) the call fails inside the
retry/breaker/time-limiter chain and surfaces as a fast `503`.

### Resilience settings (Feign → PatientService, instance `patientService`)

- **Time limiter** 2 s (+ Feign connect/read timeouts 1 s / 2 s) — no hanging requests;
- **Retry** 3 attempts, 200 ms wait — smooths transient blips; a downstream 404 is a business
  answer (mapped to `422`), never retried and never counted as a breaker failure;
- **Circuit breaker** count-based window 10, min 4 calls, opens at 50 % failures, half-open
  after 10 s — while open, creation fails fast with `503` and a clear error body without
  touching the downstream (verified by `CircuitBreakerSpec`).

The remote existence check runs *before* the booking transaction so a slow PatientService never
holds DB connections or locks.

### Query-count design

Visit list = exactly 2 queries (count + page) sharing **one WHERE-builder method**, so the total
and the page can never disagree; the page query is skipped entirely when the count is 0. A single-query `COUNT(*) OVER()` variant was
considered — one round-trip, filters evaluated once — but at this scale two `EXPLAIN`-able
queries are simpler; revisit if round-trip latency is ever measured to matter.

### AOP instrumentation

`TimingAspect` (`@Around` over controller / service-impl / DAO layers) logs per-call timings
(DEBUG, WARN above `performance.slow-call-threshold-ms`) and aggregates count/total/avg/max per
method into a thread-safe in-memory registry exposed at `GET /api/v1/performance`
(`DELETE` resets). `ExceptionLoggingAspect` logs every exception escaping the service boundary
with a truncated argument summary. Business classes contain no timing or logging boilerplate;
the performance endpoints themselves are excluded from instrumentation.
