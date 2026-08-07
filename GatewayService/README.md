# GatewayService

Spring Cloud Gateway (reactive) — the single entry point of the clinic system on port **8080**.
Forwards API traffic to the backend services, resolving instances by name through **Consul**
service discovery + Spring Cloud LoadBalancer. Registers itself in Consul as `gateway-service`
with an actuator health check.

Tech: Java 21, Spring Boot 3.5.x, Spring Cloud 2025.0.x (`spring-cloud-starter-gateway-server-webflux`,
`spring-cloud-starter-consul-discovery`), Lombok, Maven multi-module, Groovy + Spock tests.

## Modules

| Module | Purpose |
|---|---|
| `service` | The gateway application + route-configuration Spock specs (surefire, `mvn test`) |
| `integration-tests` | Routing E2E tests against a WireMock downstream (failsafe, `mvn verify`) |

## Routes

| Path | Target (via Consul) |
|---|---|
| `/api/v1/patients/**` | `lb://patient-service` |
| `/api/v1/visits/**` | `lb://visit-tracker-service` |

`/api/v1/performance` is intentionally **not** routed — it is a per-service diagnostics
endpoint; call each service directly (8081/8082) when you need it.

## Running

Whole system (from the repo root):

```bash
docker compose up --build
```

Locally (needs a Consul agent on `localhost:8500`, or set `CONSUL_HOST`/`CONSUL_PORT`):

```bash
export JAVA_HOME=$(/usr/libexec/java_home -v 21)
mvn -pl service -am package -DskipTests
java -jar service/target/gateway-service-1.0.0-exec.jar
```

Tests (Docker not required for this project's suite):

```bash
export JAVA_HOME=$(/usr/libexec/java_home -v 21)
mvn verify
```

## Examples (through the gateway)

```bash
# create a patient (routed to patient-service)
curl -s -X POST http://localhost:8080/api/v1/patients \
  -H 'Content-Type: application/json' \
  -d '{"firstName":"John","lastName":"Doe","dateOfBirth":"1990-04-12","email":"john.doe@example.com","phone":"+380501234567"}'

# fetch a patient
curl -s http://localhost:8080/api/v1/patients/1

# create a visit (routed to visit-tracker-service)
curl -s -X POST http://localhost:8080/api/v1/visits \
  -H 'Content-Type: application/json' \
  -d '{"patientId":1,"doctorName":"Greg House","startTime":"2026-08-10T10:00:00+03:00","endTime":"2026-08-10T10:30:00+03:00","reason":"checkup"}'

# list visits
curl -s 'http://localhost:8080/api/v1/visits?patientId=1&page=0&size=20'

# gateway health
curl -s http://localhost:8080/actuator/health
```

## Error responses produced by the gateway

The gateway renders its own errors in the shared error-body shape from `CONTRACTS.md`
(via a custom reactive `ErrorAttributes`):

| Case | Status | Body |
|---|---|---|
| No route matches the path (e.g. `/api/v1/performance`, typos) | 404 | `{"timestamp","status":404,"error":"Not Found","message":"No route matches path ...","path"}` |
| Route matched but no healthy instance in Consul / connection refused | 503 | `{"timestamp","status":503,"error":"Service Unavailable","message":"...","path"}` |

Downstream 4xx/5xx responses (which already follow the contract) pass through **unchanged** —
the gateway never rewrites a response the backend produced.

## Design notes

- **Explicit routes, discovery locator disabled.** Spring Cloud Gateway can auto-create a route
  for every service registered in Consul (`discovery.locator`). That is deliberately off:
  auto-routing would expose everything a service publishes — including per-service diagnostics
  like `/api/v1/performance` and actuator endpoints — through the public entry point.
  With explicit routes the gateway's surface is exactly the two path prefixes in the contract,
  and adding a new public API is a conscious, reviewable config change.
- **Why `/api/v1/performance` is not routed:** both backends expose it under the same path, so a
  gateway route would be ambiguous (which service's stats?), and it is operator tooling, not
  public API. Per `CONTRACTS.md`, it stays per-service (ports 8081/8082).
- **Property namespace:** Spring Cloud 2025.0 renamed the gateway modules; the reactive server
  starter is `spring-cloud-starter-gateway-server-webflux` and routes live under
  `spring.cloud.gateway.server.webflux.routes` (the legacy `spring.cloud.gateway.routes` prefix
  is deprecated in this release train).
- **Thin by design:** no database, no messaging, no Redis, no business logic — routing,
  discovery, health, and contract-shaped error rendering only.
- **Testing:** route configuration is verified in-process against the real `RouteLocator`
  (Consul disabled); routing behavior is proven end-to-end in `integration-tests` by starting
  the gateway with the two routes redefined to a WireMock downstream (direct `http://` URIs
  replacing `lb://`) and asserting pass-through of status/body plus the gateway's own 404.
  A full Consul-Testcontainer test (registering WireMock in Consul as `patient-service` to
  exercise `lb://` resolution) was considered and skipped: it re-tests Spring Cloud LoadBalancer /
  Consul integration rather than our code, and health-check/registration timing makes it flaky
  in CI. The `lb://` path is covered by the compose stack's happy path instead.
