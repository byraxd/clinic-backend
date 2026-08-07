# clinic-backend

Mono-repo for all backend microservices of the Patient Visit Tracker system.
See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) for the architecture overview and
[CONTRACTS.md](CONTRACTS.md) for everything crossing a service boundary.

## Projects

| Project | Purpose |
|---|---|
| [GatewayService](GatewayService/) | Spring Cloud Gateway: single entry point (8080), routes to services via Consul |
| [PatientService](PatientService/) | Patient registry: CRUD, Redis caching, consumes `visit.completed` events |
| [VisitTrackerService](VisitTrackerService/) | Visit scheduling: overlap-safe booking, Feign call to PatientService, publishes `visit.completed` events |
| [DoctorService](DoctorService/) | Doctor registry: CRUD with specialization filtering, Redis caching |

Each project is a Maven multi-module build with two modules:

- `service` — the Spring Boot application + unit/`@WebMvcTest` tests (surefire, `mvn test`)
- `integration-tests` — Testcontainers DAO + E2E tests (failsafe, `mvn verify`, requires Docker)

## Stack

Java 21 · Spring Boot · Spring JDBC · Spring Cloud (Gateway, Consul discovery, OpenFeign) ·
Resilience4j · MapStruct · Lombok · PostgreSQL · Redis · Liquibase · Maven · RabbitMQ ·
Docker · Groovy + Spock

Build note: use JDK 21 (`export JAVA_HOME=$(/usr/libexec/java_home -v 21)`) — Groovy/Spock
compilation fails on newer JDKs.
