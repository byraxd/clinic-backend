# PatientService

Patient registry microservice of the clinic system. Owns the `patient` table in `patients_db`,
serves REST CRUD with pagination and filtering, caches get-by-id in Redis, and consumes
`visit.completed` events from RabbitMQ to keep the denormalized `last_visit_date` current.

## Tech stack

Java 21, Spring Boot 3.5, Spring JDBC (`NamedParameterJdbcTemplate`, hand-written SQL — no JPA),
MapStruct, Lombok, PostgreSQL, Redis, RabbitMQ, Liquibase, Spring AOP, Groovy + Spock tests,
Testcontainers.

## Modules

| Module | Purpose |
|---|---|
| `service` | Spring Boot app + unit and `@WebMvcTest` Spock specs (surefire, `mvn test`) |
| `integration-tests` | Testcontainers DAO + E2E specs incl. RabbitMQ consumer scenarios (failsafe, `mvn verify`, requires Docker) |

The `service` module builds two jars: the plain jar (test-scope dependency of
`integration-tests`) and the runnable boot jar with the `exec` classifier.

## Running

```bash
# full build with all tests (Docker required for the integration-tests module)
mvn verify

# run locally (expects PostgreSQL patients_db, Redis and RabbitMQ on localhost;
# see application.yml env-var overrides: POSTGRES_HOST, REDIS_HOST, RABBITMQ_HOST, ...)
mvn -pl service spring-boot:run

# or via the repo-root docker compose (starts the whole system)
docker compose up --build
```

The service listens on **8081**.

## API examples

```bash
# create (unique email; 409 on conflict)
curl -s -X POST localhost:8081/api/v1/patients \
  -H 'Content-Type: application/json' \
  -d '{"firstName":"Jane","lastName":"Doe","dateOfBirth":"1990-05-01","email":"jane@example.com","phone":"+380501112233"}'

# get by id (404 if missing; cached in Redis for 10 min)
curl -s localhost:8081/api/v1/patients/1

# paginated list with name-substring and email filters (response includes totalElements)
curl -s 'localhost:8081/api/v1/patients?page=0&size=20&name=do&email=jane@example.com'

# update / delete
curl -s -X PUT localhost:8081/api/v1/patients/1 \
  -H 'Content-Type: application/json' \
  -d '{"firstName":"Janet","lastName":"Doe","dateOfBirth":"1990-05-01","email":"jane@example.com","phone":"+380501112233"}'
curl -s -X DELETE localhost:8081/api/v1/patients/1 -i

# AOP timing stats (per-method count / total / avg / max ms) and reset
curl -s localhost:8081/api/v1/performance
curl -s -X DELETE localhost:8081/api/v1/performance -i
```

Errors use the shared structured body (see `CONTRACTS.md`): `timestamp`, `status`, `error`,
`message`, `path`, plus `fieldErrors` for validation failures.

## Design notes

### Cache strategy (Redis)

Cache-aside on `GET /patients/{id}` via Spring Cache: `@Cacheable` on the service method,
TTL 10 minutes (configurable, `app.cache.patient-ttl`), values serialized as JSON.
`@CacheEvict` on update, delete and on applying a `visit.completed` event — anything that
mutates a patient invalidates its entry, the next read repopulates. List queries are not
cached: filter/pagination combinations fragment the keyspace and invalidation would be
imprecise; correctness of the list matters more than shaving one indexed query.

### Consumer idempotency (`visit.completed`)

Idempotency is enforced in the database, not in the listener:
`INSERT INTO processed_event (event_id) ... ON CONFLICT DO NOTHING` inside the same
transaction as the `last_visit_date` update. Exactly one delivery of a given `eventId` claims
the row (update-count 1) and applies the update; every redelivery gets update-count 0 and is
a no-op. A crash after claiming rolls back both statements, so a later redelivery retries
cleanly — the event is applied at most once, and duplicates survive consumer restarts
harmlessly. Additionally the update uses `GREATEST(COALESCE(last_visit_date, :d), :d)`, so an
out-of-order older event can never move the date backwards.

### Consumer error handling: fatal vs transient

JSON is converted by a container-level `Jackson2JsonMessageConverter` and the payload is
bean-validated (`@Valid @Payload`, `@NotNull` on every event field) — no manual
`ObjectMapper` or ack code in the listener.

- **Fatal** (message can never succeed): conversion failures, validation failures,
  `IllegalArgumentException`. A custom cause-inspecting retry policy classifies them
  non-retryable, so they go straight to the DLQ on the first attempt — no retries. A
  custom `FatalExceptionStrategy` on `ConditionalRejectingErrorHandler` backs this up for
  anything escaping the retry advice.
- **Transient** (may succeed later — DB down, unknown patient not yet replicated, generic
  runtime errors): stateless retry interceptor, 3 attempts, exponential backoff 500ms → x2 →
  capped at 5s, then `RepublishMessageRecoverer` republishes to the DLX.

Republished messages carry `x-exception-message` / `x-exception-stacktrace` headers for
diagnosis. `default-requeue-rejected: false` guarantees nothing poison-loops back onto the
queue.

### Dead-letter queue

The consumer queue `patient-service.visit-completed` is declared with
`x-dead-letter-exchange: visit.events.dlx`; the DLQ `patient-service.visit-completed.dlq` is
bound to that exchange with `#`, which catches both broker-side dead-lettering (original
routing key) and the recoverer's `error.`-prefixed republish routing key.

### Service discovery (Consul)

Registers in Consul as `patient-service` with the actuator health check
(`spring-cloud-starter-consul-discovery` + actuator; Consul location from
`CONSUL_HOST`/`CONSUL_PORT`, defaults `localhost:8500`). All tests run with
`spring.cloud.consul.enabled=false` (per CONTRACTS.md) so no Consul container is needed;
discovery is exercised at the system level via docker-compose.

### Query design

Fixed, documented query count: list = exactly 2 queries (count + page) sharing one
WHERE-builder method so a page and its total can never disagree; get/update/delete = 1 query
each (`RETURNING` avoids a re-read after update). A single-statement `COUNT(*) OVER()`
variant was considered; the two-query form was kept for readability at registry scale — the
shared WHERE builder is the load-bearing part. The name filter is a case-insensitive
substring (`ILIKE '%…%'`, wildcards in user input escaped), which cannot use an index by
design; the email filter is an exact match served by the unique index.

### AOP instrumentation

A `@Around` timing aspect covers controller, service-impl and DAO methods: per-call DEBUG
log, WARN above `app.aop.slow-call-threshold-ms` (default 500), and aggregation into a
thread-safe in-memory registry exposed at `GET /api/v1/performance` (reset via `DELETE`).
The performance endpoint's own beans are excluded from timing so reading stats does not
pollute them. An `@AfterThrowing` aspect logs every exception escaping the service boundary
with a truncated argument summary, keeping business classes free of timing/logging noise.
