# Smart Load Balancer

![CI](https://github.com/SarthakKhairate/SMART-LOAD-BALANCER/actions/workflows/ci.yml/badge.svg)

A Layer-7 HTTP load balancer built with **Java 21, Spring Boot, Hibernate/JPA and React**. It routes traffic across a dynamic pool of backend services, detects and ejects failing servers, recovers them automatically, and ships with a secured admin API, a live dashboard and Prometheus/Grafana monitoring.

## Features
- **Routing:** streaming reverse proxy on `/lb/**`; six algorithms switchable at runtime: round-robin, weighted round-robin, least-connections, power-of-two-choices, consistent-hash (rendezvous), latency-aware (EWMA)
- **Resilience:** parallel health checks with hysteresis, per-backend circuit breakers, failover only for idempotent requests that never reached a server, retry budget, per-IP rate limiting, connection draining
- **Dynamic pool:** add/remove servers through the API or dashboard; backends can self-register via heartbeats and expire when silent
- **Security:** JWT-protected admin API, BCrypt password, login throttling, SSRF-aware URL validation, registry token
- **Observability:** Micrometer/Prometheus metrics, provisioned Grafana dashboard, `X-Request-Id` correlated across both services' logs
- **Dashboard:** live charts, algorithm switcher, server controls, failure-injection buttons
- **Engineering:** Flyway migrations, Java 21 virtual threads, async batched request logging, Docker Compose, GitHub Actions CI, k6 load tests

## Architecture
See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) (diagrams) and [docs/DECISIONS.md](docs/DECISIONS.md) (design trade-offs).

| Module | Role |
|---|---|
| `lb-service` | Load balancer, health checks, admin/registry API, metrics (port 8000) |
| `backend-service` | Sample backend with `/hello`, `/health`, failure injection `/chaos`, self-registration |
| `dashboard` | React admin UI (port 3000) |
| `loadtest` | k6 scripts and an algorithm-comparison script |
| `monitoring` | Prometheus and Grafana configuration |

## Quick start (local)
```
cd backend-service && mvn clean package
java -jar target/backend-service-1.0.0.jar --server.port=8080      # also 8081 and 8082, one terminal each
cd lb-service && mvn test && mvn spring-boot:run                   # prints a generated admin password unless you set one
cd dashboard && npm install && npm run dev                         # http://localhost:3000
```
Try it: refresh `http://localhost:8000/lb/hello`, stop a backend, use the dashboard's failure buttons.

Docker: copy `.env.example` to `.env`, set the secrets, then `docker compose up --build` (Grafana on :3001, Prometheus on :9090).
Monitoring against a locally running lb-service: `docker compose -f docker-compose.monitoring.yml up`.

## Admin API (Bearer token from `POST /api/auth/login`)
| Method and path | Purpose |
|---|---|
| `GET/POST /api/servers`, `DELETE /api/servers/{id}` | list, add (with optional weight), remove |
| `PUT /api/servers/{id}/draining` | drain or resume a server |
| `POST /api/servers/{id}/chaos` | failure injection on the sample backend |
| `GET/PUT /api/algorithm` | read or switch the algorithm |
| `GET /api/stats`, `GET /api/logs` | per-backend counters, recent requests |
| `POST /api/registry/heartbeat` | backend self-registration (guarded by `X-Registry-Token`) |
| `GET /actuator/prometheus` | metrics (public by default, see `lb.security.public-metrics`) |

## Configuration (env var -> property)
`LB_SECURITY_ADMINPASSWORD`, `LB_SECURITY_JWTSECRET` (>= 32 chars), `LB_REGISTRY_TOKEN`, `DB_URL/DB_USER/DB_PASS`, `LB_ADMIN_SEEDSERVERS`, plus `lb.health.*`, `lb.resilience.*` (breaker threshold/cooldown, rate limit), `lb.proxy.*` in `application.yml`.

## Testing and benchmarks
`mvn test` (lb-service), `npm test` (dashboard), CI runs both. Load tests: see [docs/BENCHMARKS.md](docs/BENCHMARKS.md) and `loadtest/`.

## Limitations
The load balancer is itself a single instance; no TLS termination, WebSockets or sticky sessions; single admin account; rate limiting is per instance; request-ID correlation rather than full OpenTelemetry tracing.

## License
MIT
