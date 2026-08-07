# Shared contracts between microservices

Single source of truth for everything that crosses a service boundary. Change here first, then in both services.

## Ports & infrastructure (docker-compose / local dev)

| Component | Host port | Notes |
|---|---|---|
| nginx | 80 | edge reverse proxy in front of the gateway (TLS/rate-limit point) |
| GatewayService | 8080 | Spring Cloud Gateway, internal routing via Consul |
| PatientService | 8081 | `server.port=8081` |
| VisitTrackerService | 8082 | `server.port=8082` |
| DoctorService | 8083 | `server.port=8083` |
| Consul | 8500 | service discovery (dev mode), UI on 8500 |
| PostgreSQL | 5432 | one container, three databases: `patients_db`, `visits_db`, `doctors_db` (created by init script) |
| Redis | 6379 | used by PatientService and DoctorService |
| RabbitMQ | 5672 (mgmt 15672) | user/pass `guest`/`guest` for local dev |

DB credentials for local dev: `clinic` / `clinic`.

## Service discovery (Consul)

All services register in Consul with actuator health checks. Registered service names:
`patient-service`, `visit-tracker-service`, `doctor-service`, `gateway-service`.
Consul location comes from env `CONSUL_HOST` / `CONSUL_PORT` (defaults `localhost` / `8500`).
Tests run with `spring.cloud.consul.enabled=false` unless the test targets discovery itself.

## Gateway routes (GatewayService, port 8080)

| Path | Target (via Consul) |
|---|---|
| `/api/v1/patients/**` | `lb://patient-service` |
| `/api/v1/visits/**` | `lb://visit-tracker-service` |
| `/api/v1/doctors/**` | `lb://doctor-service` |

`/api/v1/performance` is intentionally NOT routed (per-service diagnostics, call each service directly).

## REST contract consumed via OpenFeign

VisitTrackerService → PatientService:

```
GET /api/v1/patients/{id}
200 → patient exists (body: PatientResponse)
404 → patient unknown (structured error body)
```

Feign client name: `patient-service`, resolved through Consul + Spring Cloud LoadBalancer.
Optional direct-URL override via property `clients.patient-service.url` — when set (tests,
WireMock), discovery is bypassed; when empty (default), Consul resolution is used.
Resilience4j instance name: `patientService` (circuit breaker + retry + time limiter).

## RabbitMQ topology

| Item | Value |
|---|---|
| Exchange | `visit.events` (topic, durable) |
| Routing key | `visit.completed` |
| Queue (consumer, PatientService) | `patient-service.visit-completed` (durable) |
| Dead-letter exchange | `visit.events.dlx` |
| Dead-letter queue | `patient-service.visit-completed.dlq` |

Both services declare the topology idempotently on startup (producer declares exchange; consumer declares queue + binding + DLX).

Consumer error handling (PatientService): JSON conversion + validation failures are **fatal**
(no retry, straight to DLQ); transient failures (DB unavailable, etc.) are retried with
exponential backoff (3 attempts) and then republished to the DLQ with `x-exception-message`
and `x-exception-stacktrace` headers.

## Event payload: `visit.completed`

JSON, content type `application/json`:

```json
{
  "eventId": "9c1e2a34-...-uuid",
  "visitId": 123,
  "patientId": 45,
  "completedAt": "2026-08-06T14:30:00Z"
}
```

- `eventId` — UUID, unique per event; consumer uses it for idempotency (processed-event table).
- `completedAt` — ISO-8601 instant in UTC.

## Error body (all services, all 4xx/5xx)

```json
{
  "timestamp": "2026-08-06T14:30:00Z",
  "status": 404,
  "error": "Not Found",
  "message": "Patient 45 not found",
  "path": "/api/v1/patients/45"
}
```

Validation errors (`400`) additionally carry `"fieldErrors": [{"field": "...", "message": "..."}]`.
