# Interview Q&A for this project (answers match the code)

**1. Why is the server pool in memory?** The hot path must not wait on a database. The DB stores configuration; the proxy reads an immutable snapshot that is replaced atomically on change (`PoolManager`).

**2. How is round robin thread-safe?** A shared `AtomicInteger` counter with `Math.floorMod`, so concurrent requests get distinct slots and negative overflow is handled.

**3. Why don't you retry POST requests?** A retry can execute the side effect twice. Only connect failures on GET/HEAD/OPTIONS are retried, and only within a retry budget (~20% of traffic).

**4. How does the circuit breaker work?** Closed -> open after N consecutive failures -> after a cooldown it goes half-open and allows exactly one trial request (a compare-and-set flag) -> success closes it, failure re-opens it.

**5. Why have both health checks and a circuit breaker?** Probes run every 10 s and use hysteresis (3 fails down, 2 passes up) to avoid flapping; the breaker reacts to real traffic within a few requests.

**6. What happens if a backend dies mid-request?** The I/O error is not retried (we can't know if it was processed), the client gets 502, and the failure counts toward the breaker.

**7. Why virtual threads?** The proxy is I/O-bound and blocking; virtual threads give thread-per-request simplicity with high concurrency, without a reactive rewrite. Trade-off: no WebSocket support here.

**8. Why power-of-two-choices?** Picking the better of two random backends gives most of the benefit of least-connections without needing a global view, and avoids herding onto the single least-loaded server.

**9. Rendezvous vs ring consistent hashing?** Rendezvous is simpler (no ring/virtual nodes) and still remaps only the removed backend's clients; it costs O(N) per lookup, fine for small pools.

**10. How is the admin API secured?** JWT (HS256) from a login endpoint, BCrypt-hashed password, per-IP login throttling, stateless sessions. CSRF is disabled because there are no cookies. Backend registration uses a separate shared token.

**11. How do you stop SSRF through "add server"?** URLs are normalised (http/https only, no credentials) and link-local/metadata addresses are blocked; private ranges can be blocked via config.

**12. What if logging is slower than traffic?** A bounded queue drops entries and increments a counter (`lb_logs_dropped`) instead of slowing requests.

**13. What are the limitations?** The load balancer itself is a single point of failure; no TLS termination, WebSockets, sticky sessions, or distributed rate limiting; one admin account; request-ID correlation instead of full tracing.

**14. How would you scale it?** Run several instances behind DNS or a cloud L4 balancer, move the pool/config to shared storage, make rate limiting distributed (e.g. Redis), add TLS and connection pooling tuning.

**15. What did you test and how?** Unit tests for algorithms, breaker, rate limiter and health thresholds; proxy tests against real local HTTP servers (failover, no retry on POST); security tests via MockMvc; k6 load tests for throughput and failure scenarios.
