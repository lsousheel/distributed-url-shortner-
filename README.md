# LinkLens

**Shorten the link. See the bigger picture.** A full-stack URL shortener and interactive architecture walkthrough by **Sousheel Reddy Lachagari**.

**[Open the live application](https://linklens-sousheel.onrender.com/)** · **[Visit my portfolio](https://sousheel-portfolio.vercel.app/)**

Java 21 · Spring Boot 4.0.9 · Maven · PostgreSQL 17 · Redis · React 19 · TypeScript · Vite · Docker · Nginx

The application persists immutable mappings, redirects through cache-aside reads, enforces expiration and shared creation limits, and explains its actual design. Educational animations are labeled simulations. It is hosted on **Render Free + Neon Free PostgreSQL + Upstash Free Redis**. There are no invented performance numbers. See [verification results](docs/verification.md) for what was actually run and remaining limitations.

> Free hosting note: the Render instance sleeps after inactivity. Opening the site can take a few minutes after a cold start, and an initial link-creation request may need a retry. Free-tier quotas apply.

## What this project does

Paste a long HTTP or HTTPS URL, optionally choose an expiration, and receive a short link you can copy and share. Opening that link redirects the visitor to the original destination. The website also explains the backend through architecture diagrams and interactive request-flow simulations.

- **Persistent links:** PostgreSQL stores the short code, destination, creation time, and optional expiration. Links survive application redeployments.
- **Fast repeated lookups:** Redis caches valid mappings. A cache miss reads PostgreSQL and populates Redis; cache lifetime never exceeds the link's remaining lifetime.
- **Safe code generation:** Java generates eight-character Base62 codes with `SecureRandom`. A database uniqueness constraint and up to five transaction-safe attempts handle collisions.
- **Shared creation limits:** Redis atomically tracks creation counters. The configured default is 20 creations per minute per derived client identity. Hosted proxy IPs can group visitors into a shared quota.
- **Explicit errors:** Invalid input returns 400, unknown codes 404, expired links 410, exhausted creation quotas 429, and unavailable required services 503.

## Hosted architecture

One Docker container on Render runs Spring Boot, serves the built React files, and handles API requests and redirects. React executes in the visitor's browser. Neon PostgreSQL is the durable source of truth; Upstash Redis provides caching and creation counters. The application connects to both managed data services using TLS.

![Hosted architecture: browser, Render Spring Boot and React, Neon PostgreSQL, and Upstash Redis](frontend/public/diagrams/hosted-architecture.png)

The diagram groups the React files with the container because they are packaged and served there; the interactive React interface runs in the browser. The hosted service has **one application instance**. The separate local Docker Compose setup demonstrates **two Spring Boot instances behind Nginx**, sharing PostgreSQL and Redis.

## How a short link is created

1. The React form sends the destination and optional expiration to `POST /api/urls`.
2. Spring Boot validates the URL and expiration, then checks the shared Redis creation limit.
3. Java generates a random code and attempts to save the mapping in PostgreSQL. A unique-code collision triggers a bounded retry in a new transaction.
4. The API returns `201 Created` with the short URL, and React displays it with copy and open controls.

![Short-link creation flowchart showing input, rate limits, code generation, database persistence, and results](frontend/public/diagrams/short-link-flow.png)

**Diagram clarification:** the supplied flowchart shows the rate-limit decision before input validation. The implementation validates first, as described above. If Redis cannot enforce the creation limit, the API returns 503 rather than allowing unlimited creation.

## How a short link redirects

`GET /s/{code}` checks Redis first. On a miss, the app reads PostgreSQL and caches a valid mapping. It checks expiration on both paths, then returns `302 Found` with the destination in the `Location` header and `Cache-Control: no-store`. If the cache is unavailable, bounded database fallbacks can still serve redirects; this differs from creation, which requires the Redis limiter.

## Project documentation

| Guide | Contents |
| --- | --- |
| [Architecture](docs/architecture.md) | Design decisions, correctness, and failure behavior |
| [Deployment](docs/deployment.md) | Render, Neon, Upstash, TLS, and hosted settings |
| [Environment variables](docs/environment.md) | Configuration reference |
| [Verification](docs/verification.md) | Completed checks and remaining limitations |
| [Interview walkthrough](docs/interview.md) | How to explain the engineering decisions |

## Start with Docker

Prerequisite: Docker Engine/Desktop with Compose v2 running Linux containers.

```sh
cp .env.example .env
docker compose --profile single up --build -d --wait
```

PowerShell: replace the first command with `Copy-Item .env.example .env`. Open **http://localhost:8080**. The container serves the frontend, `/api/urls`, `/s/{code}` and `/healthz` on one origin. Local PostgreSQL data persists in a named volume. Example credentials are local only; do not deploy them.

For two application instances behind Nginx:

```sh
docker compose --profile single down
docker compose --profile distributed up --build -d --wait
```

Open the same URL. App ports are internal; Nginx is the only public entry. Both apps share PostgreSQL and Redis. To explore failover: `docker compose stop app-a`, try redirects, then `docker compose start app-a`. Requests already in flight may fail. Inspect services with `docker compose ps`. Stop with `docker compose --profile distributed down`. `down` preserves PostgreSQL data; **`down -v` deletes it**.

## Develop without rebuilding containers

Prerequisites: Java 21, Maven 3.9.11+, Node 24.15.0+, and Docker for dependencies.

```sh
docker compose up -d postgres redis
mvn -f backend/pom.xml spring-boot:run
```

In another terminal:

```sh
cd frontend
npm ci
npm run dev
```

Open Vite's printed URL (normally http://localhost:5173). Its proxy forwards `/api`, `/s`, and `/healthz` to Spring on 8080. Short URLs use `PUBLIC_BASE_URL` (default backend origin). `.env` is not automatically loaded into Maven/Java; export custom variables in your shell. See [environment reference](docs/environment.md).

## Build the production artifact

```sh
cd frontend
npm ci
npm run build
cd ..
mvn -f backend/pom.xml package
java -jar backend/target/linklens-1.0.0.jar
```

Maven includes `frontend/dist` as static resources. Build frontend first. Production image: `docker build -t linklens:local .`. The multi-stage build compiles both apps and runs only a non-root Java runtime. No frontend secrets or production Vite server.

## API examples

```sh
curl -i -X POST http://localhost:8080/api/urls \
  -H 'Content-Type: application/json' \
  -d '{"destinationUrl":"https://example.com/docs","expiresAt":null}'
curl -i --max-redirs 0 http://localhost:8080/s/RETURNED_CODE
```

PowerShell:

```powershell
$link = Invoke-RestMethod http://localhost:8080/api/urls -Method Post -ContentType application/json -Body (@{ destinationUrl='https://example.com/docs' } | ConvertTo-Json)
$link
curl.exe -i --max-redirs 0 $link.shortUrl
```

Creation returns **201** with `code`, `shortUrl`, `destinationUrl`, `createdAt`, `expiresAt`; timestamps are ISO-8601 UTC. Supply a future ISO-8601 `expiresAt` to expire the link. Redirect returns **302** + Location and no-store. Errors use `{"status":400,"message":"..."}`: 400 invalid request; 404 unknown; 410 expired retained mapping; 429 creation limit (`Retry-After` seconds); 503 unavailable or saturated. Embedded URL credentials are rejected. URL length limit is 2048 characters. No preview fetches occur.

## Test

```sh
cd frontend
npm test
npm run build
cd ..
mvn -f backend/pom.xml verify
docker compose --profile single up --build -d --wait
cd frontend
npx playwright install chromium
npm run test:e2e
```

`mvn test` runs unit tests only. `mvn verify` additionally requires Docker and runs real PostgreSQL/Redis integration tests; it intentionally fails if Docker is missing instead of silently skipping. Browser tests run against the real app, assert creation/302 headers, and open the short URL to the real health route as a deterministic destination, without network mocks. Persistence is asserted in the backend integration tests. Default `BASE_URL` is http://localhost:8080.

CI runs all of these on Ubuntu with Docker, including the production image build and browser checks. See [load testing](load-tests/README.md), [architecture/correctness](docs/architecture.md), [deployment steps](docs/deployment.md), and [interview explanation](docs/interview.md).

## Scope and limitations

No accounts, abuse moderation, deletion, usage analytics, high-availability data layer, or benchmarks are claimed. The hosted topology is one app instance. Expired rows are retained. IP quotas are imperfect on shared networks. Cache failure allows bounded database fallbacks; rate-limiter failure rejects creation. Forwarded IP headers require an explicit trusted-peer allowlist; the hosted default may group visitors by proxy IP until that trust boundary is verified. See architecture notes before exposing this as a public service.
