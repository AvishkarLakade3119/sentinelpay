# Load test (24 December 2026)

700 payments, 10 virtual users, 100 accounts, k6 1.3.0.
Laptop with about 7 GB RAM and 12 logical processors, Docker Desktop, k6 on the same machine.

- Payment phase: 13.9 s, about 50 payments per second
- Payment latency: median 144 ms, p95 492 ms, max 1.73 s
- 700 completed, 0 HTTP errors

Limits: a single short run with small, low-risk payments. Blocked and review paths were not
load tested. These are not production capacity figures.
