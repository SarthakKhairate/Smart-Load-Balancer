# Design decisions

## 1. Keep the pool in memory; use the DB only for configuration
**Context:** the first version queried the DB for healthy servers and wrote a log row synchronously on every request.
**Decision:** publish an immutable snapshot of the pool; log through a bounded queue with a batch writer; drop (and count) logs when the queue is full.
**Consequences:** no DB latency on the hot path and traffic survives a slow DB; a crash can lose up to ~1 s of log entries.

## 2. Retry only idempotent requests that failed before reaching the server
**Context:** blindly retrying can duplicate side effects (e.g. two payments).
**Decision:** fail over to another backend only on connection failure, only for GET/HEAD/OPTIONS, capped by a retry budget (~20% of traffic).
**Consequences:** a POST or a mid-request failure returns 502 instead of being silently re-sent; retry storms against a failing pool are avoided.

## 3. Virtual threads instead of a reactive stack
**Decision:** Spring MVC with Java 21 virtual threads and the JDK `HttpClient`.
**Consequences:** simple blocking code that scales for I/O-bound proxying; WebFlux/Netty would give finer control (and WebSocket support) at the cost of complexity.

## 4. Rendezvous hashing for "consistent-hash"
**Decision:** highest-random-weight hashing of (client IP, backend URL).
**Consequences:** same client -> same backend; removing a backend only remaps that backend's clients; no ring to maintain. Cost is O(N) per request, fine for small pools.

## 5. Health hysteresis plus a circuit breaker
**Decision:** 3 failed probes to mark DOWN, 2 passes to mark UP; separately a per-backend breaker driven by real traffic.
**Consequences:** no flapping, and bad servers are ejected between probes. Probes alone react too slowly (10 s period).

## 6. Stateless JWT for the admin API
**Decision:** HS256 tokens, BCrypt password, per-IP login throttling, CSRF disabled (bearer tokens only, no cookies).
**Consequences:** simple and horizontally friendly; single admin account, no token revocation, secret rotation invalidates all tokens.

## 7. Request-ID correlation instead of full distributed tracing
**Decision:** generate/propagate `X-Request-Id` into logs of both services.
**Consequences:** one request can be followed across services with grep; no spans/timing tree (OpenTelemetry would add that).
