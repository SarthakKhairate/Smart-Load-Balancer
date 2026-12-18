# Benchmarks

> Fill this in with YOUR OWN measured results. Do not copy numbers from anywhere else.

## Environment
- CPU / RAM / OS: _TBD_
- Java version, 3 backends on localhost, lb-service started with `mvn spring-boot:run` (or the packaged jar)
- k6 version: _TBD_ · date: _TBD_

## How to run
```
k6 run -e VUS=50 -e DURATION=30s loadtest/steady.js                    # steady load
k6 run loadtest/spike.js                                               # 10 -> 300 users spike
k6 run -e ADMIN_PASSWORD=... loadtest/failure.js                       # automatic backend failure at 15s
.\loadtest\compare.ps1 -Password "..."                                 # algorithm comparison, one slow backend
```
Failover with a real crash: run `steady.js` with `DURATION=60s` and close one backend window at ~20 s.

## Results
| Scenario | req/s | p50 ms | p95 ms | p99 ms | failed % | notes |
|---|---|---|---|---|---|---|
| steady, 50 VUs | _TBD_ | _TBD_ | _TBD_ | _TBD_ | _TBD_ | |
| spike to 300 VUs | _TBD_ | _TBD_ | _TBD_ | _TBD_ | _TBD_ | |
| backend killed mid-test | _TBD_ | _TBD_ | _TBD_ | _TBD_ | _TBD_ | |

## Algorithm comparison (one backend +300 ms)
Paste `loadtest/results/comparison.md` here. `consistent-hash` is excluded by default: k6 runs from a single IP, so it correctly sends everything to one backend.

## Caveats
Everything runs on one machine, so the load generator, load balancer and backends compete for CPU. Results show relative behaviour, not production capacity.
