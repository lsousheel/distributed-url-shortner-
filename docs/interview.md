# Interview explanation

“I built LinkLens with a React interface and Spring Boot backend, packaged into one Docker application. PostgreSQL is the source of truth; Redis caches redirect mappings and shares creation rate limits. The local distributed setup puts Nginx in front of two app instances using the same database and Redis.

“The interesting correctness problem is code collision handling. I generate eight Base62 characters using SecureRandom, let PostgreSQL's unique constraint decide whether the code is available, and retry in a fresh transaction after a collision. That avoids both a check-then-insert race and retrying inside an already failed transaction.

“Redirects use cache-aside reads and check link expiration even on cache hits. Cache TTL never exceeds the link's remaining lifetime. Redis failures allow bounded database fallbacks, but creation fails closed if the shared rate limit cannot be enforced. Lua makes increment-and-expire atomic across app instances.

“The UI includes labeled simulations to explain those flows, separate hosted and local architecture diagrams, and honest performance documentation. k6 scripts are included, but I do not claim benchmark throughput or latency improvements without measurements. Hosting is prepared for Render, Neon and Upstash; deployment status and verification gaps are recorded separately.”

Be ready to discuss: fixed-window boundary bursts, NAT/IP fairness, trusted proxies, why codes are not authorization, database/cache shared failure points, transaction boundaries, cache TTL versus link expiration, no-store redirects, and the next steps for moderation and operational metrics. Cite actual results in `verification.md`, not an assumed production history.
