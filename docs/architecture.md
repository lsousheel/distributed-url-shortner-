# Architecture and correctness

Hosted topology: browser → one Render container (React assets + Spring Boot) → Neon PostgreSQL and Upstash Redis. Local distributed topology: browser/load generator → Nginx → two containers running the same image → shared PostgreSQL and Redis. The accessible diagrams and interactive scenarios in the UI are explanations, not telemetry.

## Creation

`POST /api/urls` validates input, applies an atomic Redis rate limit, generates eight Base62 characters with `SecureRandom`, inserts the row, commits, and returns 201. URLs must be absolute HTTP(S), have a host, contain no user-info or control/space characters, and be no more than 2048 characters. Expiration must be in the future. International domain names should be supplied in ASCII/punycode form. Destinations are never fetched by the server.

The unique PostgreSQL constraint is the arbiter of collisions. The writer is a separate Spring bean with `REQUIRES_NEW`; a failed insert rolls back before the next attempt. Only SQLSTATE 23505 triggers retries, with five attempts maximum. The table has no other unique business field. No check-then-insert race or poisoned transaction retry occurs. The unique constraint already supplies the code lookup index. Rows are immutable; there is no update/delete API.

Short URLs use `PUBLIC_BASE_URL`, never Host or forwarded-host input. There is no idempotency key: retrying a timed-out creation can create another mapping. The frontend warns about this on a timeout.

## Redirects and cache

`GET /s/{code}` checks Redis, reads PostgreSQL on a miss, validates expiration, caches valid mappings, then returns 302 + Location + `Cache-Control: no-store`. Cache hits also check expiration. Unknown codes return 404; retained expired rows return 410. Rows are retained indefinitely in this version, including expired rows; plan storage management before large usage. There is no SPA catch-all: unknown API, redirect and static paths stay errors.

Cache TTL = min(configured duration, remaining link lifetime), floored to milliseconds. Values with less than one millisecond remaining are not cached. Cache expiration evicts a temporary copy; link expiration disables the mapping. Redis records contain URL + timestamps, and must be treated as private data. Redis is not a source of truth and losing cache entries does not lose links.

Redis connection/command timeouts are 500/300 ms. A failed cache operation opens a simple local two-second cooldown. Concurrent misses/fallbacks are capped at eight per instance using a non-waiting semaphore, with excess work returning 503. This is load shedding, not a distributed circuit breaker. Hikari has eight connections, a three-second pool wait, PostgreSQL three-second statement timeout and five-second socket timeout. These bounds do not promise an end-to-end latency SLA. There is no per-key request coalescing.

## Shared creation limits

The Lua script atomically increments a counter, sets its expiry on the first request and returns the remaining wait when denied. Default: 20 valid creation attempts per client per 60-second anchored fixed window. Rejections do not extend the window. Two windows can permit a boundary burst approaching twice the quota. Shared networks/NATs share a quota; IP changes can evade IP-based controls. Valid requests that later fail persistence still consume quota.

The key uses HMAC-SHA256 of the normalized client IP under a shared secret. No IP or key is exposed in responses or diagnostics. Both instances must share Redis and `RATE_KEY_SECRET`. Cache errors fail open to bounded database reads; rate-limiter errors fail closed with 503 and Retry-After. Redis cache and rate counters share a service. Local Redis uses `noeviction` so cache pressure cannot evict rate counters to bypass the quota; memory exhaustion can cause 503 on creation. Redis restarts can reset counters. This is not a durable abuse-prevention guarantee.

Forwarding headers are ignored by default. `TRUSTED_PROXIES` is a comma-separated allowlist of **exact numeric socket-peer IPs**, not CIDRs. Walk X-Forwarded-For right-to-left only while the current peer is trusted; stop at the first untrusted address. Local Nginx has a fixed private IP and overwrites the header, while app ports remain unpublished. Never trust every private IP or accept a client-controlled leftmost header. Hosted proxy identity must be verified before enabling per-visitor forwarding; default rate limits may group visitors by Render's proxy IP.

## Failure boundaries and tradeoffs

Nginx passively routes around a failed backend for subsequent requests; in-flight requests may fail. Sent non-idempotent POSTs are not automatically retried by the supplied Nginx settings. App instances share state so a link created through one can redirect through the other. PostgreSQL failure prevents creation and uncached redirects; a live cached mapping may still redirect. Redis failure prevents creation but permits bounded database-backed redirects. One PostgreSQL and one Redis remain shared failure points.

An image is the build artifact; a container is a running isolated process environment; an application instance is one running backend. The Dockerfile packages React into Spring Boot static resources. Production does not run Vite or a separate frontend server. The frontend calls relative same-origin endpoints. Hash-anchor navigation avoids server-side SPA routing.

## Security and future work

The public health endpoint reports liveness only. There is no public Actuator/metrics endpoint or database browser. Access logging is disabled locally and SQL exception detail is suppressed to avoid full destination URLs in logs. Provider ingress logs may have separate retention; configure access there. Error bodies do not contain exception text. Security headers deny framing and restrict scripts/styles/connections to the same origin. React renders submitted values as text.

A public URL shortener is intentionally an open redirect service and can enable phishing/spam. Unimplemented extensions: abuse reporting, moderation with audit logs, phishing blocklists, authenticated quotas, deletion/takedown, lifecycle cleanup, ownership, high availability, authenticated metrics and idempotent creation. No destination preview/HTTP fetch is implemented, avoiding a server-side fetch/SSRF path. Link codes are identifiers, not authorization secrets; do not shorten confidential URLs assuming access control.
