# Clinic Backend — Architecture

Microservice platform for clinic management: patients, doctors, and visit scheduling.
Four Spring Boot services behind an nginx + Spring Cloud Gateway edge, discovering each
other through Consul, with PostgreSQL per service, Redis caching, and RabbitMQ messaging.

## System overview

![Clinic Backend architecture](architecture.svg)

Every service registers in Consul with an actuator health check; the gateway resolves
`lb://<service>` route URIs through Consul + Spring Cloud LoadBalancer. `/api/v1/performance`
is deliberately **not** routed — per-service diagnostics are called directly.

## Service anatomy

All services follow the same layered Maven multi-module layout:

![Service anatomy](service-anatomy.svg)

| Service | Owns | Extras |
|---|---|---|
| PatientService | `patients_db`: patient, processed_event | Redis cache-aside on get-by-id · consumes `visit.completed` |
| VisitTrackerService | `visits_db`: visit, outbox_event | Feign→PatientService with circuit breaker/retry/time limiter · transactional outbox publisher |
| DoctorService | `doctors_db`: doctor | Redis cache-aside on get-by-id |
| GatewayService | — (stateless) | route table, contract error bodies (404 no route, 503 downstream down) |

**Database-per-service**: one PostgreSQL container, three isolated databases; no service
ever reads another's tables — cross-service data flows only through REST or events.

## Synchronous flow — creating a visit

![Visit booking — synchronous flow](flow-visit-booking.svg)

Booking races are prevented at the database level — concurrent requests for the same
window produce exactly one `201`, the rest `409` (proven by a CountDownLatch race test).

## Asynchronous flow — visit completed

![visit.completed — asynchronous flow](flow-visit-completed.svg)

Failure handling on the consumer side:

![Consumer failure handling](flow-consumer-failures.svg)

- **Transactional outbox** guarantees no event is lost between DB commit and broker publish.
- **processed_event table** gives exactly-once semantics on the consumer.
- Dead letters land on `patient-service.visit-completed.dlq` via `visit.events.dlx`
  with `x-exception-*` headers for diagnosis.

## Shared contracts

Everything crossing a service boundary lives in `CONTRACTS.md` (single source of truth):
ports, Consul names, gateway routes, the Feign contract, messaging topology, and the
uniform error body every service returns:

```json
{ "timestamp": "...", "status": 409, "error": "Conflict", "message": "...", "path": "...", "fieldErrors": [] }
```

## Testing strategy

Testing pyramid, enforced per service (all Spock/Groovy, classes end in `Spec`):

```mermaid
flowchart TB
    e2e["e2e specs — full HTTP → DB/broker round trips,<br/>races, cache behavior, circuit breaker"] --> svc
    svc["service-layer specs — service interface against real DB"] --> slice
    slice["@WebMvcTest slices — status codes, binding, JSON shape"] --> unit
    unit["unit specs — Mockito/Spock, no Spring context"]
```

- `service/src/test` → unit + slice tests (`mvn test`, no Docker)
- `integration-tests/` → DAO/service/e2e/messaging/client specs on **Testcontainers**
  (`mvn verify`, real PostgreSQL/Redis/RabbitMQ; WireMock stands in for downstream services)
- Container wiring: one `XxxContainerInitializer` per store in `it.config`,
  imported by each service's `BaseSpecification`
- ~360 tests across the four services

## Build & CI

- **Monorepo** with a root aggregator `pom.xml` — `mvn verify` builds all four services.
- GitHub Actions (`.github/workflows/ci.yml`), staged:
  1. `unit-tests` — 4 parallel matrix jobs, surefire only, fast signal
  2. `integration-tests` — gated on units, 4 parallel matrix jobs, Testcontainers
  3. `docker-images` — `main` only, `docker compose build` validates every Dockerfile
- Local dev: `docker compose up --build` starts the full platform
  (nginx → gateway → services + Consul/PostgreSQL/Redis/RabbitMQ).

## Known gaps / roadmap

1. Visits reference doctors by free-text `doctor_name` — should be `doctorId` validated
   via DoctorService, with the overlap check scoped per doctor as well as per patient.
2. No authentication/authorization (JWT at the gateway is the natural first step).
3. No cross-service referential integrity on patient/doctor deletion.
4. Hand-rolled performance stats could be replaced by Micrometer + tracing.
5. Outbox table grows unbounded; relay is single-instance only (no `SKIP LOCKED`).
