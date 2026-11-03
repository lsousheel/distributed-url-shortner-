# Actual verification results

Date: **November 3, 2026**. These are functional checks, not throughput benchmarks.

Environment: Windows x64; portable Eclipse Temurin Java 21.0.13, Maven 3.9.11, Node 24.15.0; real PostgreSQL 17.11 from EnterpriseDB Windows binaries; real Redis 8.10.3 from the community `redis-windows/redis-windows` Cygwin build. PostgreSQL and Redis listened only on loopback, ports 55432 and 56379. Native tooling/data are ignored in `.tools/` and `.local/`; they are not deployment dependencies. Redis's native Windows build is not the official Linux container used in CI.

| Check | Actual result |
|---|---|
| Frontend TypeScript + Vite production build | Passed |
| Frontend Vitest tests | 4 passed |
| Backend unit tests | 27 passed |
| Real PostgreSQL/Redis integration suite in explicit native mode | 9 passed |
| Real PostgreSQL/Redis Testcontainers suite after Docker installation | 9 passed; 27 backend unit tests also passed |
| Production Docker build and single-instance Compose startup | Passed; application, PostgreSQL and Redis healthy; runtime UID 100 (non-root) |
| Browser smoke tests against the production container | 2 passed: desktop and mobile |
| Nginx distributed Compose demonstration | Both app containers resolved the same mapping; shared quota enforced despite forged forwarding headers; 10 redirects succeeded with app-a stopped, then recovery passed |
| Packaged Spring Boot JAR with React assets | Built successfully |
| Playwright creation → redirect → real destination | 2 passed, desktop 1440×1000 and mobile 390×844 |
| Visual layout | Desktop and mobile full-page screenshots inspected; spacing/readability refined |
| Cross-instance persistence | Link created through port 8080 redirected correctly through 8081 |
| Shared limits across two real Java instances | 21 sequential alternating requests: 20 × 201, 1 × 429 |
| Real Redis connection failure | Separate app using an unused Redis port: existing uncached link returned 302 via PostgreSQL; creation returned 503 |
| npm audit | Zero reported vulnerabilities at verification time |
| Source secret/placeholder scan | No private credential patterns or invented performance claims found; `.env.example` contains local-only sample values |
| Docker image tag availability | Selected image tags checked against the Docker registry |
| Render Blueprint schema | `render.yaml` passed validation against Render's official draft-2020-12 schema (unused maintenance-mode URI format was ignored by the validator) |

Backend coverage includes validation (schemes, hosts, credentials, URL length, expiration), persistence, redirect Location/no-store, unknown/expired mappings, expiration on live cache entries, cache hit/miss/TTL behavior, fallback saturation, cache failure cooldown, collision retry after a **real unique constraint violation**, atomic shared quota/reset, 429 Retry-After, malformed and oversized bodies, and trusted-proxy handling. Frontend tests cover relative API submission/success, custom-expiration validation, rate-limit messages and simulation switching. Browser tests use the actual Java application and data services, with no network mocks.

Native integration command used:

```sh
mvn -f backend/pom.xml verify -Dlinklens.nativeIntegration=true
```

This opt-in expects a dedicated `linklens_test` PostgreSQL database on localhost:55432 and Redis database 1 on localhost:56379. **It clears the test mapping table and Redis database 1 before each test. Never point it at user or production data.** Default `mvn verify` uses disposable Testcontainers instead. Test reports are under `backend/target/surefire-reports/` and `backend/target/failsafe-reports/`; browser screenshots/traces are under `frontend/test-results/`.

## Unverified / blocked

- **GitHub Actions**: workflow written, not run on GitHub because no remote repository/account was configured.
- **Managed TLS/provider deployment**: Render Free deployed with Neon PostgreSQL 17 and Upstash Free over verified TLS. Public health, short-link creation, and 302 Location/no-store headers passed. Hosted proxy trust configuration remains an operator step.
- **Benchmarks**: not run. No RPS, latency reduction, production traffic or cache hit-rate result is claimed. See `load-tests/README.md`.

Docker Desktop and WSL were installed and the container checks above passed after restarting Windows. Public deployment: https://linklens-sousheel.onrender.com. Repository published under lsousheel/distributed-url-shortner-. Free-instance cold starts can be slow and initial creation may require retry. Optional benchmarks are deferred to prioritize the user's free public hosting goal.
