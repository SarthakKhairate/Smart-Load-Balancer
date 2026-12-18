# Architecture

## Components
```mermaid
flowchart LR
  C[Clients] -->|/lb/**| P
  subgraph LB[lb-service - Spring Boot]
    P[Proxy + rate limiter] --> B[Balancer<br/>6 algorithms]
    B --> CB[Per-backend<br/>circuit breaker]
    H[Health checker] --> POOL[(In-memory pool<br/>immutable snapshot)]
    CB --- POOL
    A[Admin API + JWT] --> POOL
    A --> DB[(H2 / PostgreSQL<br/>servers, request logs)]
    POOL --- DB
    M[Micrometer] --- P
  end
  CB --> S1[backend 1]
  CB --> S2[backend 2]
  CB --> S3[backend N]
  S1 -. heartbeat .-> A
  D[React dashboard] --> A
  PR[Prometheus] -->|/actuator/prometheus| M
  G[Grafana] --> PR
```

## Request path (with failover)
```mermaid
sequenceDiagram
  participant C as Client
  participant LB as lb-service
  participant B1 as Backend 1
  participant B2 as Backend 2
  C->>LB: GET /lb/items
  LB->>LB: rate limit, assign X-Request-Id, pick backend
  LB->>B1: forward request
  B1--xLB: connection refused
  LB->>LB: record failure (breaker + health), retry allowed? (GET + budget)
  LB->>B2: forward request
  B2-->>LB: 200
  LB-->>C: 200 + X-Request-Id
```
A POST, or any failure after the connection was made (timeout, reset), is **not** retried: the client gets 502.

## Circuit breaker (per backend)
```mermaid
stateDiagram-v2
  [*] --> Closed
  Closed --> Open: N consecutive failures
  Open --> HalfOpen: cooldown elapsed
  HalfOpen --> Closed: single trial succeeds
  HalfOpen --> Open: trial fails
```
Failures = connect errors, I/O errors, timeouts and HTTP 5xx. Separately, the health checker marks a server DOWN after 3 failed probes and UP after 2 passes.

## Data and state
- **DB (source of truth for configuration):** registered servers (url, weight, draining) and request logs (async batch writes, 7-day retention).
- **Memory (hot path):** an immutable list of `Backend` objects (health, circuit, in-flight, EWMA latency). The request path never queries the database.
- **Self-registered backends** live only in memory and expire 30 s after the last heartbeat.
