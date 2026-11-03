# Render + Neon + Upstash deployment

Deployed on November 3, 2026 at https://linklens-sousheel.onrender.com using Render Free, Neon Free, and Upstash Free. No paid resources have been created. The current service uses the public Git repository URL and manual deploys; dashboard environment variables are the source of truth for its secrets. Use a GitHub repository you control and the free plans explicitly; stop if a provider requires billing or a paid upgrade.

## 1. Prepare GitHub

Push this repository to GitHub, choosing `main` or updating the workflow branch filters. Enable Actions and wait for `Build and verify / verify` to pass. It runs frontend tests/build, backend unit and real-container integration tests, builds the production Docker image through Compose, and runs desktop/mobile browser smoke tests against that container. Protect `main` with this required check.

## 2. Create Neon PostgreSQL

Create a free project near your Render region. Select PostgreSQL 17 when available. Use a dedicated database and role for this app. From the Connect dialog, choose a **direct** TCP connection for this small deployment, avoiding transaction-pooler migration limitations. Convert connection details to:

```text
DATABASE_URL=jdbc:postgresql://YOUR_NEON_HOST:5432/YOUR_DATABASE?sslmode=verify-full&sslfactory=org.postgresql.ssl.DefaultJavaSSLFactory
DATABASE_USER=YOUR_ROLE
DATABASE_PASSWORD=YOUR_PASSWORD
```

Use the exact host/database from the console; keep the password in Render's secret environment field. PostgreSQL JDBC `verify-full` encrypts traffic and verifies the server certificate/hostname. `DefaultJavaSSLFactory` uses the JRE trust store for public certificate authorities; this avoids pgJDBC's default LibPQ factory requiring a local `root.crt`. If a custom CA is required, install it into a dedicated Java trust store or deliberately use LibPQFactory with `sslrootcert`; do not disable certificate verification. See [pgJDBC SSL documentation](https://jdbc.postgresql.org/documentation/ssl/). Flyway needs schema DDL privileges and runs on application startup; Hibernate validates, never creates, the schema.

## 3. Create Upstash Redis

Create a **Free** regional database near the app. Use the TCP connection host, port, ACL username and password from the console. This application uses Spring Data Redis/Lettuce, **not the Upstash REST endpoint or REST token**. Set `REDIS_TLS=true`; Upstash requires TLS. Copy the console's TCP port into `REDIS_PORT` if different from 6379. Keep eviction disabled for shared rate counters, or separate rate limiting into its own no-eviction service before enabling an evicting cache policy.

## 4. Create the Render service

After CI passes, connect the GitHub repository in Render and create a Blueprint using `render.yaml`, or create a Docker web service using the root Dockerfile/context. Choose Free. The Blueprint contains no paid database resource. Runtime serves React and Spring on Render's `PORT` (no hardcoded production port).

Supply the required secret environment values from steps 2/3. Set `PUBLIC_BASE_URL` to the actual `https://YOUR_SERVICE.onrender.com` origin (update after Render assigns it if necessary, then redeploy). Render generates `RATE_KEY_SECRET`; if using manual service creation, generate a random secret of at least 32 characters in a password manager. Do not paste secrets into chats or Git.

Health check: `/healthz`. It is deliberately liveness-only and does not wake/probe Neon or expose service details. Real create/redirect smoke checks verify dependencies separately. Start with one instance. There is no claim of hosted high availability.

## 5. Trusted proxy setup

The secure default ignores forwarding headers. This may group many Render visitors under the socket proxy's IP quota. **Do not advertise per-visitor hosted limits until proxy configuration is verified.** Confirm the exact trusted upstream peer addresses and header overwrite/append contract for your service with Render documentation/support, then configure `TRUSTED_PROXIES` accordingly. Do not paste private request headers into public diagnostics or assume all private network ranges are trustworthy. If stable peers cannot be established, retain the conservative shared proxy quota or add an authenticated ingress with a known trust boundary. Local Nginx's fixed-IP strategy is already configured.

## 6. Deployment gating

The Blueprint uses the current `autoDeployTrigger: checksPass` schema. Keep Render's After CI Checks Pass behavior and GitHub required checks enabled. Initial resource creation is manual after a successful CI run. An optional deploy-hook job is included: to use it, disable Render automatic deploys (`autoDeployTrigger: off`), save the hook URL as GitHub secret `RENDER_DEPLOY_HOOK`, and set repository variable `RENDER_DEPLOY_HOOK_ENABLED=true`. Choose one mechanism to avoid duplicate deploys. The hook executes only after `verify` succeeds on main pushes. A successful hook means queued, not deployed; inspect Render's final status.

## 7. Verify the hosted release

1. Wait for Render to report a successful deploy; check migration startup success without sharing raw logs.
2. Open the homepage on desktop/mobile; check assets load without console/network errors.
3. Create `https://example.com` with a short future custom expiration. Confirm 201, correct public origin, copy, and opening the result.
4. Before expiration, `curl -i --max-redirs 0 https://YOUR_SERVICE.onrender.com/s/CODE` returns 302, correct Location and no-store.
5. After expiration, the same request returns 410. A random eight-character code returns 404; `/api/missing` returns JSON 404.
6. `/healthz` returns only `{"status":"UP"}`. Check a malformed creation returns safe JSON 400. In a deliberate small manual test, exceeding the configured creation quota returns 429 + Retry-After.
7. Confirm a redeploy preserves links in Neon. Never flush a hosted Redis or run heavy tests on free quotas.

## 8. Logs and rollback

Check Render deployment/startup events for port/migration failures. Inspect safe counts and provider connection status in authenticated consoles. Do not log full destination URLs, request bodies, raw IPs, rate-limit keys, JDBC credentials or Redis passwords. Treat URLs in provider logs as sensitive. Rotate any accidentally disclosed secrets.

Rollback the application to a previously successful Render release/commit. Database migrations are forward-only: rolling back an image does not undo schema changes or data. V1 creates the table and is additive; future migrations should preserve older-code compatibility during rollout. Back up or use Neon restore before destructive schema changes. Do not edit an applied Flyway migration; add a new versioned migration.

## Official sources and free-plan snapshot

Reviewed November 3, 2026; provider quotas can change, so recheck the console before deploying.

- [Render free services](https://render.com/docs/free): idle web services spin down after 15 minutes; waking takes about a minute. A workspace receives 750 free instance hours/month; outbound bandwidth/build usage also has workspace quotas. Free runtime filesystems are ephemeral. Keep persistence in Neon.
- [Render Blueprint schema](https://render.com/docs/blueprint-spec) and [deploy controls](https://render.com/docs/deploys): Docker runtime, free plan, health path, secret environment fields and `checksPass` deployment trigger.
- [Neon plans](https://neon.com/docs/introduction/plans): Free currently includes 100 CU-hours/project/month, 1 GB storage/project (20 GB total), 5 GB public transfer/project/month, and mandatory scale-to-zero after five idle minutes. Quota exhaustion can suspend compute or prevent writes. [Connection guidance](https://neon.com/docs/connect/connect-from-any-app).
- [Upstash Redis pricing](https://upstash.com/pricing/redis): Free currently includes 250 MB data, 10 GB monthly bandwidth and 500K monthly commands. [Security](https://upstash.com/docs/redis/features/security) documents TLS. Cache traffic, rate-limit scripts and their command accounting consume provider quota; verify exact accounting in the console.
- [Spring Boot 4.0 requirements](https://docs.spring.io/spring-boot/4.0/system-requirements.html): chosen stable 4.0.9 supports Java 21/Maven 3.9.11. [PostgreSQL version policy](https://www.postgresql.org/support/versioning/): the pinned 17 line is supported. [Vite guide](https://vite.dev/guide/) covers the build tool's Node requirements; the build uses pinned Node 24.15.0.

Render and Neon can both cold-start. Default Redis timeouts favor predictable failure over waiting indefinitely; regional network conditions may require measured tuning. No measured startup latency, throughput or hosted availability is claimed.


## Current hosted settings

Redis timeouts are overridden in Render with SPRING_DATA_REDIS_CONNECT_TIMEOUT=5s and SPRING_DATA_REDIS_TIMEOUT=3s for free compute. Initial requests after a cold start may need a retry. The free web instance sleeps when idle. Health, short-link creation, and 302 redirects were verified over public HTTPS.
