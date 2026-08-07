# DoctorService

Doctor registry microservice of the clinic system. Owns the `doctor` table in `doctors_db`,
serves REST CRUD with pagination and filtering, and caches get-by-id in Redis.

## Tech stack

Java 21, Spring Boot 3.5, Spring JDBC (`NamedParameterJdbcTemplate`, hand-written SQL — no JPA),
MapStruct, Lombok, PostgreSQL, Redis, Liquibase, Spring AOP, Groovy + Spock tests,
Testcontainers.

## Modules

| Module | Purpose |
|---|---|
| `service` | Spring Boot app + unit and `@WebMvcTest` Spock specs (surefire, `mvn test`) |
| `integration-tests` | Testcontainers DAO + E2E specs (failsafe, `mvn verify`, requires Docker) |

The `service` module builds two jars: the plain jar (test-scope dependency of
`integration-tests`) and the runnable boot jar with the `exec` classifier.

## Running

```bash
# full build with all tests (Docker required for the integration-tests module)
mvn verify

# run locally (expects PostgreSQL doctors_db and Redis on localhost;
# see application.yml env-var overrides: POSTGRES_HOST, REDIS_HOST, ...)
mvn -pl service spring-boot:run

# or via the repo-root docker compose (starts the whole system)
docker compose up --build
```

The service listens on **8083**.

## API examples

```bash
# create (unique email; 409 on conflict)
curl -s -X POST localhost:8083/api/v1/doctors \
  -H 'Content-Type: application/json' \
  -d '{"firstName":"Jane","lastName":"Doe","specialization":"Cardiology","email":"jane@example.com","phone":"+380501112233"}'

# get by id (404 if missing; cached in Redis for 10 min)
curl -s localhost:8083/api/v1/doctors/1

# paginated list with name-substring and specialization filters (response includes totalElements)
curl -s 'localhost:8083/api/v1/doctors?page=0&size=20&name=do&specialization=Cardiology'

# update / delete
curl -s -X PUT localhost:8083/api/v1/doctors/1 \
  -H 'Content-Type: application/json' \
  -d '{"firstName":"Janet","lastName":"Doe","specialization":"Cardiology","email":"jane@example.com","phone":"+380501112233"}'
curl -s -X DELETE localhost:8083/api/v1/doctors/1 -i

# AOP timing stats (per-method count / total / avg / max ms) and reset
curl -s localhost:8083/api/v1/performance
curl -s -X DELETE localhost:8083/api/v1/performance -i
```

Errors use the shared structured body (see `CONTRACTS.md`): `timestamp`, `status`, `error`,
`message`, `path`, plus `fieldErrors` for validation failures.

## Design notes

### Cache strategy (Redis)

Cache-aside on `GET /doctors/{id}` via Spring Cache: `@Cacheable` on the service method,
TTL 10 minutes (configurable, `app.cache.doctor-ttl`), values serialized as JSON.
`@CacheEvict` on update and delete — anything that mutates a doctor invalidates its entry,
the next read repopulates. List queries are not cached: filter/pagination combinations
fragment the keyspace and invalidation would be imprecise; correctness of the list matters
more than shaving one indexed query.

### Service discovery (Consul)

Registers in Consul as `doctor-service` with the actuator health check
(`spring-cloud-starter-consul-discovery` + actuator; Consul location from
`CONSUL_HOST`/`CONSUL_PORT`, defaults `localhost:8500`). All tests run with
`spring.cloud.consul.enabled=false` (per CONTRACTS.md) so no Consul container is needed;
discovery is exercised at the system level via docker-compose.

### Query design

Fixed, documented query count: list = exactly 2 queries (count + page) sharing one
WHERE-builder method so a page and its total can never disagree; get/update/delete = 1 query
each (`RETURNING` avoids a re-read after update). The name filter is a case-insensitive
substring (`ILIKE '%…%'`, wildcards in user input escaped), which cannot use an index by
design; the specialization filter is an exact match.

### AOP instrumentation

A `@Around` timing aspect covers controller, service-impl and DAO methods: per-call DEBUG
log, WARN above `app.aop.slow-call-threshold-ms` (default 500), and aggregation into a
thread-safe in-memory registry exposed at `GET /api/v1/performance` (reset via `DELETE`).
The performance endpoint's own beans are excluded from timing so reading stats does not
pollute them. An `@AfterThrowing` aspect logs every exception escaping the service boundary
with a truncated argument summary, keeping business classes free of timing/logging noise.
